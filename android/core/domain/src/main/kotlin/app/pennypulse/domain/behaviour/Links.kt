package app.pennypulse.domain.behaviour

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.result.PennyResult
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

// P17 part H (LLD 23 §4.4, SB11): money that came back for a payment. A link is never an edit: both entries stay as recorded.

/** [SPLIT_SHARE] waits for the split feature: nothing creates one, and "still owed" isn't answered yet. */
enum class LinkKind(val stored: String) {
    REFUND("refund"),
    REPAYMENT("repayment"),
    SPLIT_SHARE("split_share"),
    ;

    companion object {
        fun parse(stored: String): LinkKind? = entries.firstOrNull { it.stored == stored }
    }
}

/** One of the two entries of a link, as it is saved now. */
data class LinkSide(
    val id: String,
    val amount: Money,
    val date: LocalDate,
    val categoryId: String?,
    val categoryName: String?,
    val accountId: String?,
    val note: String?,
)

/** [amount] of [back] (money that came in) settles part of [spent] (a payment). */
data class LinkedMoney(val kind: LinkKind, val amount: Money, val back: LinkSide, val spent: LinkSide)

/** What the user confirmed. The kind follows from the money that came in, so it isn't asked. */
data class LinkRequest(val fromId: String, val toId: String, val amount: Money)

/** The dismissal a rejected pair is remembered by (§5.8): never asked again. */
object LinkRejection {
    const val PREFIX = "l|"

    fun signature(fromId: String, toId: String): String = "$PREFIX$fromId|$toId"
}

/** Port: `txn_link`. Only links whose two entries are both live are ever returned, oldest first. */
interface TxnLinkStore {
    fun observe(): Flow<List<LinkedMoney>>

    suspend fun load(): List<LinkedMoney>

    /** Refused unless money in settles a payment and neither side is claimed for more than it holds. */
    suspend fun confirm(request: LinkRequest): PennyResult<Unit>

    suspend fun remove(fromId: String, toId: String)
}

/**
 * The four numbers (§4.4): **paid** is the payment as recorded, **recovered** what confirmed links brought back, **personal cost** the
 * difference. Personal cost belongs to the payment's date (a December repayment leaves November's dinner in November), and money that
 * settled a payment is not income.
 */
class Recoveries private constructor(
    /** The links as counted: an entry edited down since never lets a side give or take more than it holds. */
    val counted: List<LinkedMoney>,
) {
    private val byPayment = counted.groupBy { it.spent.id }.mapValues { (_, list) -> list.sumOf { it.amount.minor } }
    private val byIncome = counted.groupBy { it.back.id }.mapValues { (_, list) -> list.sumOf { it.amount.minor } }

    fun recovered(paymentId: String): Money = Money(byPayment[paymentId] ?: 0)

    fun used(incomeId: String): Money = Money(byIncome[incomeId] ?: 0)

    /** Spending as personal cost, and income without what settled a payment. */
    fun net(slice: LedgerSlice): LedgerSlice {
        if (counted.isEmpty()) return slice
        return slice.copy(
            entries = slice.entries.map { e ->
                val back = recovered(e.id).coerceAtMost(e.amount)
                if (back.isZero) e else e.copy(amount = e.amount - back, recovered = back)
            },
            incoming = slice.incoming.mapNotNull { e ->
                val left = (e.amount - used(e.id)).coerceAtLeast(Money.ZERO)
                if (left == e.amount) e else e.copy(amount = left).takeIf { !left.isZero }
            },
        )
    }

    /** The same rule for the ledger rows chat reads: a payment at its cost; income that fully settled one is left out. */
    fun net(entries: List<LedgerEntry>): List<LedgerEntry> = if (counted.isEmpty()) entries else entries.mapNotNull(::net)

    fun net(entry: LedgerEntry): LedgerEntry? {
        val txn = entry.txn
        val taken = if (txn.direction == "out") recovered(txn.id) else used(txn.id)
        if (taken.isZero) return entry
        val left = (txn.amount - taken).coerceAtLeast(Money.ZERO)
        return entry.copy(txn = txn.copy(amount = left)).takeIf { txn.direction == "out" || !left.isZero }
    }

    companion object {
        fun of(links: List<LinkedMoney>): Recoveries {
            val fromLeft = mutableMapOf<String, Long>()
            val toLeft = mutableMapOf<String, Long>()
            val counted = links.filter { it.kind != LinkKind.SPLIT_SHARE }.mapNotNull { link ->
                val from = fromLeft.getOrPut(link.back.id) { link.back.amount.minor }
                val to = toLeft.getOrPut(link.spent.id) { link.spent.amount.minor }
                val amount = minOf(link.amount.minor, from, to)
                if (amount <= 0) return@mapNotNull null
                fromLeft[link.back.id] = from - amount
                toLeft[link.spent.id] = to - amount
                link.copy(amount = Money(amount))
            }
            return Recoveries(counted)
        }
    }
}
