package app.pennypulse.rules

import app.pennypulse.domain.content.ContentItem
import app.pennypulse.domain.content.ContentTone.CAUTIONARY
import app.pennypulse.domain.content.ContentTone.CELEBRATORY
import app.pennypulse.domain.content.ContentTone.ENCOURAGING
import app.pennypulse.domain.content.ContentTone.REFLECTIVE
import app.pennypulse.domain.event.TxnDirection
import app.pennypulse.domain.rules.AfterLogPrefs
import app.pennypulse.domain.rules.AmountStat
import app.pennypulse.domain.rules.CategoryFact
import app.pennypulse.domain.rules.CategoryUse
import app.pennypulse.domain.rules.QuoteMode
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** C2, written from Quote Engine.md, LLD 06 §5 and the P10 prompt (S4-C2, S4-C9): situations, guardrails, rotation, session. */
class SpecificQuoteRuleTest {
    private val clock = TestClock()
    private val sessions = SessionTracker(clock)
    private val prefs = FakePrefs()
    private val limits = FakeLimits()
    private val history = FakeHistory()
    private val stats = FakeStats()
    private val reader = FakeReader()
    private val shown = FakeContentHistory()
    private var language = "en"
    private var library: List<ContentItem> = emptyList()

    private val full = listOf(
        quoteItem("ess", "essential", ENCOURAGING),
        quoteItem("bud-c", "budget_crossed", CAUTIONARY),
        quoteItem("bud-r", "budget_crossed", REFLECTIVE),
        quoteItem("big", "big_purchase", REFLECTIVE),
        quoteItem("leak-c", "small_leaks", CAUTIONARY),
        quoteItem("leak-r", "small_leaks", REFLECTIVE),
        quoteItem("inc", "income", ENCOURAGING),
        quoteItem("mile", "milestone", CELEBRATORY),
    )

    init {
        library = full
        history.categories["food"] = CategoryFact("Food", essential = false)
        history.categories["rent"] = CategoryFact("Rent", essential = true)
        history.categories["salary"] = CategoryFact("Salary", essential = false)
    }

    private fun rule() = SpecificQuoteRule(prefs, limits, { listOf(80, 100) }, { library }, { language }, shown, history, stats, reader, sessions, clock)

    private suspend fun fire(event: app.pennypulse.domain.event.TransactionSaved = saved(category = "food")): PostLogCard? =
        rule().evaluate(PostLogContext(event, TODAY, sessions.current()))

    private fun usual(median: Long = 24_000, count: Int = 5) {
        stats.usual = AmountStat(median, 2_000, count)
    }

    private fun budgetAt(percent: Long) {
        reader.use = CategoryUse("p1", "Food", 100_000, percent * 1_000)
    }

    private fun quote(card: PostLogCard?) = assertIs<PostLogCard.Quote>(card)

    // 1. Essential or sensitive: never cautionary.

    @Test fun anEssentialCategoryGetsOnlyAnEncouragingLineWhateverElseMatches() = runTest {
        budgetAt(95) // would match "budget crossed" for anyone else
        usual()
        history.streak = 7
        val card = quote(fire(saved(category = "rent", amount = 900_000)))
        assertEquals("ess", card.contentId)
        assertEquals(PostLogWhy.EssentialSpend("Rent"), card.why)
    }

    @Test fun anEssentialCategoryWithNoEncouragingLineGetsNothingNotACautionaryOne() = runTest {
        library = full.filter { it.id != "ess" }
        budgetAt(95)
        assertNull(fire(saved(category = "rent")))
        assertTrue(shown.recorded.isEmpty())
    }

    @Test fun aCategoryTheAppDoesNotKnowCountsAsEssential() = runTest {
        history.categories.remove("food")
        budgetAt(95)
        assertEquals("ess", quote(fire()).contentId)
    }

    // The situations, top to bottom.

    @Test fun aBudgetAlreadyPastTheFirstWarningLineComesBeforeABigPurchase() = runTest {
        budgetAt(85)
        usual()
        val card = quote(fire(saved(category = "food", amount = 80_000)))
        assertTrue(card.contentId.startsWith("bud-"))
        assertEquals(PostLogWhy.BudgetState("Food", 85), card.why)
    }

    @Test fun aBigPurchaseIsMoreThanThreeTimesTheUsualAndWaitsForHistory() = runTest {
        usual()
        val card = quote(fire(saved(category = "food", amount = 72_001)))
        assertEquals("big", card.contentId)
        assertEquals(PostLogWhy.BigPurchase("Food", 3), card.why)
    }

    @Test fun exactlyThreeTimesIsNotABigPurchaseAndANewUserHasNoUsual() = runTest {
        usual()
        assertNull(fire(saved(category = "food", amount = 72_000)))
        usual(count = 4)
        assertNull(fire(saved(category = "food", amount = 900_000)), "4 entries is too little history")
        usual(median = 0)
        assertNull(fire(saved(category = "food", amount = 900_000)))
    }

    @Test fun threeSmallDiscretionaryEntriesInAWeekIsRepeatedSmallSpending() = runTest {
        usual()
        history.entries = listOf(entry("food", 20_000), entry("food", 15_000, 2), entry("food", 30_000, 6))
        val card = quote(fire(saved(category = "food", amount = 20_000)))
        assertTrue(card.contentId.startsWith("leak-"))
        assertEquals(PostLogWhy.RepeatedSmall("Food", 3, 7), card.why)
    }

    @Test fun twoSmallEntriesOrOldOrBigOnesDoNotCount() = runTest {
        usual()
        history.entries = listOf(entry("food", 20_000), entry("food", 15_000, 2), entry("food", 40_000, 3), entry("food", 15_000, 7), entry("rent", 1_000, 1))
        assertNull(fire(saved(category = "food", amount = 20_000)), "one is too big (> 150% of usual) and one is 7 days ago")
    }

    @Test fun anEssentialCategoryNeverCountsAsSmallLeaks() = runTest {
        usual()
        history.entries = List(4) { entry("rent", 1_000, it.toLong()) }
        library = full.filter { it.id != "ess" }
        assertNull(fire(saved(category = "rent", amount = 1_000)))
    }

    @Test fun incomeGetsAnIncomeLineEvenOnAMilestoneDay() = runTest {
        history.streak = 7
        val card = quote(fire(saved(category = "salary", direction = TxnDirection.IN, amount = 5_000_000)))
        assertEquals("inc", card.contentId)
        assertEquals(PostLogWhy.Income, card.why)
    }

    @Test fun aStreakMilestoneGetsACelebratoryLineAndAnyOtherDayGetsNothing() = runTest {
        history.streak = 30
        val card = quote(fire())
        assertEquals("mile", card.contentId)
        assertEquals(PostLogWhy.StreakMilestone(30), card.why)
        sessions.onBackground()
        clock.now = clock.now.plus(Duration.ofMinutes(31))
        sessions.onForeground()
        history.streak = 31
        assertNull(fire(), "the default situation never fills the slot")
    }

    // Guardrails and rotation.

    @Test fun atMostOneQuotePerSessionAndANewSessionAllowsAnother() = runTest {
        history.streak = 7
        library = full + quoteItem("mile-2", "milestone", CELEBRATORY)
        val first = quote(fire())
        assertTrue(sessions.current().quoteShown)
        assertNull(fire(), "same session")
        sessions.onBackground()
        clock.now = clock.now.plus(Duration.ofMinutes(29))
        sessions.onForeground()
        assertNull(fire(), "29 minutes away is the same session")
        sessions.onBackground()
        clock.now = clock.now.plus(Duration.ofMinutes(30))
        sessions.onForeground()
        val second = quote(fire())
        assertTrue(first.contentId != second.contentId, "no repeat within 30 days: the other milestone line")
    }

    @Test fun nothingShownInTheLastThirtyDaysComesBack() = runTest {
        history.streak = 7
        library = full.filter { it.id != "mile" } + quoteItem("m1", "milestone", CELEBRATORY) + quoteItem("m2", "milestone", CELEBRATORY)
        shown.shown["m1"] = clock.now.minus(Duration.ofDays(10))
        shown.shown["m2"] = clock.now.minus(Duration.ofDays(31))
        assertEquals("m2", quote(fire()).contentId)
    }

    @Test fun whenEverythingFitsWasShownRecentlyItFallsToTheNextSituationOrNothing() = runTest {
        history.streak = 7
        shown.shown["mile"] = clock.now.minus(Duration.ofDays(5))
        assertNull(fire())
        assertTrue(shown.recorded.isEmpty())
    }

    @Test fun theLeastRecentlyShownWinsAndNeverShownComesFirst() = runTest {
        history.streak = 7
        library = full.filter { it.id != "mile" } + listOf("m1", "m2", "m3").map { quoteItem(it, "milestone", CELEBRATORY) }
        shown.shown["m1"] = clock.now.minus(Duration.ofDays(40))
        shown.shown["m2"] = clock.now.minus(Duration.ofDays(35))
        assertEquals("m3", quote(fire()).contentId, "m3 was never shown")
        sessions.onBackground()
        clock.now = clock.now.plus(Duration.ofMinutes(31))
        sessions.onForeground()
        assertEquals("m1", quote(fire()).contentId, "of the two shown before, m1 is the older")
    }

    @Test fun theSameDayAndDataAlwaysPickTheSameQuote() = runTest {
        history.streak = 7
        library = full.filter { it.id != "mile" } + listOf("a", "b", "c", "d").map { quoteItem(it, "milestone", CELEBRATORY) }
        val picks = (1..3).map {
            val fresh =
                SpecificQuoteRule(prefs, limits, {
                    listOf(80, 100)
                }, { library }, { language }, FakeContentHistory(), history, stats, reader, SessionTracker(clock), clock)
            quote(fresh.evaluate(PostLogContext(saved(category = "food"), TODAY, SessionState(1, false)))).contentId
        }
        assertEquals(1, picks.toSet().size, "deterministic: $picks")
    }

    @Test fun neverTwoCautionaryLinesInARow() = runTest {
        usual()
        history.entries = listOf(entry("food", 20_000), entry("food", 15_000, 2), entry("food", 30_000, 6))
        library = listOf(quoteItem("c1", "small_leaks", CAUTIONARY), quoteItem("c2", "small_leaks", CAUTIONARY), quoteItem("r1", "small_leaks", REFLECTIVE))
        shown.shown["c1"] = clock.now.minus(Duration.ofDays(5)) // the last quote was cautionary
        assertEquals("r1", quote(fire(saved(category = "food", amount = 20_000))).contentId)
        // After a reflective one, a cautionary line is fine again.
        sessions.onBackground()
        clock.now = clock.now.plus(Duration.ofMinutes(31))
        sessions.onForeground()
        shown.shown["r1"] = clock.now.minus(Duration.ofDays(1))
        assertEquals("c2", quote(fire(saved(category = "food", amount = 20_000, id = "t2"))).contentId)
    }

    // Settings: Quotes On / Encouraging only / Off.

    @Test fun encouragingOnlyKeepsEncouragingAndCelebratoryLines() = runTest {
        prefs.value = AfterLogPrefs(quotes = QuoteMode.ENCOURAGING_ONLY)
        usual()
        assertNull(fire(saved(category = "food", amount = 80_000)), "a big purchase has only a reflective line")
        assertEquals("inc", quote(fire(saved(category = "salary", direction = TxnDirection.IN, id = "t2"))).contentId)
        sessions.onBackground()
        clock.now = clock.now.plus(Duration.ofMinutes(31))
        sessions.onForeground()
        history.streak = 7
        assertEquals("mile", quote(fire(saved(id = "t3", category = "food"))).contentId)
    }

    @Test fun offShowsNoQuoteAndRecordsNothing() = runTest {
        prefs.value = AfterLogPrefs(quotes = QuoteMode.OFF)
        history.streak = 7
        assertNull(fire())
        assertTrue(shown.recorded.isEmpty())
        assertEquals(false, sessions.current().quoteShown)
    }

    @Test fun theUsersLanguageIsPreferredAndEnglishIsTheFallback() = runTest {
        history.streak = 7
        library = full + quoteItem("mile-hi", "milestone", CELEBRATORY, lang = "hi")
        language = "hi"
        assertEquals("mile-hi", quote(fire()).contentId)
        sessions.onBackground()
        clock.now = clock.now.plus(Duration.ofMinutes(31))
        sessions.onForeground()
        assertEquals("mile", quote(fire(saved(id = "t2", category = "food"))).contentId, "nothing left in Hindi (shown today): English")
        language = "ta"
        sessions.onBackground()
        clock.now = clock.now.plus(Duration.ofMinutes(31))
        sessions.onForeground()
        shown.shown.clear()
        assertEquals("mile", quote(fire(saved(id = "t3", category = "food"))).contentId, "no Tamil items at all: English")
    }

    @Test fun aQuoteIsRecordedAndMarksTheSession() = runTest {
        history.streak = 7
        val card = quote(fire())
        assertEquals(listOf(card.contentId), shown.recorded)
        assertEquals("Penny Pulse", card.source)
        assertTrue(sessions.current().quoteShown)
    }

    @Test fun transfersAndSavesWithNoCategoryGetNothing() = runTest {
        history.streak = 7
        assertNull(fire(saved(category = null)))
        assertNull(fire(saved(category = null, direction = TxnDirection.TRANSFER)))
    }
}
