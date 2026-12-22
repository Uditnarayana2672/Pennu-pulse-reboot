package app.pennypulse.feature.analysis

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The five panes in the dark default, the cream theme and Lilac, plus the empty period. Recorded to src/test/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class AnalysisScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(name: String, theme: ThemeId, state: AnalysisUiState) {
        rule.setContent { PhoneFrame { PennyTheme(theme) { AnalysisContent(state, AnalysisFixtures.today, AnalysisActions()) } } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun midnightAccount() = shoot("analysis-account-midnight", ThemeId.MIDNIGHT, AnalysisFixtures.ready(AnalysisPane.ACCOUNT))

    @Test fun midnightExpenseOverview() = shoot("analysis-expense_overview-midnight", ThemeId.MIDNIGHT, AnalysisFixtures.ready(AnalysisPane.EXPENSE_OVERVIEW))

    @Test fun midnightExpenseFlow() = shoot("analysis-expense_flow-midnight", ThemeId.MIDNIGHT, AnalysisFixtures.ready(AnalysisPane.EXPENSE_FLOW))

    @Test fun midnightIncomeFlow() = shoot("analysis-income_flow-midnight", ThemeId.MIDNIGHT, AnalysisFixtures.ready(AnalysisPane.INCOME_FLOW))

    @Test fun midnightIncomeOverview() = shoot("analysis-income_overview-midnight", ThemeId.MIDNIGHT, AnalysisFixtures.ready(AnalysisPane.INCOME_OVERVIEW))

    @Test fun parchmentAccount() = shoot("analysis-account-parchment", ThemeId.PARCHMENT, AnalysisFixtures.ready(AnalysisPane.ACCOUNT))

    @Test fun parchmentExpenseOverview() = shoot(
        "analysis-expense_overview-parchment",
        ThemeId.PARCHMENT,
        AnalysisFixtures.ready(AnalysisPane.EXPENSE_OVERVIEW),
    )

    @Test fun parchmentExpenseFlow() = shoot("analysis-expense_flow-parchment", ThemeId.PARCHMENT, AnalysisFixtures.ready(AnalysisPane.EXPENSE_FLOW))

    @Test fun parchmentIncomeFlow() = shoot("analysis-income_flow-parchment", ThemeId.PARCHMENT, AnalysisFixtures.ready(AnalysisPane.INCOME_FLOW))

    @Test fun parchmentIncomeOverview() = shoot("analysis-income_overview-parchment", ThemeId.PARCHMENT, AnalysisFixtures.ready(AnalysisPane.INCOME_OVERVIEW))

    @Test fun emptyMidnight() = shoot(
        "analysis-empty-midnight",
        ThemeId.MIDNIGHT,
        AnalysisFixtures.ready(AnalysisPane.EXPENSE_OVERVIEW, AnalysisFixtures.data(emptyList(), emptyList())),
    )

    @Test fun emptyParchment() = shoot(
        "analysis-empty-parchment",
        ThemeId.PARCHMENT,
        AnalysisFixtures.ready(AnalysisPane.EXPENSE_OVERVIEW, AnalysisFixtures.data(emptyList(), emptyList())),
    )

    @Test fun lilacAccount() = shoot("analysis-account-lilac", ThemeId.LILAC, AnalysisFixtures.ready(AnalysisPane.ACCOUNT))

    @Test fun lilacExpenseOverview() = shoot("analysis-expense_overview-lilac", ThemeId.LILAC, AnalysisFixtures.ready(AnalysisPane.EXPENSE_OVERVIEW))

    @Test fun daylightExpenseOverview() = shoot("analysis-expense_overview-daylight", ThemeId.DAYLIGHT, AnalysisFixtures.ready(AnalysisPane.EXPENSE_OVERVIEW))

    @Test fun royalExpenseOverview() = shoot("analysis-expense_overview-royal", ThemeId.ROYAL, AnalysisFixtures.ready(AnalysisPane.EXPENSE_OVERVIEW))

    @Test fun lilacExpenseFlow() = shoot("analysis-expense_flow-lilac", ThemeId.LILAC, AnalysisFixtures.ready(AnalysisPane.EXPENSE_FLOW))

    @Test fun lilacIncomeFlow() = shoot("analysis-income_flow-lilac", ThemeId.LILAC, AnalysisFixtures.ready(AnalysisPane.INCOME_FLOW))

    @Test fun lilacIncomeOverview() = shoot("analysis-income_overview-lilac", ThemeId.LILAC, AnalysisFixtures.ready(AnalysisPane.INCOME_OVERVIEW))

    @Test fun emptyLilac() = shoot(
        "analysis-empty-lilac",
        ThemeId.LILAC,
        AnalysisFixtures.ready(AnalysisPane.EXPENSE_OVERVIEW, AnalysisFixtures.data(emptyList(), emptyList())),
    )

    @Test fun lilacRunning() = shoot("analysis-running-lilac", ThemeId.LILAC, AnalysisFixtures.running())

    @Test fun midnightRunning() = shoot("analysis-running-midnight", ThemeId.MIDNIGHT, AnalysisFixtures.running())

    @Test fun parchmentRunning() = shoot("analysis-running-parchment", ThemeId.PARCHMENT, AnalysisFixtures.running())
}
