package app.pennypulse.domain.analysis

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.DayOfWeek

/** Pure Analysis maths (S-AN-*): ranking, the Other slice, exact percentages, the daily series and the calendar layout. */
object AnalysisMath {
    const val DONUT_SLICES = 8
    const val HEAT_STEPS = 5
    private const val FULL = 10_000L

    /**
     * Percentages in hundredths of a percent by the largest-remainder method, so they add up to exactly 10000 whenever the
     * total is positive. Ties on the remainder go to the earlier (larger) entry.
     */
    fun hundredths(amounts: List<Long>): List<Int> {
        val total = amounts.sum()
        if (total <= 0L) return amounts.map { 0 }
        val floors = amounts.map { Math.floorDiv(it * FULL, total) }
        val remainders = amounts.map { Math.floorMod(it * FULL, total) }
        val missing = (FULL - floors.sum()).toInt()
        val bumped = amounts.indices.sortedWith(compareByDescending<Int> { remainders[it] }.thenBy { it }).take(missing).toSet()
        return amounts.indices.map { (floors[it] + if (it in bumped) 1 else 0).toInt() }
    }

    /** Ranks categories by amount (ties by name), gives each its exact share and builds the donut: top 8 plus "Other (n)". */
    fun rollup(
        totals: List<CategoryTotal>,
        label: (String?) -> Label,
    ): Rollup {
        val merged = totals.groupBy { it.categoryId }.map { (id, rows) -> id to Money(rows.sumOf { it.amount.minor }) }
        val ranked = merged.filter { it.second.minor > 0 }
            .map { (id, amount) -> Triple(id, label(id), amount) }
            .sortedWith(compareByDescending<Triple<String?, Label, Money>> { it.third }.thenBy { it.second.name.lowercase() })
        val total = Money(ranked.sumOf { it.third.minor })
        val pct = hundredths(ranked.map { it.third.minor })
        val shares = ranked.mapIndexed { i, (id, l, amount) -> CategoryShare(id, l.name, l.icon, amount, pct[i]) }
        val top = shares.take(DONUT_SLICES).mapIndexed { i, s -> DonutSlice(s.name, s.amount, s.hundredths, i) }
        val rest = shares.drop(DONUT_SLICES)
        val slices = if (rest.isEmpty()) {
            top
        } else {
            top + DonutSlice("", Money(rest.sumOf { it.amount.minor }), rest.sumOf { it.hundredths }, DONUT_SLICES, otherCount = rest.size)
        }
        return Rollup(total, shares, slices)
    }

    /** One value per day of the period, zero days included. */
    fun daily(period: PeriodSpan, totals: List<DayTotal>): List<DayValue> {
        val byDay = totals.groupBy { it.day }.mapValues { (_, rows) -> Money(rows.sumOf { it.amount.minor }) }
        return generateSequence(period.startsOn) { it.plusDays(1) }.takeWhile { !it.isAfter(period.endsOn) }
            .map { DayValue(it, byDay[it] ?: Money.ZERO) }.toList()
    }

    /** Sun–Sat grid: leading blanks to the first day's weekday, trailing blanks to a full week. Heat is relative to the busiest day. */
    fun calendar(series: List<DayValue>): List<CalendarCell> {
        if (series.isEmpty()) return emptyList()
        val max = series.maxOf { it.amount.minor }
        val lead = series.first().day.dayOfWeek.sundayFirstIndex()
        val cells = MutableList(lead) { CalendarCell(null, Money.ZERO, 0, false) }
        series.forEachIndexed { i, v ->
            cells += CalendarCell(v.day, v.amount, intensity(v.amount.minor, max), showMonth = i == 0 || v.day.dayOfMonth == 1)
        }
        while (cells.size % WEEK != 0) cells += CalendarCell(null, Money.ZERO, 0, false)
        return cells
    }

    /** 0 for no spend, else 1..5 by the day's fraction of [max]. */
    fun intensity(amount: Long, max: Long): Int =
        if (amount <= 0L || max <= 0L) 0 else Math.floorDiv(amount * HEAT_STEPS + max - 1, max).toInt().coerceIn(1, HEAT_STEPS)

    /** Account rows: every account that has activity, then "No account" last; names come from the data layer. */
    fun accountRows(totals: List<AccountTotal>, label: (String?) -> Label): List<AccountRow> =
        totals.filter { !it.expense.isZero || !it.income.isZero }
            .map { AccountRow(it.accountId, label(it.accountId).name, label(it.accountId).icon, it.expense, it.income) }
            .sortedWith(compareBy<AccountRow> { it.key == null }.thenByDescending { it.expense.minor + it.income.minor }.thenBy { it.name.lowercase() })

    /**
     * Axis values for a chart that tops out at [max]: [count] evenly spaced round numbers from 0 up, in minor units.
     * The step is 1, 2, 2.5 or 5 times a power of ten rupees, so labels read `₹5,000` rather than `₹4,873`.
     */
    fun niceTicks(
        max: Long,
        count: Int = 4,
    ): List<Long> {
        val intervals = (count - 1).coerceAtLeast(1)
        val rough = (max.coerceAtLeast(1L) + intervals - 1) / intervals
        val step = generateSequence(RUPEE) { it * 10 }
            .flatMap { m -> sequenceOf(m, m * 2, m * 5 / 2, m * 5) }
            .first { it >= rough }
        return (0..intervals).map { it * step }
    }

    /** `950`, `12.4k`, `1.2L` (lakh), `3.4Cr`: short enough that a calendar cell never overflows. */
    fun abbreviate(money: Money): String {
        val rupees = money.abs().minor / 100
        val sign = if (money.isNegative) "-" else ""
        return sign + when {
            rupees < 1_000 -> rupees.toString()
            rupees < 100_000 -> tenths(rupees, 1_000) + "k"
            rupees < 10_000_000 -> tenths(rupees, 100_000) + "L"
            else -> tenths(rupees, 10_000_000) + "Cr"
        }
    }

    private fun tenths(
        value: Long,
        unit: Long,
    ): String {
        val t = value * 10 / unit // truncated, never rounded up into the next unit
        return if (t % 10 == 0L) (t / 10).toString() else "${t / 10}.${t % 10}"
    }

    private const val WEEK = 7
    private const val RUPEE = 100L

    private fun DayOfWeek.sundayFirstIndex() = value % WEEK
}
