package app.pennypulse.feature.onboarding

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtInput
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** P18: the "EMI & Loans" mini-form over step 2, with one debt already added, in all five themes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class OnboardingDebtScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(name: String, state: OnboardingUiState) {
        rule.setContent { PhoneFrame { OnboardingContent(state, OnboardingActions()) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private val key = "custom:bike"
    private val withForm = OnboardingUiState(
        step = 2, incomeText = "26250", salaryDay = 28, templates = DevData.templates, selected = setOf("food", key),
        custom = listOf(OnboardingRules.customTemplate(key, "Bike loan", Bucket.DEBT, 1000)),
        debts = mapOf(key to DebtInput(DebtType.EMI, emiAmount = Money.rupees(4_200), lastDueMonth = YearMonth.of(2027, 9), dueDay = 5)),
        debtForm = DebtMiniForm("Hand loan", DebtDraft(DebtType.BORROWED, amount = "20000", counterparty = "Asha"), lastEmi = null),
        today = LocalDate.parse("2026-08-11"),
    )

    @Test fun debtSheetMidnight() = PreviewTheme.with(ThemeId.MIDNIGHT) { shoot("onboarding-debt-midnight", withForm) }

    @Test fun debtSheetDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("onboarding-debt-daylight", withForm) }

    @Test fun debtSheetParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("onboarding-debt-parchment", withForm) }

    @Test fun debtSheetRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("onboarding-debt-royal", withForm) }

    @Test fun debtSheetLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("onboarding-debt-lilac", withForm) }
}
