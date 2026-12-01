package app.pennypulse.feature.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.lock.AppLockSettings
import app.pennypulse.domain.lock.AutoLockDelay
import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.feature.onboarding.lock.AppLockSettingsContent
import app.pennypulse.feature.onboarding.lock.PinEntryState
import app.pennypulse.feature.onboarding.lock.PinMessage
import app.pennypulse.feature.onboarding.lock.PinScreenContent
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class OnboardingUiTest {
    @get:Rule val rule = createComposeRule()

    private val base = OnboardingUiState(
        incomeText = "26250",
        templates = DevData.templates,
        selected = OnboardingRules.COMP_SEED_SELECTION - "other",
    )

    private fun content(
        state: OnboardingUiState,
        onBack: () -> Unit = {},
        onIncome: (String) -> Unit = {},
        onDay: (Int) -> Unit = {},
        onToggle: (String) -> Unit = {},
        onContinue: () -> Unit = {},
        actions: OnboardingActions = OnboardingActions(onBack, onIncome, onDay, onToggle, onContinue),
    ) = rule.setContent { PhoneFrame { OnboardingContent(state, actions) } }

    @Test fun stepOneAsksForTheSalaryInWords() {
        content(OnboardingUiState(templates = DevData.templates))
        rule.onNodeWithText("Let us know your salary").assertIsDisplayed()
        rule.onNodeWithText("Each budget month starts on day 1.").assertIsDisplayed()
    }

    @Test fun stepOneShowsTheSalaryDateCopyAndAllTwentyEightDays() {
        content(base)
        rule.onNodeWithText("Step 1 of 4").assertIsDisplayed()
        rule.onNodeWithText(
            "Your salary date becomes the start of every budget month — the 1st is a bank's idea of a month, not yours.",
        ).assertIsDisplayed()
        assertEquals(28, (1..28).count { rule.onAllNodesWithText(it.toString()).fetchSemanticsNodes().isNotEmpty() })
        assertTrue(rule.onAllNodesWithText("29").fetchSemanticsNodes().isEmpty())
    }

    @Test fun tappingADayReportsItAndTheNoteFollowsTheSelection() {
        var day = 0
        content(base.copy(salaryDay = 5), onDay = { day = it })
        rule.onNodeWithText("Each budget month starts on day 5.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Day 12 of the month").performClick()
        assertEquals(12, day)
    }

    @Test fun continueIsDisabledWithoutIncome() {
        content(OnboardingUiState(templates = DevData.templates))
        rule.onNodeWithText("Continue").assertIsNotEnabled()
    }

    @Test fun continueIsEnabledWithIncome() {
        content(base)
        rule.onNodeWithText("Continue").assertIsEnabled()
    }

    @Test fun continueReportsAClickWhenEnabled() {
        var next = 0
        content(base, onContinue = { next++ })
        rule.onNodeWithText("Continue").performClick()
        assertEquals(1, next)
    }

    @Test fun backReportsAClick() {
        var back = 0
        content(base, onBack = { back++ })
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, back)
    }

    @Test fun stepTwoShowsElevenTilesOthersAndTheCounterButNotOther() {
        content(base.copy(step = 2))
        rule.onNodeWithText("9 of 11 chosen").assertIsDisplayed()
        listOf("Food", "Groceries", "EMI & Loans", "Education", "Others").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        assertTrue(rule.onAllNodesWithText("Other").fetchSemanticsNodes().isEmpty())
    }

    @Test fun tappingOthersOpensTheSheet() {
        var opened = 0
        content(base.copy(step = 2), actions = OnboardingActions(onOpenMore = { opened++ }))
        rule.onNodeWithText("Others").performClick()
        assertEquals(1, opened)
    }

    @Test fun theOthersSheetListsTheRestAndOffersANewCategory() {
        var added: String? = null
        content(base.copy(step = 2, templates = catalogue, more = MoreSheetState()), actions = OnboardingActions(onAddFromCatalogue = { added = it }))
        rule.onNodeWithText("More categories").assertIsDisplayed()
        rule.onNodeWithText("Fuel").performClick()
        assertEquals("fuel", added)
        rule.onNodeWithText("Add category").assertIsNotEnabled()
    }

    @Test fun tappingATileReportsItsTemplateKey() {
        var key: String? = null
        content(base.copy(step = 2), onToggle = { key = it })
        rule.onNodeWithText("Groceries").performClick()
        assertEquals("groceries", key)
    }

    /** P18: the "EMI & Loans" tile opens the debt mini-form; it never toggles a generic category. */
    @Test fun theEmiAndLoansTileOpensTheDebtFormInsteadOfToggling() {
        var key: String? = null
        var opened = 0
        content(base.copy(step = 2), onToggle = { key = it }, actions = OnboardingActions(onOpenDebt = { opened++ }))
        rule.onNodeWithText("EMI & Loans").performClick()
        assertEquals(null, key)
        assertEquals(1, opened)
    }

    @Test fun stepTwoWithNothingChosenDisablesContinue() {
        content(base.copy(step = 2, selected = emptySet()))
        rule.onNodeWithText("0 of 11 chosen").assertIsDisplayed()
        rule.onNodeWithText("Continue").assertIsNotEnabled()
    }

    @Test fun stepThreeShowsEmptyAmountFieldsWithSuggestionsAndTheCreateButton() {
        content(base.copy(step = 3))
        rule.onNodeWithText("Set your budget.").assertIsDisplayed()
        rule.onNodeWithText("₹6,027").assertIsDisplayed() // rent's suggestion, as a placeholder
        rule.onNodeWithText("₹26,250").assertExists() // nothing allocated yet: all of it unallocated
        rule.onNodeWithText("Create my budget").assertIsEnabled()
    }

    @Test fun typingAnAmountReportsItsCategory() {
        var seen: Pair<String, String>? = null
        content(base.copy(step = 3), actions = OnboardingActions(onLimit = { k, t -> seen = k to t }))
        rule.onNodeWithContentDescription("Monthly budget for Food").performTextInput("8000")
        assertEquals("food" to "8000", seen)
    }

    @Test fun typedAmountsAddUpInTheTotals() {
        content(base.copy(step = 3, limitTexts = mapOf("food" to "8000", "rent_housing" to "12000")))
        rule.onNodeWithText("₹20,000").assertExists()
        rule.onNodeWithText("₹6,250").assertExists()
    }

    @Test fun stepThreeExplainsAnEmptyFutureBucket() {
        content(base.copy(step = 3))
        rule.onNodeWithText("Your FUTURE bucket has nothing behind it yet — that is the point of showing it on day one.").assertExists()
    }

    @Test fun useSuggestedReportsAClick() {
        var n = 0
        content(base.copy(step = 3), actions = OnboardingActions(onUseSuggested = { n++ }))
        rule.onNodeWithText("Use suggested amounts").performClick()
        assertEquals(1, n)
    }

    @Test fun createIsDisabledWhileCreating() {
        content(base.copy(step = 3, creating = true))
        rule.onNodeWithText("Create my budget").assertIsNotEnabled()
    }

    @Test fun aFailureMessageIsShown() {
        content(base.copy(step = 3, error = "Couldn't create your budget. Nothing was saved — try again."))
        rule.onNodeWithText("Couldn't create your budget. Nothing was saved — try again.").assertIsDisplayed()
    }

    // welcome (S-ON-1)
    @Test fun welcomeOffersStartFreshAndRestoreAndNothingElse() {
        var fresh = 0
        var restore = 0
        rule.setContent { PhoneFrame { WelcomeScreen({ fresh++ }, { restore++ }) } }
        rule.onNodeWithText("Start fresh").performClick()
        rule.onNodeWithText("Restore from Google Drive").performClick()
        assertEquals(1 to 1, fresh to restore)
        assertTrue(rule.onAllNodesWithText("Email").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Facebook").fetchSemanticsNodes().isEmpty())
    }

    // replay guard (S-ON-9)
    @Test fun replayGuardNamesTheDataAndOffersDeleteAllOrKeep() {
        var del = 0
        var cancel = 0
        rule.setContent { PhoneFrame { ReplayGuardSheet(DataCounts(27, 16, 2, 20), { del++ }, { cancel++ }) } }
        rule.onNodeWithText("You already have a budget").assertIsDisplayed()
        rule.onNodeWithText("Delete all data and start over").performClick()
        rule.onNodeWithText("Keep my budget").performClick()
        assertEquals(1 to 1, del to cancel)
        assertEquals("27 transactions · 16 categories · 2 periods · 20 limits", DataCounts(27, 16, 2, 20).summary())
    }

    // lock screens (S-ON-8)
    private fun pin(state: PinEntryState, digit: (Char) -> Unit = {}, del: () -> Unit = {}, submit: () -> Unit = {}) =
        rule.setContent { PhoneFrame { PinScreenContent("Enter your PIN", null, state, digit, del, submit, showLogo = true) } }

    @Test fun lockScreenDigitsReportTheKeyPressed() {
        val keys = StringBuilder()
        pin(PinEntryState(), digit = { keys.append(it) })
        listOf("4", "8", "2", "1").forEach { rule.onNodeWithText(it).performClick() }
        assertEquals("4821", keys.toString())
    }

    @Test fun confirmIsDisabledBelowFourDigits() {
        pin(PinEntryState("123"))
        rule.onNodeWithContentDescription("Confirm PIN").assertIsNotEnabled()
    }

    @Test fun confirmIsEnabledAtFourDigits() {
        pin(PinEntryState("1234"))
        rule.onNodeWithContentDescription("Confirm PIN").assertIsEnabled()
    }

    @Test fun theLockScreenAnnouncesHowManyDigitsWithoutRevealingThem() {
        pin(PinEntryState("48"))
        rule.onNodeWithContentDescription("2 digits entered").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("48").fetchSemanticsNodes().isEmpty())
    }

    @Test fun wrongPinShowsTheTriesLeft() {
        pin(PinEntryState("", PinMessage.Wrong(4)))
        rule.onNodeWithText("Wrong PIN. 4 tries before a pause.").assertIsDisplayed()
    }

    @Test fun pausedShowsTheCountdown() {
        pin(PinEntryState("", PinMessage.Paused(24)))
        rule.onNodeWithText("Too many tries. Try again in 24 s.").assertIsDisplayed()
    }

    @Test fun lastFreeTryWarnsThatTheNextMissPauses() {
        pin(PinEntryState("", PinMessage.Wrong(1)))
        rule.onNodeWithText("Wrong PIN. The next miss pauses unlocking.").assertIsDisplayed()
    }

    @Test fun deleteKeyIsLabelledForTalkBack() {
        var del = 0
        pin(PinEntryState("1"), del = { del++ })
        rule.onNodeWithContentDescription("Delete").performClick()
        assertEquals(1, del)
    }

    // lock settings (S-SE-9)
    private fun settings(
        s: AppLockSettings,
        bio: Boolean = true,
        toggle: (Boolean) -> Unit = {},
        delay: (AutoLockDelay) -> Unit = {},
        recents: (Boolean) -> Unit = {},
    ) =
        rule.setContent { PhoneFrame { AppLockSettingsContent(s, bio, {}, toggle, {}, {}, delay, recents) } }

    @Test fun whenOffOnlyThePinSwitchIsShown() {
        settings(AppLockSettings())
        rule.onNodeWithText("PIN lock").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("Lock after").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Change PIN").fetchSemanticsNodes().isEmpty())
    }

    @Test fun whenOnTheDelayRecentsBiometricAndChangePinAppear() {
        settings(AppLockSettings(enabled = true))
        listOf("Change PIN", "Lock after", "Hide content in recents", "Fingerprint or face").forEach {
            rule.onNodeWithText(it).assertIsDisplayed()
        }
    }

    @Test fun biometricRowIsHiddenOnDevicesWithoutStrongBiometrics() {
        settings(AppLockSettings(enabled = true), bio = false)
        assertTrue(rule.onAllNodesWithText("Fingerprint or face").fetchSemanticsNodes().isEmpty())
    }

    @Test fun delayChipsReportTheChoice() {
        var d: AutoLockDelay? = null
        settings(AppLockSettings(enabled = true), delay = { d = it })
        rule.onNodeWithText("5 MIN").performClick()
        assertEquals(AutoLockDelay.After5Minutes, d)
    }

    @Test fun theMainSwitchReportsTurningTheLockOn() {
        val seen = mutableListOf<Boolean>()
        settings(AppLockSettings(), toggle = { seen += it })
        rule.onNodeWithContentDescription("PIN lock").performClick()
        assertEquals(listOf(true), seen)
    }

    @Test fun theMainSwitchReportsTurningTheLockOff() {
        val seen = mutableListOf<Boolean>()
        settings(AppLockSettings(enabled = true), toggle = { seen += it })
        rule.onAllNodesWithContentDescription("PIN lock").onFirst().performClick()
        assertEquals(listOf(false), seen)
    }
}
