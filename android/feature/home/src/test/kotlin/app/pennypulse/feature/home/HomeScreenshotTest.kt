package app.pennypulse.feature.home

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.PhoneFrame
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class HomeScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(name: String, state: HomeUiState) {
        rule.setContent { PhoneFrame { HomeContent(state, HomeActions()) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun homeReady() = shoot("home-ready", HomeFixtures.state(HomeFixtures.ready()))

    @Test fun homeNoBudget() = shoot("home-no_budget", HomeFixtures.state(HomeFixtures.noBudget()))

    @Test fun homeNoTransactions() = shoot("home-no_transactions", HomeFixtures.state(HomeFixtures.noTransactions()))

    @Test fun homeInsufficientData() =
        shoot("home-insufficient_data", HomeFixtures.state(HomeFixtures.insufficientData(), today = LocalDate.parse("2026-07-30")))

    @Test fun sheetNotif() = shoot("sheet-notif", HomeFixtures.state(HomeFixtures.ready(), sheet = HomeSheet.Notifications))

    @Test fun sheetMenu() = shoot("sheet-menu", HomeFixtures.state(HomeFixtures.ready(), sheet = HomeSheet.Menu))
}
