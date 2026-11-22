package app.pennypulse.core.actions.budget

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.budget.PaceCalculator
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.BudgetBoardReader
import app.pennypulse.domain.port.HomeReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/*
 * Budget reads for the starting workflows (P13 part F, LLD 21 §7.1). Each computes its conclusion here so a model explains a result
 * and never does the sums (LLD 04 §5).
 */

private fun read(
    name: ActionName,
    vararg fields: Pair<String, Sensitivity>,
) = ActionSpec(name, ActionKind.READ, FeatureKey.READS_BASIC, lockSafe = false, outputFields = fields.map { OutputField(it.first, it.second) })

/** Can [amount] be spent today? Null asks only for today's figure. */
data class SafeToSpendQuery(val amount: Money? = null)

/** Where an amount lands against today's safe-to-spend (LLD 21 §10.5 `can_i_spend`). */
enum class SpendBand { WITHIN_TODAY, OVER_TODAY }

/**
 * Today's safe-to-spend from the Home rule (S-HO-1). [today] is what Home shows, [leftToday] that minus flexible spend logged today
 * (negative once overspent), [ahead] positive when ahead of pace. [band] answers [SafeToSpendQuery.amount].
 */
data class SafeToSpendReport(val today: Money, val leftToday: Money, val spentToday: Money, val ahead: Money, val band: SpendBand?)

/** `safe_to_spend` (READ): spendable money is CORE (LLD 04 §2, placeholder SPENDABLE). Not found when no budget is set. */
class SafeToSpendAction(private val home: HomeReader) : Action<SafeToSpendQuery, SafeToSpendReport> {
    override val spec = read(
        NAME,
        "today" to Sensitivity.CORE,
        "left_today" to Sensitivity.CORE,
        "spent_today" to Sensitivity.PUBLIC,
        "ahead" to Sensitivity.CORE,
        "band" to Sensitivity.PUBLIC,
    )

    override suspend fun run(
        input: SafeToSpendQuery,
        ctx: ActionContext,
    ): PennyResult<SafeToSpendReport> {
        val safe = home.observe().first().model?.safe ?: return PennyResult.Err(PennyError.NotFound)
        val band = input.amount?.let { if (it.minor <= safe.leftToday.minor) SpendBand.WITHIN_TODAY else SpendBand.OVER_TODAY }
        return PennyResult.Ok(SafeToSpendReport(safe.displayed, safe.leftToday, safe.spentToday, safe.ahead, band))
    }

    companion object {
        val NAME = ActionName("safe_to_spend")
    }
}

/**
 * Days in the period ([total]), days gone ([elapsed], today included) and days left ([left], today included), as the budget pace
 * counts them (S-BU-6). [budgetLeft] is what the limits still allow in total, [perDayLeft] that over the days left (whole paise,
 * rounded down; zero once nothing is left). Both are zero when no limit is set.
 */
data class DaysLeftReport(
    val startsOn: LocalDate,
    val endsOn: LocalDate,
    val total: Int,
    val elapsed: Int,
    val left: Int,
    val budgetLeft: Money,
    val perDayLeft: Money,
)

/** `days_left_in_period` (READ): all PUBLIC (limits and spend are). Input: the period id, null for the current one. */
class DaysLeftInPeriodAction(private val periods: PeriodNavigator, private val board: BudgetBoardReader, private val clock: Clock) :
    Action<String?, DaysLeftReport> {
    override val spec =
        read(
            NAME,
            "starts_on" to Sensitivity.PUBLIC,
            "ends_on" to Sensitivity.PUBLIC,
            "total" to Sensitivity.PUBLIC,
            "elapsed" to Sensitivity.PUBLIC,
            "left" to Sensitivity.PUBLIC,
            "budget_left" to Sensitivity.PUBLIC,
            "per_day_left" to Sensitivity.PUBLIC,
        )

    override suspend fun run(
        input: String?,
        ctx: ActionContext,
    ): PennyResult<DaysLeftReport> {
        val view = board.observeBoard(input ?: periods.prepareCurrent()).first() ?: return PennyResult.Err(PennyError.NotFound)
        val c = PaceCalculator.clock(view.span, LocalDate.now(clock))
        val left = view.model.rows.sumOf { maxOf(0L, it.figures.remaining.minor) }
        val perDay = if (c.remaining > 0) left / c.remaining else 0L
        return PennyResult.Ok(DaysLeftReport(view.span.startsOn, view.span.endsOn, c.daysInPeriod, c.elapsed, c.remaining, Money(left), Money(perDay)))
    }

    companion object {
        val NAME = ActionName("days_left_in_period")
    }
}
