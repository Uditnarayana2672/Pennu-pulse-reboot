package app.pennypulse.domain.behaviour

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.BehaviourFixtures.cat
import app.pennypulse.domain.behaviour.BehaviourFixtures.d
import app.pennypulse.domain.behaviour.BehaviourFixtures.daily
import app.pennypulse.domain.behaviour.BehaviourFixtures.e
import app.pennypulse.domain.behaviour.BehaviourFixtures.periods
import app.pennypulse.domain.behaviour.BehaviourFixtures.rules
import app.pennypulse.domain.behaviour.BehaviourFixtures.slice
import app.pennypulse.domain.money.Money
import java.time.MonthDay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P17 part C: coverage (§4.5), spend nature and commitments (§4.3), kinds and pace by kind (§5.11), templates (SB3), years (DS-18). */
class BehaviourProfileTest {
    private val nov = periods.last()

    private fun profile(s: LedgerSlice, asOf: String = "2026-11-24") = checkNotNull(ProfileBuilder.build(s, d(asOf), rules))

    // Coverage

    @Test fun aDayWithEntriesIsObservedAndAnEmptyDayIsUnknown() {
        val s = slice(listOf(e("2026-11-02", 100, "food"), e("2026-11-05", 100, "food")))
        val statuses = Coverage.statuses(s, d("2026-11-01"), d("2026-11-06"), d("2026-11-24"), rules.coverage)
        assertEquals(DayStatus.ENTRIES, statuses[d("2026-11-02")])
        assertEquals(DayStatus.UNKNOWN, statuses[d("2026-11-03")], "unknown is not zero")
    }

    @Test fun anEmptyDayBetweenSteadyLoggingIsBracketed() {
        val logged = daily("2026-10-20", "2026-11-09", 50, "food").filter { it.date != d("2026-11-10") } + daily("2026-11-11", "2026-11-12", 50, "food")
        val s = slice(logged)
        val statuses = Coverage.statuses(s, d("2026-11-10"), d("2026-11-10"), d("2026-11-24"), rules.coverage)
        assertEquals(DayStatus.BRACKETED, statuses[d("2026-11-10")])
        val cover = Coverage.window(s, d("2026-11-10"), d("2026-11-12"), d("2026-11-24"), rules.coverage)
        assertEquals(3, cover.observed)
        assertEquals(5, cover.weightHalves, "a bracketed day counts half")
    }

    @Test fun twoLoggedDaysInTwentyFiveAreThin() {
        val s = slice(listOf(e("2026-11-02", 100, "food"), e("2026-11-20", 100, "food")))
        val cover = Coverage.window(s, d("2026-11-01"), d("2026-11-25"), d("2026-11-25"), rules.coverage)
        assertEquals(2, cover.observed)
        assertTrue(cover.thin(rules.coverage))
        assertFalse(
            Coverage.window(
                slice(daily("2026-11-01", "2026-11-12", 10, "food")),
                d("2026-11-01"),
                d("2026-11-12"),
                d("2026-11-12"),
                rules.coverage,
            ).thin(rules.coverage),
        )
    }

    // Kinds (§5.11)

    @Test fun aCommitmentTemplateIsFixedAndItsEntriesAreCommitted() {
        val emi = e("2026-11-01", 12_000, "emi")
        val p = profile(slice(listOf(emi, e("2026-11-03", 200, "food")), cat("emi", 12_000, template = "emi_loans"), cat("food", 8_000)))
        assertEquals(SpendKind.FIXED, p.kind("emi"))
        assertEquals(SpendNature.COMMITTED, p.natureOf(emi))
        assertEquals(SpendNature.ORDINARY, p.natureOf(e("2026-11-03", 200, "food")))
        assertEquals(CommitmentStatus.PAID, p.categories.getValue("emi").commitment?.status)
    }

    @Test fun oneSteadyPaymentEachPeriodIsFixedByHistory() {
        val gym = listOf(e("2026-08-03", 1_500, "gym"), e("2026-09-03", 1_500, "gym"), e("2026-10-03", 1_550, "gym"))
        val p = profile(slice(gym, cat("gym", 1_500, template = "fitness", flexibility = 4)), "2026-11-02")
        assertEquals(SpendKind.FIXED, p.kind("gym"))
        val commitment = checkNotNull(p.categories.getValue("gym").commitment)
        assertEquals(CommitmentStatus.DUE, commitment.status)
        assertEquals(d("2026-11-03"), commitment.dueOn)
        assertEquals(Money.rupees(1_500), commitment.expected)
    }

    @Test fun aPaymentUsuallyMadeAfterThePeriodEndsIsNotExpected() {
        // Salary-day periods 25th..24th; rent goes out on the 1st, which is day 7 of the period. A period ending before day 7 can't hold it.
        val short = listOf(
            app.pennypulse.domain.period.PeriodSpan("a", d("2026-08-26"), d("2026-09-25")),
            app.pennypulse.domain.period.PeriodSpan("b", d("2026-09-26"), d("2026-10-25")),
            app.pennypulse.domain.period.PeriodSpan("c", d("2026-10-26"), d("2026-11-01")),
        )
        val rent = listOf(e("2026-09-20", 15_000, "rent"), e("2026-10-21", 15_000, "rent"))
        val p = checkNotNull(ProfileBuilder.build(slice(rent, cat("rent", 15_000, template = "rent_housing"), periods = short), d("2026-10-30"), rules))
        assertEquals(CommitmentStatus.NOT_EXPECTED, p.categories.getValue("rent").commitment?.status)
    }

    @Test fun manyPurchaseDaysAreGradualAFewAreLumpyInBetweenIsMixed() {
        val food = (8..10).flatMap { m -> (1..12).map { e("2026-%02d-%02d".format(m, it), 150, "food") } }
        val clothes =
            listOf(e("2026-08-10", 2_000, "clothes"), e("2026-09-12", 1_500, "clothes"), e("2026-10-05", 3_000, "clothes"), e("2026-10-20", 400, "clothes"))
        val cafe = (8..10).flatMap { m -> (1..5).map { e("2026-%02d-%02d".format(m, it * 3), 80, "cafe") } }
        val p = profile(slice(food + clothes + cafe, cat("food"), cat("clothes", template = "other"), cat("cafe", template = "other")))
        assertEquals(SpendKind.GRADUAL, p.kind("food"))
        assertEquals(SpendKind.LUMPY, p.kind("clothes"))
        assertEquals(SpendKind.MIXED, p.kind("cafe"))
    }

    @Test fun withoutHistoryTheTemplateDecides() {
        val p = profile(slice(listOf(e("2026-11-02", 100, "food")), cat("food"), cat("gifts"), cat("health"), cat("entertainment")), "2026-11-05")
        assertEquals(SpendKind.GRADUAL, p.kind("food"))
        assertEquals(SpendKind.LUMPY, p.kind("gifts"))
        assertEquals(SpendKind.LUMPY, p.kind("health"))
        assertEquals(SpendKind.MIXED, p.kind("entertainment"))
    }

    @Test fun theUsersOwnCategoryProjectsNothingUntilItsDataDecides() {
        val one = listOf(e("2026-11-02", 9_000, "gadgets"))
        val early = profile(slice(one, cat("gadgets", 10_000, template = "custom_thing")), "2026-11-05")
        assertEquals(SpendKind.LUMPY, early.kind("gadgets"))
        assertEquals(KindSource.UNKNOWN, early.categories.getValue("gadgets").source)
        val own = CategoryFacts("mine", "Mine", templateKey = null, flexibility = 3)
        assertEquals(SpendKind.LUMPY, profile(slice(one, own), "2026-11-05").kind("mine"))
        // After ten days of daily spending, the data says everyday.
        val daily = daily("2026-11-01", "2026-11-12", 60, "mine")
        assertEquals(SpendKind.GRADUAL, profile(slice(daily, own), "2026-11-12").kind("mine"))
    }

    @Test fun oneBigPurchaseAfterMonthsWithoutAnyIsNeverTreatedAsFixed() {
        val s = slice(listOf(e("2026-08-05", 100, "food"), e("2026-11-03", 3_500, "shopping")), cat("food"), cat("shopping", 4_000))
        assertEquals(SpendKind.LUMPY, profile(s, "2026-11-05").kind("shopping"))
        val over = slice(listOf(e("2026-11-03", 5_000, "shopping")), cat("shopping", 4_000))
        val a = checkNotNull(BehaviourEngine().analyse(over, QuestionFrame(asks = setOf(SpendAsk.OVERRUN)), d("2026-11-05"), rules))
        assertEquals("Shopping is ₹1,000 over its ₹4,000 budget.", a.facts(Language.EN, FindingSlots.Plain, 2026).first())
    }

    // Repeating bills (§4.3 rule 3)

    @Test fun aSubscriptionAmongOtherSpendingIsCommittedFromItsSecondPeriod() {
        val netflixOct = e("2026-10-05", 649, "entertainment", "Netflix")
        val netflixNov = e("2026-11-05", 649, "entertainment", "netflix 649")
        val movie = e("2026-11-09", 400, "entertainment", "movie")
        val p = profile(slice(listOf(netflixOct, e("2026-10-20", 900, "entertainment", "concert"), netflixNov, movie), cat("entertainment")))
        assertEquals(SpendKind.LUMPY, p.kind("entertainment"), "the category isn't fixed as a whole")
        assertEquals(SpendNature.COMMITTED, p.natureOf(netflixNov))
        assertEquals(SpendNature.ORDINARY, p.natureOf(movie))
    }

    @Test fun aFirstTimeChargeIsNotYetABillAndFrequentOrUnnotedEntriesNeverAre() {
        val first = e("2026-11-05", 649, "entertainment", "Netflix")
        assertEquals(SpendNature.ORDINARY, profile(slice(listOf(first), cat("entertainment"))).natureOf(first))
        // Lunch posted four times a month is a habit, not a bill.
        val lunches = listOf("2026-10-01", "2026-10-02", "2026-10-03", "2026-10-04", "2026-11-01", "2026-11-02", "2026-11-03", "2026-11-04")
            .map { e(it, 180, "food", "lunch") }
        assertTrue(profile(slice(lunches, cat("food"))).recurringEntryIds.isEmpty())
        val unnoted = listOf(e("2026-10-05", 500, "pets"), e("2026-11-05", 500, "pets"))
        assertTrue(profile(slice(unnoted, cat("pets"))).recurringEntryIds.isEmpty())
    }

    @Test fun excludingFixedPaymentsAlsoLeavesOutARepeatingBill() {
        val s = slice(
            listOf(
                e("2026-10-05", 649, "entertainment", "netflix"),
                e("2026-11-05", 649, "entertainment", "netflix"),
                e("2026-11-06", 400, "entertainment", "movie"),
            ),
            cat("entertainment"),
        )
        val frame = QuestionFrame(asks = setOf(SpendAsk.TOTAL), exclusions = Exclusions(natures = setOf(SpendNature.COMMITTED)))
        assertEquals(Money.rupees(400), checkNotNull(BehaviourEngine().analyse(s, frame, d("2026-11-24"), rules)).total)
    }

    // Pace by kind

    private fun verdict(kind: SpendKind, limit: Long, entries: List<SpendEntry>, asOf: String): CategoryVerdict {
        val s = slice(entries)
        val prof = CategoryProfile("c", kind, KindSource.HISTORY, null, null, null)
        val statuses = Coverage.statuses(s, nov.startsOn, nov.endsOn, d(asOf), rules.coverage)
        return checkNotNull(KindPace.verdict(cat("c", limit), prof, entries, nov, d(asOf), statuses, rules.kinds))
    }

    @Test fun emiPaidOnDayOneIsPaidNotOverPace() {
        assertEquals(PaceVerdict.PAID, verdict(SpendKind.FIXED, 12_000, listOf(e("2026-11-01", 12_000, "c")), "2026-11-01").verdict)
        assertEquals(PaceVerdict.OVER_PLAN, verdict(SpendKind.FIXED, 12_000, listOf(e("2026-11-01", 12_500, "c")), "2026-11-02").verdict)
    }

    @Test fun gradualAheadOfPaceIsOverPaceWithACrossingDate() {
        // ₹5,000 limit, ₹2,500 by day 10: half used with a third gone; at ₹250 a day it crosses around the 20th.
        val v = verdict(SpendKind.GRADUAL, 5_000, daily("2026-11-01", "2026-11-10", 250, "c"), "2026-11-10")
        assertEquals(PaceVerdict.OVER_PACE, v.verdict)
        assertEquals(d("2026-11-20"), v.crossing)
        assertTrue(v.allowance != null)
    }

    @Test fun lumpyAheadOfPaceHasNoProjection() {
        val v = verdict(SpendKind.LUMPY, 1_000, listOf(e("2026-11-08", 600, "c")), "2026-11-10")
        assertEquals(PaceVerdict.AHEAD_OF_PACE, v.verdict)
        assertNull(v.crossing)
        assertNull(v.allowance, "lumpy categories never get a daily allowance")
    }

    @Test fun inTheFirstThreeDaysOnlyAQuarterOfTheLimitFlags() {
        assertEquals(PaceVerdict.ON_PACE, verdict(SpendKind.GRADUAL, 5_000, listOf(e("2026-11-02", 1_000, "c")), "2026-11-02").verdict)
        assertEquals(PaceVerdict.OVER_PACE, verdict(SpendKind.GRADUAL, 5_000, listOf(e("2026-11-02", 1_300, "c")), "2026-11-02").verdict)
    }

    @Test fun theDailyAllowanceSkipsUnknownDaysAndReconciles() {
        val entries = listOf(e("2026-11-02", 400, "c"), e("2026-11-03", 20, "c"), e("2026-11-09", 300, "c"))
        val v = verdict(SpendKind.GRADUAL, 1_500, entries, "2026-11-10")
        val a = checkNotNull(v.allowance)
        assertEquals(3, a.observedDays, "only days with entries are observed here")
        assertEquals(7, a.skippedDays)
        assertEquals(a.net, a.spentObserved - a.allowanceObserved)
        assertEquals(Money.rupees(600), a.over)
        assertEquals(Money.rupees(30), a.under)
    }

    @Test fun steadyHigherWeekendsSplitTheAllowance() {
        val v = KindPace.allowance(Money.rupees(3_000), 200, daily("2026-11-01", "2026-11-05", 100, "c"), nov, d("2026-11-05"), emptyMap())
        // November 2026: 21 weekdays, 9 weekend days. 3,000 / (21 + 9 × 2) = ₹76.92 a weekday, twice that at weekends.
        assertEquals(Money(7_692), v.weekdayRate)
        assertEquals(Money(15_384), v.weekendRate)
    }

    // Templates (SB3) and years (DS-18)

    @Test fun everyTemplateExistsInAllThreeLanguagesWithTheSamePlaceholders() {
        val placeholder = Regex("""\{([a-z_]+)\}""")
        for (key in FindingTemplates.KEYS) {
            val en = placeholder.findAll(FindingTemplates.text(key, Language.EN)).map { it.value }.toSet()
            for (language in Language.entries) {
                assertEquals(en, placeholder.findAll(FindingTemplates.text(key, language)).map { it.value }.toSet(), "$key in ${language.stored}")
            }
        }
        FindingType.entries.forEach { type -> assertTrue(FindingTemplates.KEYS.any { it == type.key || it.startsWith("${type.key}.") }, type.key) }
    }

    @Test fun findingsRenderInHinglishAndHindi() {
        val s = slice(listOf(e("2026-11-03", 600, "food"), e("2026-11-03", 600, "food")), cat("food", 1_000))
        val a = checkNotNull(BehaviourEngine().analyse(s, QuestionFrame(asks = setOf(SpendAsk.OVERRUN)), d("2026-11-24"), rules))
        assertEquals("Food apne ₹1,000 budget se ₹200 upar hai.", a.facts(Language.HINGLISH, FindingSlots.Plain, 2026).first())
        assertEquals("Food अपने ₹1,000 बजट से ₹200 ऊपर है।", a.facts(Language.HI, FindingSlots.Plain, 2026).first())
        assertEquals("3 नवंबर", FindingTemplates.date(d("2026-11-03"), Language.HI, 2026))
    }

    @Test fun amountsAndNotesGoThroughTheSlots() {
        val s = slice(listOf(e("2026-11-03", 600, "food", "Dinner with Ravi")), cat("food"))
        val a = checkNotNull(BehaviourEngine().analyse(s, QuestionFrame(asks = setOf(SpendAsk.BIGGEST_ENTRY)), d("2026-11-24"), rules))
        val refs = object : FindingSlots {
            override fun money(finding: String, key: String, money: Money) = "{r1.$finding.$key}"

            override fun note(finding: String, key: String, text: String) = "[note]"
        }
        assertEquals("Your biggest single entry was {r1.F1.amount} in Food on 3 Nov, \"[note]\".", a.facts(Language.EN, refs, 2026).single())
    }

    @Test fun aDayWithoutAYearIsTheNearestPastOne() {
        val none = { _: java.time.LocalDate -> false }
        assertEquals(d("2025-12-27"), YearResolver.resolve(MonthDay.of(12, 27), d("2026-11-27"), none).date, "27 December asked in November is last December")
        assertEquals(d("2026-11-03"), YearResolver.resolve(MonthDay.of(11, 3), d("2026-11-27"), none).date)
    }

    @Test fun theOtherYearIsOfferedOnlyWhenBothHaveEntries() {
        val both = { _: java.time.LocalDate -> true }
        assertEquals(d("2024-12-27"), YearResolver.resolve(MonthDay.of(12, 27), d("2026-11-27"), both).otherYear)
        assertNull(YearResolver.resolve(MonthDay.of(12, 27), d("2026-11-27")) { it.year == 2025 }.otherYear)
        assertNull(YearResolver.resolve(MonthDay.of(11, 20), d("2026-11-27"), both).otherYear, "a recent date is decided by recency")
    }
}
