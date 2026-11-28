package app.pennypulse.domain.behaviour

import app.pennypulse.domain.behaviour.BehaviourFixtures.analyse
import app.pennypulse.domain.behaviour.BehaviourFixtures.cat
import app.pennypulse.domain.behaviour.BehaviourFixtures.d
import app.pennypulse.domain.behaviour.BehaviourFixtures.e
import app.pennypulse.domain.behaviour.BehaviourFixtures.en
import app.pennypulse.domain.behaviour.BehaviourFixtures.slice
import app.pennypulse.domain.money.Money
import java.time.LocalTime
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P17 part I: the LLD 23 §13 rows that had no test of their own, and the §14 property that time evidence never moves a total. */
class SpendingEdgeCasesTest {
    private val today = "2026-11-20"

    private fun weekdays(from: String, to: String) = Coverage.days(d(from), d(to)).filter { it.dayOfWeek.value <= 5 }.map { it.toString() }

    private fun habit(note: String, rupees: Long = 100) = weekdays("2026-11-02", today).map { e(it, rupees, "food", note) }

    private val everyPattern = QuestionFrame(asks = setOf(SpendAsk.OVERRUN, SpendAsk.PATTERNS, SpendAsk.WHY, SpendAsk.FORECAST))

    /** DS-13: SMS reading isn't built, so nothing reconciles a pair. Two near-equal saves are only suggested, never merged. */
    @Test fun ds13APossibleDoubleEntryIsSuggestedAndNeverMergedByTheEngine() {
        val at = java.time.Instant.parse("2026-11-20T10:00:00Z")
        val pair = listOf(
            e(today, 250, "food", "auto").copy(createdAt = at),
            e(today, 250, "food", "auto").copy(createdAt = at.plusSeconds(60)),
        )
        val a = analyse(slice(pair + habit("lunch"), cat("food", 8_000)), QuestionFrame(asks = setOf(SpendAsk.TOTAL, SpendAsk.PATTERNS)), today)
        assertEquals(2, a.entries.count { it.note == "auto" })
        assertTrue(a.findings.any { it.type == FindingType.DUPLICATE })
    }

    @Test fun ds15NightlyBatchLoggingGivesNoTimeClaimButDatePatternsStillWork() {
        val batch = weekdays("2026-11-02", today).flatMap { day ->
            listOf(180L to "lunch", 40L to "tea").map { (amount, note) ->
                e(day, amount, "food", note).copy(basis = TimeBasis.LOGGING, clock = LocalTime.of(21, 0), loggingSessionId = "night-$day")
            }
        }
        val a = analyse(slice(batch, cat("food", 8_000)), everyPattern, today)
        val routines = assertNotNull(a.patterns).routines
        assertTrue(routines.isNotEmpty(), "days still show the habit")
        assertTrue(routines.all { it.window == null })
        assertTrue(a.findings.none { Claim.TIME in it.allowedClaims })
        assertFalse(a.en().any { "9:00" in it || "pm" in it }, a.en().toString())
    }

    @Test fun ds22AProtectedCategoryOverItsLimitIsReportedAndNeverSuggested() {
        val entries = weekdays("2026-11-02", today).map { e(it, 400, "family", "send home") }
        val s = slice(entries, cat("family", 3_000, template = "family_support"))
        val a = analyse(s, QuestionFrame(asks = setOf(SpendAsk.OVERRUN, SpendAsk.FORECAST, SpendAsk.WHAT_IF, SpendAsk.CUT)), today)
        assertTrue(a.findings.any { it.type == FindingType.OVER_LIMIT }, a.en().toString())
        assertTrue(a.findings.none { it.type == FindingType.CUT_OPTION })
        assertNull(a.cutQuestion, "a protected default is not asked about either")
        assertTrue(assertNotNull(a.forecast).scenarios.isEmpty())
    }

    /** DS-23: "that wasn't one outing": the name is removed or the finding hidden, and the next calculation shows it. */
    @Test fun ds23ADisputedFindingIsHiddenOrUnnamedAndRecomputed() {
        val entries = (1..20).map { e("2026-11-%02d".format(it), 150 + it.toLong(), "food", "meal ${'a' + it}") } +
            e("2026-11-14", 3_000, "food", "party order")
        val asks = QuestionFrame(asks = setOf(SpendAsk.WHY, SpendAsk.OCCASION_COST))
        val signature = FindingSignatures.occasion(d("2026-11-14"), "food")
        fun with(choices: SpendChoiceData) = analyse(slice(entries, cat("food", 8_000)).copy(choices = choices), asks, today)
        val named = with(SpendChoiceData(labels = listOf(BehaviourLabel(signature, LabelKind.OCCASION, "team outing"))))
        assertTrue(named.en().any { "team outing" in it }, named.en().toString())
        assertTrue(with(SpendChoiceData()).en().none { "team outing" in it }, "removing the name puts the note back")
        val hidden = with(SpendChoiceData(dismissals = listOf(Dismissal(signature))))
        assertTrue(hidden.findings.none { it.type == FindingType.OCCASION })
        assertEquals(named.total, hidden.total)
    }

    @Test fun ds24ALabelStaysOnItsSignatureAndAChangedHabitIsANewPattern() {
        val first = analyse(slice(habit("lunch", 180), cat("food")), everyPattern, today)
        val signature = assertNotNull(first.patterns).routines.single().signature
        val labels = SpendChoiceData(labels = listOf(BehaviourLabel(signature, LabelKind.PATTERN, "office lunch")))
        fun routine(amount: Long) =
            assertNotNull(analyse(slice(habit("lunch", amount), cat("food")).copy(choices = labels), everyPattern, today).patterns).routines.single()
        assertEquals("office lunch", routine(200).label, "the same amount band")
        assertNull(routine(700).label, "four bands away is another habit")
        assertEquals(1, labels.labels.size, "the old name is kept for the old signature")
    }

    @Test fun timeEvidenceNeverChangesATotalOrARanking() {
        val random = Random(17)
        repeat(30) { run ->
            val plain = Coverage.days(d("2026-09-01"), d(today)).flatMap { day ->
                List(random.nextInt(4)) {
                    e(
                        day.toString(),
                        20L + random.nextInt(600),
                        listOf("food", "transport")[random.nextInt(2)],
                        listOf("lunch", "tea", null)[random.nextInt(3)],
                    )
                }
            }
            val timed = plain.map {
                it.copy(
                    basis = TimeBasis.entries[random.nextInt(TimeBasis.entries.size)],
                    clock = LocalTime.of(random.nextInt(24), random.nextInt(60)),
                    daypart = Daypart.entries[random.nextInt(Daypart.entries.size)],
                    loggingSessionId = "s${random.nextInt(50)}",
                )
            }
            val frame = QuestionFrame(asks = setOf(SpendAsk.OVERRUN, SpendAsk.TOTAL, SpendAsk.RANK, SpendAsk.PEAK_DAY, SpendAsk.BIGGEST_ENTRY, SpendAsk.WHY))
            val categories = arrayOf(cat("food", 5_000), cat("transport", 3_000))
            val a = analyse(slice(plain, *categories), frame, today)
            val b = analyse(slice(timed, *categories), frame, today)
            assertEquals(a.total, b.total, "run $run")
            assertEquals(a.where, b.where, "run $run")
            assertEquals(a.days.map { it.date to it.total }, b.days.map { it.date to it.total }, "run $run")
            assertEquals(a.verdicts.map { it.categoryId to it.spent }, b.verdicts.map { it.categoryId to it.spent }, "run $run")
            assertEquals(a.change?.delta ?: Money.ZERO, b.change?.delta ?: Money.ZERO, "run $run")
        }
    }
}
