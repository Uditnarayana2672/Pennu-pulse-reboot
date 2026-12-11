package app.pennypulse.domain.affordability

/** A fact the engine would like to know, with how the value-of-information test varies it ([voi] null = it cannot be varied, so it is asked). */
data class VoiCandidate(val fact: FactId, val voi: Voi?, val required: Boolean = false)

sealed interface VoiResult {
    val fact: FactId

    /** The answer cannot change the result: the safer value is used and the report lists it (§7.3). */
    data class Skipped(override val fact: FactId, val assumption: Assumption) : VoiResult

    /** The answer can change the result; [impact] is how many of the compared fields differ (0 for a fact that cannot be varied). */
    data class Ask(override val fact: FactId, val impact: Int, val required: Boolean) : VoiResult
}

/** What the value-of-information test compares between two runs (§7.3): status, method, the plan's dates and amounts, guardrail pass/fail. */
internal data class DecisionSignature(
    val status: Status,
    val method: Method?,
    val payments: List<Payment>,
    /** The chosen option's guardrail results (what the answer is about); empty when nothing is chosen. */
    val guardrails: Set<String>,
) {
    /** How many of the four compared fields differ. */
    fun differences(other: DecisionSignature): Int =
        listOf(status != other.status, method != other.method, payments != other.payments, guardrails != other.guardrails).count { it }

    companion object {
        fun of(d: Decision): DecisionSignature =
            DecisionSignature(
                status = d.status,
                method = d.chosen?.method,
                payments = d.chosen?.payments.orEmpty(),
                guardrails = d.chosen?.let { o ->
                    o.failReasons.map { r -> r::class.simpleName.orEmpty() }.toSet() +
                        o.warnings.map { w -> w::class.simpleName.orEmpty() }
                }.orEmpty(),
            )
    }
}

/**
 * §7.3: before asking for a fact that is not required, run the engine once with the optimistic and once with the pessimistic end of its
 * plausible range. If status, method, plan and guardrail results all match, the fact cannot matter: it is not asked and the safer value
 * is listed as an assumption. This is what keeps asks rare: a ₹825 fee never changes a ₹45,000 verdict for a user with plenty of money,
 * and for a user on the edge it does.
 */
class VoiTester(private val rules: AffordRules, private val engine: AffordEngine = AffordEngine(rules)) {
    /** Required facts and facts that cannot be varied come back as asks; the rest as asks or skips by the test. In schema order. */
    fun test(
        request: AffordRequest,
        state: FinancialState,
        candidates: List<VoiCandidate>,
    ): List<VoiResult> =
        candidates.map { c ->
            val voi = c.voi
            when {
                c.required -> VoiResult.Ask(c.fact, 0, required = true)
                voi == null -> VoiResult.Ask(c.fact, 0, required = false)
                else -> compare(request, state, c.fact, voi)
            }
        }

    private fun compare(
        request: AffordRequest,
        state: FinancialState,
        fact: FactId,
        voi: Voi,
    ): VoiResult {
        val (rBest, sBest) = vary(request, state, voi, optimistic = true)
        val (rWorst, sWorst) = vary(request, state, voi, optimistic = false)
        val best = DecisionSignature.of(engine.evaluate(rBest, sBest))
        val worst = DecisionSignature.of(engine.evaluate(rWorst, sWorst))
        val diff = best.differences(worst)
        return if (diff == 0) VoiResult.Skipped(fact, Assumption(AssumptionCode.VOI_SKIPPED, fact.name)) else VoiResult.Ask(fact, diff, required = false)
    }

    /** The request and state at the optimistic or the pessimistic end of the fact's range (§7.2 "VOI range"). */
    internal fun vary(
        request: AffordRequest,
        state: FinancialState,
        voi: Voi,
        optimistic: Boolean,
    ): Pair<AffordRequest, FinancialState> {
        val sign = if (optimistic) 1 else -1
        return when (voi) {
            Voi.BALANCE ->
                request to
                    if (optimistic) state else state.copy(opening = state.opening - EmiMath.share(state.opening.coerceAtLeast(0L), rules.voiBalanceDownBps))
            Voi.INCOME_AMOUNT ->
                request to state.copy(income = state.income.map { it.copy(amount = it.amount + sign * EmiMath.share(it.amount, rules.voiIncomeBps)) })
            Voi.INCOME_DAY ->
                request to state.copy(income = state.income.map { it.copy(date = maxOf(state.today, it.date.plusDays(-sign * rules.voiIncomeDays.toLong()))) })
            Voi.FIXED_COSTS -> request to if (optimistic) state else state.copy(commitments = state.commitments.map { scaled(it, rules.voiFixedCostsUpBps) })
            Voi.EMI_FEE -> offers(request) { if (it.feeMinor == null) it.copy(feeMinor = if (optimistic) 0L else rules.emiDefaultFeeMinor) else it } to state
            Voi.EMI_FIRST_DATE ->
                offers(request) {
                    if (it.firstEmiOn != null) {
                        it
                    } else {
                        it.copy(firstEmiOn = state.today.plusMonths(1).plusDays(if (optimistic) rules.voiFirstEmiDays.toLong() else 0L))
                    }
                } to state
            Voi.EMI_TYPE ->
                offers(request) {
                    when {
                        it.type != OfferType.UNKNOWN -> it
                        optimistic -> it.copy(type = OfferType.NO_COST)
                        it.rateBps == null && it.monthlyMinor == null -> it.copy(type = OfferType.WITH_INTEREST, rateBps = rules.assumedCardRateBps)
                        else -> it.copy(type = OfferType.WITH_INTEREST)
                    }
                } to state
            Voi.EMI_PAID_BY ->
                offers(request) { if (it.paidBy == PaidBy.UNKNOWN) it.copy(paidBy = if (optimistic) PaidBy.FINANCE_COMPANY else PaidBy.CREDIT_CARD) else it } to
                    state
        }
    }

    private fun offers(
        request: AffordRequest,
        change: (EmiOffer) -> EmiOffer,
    ) = request.copy(offers = request.offers.map(change))

    private fun scaled(
        c: Commitment,
        bps: Int,
    ): Commitment =
        when (c) {
            is Commitment.Dated -> c.copy(amount = c.amount + EmiMath.share(c.amount, bps))
            is Commitment.Undated -> c.copy(amount = c.amount + EmiMath.share(c.amount, bps))
        }
}

/** The facts still missing for a request, in schema priority order (§7.2, N12). */
object MissingFacts {
    fun of(
        request: AffordRequest,
        state: FinancialState,
    ): List<VoiCandidate> {
        val fromState = state.needs.map { need ->
            when (need.kind) {
                NeedKind.ASK_INCOME -> VoiCandidate(FactId.INCOME, null, required = true)
                NeedKind.CONFIRM_BALANCE -> VoiCandidate(FactId.BALANCE, Voi.BALANCE)
                NeedKind.ASK_FIXED_COSTS -> VoiCandidate(FactId.FIXED_COSTS, null, required = true)
                NeedKind.CONFIRM_SALARY_AMOUNT -> VoiCandidate(FactId.INCOME, Voi.INCOME_AMOUNT)
                NeedKind.CONFIRM_SALARY_DAY -> VoiCandidate(FactId.SALARY_DAY, Voi.INCOME_DAY)
                NeedKind.CONFIRM_COMMITMENTS -> VoiCandidate(FactId.COMMITMENTS, Voi.FIXED_COSTS)
                NeedKind.ASK_UNTRACKED -> VoiCandidate(FactId.NEW_COMMITMENT, null)
                NeedKind.ASK_CARD_DUE -> VoiCandidate(FactId.CARD_DUE, null)
                NeedKind.ASK_IS_EMI -> VoiCandidate(FactId.IS_EMI, null)
            }
        }
        return fromState + offerFacts(request) + loanFacts(request)
    }

    private fun offerFacts(request: AffordRequest): List<VoiCandidate> {
        val offers = request.offers.filter { it.id != LoanTerms.ID }
        val facts = mutableListOf<VoiCandidate>()
        if (offers.any { it.monthlyMinor == null && it.rateBps == null && it.type != OfferType.NO_COST }) {
            facts +=
                VoiCandidate(FactId.EMI_MONTHLY_OR_RATE, null, required = true)
        }
        if (offers.any { it.type == OfferType.UNKNOWN }) facts += VoiCandidate(FactId.EMI_TYPE, Voi.EMI_TYPE)
        if (offers.any { it.paidBy == PaidBy.UNKNOWN }) facts += VoiCandidate(FactId.EMI_PAID_BY, Voi.EMI_PAID_BY)
        if (offers.any { it.feeMinor == null }) facts += VoiCandidate(FactId.EMI_FEE, Voi.EMI_FEE)
        if (offers.any { it.firstEmiOn == null }) facts += VoiCandidate(FactId.EMI_FIRST_DATE, Voi.EMI_FIRST_DATE)
        return facts
    }

    /** AF-E88: an education loan's repayment start (the study break) is asked; for other loans the next month is the safer default. */
    private fun loanFacts(request: AffordRequest): List<VoiCandidate> {
        val loan = request.loan ?: return emptyList()
        val education = request.type == RequestType.EDUCATION || request.itemKind == ItemKind.EDUCATION
        return if (loan.startsOn == null && education) listOf(VoiCandidate(FactId.LOAN_START, null, required = true)) else emptyList()
    }
}
