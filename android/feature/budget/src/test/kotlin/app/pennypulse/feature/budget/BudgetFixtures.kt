package app.pennypulse.feature.budget

import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.Commitments
import app.pennypulse.domain.budget.BoardLimit
import app.pennypulse.domain.budget.BoardUnbudgeted
import app.pennypulse.domain.budget.BoardView
import app.pennypulse.domain.budget.BudgetBoardBuilder
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate

/** The comp's seed scenario on 2026-08-11 (limits and spend in minor units). Fixture data for tests only. */
object BudgetFixtures {
    private val limits = mapOf(
        "rent_housing" to 590_625L, "groceries" to 288_750L, "transport" to 157_500L, "bills" to 118_125L, "health" to 78_750L,
        "personal_care" to 52_500L, "other" to 26_250L, "food" to 315_000L, "shopping" to 236_250L, "entertainment" to 236_250L,
    )
    private val spent = mapOf(
        "rent_housing" to 590_000L, "bills" to 118_000L, "entertainment" to 119_900L, "food" to 253_000L, "groceries" to 322_000L,
        "health" to 45_000L, "transport" to 120_000L, "personal_care" to 30_000L, "other" to 5_000L, "shopping" to 179_400L,
    )
    val period = PeriodSpan("p1", LocalDate.parse("2026-07-28"), LocalDate.parse("2026-08-27"))
    val asOf: LocalDate = LocalDate.parse("2026-08-11")

    fun board(
        closed: Boolean = false,
        withLimits: Boolean = true,
        carried: Boolean = true,
        income: Long = 2_625_000L,
        pct: BucketPercentages = BucketPercentages(50, 30, 20, 0),
    ): BoardView {
        val cats = DevData.expenseCategories.map { it.category }.filter { it.templateKey in limits.keys }
        val boardLimits = if (withLimits) {
            cats.map {
                BoardLimit(
                    it.id, it.name, it.icon, it.bucket ?: Bucket.NEEDS, it.flexibility ?: 3, Money(limits.getValue(it.templateKey!!)), Money.ZERO,
                    Money(spent.getValue(it.templateKey!!)), RolloverMode.NONE,
                    templateKey = it.templateKey,
                    // As the data layer decides it (BoardQueries): Bills & Utilities is a commitment template, so it is paid / due.
                    fixed = Commitments.isFixed(it.templateKey, it.flexibility ?: 3, hasRecurring = false, BehaviourRules()),
                )
            }
        } else {
            emptyList()
        }
        val unbudgeted = if (withLimits) {
            emptyList()
        } else {
            cats.map {
                BoardUnbudgeted(it.id, it.name, it.icon, Money(spent.getValue(it.templateKey!!)).takeIf { _ -> it.templateKey == "food" } ?: Money.ZERO)
            }
        }
        val model = BudgetBoardBuilder.build(period, asOf, Money(income), pct, boardLimits, unbudgeted, carried)
        return BoardView(period.id, period, closed = closed, isCurrent = !closed, hasPrevious = true, hasNext = !closed, percentages = pct, model = model)
    }

    fun limitForm(exists: Boolean = true, flexibility: Int = 4) = LimitForm(
        categoryId = "food", name = "Food", icon = "tabler:utensils", bucket = Bucket.WANTS, exists = exists, amount = if (exists) "3150" else "",
        rollover = RolloverMode.NONE, rolloverTouched = false, flexibility = flexibility, categoryFlexibility = 4, periodLabel = "28 Jul – 27 Aug",
    )
}
