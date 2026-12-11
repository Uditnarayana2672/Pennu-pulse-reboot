package app.pennypulse.domain.affordability

/** How much is at stake: sets the guardrail limits (N19). */
internal enum class Stakes { WANTS, NEEDS, EMERGENCY }

/**
 * N19, the EMI guardrails G1..G7 (values from [AffordRules], AF-C7). G1 (the schedule test) is applied when the option is built; the rest
 * are applied here. An EMI option is eligible only when none fails. G4 and G6 can also leave a warning that does not fail it.
 */
internal class Guardrails(private val rules: AffordRules, private val costing: EmiCosting) {
    fun apply(
        e: Evaluation,
        options: List<PlanOption>,
    ): List<PlanOption> = options.map { if (it.method == Method.EMI_OFFER) emi(e, it, options) else it }

    /** G5 tenure against the item's useful life. Education follows the loan's own schedule; an emergency has no cap. */
    private fun tenureFail(
        e: Evaluation,
        offer: EmiOffer,
        stakes: Stakes,
    ): List<FailReason> {
        val max = rules.tenureMonths[e.request.itemKind]
        val capped = stakes != Stakes.EMERGENCY && e.request.itemKind != ItemKind.EDUCATION && max != null
        return if (capped && offer.months > max!!) listOf(FailReason.TenureTooLong(offer.months, max)) else emptyList()
    }

    private fun rateCheck(
        rate: Int?,
        stakes: Stakes,
        reasons: MutableList<FailReason>,
        warnings: MutableList<Warning>,
    ) {
        val shown = rate ?: MAX_BPS
        when {
            rate == null || rate > rules.rateRejectBps ->
                if (stakes == Stakes.EMERGENCY) warnings += Warning.RateHigh(shown) else reasons += FailReason.RateTooHigh(shown, rules.rateRejectBps)
            rate > rules.rateWarnBps -> warnings += Warning.RateHigh(rate)
        }
    }

    private fun emi(
        e: Evaluation,
        option: PlanOption,
        all: List<PlanOption>,
    ): PlanOption {
        val offer = e.request.offers.first { it.id == option.offerId }
        val cost = costing.cost(offer, e.request.amount, e.today)
        val stakes = stakes(e.request)
        val reasons = option.failReasons.toMutableList()
        val warnings = option.warnings.toMutableList()
        val price = e.request.amount

        // G2 debt load: all existing EMIs plus this one, over take-home.
        val limit = when (stakes) {
            Stakes.WANTS -> rules.debtLoadWantsBps
            Stakes.NEEDS -> rules.debtLoadNeedsBps
            Stakes.EMERGENCY -> rules.debtLoadEmergencyBps
        }
        val thisEmi = cost.instalments.maxOfOrNull { it.amount } ?: 0L
        val monthlyDebt = e.state.monthlyDebt + thisEmi
        val takeHome = e.state.monthlyTakeHome
        // Compared by cross-multiplying, so a load one minor unit over the limit is over (no rounding to basis points first).
        if (takeHome <= 0L || monthlyDebt * 10_000L > limit.toLong() * takeHome) {
            val load = if (takeHome <= 0L) MAX_BPS else (-Math.floorDiv(-(monthlyDebt * 10_000L), takeHome)).coerceAtMost(MAX_BPS.toLong()).toInt()
            reasons += FailReason.DebtLoadHigh(load, limit)
        }

        // G3 real extra cost (guard view: stated facts only, Q0 b). Emergency: shown, no cap.
        // A long loan's interest is its purpose, not an offer to compare with the price: G3 is for store, card and finance-company EMIs.
        if (stakes != Stakes.EMERGENCY && e.request.loan == null) {
            val capBps = if (stakes == Stakes.WANTS) rules.emiCostWantsBps else rules.emiCostNeedsBps
            if (cost.extraGuard * 10_000L > capBps.toLong() * price) reasons += FailReason.EmiTooCostly(cost.extraGuard, price * capBps / 10_000L)
        }

        // G4 effective yearly rate: reject above the cap, warn above the warning line. Emergency: warn only.
        if (cost.financed > 0L) rateCheck(cost.effectiveRateBps, stakes, reasons, warnings)

        reasons += tenureFail(e, offer, stakes)

        // G6 "no-cost" honesty: the real total above the price is said out loud.
        val labelledNoCost = offer.type == OfferType.NO_COST || cost.monthly * offer.months + offer.downPaymentMinor <= price
        if (labelledNoCost && cost.extraShown > 0L) warnings += Warning.NotTrulyNoCost(cost.extraShown)

        // G7 waiting is cheaper: rejects the EMI only if the user also accepts paying in full; otherwise a note.
        val cheaperFull = all.filter {
            it.method == Method.FULL_NOW || it.method == Method.WAIT_FULL
        }.filter { it.safe && it.meetsDeadline }.minByOrNull { it.totalPaid }
        if (cheaperFull != null && cheaperFull.totalPaid < option.totalPaid) {
            val saves = option.totalPaid - cheaperFull.totalPaid
            val on = cheaperFull.firstPaymentDate ?: e.today
            if (acceptsFull(e.request) &&
                stakes != Stakes.EMERGENCY
            ) {
                reasons += FailReason.WaitingIsCheaper(saves, on)
            } else {
                warnings += Warning.WaitingWouldSave(saves, on)
            }
        }
        return option.copy(failReasons = reasons.distinct(), warnings = warnings.distinct())
    }

    private fun acceptsFull(request: AffordRequest): Boolean {
        val accepted = request.methodsAccepted ?: return true
        return Method.FULL_NOW in accepted || Method.WAIT_FULL in accepted
    }

    fun stakes(request: AffordRequest): Stakes =
        when {
            request.type == RequestType.EMERGENCY -> Stakes.EMERGENCY
            request.bucket == app.pennypulse.domain.model.Bucket.NEEDS -> Stakes.NEEDS
            else -> Stakes.WANTS
        }

    private companion object {
        const val MAX_BPS = 99_999
    }
}
