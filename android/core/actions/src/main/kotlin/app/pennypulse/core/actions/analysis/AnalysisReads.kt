package app.pennypulse.core.actions.analysis

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.analysis.AnalysisSnapshot
import app.pennypulse.domain.analysis.CategoryShare
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.AnalysisReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import kotlinx.coroutines.flow.first

/*
 * Read actions for chat (P8 part G, LLD 04 §5). No screen calls them (S1-C2). Each takes one look at the Analysis port and computes its
 * conclusion here, so a model explains a result instead of doing sums (App Computes, AI Explains). Transfers are never counted: the
 * Analysis port already leaves them out.
 */

private fun read(
    name: ActionName,
    vararg fields: Pair<String, Sensitivity>,
) = ActionSpec(name, ActionKind.READ, FeatureKey.READS_BASIC, lockSafe = false, outputFields = fields.map { OutputField(it.first, it.second) })

private suspend fun <O> AnalysisReader.once(
    periodId: String,
    report: (AnalysisSnapshot) -> O,
): PennyResult<O> = observe(periodId).first()?.let { PennyResult.Ok(report(it.snapshot)) } ?: PennyResult.Err(PennyError.NotFound)

/** A category given by id or by name (any case), as a person or a model would name it. */
private fun List<CategoryShare>.find(category: String): CategoryShare? =
    firstOrNull { it.key == category } ?: firstOrNull { it.name.equals(category.trim(), ignoreCase = true) }

/** What was spent: the whole period, or one category ([category] by id or name; a category with no spend is zero). */
data class SpendingQuery(val periodId: String, val category: String? = null)

data class SpendingReport(val category: String?, val spent: Money)

class GetSpendingAction(private val analysis: AnalysisReader) : Action<SpendingQuery, SpendingReport> {
    override val spec = read(NAME, "category" to Sensitivity.PUBLIC, "spent" to Sensitivity.PUBLIC)

    override suspend fun run(
        input: SpendingQuery,
        ctx: ActionContext,
    ): PennyResult<SpendingReport> =
        analysis.once(input.periodId) { s ->
            if (input.category == null) {
                SpendingReport(null, s.expense)
            } else {
                val share = s.expenseRollup.shares.find(input.category)
                SpendingReport(share?.name ?: input.category, share?.amount ?: Money.ZERO)
            }
        }

    companion object {
        val NAME = ActionName("get_spending")
    }
}

/** Income received in the period, in total and per income category. Income is CORE: it never leaves the phone as a figure. */
data class IncomeReport(val total: Money, val categories: List<Pair<String, Money>>)

class GetIncomeAction(private val analysis: AnalysisReader) : Action<String, IncomeReport> {
    override val spec = read(NAME, "total" to Sensitivity.CORE, "categories" to Sensitivity.CORE)

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<IncomeReport> = analysis.once(input) { s -> IncomeReport(s.income, s.incomeRollup.shares.map { it.name to it.amount }) }

    companion object {
        val NAME = ActionName("get_income")
    }
}

/** The [count] biggest spending categories (1 to [MAX_TOP]). */
data class TopCategoriesQuery(val periodId: String, val count: Int = 3)

/** One ranked category: amount and its share of all spending in hundredths of a percent. */
data class RankedCategory(val name: String, val spent: Money, val shareHundredths: Int)

class TopCategoriesAction(private val analysis: AnalysisReader) : Action<TopCategoriesQuery, List<RankedCategory>> {
    override val spec = read(NAME, "categories" to Sensitivity.PUBLIC)

    override suspend fun run(
        input: TopCategoriesQuery,
        ctx: ActionContext,
    ): PennyResult<List<RankedCategory>> =
        analysis.once(input.periodId) { s ->
            s.expenseRollup.shares.take(input.count.coerceIn(1, MAX_TOP)).map { RankedCategory(it.name, it.amount, it.hundredths) }
        }

    companion object {
        val NAME = ActionName("top_categories")
        const val MAX_TOP = 20
    }
}

/** Spending in [periodB] against [periodA]: everything, or one category. */
data class CompareQuery(val periodA: String, val periodB: String, val category: String? = null)

enum class Trend { UP, DOWN, SAME }

/** [changeTenths] is B against A in tenths of a percent; null when A is zero (no base to compare against). */
data class Comparison(val category: String?, val spentA: Money, val spentB: Money, val change: Money, val changeTenths: Int?, val trend: Trend)

class CompareMonthsAction(private val analysis: AnalysisReader) : Action<CompareQuery, Comparison> {
    override val spec =
        read(
            NAME,
            "category" to Sensitivity.PUBLIC,
            "spent_a" to Sensitivity.PUBLIC,
            "spent_b" to Sensitivity.PUBLIC,
            "change" to Sensitivity.PUBLIC,
            "change_pct" to Sensitivity.PUBLIC,
            "trend" to Sensitivity.PUBLIC,
        )

    override suspend fun run(
        input: CompareQuery,
        ctx: ActionContext,
    ): PennyResult<Comparison> {
        val spending = GetSpendingAction(analysis)
        val a = spending.run(SpendingQuery(input.periodA, input.category), ctx)
        val b = spending.run(SpendingQuery(input.periodB, input.category), ctx)
        if (a !is PennyResult.Ok) return a as PennyResult.Err
        if (b !is PennyResult.Ok) return b as PennyResult.Err
        val change = b.value.spent - a.value.spent
        val base = a.value.spent.minor
        val tenths = if (base > 0) Math.toIntExact(Math.floorDiv(Math.multiplyExact(change.minor, TENTHS), base)) else null
        val trend =
            when {
                change.minor > 0 -> Trend.UP
                change.minor < 0 -> Trend.DOWN
                else -> Trend.SAME
            }
        return PennyResult.Ok(Comparison(b.value.category ?: a.value.category, a.value.spent, b.value.spent, change, tenths, trend))
    }

    companion object {
        val NAME = ActionName("compare_months")
        private const val TENTHS = 1_000L
    }
}

/** Income minus spending. The amount is CORE; the ratio of income kept is PUBLIC (null when there was no income). */
data class SavingsReport(val saved: Money, val savedOfIncome: Percent?)

class SavingsThisMonthAction(private val analysis: AnalysisReader) : Action<String, SavingsReport> {
    override val spec = read(NAME, "saved" to Sensitivity.CORE, "saved_of_income" to Sensitivity.PUBLIC)

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<SavingsReport> =
        analysis.once(input) { s ->
            val saved = s.total
            val ratio = if (s.income.minor > 0) Percent(Math.toIntExact(Math.floorDiv(Math.multiplyExact(saved.minor, TENTHS), s.income.minor))) else null
            SavingsReport(saved, ratio)
        }

    companion object {
        val NAME = ActionName("savings_this_month")
        private const val TENTHS = 1_000L
    }
}
