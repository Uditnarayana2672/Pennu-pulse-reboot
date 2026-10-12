package app.pennypulse.feature.home

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.pennypulse.core.data.home.Reminder
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.budget.HomeState
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** S-HO-1..14 as seen on screen, on the comp's seed scenario with a fixed Clock. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class HomeUiTest {
    @get:Rule val rule = createComposeRule()

    private fun show(state: HomeUiState, actions: HomeActions = HomeActions()) {
        rule.setContent { PhoneFrame { HomeContent(state, actions) } }
    }

    @Test fun noBudgetExplainsSafeToSpendAndSetYourBudgetOpensBudget() {
        var budget = 0
        val model = HomeFixtures.noBudget()
        assertEquals(HomeState.NoBudget, model.state)
        show(HomeFixtures.state(model), HomeActions(onBudget = { budget++ }))
        rule.onNodeWithText("No budget yet").assertExists()
        rule.onNodeWithText(
            "Safe-to-spend comes from your plan, not your bank balance. Set limits once and the number takes care of itself.",
        ).assertExists()
        rule.onAllNodesWithText("Safe to spend today", ignoreCase = true).assertCountEquals(0)
        rule.onNodeWithText("Set your budget").performClick()
        assertEquals(1, budget)
    }

    @Test fun noTransactionsShowsTheFirstExpenseCalloutAndNoNudgeOrForecast() {
        val model = HomeFixtures.noTransactions()
        assertEquals(HomeState.NoTransactions, model.state)
        show(HomeFixtures.state(model))
        rule.onNodeWithText("No expenses this period yet").assertExists()
        rule.onNodeWithText("Your full plan is still intact — log the first one").assertExists()
        rule.onAllNodesWithText("Nothing logged today").assertCountEquals(0)
        rule.onAllNodesWithText("Month-end forecast", ignoreCase = true).assertCountEquals(0)
    }

    @Test fun insufficientDataSaysHowManyDaysTheForecastStillNeeds() {
        val model = HomeFixtures.insufficientData()
        assertEquals(HomeState.InsufficientData, model.state)
        show(HomeFixtures.state(model, today = LocalDate.parse("2026-07-30")))
        rule.onNodeWithText("The forecast needs 5 days of data — 2 to go. Two days of spending would project a fiction.")
            .performScrollTo().assertExists()
        rule.onAllNodesWithText("Month-end forecast", ignoreCase = true).assertCountEquals(0)
        rule.onNodeWithText("Day 3 of 31 · 29 left").assertExists()
    }

    @Test fun readyShowsTheMonthEndForecastWithItsStatusTag() {
        val model = HomeFixtures.ready()
        assertEquals(HomeState.Ready, model.state)
        show(HomeFixtures.state(model))
        rule.onNodeWithText("Safe to spend today", ignoreCase = true).assertExists()
        rule.onNodeWithText("Day 15 of 31 · 17 left").assertExists()
        rule.onNodeWithText("Month-end forecast", ignoreCase = true).performScrollTo().assertExists()
        // ₹17,823 over 15 of 31 days projects ₹36,834 against ₹21,000 budgeted.
        rule.onNodeWithText("Over budget", ignoreCase = true).assertExists()
        rule.onNodeWithText("₹17,823").assertExists()
        rule.onNodeWithText("₹36,834").assertExists()
        rule.onNodeWithText("₹21,000").assertExists()
        rule.onNodeWithText("+₹15,834").assertExists()
    }

    @Test fun movingTooFastListsTheWorstCategoryAndBothLinksOpenBudget() {
        var budget = 0
        show(HomeFixtures.state(HomeFixtures.ready()), HomeActions(onBudget = { budget++ }))
        rule.onNodeWithText("Moving too fast", ignoreCase = true).performScrollTo().assertExists()
        rule.onNodeWithText("₹333 over limit").performScrollTo().assertExists()
        rule.onNodeWithText("All limits").performScrollTo().performClick()
        rule.onNodeWithText("Groceries").performScrollTo().performClick()
        assertEquals(2, budget)
    }

    @Test fun theNudgeKeepsTheStreakAliveWhenNothingIsLoggedToday() {
        val logs = mutableListOf<LocalDate?>()
        show(HomeFixtures.state(HomeFixtures.ready()), HomeActions(onLog = { logs += it }))
        rule.onNodeWithText("Nothing logged today").assertExists()
        rule.onNodeWithText("Keep the 14-day streak alive · never miss twice").performClick()
        assertEquals(listOf<LocalDate?>(null), logs)
        rule.onAllNodesWithText("You missed yesterday").assertCountEquals(0)
    }

    @Test fun afterOneMissedDayTheCatchUpLogsYesterdayThenToday() {
        val logs = mutableListOf<LocalDate?>()
        show(HomeFixtures.state(HomeFixtures.missedYesterday()), HomeActions(onLog = { logs += it }))
        rule.onNodeWithText("You missed yesterday").assertExists()
        rule.onNodeWithText("Keep the 13-day streak alive · freeze available").assertExists()
        rule.onNodeWithText("Log yesterday").performScrollTo().performClick()
        rule.onNodeWithText("Log today").performScrollTo().performClick()
        assertEquals(listOf(LocalDate.parse("2026-08-10"), null), logs)
    }

    @Test fun whenTheCapBindsTheHeldBackAmountIsShown() {
        val model = HomeFixtures.capped()
        assertTrue(model.safeToSpend!!.capApplied)
        show(HomeFixtures.state(model, today = LocalDate.parse("2026-08-26")))
        rule.onNodeWithText("₹150").assertExists() // floor(1.5 × ₹100 baseline)
        rule.onNodeWithText("Capped at 1.5× baseline · ₹1,400 held back").assertExists()
    }

    @Test fun withoutTheCapThereIsNoCapNote() {
        show(HomeFixtures.state(HomeFixtures.ready()))
        rule.onAllNodesWithText("Capped at 1.5× baseline", substring = true).assertCountEquals(0)
    }

    @Test fun theBellOpensTheNotificationSheetAndTheDotsOpenTheMenu() {
        val opened = mutableListOf<HomeSheet>()
        show(HomeFixtures.state(HomeFixtures.ready()), HomeActions(onOpenSheet = { opened += it }))
        rule.onNodeWithContentDescription("Notifications").performClick()
        rule.onNodeWithContentDescription("Menu").performClick()
        assertEquals(listOf(HomeSheet.Notifications, HomeSheet.Menu), opened)
    }

    @Test fun theNotificationSheetPreviewsTheReminderIntentionAndStreak() {
        var logged = false
        var settings = false
        show(
            HomeFixtures.state(HomeFixtures.ready(), sheet = HomeSheet.Notifications),
            HomeActions(onLog = { logged = it == null }, onSettings = { settings = true }),
        )
        rule.onNodeWithText("One a day", ignoreCase = true).assertExists()
        rule.onNodeWithText("Daily log reminder").assertExists()
        rule.onNodeWithText("Today, 8:30 pm").assertExists()
        rule.onNodeWithText("Two minutes: log what you spent today. Streak at 14 days.").assertExists()
        rule.onNodeWithText("Your intention", ignoreCase = true).assertExists()
        rule.onNodeWithText("After dinner, I log what I spent").assertExists()
        rule.onNodeWithText("14-day streak · longest 14").assertExists()
        rule.onNodeWithText("Change the time or intention").performClick()
        rule.onNodeWithText("Log now").performScrollTo().performClick()
        assertTrue(logged && settings)
    }

    @Test fun theNotificationSheetWithoutAReminderTimeOrIntentionSaysSo() {
        show(HomeFixtures.state(HomeFixtures.ready(), sheet = HomeSheet.Notifications, reminder = Reminder(null, null)))
        rule.onNodeWithText("No reminder time set").assertExists()
        rule.onAllNodesWithText("Your intention", ignoreCase = true).assertCountEquals(0)
    }

    @Test fun theMenuSheetOffersCategoriesSettingsAccountsAndRecurringAsPhase2() {
        var categories = false
        var settings = false
        var accounts = false
        show(
            HomeFixtures.state(HomeFixtures.ready(), sheet = HomeSheet.Menu),
            HomeActions(onCategories = { categories = true }, onSettings = { settings = true }, onAccounts = { accounts = true }),
        )
        rule.onNodeWithText("Recurring").assertExists()
        rule.onNodeWithText("Phase 2", ignoreCase = true).assertExists()
        rule.onNodeWithText("Categories").performClick()
        rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("Accounts").performClick()
        assertTrue(categories && settings && accounts)
    }
}
