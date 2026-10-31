package app.pennypulse.feature.onboarding

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.lock.AppLockSettings
import app.pennypulse.domain.lock.AutoLockDelay
import app.pennypulse.feature.onboarding.lock.AppLockSettingsContent
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Play Store capture: the golden fixtures at 3x (1170x2532). Written to build/store, never to the goldens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class StoreScreenshotTest {
    @get:Rule val rule = createComposeRule()

    @Test fun welcome() {
        rule.setContent { PhoneFrame { WelcomeScreen({}, {}) } }
        rule.onRoot().captureRoboImage("build/store/welcome.png")
    }

    @Test fun lockSettings() {
        rule.setContent {
            PhoneFrame {
                AppLockSettingsContent(AppLockSettings(enabled = true, biometricEnabled = true, delay = AutoLockDelay.After1Minute), true, {
                }, {}, {}, {}, {}, {})
            }
        }
        rule.onRoot().captureRoboImage("build/store/lock.png")
    }
}
