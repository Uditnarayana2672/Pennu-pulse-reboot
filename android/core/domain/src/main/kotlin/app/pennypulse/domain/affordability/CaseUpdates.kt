package app.pennypulse.domain.affordability

import app.pennypulse.domain.period.PeriodPlanner
import java.time.LocalDate

/** A save the user is offered after the facts card (N14). Nothing is written until they say Yes and ActionExecutor runs it (AF-C8). */
sealed interface FactWrite {
    /** A new balance anchor for the accounts, never an overwrite (ADR-01). */
    data class Balance(val minor: Long) : FactWrite

    data class Income(val minor: Long) : FactWrite

    /** Through the existing salary-date rule (period stretch); 1..28 or [PeriodPlanner.LAST_DAY]. */
    data class SalaryDay(val day: Int) : FactWrite

    /** A new EMI or fixed cost: the Debt form, pre-filled with what was said. [minor] is null when only "yes, it repeats" was said. */
    data class Debt(val minor: Long?) : FactWrite

    data class CardDue(val day: Int) : FactWrite
}

/**
 * What the user told the facts card, applied to this check only ("No" on the Save card means use it once). [fixedExtra] is the part of
 * the fixed costs the engine had not counted; [newCommitment] is a monthly cost the user named under "anything new?".
 */
data class FactOverrides(
    val balance: Long? = null,
    val income: Long? = null,
    val salaryDay: Int? = null,
    val fixedExtra: Long? = null,
    val newCommitment: Long? = null,
) {
    val isEmpty: Boolean get() = this == FactOverrides()

    fun applyTo(facts: AffordFacts): AffordFacts {
        var f = facts
        balance?.let { target ->
            val total = f.accounts.filter { it.kind != AccountKind.CARD }.sumOf { it.balance }
            val delta = target - total
            var done = false
            f = f.copy(
                accounts = f.accounts.map {
                    if (!done && it.kind != AccountKind.CARD) {
                        done = true
                        it.copy(balance = it.balance + delta, latestAnchorOn = f.today)
                    } else {
                        it
                    }
                },
            )
        }
        income?.let { f = f.copy(income = f.income.copy(profileMonthly = it)) }
        salaryDay?.let { f = f.copy(income = f.income.copy(salaryDay = if (it > MAX_DAY) PeriodPlanner.LAST_DAY else it)) }
        val items = listOfNotNull(
            fixedExtra?.takeIf { it > 0L }?.let { ConfirmedItem("fixed", null, it, null) },
            newCommitment?.takeIf { it > 0L }?.let { ConfirmedItem("new", null, it, null) },
        )
        return if (items.isEmpty()) f else f.copy(confirmed = f.confirmed + items)
    }

    private companion object {
        const val MAX_DAY = 28
    }
}

/** Everything one affordability case holds between answers (N34, the part the dialogue needs). */
data class AffordCase(
    val request: AffordRequest,
    val session: DialogueSession = DialogueSession(),
    val overrides: FactOverrides = FactOverrides(),
    /** Offers to save once the answer is out; shown as Save cards. */
    val writes: List<FactWrite> = emptyList(),
)

sealed interface Applied {
    data class Next(val case: AffordCase) : Applied

    /** The answer does not fit: ask again, with [fix] as the likely correction when there is one. */
    data class Reask(val problems: List<Inconsistency>) : Applied
}

/**
 * N14 and §7.5 in code: an answer becomes a change to the case (request, overrides, session) and, for the user's own facts, a save
 * offer. Range and consistency checks come first. No fact is asked twice, because [DialogueSession.after] already recorded the ask.
 */
class CaseUpdates(private val rules: AffordRules = AffordRules()) {
    private val checks = ConsistencyChecks(rules)

    fun apply(
        case: AffordCase,
        plan: AskPlan,
        answer: AskAnswer,
        today: LocalDate,
    ): Applied {
        val after = case.copy(session = case.session.after(plan.spec))
        if (answer is AskAnswer.Skipped) return Applied.Next(after)
        return when (plan.id) {
            AskId.A1 -> Applied.Next(after)
            AskId.A2 -> facts(after, plan, answer)
            AskId.A6 -> Applied.Next(
                if (yes(answer)) after.copy(writes = after.writes + FactWrite.Debt(null)) else after,
            )
            AskId.A7 -> Applied.Next(
                (answer as? AskAnswer.Value)?.value.let { v -> if (v is Typed.Day) after.copy(writes = after.writes + FactWrite.CardDue(v.day)) else after },
            )
            AskId.A8 -> Applied.Next(after.copy(request = after.request.copy(methodsAccepted = methods(answer))))
            AskId.A9 -> partial(after, plan, answer, today)
            AskId.A10 -> Applied.Next(after.copy(session = after.session.copy(offerAnswer = offerAnswer(answer))))
            AskId.A11 -> form(after, plan, answer, today)
            AskId.A13 -> Applied.Next(after.copy(session = after.session.copy(neededNow = tri(answer, DialoguePlanner.YES_NEEDED))))
            AskId.A14 -> Applied.Next(after.copy(session = after.session.copy(cutsOpen = tri(answer, DialoguePlanner.YES))))
        }
    }

    /** The cut picker's confirmation: the changes the user kept (N27). */
    fun withCuts(
        case: AffordCase,
        cuts: List<SpendingChange>,
    ): AffordCase = case.copy(session = case.session.copy(cuts = cuts))

    private fun ids(answer: AskAnswer): List<String> = (answer as? AskAnswer.Choice)?.ids.orEmpty()

    private fun yes(answer: AskAnswer) = ids(answer).firstOrNull() == DialoguePlanner.YES

    private fun tri(
        answer: AskAnswer,
        yes: String,
    ): Tri =
        when (ids(answer).firstOrNull()) {
            yes -> Tri.YES
            null, AskPlans.NOT_SURE -> Tri.UNKNOWN
            else -> Tri.NO
        }

    private fun offerAnswer(answer: AskAnswer): OfferAnswer =
        when (ids(answer).firstOrNull()) {
            DialoguePlanner.YES_ENTER -> OfferAnswer.HAS_OFFER
            DialoguePlanner.SEEN_NO_NUMBERS -> OfferAnswer.SEEN_NO_NUMBERS
            else -> OfferAnswer.NO_OFFER
        }

    /** "both" and "all" arrive as several ids (AF-E61); "any" means every way that is not paying in full today. */
    private fun methods(answer: AskAnswer): Set<Method>? {
        val picked = ids(answer).filter { it != AskPlans.NOT_SURE }
        if (picked.isEmpty()) return null
        val all = setOf(Method.WAIT_FULL, Method.PARTIAL, Method.EMI_OFFER)
        val chosen = if (DialoguePlanner.ANY in picked) all else picked.mapNotNull { METHODS[it] }.toSet()
        return chosen + Method.FULL_NOW
    }

    private fun facts(
        case: AffordCase,
        plan: AskPlan,
        answer: AskAnswer,
    ): Applied {
        val edited = (answer as? AskAnswer.Facts)?.edited.orEmpty()
        var o = case.overrides
        val writes = case.writes.toMutableList()
        val problems = mutableListOf<Inconsistency>()
        fun amount(fact: FactId): Long? = (edited[fact] as? Typed.Amount)?.minor
        amount(FactId.BALANCE)?.let {
            o = o.copy(balance = it)
            writes += FactWrite.Balance(it)
        }
        amount(FactId.INCOME)?.let {
            if (it < 1L) {
                problems += Inconsistency.OutOfRange(FactId.INCOME, it, null)
            } else {
                o = o.copy(income = it)
                writes += FactWrite.Income(it)
            }
        }
        (edited[FactId.SALARY_DAY] as? Typed.Day)?.let {
            if (it.day !in 1..MONTH_DAYS) {
                problems += Inconsistency.OutOfRange(FactId.SALARY_DAY, it.day.toLong(), null)
            } else {
                o = o.copy(salaryDay = it.day)
                writes += FactWrite.SalaryDay(if (it.day > LAST_DAY_FROM) PeriodPlanner.LAST_DAY else it.day)
            }
        }
        amount(FactId.FIXED_COSTS)?.let { stated ->
            val counted = plan.rows.firstOrNull { it.fact == FactId.FIXED_COSTS }?.minor ?: 0L
            o = o.copy(fixedExtra = (stated - counted).coerceAtLeast(0L))
        }
        amount(FactId.NEW_COMMITMENT)?.let {
            o = o.copy(newCommitment = it)
            writes += FactWrite.Debt(it)
        }
        if (problems.isNotEmpty()) return Applied.Reask(problems)
        return Applied.Next(case.copy(overrides = o, writes = writes))
    }

    private fun partial(
        case: AffordCase,
        plan: AskPlan,
        answer: AskAnswer,
        today: LocalDate,
    ): Applied {
        if (FactId.PARTIAL_BY in plan.spec.facts) {
            val date = ((answer as? AskAnswer.Value)?.value as? Typed.Date)?.date ?: return Applied.Next(case)
            // The rest is due by then: it is the deadline when the user gave none (§N24).
            val request = if (case.request.deadline == null && date >= today) case.request.copy(deadline = date) else case.request
            return Applied.Next(case.copy(request = request))
        }
        val allowed = when (ids(answer).firstOrNull()) {
            DialoguePlanner.YES -> Tri.YES
            DialoguePlanner.NO -> Tri.NO
            else -> Tri.UNKNOWN
        }
        val next = case.request.copy(partialAllowed = allowed)
        // "Not sure" stays UNKNOWN and is not asked again: the report shows partial as "if the seller allows".
        return Applied.Next(
            case.copy(
                request = next,
                session =
                case.session.copy(askedFacts = case.session.askedFacts + FactId.PARTIAL_BY).takeIf { allowed != Tri.YES } ?: case.session,
            ),
        )
    }

    private fun form(
        case: AffordCase,
        plan: AskPlan,
        answer: AskAnswer,
        today: LocalDate,
    ): Applied {
        val v = (answer as? AskAnswer.Form)?.values.orEmpty()
        val loan = plan.fields.any { it.fact == FactId.LOAN_RATE || it.fact == FactId.LOAN_TENURE || it.fact == FactId.LOAN_START }
        if (loan) return Applied.Next(case.copy(request = loanFrom(case.request, v)))
        val base = case.request.offers.firstOrNull { it.id != LoanTerms.ID }
        val months = (v[AskPlans.F_MONTHS] as? Typed.Number)?.n ?: base?.months ?: return Applied.Next(case)
        val offer = try {
            EmiOffer(
                id = base?.id ?: "o1",
                months = months,
                monthlyMinor = (v[AskPlans.F_MONTHLY] as? Typed.Amount)?.minor ?: base?.monthlyMinor,
                downPaymentMinor = (v[AskPlans.F_DOWN] as? Typed.Amount)?.minor ?: base?.downPaymentMinor ?: 0L,
                firstEmiOn = (v[AskPlans.F_FIRST] as? Typed.Date)?.date ?: base?.firstEmiOn,
                rateBps = (v[AskPlans.F_RATE] as? Typed.Percent)?.bps ?: base?.rateBps,
                type = type(v[AskPlans.F_TYPE]) ?: base?.type ?: OfferType.UNKNOWN,
                paidBy = paidBy(v[AskPlans.F_PAID_BY]) ?: base?.paidBy ?: PaidBy.UNKNOWN,
                feeMinor = (v[AskPlans.F_FEE] as? Typed.Amount)?.minor ?: base?.feeMinor,
                cashbackMinor = base?.cashbackMinor ?: 0L,
            )
        } catch (_: IllegalArgumentException) {
            return Applied.Reask(listOf(Inconsistency.OutOfRange(FactId.EMI_MONTHS, months.toLong(), null)))
        }
        // §7.5: the offer is checked before the engine uses it; what does not fit is asked about again, with the likely fix.
        val blocking = checks.offer(offer, case.request.amount, today).filter { it !is Inconsistency.NotTrulyNoCost && it !is Inconsistency.SalaryDayClamped }
        if (blocking.isNotEmpty()) return Applied.Reask(blocking)
        val others = case.request.offers.filter { it.id == LoanTerms.ID }
        return Applied.Next(case.copy(request = case.request.copy(offers = others + offer)))
    }

    private fun loanFrom(
        request: AffordRequest,
        v: Map<String, Typed>,
    ): AffordRequest {
        val rate = (v[AskPlans.F_RATE] as? Typed.Percent)?.bps
        val tenure = (v[AskPlans.F_TENURE] as? Typed.Number)?.n
        val base = request.loan ?: return if (rate != null && tenure != null && tenure in 1..EmiOffer.MAX_MONTHS) {
            request.copy(loan = LoanTerms(rate, tenure, startsOn = (v[AskPlans.F_FIRST] as? Typed.Date)?.date))
        } else {
            request
        }
        return request.copy(
            loan = base.copy(
                rateBps = (v[AskPlans.F_RATE] as? Typed.Percent)?.bps ?: base.rateBps,
                months = (v[AskPlans.F_TENURE] as? Typed.Number)?.n ?: base.months,
                startsOn = (v[AskPlans.F_FIRST] as? Typed.Date)?.date ?: base.startsOn,
            ),
        )
    }

    private fun type(t: Typed?): OfferType? =
        when ((t as? Typed.Pick)?.id) {
            "no_cost" -> OfferType.NO_COST
            "with_interest" -> OfferType.WITH_INTEREST
            else -> null
        }

    private fun paidBy(t: Typed?): PaidBy? =
        when ((t as? Typed.Pick)?.id) {
            "credit_card" -> PaidBy.CREDIT_CARD
            "finance" -> PaidBy.FINANCE_COMPANY
            "debit_card" -> PaidBy.DEBIT_CARD
            else -> null
        }

    private companion object {
        const val MONTH_DAYS = 31
        const val LAST_DAY_FROM = 28
        val METHODS = mapOf("wait" to Method.WAIT_FULL, "partial" to Method.PARTIAL, "emi" to Method.EMI_OFFER)
    }
}
