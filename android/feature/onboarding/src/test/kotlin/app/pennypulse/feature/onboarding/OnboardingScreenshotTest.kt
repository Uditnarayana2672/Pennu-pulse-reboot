package app.pennypulse.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.lock.AppLockSettings
import app.pennypulse.domain.lock.AutoLockDelay
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.theme.ThemeId
import app.pennypulse.feature.onboarding.lock.AppLockSettingsContent
import app.pennypulse.feature.onboarding.lock.PinEntryState
import app.pennypulse.feature.onboarding.lock.PinMessage
import app.pennypulse.feature.onboarding.lock.PinScreenContent
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Goldens for the onboarding flow and the lock screens. 390x844dp at 2x = the cropped design/reference frame. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class OnboardingScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(name: String, content: @Composable () -> Unit) {
        rule.setContent { PhoneFrame(content) }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private val seed = OnboardingUiState(
        incomeText = "26250",
        salaryDay = 28,
        templates = DevData.templates,
        selected = OnboardingRules.COMP_SEED_SELECTION - "other",
    )

    private fun content(state: OnboardingUiState): @Composable () -> Unit = { OnboardingContent(state) }

    @Test fun welcome() = shoot("welcome") { WelcomeScreen({}, {}) }

    @Test fun step1Income() = shoot("onboarding-1", content(seed.copy(step = 1)))

    @Test fun step2Categories() = shoot("onboarding-2", content(seed.copy(step = 2)))

    @Test fun step3Preview() = shoot("onboarding-3", content(seed.copy(step = 3)))

    @Test fun step3PreviewWithDebtCategory() = shoot(
        "onboarding-3-debt",
        content(seed.copy(step = 3, selected = seed.selected + "emi_loans")),
    )

    @Test fun step2OthersSheet() = shoot("onboarding-2-others", content(seed.copy(step = 2, templates = catalogue, more = MoreSheetState())))

    @Test fun step1Empty() = shoot("onboarding-1-empty", content(OnboardingUiState(templates = DevData.templates)))

    @Test fun lockScreen() = shoot("lock") { PinScreenContent("Enter your PIN", null, PinEntryState("12"), {}, {}, {}, showLogo = true) }

    @Test fun lockScreenLilac() =
        PreviewTheme.with(ThemeId.LILAC) {
            shoot("lock-lilac") { PinScreenContent("Enter your PIN", null, PinEntryState("12"), {}, {}, {}, showLogo = true) }
        }

    @Test fun lockScreenWrongPin() = shoot("lock-wrong") {
        PinScreenContent("Enter your PIN", null, PinEntryState("", PinMessage.Wrong(4)), {}, {}, {}, showLogo = true)
    }

    @Test fun lockScreenPaused() = shoot("lock-paused") {
        PinScreenContent("Enter your PIN", null, PinEntryState("", PinMessage.Paused(24)), {}, {}, {}, showLogo = true)
    }

    @Test fun setPin() = shoot("set-pin") {
        PinScreenContent("Choose a PIN", "4 to 8 digits. It never leaves this phone.", PinEntryState("481"), {}, {}, {}, showLogo = false)
    }

    @Test fun lockSettingsOn() = shoot("lock-settings") {
        AppLockSettingsContent(AppLockSettings(enabled = true, biometricEnabled = true, delay = AutoLockDelay.After1Minute), true, {
        }, {}, {}, {}, {}, {})
    }

    @Test fun lockSettingsOff() = shoot("lock-settings-off") { AppLockSettingsContent(AppLockSettings(), true, {}, {}, {}, {}, {}, {}) }

    @Test fun replayGuardSheet() = shoot("sheet-replay") {
        ReplayGuardSheet(app.pennypulse.domain.onboarding.DataCounts(27, 16, 2, 20), {}, {})
    }
}
