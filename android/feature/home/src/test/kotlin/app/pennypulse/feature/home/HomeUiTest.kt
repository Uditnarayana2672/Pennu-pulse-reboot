package app.pennypulse.feature.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import app.pennypulse.core.actions.note.NoteAnswer
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.HomeModel
import app.pennypulse.domain.budget.HomeState
import app.pennypulse.domain.localmodel.ModelAvailability
import app.pennypulse.domain.localmodel.NoteCloudStop
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.note.NoteQuestion
import app.pennypulse.domain.note.NoteQuestionKind
import app.pennypulse.domain.review.ReviewReason
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class HomeUiTest {
    @get:Rule val rule = createComposeRule()

    private fun show(model: HomeModel?, sheet: HomeSheet? = null, loggedToday: Boolean = false, actions: HomeActions = HomeActions()) =
        rule.setContent { PhoneFrame { HomeContent(HomeUiState(HomeFixtures.data(model, loggedToday), sheet), actions) } }

    @Test fun readyShowsTheCompsSeedNumbers() {
        show(HomeFixtures.model())
        rule.onNodeWithText("₹209").assertExists()
        rule.onNodeWithText("Baseline ₹487/day").assertExists()
        rule.onNodeWithText("₹4,719 behind pace").assertExists()
        rule.onNodeWithText("Day 15 of 31 · 17 left").assertExists()
        rule.onNodeWithText("₹3,558 flexible left").assertExists()
        rule.onNodeWithText("28 Jul – 27 Aug").assertExists()
    }

    /** Udit, 22 Dec 2026: both moved to Analysis. */
    @Test fun theForecastAndMovingTooFastAreGoneFromHome() {
        show(HomeFixtures.model())
        rule.onAllNodesWithText("month-end", substring = true, ignoreCase = true).assertCountEquals(0)
        rule.onAllNodesWithText("moving too fast", substring = true, ignoreCase = true).assertCountEquals(0)
    }

    private fun note(note: NoteUi, today: List<TodayRow> = emptyList(), actions: LogActions = LogActions()) = rule.setContent {
        PhoneFrame { HomeContent(HomeUiState(HomeFixtures.data(HomeFixtures.model()), null, note = note, today = today), HomeActions(), actions) }
    }

    /** With the cloud to read it, typing never waits for a model: none offered, one to download, or one on its way. */
    @Test fun theNoteCanAlwaysBeTyped() {
        var state by mutableStateOf(NoteUi())
        var typed = ""
        rule.setContent {
            PhoneFrame {
                HomeContent(
                    HomeUiState(HomeFixtures.data(HomeFixtures.model()), null, note = state),
                    HomeActions(),
                    LogActions(onNote = {
                        typed = it
                        state = state.copy(text = it)
                    }),
                )
            }
        }
        listOf(ModelAvailability.NotOffered, ModelAvailability.CanDownload(1), ModelAvailability.Downloading(0, 1), ModelAvailability.Ready).forEach { model ->
            state = NoteUi(textModel = model)
            rule.waitForIdle()
            rule.onNode(hasSetTextAction()).performScrollTo().performTextInput("chai 30")
            assertEquals("chai 30", typed)
            rule.waitForIdle()
        }
    }

    @Test fun withNeitherCloudNorModelTheNoteAsksForTheDownload() {
        var downloads = 0
        note(NoteUi(textModel = ModelAvailability.CanDownload(1), cloudReady = false), actions = LogActions(onDownloadText = { downloads++ }))
        rule.onNodeWithText("Download the local model to use notes").assertExists()
        rule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        rule.onAllNodesWithText("Add an entry").assertCountEquals(0)
        rule.onNodeWithText("Download").performScrollTo().performClick()
        assertEquals(1, downloads)
    }

    @Test fun thePlusUnderTheNoteOpensAnEmptyEntry() {
        var form = 0
        note(NoteUi(), actions = LogActions(onAdd = { form++ }))
        rule.onNodeWithText("Add an entry").performScrollTo().performClick()
        assertEquals(1, form)
    }

    /** The view model answers late; letters typed meanwhile stay where they were typed, and a cleared note still clears. */
    @Test fun fastTypingIsNeverOverwrittenByALateEcho() {
        var echo by mutableStateOf(NoteUi())
        val sent = mutableListOf<String>()
        rule.setContent {
            PhoneFrame {
                HomeContent(HomeUiState(HomeFixtures.data(HomeFixtures.model()), null, note = echo), HomeActions(), LogActions(onNote = { sent += it }))
            }
        }
        val field = rule.onNode(hasSetTextAction())
        field.performTextInput("chai ")
        field.performTextInput("20")
        echo = NoteUi(sent.first())
        rule.waitForIdle()
        field.performTextInput("\nauto 80")
        assertEquals("chai 20\nauto 80", sent.last())
        echo = NoteUi(sent.last())
        rule.waitForIdle()
        echo = NoteUi("")
        rule.waitForIdle()
        field.performTextInput("milk 30")
        assertEquals("milk 30", sent.last())
    }

    private fun asked(line: String, kind: NoteQuestionKind, item: String = line) = LineQuestion(line, NoteQuestion(kind, item))

    @Test fun aLineOnlyTheCloudCouldReadOffersSignIn() {
        var signIn = 0
        note(
            NoteUi("zorblat 40", questions = listOf(asked("zorblat 40", NoteQuestionKind.CATEGORY)), cloud = NoteCloudStop.SIGN_IN),
            actions = LogActions(onSignIn = { signIn++ }),
        )
        rule.onNodeWithText("Sign in so Penny can read the rest").assertExists()
        rule.onNodeWithText("Sign in").performScrollTo().performClick()
        assertEquals(1, signIn)
    }

    @Test fun moneyBetweenAccountsOffersTheForm() {
        var form = 0
        note(NoteUi("moved 500 to savings", open = asked("moved 500 to savings", NoteQuestionKind.TRANSFER)), actions = LogActions(onAdd = { form++ }))
        rule.onNodeWithText("Open form").performClick()
        assertEquals(1, form)
    }

    @Test fun aMissingAmountIsTypedInTheWindow() {
        var answer: NoteAnswer? = null
        note(
            NoteUi("maggie", open = asked("maggie", NoteQuestionKind.AMOUNT)),
            actions = LogActions(onAnswer = { _, a -> answer = a }),
        )
        rule.onNodeWithContentDescription("How much was “maggie”?").performTextInput("30")
        rule.onNodeWithText("Save").performClick()
        assertEquals(NoteAnswer.Amount(Money(3_000)), answer)
    }

    @Test fun theCloudIsAskedForOnceInTheBox() {
        var accepted = 0
        note(
            NoteUi("zorblat 40", questions = listOf(asked("zorblat 40", NoteQuestionKind.CATEGORY)), cloud = NoteCloudStop.NOTICE, notice = false),
            actions = LogActions(onNoticeAccept = {
                accepted++
            }),
        )
        rule.onNodeWithText("Continue").performScrollTo().performClick()
        assertEquals(1, accepted)
    }

    private fun review(rows: List<TodayRow>, actions: LogActions) = rule.setContent {
        val state = HomeUiState(HomeFixtures.data(HomeFixtures.model()), null, review = DayReview(HomeFixtures.today, rows), now = HomeFixtures.today)
        PhoneFrame { HomeContent(state, HomeActions(), actions) }
    }

    private fun row(note: String?, review: ReviewReason? = null) = TodayRow(
        "t", AddMode.EXPENSE, note, Money(12_500), "food", "Food", "tabler:tag", "b", "Bank", null, HomeFixtures.today, LocalTime.of(9, 5), review,
    )

    @Test fun theDescriptionIsAFieldYouCanTapAndChange() {
        var saved: Pair<String, String>? = null
        review(listOf(row("Noodles")), LogActions(onDescription = { id, text -> saved = id to text }))
        rule.onNodeWithContentDescription("Description: Noodles").performClick()
        rule.onNodeWithContentDescription("Description").performTextReplacement("Noodles with egg")
        rule.onNodeWithContentDescription("Description").performImeAction()
        assertEquals("t" to "Noodles with egg", saved)
    }

    @Test fun anEntryWithNoWordsShowsItsCategoryButEditsFromEmpty() {
        var saved: String? = null
        review(listOf(row(null)), LogActions(onDescription = { _, text -> saved = text }))
        rule.onNodeWithContentDescription("Description: Food").performClick()
        rule.onNodeWithContentDescription("Description").performTextInput("Lunch")
        rule.onNodeWithContentDescription("Description").performImeAction()
        assertEquals("Lunch", saved)
    }

    @Test fun aRepeatedEntrySaysSoOnItsRow() {
        review(listOf(row("Noodles", ReviewReason.POSSIBLE_DUPLICATE)), LogActions())
        rule.onNodeWithText("Looks like a duplicate").assertExists()
    }

    @Test fun aTextModelWaitingForWifiCanUseMobileDataInstead() {
        var chosen = 0
        val waiting = ModelAvailability.Downloading(0, 546_660_344, paused = true)
        rule.setContent {
            PhoneFrame {
                HomeContent(
                    HomeUiState(HomeFixtures.data(HomeFixtures.model()), null, note = NoteUi(textModel = waiting)),
                    HomeActions(),
                    LogActions(onTextOnMobileData = { chosen++ }),
                )
            }
        }
        rule.onNodeWithText("Text model · paused at 0%, waiting for Wi-Fi").assertExists()
        rule.onNodeWithText("Use mobile data").performScrollTo().performClick()
        assertEquals(1, chosen)
    }

    @Test fun afterExactlyOneMissedDayItSaysFreezeAvailableAndOffersTheCatchUp() {
        var yesterday = false
        show(HomeFixtures.model(streak = HomeFixtures.streak(missedYesterday = true)), actions = HomeActions(onLogYesterday = { yesterday = true }))
        rule.onNodeWithText("You missed yesterday").assertExists()
        rule.onNodeWithText("Log yesterday").performClick()
        assertEquals(true, yesterday)
    }

    @Test fun noNudgeOnceSomethingIsLoggedToday() {
        show(HomeFixtures.model(streak = HomeFixtures.streak(loggedToday = true)))
        rule.onAllNodesWithText("Nothing logged today").assertCountEquals(0)
    }

    @Test fun noBudgetExplainsAndOffersToSetOne() {
        var set = false
        show(HomeFixtures.forced(HomeState.NoBudget), actions = HomeActions(onSetBudget = { set = true }))
        rule.onNodeWithText("No budget yet").assertExists()
        rule.onNodeWithText("Safe-to-spend comes from your plan, not your bank balance. Set limits once and the number takes care of itself.").assertExists()
        rule.onAllNodesWithText("Safe to spend today".uppercase()).assertCountEquals(0)
        rule.onNodeWithText("Set your budget").performClick()
        assertEquals(true, set)
    }

    @Test fun noTransactionsKeepsThePlanButShowsNoForecastOrRiskRows() {
        show(HomeFixtures.model(withSpend = false))
        rule.onNodeWithText("Add an entry").assertExists()
        rule.onAllNodesWithText("MONTH-END FORECAST").assertCountEquals(0)
        rule.onAllNodesWithText("MOVING TOO FAST").assertCountEquals(0)
    }

    @Test fun theCapNoteAppearsWhenTheCapBinds() {
        show(HomeFixtures.model(withSpend = false).copy(state = HomeState.Ready))
        rule.onNodeWithText("Capped at 1.5× baseline", substring = true).assertExists()
    }

    @Test fun theCapNoteIsAbsentWhenTheCapDoesNotBind() {
        show(HomeFixtures.model())
        rule.onAllNodesWithText("Capped at 1.5× baseline", substring = true).assertCountEquals(0)
    }

    @Test fun theStreakChipIsLabelledForTalkBack() {
        show(HomeFixtures.model())
        rule.onNodeWithContentDescription("14 day streak").assertExists()
    }

    @Test fun theBellSheetPreviewsTheDailyNudge() {
        var settings = false
        var log = false
        show(HomeFixtures.model(), HomeSheet.Bell, actions = HomeActions(onSettings = { settings = true }, onLog = { log = true }))
        rule.onNodeWithText("Daily log reminder").assertExists()
        rule.onNodeWithText("Today, 21:30").assertExists()
        rule.onNodeWithText("Two minutes: log what you spent today. Streak at 14 days.").assertExists()
        rule.onNodeWithText("After I lock my phone for the night, I log my spending.").assertExists()
        rule.onNodeWithText("14-day streak · longest 18").assertExists()
        rule.onNodeWithText("Change the time or intention").performClick()
        rule.onNodeWithText("Log now").performClick()
        assertEquals(listOf(true, true), listOf(settings, log))
    }

    @Test fun theBellSaysSoWhenTodayIsAlreadyLogged() {
        show(HomeFixtures.model(streak = HomeFixtures.streak(loggedToday = true)), HomeSheet.Bell, loggedToday = true)
        rule.onNodeWithText("Logged today — the nudge stays quiet until tomorrow.").assertExists()
    }

    @Test fun theMenuListsCategoriesAccountsAndARecurringStubForPhaseTwo() {
        var categories = false
        show(HomeFixtures.model(), HomeSheet.Menu, actions = HomeActions(onCategories = { categories = true }))
        assertTrue(rule.onAllNodesWithText("Settings").fetchSemanticsNodes().isEmpty()) // Settings has its own header button now
        rule.onNodeWithText("Accounts").assertExists()
        rule.onNodeWithText("PHASE 2").assertExists()
        rule.onNodeWithText("Recurring").performClick() // not tappable: nothing happens
        rule.onNodeWithText("Categories").performClick()
        assertEquals(true, categories)
    }

    @Test fun settingsSitsInTheHeaderBetweenTheBellAndTheMenu() {
        var settings = 0
        show(HomeFixtures.model(), actions = HomeActions(onSettings = { settings++ }))
        val bell = rule.onNodeWithContentDescription("Notifications").fetchSemanticsNode().boundsInRoot.left
        val gear = rule.onNodeWithContentDescription("Settings").fetchSemanticsNode().boundsInRoot.left
        val menu = rule.onNodeWithContentDescription("More").fetchSemanticsNode().boundsInRoot.left
        assertTrue(bell < gear && gear < menu)
        rule.onNodeWithContentDescription("Settings").performClick()
        assertEquals(1, settings)
    }
}
