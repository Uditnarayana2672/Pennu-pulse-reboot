package app.pennypulse.domain.affordability

import java.time.LocalDate

/** Everything the option builders share for one evaluation. */
internal class Evaluation(
    val request: AffordRequest,
    val state: FinancialState,
    val rules: AffordRules,
    val projection: Projection,
    val solver: HeadroomSolver,
) {
    val today: LocalDate = state.today
    val cycle: Int = state.payCycleDays
    val deadline: LocalDate? = request.deadline?.let { maxOf(it, today) }
    val deadlineDay: Int? = deadline?.let { projection.dayOf(it) }

    fun accepts(method: Method): Boolean {
        val accepted = request.methodsAccepted ?: return true
        return when (method) {
            Method.FULL_NOW, Method.CARD_FLOAT, Method.USE_CUSHION -> Method.FULL_NOW in accepted
            Method.CUTS, Method.NOT_RECOMMENDED, Method.EMI_ENVELOPE -> true
            else -> method in accepted
        }
    }
}

/**
 * N18: every option is always built, whatever the user's payment preference (AF22). The preference acts later: eligibility (N19),
 * ranking (N21) and the questions (N22). Safety is the schedule test of N17, checked up to the plan's own horizon (N15).
 */
internal class OptionGenerator(private val rules: AffordRules, private val costing: EmiCosting) {
    fun generate(e: Evaluation): List<PlanOption> =
        if (e.request.recurringEvery != null) {
            recurring(e)
        } else {
            listOfNotNull(fullNow(e)) + listOfNotNull(waitFull(e), partial(e)) + emiOffers(e) + listOfNotNull(cardFloat(e), useCushion(e))
        }

    private fun fullNow(e: Evaluation): PlanOption = build(e, Method.FULL_NOW, listOf(Payment(e.today, e.request.amount)), meetsDeadline = true)

    private fun waitFull(e: Evaluation): PlanOption? {
        val amount = e.request.amount
        val now = e.solver.earliestFullDay(amount, e.cycle) ?: return null
        val price = if (now == 0) amount else e.request.priceLater?.takeIf { it >= amount } ?: amount
        val day = if (now == 0) 0 else e.solver.earliestFullDay(price, e.cycle) ?: return null
        val meets = e.deadlineDay == null || day <= e.deadlineDay
        return build(e, Method.WAIT_FULL, listOf(Payment(e.projection.days[day], price)), meetsDeadline = meets)
    }

    private fun partial(e: Evaluation): PlanOption? {
        val amount = e.request.amount
        val safeNow = e.solver.safeToday(amount)
        if (safeNow <= 0L || safeNow >= amount) return null
        val day = e.solver.earliestFullDay(amount, e.cycle) ?: return null
        val eligibleType = e.request.type in PARTIAL_TYPES
        val allowed =
            when (e.request.partialAllowed) {
                Tri.YES -> true
                Tri.NO -> false
                Tri.UNKNOWN -> eligibleType
            }
        val meets = e.deadlineDay == null || day <= e.deadlineDay
        val payments = listOf(Payment(e.today, safeNow), Payment(e.projection.days[day], amount - safeNow))
        return build(e, Method.PARTIAL, payments, meetsDeadline = meets, extraFail = if (allowed) emptyList() else listOf(FailReason.PartialNotAllowed))
            .copy(conditional = allowed && e.request.partialAllowed == Tri.UNKNOWN)
    }

    private fun emiOffers(e: Evaluation): List<PlanOption> =
        e.request.offers.map { offer ->
            val cost = costing.cost(offer, e.request.amount, e.today)
            build(e, Method.EMI_OFFER, cost.payments(e.today), meetsDeadline = true)
                .copy(
                    offerId = offer.id,
                    totalPaid = cost.totalGuard,
                    totalShown = cost.totalShown,
                    effectiveRateBps = cost.effectiveRateBps,
                    assumptions = cost.assumptions,
                    warnings = if (cost.rateMonthlyMismatch) listOf(Warning.RateMonthlyMismatch) else emptyList(),
                )
        }

    /** Pay by credit card now; the cash leaves in full on the card's payment day. Dormant until a card account exists (Q7). */
    private fun cardFloat(e: Evaluation): PlanOption? {
        val card = e.state.cards.firstOrNull { it.dueDay != null } ?: return null
        val due = nextDay(e.today, card.dueDay!!)
        val revolving = if (card.owed > 0L) listOf(FailReason.CardRevolving) else emptyList()
        return build(e, Method.CARD_FLOAT, listOf(Payment(due, e.request.amount)), meetsDeadline = true, extraFail = revolving)
    }

    /** NEEDS only (AF-E48): full payment with the cushion at zero, labelled clearly. An emergency already runs without a cushion. */
    private fun useCushion(e: Evaluation): PlanOption? {
        if (e.request.bucket != app.pennypulse.domain.model.Bucket.NEEDS || e.request.type == RequestType.EMERGENCY || e.state.cushion.amount <= 0L) return null
        val zero = CashProjector(rules).project(e.state, null, cushion = 0L)
        val inner = Evaluation(e.request, e.state, rules, zero, HeadroomSolver(zero, rules))
        return build(inner, Method.USE_CUSHION, listOf(Payment(e.today, e.request.amount)), meetsDeadline = true).copy(usesCushion = true)
    }

    /** AF-E09: a recurring request is only started now or started on the earliest date every instalment to the horizon fits. */
    private fun recurring(e: Evaluation): List<PlanOption> {
        fun schedule(
            start: LocalDate,
        ): List<Payment> = recurringDates(e.request.recurringEvery!!, start, e.projection.days.last()).map { Payment(it, e.request.amount) }
        val now = build(e, Method.FULL_NOW, schedule(e.today), meetsDeadline = true)
        val first = (0..(e.projection.lastDay - e.cycle).coerceAtLeast(0)).firstOrNull { day ->
            build(e, Method.WAIT_FULL, schedule(e.projection.days[day]), meetsDeadline = true).safe
        }
        val wait = first?.let { build(e, Method.WAIT_FULL, schedule(e.projection.days[it]), meetsDeadline = e.deadlineDay == null || it <= e.deadlineDay) }
        return listOfNotNull(now, wait)
    }

    /** N17 + N19 safety and the deadline for any list of payments. */
    fun build(
        e: Evaluation,
        method: Method,
        payments: List<Payment>,
        meetsDeadline: Boolean,
        extraFail: List<FailReason> = emptyList(),
    ): PlanOption {
        val p = e.projection
        val horizon = Horizon.endDay(rules, e.cycle, payments.maxOfOrNull { p.dayOf(it.date) }, e.deadlineDay).coerceAtMost(p.lastDay)
        val seen = payments.map { p.dayOf(it.date) to it.amount }.filter { it.first in 0..horizon }
        val safe = seen.isEmpty() || e.solver.isScheduleSafe(seen, horizon)
        val reasons = mutableListOf<FailReason>()
        if (!safe) worstDay(p, seen, horizon)?.let { reasons += it }
        if (!meetsDeadline) reasons += FailReason.MissesDeadline
        if (!e.accepts(method)) reasons += FailReason.MethodNotAccepted
        reasons += extraFail
        return PlanOption(
            method = method, payments = payments, totalPaid = payments.sumOf { it.amount }, cuts = emptyList(),
            lowestPoint = e.solver.lowestPoint(seen, horizon), meetsDeadline = meetsDeadline, safe = safe, stress = null, failReasons = reasons,
        )
    }

    /** The day a failing schedule is furthest under the cushion, from its first payment on. */
    private fun worstDay(
        p: Projection,
        payments: List<Pair<Int, Long>>,
        horizon: Int,
    ): FailReason.DropsBelowCushion? {
        val sorted = payments.sortedBy { it.first }
        val start = sorted.firstOrNull()?.first ?: return null
        var paid = 0L
        var next = 0
        var worst = Long.MAX_VALUE
        var worstDay = start
        for (d in start..horizon) {
            while (next < sorted.size && sorted[next].first <= d) paid += sorted[next++].second
            val h = p.headroom[d] - paid
            if (h < worst) {
                worst = h
                worstDay = d
            }
        }
        return if (worst < 0L) FailReason.DropsBelowCushion(p.days[worstDay], -worst) else null
    }

    companion object {
        /** Request types a seller usually lets the user pay in two parts (N2). Retail purchases are not among them. */
        val PARTIAL_TYPES = setOf(RequestType.TRAVEL, RequestType.EDUCATION, RequestType.FAMILY_TRANSFER, RequestType.DEBT_REPAYMENT, RequestType.HOUSING)

        fun recurringDates(
            cadence: Cadence,
            start: LocalDate,
            end: LocalDate,
        ): List<LocalDate> =
            generateSequence(0L) { it + 1 }.map {
                when (cadence) {
                    Cadence.WEEKLY -> start.plusWeeks(it)
                    Cadence.MONTHLY -> start.plusMonths(it)
                    Cadence.YEARLY -> start.plusYears(it)
                }
            }.takeWhile { !it.isAfter(end) }.toList()

        private fun nextDay(
            today: LocalDate,
            day: Int,
        ): LocalDate {
            val month = java.time.YearMonth.from(today)
            val this_ = month.atDay(day.coerceIn(1, month.lengthOfMonth()))
            if (!this_.isBefore(today)) return this_
            val next = month.plusMonths(1)
            return next.atDay(day.coerceIn(1, next.lengthOfMonth()))
        }
    }
}
