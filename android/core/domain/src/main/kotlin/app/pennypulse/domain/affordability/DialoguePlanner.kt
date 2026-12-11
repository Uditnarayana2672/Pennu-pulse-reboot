package app.pennypulse.domain.affordability

/**
 * N12 and N22: the dialogue as a state machine in pure code. [next] looks at the request, the state and what was already asked and
 * returns the next ask, the cut picker, the wishlist, or "report". The engine re-runs after every answer, so nothing here remembers a
 * decision: only the [DialogueSession] carries what was asked. Deterministic (AF-C4); in SILENT mode it never asks (§7.6).
 */
class DialoguePlanner(private val rules: AffordRules = AffordRules(), private val engine: AffordEngine = AffordEngine(rules)) {
    private val voi = VoiTester(rules, engine)
    private val checks = ConsistencyChecks(rules)

    /** A1 (AF-E01, AF-E03): the amount, before there is a request at all. */
    fun amountAsk(foreign: Boolean): AskSpec =
        AskSpec(AskId.A1, AskKind.SINGLE, if (foreign) AskReason.FOREIGN_CURRENCY else AskReason.AMOUNT_MISSING, listOf(FactId.AMOUNT), required = true)

    fun next(
        request: AffordRequest,
        state: FinancialState,
        session: DialogueSession = DialogueSession(),
    ): DialogueStep {
        val results = voi.test(request, state, MissingFacts.of(request, state).filter { it.fact !in session.askedFacts })
        val skipped = results.filterIsInstance<VoiResult.Skipped>().map { it.assumption }
        val wanted = results.filterIsInstance<VoiResult.Ask>().sortedWith(compareByDescending<VoiResult.Ask> { it.required }.thenByDescending { it.impact })

        fun unasked() = skipped + wanted.map { Assumption(AssumptionCode.NOT_ASKED, it.fact.name) }

        if (request.mode == Mode.SILENT) return DialogueStep.Report(ReportWhy.SILENT, unasked())
        val full = rules.maxAsks <= session.asksUsed
        fun ask(spec: AskSpec): DialogueStep =
            if (full) DialogueStep.Report(ReportWhy.ASKS_EXHAUSTED, unasked()) else DialogueStep.Ask(spec)

        // 1. Required facts and the facts card (state), then the card due day and the repeating payment.
        factsCard(wanted, session)?.let { return ask(it) }
        single(wanted, FactId.CARD_DUE, AskId.A7, AskReason.CARD_DUE, session)?.let { return ask(it) }
        single(wanted, FactId.IS_EMI, AskId.A6, AskReason.REPEATING_PAYMENT, session)?.let { return ask(it) }

        // 2. An offer that does not fit its own numbers is asked about before the engine uses it (§7.5, AF-E86).
        inconsistent(request, state, session)?.let { return ask(it) }

        val decision = engine.evaluate(request, state, session.cuts.orEmpty())
        val full0 = decision.options.firstOrNull { it.method == Method.FULL_NOW || it.method == Method.CUTS }
        val fullSafe = full0?.safe == true && full0.meetsDeadline

        // 3. Method, then the offer or the partial payment, then need and cuts.
        method(request, decision, fullSafe, session)?.let { return ask(it) }
        offer(request, decision, fullSafe, wanted, session)?.let { return ask(it) }
        partial(request, decision, session)?.let { return ask(it) }
        return need(request, state, decision, session, ::ask) { DialogueStep.Report(it, unasked()) }
    }

    /** A2: every state fact that is required or that the value-of-information test says can change the answer, as one confirm-facts card. */
    private fun factsCard(
        wanted: List<VoiResult.Ask>,
        session: DialogueSession,
    ): AskSpec? {
        if (AskId.A2 in session.asked) return null
        val rows = wanted.filter { it.fact in CARD_FACTS }
        if (rows.isEmpty()) return null
        return AskSpec(AskId.A2, AskKind.CONFIRM_FACTS, AskReason.FACTS_CHECK, rows.map { it.fact }, required = rows.any { it.required })
    }

    private fun single(
        wanted: List<VoiResult.Ask>,
        fact: FactId,
        id: AskId,
        reason: AskReason,
        session: DialogueSession,
    ): AskSpec? = if (id in session.asked ||
        wanted.none { it.fact == fact }
    ) {
        null
    } else {
        AskSpec(id, AskKind.SINGLE, reason, listOf(fact), listOf(YES, NO, NOT_SURE))
    }

    private fun inconsistent(
        request: AffordRequest,
        state: FinancialState,
        session: DialogueSession,
    ): AskSpec? {
        if (FactId.EMI_MONTHLY_OR_RATE in session.askedFacts || AskId.A11 in session.asked && session.offerAnswer == OfferAnswer.HAS_OFFER) return null
        val problems = request.offers.filter { it.id != LoanTerms.ID }.flatMap { checks.offer(it, request.amount, state.today) }
        // "Not truly no-cost" is a warning on the answer (G6), not a question.
        val blocking = problems.filter { it !is Inconsistency.NotTrulyNoCost && it !is Inconsistency.SalaryDayClamped }
        if (blocking.isEmpty()) return null
        return AskSpec(AskId.A11, AskKind.FORM, AskReason.OFFER_INCONSISTENT, listOf(FactId.EMI_MONTHLY_OR_RATE), inconsistencies = blocking)
    }

    /** N23 / A8: full payment is not safe, two or more other ways are feasible and nobody said which are acceptable. */
    private fun method(
        request: AffordRequest,
        decision: Decision,
        fullSafe: Boolean,
        session: DialogueSession,
    ): AskSpec? {
        if (request.methodsAccepted != null || fullSafe || AskId.A8 in session.asked) return null
        val feasible = feasibleMethods(request, decision)
        if (feasible.size < 2) return null
        val ids = feasible.map { METHOD_IDS.getValue(it) } + ANY
        return AskSpec(AskId.A8, AskKind.MULTI, AskReason.METHOD_UNKNOWN, listOf(FactId.METHOD), ids)
    }

    /** The ways other than paying in full now that work: waiting, a part payment, an EMI (an offer that passes, or room for one). */
    private fun feasibleMethods(
        request: AffordRequest,
        decision: Decision,
    ): List<Method> {
        val byMethod = decision.options.filter { it.safe && it.eligibleIgnoringMethod() }.map { it.method }.toSet()
        val emi = Method.EMI_OFFER in byMethod || request.offers.isEmpty() && decision.emiEnvelope?.rows?.any { it.monthlyMax > 0L } == true
        return listOfNotNull(
            Method.WAIT_FULL.takeIf { it in byMethod },
            Method.PARTIAL.takeIf { it in byMethod },
            Method.EMI_OFFER.takeIf { emi },
        )
    }

    private fun PlanOption.eligibleIgnoringMethod() = failReasons.none { it !is FailReason.MethodNotAccepted && it !is FailReason.MissesDeadline }

    /** N25 / A10 and A11: EMI is preferred or the only way, and the offer is missing or incomplete. */
    private fun offer(
        request: AffordRequest,
        decision: Decision,
        fullSafe: Boolean,
        wanted: List<VoiResult.Ask>,
        session: DialogueSession,
    ): AskSpec? {
        val accepted = request.methodsAccepted
        val emiAccepted = accepted?.contains(Method.EMI_OFFER) ?: false
        val emiOnly = accepted == setOf(Method.EMI_OFFER)
        val onlyWayIsEmi = accepted == null && !fullSafe && feasibleMethods(request, decision) == listOf(Method.EMI_OFFER)
        val userOffers = request.offers.filter { it.id != LoanTerms.ID }
        if (userOffers.isEmpty() && request.loan == null) {
            val wantsEmi = emiAccepted && (emiOnly || !fullSafe) || onlyWayIsEmi
            return if (wantsEmi && session.offerAnswer == OfferAnswer.UNASKED && AskId.A10 !in session.asked) {
                AskSpec(AskId.A10, AskKind.SINGLE, AskReason.OFFER_EXISTS, listOf(FactId.EMI_EXISTS), listOf(YES_ENTER, SEEN_NO_NUMBERS, NO))
            } else if (wantsEmi && session.offerAnswer == OfferAnswer.HAS_OFFER && AskId.A11 !in session.asked) {
                AskSpec(AskId.A11, AskKind.FORM, AskReason.OFFER_FACTS, listOf(FactId.EMI_MONTHS, FactId.EMI_MONTHLY_OR_RATE), required = true)
            } else {
                null
            }
        }
        val rows = wanted.filter { it.fact in OFFER_FACTS || it.fact == FactId.LOAN_START }
        if (rows.isEmpty() || AskId.A11 in session.asked) return null
        val reason = if (rows.any { it.fact == FactId.LOAN_START }) AskReason.LOAN_START else AskReason.OFFER_FACTS
        return AskSpec(AskId.A11, AskKind.FORM, reason, rows.map { it.fact }, required = rows.any { it.required })
    }

    /** N24 / A9: PARTIAL is the best way and the seller's permission is not known; then by when the rest is due. */
    private fun partial(
        request: AffordRequest,
        decision: Decision,
        session: DialogueSession,
    ): AskSpec? {
        if (decision.chosen?.method != Method.PARTIAL || request.type !in OptionGenerator.PARTIAL_TYPES) return null
        return when {
            request.partialAllowed == Tri.UNKNOWN && AskId.A9 !in session.asked ->
                AskSpec(AskId.A9, AskKind.SINGLE, AskReason.PARTIAL_ALLOWED, listOf(FactId.PARTIAL_ALLOWED), listOf(YES, NO, NOT_SURE))
            request.partialAllowed == Tri.YES && FactId.PARTIAL_BY !in session.askedFacts ->
                AskSpec(AskId.A9, AskKind.SINGLE, AskReason.PARTIAL_DATE, listOf(FactId.PARTIAL_BY))
            else -> null
        }
    }

    /** N26: nothing fits safely. Is it needed now? Then, open to cuts? */
    private fun need(
        request: AffordRequest,
        state: FinancialState,
        decision: Decision,
        session: DialogueSession,
        ask: (AskSpec) -> DialogueStep,
        report: (ReportWhy) -> DialogueStep,
    ): DialogueStep {
        if (decision.status != Status.NOT_AFFORDABLE) return report(if (session.cuts != null) ReportWhy.CUTS_APPLIED else ReportWhy.SAFE)
        if (decision.alternative != null && request.methodsAccepted != null) return report(ReportWhy.NOTHING_LEFT_TO_ASK)
        // N25 step 5: with no offer and EMI on the table, the envelope ("up to ₹4,100 a month works") is the answer, not a reason to ask more.
        val envelope = decision.emiEnvelope
        if (request.offers.isEmpty() && envelope != null && envelope.rows.any { it.monthlyMax > 0L }) return report(ReportWhy.NOTHING_LEFT_TO_ASK)
        if (session.cuts != null) return report(ReportWhy.CUTS_APPLIED)
        return when {
            session.neededNow == Tri.UNKNOWN && AskId.A13 !in session.asked ->
                ask(AskSpec(AskId.A13, AskKind.SINGLE, AskReason.NEEDED_NOW, listOf(FactId.NEEDED_NOW), listOf(YES_NEEDED, CAN_WAIT)))
            session.neededNow == Tri.NO -> DialogueStep.Wishlist(decision.earliestFullDate)
            session.neededNow == Tri.UNKNOWN -> report(ReportWhy.NOTHING_LEFT_TO_ASK)
            session.cutsOpen == Tri.UNKNOWN && AskId.A14 !in session.asked ->
                ask(AskSpec(AskId.A14, AskKind.SINGLE, AskReason.CUTS_OPEN, listOf(FactId.CUTS_OPEN), listOf(YES, NO)))
            session.cutsOpen == Tri.YES -> DialogueStep.CutPicker(engine.suggestCuts(request, state))
            else -> report(ReportWhy.CUTS_DECLINED)
        }
    }

    companion object {
        const val YES = "yes"
        const val NO = "no"
        const val NOT_SURE = "not_sure"
        const val YES_ENTER = "yes_enter"
        const val SEEN_NO_NUMBERS = "seen_no_numbers"
        const val YES_NEEDED = "needed"
        const val CAN_WAIT = "can_wait"
        const val ANY = "any"

        private val CARD_FACTS = setOf(FactId.BALANCE, FactId.INCOME, FactId.SALARY_DAY, FactId.FIXED_COSTS, FactId.COMMITMENTS, FactId.NEW_COMMITMENT)
        private val OFFER_FACTS = setOf(FactId.EMI_MONTHLY_OR_RATE, FactId.EMI_TYPE, FactId.EMI_PAID_BY, FactId.EMI_FEE, FactId.EMI_FIRST_DATE)
        private val METHOD_IDS = mapOf(Method.WAIT_FULL to "wait", Method.PARTIAL to "partial", Method.EMI_OFFER to "emi")
    }
}
