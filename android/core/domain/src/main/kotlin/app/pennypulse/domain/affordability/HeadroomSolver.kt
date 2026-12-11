package app.pennypulse.domain.affordability

import java.time.LocalDate

/** The lowest the headroom reaches under a plan, and when. A negative [headroom] means the plan dips under the cushion. */
data class LowestPoint(val day: Int, val date: LocalDate, val headroom: Long)

/**
 * N17: the exact answers, all from the suffix minimum `M` of one [Projection].
 *  - safe today: `clamp(M(0), 0, amount)` (a payment today lowers every later day by the same amount, so the binding day is the minimum);
 *  - one payment of A on day t is safe when `M(t) ≥ A`; the earliest full date is the first such day;
 *  - a schedule (t₁,a₁)…(tₖ,aₖ) is safe when `M(tⱼ) ≥ a₁+…+aⱼ` for every j;
 *  - the EMI envelope is `m*(n) = min over j of (M(tⱼ) − D) / j`, floored to ₹100.
 */
class HeadroomSolver(private val projection: Projection, private val rules: AffordRules = AffordRules()) {
    private val cache = HashMap<Int, LongArray>()

    fun m(horizon: Int = projection.lastDay): LongArray = cache.getOrPut(horizon) { projection.suffixMin(horizon) }

    fun safeToday(
        amount: Long,
        horizon: Int = projection.lastDay,
    ): Long = m(horizon)[0].coerceIn(0L, amount)

    /** Is one payment of [amount] on day [t] safe? */
    fun isPaymentSafe(
        t: Int,
        amount: Long,
        horizon: Int = projection.lastDay,
    ): Boolean = t in 0..horizon && m(horizon)[t] >= amount

    /**
     * The earliest day a full payment of [amount] is safe, looking no further than `horizon − cycleDays` so the following pay cycle is
     * still seen. Null when no such day exists.
     */
    fun earliestFullDay(
        amount: Long,
        cycleDays: Int,
        horizon: Int = projection.lastDay,
    ): Int? {
        val last = horizon - cycleDays
        if (last < 0) return null
        val m = m(horizon)
        return (0..last).firstOrNull { m[it] >= amount }
    }

    fun earliestFullDate(
        amount: Long,
        cycleDays: Int,
        horizon: Int = projection.lastDay,
    ): LocalDate? = earliestFullDay(amount, cycleDays, horizon)?.let { projection.days[it] }

    /** The schedule test; [payments] are (day, amount) pairs in any order, amounts positive. */
    fun isScheduleSafe(
        payments: List<Pair<Int, Long>>,
        horizon: Int = projection.lastDay,
    ): Boolean {
        val m = m(horizon)
        var cumulative = 0L
        for ((day, amount) in payments.sortedBy { it.first }) {
            if (day !in 0..horizon) return false
            cumulative += amount
            if (m[day] < cumulative) return false
        }
        return true
    }

    /** Lowest headroom after the payments, over days 0..[horizon]. The earliest day wins a tie. */
    fun lowestPoint(
        payments: List<Pair<Int, Long>> = emptyList(),
        horizon: Int = projection.lastDay,
    ): LowestPoint {
        val sorted = payments.sortedBy { it.first }
        var paid = 0L
        var next = 0
        var best = LowestPoint(0, projection.days[0], Long.MAX_VALUE)
        for (d in 0..horizon) {
            while (next < sorted.size && sorted[next].first <= d) paid += sorted[next++].second
            val h = projection.headroom[d] - paid
            if (h < best.headroom) best = LowestPoint(d, projection.days[d], h)
        }
        return best
    }

    /**
     * The largest monthly EMI of [months] instalments, the first on [firstEmiOn] and one a month after, with [downPayment] today, that
     * keeps the cushion; floored to ₹100 and never below zero. Instalments past the horizon are not checked.
     */
    fun emiEnvelope(
        months: Int,
        firstEmiOn: LocalDate,
        downPayment: Long = 0L,
        horizon: Int = projection.lastDay,
    ): Long {
        require(months > 0) { "afford_envelope_months" }
        val m = m(horizon)
        var best = Long.MAX_VALUE
        for (j in 1..months) {
            val day = projection.dayOf(firstEmiOn.plusMonths(j - 1L))
            if (day > horizon) break
            val t = day.coerceAtLeast(0)
            best = minOf(best, Math.floorDiv(m[t] - downPayment, j.toLong()))
        }
        if (best == Long.MAX_VALUE) return 0L
        return (best.coerceAtLeast(0L) / rules.envelopeRoundMinor) * rules.envelopeRoundMinor
    }

    /** [emiEnvelope] for every month count in the rules (3, 6, 9, 12, 18, 24). */
    fun emiEnvelopes(
        firstEmiOn: LocalDate,
        downPayment: Long = 0L,
        horizon: Int = projection.lastDay,
    ): Map<Int, Long> = rules.envelopeMonths.associateWith { emiEnvelope(it, firstEmiOn, downPayment, horizon) }
}
