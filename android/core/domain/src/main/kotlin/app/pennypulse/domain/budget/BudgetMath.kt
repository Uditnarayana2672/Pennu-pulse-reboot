package app.pennypulse.domain.budget

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A percentage held as tenths of a percent so no floating point is needed: 45.2% is `Percent(452)`. */
@JvmInline
value class Percent(val tenths: Int) : Comparable<Percent> {
    override fun compareTo(other: Percent) = tenths.compareTo(other.tenths)

    operator fun minus(other: Percent) = Percent(tenths - other.tenths)

    override fun toString(): String = "${tenths / 10}.${Math.abs(tenths % 10)}"

    val label: String get() = toString()

    companion object {
        /** round(numerator / denominator × 100, 1), half up, for non-negative inputs. */
        fun ratio(
            numerator: Long,
            denominator: Long,
        ): Percent {
            require(denominator > 0) { "denominator must be positive" }
            return Percent(Math.floorDiv(2 * numerator * 1000 + denominator, 2 * denominator).toInt())
        }
    }
}

/** Day arithmetic for a period as of a date (S-BU-6). `elapsed` includes today. */
data class PeriodClock(val daysInPeriod: Int, val elapsed: Int, val completed: Int, val remaining: Int, val pace: Percent)

object PaceCalculator {
    fun clock(
        period: PeriodSpan,
        asOf: LocalDate,
    ): PeriodClock {
        val dip = period.lengthInDays
        val elapsed = (ChronoUnit.DAYS.between(period.startsOn, asOf).toInt() + 1).coerceIn(1, dip)
        val completed = elapsed - 1
        return PeriodClock(
            daysInPeriod = dip,
            elapsed = elapsed,
            completed = completed,
            remaining = dip - elapsed + 1,
            pace = Percent.ratio(completed.toLong(), dip.toLong()),
        )
    }
}

enum class BudgetStatus(val label: String) {
    Breached("Breached"),
    OverPace("Over pace"),
    UnderPace("Under pace"),
    OnPace("On pace"),

    /** A fixed commitment (EMI, rent, bills) with a payment this period, within its limit (SB6). Never compared with pace. */
    Paid("Paid"),

    /** A fixed commitment not paid yet this period. */
    Due("Due"),

    /** A commitment with a due amount (a Debt row, P18): something paid, but less than is due. Never compared with pace. */
    PartPaid("Part paid"),
    NoLimit("No limit"),
}

/** Derived figures for one limit in one period (S-BU-6, S-BU-7). */
data class LimitFigures(
    val effective: Money,
    val spent: Money,
    val remaining: Money,
    /** Null when the effective limit is 0 (C-06): never infinity, never 100. */
    val spentPct: Percent?,
    val status: BudgetStatus,
)

object LimitMath {
    private val SLACK = Percent(50) // 5.0 percentage points

    /**
     * [fixed] is a commitment (LLD 23 §5.11): paid, due, or over plan (Breached) when the amount paid is above its limit. An EMI
     * paid on day 1 is Paid, not 100% "over pace".
     */
    fun figures(
        limit: Money,
        carriedIn: Money,
        spent: Money,
        pace: Percent,
        fixed: Boolean = false,
        dueAmount: Money? = null,
    ): LimitFigures {
        val effective = limit + carriedIn
        val remaining = effective - spent
        if (effective.minor <= 0L) {
            return LimitFigures(effective, spent, remaining, null, BudgetStatus.NoLimit)
        }
        val spentPct = Percent.ratio(spent.minor.coerceAtLeast(0), effective.minor)
        val status =
            when {
                remaining.isNegative -> BudgetStatus.Breached
                fixed && dueAmount != null -> paidAgainst(dueAmount, spent)
                fixed -> if (spent.minor > 0L) BudgetStatus.Paid else BudgetStatus.Due
                spentPct - pace > SLACK -> BudgetStatus.OverPace
                pace - spentPct > SLACK -> BudgetStatus.UnderPace
                else -> BudgetStatus.OnPace
            }
        return LimitFigures(effective, spent, remaining, spentPct, status)
    }

    /** P18, Q5: a row with a due amount (the EMIs due in the period) is Paid once that much is spent, Part paid before, Due at nothing. */
    private fun paidAgainst(
        due: Money,
        spent: Money,
    ) = when {
        spent >= due -> BudgetStatus.Paid
        spent.minor > 0L -> BudgetStatus.PartPaid
        else -> BudgetStatus.Due
    }
}
