package app.pennypulse.rules

import app.pennypulse.domain.content.ContentItem
import app.pennypulse.domain.event.TxnDirection
import app.pennypulse.domain.rules.AfterLogPrefs
import app.pennypulse.domain.rules.CategoryFact
import app.pennypulse.domain.rules.CategoryUse
import app.pennypulse.domain.rules.PeriodFact
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private class FixedSource(private val result: InsightCandidate?, private val fails: Boolean = false) : InsightSource {
    override suspend fun candidate(ctx: PostLogContext): InsightCandidate? {
        if (fails) error("boom")
        return result
    }
}

private fun cand(kind: InsightKind, situation: String, score: Int, vararg values: Pair<String, String>) = InsightCandidate(
    kind,
    situation,
    score,
    mapOf(*values),
)

/** C3 (Post-Log Insights.md, LLD 06 §6): the best score wins, pace wins ties, wording comes from content with the placeholders filled on the phone. */
class InsightRuleTest {
    private val prefs = FakePrefs()
    private var language = "en"
    private var library: List<ContentItem> = emptyList()

    private fun rule(vararg sources: InsightSource) = InsightRule(prefs, sources.toSet(), { library }, { language })

    private suspend fun run(vararg sources: InsightSource) = rule(*sources).evaluate(ctx())

    @Test fun theMostUsefulInsightWinsAndItsWordingIsFilledOnThePhone() = runTest {
        library = listOf(
            wordingItem("w-pace", "pace_over", "{category} is at {percent}% of its limit with {elapsed}% of the month gone."),
            wordingItem("w-streak", "streak", "{days} days logged in a row."),
        )
        val card = run(
            FixedSource(cand(InsightKind.STREAK, "streak", 60, "days" to "12")),
            FixedSource(cand(InsightKind.PACE, "pace_over", 80, "category" to "Food", "percent" to "62", "elapsed" to "55")),
        )
        assertEquals(PostLogCard.Insight("w-pace", "Food is at 62% of its limit with 55% of the month gone.", PostLogWhy.Insight(InsightKind.PACE)), card)
    }

    @Test fun budgetPaceWinsATie() = runTest {
        library =
            listOf(wordingItem("w-pace", "pace_on", "Pace."), wordingItem("w-last", "vs_last_month_less", "Last."), wordingItem("w-rep", "repetition", "Rep."))
        val tied = listOf(
            FixedSource(cand(InsightKind.REPETITION, "repetition", 70, "count" to "3")),
            FixedSource(cand(InsightKind.VS_LAST_MONTH, "vs_last_month_less", 70)),
            FixedSource(cand(InsightKind.PACE, "pace_on", 70)),
        )
        assertEquals("w-pace", assertIs<PostLogCard.Insight>(run(*tied.toTypedArray())).contentId)
        // The rest of the tie follows the catalogue order, whatever order the sources were registered in.
        assertEquals("w-last", assertIs<PostLogCard.Insight>(run(*tied.reversed().drop(1).toTypedArray())).contentId)
    }

    @Test fun aWinnerWithNoWordingGivesWayToTheNextInsight() = runTest {
        library = listOf(wordingItem("w-streak", "streak", "{days} days logged in a row."))
        val card = assertIs<PostLogCard.Insight>(
            run(FixedSource(cand(InsightKind.PACE, "pace_over", 80)), FixedSource(cand(InsightKind.STREAK, "streak", 60, "days" to "12"))),
        )
        assertEquals("12 days logged in a row.", card.text)
        assertEquals(PostLogWhy.Insight(InsightKind.STREAK), card.why)
    }

    @Test fun wordingThatNamesAValueTheRuleDidNotSupplyIsNeverShownHalfFilled() = runTest {
        library = listOf(wordingItem("bad", "streak", "{days} days, {who}!"), wordingItem("good", "streak", "{days} days."))
        assertEquals("good", assertIs<PostLogCard.Insight>(run(FixedSource(cand(InsightKind.STREAK, "streak", 60, "days" to "12")))).contentId)
        library = listOf(wordingItem("bad", "streak", "{days} days, {who}!"))
        assertNull(run(FixedSource(cand(InsightKind.STREAK, "streak", 60, "days" to "12"))))
    }

    @Test fun nothingToSayShowsNothing() = runTest {
        library = listOf(wordingItem("w", "streak", "{days}."))
        assertNull(run())
        assertNull(run(FixedSource(null)))
    }

    @Test fun theSettingTurnsInsightsOff() = runTest {
        library = listOf(wordingItem("w", "streak", "{days} days."))
        prefs.value = AfterLogPrefs(insights = false)
        assertNull(run(FixedSource(cand(InsightKind.STREAK, "streak", 60, "days" to "12"))))
    }

    @Test fun aBrokenInsightNeverCostsTheUserTheOthers() = runTest {
        library = listOf(wordingItem("w", "streak", "{days} days."))
        assertEquals(
            "w",
            assertIs<PostLogCard.Insight>(run(FixedSource(null, fails = true), FixedSource(cand(InsightKind.STREAK, "streak", 60, "days" to "12")))).contentId,
        )
    }

    @Test fun theUsersLanguageIsPreferredAndEnglishIsTheFallback() = runTest {
        library = listOf(wordingItem("w-en", "streak", "{days} days."), wordingItem("w-hi", "streak", "{days} दिन।", lang = "hi"))
        val streak = FixedSource(cand(InsightKind.STREAK, "streak", 60, "days" to "12"))
        language = "hi"
        assertEquals("12 दिन।", assertIs<PostLogCard.Insight>(run(streak)).text)
        language = "ta"
        assertEquals("12 days.", assertIs<PostLogCard.Insight>(run(streak)).text)
    }

    @Test fun theSameDayAlwaysPicksTheSameWording() = runTest {
        library = listOf("a", "b", "c").map { wordingItem(it, "streak", "$it {days}") }
        val streak = FixedSource(cand(InsightKind.STREAK, "streak", 60, "days" to "12"))
        assertEquals(1, (1..3).map { assertIs<PostLogCard.Insight>(run(streak)).contentId }.toSet().size)
    }
}

/** The six insights, each from its own rule (LLD 06 §6). Period: 28 Jul-27 Aug, today 11 Aug (day 15 of 31); the one before: 28 Jun-27 Jul. */
class InsightSourcesTest {
    private val history = FakeHistory()
    private val reader = FakeReader()
    private val limits = FakeLimits()

    init {
        history.categories["food"] = CategoryFact("Food", essential = false)
        history.categories["rent"] = CategoryFact("Rent", essential = true)
        history.categories["salary"] = CategoryFact("Salary", essential = false)
        history.period = PeriodFact(LocalDate.of(2026, 7, 28), LocalDate.of(2026, 8, 27), LocalDate.of(2026, 6, 28), LocalDate.of(2026, 7, 27))
    }

    private fun food(amount: Long = 10_000, direction: TxnDirection = TxnDirection.OUT) = saved(category = "food", amount = amount, direction = direction)

    // Budget pace

    private suspend fun pace(spent: Long, today: LocalDate = TODAY): InsightCandidate? {
        reader.use = CategoryUse("p1", "Food", 100_000, spent)
        return PaceInsight(reader, history, limits).candidate(PostLogContext(food(), today, SessionState(1, false)))
    }

    @Test fun paceSaysWhetherSpendingIsAheadOnOrBehindTheShareOfThePeriodGone() = runTest {
        // 15 of 31 days = 48% of the period.
        val over = pace(62_000)!!
        assertEquals(InsightCandidate(InsightKind.PACE, "pace_over", 80, mapOf("category" to "Food", "percent" to "62", "elapsed" to "48")), over)
        assertEquals("pace_on", pace(50_000)!!.situation)
        assertEquals("pace_on", pace(43_000)!!.situation, "within 5 points either way")
        assertEquals("pace_under", pace(30_000)!!.situation)
    }

    @Test fun paceWaitsForAFewDaysAndNeedsALimit() = runTest {
        assertNull(pace(62_000, today = LocalDate.of(2026, 7, 29)), "day 2 of the period")
        assertEquals("pace_over", pace(62_000, today = LocalDate.of(2026, 7, 30))!!.situation)
        reader.use = null
        assertNull(PaceInsight(reader, history, limits).candidate(ctx(food())))
        assertNull(PaceInsight(reader, history, limits).candidate(ctx(saved(direction = TxnDirection.IN, category = "salary"))))
    }

    // The same point last month

    private suspend fun lastMonth(): InsightCandidate? = LastMonthInsight(history, limits).candidate(ctx(food()))

    @Test fun lastMonthComparesTheSameNumberOfDays() = runTest {
        // Today is day 15 of the period, so last month counts 28 Jun to 12 Jul.
        history.entries = listOf(
            entry("food", 150_000).copy(occurredOn = LocalDate.of(2026, 7, 5)),
            entry("food", 50_000).copy(occurredOn = LocalDate.of(2026, 7, 20)), // after the same point: not counted
            entry("rent", 900_000).copy(occurredOn = LocalDate.of(2026, 7, 6)),
            entry("food", 30_000).copy(occurredOn = LocalDate.of(2026, 8, 5)),
        )
        val less = lastMonth()!!
        assertEquals("vs_last_month_less", less.situation)
        assertTrue("1,200" in less.values.getValue("amount"), less.values.toString())
        assertEquals("Food", less.values["category"])
        history.entries = history.entries + entry("food", 400_000).copy(occurredOn = LocalDate.of(2026, 8, 8))
        assertEquals("vs_last_month_more", lastMonth()!!.situation)
    }

    @Test fun lastMonthNeedsAPreviousPeriodSomeSpendThenAndARealDifference() = runTest {
        history.entries =
            listOf(entry("food", 100_000).copy(occurredOn = LocalDate.of(2026, 7, 5)), entry("food", 95_000).copy(occurredOn = LocalDate.of(2026, 8, 5)))
        assertNull(lastMonth(), "a difference of ₹50 is under the minimum")
        history.entries = listOf(entry("food", 95_000).copy(occurredOn = LocalDate.of(2026, 8, 5)))
        assertNull(lastMonth(), "nothing then")
        history.period = history.period!!.copy(previousStartsOn = null, previousEndsOn = null)
        assertNull(lastMonth(), "no earlier period")
    }

    // Repetition

    private suspend fun repetition(category: String = "food") = RepetitionInsight(history, limits).candidate(ctx(saved(category = category)))

    @Test fun repetitionCountsTheEntriesOfTheLastWeekAndScoresMoreForMore() = runTest {
        history.entries = listOf(entry("food", 5_000), entry("food", 5_000, 3), entry("food", 5_000, 6), entry("food", 5_000, 7), entry("rent", 5_000, 1))
        assertEquals(InsightCandidate(InsightKind.REPETITION, "repetition", 63, mapOf("count" to "3", "category" to "Food", "days" to "7")), repetition())
        history.entries = listOf(entry("food", 5_000))
        assertNull(repetition(), "the first of the week is not a repetition")
    }

    @Test fun repetitionIsNeverAboutEssentials() = runTest {
        history.entries = List(4) { entry("rent", 5_000, it.toLong()) }
        assertNull(repetition("rent"))
    }

    // Streak

    @Test fun aStreakIsWorthSayingFromThreeDays() = runTest {
        history.streak = 12
        assertEquals(InsightCandidate(InsightKind.STREAK, "streak", 60, mapOf("days" to "12")), StreakInsight(history, limits).candidate(ctx()))
        history.streak = 2
        assertNull(StreakInsight(history, limits).candidate(ctx()))
    }

    // Firsts

    private suspend fun first(event: app.pennypulse.domain.event.TransactionSaved = food()) = FirstsInsight(history, limits).candidate(ctx(event))

    @Test fun firstsNeedTheFirstOfItsKindInAPeriodThatAlreadyHasHistory() = runTest {
        val others = listOf(entry("rent", 1, 5), entry("rent", 1, 4), entry("rent", 1, 3))
        history.entries = others + entry("food", 10_000)
        assertEquals(InsightCandidate(InsightKind.FIRST, "first_expense", 70, mapOf("category" to "Food")), first())
        history.entries = others + entry("food", 10_000) + entry("food", 10_000, 2)
        assertNull(first(), "not the first food entry")
        history.entries = others.drop(1) + entry("food", 10_000)
        assertNull(first(), "only two other entries: day one is not all firsts")
    }

    @Test fun aFirstIncomeIsWordedAsOne() = runTest {
        history.entries = listOf(entry("food", 1, 5), entry("food", 1, 4), entry("food", 1, 3), entry("salary", 5_000_000, direction = TxnDirection.IN))
        val salary = saved(category = "salary", direction = TxnDirection.IN, amount = 5_000_000)
        assertEquals("first_income", first(salary)!!.situation)
    }

    // No-spend days

    @Test fun noSpendDaysAreTheOnesTheUserConfirmedAndNeedAFew() = runTest {
        history.noSpend = 4
        assertEquals(InsightCandidate(InsightKind.NO_SPEND, "no_spend", 40, mapOf("count" to "4")), NoSpendInsight(history, limits).candidate(ctx()))
        history.noSpend = 1
        assertNull(NoSpendInsight(history, limits).candidate(ctx()))
    }

    private fun ctx(event: app.pennypulse.domain.event.TransactionSaved = food()) = PostLogContext(event, TODAY, SessionState(1, false))
}
