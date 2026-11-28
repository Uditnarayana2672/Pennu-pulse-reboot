package app.pennypulse.core.data.choices

import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.dao.LinkSideRow
import app.pennypulse.core.database.entity.TxnLinkEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.behaviour.LinkKind
import app.pennypulse.domain.behaviour.LinkRequest
import app.pennypulse.domain.behaviour.LinkSide
import app.pennypulse.domain.behaviour.LinkedMoney
import app.pennypulse.domain.behaviour.TxnLinkStore
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [TxnLinkStore] on the main database, so the Drive backup carries it. A link with a deleted entry is left alone and not returned. */
class RoomTxnLinkStore @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) : TxnLinkStore {
    private val dao get() = db.linkDao()

    override fun observe(): Flow<List<LinkedMoney>> = dao.changes().map { load() }

    override suspend fun load(): List<LinkedMoney> {
        val rows = dao.links().filter { it.confirmed }
        if (rows.isEmpty()) return emptyList()
        val sides = entries(rows.flatMap { listOf(it.fromTxnId, it.toTxnId) })
        return rows.mapNotNull { row ->
            val kind = LinkKind.parse(row.kind) ?: return@mapNotNull null
            val back = sides[row.fromTxnId]?.takeIf { it.isIncome } ?: return@mapNotNull null
            val spent = sides[row.toTxnId]?.takeIf { it.isPayment } ?: return@mapNotNull null
            LinkedMoney(kind, Money(row.amountMinor), back.side(), spent.side())
        }
    }

    override suspend fun confirm(request: LinkRequest): PennyResult<Unit> = db.serializedTransaction { checked(request) }

    private suspend fun checked(request: LinkRequest): PennyResult<Unit> {
        val sides = entries(listOf(request.fromId, request.toId))
        val back = sides[request.fromId]?.takeIf { it.isIncome }
        val spent = sides[request.toId]?.takeIf { it.isPayment }
        if (back == null || spent == null) return PennyResult.Err(PennyError.NotFound)
        val others = load().filterNot { it.back.id == request.fromId && it.spent.id == request.toId }
        val used = others.filter { it.back.id == request.fromId }.sumOf { it.amount.minor }
        val recovered = others.filter { it.spent.id == request.toId }.sumOf { it.amount.minor }
        val room = minOf(back.amountMinor - used, spent.amountMinor - recovered)
        if (request.amount.minor !in 1..room) return PennyResult.Err(PennyError.Validation(mapOf("amount" to TOO_MUCH)))
        // Money from a refund category is a refund; anything else that comes back is a repayment.
        val kind = if (back.templateKey == REFUND_TEMPLATE) LinkKind.REFUND else LinkKind.REPAYMENT
        val at = Instant.now(clock).toDbTime()
        dao.insert(TxnLinkEntity(ids.newId(), kind.stored, request.fromId, request.toId, request.amount.minor, null, true, at, null))
        return PennyResult.Ok(Unit)
    }

    override suspend fun remove(fromId: String, toId: String) = dao.delete(fromId, toId, Instant.now(clock).toDbTime())

    private suspend fun entries(ids: List<String>): Map<String, LinkSideRow> =
        ids.distinct().chunked(MAX_VARIABLES).flatMap { dao.entries(it) }.associateBy { it.id }

    private val LinkSideRow.isIncome get() = direction == "in" && transferRole == null
    private val LinkSideRow.isPayment get() = direction == "out" && transferRole == null

    private fun LinkSideRow.side() = LinkSide(id, Money(amountMinor), LocalDate.parse(occurredOn), categoryId, categoryName, accountId, note)

    private companion object {
        const val MAX_VARIABLES = 500
        const val REFUND_TEMPLATE = "refund"
        const val TOO_MUCH = "link_too_much"
    }
}
