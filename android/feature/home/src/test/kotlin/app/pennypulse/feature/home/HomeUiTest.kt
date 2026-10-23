package app.pennypulse.feature.home

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.budget.HomeModel
import app.pennypulse.domain.budget.HomeState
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

    @Test fun readyShowsTheForecastAndTheMovingTooFastRows() {
        show(HomeFixtures.model())
        rule.onNodeWithText("₹17,823").assertExists()
        rule.onNodeWithText("₹36,834").assertExists()
        rule.onNodeWithText("+₹15,834").assertExists()
        rule.onNodeWithText("OVER BUDGET").assertExists()
        rule.onNodeWithText("₹333 over limit").assertExists()
        rule.onNodeWithText("111.5% used · pace 45.2%").assertExists()
        rule.onNodeWithText("₹55 over limit").assertExists()
        rule.onNodeWithText("110.5% used · pace 45.2%").assertExists()
        rule.onNodeWithText("All limits").assertExists()
    }

    @Test fun theNudgeOffersTheStreakAndTheFreezeAfterOneMissedDay() {
        show(HomeFixtures.model())
        rule.onNodeWithText("Nothing logged today").assertExists()
        rule.onNodeWithText("Keep the 14-day streak alive · never miss twice").assertExists()
    }

    @Test fun afterExactlyOneMissedDayItSaysFreezeAvailableAndOffersTheCatchUp() {
        var yesterday = false
        show(HomeFixtures.model(streak = HomeFixtures.streak(missedYesterday = true)), actions = HomeActions(onLogYesterday = { yesterday = true }))
        rule.onNodeWithText("Keep the 14-day streak alive · freeze available").assertExists()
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
        rule.onNodeWithText("No expenses this period yet").assertExists()
        rule.onNodeWithText("Your full plan is still intact — log the first one").assertExists()
        rule.onAllNodesWithText("MONTH-END FORECAST").assertCountEquals(0)
        rule.onAllNodesWithText("MOVING TOO FAST").assertCountEquals(0)
    }

    @Test fun beforeFiveDaysTheForecastIsReplacedByTheCountdown() {
        show(HomeFixtures.model(asOf = "2026-07-30"))
        rule.onNodeWithText("The forecast needs 5 days of data — 2 to go. Two days of spending would project a fiction.").assertExists()
        rule.onAllNodesWithText("MONTH-END FORECAST").assertCountEquals(0)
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
