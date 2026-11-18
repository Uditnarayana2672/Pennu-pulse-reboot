package app.pennypulse.core.data.review

import androidx.room.withTransaction
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.dao.BatchWithProposals
import app.pennypulse.core.database.entity.LearnedPreferenceEntity
import app.pennypulse.core.database.entity.ProposalBatchEntity
import app.pennypulse.core.database.entity.ProposalEntity
import app.pennypulse.core.database.entity.TxnReviewEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.AtomicWrites
import app.pennypulse.domain.review.BatchStatus
import app.pennypulse.domain.review.BudgetPreview
import app.pennypulse.domain.review.EntryField
import app.pennypulse.domain.review.FieldFlag
import app.pennypulse.domain.review.LearnedPreference
import app.pennypulse.domain.review.LearnedPreferences
import app.pennypulse.domain.review.LimitUse
import app.pennypulse.domain.review.PreferenceKind
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.domain.review.ProposalOrigin
import app.pennypulse.domain.review.ProposalStore
import app.pennypulse.domain.review.ProposedEntry
import app.pennypulse.domain.review.ReviewAccount
import app.pennypulse.domain.review.ReviewCategory
import app.pennypulse.domain.review.ReviewFacts
import app.pennypulse.domain.review.ReviewMarks
import app.pennypulse.domain.review.ReviewReason
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/** Proposal batches in `proposal_batch` / `proposal`. Each row's input is a `log_transaction` input plus its review state, as JSON. */
class RoomProposalStore @Inject constructor(private val db: PennyDatabase, private val clock: Clock) : ProposalStore {
    override fun observeOpen(): Flow<List<ProposalBatch>> = db.reviewDao().observeOpen().map { list -> list.map(::toDomain) }

    override fun observe(batchId: String): Flow<ProposalBatch?> = db.reviewDao().observe(batchId).map { it?.let(::toDomain) }

    override suspend fun get(batchId: String): ProposalBatch? = db.reviewDao().get(batchId)?.let(::toDomain)

    override suspend fun insert(batch: ProposalBatch) {
        db.serializedTransaction {
            val at = batch.createdAt.toDbTime()
            db.reviewDao().insertBatch(ProposalBatchEntity(batch.id, batch.origin.stored, batch.status.stored, batch.transcript, at, at))
            db.reviewDao().insertProposals(rows(batch.id, batch.entries))
        }
    }

    override suspend fun replaceEntries(batchId: String, entries: List<ProposedEntry>) {
        db.serializedTransaction {
            db.reviewDao().deleteProposals(batchId)
            db.reviewDao().insertProposals(rows(batchId, entries))
            db.reviewDao().touch(batchId, Instant.now(clock).toDbTime())
        }
    }

    override suspend fun close(batchId: String, status: BatchStatus) {
        db.reviewDao().close(batchId, status.stored, Instant.now(clock).toDbTime())
    }

    override suspend fun delete(batchId: String) {
        db.serializedTransaction {
            db.reviewDao().deleteProposals(batchId)
            db.reviewDao().deleteBatch(batchId)
        }
    }

    private fun rows(batchId: String, entries: List<ProposedEntry>) =
        entries.mapIndexed { i, e -> ProposalEntity(e.id, batchId, i, LOG_TRANSACTION, ProposalJson.encode(e)) }

    private fun toDomain(row: BatchWithProposals) = ProposalBatch(
        id = row.batch.id,
        origin = ProposalOrigin.parse(row.batch.origin),
        status = BatchStatus.parse(row.batch.status),
        transcript = row.batch.transcript,
        createdAt = Instant.parse(row.batch.createdAt),
        entries = row.proposals.sortedBy { it.position }.map { ProposalJson.decode(it.id, it.inputJson) },
    )

    private companion object {
        const val LOG_TRANSACTION = "log_transaction"
    }
}

/** The proposal row's JSON. Internal to the phone (never backed up), so it can grow without a format version. */
internal object ProposalJson {
    fun encode(e: ProposedEntry): String = JSONObject().apply {
        put("mode", e.mode.name)
        e.amount?.let { put("amount_minor", it.minor) }
        put("category_id", e.categoryId ?: JSONObject.NULL)
        put("account_id", e.accountId ?: JSONObject.NULL)
        put("date", e.date?.toString() ?: JSONObject.NULL)
        put("note", e.note ?: JSONObject.NULL)
        put("new_category", e.newCategoryName ?: JSONObject.NULL)
        put("words", e.words ?: JSONObject.NULL)
        put("flags", JSONObject().apply { e.flags.forEach { (field, flag) -> put(field.name, flag.stored) } })
        put("duplicate", e.possibleDuplicate)
        e.preview?.let { put("preview", JSONObject().put("category", it.categoryName).put("percent", it.usedPercent)) }
        put("edited", JSONArray(e.edited.map { it.name }))
    }.toString()

    fun decode(id: String, json: String): ProposedEntry {
        val o = JSONObject(json)
        val flags = o.optJSONObject("flags")?.let { f ->
            f.keys().asSequence().mapNotNull { k ->
                val field = EntryField.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
                val flag = FieldFlag.parse(f.getString(k)) ?: return@mapNotNull null
                field to flag
            }.toMap()
        }.orEmpty()
        val edited = o.optJSONArray("edited")?.let { a ->
            (0 until a.length()).mapNotNull { i -> EntryField.entries.firstOrNull { it.name == a.getString(i) } }
        }
        return ProposedEntry(
            id = id,
            mode = AddMode.valueOf(o.getString("mode")),
            amount = if (o.has("amount_minor")) Money(o.getLong("amount_minor")) else null,
            categoryId = o.text("category_id"),
            accountId = o.text("account_id"),
            date = o.text("date")?.let(LocalDate::parse),
            note = o.text("note"),
            newCategoryName = o.text("new_category"),
            words = o.text("words"),
            flags = flags,
            possibleDuplicate = o.optBoolean("duplicate"),
            preview = o.optJSONObject("preview")?.let { BudgetPreview(it.getString("category"), it.getInt("percent")) },
            edited = edited.orEmpty().toSet(),
        )
    }

    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
}

/** `learned_preference`: one row per (kind, word); a later, different answer replaces the earlier one (FC-49). */
class RoomLearnedPreferences @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) :
    LearnedPreferences {
    override fun observeAll(): Flow<List<LearnedPreference>> = db.reviewDao().observeLearned().map { rows -> rows.map(::toDomain) }

    override suspend fun relevant(words: Set<String>, limit: Int): List<LearnedPreference> =
        if (words.isEmpty()) emptyList() else db.reviewDao().learnedFor(words.map { it.lowercase() }, limit).map(::toDomain)

    override suspend fun record(kind: PreferenceKind, word: String, valueId: String) {
        val key = word.lowercase()
        db.serializedTransaction {
            val existing = db.reviewDao().learned(kind.stored, key)
            val at = Instant.now(clock).toDbTime()
            db.reviewDao().upsertLearned(
                when {
                    existing == null -> LearnedPreferenceEntity(ids.newId(), kind.stored, key, valueId, 1, at)
                    existing.valueId == valueId -> existing.copy(confirmations = existing.confirmations + 1, updatedAt = at)
                    else -> existing.copy(valueId = valueId, confirmations = 1, updatedAt = at)
                },
            )
        }
    }

    override suspend fun remove(id: String) = db.reviewDao().deleteLearned(id)

    override suspend fun clear() = db.reviewDao().clearLearned()

    private fun toDomain(row: LearnedPreferenceEntity) =
        LearnedPreference(row.id, PreferenceKind.parse(row.kind), row.keyNormalized, row.valueId, row.confirmations)
}

/** `txn_review`: Records → To review. Only live rows count. */
class RoomReviewMarks @Inject constructor(private val db: PennyDatabase, private val clock: Clock) : ReviewMarks {
    override fun observe(): Flow<Map<String, ReviewReason>> =
        db.reviewDao().observeMarks().map { rows -> rows.mapNotNull { r -> ReviewReason.parse(r.reason)?.let { r.txnId to it } }.toMap() }

    override suspend fun mark(txnId: String, reason: ReviewReason) =
        db.reviewDao().mark(TxnReviewEntity(txnId, reason.stored, Instant.now(clock).toDbTime()))

    override suspend fun clear(txnId: String) = db.reviewDao().clearMarks(listOf(txnId))
}

/** One Room transaction around a batch; an [PennyResult.Err] from the block rolls everything back. */
class RoomAtomicWrites @Inject constructor(private val db: PennyDatabase) : AtomicWrites {
    private class Abort(val result: PennyResult.Err) : RuntimeException()

    override suspend fun <T> run(block: suspend () -> PennyResult<T>): PennyResult<T> =
        try {
            db.serializedTransaction {
                when (val r = block()) {
                    is PennyResult.Ok -> r
                    is PennyResult.Err -> throw Abort(r)
                }
            }
        } catch (abort: Abort) {
            abort.result
        }
}

/** What the validator reads (LLD 07 §3). */
class RoomReviewFacts @Inject constructor(private val db: PennyDatabase) : ReviewFacts {
    override suspend fun categories(): List<ReviewCategory> =
        db.categoryDao().allLive().map { ReviewCategory(it.id, it.name, it.kind == "income", it.isArchived) }

    override suspend fun accounts(): List<ReviewAccount> = db.accountDao().allLive().map { ReviewAccount(it.id, it.isArchived) }

    override suspend fun similarSince(amount: Money, categoryId: String?, since: LocalDate): Boolean =
        db.reviewDao().similarSince(amount.minor, categoryId, since.toString())

    override suspend fun categoryUse(categoryId: String, on: LocalDate): LimitUse? = db.withTransaction {
        val period = db.budgetPeriodDao().covering(on.toString()) ?: return@withTransaction null
        val limit = db.budgetLimitDao().find(period.id, categoryId) ?: return@withTransaction null
        val spent = db.txnDao().spentByCategory(period.id).firstOrNull { it.categoryId == categoryId }?.spentMinor ?: 0L
        val name = db.categoryDao().get(categoryId)?.name ?: return@withTransaction null
        LimitUse(name, limit.limitMinor + limit.carriedInMinor, spent)
    }
}
