package app.pennypulse.domain.period

import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** A budget period, inclusive on both ends (`starts_on`..`ends_on`). */
data class PeriodSpan(val id: String, val startsOn: LocalDate, val endsOn: LocalDate) {
    init {
        require(!endsOn.isBefore(startsOn)) { "period_dates_ordered: $startsOn..$endsOn" }
    }

    operator fun contains(date: LocalDate) = !date.isBefore(startsOn) && !date.isAfter(endsOn)

    val lengthInDays: Int get() = ChronoUnit.DAYS.between(startsOn, endsOn).toInt() + 1

    fun overlaps(other: PeriodSpan) = !endsOn.isBefore(other.startsOn) && !other.endsOn.isBefore(startsOn)
}

class PeriodOverlapException(message: String) : IllegalStateException(message)

/** What a period lookup needs the caller to do, per architecture D6. */
sealed interface PeriodResolution {
    data class Existing(val period: PeriodSpan) : PeriodResolution

    /** Create [toCreate] (oldest first). [carryLimitsInto] is the only one that receives carried limits. */
    data class Materialise(val toCreate: List<PeriodSpan>, val carryLimitsInto: PeriodSpan?) : PeriodResolution
}

/** Result of changing the salary date while a period is open (C-09). */
data class SalaryChangePlan(val stretchedOpen: PeriodSpan, val next: PeriodSpan)

/**
 * Period maths. Salary date is 1..28 or [LAST_DAY] (S-G-2, C-10) so every month has one; [LAST_DAY] lands on
 * the 28th, 29th, 30th or 31st depending on the month. All dates are local dates; "today" comes from the
 * injected [clock] (CLAUDE.md rule 5).
 */
class PeriodPlanner(private val clock: Clock) {
    fun today(): LocalDate = LocalDate.now(clock)

    /** S-ON-7: this month's salary day if today has reached it, otherwise last month's. */
    fun firstPeriodStart(
        salaryDay: Int,
        today: LocalDate = today(),
    ): LocalDate {
        requireSalaryDay(salaryDay)
        val thisMonth = salaryDate(YearMonth.from(today), salaryDay)
        return if (!today.isBefore(thisMonth)) thisMonth else salaryDate(YearMonth.from(today).minusMonths(1), salaryDay)
    }

    /** The day before the next occurrence of [salaryDay] strictly after [start]. */
    fun periodEndFor(
        start: LocalDate,
        salaryDay: Int,
    ): LocalDate = nextOccurrenceAfter(start, salaryDay).minusDays(1)

    fun firstPeriod(
        id: String,
        salaryDay: Int,
        today: LocalDate = today(),
    ): PeriodSpan {
        val start = firstPeriodStart(salaryDay, today)
        return PeriodSpan(id, start, periodEndFor(start, salaryDay))
    }

    /** The period that follows [previous]: starts the next day, ends the day before the next salary day. */
    fun periodAfter(
        previous: PeriodSpan,
        id: String,
        salaryDay: Int,
    ): PeriodSpan {
        val start = previous.endsOn.plusDays(1)
        return PeriodSpan(id, start, periodEndFor(start, salaryDay))
    }

    /** The period that precedes [following], walking backwards by salary-day occurrences. */
    fun periodBefore(
        following: PeriodSpan,
        id: String,
        salaryDay: Int,
    ): PeriodSpan {
        val end = following.startsOn.minusDays(1)
        val start = previousOccurrenceOnOrBefore(end, salaryDay)
        return PeriodSpan(id, start, end)
    }

    fun nextOccurrenceAfter(
        date: LocalDate,
        salaryDay: Int,
    ): LocalDate {
        requireSalaryDay(salaryDay)
        val candidate = salaryDate(YearMonth.from(date), salaryDay)
        return if (candidate.isAfter(date)) candidate else salaryDate(YearMonth.from(date).plusMonths(1), salaryDay)
    }

    private fun previousOccurrenceOnOrBefore(
        date: LocalDate,
        salaryDay: Int,
    ): LocalDate {
        val candidate = salaryDate(YearMonth.from(date), salaryDay)
        return if (!candidate.isAfter(date)) candidate else salaryDate(YearMonth.from(date).minusMonths(1), salaryDay)
    }

    fun periodFor(
        date: LocalDate,
        periods: List<PeriodSpan>,
    ): PeriodSpan? = periods.firstOrNull { date in it }

    /**
     * D6 / S-AD-12: which period holds [date], and what must be created if none does.
     * Never falls back to "the last period" (the comp's bug). Going forward creates the chain, carrying
     * limits only into the first new period; going backwards creates periods with no limits (C-08).
     */
    fun resolve(
        date: LocalDate,
        periods: List<PeriodSpan>,
        salaryDay: Int,
        newId: () -> String,
    ): PeriodResolution {
        periodFor(date, periods)?.let { return PeriodResolution.Existing(it) }
        require(periods.isNotEmpty()) { "resolve() needs at least one existing period" }
        val sorted = periods.sortedBy { it.startsOn }
        val created = ArrayList<PeriodSpan>()
        return if (date.isAfter(sorted.last().endsOn)) {
            var cursor = sorted.last()
            while (date !in cursor) {
                cursor = periodAfter(cursor, newId(), salaryDay)
                created += cursor
            }
            PeriodResolution.Materialise(created, carryLimitsInto = created.first())
        } else {
            var cursor = sorted.first()
            while (date !in cursor) {
                cursor = periodBefore(cursor, newId(), salaryDay)
                created.add(0, cursor)
            }
            PeriodResolution.Materialise(created, carryLimitsInto = null)
        }
    }

    /**
     * C-15: forward navigation never goes more than one period beyond the one that contains today.
     * True when moving forward from [viewing] is allowed (viewing the current period or an earlier one).
     */
    fun canNavigateForward(
        viewing: PeriodSpan,
        periods: List<PeriodSpan>,
        today: LocalDate = today(),
    ): Boolean {
        val current = periodFor(today, periods) ?: return false
        return viewing.startsOn <= current.endsOn
    }

    /**
     * C-09: change the salary day while [open] is running. [open] stretches without shortening its original span
     * to end the day before the new start; the next period starts on the new salary day. Closed periods are
     * never touched. The result is asserted overlap-free against [all] before it is returned.
     */
    fun planSalaryChange(
        open: PeriodSpan,
        all: List<PeriodSpan>,
        newSalaryDay: Int,
        nextId: String,
        today: LocalDate = today(),
    ): SalaryChangePlan {
        requireSalaryDay(newSalaryDay)
        val newStart = nextOccurrenceAfter(maxOf(today, open.endsOn), newSalaryDay)
        val stretched = PeriodSpan(open.id, open.startsOn, newStart.minusDays(1))
        val next = PeriodSpan(nextId, newStart, periodEndFor(newStart, newSalaryDay))
        val others = all.filter { it.id != open.id } + stretched + next
        assertNoOverlap(others)
        return SalaryChangePlan(stretched, next)
    }

    /** SQLite has no EXCLUDE constraint; this runs inside the same transaction before commit (C-09). */
    fun assertNoOverlap(periods: List<PeriodSpan>) {
        val sorted = periods.sortedBy { it.startsOn }
        for (i in 1 until sorted.size) {
            if (sorted[i - 1].overlaps(sorted[i])) {
                throw PeriodOverlapException("periods ${sorted[i - 1].id} and ${sorted[i].id} overlap")
            }
        }
    }

    private fun requireSalaryDay(day: Int) = require(isValidSalaryDay(day)) { "salary date must be 1..28 or $LAST_DAY, was $day" }

    companion object {
        val SALARY_DAY_RANGE = 1..28

        /** Stored salary day meaning "the last day of every month" (31 Jan, 28/29 Feb, 30 Apr, ...). */
        const val LAST_DAY = 31

        fun isValidSalaryDay(day: Int) = day in SALARY_DAY_RANGE || day == LAST_DAY

        /** The salary date in [month]: [LAST_DAY] is clamped to the month's length. */
        fun salaryDate(
            month: YearMonth,
            salaryDay: Int,
        ): LocalDate = month.atDay(minOf(salaryDay, month.lengthOfMonth()))

        /** Phase 2 recurring items allow 1..31 plus "last day" (C-10): do not reuse SALARY_DAY_RANGE there. */
        val RECURRING_DAY_RANGE = 1..31
    }
}
