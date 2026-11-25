package app.pennypulse.core.actions.records

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.math.BigInteger
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class LedgerRange(val from: LocalDate, val to: LocalDate) {
    init {
        require(from <= to)
    }

    val durationDays: Long get() = ChronoUnit.DAYS.between(from, to) + 1
}

sealed interface LedgerDate {
    data class Range(val range: LedgerRange) : LedgerDate

    data class Between(val from: LedgerDate, val to: LedgerDate) : LedgerDate

    data object ThisPeriod : LedgerDate

    data object LastPeriod : LedgerDate

    data class Period(val id: String) : LedgerDate
}

enum class LedgerDirection { EXPENSE, INCOME, TRANSFER, ALL }

enum class LedgerGroup { NONE, DAY, WEEK, MONTH, PERIOD, CATEGORY, ACCOUNT, WEEKDAY, NOTE_WORD }

enum class LedgerMeasure { SUM, COUNT, AVG, MAX, MIN, SHARE }

enum class LedgerCompare { NONE, PREVIOUS_PERIOD, SAME_POINT_LAST_PERIOD, SAME_PERIOD_LAST_YEAR }

/** Only resolved dates, amounts and on-device ids reach the action. */
data class LedgerQuery(
    val today: LocalDate,
    val date: LedgerDate = LedgerDate.ThisPeriod,
    val weekdays: Set<DayOfWeek> = emptySet(),
    val direction: LedgerDirection = LedgerDirection.EXPENSE,
    val categories: Set<String> = emptySet(),
    val accounts: Set<String> = emptySet(),
    val words: String? = null,
    val amountMin: Money? = null,
    val amountMax: Money? = null,
    val groupBy: LedgerGroup = LedgerGroup.NONE,
    val measure: LedgerMeasure = LedgerMeasure.SUM,
    val top: Int = MAX_ROWS,
    val compare: LedgerCompare = LedgerCompare.NONE,
    val includeReview: Boolean = false,
) {
    companion object {
        const val MAX_ROWS = 10
    }
}

/** Money is in minor units. Shares use 10,000 basis points for 100%. */
data class LedgerValue(val amount: Money? = null, val count: Int? = null, val share: Int? = null)

data class LedgerRow(
    val key: String,
    val value: LedgerValue,
    val count: Int,
    val share: Int?,
    val entry: LedgerEntry? = null,
    val accountId: String? = null,
    val categoryId: String? = null,
)

data class LedgerComparison(val range: LedgerRange, val previous: LedgerValue, val changeHundredths: Long?)

data class LedgerReport(
    val total: LedgerValue,
    val count: Int,
    val rows: List<LedgerRow>,
    val comparison: LedgerComparison?,
    val range: LedgerRange?,
    val historyStarts: LocalDate?,
    val excludedTransfers: Int,
    val excludedReview: Int,
    val groupBy: LedgerGroup,
    val compareRequested: Boolean,
    val rowCount: Int = rows.size,
) {
    val rowsTruncated: Boolean get() = rowCount > rows.size
}

class QueryLedgerAction(private val reader: LedgerReader) : Action<LedgerQuery, LedgerReport> {
    override val spec = ledgerSpec(
        NAME,
        "total" to Sensitivity.CORE, "count" to Sensitivity.PUBLIC, "key" to Sensitivity.PUBLIC,
        "account_key" to Sensitivity.CORE, "note_word" to Sensitivity.NOTE,
        "value" to Sensitivity.CORE, "share" to Sensitivity.PUBLIC, "previous" to Sensitivity.CORE,
        "change" to Sensitivity.PUBLIC, "range" to Sensitivity.PUBLIC, "history_starts" to Sensitivity.PUBLIC,
        "excluded_transfers" to Sensitivity.PUBLIC, "excluded_review" to Sensitivity.PUBLIC, "rows_truncated" to Sensitivity.PUBLIC,
        *ENTRY_FIELDS,
    )

    override suspend fun run(input: LedgerQuery, ctx: ActionContext): PennyResult<LedgerReport> {
        if (input.top !in 1..LedgerQuery.MAX_ROWS) return invalid("top")
        if (input.amountMin != null && input.amountMax != null && input.amountMin.minor > input.amountMax.minor) return invalid("amount_max")
        val history = reader.history()
        val fullRange = input.date.resolve(history.periods, input.today)
        if (fullRange == null && input.date is LedgerDate.Period) return invalid("date")
        if (fullRange == null && input.date is LedgerDate.Between) return invalid("to")
        val requested = if (
            input.compare == LedgerCompare.SAME_POINT_LAST_PERIOD && fullRange != null && input.today in fullRange.from..fullRange.to
        ) {
            LedgerRange(fullRange.from, input.today)
        } else {
            fullRange
        }
        val range = requested?.clamp(history.firstEntry)
        val selected = range?.let { select(it, input) } ?: Selection()
        val denominator = selected.entries.sumOf { it.txn.amount.minor }
        val rows = buildRows(selected.entries, input, denominator)
        val total = measure(selected.entries, input.measure, denominator)
        val baseline = requested?.let { comparisonRange(it, history.periods, input) }?.clamp(history.firstEntry)
        val comparison = baseline?.let {
            val entries = select(it, input).entries
            if (entries.isEmpty()) {
                null
            } else {
                val previous = measure(entries, input.measure, entries.sumOf { entry -> entry.txn.amount.minor })
                val percentChange = if (range?.durationDays == it.durationDays) change(total, previous) else null
                LedgerComparison(it, previous, percentChange)
            }
        }
        return PennyResult.Ok(
            LedgerReport(
                total, selected.entries.size, rows.take(input.top), comparison, range,
                history.firstEntry?.takeIf { requested != null && requested.from < it },
                selected.transfers, selected.review, input.groupBy, input.compare != LedgerCompare.NONE, rows.size,
            ),
        )
    }

    private suspend fun select(range: LedgerRange, query: LedgerQuery): Selection {
        val scoped = reader.entries(range.from, range.to).filter { (it.txn.direction != "out" || !it.txn.isExcluded) && matches(it, query) }
        val matchingDirection = scoped.filter { includes(it.txn.direction, query.direction) }
        val excludedReview = if (query.includeReview) 0 else matchingDirection.count { it.needsReview }
        return Selection(
            matchingDirection.filter { query.includeReview || !it.needsReview },
            if (query.direction == LedgerDirection.ALL || query.direction == LedgerDirection.TRANSFER) 0 else scoped.count { it.txn.direction == "transfer" },
            excludedReview,
        )
    }

    private fun matches(entry: LedgerEntry, query: LedgerQuery): Boolean {
        val txn = entry.txn
        val needle = query.words?.trim()?.takeIf { it.isNotEmpty() }
        return (query.weekdays.isEmpty() || txn.occurredOn.dayOfWeek in query.weekdays) &&
            (query.categories.isEmpty() || txn.categoryId in query.categories) &&
            (query.accounts.isEmpty() || txn.accountId in query.accounts || entry.peerAccountId in query.accounts) &&
            (query.amountMin == null || txn.amount.minor >= query.amountMin.minor) &&
            (query.amountMax == null || txn.amount.minor <= query.amountMax.minor) &&
            (needle == null || txn.matchesSearch(needle))
    }

    private fun buildRows(entries: List<LedgerEntry>, query: LedgerQuery, denominator: Long): List<LedgerRow> =
        if (query.groupBy == LedgerGroup.NONE) {
            entries.sortedWith(
                compareByDescending<LedgerEntry> { it.txn.amount.minor }.thenByDescending { it.txn.createdAt }.thenBy { it.txn.id },
            ).map { LedgerRow(it.txn.id, measure(listOf(it), query.measure, denominator), 1, share(it.txn.amount.minor, denominator), it) }
        } else {
            val groups = linkedMapOf<String, MutableList<LedgerEntry>>()
            for (entry in entries) {
                keys(entry, query.groupBy).forEach { groups.getOrPut(it) { mutableListOf() }.add(entry) }
            }
            groups.map { (key, group) ->
                val txn = group.first().txn
                val accountId = txn.accountId.takeIf { query.groupBy == LedgerGroup.ACCOUNT }
                val categoryId = txn.categoryId.takeIf { query.groupBy == LedgerGroup.CATEGORY }
                val label = when (query.groupBy) {
                    LedgerGroup.ACCOUNT -> txn.accountName ?: "No account"
                    LedgerGroup.CATEGORY -> txn.categoryName ?: "No category"
                    else -> key
                }
                LedgerRow(
                    label,
                    measure(group, query.measure, denominator),
                    group.size,
                    share(group.sumOf { it.txn.amount.minor }, denominator),
                    accountId = accountId,
                    categoryId = categoryId,
                )
            }.sortedWith(compareByDescending<LedgerRow> { it.value.scalar() ?: 0L }.thenBy { it.key }.thenBy { it.categoryId ?: it.accountId })
        }

    private fun keys(entry: LedgerEntry, group: LedgerGroup): Set<String> {
        val txn = entry.txn
        val date = txn.occurredOn
        return when (group) {
            LedgerGroup.NONE -> setOf(txn.id)
            LedgerGroup.DAY -> setOf(date.toString())
            LedgerGroup.WEEK -> setOf(date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString())
            LedgerGroup.MONTH -> setOf(YearMonth.from(date).toString())
            LedgerGroup.PERIOD -> setOf(entry.periodId ?: "No budget period")
            LedgerGroup.CATEGORY -> setOf(txn.categoryId.orEmpty())
            LedgerGroup.ACCOUNT -> setOf(txn.accountId.orEmpty())
            LedgerGroup.WEEKDAY -> setOf(date.dayOfWeek.name.lowercase())
            LedgerGroup.NOTE_WORD -> NOTE_WORD.findAll(txn.note.orEmpty().lowercase()).map { it.value }.toSet()
        }
    }

    private fun comparisonRange(range: LedgerRange, periods: List<PeriodSpan>, query: LedgerQuery): LedgerRange? {
        if (query.compare == LedgerCompare.NONE) return null
        if (query.compare == LedgerCompare.PREVIOUS_PERIOD && periods.none { it.range() == range }) {
            return LedgerRange(range.from.minusDays(range.durationDays), range.from.minusDays(1))
        }
        val anchorDate = minOf(range.to, query.today)
        val anchor = periods.firstOrNull { anchorDate in it } ?: return null
        val prior = periods.lastOrNull { it.endsOn < anchor.startsOn }
        return when (query.compare) {
            LedgerCompare.NONE -> null
            LedgerCompare.PREVIOUS_PERIOD -> prior?.range()
            LedgerCompare.SAME_POINT_LAST_PERIOD -> prior?.let {
                val elapsed = ChronoUnit.DAYS.between(anchor.startsOn, anchorDate)
                LedgerRange(it.startsOn, minOf(it.endsOn, it.startsOn.plusDays(elapsed)))
            }
            LedgerCompare.SAME_PERIOD_LAST_YEAR -> periods.firstOrNull { anchor.startsOn.minusYears(1) in it }?.range()
        }
    }

    companion object {
        val NAME = ActionName("query_ledger")
        private val NOTE_WORD = Regex("""[\p{L}\p{M}\p{N}]+""")
    }
}

class GetEntryAction(private val reader: LedgerReader) : Action<String, LedgerEntry> {
    override val spec = ledgerSpec(NAME, *ENTRY_FIELDS)

    override suspend fun run(input: String, ctx: ActionContext): PennyResult<LedgerEntry> =
        reader.entry(input)?.let { PennyResult.Ok(it) } ?: PennyResult.Err(PennyError.NotFound)

    companion object {
        val NAME = ActionName("get_entry")
    }
}

private data class Selection(val entries: List<LedgerEntry> = emptyList(), val transfers: Int = 0, val review: Int = 0)

private fun includes(direction: String, filter: LedgerDirection): Boolean = when (filter) {
    LedgerDirection.EXPENSE -> direction == "out"
    LedgerDirection.INCOME -> direction == "in"
    LedgerDirection.TRANSFER -> direction == "transfer"
    LedgerDirection.ALL -> true
}

private fun LedgerDate.resolve(periods: List<PeriodSpan>, today: LocalDate): LedgerRange? = when (this) {
    is LedgerDate.Range -> range
    is LedgerDate.Period -> periods.firstOrNull { it.id == id }?.range()
    LedgerDate.ThisPeriod -> periods.firstOrNull { today in it }?.range()
    LedgerDate.LastPeriod -> periods.lastOrNull { it.endsOn < today }?.range()
    is LedgerDate.Between -> {
        val start = from.resolve(periods, today)?.from
        val end = to.resolve(periods, today)?.to
        if (start != null && end != null && start <= end) LedgerRange(start, end) else null
    }
}

private fun PeriodSpan.range() = LedgerRange(startsOn, endsOn)

private fun LedgerRange.clamp(first: LocalDate?): LedgerRange? =
    when {
        first == null -> this
        first > to -> null
        else -> LedgerRange(maxOf(from, first), to)
    }

private fun measure(entries: List<LedgerEntry>, kind: LedgerMeasure, denominator: Long): LedgerValue = when (kind) {
    LedgerMeasure.COUNT -> LedgerValue(count = entries.size)
    LedgerMeasure.SHARE -> LedgerValue(share = share(entries.sumOf { it.txn.amount.minor }, denominator))
    else -> LedgerValue(
        amount = Money(
            when (kind) {
                LedgerMeasure.SUM -> entries.sumOf { it.txn.amount.minor }
                LedgerMeasure.AVG -> if (entries.isEmpty()) 0L else entries.sumOf { it.txn.amount.minor } / entries.size
                LedgerMeasure.MAX -> entries.maxOfOrNull { it.txn.amount.minor } ?: 0L
                LedgerMeasure.MIN -> entries.minOfOrNull { it.txn.amount.minor } ?: 0L
                LedgerMeasure.COUNT, LedgerMeasure.SHARE -> error("Not a money measure")
            },
        ),
    )
}

private fun LedgerValue.scalar(): Long? = amount?.minor ?: count?.toLong() ?: share?.toLong()

private fun share(part: Long, total: Long): Int? = ratio(BigInteger.valueOf(part), total)?.toInt()

private fun change(current: LedgerValue, previous: LedgerValue): Long? {
    val before = previous.scalar() ?: return null
    val after = current.scalar() ?: return null
    return ratio(BigInteger.valueOf(after) - BigInteger.valueOf(before), before)
}

private fun ratio(part: BigInteger, total: Long): Long? =
    if (total == 0L) {
        null
    } else {
        (part * BigInteger.valueOf(10_000) / BigInteger.valueOf(total))
            .coerceIn(BigInteger.valueOf(Long.MIN_VALUE), BigInteger.valueOf(Long.MAX_VALUE)).toLong()
    }

private fun invalid(field: String) = PennyResult.Err(PennyError.Validation(mapOf(field to "invalid_ledger_argument")))

private fun ledgerSpec(name: ActionName, vararg fields: Pair<String, Sensitivity>) =
    ActionSpec(name, ActionKind.READ, FeatureKey.READS_BASIC, lockSafe = false, outputFields = fields.map { OutputField(it.first, it.second) })

private val ENTRY_FIELDS = arrayOf(
    "id" to Sensitivity.PUBLIC, "date" to Sensitivity.PUBLIC, "direction" to Sensitivity.PUBLIC,
    "amount" to Sensitivity.CORE, "category" to Sensitivity.PUBLIC, "category_id" to Sensitivity.PUBLIC,
    "note" to Sensitivity.NOTE, "account" to Sensitivity.CORE, "peer_account" to Sensitivity.CORE,
    "period" to Sensitivity.PUBLIC, "needs_review" to Sensitivity.PUBLIC,
    "source" to Sensitivity.PUBLIC, "bucket" to Sensitivity.PUBLIC, "excluded" to Sensitivity.PUBLIC, "transfer_role" to Sensitivity.PUBLIC,
)
