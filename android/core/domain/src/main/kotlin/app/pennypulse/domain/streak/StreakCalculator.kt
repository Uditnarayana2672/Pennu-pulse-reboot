package app.pennypulse.domain.streak

import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth

/**
 * A streak day is earned by CREATING a manual transaction on that local day, not by the transaction's
 * date (S-G-7, ADR-06). Two automatic freezes per calendar month, never accumulating (S-HO-10).
 *
 * The evaluation is a pure replay of history from the first logged day to yesterday. That makes it
 * idempotent by construction (S-HO-11), lets it walk every missed day in order after a long absence
 * (C-13) and means a persisted streak row is only ever a cache.
 */
data class StreakSnapshot(
    /** Consecutive earned/frozen days up to and including yesterday. */
    val currentThroughYesterday: Int,
    val longest: Int,
    val freezesLeft: Int,
    /** First day of the calendar month the freezes belong to. */
    val freezesResetOn: LocalDate?,
    val lastActiveDate: LocalDate?,
    /** Days on which a freeze was consumed, oldest first (written to habit_log.freeze_used). */
    val freezeDays: List<LocalDate>,
    val loggedToday: Boolean,
    /** Yesterday was missed and the day before was logged: offer the two-day catch-up (S-HO-12). */
    val missedYesterday: Boolean,
    val evaluatedThrough: LocalDate,
) {
    /** What the streak chip shows: today counts as soon as something is logged. */
    val current: Int get() = currentThroughYesterday + if (loggedToday) 1 else 0
    val freezeAvailable: Boolean get() = freezesLeft > 0
}

sealed interface StreakEvaluation {
    data class Evaluated(val snapshot: StreakSnapshot) : StreakEvaluation

    /** C-14: the clock moved backwards; nothing is written. */
    data class ClockWentBackwards(val evaluatedThrough: LocalDate, val today: LocalDate) : StreakEvaluation
}

class StreakCalculator(private val clock: Clock) {
    companion object {
        const val FREEZES_PER_MONTH = 2
    }

    /**
     * @param loggedDates local creation dates of `source='manual'` transactions (deleted ones included:
     *   deleting never clears a day, S-HO-13). Dates after today are ignored (C-14).
     * @param previouslyEvaluatedThrough the last day a previous run covered, if known.
     */
    fun evaluate(
        loggedDates: Set<LocalDate>,
        previouslyEvaluatedThrough: LocalDate? = null,
        today: LocalDate = LocalDate.now(clock),
    ): StreakEvaluation {
        val yesterday = today.minusDays(1)
        if (previouslyEvaluatedThrough != null && yesterday.isBefore(previouslyEvaluatedThrough)) {
            return StreakEvaluation.ClockWentBackwards(previouslyEvaluatedThrough, today)
        }
        val logged = loggedDates.filter { !it.isAfter(today) }.toSet()
        val first = logged.minOrNull()
        var current = 0
        var longest = 0
        var freezes = FREEZES_PER_MONTH
        var resetOn: LocalDate? = null
        var lastActive: LocalDate? = null
        val freezeDays = ArrayList<LocalDate>()
        var month: YearMonth? = null
        var day = first
        while (day != null && !day.isAfter(yesterday)) {
            val ym = YearMonth.from(day)
            if (ym != month) { // first local day of a month: reset, never accumulate
                month = ym
                freezes = FREEZES_PER_MONTH
                resetOn = ym.atDay(1)
            }
            when {
                day in logged -> {
                    current++
                    lastActive = day
                }
                current > 0 && freezes > 0 -> {
                    freezes--
                    freezeDays += day
                }
                else -> current = 0
            }
            longest = maxOf(longest, current)
            day = day.plusDays(1)
        }
        val loggedToday = today in logged
        if (month != null && YearMonth.from(today) != month) { // today is in a new month the loop has not reached
            freezes = FREEZES_PER_MONTH
            resetOn = YearMonth.from(today).atDay(1)
        } else if (month == null) {
            resetOn = YearMonth.from(today).atDay(1)
        }
        val dayBefore = yesterday.minusDays(1)
        // Exactly one missed day: yesterday absent, the day before logged (a freeze may have covered it).
        val missedYesterday = first != null && yesterday !in logged && dayBefore in logged
        val snapshot =
            StreakSnapshot(
                currentThroughYesterday = current,
                longest = maxOf(longest, current + if (loggedToday) 1 else 0),
                freezesLeft = freezes,
                freezesResetOn = resetOn,
                lastActiveDate = if (loggedToday) today else lastActive,
                freezeDays = freezeDays,
                loggedToday = loggedToday,
                missedYesterday = missedYesterday,
                evaluatedThrough = yesterday,
            )
        return StreakEvaluation.Evaluated(snapshot)
    }
}
