package app.pennypulse.domain.behaviour

import app.pennypulse.domain.behaviour.BehaviourFixtures.all
import app.pennypulse.domain.behaviour.BehaviourFixtures.analyse
import app.pennypulse.domain.behaviour.BehaviourFixtures.cat
import app.pennypulse.domain.behaviour.BehaviourFixtures.d
import app.pennypulse.domain.behaviour.BehaviourFixtures.e
import app.pennypulse.domain.behaviour.BehaviourFixtures.en
import app.pennypulse.domain.behaviour.BehaviourFixtures.rules
import app.pennypulse.domain.behaviour.BehaviourFixtures.slice
import app.pennypulse.domain.money.Money
import java.time.LocalTime
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P17 part D: LLD 23 §14 golden fixtures for patterns and the "why", and every §5.3 routine boundary. */
class BehaviourPatternsTest {
    private val why = setOf(SpendAsk.WHY)
    private val patterns = setOf(SpendAsk.PATTERNS)

    /** One different-worded entry a day, so days are observed without becoming a habit of their own. */
    private fun filler(from: String, to: String, skip: Set<String> = emptySet()) = Coverage.days(d(from), d(to))
        .filter { it.toString() !in skip }
        .mapIndexed { i, day -> e(day.toString(), 20, "other", "misc ${word(i)}") }

    private fun word(i: Int) = "${'a' + i / 26}${'a' + i % 26}"

    private fun SpendEntry.at(time: String, basis: TimeBasis = TimeBasis.USER_EXACT) = copy(clock = LocalTime.parse(time), basis = basis)

    private fun routines(entries: List<SpendEntry>, today: String) =
        checkNotNull(analyse(slice(entries, cat("food", 8_000), cat("other")), QuestionFrame(asks = patterns), today).patterns).routines
            .filter { it.categoryId == "food" }

    private fun noWords(texts: List<String>, vararg banned: String) = banned.forEach { word ->
        assertTrue(texts.none { Regex("\\b$word\\b", RegexOption.IGNORE_CASE).containsMatchIn(it) }, "'$word' in $texts")
    }

    // Lunch frequency vs count

    private val lunchDaysOct = listOf("01", "05", "07", "09", "13", "15", "19", "21").map { "2026-10-$it" }
    private val lunchDaysNov = listOf("02", "04", "06", "10", "12", "16", "18", "20").map { "2026-11-$it" }

    private val lunch = slice(
        lunchDaysOct.map { e(it, 180, "food", "lunch") } +
            lunchDaysNov.map { e(it, 180, "food", "lunch") } +
            lunchDaysNov.take(6).map { e(it, 35, "food", "lunch") } +
            filler("2026-10-01", "2026-11-24"),
        cat("food", 8_000),
        cat("other"),
    )

    @Test fun lunchRoseBecauseASecondPaymentAppearedNotBecauseOfMoreLunches() {
        val a = analyse(lunch, QuestionFrame(asks = why, categoryIds = setOf("food")), "2026-11-24")
        val change = checkNotNull(a.change)
        assertEquals(Money.rupees(1_440), change.baseline)
        assertEquals(Money.rupees(1_650), change.current)
        assertEquals(Money.rupees(210), change.delta)
        assertEquals(change.delta.minor, change.parts.sumOf { it.contribution.minor })
        val added = change.parts.single { it.kind == ChangeKind.NEW_ROUTINE }
        assertEquals(Money.rupees(210), added.contribution)
        val facts = a.en()
        assertTrue(facts.contains("You spent ₹1,650, against ₹1,440 in the comparable days before: ₹210 more."), facts.toString())
        assertTrue(facts.contains("Your \"lunch\" payments are new compared with before: +₹210."), facts.toString())
        assertTrue(
            facts.contains(
                "Your \"lunch\" payments: 14 payments over 8 days, ₹1,650. A smaller payment of about ₹35 came with the ₹180 one on 6 of 8 days.",
            ),
            facts.toString(),
        )
        noWords(facts, "office", "egg", "puff")
    }

    // Church Street

    private val churchStreet: List<SpendEntry> =
        Coverage.days(d("2026-11-01"), d("2026-11-14")).map { e(it.toString(), 400, "food") } +
            e("2026-11-21", 3_000, "food", "dinner with friends", id = "dinner") +
            e("2026-11-21", 200, "transport", "Church Street", id = "ride") +
            filler("2026-11-15", "2026-11-23")

    private fun churchStreet(
        entries: List<SpendEntry>,
        frame: QuestionFrame = QuestionFrame(
            asks = setOf(SpendAsk.OVERRUN, SpendAsk.WHY),
            categoryIds = setOf("food"),
        ),
    ) =
        analyse(slice(entries, cat("food", 8_000), cat("transport"), cat("other")), frame, "2026-11-24")

    @Test fun churchStreetIsOverBySixHundredAndFiveThousandSixHundredWithoutTheDinner() {
        val a = churchStreet(churchStreet)
        assertEquals("Food is ₹600 over its ₹8,000 budget.", a.en().first())
        val occasion = a.all(FindingType.OCCASION).single()
        assertEquals(
            "On 21 Nov, ₹3,000 in Food (\"dinner with friends\") stood out from your usual days, 35% of its spending here; the rest was ₹5,600.",
            FindingTemplates.render(occasion, app.pennypulse.domain.ai.Language.EN, FindingSlots.Plain, 2026),
        )
        val sameDay = a.all(FindingType.SAME_DAY).single()
        assertEquals(
            "On the same day you also logged ₹200 in Transport, \"Church Street\".",
            FindingTemplates.render(sameDay, app.pennypulse.domain.ai.Language.EN, FindingSlots.Plain, 2026),
        )
        assertFalse(Claim.SEQUENCE in sameDay.allowedClaims, "date-only entries never earn 'after'")
        val without =
            churchStreet(
                churchStreet,
                QuestionFrame(asks = setOf(SpendAsk.OVERRUN, SpendAsk.TOTAL), categoryIds = setOf("food"), exclusions = Exclusions(entryIds = setOf("dinner"))),
            )
        assertEquals(Money.rupees(5_600), without.total)
        assertEquals(Money.rupees(8_600), a.total, "the ride stays in Transport")
    }

    @Test fun usableTimesEarnAfterAndAnAnotherCategorysRideIsNotAddedToFood() {
        val timed = churchStreet.map {
            when (it.id) {
                "ride" -> it.at("19:00")
                "dinner" -> it.at("20:30")
                else -> it
            }
        }
        val a = churchStreet(timed)
        val sequence = a.all(FindingType.SEQUENCE).single()
        assertTrue(Claim.SEQUENCE in sequence.allowedClaims)
        assertTrue(a.all(FindingType.SAME_DAY).isEmpty())
    }

    @Test fun aNoteThatNamesBothIsTheUsersOwnLink() {
        val named = churchStreet.map { if (it.id == "dinner") it.copy(note = "dinner on our Church Street evening") else it }
        val link = churchStreet(named).all(FindingType.NOTE_LINK).single()
        assertEquals(EvidenceLevel.USER_CONFIRMED, link.level)
    }

    // Ticket and spike

    @Test fun aTicketBoughtEarlierIsNeverTiedToALaterSpike() {
        val days = Coverage.days(d("2026-10-15"), d("2026-11-24")).filter { it !in listOf(d("2026-11-12"), d("2026-11-13"), d("2026-11-14")) }
        val usual = days.flatMap { listOf(e(it.toString(), 150, "food"), e(it.toString(), 60, "transport")) }
        val spike = listOf("2026-11-12", "2026-11-13", "2026-11-14").flatMap { listOf(e(it, 900, "food"), e(it, 500, "transport")) }
        val ticket = e("2026-11-03", 4_500, "transport", "Hyderabad flight ticket", id = "ticket")
        val a = analyse(slice(usual + spike + ticket, cat("food"), cat("transport")), QuestionFrame(asks = why), "2026-11-24")
        val cluster = a.all(FindingType.CLUSTER).single()
        val sentence = FindingTemplates.render(cluster, app.pennypulse.domain.ai.Language.EN, FindingSlots.Plain, 2026)
        assertTrue(sentence.startsWith("From 12 Nov to 14 Nov, Food and Transport together ran "), sentence)
        noWords(listOf(sentence), "Hyderabad", "trip", "travel")
        assertFalse("ticket" in cluster.evidence)
    }

    // Routine boundaries (§5.3)

    @Test fun twoConsecutiveDaysAreNotAPattern() {
        val two = listOf(e("2026-11-19", 80, "food", "tea"), e("2026-11-20", 80, "food", "tea")) + filler("2026-11-01", "2026-11-24")
        assertTrue(routines(two, "2026-11-24").isEmpty())
    }

    @Test fun fourPaymentsPackedIntoFourDaysAreABurstNotAHabit() {
        val burst = (16..19).map { e("2026-11-$it", 300, "food", "zomato") } + filler("2026-11-01", "2026-11-24")
        val a = analyse(slice(burst, cat("food", 8_000), cat("other")), QuestionFrame(asks = patterns, categoryIds = setOf("food")), "2026-11-24")
        assertTrue(checkNotNull(a.patterns).routines.none { it.categoryId == "food" })
        assertTrue(a.en().contains("Your \"zomato\" payments: 4 payments on 4 days, ₹1,200. Too few days to call it a habit."), a.en().toString())
    }

    @Test fun fourPaymentsOnOneDayAreOneDay() {
        val oneDay = List(4) { e("2026-11-20", 50, "food", "chai") } + filler("2026-11-01", "2026-11-24")
        assertTrue(routines(oneDay, "2026-11-24").isEmpty())
    }

    @Test fun fiveOfTenObservedWeekdaysIsSaidAsFiveOfTen() {
        val weekdays = listOf("09", "10", "11", "12", "13", "16", "17", "18", "19", "20").map { "2026-11-$it" }
        val matched = listOf("2026-11-09", "2026-11-11", "2026-11-13", "2026-11-17", "2026-11-19")
        val entries = matched.map { e(it, 35, "food", "filter coffee") } +
            weekdays.filter { it !in matched }.mapIndexed { i, day -> e(day, 20, "other", "misc ${word(i)}") }
        val routine = routines(entries, "2026-11-20").single()
        assertEquals(5, routine.matchedDays)
        assertEquals(10, routine.observedDays)
        assertEquals(DayType.WEEKDAYS, routine.dayType)
        val a = analyse(slice(entries, cat("food", 8_000), cat("other")), QuestionFrame(asks = patterns), "2026-11-20")
        assertTrue(a.en().any { it.contains("on 5 of 10 observed weekdays") }, a.en().toString())
        assertFalse(a.all(FindingType.ROUTINE).single { it.categoryIds == listOf("food") }.allowedClaims.contains(Claim.ALWAYS), "never 'every day'")
    }

    @Test fun aHabitWithNothingInTheLatestTwoObservedWeeksIsDormant() {
        val stale = listOf("2026-10-28", "2026-10-30", "2026-11-03", "2026-11-05").map { e(it, 60, "food", "juice") }
        val a = analyse(slice(stale + filler("2026-10-28", "2026-11-20"), cat("food", 8_000), cat("other")), QuestionFrame(asks = patterns), "2026-11-20")
        assertTrue(checkNotNull(a.patterns).routines.single { it.categoryId == "food" }.dormant)
        assertTrue(a.en().any { it.startsWith("Your \"juice\" payments haven't appeared") }, a.en().toString())
        assertTrue(a.all(FindingType.SMALL_LEAK).isEmpty(), "dormant habits are out of the leaks")
    }

    private val afternoons = listOf("02", "04", "06", "10", "12", "16", "18", "20")

    @Test fun aTimeWindowIsLearnedFromThePaymentsAndKeepsOtherTimesOut() {
        val minutes = listOf("15:05", "15:20", "15:35", "15:50", "15:10", "15:30", "15:40", "15:15")
        val entries = afternoons.zip(minutes).map { (day, at) -> e("2026-11-$day", 35, "food", "coffee").at(at) } +
            e("2026-11-13", 35, "food", "coffee").at("18:30") + filler("2026-11-01", "2026-11-24")
        val routine = routines(entries, "2026-11-24").single()
        val window = checkNotNull(routine.window)
        assertEquals(LocalTime.parse("15:05"), window.earliest)
        assertEquals(LocalTime.parse("15:50"), window.latest)
        assertEquals(8, routine.timedCount)
        val a = analyse(slice(entries, cat("food", 8_000), cat("other")), QuestionFrame(asks = patterns), "2026-11-24")
        assertTrue(a.en().any { "between 3:05 pm and 3:50 pm" in it }, a.en().toString())
    }

    @Test fun lunchAndEveningAtOnePlaceAreTwoRoutines() {
        val entries = afternoons.flatMap {
            listOf(e("2026-11-$it", 180, "food", "namma").at("13:00"), e("2026-11-$it", 90, "food", "namma").at("18:00"))
        } + filler("2026-11-01", "2026-11-24")
        assertEquals(2, routines(entries, "2026-11-24").size)
    }

    @Test fun aWindowAcrossMidnightIsOneWindow() {
        val times = listOf("23:40", "00:10", "23:55", "00:05", "23:50", "00:00", "23:45", "00:15")
        val entries = afternoons.zip(times).map { (day, at) -> e("2026-11-$day", 250, "food", "order").at(at) } + filler("2026-11-01", "2026-11-24")
        val routine = routines(entries, "2026-11-24").single()
        assertEquals(8, routine.timedCount)
    }

    @Test fun ninePmBatchLoggingGivesNoTimeClaim() {
        val batched = afternoons.flatMapIndexed { i, day ->
            listOf(
                e("2026-11-$day", 180, "food", "lunch").at("21:00", TimeBasis.LOGGING).copy(loggingSessionId = "s$i"),
                e("2026-11-$day", 120, "transport", "auto").at("21:00", TimeBasis.LOGGING).copy(loggingSessionId = "s$i"),
            )
        } + filler("2026-11-01", "2026-11-24")
        val a =
            analyse(
                slice(batched, cat("food", 8_000), cat("transport"), cat("other")),
                QuestionFrame(asks = patterns, categoryIds = setOf("food", "transport")),
                "2026-11-24",
            )
        assertTrue(checkNotNull(a.patterns).routines.all { it.window == null })
        assertTrue(a.findings.none { Claim.TIME in it.allowedClaims })
        assertTrue(a.en().contains("Most of these entries were saved in batches, so their times aren't used."), a.en().toString())
    }

    @Test fun aSingleLoggingTimeCountsWeakly() {
        val single = afternoons.mapIndexed { i, day -> e("2026-11-$day", 35, "food", "coffee").at("15:${10 + i}", TimeBasis.LOGGING) } +
            filler("2026-11-01", "2026-11-24")
        assertNotNull(routines(single, "2026-11-24").single().window)
    }

    @Test fun thinDataGivesFactsOnlyAndNoTrend() {
        val two = listOf(e("2026-11-02", 400, "food", "dinner"), e("2026-11-20", 300, "food", "dinner"))
        val a = analyse(slice(two, cat("food", 8_000)), QuestionFrame(asks = setOf(SpendAsk.TOTAL, SpendAsk.PATTERNS)), "2026-11-25")
        assertTrue(a.findings.none { it.type in setOf(FindingType.ROUTINE, FindingType.BURST, FindingType.SMALL_LEAK, FindingType.NO_PATTERNS) })
        assertEquals("Only 2 days of the last 24 have entries: too little to say anything about habits.", a.en().last())
    }

    // Small leaks (§5.5)

    @Test fun smallLeaksAreReportedOneByOneAndTogether() {
        val weekdays = listOf("09", "10", "11", "12", "13", "16", "17", "18", "19", "20").map { "2026-11-$it" }
        val coffee = weekdays.filterIndexed { i, _ -> i % 2 == 0 }.map { e(it, 35, "food", "namma coffee") }
        val bakery = weekdays.map { e(it, 50, "food", "bakery") }
        val a = analyse(slice(coffee + bakery, cat("food", 8_000)), QuestionFrame(asks = patterns), "2026-11-20")
        val leaks = a.all(FindingType.SMALL_LEAK).map { it.contribution }
        assertEquals(listOf(Money.rupees(500), Money.rupees(175)), leaks)
        assertTrue(
            a.en().contains("Together these 2 small habits come to ₹675 so far, ₹405 more if they continue, ₹1,080 by 30 Nov: 14% of your Food budget."),
            a.facts(app.pennypulse.domain.ai.Language.EN, FindingSlots.Plain, 2026).toString(),
        )
        assertTrue(a.all(FindingType.ROUTINE).first { it.metrics["subject"].toString().contains("bakery") }.templateKey.contains("every"))
    }

    // Change decomposition (§5.7)

    @Test fun tenDaysAtTwoHundredToFourteenAtTwoThirtyIsEightHundredFrequencyAndFourHundredTwentyPrice() {
        val oct = (1..10).map { e("2026-10-%02d".format(it * 2), 200, "food") }
        val nov = (1..14).map { e("2026-11-%02d".format(it), 230, "food") }
        val a =
            analyse(
                slice(oct + nov + filler("2026-10-01", "2026-11-24"), cat("food"), cat("other")),
                QuestionFrame(asks = why, categoryIds = setOf("food")),
                "2026-11-24",
            )
        val change = checkNotNull(a.change)
        assertEquals(Money.rupees(1_220), change.delta)
        val split = change.parts.single { !it.contribution.isZero }
        assertEquals(Money.rupees(800), split.frequency)
        assertEquals(Money.rupees(420), split.price)
    }

    @Test fun anIncompletelyLoggedBaselineSaysTooLittleRatherThanSplitting() {
        val nov = (1..14).map { e("2026-11-%02d".format(it), 230, "food") }
        val first = analyse(slice(nov, cat("food")), QuestionFrame(asks = why), "2026-11-24")
        assertEquals(FindingType.CHANGE_TOO_LITTLE, first.findings.first().type)
        val sparse = analyse(slice(nov + e("2026-10-02", 100, "food"), cat("food")), QuestionFrame(asks = why), "2026-11-24")
        assertTrue(checkNotNull(sparse.change).parts.all { it.frequency == null }, "unknown days are not zero (P6)")
    }

    @Test fun contributionsAndResidualAlwaysAddUpToTheChange() {
        val random = Random(17)
        val categories = listOf("food", "transport", "emi", "fun")
        val notes = listOf(null, "lunch", "auto", "movie", "chai", "netflix")
        repeat(60) { run ->
            val entries = (0 until 40 + random.nextInt(160)).map {
                val day = d("2026-08-01").plusDays(random.nextInt(116).toLong())
                val rupees = if (random.nextInt(20) == 0) 2_000L + random.nextInt(4_000) else 20L + random.nextInt(300)
                e(day.toString(), rupees, categories[random.nextInt(categories.size)], notes[random.nextInt(notes.size)])
                    .copy(amount = Money(rupees * 100 + random.nextInt(100)))
            }
            val comparison = if (run % 2 == 0) Comparison.USUAL else Comparison.LAST_PERIOD_SAME_ELAPSED
            val s = slice(entries, cat("food", 8_000), cat("transport"), cat("emi", template = "emi_loans"), cat("fun"))
            val change = analyse(s, QuestionFrame(asks = why, comparison = comparison), "2026-11-24").change ?: return@repeat
            assertEquals(change.delta.minor, change.parts.sumOf { it.contribution.minor }, "run $run")
            change.parts.filter { it.frequency != null }.forEach {
                assertEquals(it.contribution.minor, checkNotNull(it.frequency).minor + checkNotNull(it.price).minor, "run $run split")
            }
            // Each entry is in at most one part.
            val ids = change.parts.flatMap { p -> p.entries.map { it.id } }
            assertEquals(ids.size, ids.toSet().size, "run $run counted an entry twice")
        }
    }

    @Test fun everyEntryHasExactlyOneNatureCommittedFirst() {
        val a = churchStreet(churchStreet + e("2026-11-01", 12_000, "emi"), QuestionFrame(asks = why))
        val shared = checkNotNull(a.patterns)
        val dinner = churchStreet.single { it.id == "dinner" }
        assertEquals(SpendNature.OCCASION, shared.natureOf(dinner))
        assertEquals(SpendNature.ORDINARY, shared.natureOf(churchStreet.single { it.id == "ride" }))
    }

    // Drift and data quality (§5.9)

    @Test fun aRisingUsualPriceAndARisingCategoryAreSaid() {
        val oct = listOf("05", "12", "19").map { e("2026-10-$it", 160, "food", "thali") }
        val nov = listOf("05", "12", "19").map { e("2026-11-$it", 190, "food", "thali") }
        val rising = listOf("2026-08-10" to 1_000L, "2026-09-10" to 1_200L, "2026-10-10" to 1_500L).map { (day, r) -> e(day, r, "fun") }
        val a =
            analyse(
                slice(oct + nov + rising + filler("2026-10-28", "2026-11-24"), cat("food"), cat("fun"), cat("other")),
                QuestionFrame(asks = patterns),
                "2026-11-24",
            )
        assertTrue(a.findings.any { it.type == FindingType.PRICE_DRIFT }, a.findings.map { it.templateKey to it.categoryIds }.toString())
        assertTrue(a.findings.any { it.type == FindingType.CATEGORY_DRIFT && it.categoryIds == listOf("fun") })
    }

    @Test fun twoEntriesSavedWithinTwoMinutesAreOnlySuggestedAsADuplicate() {
        val t = java.time.Instant.parse("2026-11-20T10:00:00Z")
        val twins = listOf(
            e("2026-11-20", 250, "food", "auto").copy(createdAt = t),
            e("2026-11-20", 250, "food", "auto").copy(createdAt = t.plusSeconds(60)),
        )
        val a =
            analyse(
                slice(twins + filler("2026-11-01", "2026-11-24"), cat("food"), cat("other")),
                QuestionFrame(asks = setOf(SpendAsk.TOTAL, SpendAsk.PATTERNS), categoryIds = setOf("food")),
                "2026-11-24",
            )
        assertEquals(Money.rupees(500), a.total, "both stay in totals (DS-14)")
        assertTrue(a.findings.any { it.type == FindingType.DUPLICATE })
    }

    @Test fun payDaySpendingInTwoPeriodsIsSaidWithoutSayingAfter() {
        val periodsPaid = listOf("2026-09", "2026-10").flatMap { m ->
            (1..30).map { day -> e("$m-%02d".format(day), if (day <= 5) 900 else 100, "fun") }
        }
        val salary = listOf("2026-09-01", "2026-10-01").map { e(it, 50_000, null) }
        val s = slice(periodsPaid + filler("2026-10-28", "2026-11-24"), cat("fun"), cat("other")).copy(incoming = salary)
        val a = analyse(s, QuestionFrame(asks = patterns), "2026-11-24")
        val payday = a.all(FindingType.PAYDAY).single()
        noWords(listOf(FindingTemplates.render(payday, app.pennypulse.domain.ai.Language.EN, FindingSlots.Plain, 2026)), "after", "because")
    }

    // Repayment candidates (§5.8)

    @Test fun aRepaymentIsOnlyACandidateAndChangesNoNumber() {
        val dinner = e("2026-11-14", 4_000, "food", "team dinner", id = "meal")
        val lunches = (1..13).map { e("2026-11-%02d".format(it), 150, "food") }
        val back = e("2026-11-23", 2_500, null, "dinner money")
        val s = slice(lunches + dinner, cat("food", 8_000)).copy(incoming = listOf(back, e("2026-11-22", 9_000, null, "salary")))
        val a = analyse(s, QuestionFrame(asks = setOf(SpendAsk.TOTAL, SpendAsk.OCCASION_COST), categoryIds = setOf("food")), "2026-11-24")
        assertEquals(Money.rupees(5_950), a.total, "an unconfirmed credit changes nothing")
        assertEquals("₹2,500 came in on 23 Nov. Was it for the ₹4,000 payment on 14 Nov?", a.en().single { it.contains("came in") })
        val rules = rules.repayment
        val matcher = app.pennypulse.domain.behaviour.detectors.RepaymentMatcher
        assertEquals(1, matcher.candidates(dinner, listOf(e("2026-11-16", 1_000, null)), rules).size, "a quarter share")
        assertTrue(matcher.candidates(dinner, listOf(e("2026-11-16", 1_100, null, "rent")), rules).isEmpty())
        assertTrue(matcher.candidates(dinner, listOf(e("2026-12-10", 2_000, null, "dinner")), rules).isEmpty(), "after 21 days")
        assertNull(analyse(s, QuestionFrame(asks = setOf(SpendAsk.TOTAL)), "2026-11-24").patterns, "plain asks don't build patterns")
    }

    @Test fun everyPatternAskOn1500RowsStaysUnder150Ms() {
        val random = Random(3)
        val categories = (1..12).map { cat("c$it", 10_000) }
        val entries = (0 until 1_500).map { i ->
            e(d("2026-08-01").plusDays((i % 115).toLong()).toString(), 50L + random.nextInt(400), "c${i % 12 + 1}", "note ${word(i % 40)}")
        }
        val s = slice(entries, *categories.toTypedArray())
        val frame = QuestionFrame(asks = SpendAsk.entries.toSet())
        repeat(5) { analyse(s, frame, "2026-11-24") }
        val runs = (1..5).map {
            val start = System.nanoTime()
            analyse(s, frame, "2026-11-24")
            (System.nanoTime() - start) / 1_000_000
        }
        assertTrue(runs.min() < 150, "analysis took $runs ms")
    }
}
