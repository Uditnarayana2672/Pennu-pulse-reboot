package app.pennypulse.domain.analysis

import app.pennypulse.domain.budget.BoardModel
import app.pennypulse.domain.budget.HomeMath
import app.pennypulse.domain.budget.PaceCalculator
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate

/**
 * One limit that is being used up faster than the period passes, told as dates (Udit, 22 Dec 2026): the money already spent should have
 * lasted until [lastsUntil], which is [daysAhead] days from today.
 */
data class SpeedLane(
    val categoryId: String,
    val name: String,
    val icon: String,
    val spent: Money,
    val limit: Money,
    /** How far along the period's track the category has run: the share of its limit used, at most the whole of it. */
    val position: Percent,
    val lastsUntil: LocalDate,
    val daysAhead: Int,
    /** The day the limit is used up if this speed keeps on; null when that is after the period, or it is used up already. */
    val runsOutOn: LocalDate?,
    /** What a day may cost, today included, for the limit to last; zero when it is used up. */
    val perDay: Money,
    val over: Money?,
)

/** The race on Analysis: every too-fast category on one track from the period's first day to its last. */
data class SpeedTrack(val period: PeriodSpan, val today: LocalDate, val pace: Percent, val lanes: List<SpeedLane>)

object SpendSpeed {
    private const val MAX_LANES = 5
    private const val WHOLE = 1000

    /**
     * The running period only, fastest first. Bills and other commitments are left out: rent paid in full on day one is paid, not fast.
     * A category less than a day ahead is on pace.
     */
    fun track(board: BoardModel, period: PeriodSpan, today: LocalDate): SpeedTrack? {
        if (today !in period) return null
        val clock = PaceCalculator.clock(period, today)
        val rows = board.rows.filter { !it.fixed }.associateBy { it.limit.categoryId }
        val fast = HomeMath.atRisk(rows.values.map { Triple(it.limit.categoryId, it.figures.effective, it.figures.spent) }, clock, max = rows.size)
        val lanes = fast.mapNotNull { r ->
            val limit = rows.getValue(r.key).limit
            val used = minOf(r.spentPct.tenths, WHOLE)
            // The number of the period's days this much money was meant for.
            val days = used * clock.daysInPeriod / WHOLE
            val ahead = days - clock.elapsed
            if (ahead < 1 && r.overBy == null) return@mapNotNull null
            val room = (r.effective - r.spent).coerceAtLeast(Money.ZERO)
            SpeedLane(
                categoryId = r.key,
                name = limit.name,
                icon = limit.icon,
                spent = r.spent,
                limit = r.effective,
                position = Percent(used),
                lastsUntil = period.startsOn.plusDays((days - 1).coerceAtLeast(0).toLong()),
                daysAhead = ahead.coerceAtLeast(0),
                runsOutOn = r.daysToBreach?.takeIf { r.overBy == null }?.let { today.plusDays(it.toLong()) }?.takeIf { it < period.endsOn },
                perDay = Money(room.minor / clock.remaining),
                over = r.overBy,
            )
        }
        return SpeedTrack(period, today, clock.pace, lanes.take(MAX_LANES)).takeIf { lanes.isNotEmpty() }
    }
}
