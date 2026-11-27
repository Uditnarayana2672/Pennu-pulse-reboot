package app.pennypulse.domain.behaviour

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.BehaviourFixtures.all
import app.pennypulse.domain.behaviour.BehaviourFixtures.analyse
import app.pennypulse.domain.behaviour.BehaviourFixtures.cat
import app.pennypulse.domain.behaviour.BehaviourFixtures.d
import app.pennypulse.domain.behaviour.BehaviourFixtures.e
import app.pennypulse.domain.behaviour.BehaviourFixtures.en
import app.pennypulse.domain.behaviour.BehaviourFixtures.one
import app.pennypulse.domain.behaviour.BehaviourFixtures.slice
import app.pennypulse.domain.money.Money
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P17 part E: the LLD 23 §14 forecast fixtures, the §6.1 table and the §6.5 month-end answer. */
class ForecastTest {
    private val forecast = setOf(SpendAsk.FORECAST)

    private fun rupees(n: Long) = Money.rupees(n)

    private fun days(from: String, to: String) = Coverage.days(d(from), d(to))

    private fun weekdays(from: String, to: String) = days(from, to).filter { it.dayOfWeek.value <= 5 }.map { it.toString() }

    private fun word(i: Int) = "${'a' + i / 26}${'a' + i % 26}"

    /** One ordinary entry every day, each worded differently, so no habit forms out of them. */
    private fun ordinary(from: String, to: String, rupees: Long, category: String = "food") =
        days(from, to).mapIndexed { i, day -> e(day.toString(), rupees, category, "buy ${word(i)}") }

    private fun monthly(category: String, rupees: Long, day: Int, months: IntRange, note: String? = null) =
        months.map { e("2026-%02d-%02d".format(it, day), rupees, category, note) }

    /** Chart and sentences read one result: both lines end at the totals the text says. */
    private fun assertChartEndsAtText(f: ForecastResult) {
        listOf(f.scope, f.overall).plus(f.categories.map { it.trajectory }).forEach { t ->
            assertEquals(t.actual, t.actualByDay.last().amount)
            if (t.projected) {
                if (t.forecastByDay.size > 1) assertEquals(t.actual, t.forecastByDay.first().amount, "the forecast starts at today's actual")
                assertEquals(t.total, t.forecastByDay.last().amount)
            }
        }
        f.scenarios.plus(listOfNotNull(f.selected)).forEach { assertEquals(it.total, it.byDay.last().amount, it.kind.name) }
    }

    // Overall month: ₹29,500, ₹500 left; one more ₹3,000 outing → ₹32,500

    private val month = slice(
        monthly("rent", 8_000, 1, 8..11) + monthly("emi", 5_000, 1, 8..11) + monthly("bills", 1_500, 28, 8..10) +
            ordinary("2026-08-01", "2026-11-24", 500),
        cat("rent", 8_000, template = "rent_housing", flexibility = 1),
        cat("emi", 5_000, template = "emi_loans", flexibility = 1),
        cat("bills", 1_500, flexibility = 2),
        cat("food", 15_500),
    )

    @Test fun theMonthFinishesAtTwentyNineThousandFiveHundredWithFiveHundredLeft() {
        val a = analyse(month, QuestionFrame(asks = forecast), "2026-11-24")
        val f = checkNotNull(a.forecast)
        assertEquals(rupees(25_000), f.overall.actual)
        assertEquals(rupees(1_500), f.overall.bills)
        assertEquals(rupees(3_000), f.overall.habits + f.overall.ordinary)
        assertEquals(rupees(29_500), f.overall.total)
        assertEquals(rupees(500), f.overall.headroom)
        assertEquals("At this pace you'll finish at about ₹29,500 by 30 Nov, ₹500 under your ₹30,000 plan.", a.en().first())
        assertTrue("Bills (₹1,500) is due around 28 Nov; it's included." in a.en(), a.en().toString())
        // The commitment is one step on its own date.
        val line = f.overall.forecastByDay.associate { it.date to it.amount }
        assertEquals(rupees(2_000), line.getValue(d("2026-11-28")) - line.getValue(d("2026-11-27")))
        assertTrue(f.scenarios.isEmpty(), "nothing to change when the month ends under the plan")
        assertChartEndsAtText(f)
    }

    @Test fun oneMoreOutingMakesItThirtyTwoThousandFiveHundredAndChangesNoData() {
        val frame = QuestionFrame(asks = setOf(SpendAsk.FORECAST, SpendAsk.WHAT_IF), whatIfs = listOf(WhatIf.MoreOccasion(rupees(3_000))))
        val a = analyse(month, frame, "2026-11-24")
        val f = checkNotNull(a.forecast)
        val selected = checkNotNull(f.selected)
        assertEquals(rupees(32_500), selected.total)
        assertEquals(rupees(2_500), selected.gap)
        assertEquals(rupees(29_500), f.overall.total, "a what-if never changes the forecast or the data")
        assertEquals(rupees(25_000), a.total)
        assertTrue("With that added, you'd finish at about ₹32,500 instead of ₹29,500, ₹3,000 more, still ₹2,500 over." in a.en(), a.en().toString())
        assertEquals(selected, f.chartWhatIf)
        assertChartEndsAtText(f)
    }

    // Food with ₹400 left: ₹9,280 / ₹8,980 / ₹8,680, gap ₹680

    private val tightFood = slice(
        weekdays("2026-11-02", "2026-11-20").flatMap { listOf(e(it, 180, "food", "lunch"), e(it, 100, "food", "tea")) } +
            e("2026-11-14", 3_400, "food", "party order"),
        cat("food", 8_000),
    )

    private fun tight(vararg whatIfs: WhatIf) = analyse(
        tightFood,
        QuestionFrame(asks = forecast, categoryIds = setOf("food"), whatIfs = whatIfs.toList()),
        "2026-11-20",
    )

    @Test fun foodWithFourHundredLeftEndsAtNineThousandTwoHundredEighty() {
        val a = tight()
        val f = checkNotNull(a.forecast)
        assertEquals(rupees(7_600), f.scope.actual)
        assertEquals(rupees(9_280), f.scope.total)
        assertEquals(rupees(1_280), f.scope.excess)
        val lunch = f.habits.first()
        assertEquals(rupees(1_080), lunch.remaining)
        assertEquals(6, lunch.expectedTimes)
        assertEquals(rupees(600), f.habits.last().remaining)
        val facts = a.en()
        assertEquals("At this pace Food will reach about ₹9,280 by 30 Nov, ₹1,280 over its ₹8,000 budget.", facts.first())
        assertTrue("Your \"lunch\" payments alone are expected to add ₹1,080, more than the ₹400 left." in facts, facts.toString())
        assertChartEndsAtText(f)
    }

    @Test fun skippingThreeAndThenAllSixSnacksLeavesSixHundredEightyOver() {
        val tea = checkNotNull(tight().forecast).habits.last()
        val three = checkNotNull(tight(WhatIf.SkipHabit(tea.id, 3)).forecast?.selected)
        assertEquals(rupees(8_980), three.total)
        val all = checkNotNull(tight(WhatIf.SkipHabit(tea.id)).forecast?.selected)
        assertEquals(rupees(8_680), all.total)
        assertEquals(rupees(680), all.gap)
        assertTrue(tight(WhatIf.SkipHabit(tea.id)).en().any { it.endsWith("₹600 less, still ₹680 over.") })
        // The realistic saving (₹300–600) is offered as information, with the gap that remains.
        val scenarios = checkNotNull(tight().forecast).scenarios.filter { it.habitId == tea.id }.associateBy { it.kind }
        assertEquals(rupees(300), scenarios.getValue(ScenarioKind.HALVE_HABIT).saving)
        assertEquals(rupees(600), scenarios.getValue(ScenarioKind.STOP_HABIT).saving)
    }

    @Test fun aSkipCanNeverSaveMoreThanTheHabitStillHas() {
        val tea = checkNotNull(tight().forecast).habits.last()
        assertEquals(rupees(600), tight(WhatIf.SkipHabit(tea.id, 40)).forecast?.selected?.saving)
        assertNull(tight(WhatIf.SkipHabit("H9")).forecast?.selected, "an unknown habit changes nothing")
    }

    @Test fun withoutOneOffSpendingTheForecastDropsByIt() {
        val s = checkNotNull(tight(WhatIf.WithoutOccasion(d("2026-11-14"))).forecast?.selected)
        assertEquals(rupees(5_880), s.total)
        assertEquals(rupees(3_400), s.saving)
    }

    // Small leaks: ₹675 so far → ₹1,215 by month-end, 15% of the budget

    private val leakDays = weekdays("2026-11-05", "2026-11-18")
    private val leaks = slice(
        leakDays.filterIndexed { i, _ -> i % 2 == 0 }.map { e(it, 35, "food", "namma coffee") } + leakDays.map { e(it, 50, "food", "bakery") },
        cat("food", 8_000),
    )

    @Test fun smallLeaksOfSixHundredSeventyFiveBecomeTwelveHundredFifteen() {
        val a = analyse(leaks, QuestionFrame(asks = setOf(SpendAsk.PATTERNS)), "2026-11-18")
        val habits = checkNotNull(a.forecast).habits
        assertEquals(listOf(rupees(900), rupees(315)), habits.map { it.monthEnd })
        assertEquals(listOf(rupees(400), rupees(140)), habits.map { it.remaining })
        val together = a.one(FindingType.SMALL_LEAKS_TOGETHER)
        assertEquals(
            "Together these 2 small habits come to ₹675 so far, ₹540 more if they continue, ₹1,215 by 30 Nov: 15% of your Food budget.",
            FindingTemplates.render(together, Language.EN, FindingSlots.Plain, 2026),
        )
    }

    @Test fun aHabitSeenOnHalfTheDaysIsForecastAtHalfTheRate() {
        val coffee = checkNotNull(analyse(leaks, QuestionFrame(asks = forecast), "2026-11-18").forecast).habits.last()
        assertEquals(5, coffee.routine.matchedDays)
        assertEquals(10, coffee.routine.observedDays)
        assertEquals(8, coffee.remainingDays)
        assertEquals(4, coffee.expectedTimes)
    }

    // Thin data

    @Test fun twoLoggedDaysGiveFactsAndNoProjection() {
        val s = slice(
            listOf(e("2026-11-03", 400, "food"), e("2026-11-20", 300, "food")) + monthly("bills", 1_500, 28, 8..10),
            cat("food", 500),
            cat("bills", 1_500, flexibility = 2),
        )
            .let { it.copy(entries = it.entries.filter { entry -> entry.date >= d("2026-11-01") }) }
        val a = analyse(s, QuestionFrame(asks = setOf(SpendAsk.FORECAST, SpendAsk.OVERRUN)), "2026-11-25")
        val f = checkNotNull(a.forecast)
        assertTrue(!f.projected)
        assertTrue(f.scope.forecastByDay.isEmpty())
        assertTrue(f.habits.isEmpty() && f.scenarios.isEmpty() && f.selected == null)
        assertEquals(f.scope.actual + f.scope.bills, f.scope.total)
        assertTrue(a.en().any { it.startsWith("There aren't enough logged days to project the rest of the period. So far: ₹700") }, a.en().toString())
        assertTrue(a.en().none { "At this pace you'll finish" in it })
    }

    @Test fun aPastPeriodHasNoForecast() {
        val a = analyse(month, QuestionFrame(asks = forecast, period = FramePeriod.LastPeriod), "2026-11-24")
        assertNull(a.forecast)
        assertEquals(listOf("That period is over, so there is nothing left to forecast."), a.en())
    }

    // §6.1: commitments

    @Test fun aPaidCommitmentHasNothingLeftAndAnOccasionalOneIsNotExpected() {
        val s = slice(
            monthly("rent", 8_000, 1, 8..11) + monthly("insurance", 3_000, 20, 8..8) + ordinary("2026-08-01", "2026-11-24", 100),
            cat("rent", 8_000, template = "rent_housing", flexibility = 1),
            cat("insurance", 3_000, flexibility = 1),
            cat("food", 5_000),
        )
        val f = checkNotNull(analyse(s, QuestionFrame(asks = forecast), "2026-11-24").forecast)
        assertEquals(Money.ZERO, f.overall.bills)
        assertTrue(f.dues.isEmpty())
    }

    @Test fun anUnseenBillIsCountedOnceAndSaid() {
        val s = slice(
            monthly("bills", 1_500, 20, 8..10) + ordinary("2026-08-01", "2026-11-24", 100),
            cat("bills", 1_500, flexibility = 2),
            cat("food", 5_000),
        )
        val a = analyse(s, QuestionFrame(asks = forecast), "2026-11-24")
        val due = checkNotNull(a.forecast).dues.single()
        assertTrue(due.unseen)
        assertEquals(rupees(1_500), a.forecast?.overall?.bills)
        assertTrue("Bills (₹1,500), expected around 20 Nov, hasn't shown up yet; it's counted once." in a.en(), a.en().toString())
    }

    @Test fun aSubscriptionInsideAnotherCategoryIsStillDue() {
        val s = slice(
            monthly("fun", 499, 27, 8..10, "netflix") + ordinary("2026-08-01", "2026-11-24", 100),
            cat("fun", 2_000, template = "entertainment"),
            cat("food", 5_000),
        )
        val f = checkNotNull(analyse(s, QuestionFrame(asks = forecast), "2026-11-24").forecast)
        assertEquals(listOf(rupees(499)), f.dues.map { it.amount })
        assertEquals(rupees(499), f.category("fun")?.trajectory?.total)
    }

    // §6.1: one-offs

    @Test fun aOneOffThatComesBackEveryPeriodIsExpectedAndAOneTimeOneIsNot() {
        val base = ordinary("2026-08-01", "2026-11-20", 100)
        // Amounts more than 10% apart, so this is a returning one-off and not a bill (§4.3 rule 3).
        val dinners = listOf("2026-08-28" to 1_500L, "2026-09-27" to 2_000L, "2026-10-28" to 2_600L).map { (day, spent) ->
            e(day, spent, "food", "club dinner")
        }
        val once = e("2026-10-27", 5_000, "food", "wedding gift hamper")
        val f = checkNotNull(analyse(slice(base + dinners + once, cat("food", 8_000)), QuestionFrame(asks = forecast), "2026-11-20").forecast)
        assertEquals(rupees(2_000), f.overall.occasions)
        assertChartEndsAtText(f)
    }

    // §6.2 category against overall

    @Test fun foodCanEndOverWhileTheMonthEndsUnderAndBothAreSaid() {
        val s = slice(ordinary("2026-08-01", "2026-11-24", 200), cat("food", 5_000), cat("transport", 9_000))
        val a = analyse(s, QuestionFrame(asks = forecast, categoryIds = setOf("food")), "2026-11-24")
        val f = checkNotNull(a.forecast)
        assertTrue(f.scope.over && !f.overall.over)
        assertTrue(a.en().any { it.startsWith("Overall the period is still heading under the ₹14,000 plan") }, a.en().toString())
    }

    // §6.5 the month-end answer

    private val overspending = slice(
        ordinary("2026-08-01", "2026-11-18", 300) +
            weekdays("2026-10-22", "2026-11-18").map { e(it, 60, "snacks", "bakery") } +
            monthly("family", 2_000, 5, 8..11) + ordinary("2026-11-01", "2026-11-18", 50, "family"),
        cat("food", 6_000),
        cat("snacks", 5_000),
        cat("family", 2_000, template = "family_support"),
    )

    @Test fun anOverspendingAnswerSaysWhereItIsHeadingAndWhatWouldChangeIt() {
        val a = analyse(overspending, QuestionFrame(asks = setOf(SpendAsk.OVERRUN)), "2026-11-18")
        val f = checkNotNull(a.forecast)
        assertTrue(f.anyOver)
        assertTrue(a.findings.any { it.type == FindingType.FORECAST }, a.en().toString())
        assertTrue(
            a.findings.any {
                it.type == FindingType.SCENARIO_COMBINED ||
                    it.type == FindingType.SCENARIO_HABIT ||
                    it.type == FindingType.SCENARIO_ALLOWANCE
            },
        )
        assertTrue(a.en().any { it.startsWith("At this pace") }, "the forecast is never crowded out: ${a.en()}")
        assertTrue(a.en().any { it.startsWith("If ") }, "what would change it is said: ${a.en()}")
        assertTrue(a.en().any { "if this continues" in it }, "the habit behind it is said: ${a.en()}")
        assertTrue(a.en().size <= Analysis.MAX_FACTS)
        assertTrue(a.en().none { "should" in it })
    }

    @Test fun theExcessBreakdownAddsUpAndProtectedSpendingIsNeverAScenario() {
        val f = checkNotNull(analyse(overspending, QuestionFrame(asks = forecast), "2026-11-18").forecast)
        val b = checkNotNull(f.breakdown)
        assertEquals(b.excess.minor, b.categories.sumOf { it.second.minor } + b.habitsOutside.minor + b.other.minor)
        assertTrue(f.category("family")?.trajectory?.over == true)
        assertTrue(f.scenarios.none { it.categoryId == "family" }, "family support is protected")
        assertTrue(f.scenarios.isNotEmpty())
        f.scenarios.forEach { assertEquals(f.scope.total - it.saving, it.total) }
        val combined = checkNotNull(f.combined)
        assertTrue(combined.saving <= f.scope.habits + f.scope.ordinary, "no rupee is saved twice")
        assertChartEndsAtText(f)
    }

    @Test fun overPaceNeedsTheForecastToCrossTheLimit() {
        // 500 a day on three days is far ahead of pace, but they are one-offs: the everyday ₹50 doesn't reach the limit.
        val entries = BehaviourFixtures.daily("2026-11-01", "2026-11-16", 50, "food") +
            listOf("2026-11-17", "2026-11-18", "2026-11-19").map { e(it, 500, "food") }
        val a = analyse(slice(entries, cat("food", 3_000)), QuestionFrame(asks = setOf(SpendAsk.OVERRUN)), "2026-11-19")
        assertEquals(PaceVerdict.ON_PACE, a.verdicts.single().verdict)
        assertTrue(a.all(FindingType.OVER_PACE).isEmpty())
    }

    @Test fun aSteadyPaceAboveTheLimitGivesTheForecastsCrossingDay() {
        val a = analyse(slice(ordinary("2026-08-01", "2026-11-10", 250), cat("food", 5_000)), QuestionFrame(asks = setOf(SpendAsk.OVERRUN)), "2026-11-10")
        val verdict = a.verdicts.single()
        assertEquals(PaceVerdict.OVER_PACE, verdict.verdict)
        assertEquals(d("2026-11-21"), verdict.crossing)
        assertEquals(verdict.crossing, a.forecast?.category("food")?.trajectory?.crossing)
        assertEquals("cross", a.one(FindingType.OVER_PACE).variant)
    }

    // Properties

    @Test fun everyEntryHasOneBucketAndTheBucketsAddUpOverRandomLedgers() {
        val random = Random(23)
        val notes = listOf("lunch", "tea", "auto", null, "snack")
        repeat(40) { run ->
            val entries = days("2026-08-01", "2026-11-20").flatMap { day ->
                List(random.nextInt(4)) {
                    val amount = if (random.nextInt(40) == 0) 3_000L else 20L + random.nextInt(300)
                    e(day.toString(), amount, listOf("food", "transport", "bills")[random.nextInt(3)], notes[random.nextInt(notes.size)])
                }
            }
            val s = slice(entries, cat("food", 4_000 + run * 100L), cat("transport", 3_000), cat("bills", 2_000, flexibility = 2))
            val a = analyse(s, QuestionFrame(asks = setOf(SpendAsk.FORECAST, SpendAsk.PATTERNS)), "2026-11-20")
            val f = checkNotNull(a.forecast)
            val t = f.overall
            assertEquals(t.total, t.actual + t.bills + t.habits + t.ordinary + t.occasions)
            assertEquals(t.total.minor, f.categories.sumOf { it.trajectory.total.minor }, "categories add up to the whole")
            assertEquals(f.habits.sumOf { it.remaining.minor }, t.habits.minor, "habit steps are exactly the habits")
            // Each entry has one nature, and a routine entry is counted by one habit only: the first routine that matches it.
            val patterns = checkNotNull(a.patterns)
            val period = a.entries.filter { it.date <= d("2026-11-20") }
            assertEquals(t.actual.minor, period.groupBy(patterns::natureOf).values.sumOf { list -> list.sumOf { it.amount.minor } })
            val routine = period.filter { patterns.natureOf(it) == SpendNature.ROUTINE }
                .filter { entry -> f.habits.any { it.routine === patterns.routines.firstOrNull { r -> r.matches(entry) } } }
            assertEquals(routine.sumOf { it.amount.minor }, f.habits.sumOf { it.soFar.minor }, "run $run")
            assertTrue(t.forecastByDay.zipWithNext().all { (x, y) -> y.amount >= x.amount })
            if (t.low != null) assertTrue(checkNotNull(t.low) <= t.total && t.total <= checkNotNull(t.high))
            assertChartEndsAtText(f)
        }
    }

    @Test fun estimatesAreWholeRupees() {
        val uneven = slice(
            ordinary("2026-08-01", "2026-11-18", 301) + weekdays("2026-10-22", "2026-11-18").mapIndexed { i, day ->
                e(day, 57L + i % 3, "food", "bakery")
            },
            cat("food", 7_000),
        )
        val f = checkNotNull(analyse(uneven, QuestionFrame(asks = forecast), "2026-11-18").forecast)
        val estimates = listOfNotNull(f.scope.habits, f.scope.ordinary, f.scope.occasions, f.scope.low, f.scope.high) +
            f.habits.map { it.remaining } + f.scenarios.map { it.saving }
        estimates.forEach { assertEquals(0L, it.minor % 100, it.toString()) }
    }

    @Test fun exclusionsLeaveTheActualAndTheForecast() {
        val all = checkNotNull(analyse(month, QuestionFrame(asks = forecast), "2026-11-24").forecast).overall
        val without = analyse(month, QuestionFrame(asks = forecast, exclusions = Exclusions(natures = setOf(SpendNature.COMMITTED))), "2026-11-24")
        val f = checkNotNull(without.forecast).overall
        assertEquals(Money.ZERO, f.bills)
        assertEquals(all.actual - rupees(13_000), f.actual)
        assertEquals(rupees(15_500), f.plan)
    }

    @Test fun everyForecastSentenceRendersInThreeLanguages() {
        val frames = listOf(
            QuestionFrame(asks = setOf(SpendAsk.FORECAST, SpendAsk.PATTERNS, SpendAsk.OVERRUN)),
            QuestionFrame(asks = forecast, categoryIds = setOf("food"), whatIfs = listOf(WhatIf.MoreOccasion(rupees(500)))),
        )
        val found = listOf(overspending, tightFood, leaks, month).flatMap { s -> frames.flatMap { analyse(s, it, "2026-11-18").findings } }
        assertTrue(found.isNotEmpty())
        for (language in Language.entries) {
            found.forEach { assertTrue('{' !in FindingTemplates.render(it, language, FindingSlots.Plain, 2026), it.templateKey) }
        }
    }

    @Test fun aForecastOn1500RowsStaysUnder150Ms() {
        val entries = (0 until 1_500).map { i ->
            e(
                d("2026-08-01").plusDays((i % 112).toLong()).toString(),
                20L + i % 400,
                listOf("food", "transport")[i % 2],
                "n${word(
                    i % 40,
                )}",
            )
        }
        val s = slice(entries, cat("food", 8_000), cat("transport", 5_000))
        val runs = List(6) {
            val start = System.nanoTime()
            analyse(s, QuestionFrame(asks = setOf(SpendAsk.FORECAST, SpendAsk.PATTERNS, SpendAsk.WHY, SpendAsk.OVERRUN)), "2026-11-20")
            (System.nanoTime() - start) / 1_000_000
        }
        assertTrue(runs.min() < 150, "analysis took $runs ms")
    }
}
