package app.pennypulse.core.actions.records

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.RecordsReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.rules.RuleLimits
import app.pennypulse.domain.rules.RuleStatsReader
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/*
 * Records reads for the starting workflows (P13 part F, LLD 21 §7.1). Rows come from the Records port, so a transfer shows once and
 * deleted rows never appear. Every row is a [TransactionHit]: amounts and categories PUBLIC, the note NOTE, the account CORE.
 */

private fun rowsSpec(name: ActionName) =
    ActionSpec(
        name,
        ActionKind.READ,
        FeatureKey.READS_BASIC,
        lockSafe = false,
        outputFields =
        listOf(
            OutputField("id", Sensitivity.PUBLIC),
            OutputField("date", Sensitivity.PUBLIC),
            OutputField("direction", Sensitivity.PUBLIC),
            OutputField("amount", Sensitivity.PUBLIC),
            OutputField("category", Sensitivity.PUBLIC),
            OutputField("note", Sensitivity.NOTE),
            OutputField("account", Sensitivity.CORE),
        ),
    )

private fun RecordTxn.hit() = TransactionHit(id, occurredOn, direction, amount, categoryName, note, accountName)

private suspend fun RecordsReader.txns(periodId: String): List<RecordTxn>? = observe(periodId).first()?.model?.days?.flatMap { it.rows }?.map { it.txn }

private fun RecordTxn.inCategory(category: String?): Boolean =
    category == null || categoryId == category || categoryName.equals(category.trim(), ignoreCase = true)

/** The [count] biggest expenses of a period (1 to [MAX]), optionally of one category. [periodId] null is the current period. */
data class BiggestQuery(val periodId: String? = null, val category: String? = null, val count: Int = DEFAULT) {
    companion object {
        const val DEFAULT = 5
        const val MAX = 20
    }
}

/** `biggest_entries` (READ): biggest first; ties keep the newer entry first. */
class BiggestEntriesAction(private val periods: PeriodNavigator, private val records: RecordsReader) : Action<BiggestQuery, List<TransactionHit>> {
    override val spec = rowsSpec(NAME)

    override suspend fun run(
        input: BiggestQuery,
        ctx: ActionContext,
    ): PennyResult<List<TransactionHit>> {
        val txns = records.txns(input.periodId ?: periods.prepareCurrent()) ?: return PennyResult.Err(PennyError.NotFound)
        return PennyResult.Ok(
            txns.filter { it.direction == OUT && !it.isExcluded && it.inCategory(input.category) }
                .sortedWith(compareByDescending<RecordTxn> { it.amount.minor }.thenByDescending { it.createdAt })
                .take(input.count.coerceIn(1, BiggestQuery.MAX))
                .map { it.hit() },
        )
    }

    companion object {
        val NAME = ActionName("biggest_entries")
    }
}

/**
 * `unusual_entries` (READ): expenses of a period that the mistake check's category rule would call extreme (LLD 06 §3, rule D): at
 * least `categoryOutlierTimes` times the category's median and `outlierSpreads` spreads above it, once the category has
 * `categoryOutlierMinEntries` entries. Nothing is unusual before then (cold start). Biggest first. Input: period id, null for current.
 */
class UnusualEntriesAction(
    private val periods: PeriodNavigator,
    private val records: RecordsReader,
    private val stats: RuleStatsReader,
    private val limits: RuleLimits,
) : Action<String?, List<TransactionHit>> {
    override val spec = rowsSpec(NAME)

    override suspend fun run(
        input: String?,
        ctx: ActionContext,
    ): PennyResult<List<TransactionHit>> {
        val txns = records.txns(input ?: periods.prepareCurrent()) ?: return PennyResult.Err(PennyError.NotFound)
        val l = limits.mistakeCheck()
        val unusual = txns.filter { it.direction == OUT && !it.isExcluded }.filter { t ->
            val category = t.categoryId ?: return@filter false
            val stat = stats.categoryAmount(category) ?: return@filter false
            stat.count >= l.categoryOutlierMinEntries &&
                t.amount.minor >= stat.medianMinor * l.categoryOutlierTimes &&
                t.amount.minor - stat.medianMinor >= stat.spreadMinor * l.outlierSpreads
        }
        return PennyResult.Ok(unusual.sortedByDescending { it.amount.minor }.map { it.hit() })
    }

    companion object {
        val NAME = ActionName("unusual_entries")
    }
}

/** A period's days with nothing logged. [checkedFrom] is the first logged day of the period; days before it are not gaps. */
data class LoggingGaps(val gaps: List<LocalDate>, val checkedFrom: LocalDate?, val checkedTo: LocalDate?, val loggedDays: Int)

/**
 * `logging_gaps` (READ): days from the period's first logged day up to yesterday (today is not over) on which no entry happened.
 * All PUBLIC. Input: period id, null for current.
 */
class LoggingGapsAction(private val periods: PeriodNavigator, private val records: RecordsReader, private val clock: Clock) : Action<String?, LoggingGaps> {
    override val spec =
        ActionSpec(
            NAME,
            ActionKind.READ,
            FeatureKey.READS_BASIC,
            lockSafe = false,
            outputFields = listOf(
                OutputField("gaps", Sensitivity.PUBLIC),
                OutputField("checked_from", Sensitivity.PUBLIC),
                OutputField("checked_to", Sensitivity.PUBLIC),
                OutputField("logged_days", Sensitivity.PUBLIC),
            ),
        )

    override suspend fun run(
        input: String?,
        ctx: ActionContext,
    ): PennyResult<LoggingGaps> {
        val view = records.observe(input ?: periods.prepareCurrent()).first() ?: return PennyResult.Err(PennyError.NotFound)
        val logged = view.model.days.map { it.date }.toSet()
        val first = logged.minOrNull()
        val last = minOf(view.span.endsOn, LocalDate.now(clock).minusDays(1))
        if (first == null || last.isBefore(first)) return PennyResult.Ok(LoggingGaps(emptyList(), first, null, logged.size))
        val gaps = generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.filter { it !in logged }.toList()
        return PennyResult.Ok(LoggingGaps(gaps, first, last, logged.size))
    }

    companion object {
        val NAME = ActionName("logging_gaps")
    }
}

/**
 * `last_entries` (READ): the [count] most recently saved entries (1 to [BiggestQuery.MAX]), newest first, from the current period and
 * the one before it (so "the last one" still works on the first day of a period). Used to find what "change the last one" means.
 */
class LastEntriesAction(private val periods: PeriodNavigator, private val records: RecordsReader) : Action<Int, List<TransactionHit>> {
    override val spec = rowsSpec(NAME)

    override suspend fun run(
        input: Int,
        ctx: ActionContext,
    ): PennyResult<List<TransactionHit>> {
        val current = periods.prepareCurrent()
        val ids = listOfNotNull(current, periods.previousPeriodId(current))
        val txns = ids.flatMap { records.txns(it).orEmpty() }
        return PennyResult.Ok(txns.sortedByDescending { it.createdAt }.take(input.coerceIn(1, BiggestQuery.MAX)).map { it.hit() })
    }

    companion object {
        val NAME = ActionName("last_entries")
    }
}

private const val OUT = "out"
