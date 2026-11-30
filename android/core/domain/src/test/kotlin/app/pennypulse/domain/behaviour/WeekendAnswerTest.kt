package app.pennypulse.domain.behaviour

import app.pennypulse.domain.behaviour.BehaviourFixtures.analyse
import app.pennypulse.domain.behaviour.BehaviourFixtures.cat
import app.pennypulse.domain.behaviour.BehaviourFixtures.e
import app.pennypulse.domain.behaviour.BehaviourFixtures.en
import app.pennypulse.domain.behaviour.BehaviourFixtures.slice
import java.time.DayOfWeek
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Found on a phone on 30 Nov 2026: with four categories over budget, "what about weekends?" repeated the whole month's list. The
 * limit lines filled the six-sentence answer and nothing about weekends was left.
 */
class WeekendAnswerTest {
    private val categories = listOf("food", "fun", "snacks", "travel")
    private val ledger = slice(
        // Each category goes over on a weekday, and has a little on Saturday the 7th.
        categories.flatMap { listOf(e("2026-11-03", 2_000, it, "weekday $it"), e("2026-11-07", 100, it, "saturday $it")) },
        *categories.map { cat(it, 500) }.toTypedArray(),
    )

    /** The frame a "what about weekends?" follow-up makes after "where and when did I overspend?". */
    private val frame = QuestionFrame(
        asks = setOf(SpendAsk.OVERRUN, SpendAsk.WHEN, SpendAsk.TOTAL),
        weekdays = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
    )

    @Test fun aWeekendAnswerSaysWhatTheWeekendsHold() {
        val said = analyse(ledger, frame, "2026-11-29").en()
        assertTrue(said.any { "₹400" in it }, said.toString())
        assertTrue(said.any { "per weekend day" in it }, said.toString())
    }

    @Test fun wholeMonthLimitsAreNotSaidAboutChosenDays() {
        val a = analyse(ledger, frame, "2026-11-29")
        val limitLines = setOf(FindingType.OVER_LIMIT, FindingType.OVERALL_PLAN, FindingType.DAILY_ALLOWANCE)
        assertTrue(a.findings.none { it.type in limitLines }, a.en().toString())
    }

    @Test fun weekendsWithNothingSpentSaySo() {
        val onlyWeekdays = slice(categories.map { e("2026-11-03", 2_000, it, "weekday $it") }, *categories.map { cat(it, 500) }.toTypedArray())
        val a = analyse(onlyWeekdays, frame, "2026-11-29")
        assertTrue(a.findings.any { it.type == FindingType.NOTHING_SPENT }, a.en().toString())
    }

    @Test fun theSameQuestionAboutEveryDayStillLeadsWithTheLimits() {
        val a = analyse(ledger, frame.copy(asks = setOf(SpendAsk.OVERRUN, SpendAsk.WHEN), weekdays = emptySet()), "2026-11-29")
        assertTrue(a.said().first().type == FindingType.OVER_LIMIT, a.en().toString())
    }
}
