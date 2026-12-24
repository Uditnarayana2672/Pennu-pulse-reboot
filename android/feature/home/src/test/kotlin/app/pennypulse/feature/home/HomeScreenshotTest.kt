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

    private fun row(id: String, mode: app.pennypulse.domain.budget.AddMode, text: String, rupees: Long, category: String?, account: String?, hour: Int) =
        TodayRow(
            id, mode, text, app.pennypulse.domain.money.Money(rupees * 100), category, category, "tabler:tag", account, account, null,
            java.time.LocalDate.parse("2026-08-11"), java.time.LocalTime.of(hour, 5),
        )

    /** Charan's home with both models on the phone: what waits, the note box and "+". */
    @Test fun homeNote() = shoot(
        "home-note",
        state(HomeFixtures.forced(HomeState.Ready)).copy(
            note = NoteUi(
                text = "chai 30\nauto to office 120",
                textModel = app.pennypulse.domain.localmodel.ModelAvailability.Ready,
                voiceModel = app.pennypulse.domain.localmodel.ModelAvailability.Ready,
            ),
            today = listOf(
                row("1", app.pennypulse.domain.budget.AddMode.EXPENSE, "Breakfast with the team at the corner place", 240, "Food", "Cash", 9),
                row("2", app.pennypulse.domain.budget.AddMode.INCOME, "Refund", 500, "Refunds", "Bank", 11),
                row("3", app.pennypulse.domain.budget.AddMode.EXPENSE, "Chai", 20, "Food", "Cash", 11)
                    .copy(review = app.pennypulse.domain.review.ReviewReason.POSSIBLE_DUPLICATE),
            ),
            now = java.time.LocalDate.parse("2026-08-11"),
            time = java.time.LocalTime.of(16, 13),
            toReview = 1,
        ),
    )

    /** The day's entries to look through and confirm. */
    @Test fun homeReview() = shoot(
        "home-review",
        state(HomeFixtures.forced(HomeState.Ready)).copy(
            review = DayReview(
                java.time.LocalDate.parse("2026-08-11"),
                listOf(
                    row("1", app.pennypulse.domain.budget.AddMode.EXPENSE, "Breakfast with the team at the corner place", 240, "Food", "Cash", 9)
                        .copy(origin = app.pennypulse.domain.budget.EntryOrigin.NOTE),
                    row("2", app.pennypulse.domain.budget.AddMode.INCOME, "Refund", 500, "Refunds", "Bank", 11),
                    row("3", app.pennypulse.domain.budget.AddMode.EXPENSE, "Chai", 20, "Food", "Cash", 11)
                        .copy(review = app.pennypulse.domain.review.ReviewReason.POSSIBLE_DUPLICATE, origin = app.pennypulse.domain.budget.EntryOrigin.SMS),
                ),
            ),
            now = java.time.LocalDate.parse("2026-08-11"),
        ),
    )

    /** Neither cloud nor a model on the phone. */
    @Test fun homeNoteLocked() = shoot(
        "home-note-locked",
        state(HomeFixtures.forced(HomeState.Ready)).copy(
            note = NoteUi(textModel = app.pennypulse.domain.localmodel.ModelAvailability.CanDownload(560_000_000), cloudReady = false),
        ),
    )

    /** In the plan, not on the phone: typing works, with a download for each model under it. */
    @Test fun homeNoteDownload() = shoot(
        "home-note-download",
        state(HomeFixtures.forced(HomeState.Ready)).copy(
            note = NoteUi(
                textModel = app.pennypulse.domain.localmodel.ModelAvailability.CanDownload(560_000_000),
                voiceModel = app.pennypulse.domain.localmodel.ModelAvailability.Downloading(40_000_000, 104_000_000),
            ),
            time = java.time.LocalTime.of(16, 13),
        ),
    )

    @Test fun homeNoteWaiting() = shoot(
        "home-note-waiting",
        state(HomeFixtures.forced(HomeState.Ready)).copy(
            note = NoteUi(
                textModel = app.pennypulse.domain.localmodel.ModelAvailability.Downloading(0, 546_660_344, paused = true),
                voiceModel = app.pennypulse.domain.localmodel.ModelAvailability.Ready,
            ),
            time = java.time.LocalTime.of(16, 13),
        ),
    )
}
