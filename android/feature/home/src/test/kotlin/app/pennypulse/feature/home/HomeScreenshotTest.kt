package app.pennypulse.feature.home

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.budget.HomeState
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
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

    private fun state(model: app.pennypulse.domain.budget.HomeModel?, sheet: HomeSheet? = null) = HomeUiState(HomeFixtures.data(model), sheet)

    @Test fun home() = shoot("home", state(HomeFixtures.forced(HomeState.Ready)))

    @Test fun homeReady() = shoot("home-ready", state(HomeFixtures.forced(HomeState.Ready)))

    @Test fun homeNoTransactions() = shoot("home-no_transactions", state(HomeFixtures.forced(HomeState.NoTransactions)))

    @Test fun homeInsufficientData() = shoot("home-insufficient_data", state(HomeFixtures.forced(HomeState.InsufficientData)))

    @Test fun homeNoBudget() = shoot("home-no_budget", state(HomeFixtures.forced(HomeState.NoBudget)))

    @Test fun sheetNotif() = shoot("sheet-notif", state(HomeFixtures.forced(HomeState.Ready), HomeSheet.Bell))

    @Test fun sheetMenu() = shoot("sheet-menu", state(HomeFixtures.forced(HomeState.Ready), HomeSheet.Menu))

    @Test fun homeCapAndAheadOfPace() = shoot(
        "home-capped",
        state(
            HomeFixtures.model(withSpend = true, asOf = "2026-08-11").let {
                HomeFixtures.model(withSpend = false).copy(state = HomeState.Ready)
            },
        ),
    )

    @Test fun homeLoggedTodayAndCatchUp() = shoot(
        "home-catchup",
        state(HomeFixtures.model(streak = HomeFixtures.streak(missedYesterday = true))),
    )

    @Test fun homeDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("home-daylight", state(HomeFixtures.forced(HomeState.Ready))) }

    @Test fun homeParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("home-parchment", state(HomeFixtures.forced(HomeState.Ready))) }

    @Test fun homeRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("home-royal", state(HomeFixtures.forced(HomeState.Ready))) }

    @Test fun homeLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("home-lilac", state(HomeFixtures.forced(HomeState.Ready))) }
}
