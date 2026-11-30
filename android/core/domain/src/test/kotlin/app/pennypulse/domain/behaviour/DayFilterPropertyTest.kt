package app.pennypulse.domain.behaviour

import app.pennypulse.domain.behaviour.BehaviourFixtures.analyse
import app.pennypulse.domain.behaviour.BehaviourFixtures.cat
import app.pennypulse.domain.behaviour.BehaviourFixtures.d
import app.pennypulse.domain.behaviour.BehaviourFixtures.e
import app.pennypulse.domain.behaviour.BehaviourFixtures.en
import app.pennypulse.domain.behaviour.BehaviourFixtures.slice
import java.time.DayOfWeek
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A question limited to some weekdays ("what about weekends?") must say only what those days hold. Found on a phone on 29 Nov 2026:
 * a weekday one-off in a weekend question crashed the engine ("Template occasion.note needs {share}"), or, with a little weekend
 * spending in the same category, was reported as "3000% of its spending here".
 */
class DayFilterPropertyTest {
    private val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    private val asks = setOf(SpendAsk.WHY, SpendAsk.OCCASION_COST)
    private val weekdayGames = listOf(2, 3, 4, 5, 6, 9, 10, 11, 12, 13).map { e("2026-11-%02d".format(it), 100, "fun", "game " + ('a' + it)) }
    private val cinema = e("2026-11-27", 3_000, "fun", "cinema")

    private fun weekendAnswer(extra: List<SpendEntry>) =
        analyse(slice(weekdayGames + cinema + extra, cat("fun", 800)), QuestionFrame(asks = asks, weekdays = weekend), "2026-11-29")

    @Test fun aWeekdayOneOffIsNotPartOfAWeekendAnswer() {
        val a = weekendAnswer(emptyList())
        assertTrue(a.findings.none { it.type == FindingType.OCCASION }, a.en().toString())
        assertTrue(a.en().none { "cinema" in it }, a.en().toString())
    }

    @Test fun weekendSpendingInTheSameCategoryDoesNotBringTheWeekdayOneOffIn() {
        val a = weekendAnswer(listOf(e("2026-11-14", 100, "fun", "arcade")))
        assertTrue(a.findings.none { it.type == FindingType.OCCASION }, a.en().toString())
    }

    @Test fun aOneOffOnAnAskedDayIsStillReported() {
        val a = analyse(slice(weekdayGames + cinema, cat("fun", 800)), QuestionFrame(asks = asks, weekdays = setOf(DayOfWeek.FRIDAY)), "2026-11-29")
        assertTrue(a.findings.any { it.type == FindingType.OCCASION }, a.en().toString())
    }

    /** Over random ledgers, every ask with every day filter renders, and no sentence's share is impossible. */
    @Test fun everyDayFilterRendersAndEverySentenceAddsUp() {
        val random = Random(29)
        val filters = listOf(emptySet(), weekend, DayOfWeek.entries.toSet() - weekend) + DayOfWeek.entries.map { setOf(it) }
        val failures = mutableListOf<String>()
        repeat(40) { run ->
            var n = 0
            val entries = Coverage.days(d("2026-08-01"), d("2026-11-29")).flatMap { day ->
                List(random.nextInt(4)) {
                    e(day.toString(), 20L + random.nextInt(300), listOf("food", "fun", "bills")[random.nextInt(3)], "w${random.nextInt(6)}")
                } + listOfNotNull(
                    e(day.toString(), 2_500L + random.nextInt(900), listOf("food", "fun")[random.nextInt(2)], "big${n++}", review = random.nextInt(4) == 0)
                        .takeIf { random.nextInt(20) == 0 },
                )
            }
            val s = slice(entries, cat("food", 6_000), cat("fun", 800), cat("bills", 2_000))
            filters.forEach { days ->
                runCatching {
                    val a = analyse(s, QuestionFrame(asks = SpendAsk.entries.toSet(), weekdays = days), "2026-11-29")
                    a.en()
                    a.findings.filter { it.type == FindingType.OCCASION }.forEach { finding ->
                        val share = (finding.metrics["share"] as? FindingValue.Pct)?.percent?.tenths ?: -1
                        val rest = (finding.metrics["rest"] as FindingValue.Amount).money
                        if (share !in 0..1000 || rest.isNegative) failures += "run $run $days share=$share rest=${rest.minor}"
                    }
                }.onFailure { failures += "run $run $days ${it.message}" }
            }
        }
        assertEquals(emptyList(), failures.take(8))
    }
}
