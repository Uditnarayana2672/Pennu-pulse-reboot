package app.pennypulse.domain.affordability

import java.time.LocalDate

/** The answer to a bundle: the items together, and each alone (N18: "Both: affordable with a plan · Phone alone: now · Trip alone: after 1 Feb"). */
data class BundleDecision(val combined: Decision, val each: List<Decision>)

/**
 * The affordability engine (LLD 24 §6 N15–N21, N28): a request and a rebuilt [FinancialState] in, a [Decision] out. Pure and deterministic
 * (AF-C4): the same input gives the same decision. It never asks anything; what it cannot be sure of comes back as assumptions and needs.
 */
class AffordEngine(private val rules: AffordRules = AffordRules()) {
    private val costing = EmiCosting(rules)
    private val generator = OptionGenerator(rules, costing)
    private val guardrails = Guardrails(rules, costing)
    private val projector = CashProjector(rules)
    private val optimiser = CutOptimiser(rules)

    fun evaluate(
        request: AffordRequest,
        state: FinancialState,
        cuts: List<SpendingChange> = emptyList(),
    ): Decision {
        val withLoan = request.loan?.let {
            request.copy(offers = request.offers.filter { o -> o.id != LoanTerms.ID } + it.toOffer(request.amount, state.today))
        }
        val req = withLoan ?: request
        if (cuts.isEmpty()) return run(req, state, emptyList(), true)
        val target = req.deadline?.let { maxOf(it, state.today) } ?: state.today
        return run(req, optimiser.apply(state, cuts, target), cuts, optimiser.allowed(state, cuts))
    }

    /** Suggested cuts for a request (N27); the caller re-runs [evaluate] with them. */
    fun suggestCuts(
        request: AffordRequest,
        state: FinancialState,
    ): CutOutcome = optimiser.suggest(request, state)

    fun cutOutcome(
        request: AffordRequest,
        state: FinancialState,
        changes: List<SpendingChange>,
    ): CutOutcome = optimiser.outcome(request, state, changes)

    private fun run(
        request: AffordRequest,
        state: FinancialState,
        cuts: List<SpendingChange>,
        cutsAllowed: Boolean,
    ): Decision {
        val projection = projector.project(state, null)
        val solver = HeadroomSolver(projection, rules)
        val e = Evaluation(request, state, rules, projection, solver)

        val built = guardrails.apply(e, generator.generate(e))
        val tier = Tiers.of(request, state, rules)
        val stress = StressTester(e)
        val tested = built.map { o ->
            val needsStress = o.safe && o.eligible && (tier == Tier.T2 || o.lowestPoint.headroom < state.cushion.amount / 10L)
            val tested = if (needsStress) o.copy(stress = stress.test(o)) else o
            if (tested.safe && tested.offerId == LoanTerms.ID) floatingStress(e, tested) else tested
        }
        return assemble(
            e,
            if (cuts.isEmpty()) {
                tested
            } else {
                tested.filterNot {
                    it.method == Method.WAIT_FULL && it.firstPaymentDate == e.today
                }.map { labelCut(it, cuts, cutsAllowed) }
            },
        )
    }

    /** With cuts in place, paying in full is the CUTS option; every option carries the changes, and a change N19 does not allow fails them all. */
    private fun labelCut(
        o: PlanOption,
        cuts: List<SpendingChange>,
        allowed: Boolean,
    ): PlanOption =
        o.copy(
            method = if (o.method == Method.FULL_NOW) Method.CUTS else o.method,
            cuts = cuts,
            failReasons = if (allowed) o.failReasons else o.failReasons + FailReason.CutNotAllowed,
        )

    /** AF-E89: a floating-rate loan is also run with the rate up; if that takes the plan under the cushion it is tight. */
    internal fun floatingStress(
        e: Evaluation,
        option: PlanOption,
    ): PlanOption {
        val loan = e.request.loan?.takeIf { it.floating } ?: return option
        val offer = loan.toOffer(e.request.amount, e.today, rules.loanFloatingStressBps)
        val stressed = generator.build(e, Method.EMI_OFFER, costing.cost(offer, e.request.amount, e.today).payments(e.today), meetsDeadline = true)
        if (stressed.safe) return option
        val result = StressResult(false, stressed.lowestPoint.date, (-stressed.lowestPoint.headroom).coerceAtLeast(0L), StressScenario.RATE_UP)
        return option.copy(stress = if (option.stress?.passed == false) option.stress else result)
    }

    /** A bundle is evaluated together (amounts added, the earliest deadline) and each item alone. */
    fun evaluateBundle(
        items: List<AffordRequest>,
        state: FinancialState,
    ): BundleDecision {
        require(items.size >= 2) { "afford_bundle_size" }
        val first = items.first()
        val combined = first.copy(
            amount = items.sumOf { it.amount },
            itemWords = null,
            deadline = items.mapNotNull { it.deadline }.minOrNull(),
            priceLater = null,
            offers = emptyList(),
            partialAllowed = if (items.all { it.partialAllowed == Tri.YES }) {
                Tri.YES
            } else if (items.any { it.partialAllowed == Tri.NO }) {
                Tri.NO
            } else {
                Tri.UNKNOWN
            },
            methodsAccepted = items.map { it.methodsAccepted }.reduce { a, b ->
                if (a == null) {
                    b
                } else if (b == null) {
                    a
                } else {
                    a intersect b
                }
            },
        )
        return BundleDecision(evaluate(combined, state), items.map { evaluate(it, state) })
    }

    private fun assemble(
        e: Evaluation,
        options: List<PlanOption>,
    ): Decision {
        val request = e.request
        val ranked = Ranker.rank(options)
        val best = ranked.firstOrNull()
        val chosen = best?.takeIf { it.meetsDeadline }
        val missed = best?.takeIf { !it.meetsDeadline }

        // N28: computed without method preferences, and before any cuts.
        val safeToday = if (request.recurringEvery != null) 0L else e.solver.safeToday(request.amount)
        val earliest = if (request.recurringEvery !=
            null
        ) {
            options.firstOrNull { it.method == Method.WAIT_FULL }?.firstPaymentDate
        } else {
            e.solver.earliestFullDate(request.amount, e.cycle)
        }

        val emergency = guardrails.stakes(request) == Stakes.EMERGENCY
        val leastHarm = if (chosen == null &&
            emergency
        ) {
            options.filter {
                it.method != Method.EMI_ENVELOPE && it.method != Method.NOT_RECOMMENDED
            }.maxWithOrNull(compareBy({ it.meetsDeadline }, { it.lowestPoint.headroom }))
        } else {
            null
        }
        val picked = chosen ?: leastHarm
        val status =
            when {
                chosen == null -> Status.NOT_AFFORDABLE
                chosen.method == Method.FULL_NOW -> Status.AFFORDABLE_NOW
                chosen.method == Method.WAIT_FULL -> if (chosen.firstPaymentDate == e.today) Status.AFFORDABLE_NOW else Status.AFFORDABLE_LATER
                else -> Status.AFFORDABLE_WITH_PLAN
            }

        val alternative =
            if (chosen ==
                null
            ) {
                options.filter {
                    it.safe &&
                        it.method != Method.EMI_ENVELOPE &&
                        it.method != Method.NOT_RECOMMENDED &&
                        it.failReasons.all { r -> r is FailReason.MethodNotAccepted }
                }.sortedWith(Ranker.order).firstOrNull()
            } else {
                null
            }
        val notes = notes(options, chosen)
        val fallback = if (chosen == null && !emergency) listOf(notRecommended(e, options)) else emptyList()

        val assumptions = (e.state.assumptions + options.flatMap { o -> if (o === picked) o.assumptions else emptyList() }).distinct()
        return Decision(
            amountSafeToPay = safeToday,
            status = status,
            chosen = picked,
            options = options + fallback,
            earliestFullDate = earliest,
            confidence = Grade.from(assumptions),
            assumptions = assumptions,
            needs = e.state.needs,
            emiEnvelope = envelope(e),
            alternative = alternative,
            notes = notes,
            missedDeadline = missed,
        )
    }

    /** AF25 and the rejected-offer notes. */
    private fun notes(
        options: List<PlanOption>,
        chosen: PlanOption?,
    ): List<DecisionNote> {
        val notes = mutableListOf<DecisionNote>()
        val full = options.firstOrNull { it.method == Method.FULL_NOW }
        if (chosen?.method == Method.EMI_OFFER && full != null && full.safe) {
            notes += DecisionNote.FullPaymentAlsoSafe((chosen.totalPaid - full.totalPaid).coerceAtLeast(0L))
        }
        for (o in options.filter { it.method == Method.EMI_OFFER }) {
            val rule = o.failReasons.filter {
                it is FailReason.DebtLoadHigh ||
                    it is FailReason.EmiTooCostly ||
                    it is FailReason.RateTooHigh ||
                    it is FailReason.TenureTooLong ||
                    it is FailReason.WaitingIsCheaper
            }
            if (rule.isNotEmpty()) {
                notes += DecisionNote.OfferRejected(o.offerId.orEmpty(), rule, rule.filterIsInstance<FailReason.EmiTooCostly>().firstOrNull()?.ceilingMinor)
            }
        }
        return notes
    }

    private fun notRecommended(
        e: Evaluation,
        options: List<PlanOption>,
    ): PlanOption =
        PlanOption(
            method = Method.NOT_RECOMMENDED, payments = emptyList(), totalPaid = 0L, cuts = emptyList(),
            lowestPoint = e.solver.lowestPoint(), meetsDeadline = false, safe = false, stress = null,
            failReasons = options.firstOrNull()?.failReasons.orEmpty(),
        )

    /** N17 "EMI envelope": only without an offer, and only if EMI is not ruled out (AF-E84). */
    private fun envelope(e: Evaluation): EmiEnvelope? {
        val request = e.request
        val emiAccepted = request.methodsAccepted?.contains(Method.EMI_OFFER) ?: true
        if (request.offers.isNotEmpty() || !emiAccepted || request.recurringEvery != null) return null
        val first: LocalDate = e.today.plusMonths(1)
        val rows = rules.envelopeMonths.map { months ->
            EnvelopeRow(
                months = months,
                monthlyMax = e.solver.emiEnvelope(months, first),
                extraAtRates = rules.envelopeRatesBps.associateWith { EmiMath.interest(request.amount, it, months) },
            )
        }
        return EmiEnvelope(first, rows)
    }
}
