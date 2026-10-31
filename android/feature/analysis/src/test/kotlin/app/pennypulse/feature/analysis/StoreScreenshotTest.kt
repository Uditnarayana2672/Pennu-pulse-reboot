package app.pennypulse.feature.analysis

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.data.analysis.AnalysisData
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.analysis.AccountTotal
import app.pennypulse.domain.analysis.AnalysisMath
import app.pennypulse.domain.analysis.AnalysisSnapshot
import app.pennypulse.domain.analysis.CategoryTotal
import app.pennypulse.domain.analysis.DayTotal
import app.pennypulse.domain.analysis.Label
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Play Store capture at 3x (1170x2532), written to build/store. Unlike AnalysisFixtures, this uses the seed scenario's real
 * category and account names, and its totals match Home, Budget and Records: ₹17,823 spent and ₹26,250 earned by 11 Aug.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class StoreScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val today = LocalDate.parse("2026-08-11")
    private val period = PeriodSpan("p", LocalDate.parse("2026-07-28"), LocalDate.parse("2026-08-27"))
    private val categories = (DevData.expenseCategories + DevData.incomeCategories).associate { it.category.templateKey to it.category }
    private val accounts = mapOf(
        "hdfc" to Label("HDFC", "tabler:building-bank"),
        "icici" to Label("ICICI", "tabler:building-bank"),
        "cash" to Label("Cash", "tabler:cash"),
        "upi" to Label("UPI wallet", "tabler:device-mobile"),
    )

    private fun category(key: String?) = categories[key]?.let { Label(it.name, it.icon) } ?: Label("", "tabler:dots")
    private fun account(id: String?) = accounts[id] ?: Label("", "tabler:dots")
    private fun day(date: String, rupees: Long) = DayTotal(LocalDate.parse(date), Money.rupees(rupees))

    private val expenses = listOf(
        CategoryTotal("rent_housing", Money.rupees(5_900)),
        CategoryTotal("groceries", Money.rupees(3_220)),
        CategoryTotal("food", Money.rupees(2_530)),
        CategoryTotal("shopping", Money.rupees(1_450)),
        CategoryTotal("transport", Money.rupees(1_314)),
        CategoryTotal("entertainment", Money.rupees(1_199)),
        CategoryTotal("bills", Money.rupees(1_180)),
        CategoryTotal("personal_care", Money.rupees(580)),
        CategoryTotal("health", Money.rupees(450)),
    )
    private val incomes = listOf(CategoryTotal("salary", Money.rupees(26_250)))

    // 14 logged days of 15 so far (Records: "logged on 14 of 15 days"); 6–10 Aug match the Records day totals.
    private val expenseDays = listOf(
        day("2026-07-28", 5_900), day("2026-07-29", 640), day("2026-07-30", 1_180), day("2026-07-31", 315),
        day("2026-08-01", 1_264), day("2026-08-02", 860), day("2026-08-03", 2_100), day("2026-08-04", 545),
        day("2026-08-05", 600), day("2026-08-06", 719), day("2026-08-07", 1_120), day("2026-08-08", 1_710),
        day("2026-08-09", 420), day("2026-08-10", 450),
    )

    private fun data(): AnalysisData {
        val snapshot = AnalysisSnapshot(
            period = period,
            expense = Money(expenses.sumOf { it.amount.minor }),
            income = Money(incomes.sumOf { it.amount.minor }),
            accountRows = AnalysisMath.accountRows(
                listOf(
                    AccountTotal("hdfc", Money.rupees(13_563), Money.rupees(26_250)),
                    AccountTotal("icici", Money.rupees(3_120), Money.ZERO),
                    AccountTotal("cash", Money.rupees(640), Money.ZERO),
                    AccountTotal("upi", Money.rupees(500), Money.ZERO),
                ),
                ::account,
            ),
            expenseRollup = AnalysisMath.rollup(expenses, ::category),
            incomeRollup = AnalysisMath.rollup(incomes, ::category),
            expenseDaily = AnalysisMath.daily(period, expenseDays),
            incomeDaily = AnalysisMath.daily(period, listOf(day("2026-07-28", 26_250))),
        )
        return AnalysisData(period, hasPrevious = true, hasNext = true, snapshot = snapshot)
    }

    private fun shoot(name: String, pane: AnalysisPane) {
        rule.setContent { PhoneFrame { AnalysisContent(AnalysisUiState(AnalysisLoad.Ready(data()), pane), today, AnalysisActions()) } }
        rule.onRoot().captureRoboImage("build/store/$name.png")
    }

    @Test fun expenseOverview() = shoot("analysis-overview", AnalysisPane.EXPENSE_OVERVIEW)

    @Test fun expenseFlow() = shoot("analysis-flow", AnalysisPane.EXPENSE_FLOW)
}
