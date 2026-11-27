package app.pennypulse.domain.behaviour

import app.pennypulse.domain.behaviour.BehaviourFixtures.all
import app.pennypulse.domain.behaviour.BehaviourFixtures.analyse
import app.pennypulse.domain.behaviour.BehaviourFixtures.cat
import app.pennypulse.domain.behaviour.BehaviourFixtures.d
import app.pennypulse.domain.behaviour.BehaviourFixtures.e
import app.pennypulse.domain.behaviour.BehaviourFixtures.en
import app.pennypulse.domain.behaviour.BehaviourFixtures.one
import app.pennypulse.domain.behaviour.BehaviourFixtures.slice
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.LedgerEntry
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** P17 part C: the engine's simple asks (TOTAL, RANK, PEAK_DAY, BIGGEST_ENTRY, OVERRUN, WHEN) and LLD 23 §13 DS-01..DS-10. */
class BehaviourEngineTest {
    private val today = "2026-11-24"

    /** EMI is the largest and exactly on budget; Food and Shopping are over (LLD 23 §14 "Ranking with exclusions"). */
    private val ranking = slice(
        listOf(
            e("2026-11-01", 12_000, "emi"),
            e("2026-11-05", 5_000, "food"),
            e("2026-11-12", 3_000, "food"),
            e("2026-11-08", 3_000, "shopping"),
            e("2026-11-15", 2_000, "shopping"),
            e("2026-11-10", 3_000, "transport"),
            e("2026-11-11", 2_000, "health"),
        ),
        cat("emi", 12_000, template = "emi_loans", flexibility = 1),
        cat("food", 6_000),
        cat("shopping", 4_000),
        cat("transport", 5_000),
        cat("health", 3_000),
    )

    @Test fun emiIsTheLargestButOnBudget() {
        val a = analyse(ranking, QuestionFrame(asks = setOf(SpendAsk.RANK, SpendAsk.OVERRUN)), today)
        assertEquals(listOf("Emi"), (a.one(FindingType.RANK).metrics["names"] as FindingValue.Names).names)
        val emi = a.verdicts.single { it.categoryId == "emi" }
        assertEquals(PaceVerdict.PAID, emi.verdict)
        assertEquals(Money.ZERO, emi.overrun)
        assertTrue(a.en().any { it.startsWith("Paid this period: Emi") })
    }

    @Test fun theThirdHighestWithoutEmi() {
        val a = analyse(ranking, QuestionFrame(asks = setOf(SpendAsk.RANK), rank = 3, exclusions = Exclusions(categoryIds = setOf("emi"))), today)
        // Food 8,000 · Shopping 5,000 · Transport 3,000: exclusions apply before ranking.
        assertEquals("Number 3 is Transport, at ₹3,000.", a.en().first())
    }

    @Test fun theLargestOverrunIsFoodNotEmi() {
        val a = analyse(ranking, QuestionFrame(asks = setOf(SpendAsk.RANK), rankBy = RankBy.OVERRUN), today)
        assertEquals("Food is furthest over its limit, by ₹2,000.", a.en().first())
        val second = analyse(ranking, QuestionFrame(asks = setOf(SpendAsk.RANK), rankBy = RankBy.OVERRUN, rank = 2), today)
        assertEquals("Number 2 by overrun is Shopping, ₹1,000 over.", second.en().first())
    }

    @Test fun overrunLeadsWithTheBiggestOverAndListsFixedAsPaid() {
        val facts = analyse(ranking, QuestionFrame(asks = setOf(SpendAsk.OVERRUN)), today).en()
        assertEquals("Food is ₹2,000 over its ₹6,000 budget.", facts[0])
        assertEquals("Shopping is ₹1,000 over its ₹4,000 budget.", facts[1])
        assertTrue(facts.none { it.contains("Emi") && it.contains("over") }, "EMI is never over pace: $facts")
        assertTrue(facts.contains("Overall you've spent ₹30,000 of your ₹30,000 plan, ₹0 left."), facts.toString())
    }

    @Test fun threeEntriesOfSixHundredBeatOneOfFifteenHundred() {
        val s = slice(
            listOf(e("2026-11-03", 600, "food"), e("2026-11-03", 600, "food"), e("2026-11-03", 600, "food"), e("2026-11-09", 1_500, "food")),
            cat("food", 8_000),
        )
        val a = analyse(s, QuestionFrame(asks = setOf(SpendAsk.PEAK_DAY, SpendAsk.BIGGEST_ENTRY)), today)
        assertEquals(d("2026-11-03"), a.days.first().date)
        assertEquals(Money.rupees(1_800), a.days.first().total)
        assertEquals(
            listOf(
                "Your highest day was 3 Nov: ₹1,800 across 3 entries.",
                "Your biggest single entry was ₹1,500 in Food on 9 Nov.",
            ),
            a.en(),
        )
        assertEquals(3, a.one(FindingType.PEAK_DAY).evidence.size)
    }

    @Test fun aSingleDayTotal() {
        val s = slice(listOf(e("2026-11-03", 180, "food"), e("2026-11-03", 35, "food"), e("2026-11-04", 90, "transport")), cat("food"), cat("transport"))
        val a = analyse(s, QuestionFrame(asks = setOf(SpendAsk.TOTAL), period = FramePeriod.Dates(d("2026-11-03"), d("2026-11-03"))), today)
        assertEquals("On 3 Nov you spent ₹215 across 2 entries.", a.en().single())
    }

    @Test fun ds01NoBudgetComparesWithTheSameElapsedDaysOfLastPeriod() {
        val s = slice(
            listOf(e("2026-10-05", 400, "cafe"), e("2026-10-28", 900, "cafe"), e("2026-11-06", 700, "cafe"), e("2026-11-01", 1_000, "food")),
            cat("cafe"),
            cat("food", 8_000),
        )
        val a = analyse(s, QuestionFrame(asks = setOf(SpendAsk.OVERRUN), categoryIds = setOf("cafe")), today)
        assertEquals("Cafe has no limit set. You've spent ₹700, against ₹400 by the same day last period.", a.en().single())
    }

    @Test fun ds02ALimitOfZeroMakesAnySpendOverWithoutPercentages() {
        val s = slice(listOf(e("2026-11-05", 300, "fun")), cat("fun", 0))
        val a = analyse(s, QuestionFrame(asks = setOf(SpendAsk.OVERRUN)), today)
        assertEquals("Fun has a limit of zero, so all ₹300 spent is over.", a.en().first())
        assertEquals(null, a.verdicts.single().spentPct)
    }

    @Test fun ds03EverythingExcluded() {
        val s = slice(listOf(e("2026-11-01", 12_000, "emi")), cat("emi", 12_000, template = "emi_loans"))
        val byCategory = analyse(s, QuestionFrame(asks = setOf(SpendAsk.TOTAL), exclusions = Exclusions(categoryIds = setOf("emi"))), today)
        assertEquals("Apart from Emi, nothing was spent from 1 Nov to 24 Nov.", byCategory.en().single())
        val byNature = analyse(s, QuestionFrame(asks = setOf(SpendAsk.TOTAL), exclusions = Exclusions(natures = setOf(SpendNature.COMMITTED))), today)
        assertEquals("Apart from fixed payments, nothing was spent from 1 Nov to 24 Nov.", byNature.en().single())
    }

    @Test fun ds04FewerThanNCategories() {
        val s = slice(listOf(e("2026-11-02", 100, "food"), e("2026-11-03", 50, "transport")), cat("food"), cat("transport"))
        val a = analyse(s, QuestionFrame(asks = setOf(SpendAsk.RANK), rank = 3), today)
        assertEquals("Only 2 categories have spending here, so there is no number 3.", a.en().single())
    }

    @Test fun ds05TiesAreBothNamed() {
        val s = slice(
            listOf(e("2026-11-02", 500, "food"), e("2026-11-03", 500, "travel"), e("2026-11-04", 100, "fun")),
            cat("food"),
            cat("travel"),
            cat("fun"),
        )
        val rank = analyse(s, QuestionFrame(asks = setOf(SpendAsk.RANK)), today)
        assertEquals("Food and Travel are tied at number 1, with ₹500 each.", rank.en().single())
        val peak = analyse(s, QuestionFrame(asks = setOf(SpendAsk.PEAK_DAY)), today)
        assertEquals("2 Nov and 3 Nov tied as your highest days, at ₹500 each.", peak.en().single())
    }

    @Test fun ds06BudgetPeriodsAreSalaryDayToSalaryDayNotCalendarMonths() {
        val salary = listOf(PeriodSpan("p-oct", d("2026-09-25"), d("2026-10-24")), PeriodSpan("p-nov", d("2026-10-25"), d("2026-11-24")))
        val s = slice(
            listOf(e("2026-10-24", 900, "food"), e("2026-10-30", 400, "food"), e("2026-11-20", 600, "food")),
            cat("food", 3_000),
            periods = salary,
        )
        val a = analyse(s, QuestionFrame(asks = setOf(SpendAsk.TOTAL, SpendAsk.OVERRUN)), "2026-11-20")
        assertEquals(Money.rupees(1_000), a.total, "24 Oct belongs to the previous salary period")
        assertTrue(a.en().contains("You spent ₹1,000 from 25 Oct to 20 Nov, across 2 entries."), a.en().toString())
    }

    @Test fun ds07TheCurrentLimitIsUsed() {
        val s = slice(listOf(e("2026-11-03", 700, "food")), cat("food", 600))
        assertEquals(Money.rupees(100), analyse(s, QuestionFrame(asks = setOf(SpendAsk.OVERRUN)), today).verdicts.single().overrun)
    }

    @Test fun ds08AnArchivedCategoryIsShownByName() {
        val s = slice(listOf(e("2026-11-03", 700, "old")))
        assertEquals("You spent the most on Old: ₹700.", analyse(s, QuestionFrame(asks = setOf(SpendAsk.RANK)), today).en().single())
    }

    @Test fun ds09EntriesInToReviewAreLeftOutAndCounted() {
        val s =
            slice(listOf(e("2026-11-03", 700, "food"), e("2026-11-04", 300, "food", review = true), e("2026-11-05", 50, "food", review = true)), cat("food"))
        val a = analyse(s, QuestionFrame(asks = setOf(SpendAsk.TOTAL)), today)
        assertEquals(Money.rupees(700), a.total)
        assertEquals("2 entries waiting in To review aren't counted.", a.en().last())
    }

    @Test fun ds10TransfersAndInvestmentsAreNeverSpending() {
        fun txn(id: String, direction: String, excluded: Boolean = false, role: String? = null, bucket: String? = "WANTS") = LedgerEntry(
            RecordTxn(
                id, direction, role, Money.rupees(500), d("2026-11-03"), Instant.EPOCH, d("2026-11-03"), Instant.EPOCH, "manual", excluded,
                "c", "C", null, bucket, null, null, null, null, 1,
            ),
            "nov",
            needsReview = false,
        )
        val kept = LedgerSlice.spending(
            listOf(
                txn("spend", "out"),
                txn("income", "in"),
                txn("transfer", "transfer", role = "from"),
                txn("excluded", "out", excluded = true),
                txn("investment", "out", bucket = "EXCLUDED"),
            ),
        )
        assertEquals(listOf("spend"), kept.map { it.id })
    }

    @Test fun aWeekendFilterAndWordsNarrowTheScope() {
        val s = slice(
            listOf(e("2026-11-07", 300, "food", "zomato"), e("2026-11-08", 200, "food", "swiggy"), e("2026-11-09", 900, "food", "zomato")),
            cat("food"),
        )
        val weekends =
            analyse(s, QuestionFrame(asks = setOf(SpendAsk.TOTAL), weekdays = setOf(java.time.DayOfWeek.SATURDAY, java.time.DayOfWeek.SUNDAY)), today)
        assertEquals(Money.rupees(500), weekends.total)
        val zomato = analyse(s, QuestionFrame(asks = setOf(SpendAsk.TOTAL), words = "Zomato"), today)
        assertEquals(Money.rupees(1_200), zomato.total)
    }

    @Test fun anEntryExclusionLowersItsCategorysOverrun() {
        val s = slice(listOf(e("2026-11-21", 3_000, "food", "dinner", id = "dinner"), e("2026-11-10", 5_600, "food")), cat("food", 8_000))
        val with = analyse(s, QuestionFrame(asks = setOf(SpendAsk.OVERRUN)), today)
        assertEquals("Food is ₹600 over its ₹8,000 budget.", with.en().first())
        val without = analyse(s, QuestionFrame(asks = setOf(SpendAsk.OVERRUN), exclusions = Exclusions(entryIds = setOf("dinner"))), today)
        assertFalse(without.en().any { it.contains("over its") })
        assertEquals(Money.rupees(5_600), without.verdicts.single().spent)
    }

    @Test fun nothingOverNamesTheClosest() {
        val s =
            slice(
                listOf(e("2026-11-02", 3_500, "food"), e("2026-11-09", 3_500, "food"), e("2026-11-01", 15_000, "rent")),
                cat("food", 8_000),
                cat("rent", 15_000, template = "rent_housing"),
            )
        val facts = analyse(s, QuestionFrame(asks = setOf(SpendAsk.OVERRUN)), "2026-11-28").en()
        assertEquals("Nothing crossed its limit; Food is closest at 87%.", facts.first())
        assertTrue(facts.contains("Paid this period: Rent (₹15,000). Fixed payments are left out of pace."))
    }

    @Test fun whenNamesTheDailyAllowanceOfAnOverPaceCategory() {
        // ₹3,000 for 30 days = ₹100 a day. 17–19 Nov at ₹500, the rest at ₹50 on logged days.
        val entries = BehaviourFixtures.daily("2026-11-01", "2026-11-16", 50, "food") +
            listOf(e("2026-11-17", 500, "food"), e("2026-11-18", 500, "food"), e("2026-11-19", 500, "food"))
        val s = slice(entries, cat("food", 3_000))
        val a = analyse(s, QuestionFrame(asks = setOf(SpendAsk.WHEN)), "2026-11-19")
        val allowance = checkNotNull(a.verdicts.single().allowance)
        assertEquals(allowance.net, allowance.spentObserved - allowance.allowanceObserved, "reconciliation")
        assertEquals(d("2026-11-17") to d("2026-11-19"), allowance.longestRun)
        assertEquals(
            "Food is ₹400 ahead of its ₹100 a day. On 3 days you went over by ₹1,200 in total, the longest run 17 Nov to 19 Nov; " +
                "the other 16 days were ₹800 under.",
            a.en().single(),
        )
    }

    @Test fun yearChoiceIsSaid() {
        val s = slice(listOf(e("2025-12-27", 300, "food")), cat("food"), periods = BehaviourFixtures.periods)
        val a =
            analyse(
                s,
                QuestionFrame(asks = setOf(SpendAsk.TOTAL), period = FramePeriod.Dates(d("2025-12-27"), d("2025-12-27")), otherYear = d("2024-12-27")),
                today,
            )
        assertEquals(
            listOf("On 27 Dec 2025 you spent ₹300 across 1 entry.", "This is 27 Dec 2025. You also have entries on 27 Dec 2024; say the year to see that one."),
            a.en(),
        )
    }

    @Test fun every1500RowAnalysisTakesUnder150Ms() {
        val categories = (1..12).map { cat("c$it", 10_000) }
        val entries = (0 until 1_500).map { i ->
            e(BehaviourFixtures.periods.first().startsOn.plusDays((i % 115).toLong()).toString(), 50L + i % 400, "c${i % 12 + 1}", "note $i")
        }
        val s = slice(entries, *categories.toTypedArray())
        val frame = QuestionFrame(asks = setOf(SpendAsk.TOTAL, SpendAsk.RANK, SpendAsk.PEAK_DAY, SpendAsk.BIGGEST_ENTRY, SpendAsk.OVERRUN, SpendAsk.WHEN))
        repeat(5) { analyse(s, frame, today) }
        val runs = (1..5).map {
            val start = System.nanoTime()
            analyse(s, frame, today)
            (System.nanoTime() - start) / 1_000_000
        }
        assertTrue(runs.min() < 150, "analysis took $runs ms")
    }

    @Test fun allOfAnAnalysisFindingsHaveTheirIdAndOnlyLedgerClaims() {
        val a = analyse(ranking, QuestionFrame(asks = SpendAsk.entries.toSet()), today)
        assertEquals(a.findings.size, a.findings.map { it.id }.toSet().size)
        assertTrue(a.findings.all { it.allowedClaims == setOf(Claim.LEDGER, Claim.SAME_DAY) && it.level == EvidenceLevel.OBSERVED })
        assertTrue(a.all(FindingType.TOTAL).isNotEmpty())
    }
}
