package app.pennypulse.domain.affordability

import java.time.LocalDate

/** What a typed answer looks like: the amount keypad, the date picker, the percent field (LLD 24 §7.4 "input type matches the fact"). */
enum class InputKind { TEXT, AMOUNT, DATE, NUMBER, PERCENT, DAY }

/**
 * An option the engine offers. [hint] is a neutral English phrase the model words in the user's language; [numbers] are the only digits
 * a label for this option may carry ("6" for the six-month option). Anything else a label shows is an invented number (AF-E91).
 */
data class AskCandidate(val id: String, val hint: String, val numbers: Set<String> = emptySet())

/** One row of the facts card (N13): the value the engine used, in minor units or as a day of month, and what editing it opens. */
data class FactsRow(val fact: FactId, val input: InputKind, val minor: Long? = null, val day: Int? = null)

/** One field of a form ask (A11, A12). A field with [options] is a row of chips with "other…" for typed input. */
data class FormField(
    val key: String,
    val fact: FactId,
    val input: InputKind,
    val optional: Boolean = false,
    val options: List<AskCandidate> = emptyList(),
    val prefillMinor: Long? = null,
    val prefillNumber: Int? = null,
)

/**
 * Everything the engine decided about one ask (§7.1): the kinds the model may use, the candidates, the typed input, and the rows or
 * fields of a card. The model only words it; the validator holds the model to it.
 */
data class AskPlan(
    val spec: AskSpec,
    val candidates: List<AskCandidate> = emptyList(),
    /** Option ids that are not candidates but are allowed (§7.4 `may_add`). */
    val extras: Set<String> = emptySet(),
    val kindsAllowed: Set<AskKind> = setOf(spec.kind),
    /** Whether several options may be chosen together: the method ask yes, months no. */
    val multiAllowed: Boolean = false,
    /** The input a typed "something else" takes; null when the ask has no typed input. */
    val other: InputKind? = null,
    val rows: List<FactsRow> = emptyList(),
    val fields: List<FormField> = emptyList(),
    /** The most the typed amount of a one-fact ask may be (the price, for a monthly amount); null = no ceiling. */
    val ceiling: Long? = null,
) {
    val id: AskId get() = spec.id
    val required: Boolean get() = spec.required
}

/** Builds the [AskPlan] of an [AskSpec] from the request and the state: candidates, typed inputs, card rows and form fields. */
object AskPlans {
    val MONTHS = listOf(3, 6, 9, 12, 18, 24)

    fun of(
        spec: AskSpec,
        request: AffordRequest,
        state: FinancialState,
    ): AskPlan =
        when (spec.id) {
            AskId.A1 -> AskPlan(spec, other = InputKind.AMOUNT)
            AskId.A2 -> AskPlan(spec, rows = spec.facts.mapNotNull { row(it, state) })
            AskId.A6, AskId.A7 -> yesNo(spec, if (spec.id == AskId.A7) InputKind.DAY else null)
            AskId.A8 -> AskPlan(
                spec,
                candidates = spec.candidates.map { AskCandidate(it, METHOD_HINTS.getValue(it)) },
                extras = setOf(NOT_SURE),
                multiAllowed = true,
            )
            AskId.A9 ->
                if (FactId.PARTIAL_BY in spec.facts) AskPlan(spec, other = InputKind.DATE) else yesNo(spec, null)
            AskId.A10 -> AskPlan(spec, candidates = spec.candidates.map { AskCandidate(it, OFFER_HINTS.getValue(it)) })
            AskId.A11 -> AskPlan(spec, fields = offerFields(spec, request), ceiling = request.amount)
            AskId.A13 -> AskPlan(spec, candidates = spec.candidates.map { AskCandidate(it, NEED_HINTS.getValue(it)) })
            AskId.A14 -> yesNo(spec, null)
        }

    private fun yesNo(
        spec: AskSpec,
        other: InputKind?,
    ) = AskPlan(
        spec,
        candidates = spec.candidates.map { AskCandidate(it, YES_NO_HINTS.getValue(it)) },
        extras = setOf(NOT_SURE),
        other = other,
    )

    private fun row(
        fact: FactId,
        state: FinancialState,
    ): FactsRow? =
        when (fact) {
            FactId.BALANCE -> FactsRow(fact, InputKind.AMOUNT, minor = state.opening)
            FactId.INCOME -> FactsRow(fact, InputKind.AMOUNT, minor = state.monthlyTakeHome.takeIf { it > 0L })
            FactId.SALARY_DAY -> FactsRow(fact, InputKind.DAY, day = state.income.minByOrNull { it.date }?.date?.dayOfMonth)
            FactId.FIXED_COSTS, FactId.COMMITMENTS -> FactsRow(FactId.FIXED_COSTS, InputKind.AMOUNT, minor = state.commitments.sumOf { it.amount })
            FactId.NEW_COMMITMENT -> FactsRow(fact, InputKind.AMOUNT)
            else -> null
        }

    private fun offerFields(
        spec: AskSpec,
        request: AffordRequest,
    ): List<FormField> {
        val base = request.offers.firstOrNull { it.id != LoanTerms.ID }
        val wanted = spec.facts.toSet()
        val asksLoan = FactId.LOAN_START in wanted || FactId.LOAN_RATE in wanted || FactId.LOAN_TENURE in wanted
        if (asksLoan) {
            return buildList {
                if (FactId.LOAN_RATE in wanted) add(FormField(F_RATE, FactId.LOAN_RATE, InputKind.PERCENT))
                if (FactId.LOAN_TENURE in wanted) add(FormField(F_TENURE, FactId.LOAN_TENURE, InputKind.NUMBER))
                if (FactId.LOAN_START in
                    wanted
                ) {
                    add(FormField(F_FIRST, FactId.LOAN_START, InputKind.DATE, options = listOf(AskCandidate(NEXT_MONTH, "next month"))))
                }
            }
        }
        val weighted = wanted + if (spec.reason == AskReason.OFFER_FACTS && base == null) setOf(FactId.EMI_MONTHS, FactId.EMI_MONTHLY_OR_RATE) else emptySet()
        return buildList {
            if (FactId.EMI_MONTHS in weighted) {
                add(FormField(F_MONTHS, FactId.EMI_MONTHS, InputKind.NUMBER, options = MONTHS.map { AskCandidate("m$it", "$it months", setOf("$it")) }))
            }
            if (FactId.EMI_MONTHLY_OR_RATE in weighted) {
                add(FormField(F_MONTHLY, FactId.EMI_MONTHLY_OR_RATE, InputKind.AMOUNT, prefillMinor = base?.monthlyMinor))
                add(FormField(F_RATE, FactId.EMI_MONTHLY_OR_RATE, InputKind.PERCENT, optional = true, prefillNumber = base?.rateBps))
            }
            if (FactId.EMI_TYPE in weighted) add(FormField(F_TYPE, FactId.EMI_TYPE, InputKind.TEXT, options = TYPE_OPTIONS))
            if (FactId.EMI_PAID_BY in weighted) add(FormField(F_PAID_BY, FactId.EMI_PAID_BY, InputKind.TEXT, options = PAID_BY_OPTIONS))
            if (FactId.EMI_FEE in weighted) add(FormField(F_FEE, FactId.EMI_FEE, InputKind.AMOUNT, optional = true))
            if (FactId.EMI_FIRST_DATE in weighted) {
                add(FormField(F_FIRST, FactId.EMI_FIRST_DATE, InputKind.DATE, optional = true, options = listOf(AskCandidate(NEXT_MONTH, "next month"))))
            }
            if (FactId.EMI_MONTHS in weighted) add(FormField(F_DOWN, FactId.EMI_DOWN_PAYMENT, InputKind.AMOUNT, optional = true))
        }
    }

    const val NOT_SURE = "not_sure"
    const val OTHER = "other"
    const val NEXT_MONTH = "next_month"
    const val F_MONTHS = "months"
    const val F_MONTHLY = "monthly"
    const val F_RATE = "rate"
    const val F_TENURE = "tenure"
    const val F_TYPE = "type"
    const val F_PAID_BY = "paid_by"
    const val F_FEE = "fee"
    const val F_FIRST = "first"
    const val F_DOWN = "down"

    val TYPE_OPTIONS = listOf(AskCandidate("no_cost", "no-cost"), AskCandidate("with_interest", "with interest"), AskCandidate(NOT_SURE, "not sure"))
    val PAID_BY_OPTIONS = listOf(
        AskCandidate("credit_card", "credit card"),
        AskCandidate("finance", "store or finance company"),
        AskCandidate("debit_card", "debit card"),
    )
    private val METHOD_HINTS = mapOf(
        "wait" to "wait, then pay in full",
        "emi" to "EMI",
        "partial" to "part now, rest later",
        "any" to "any of these",
    )
    private val OFFER_HINTS = mapOf(
        DialoguePlanner.YES_ENTER to "yes, enter it",
        DialoguePlanner.SEEN_NO_NUMBERS to "I have seen options, no numbers",
        DialoguePlanner.NO to "no",
    )
    private val NEED_HINTS = mapOf(DialoguePlanner.YES_NEEDED to "yes, it is needed", DialoguePlanner.CAN_WAIT to "it can wait")
    private val YES_NO_HINTS = mapOf(DialoguePlanner.YES to "yes", DialoguePlanner.NO to "no", DialoguePlanner.NOT_SURE to "not sure")
}

/** A typed value from a card, a form or a typed reply. Money is minor units; a percent is basis points. */
sealed interface Typed {
    data class Amount(val minor: Long) : Typed

    data class Day(val day: Int) : Typed

    data class Date(val date: LocalDate) : Typed

    data class Number(val n: Int) : Typed

    data class Percent(val bps: Int) : Typed

    data class Pick(val id: String) : Typed
}

/** What the user answered. The ask's kind decides which one arrives. */
sealed interface AskAnswer {
    /** Options tapped or understood from words: one id, or several for a multi-select. */
    data class Choice(val ids: List<String>) : AskAnswer

    /** A typed reply to a one-fact ask (an amount, a date, a day). */
    data class Value(val value: Typed) : AskAnswer

    /** The facts card: the rows the user edited. Empty with [correct] set = "All correct". */
    data class Facts(val edited: Map<FactId, Typed>, val correct: Boolean) : AskAnswer

    /** A form, by field key. */
    data class Form(val values: Map<String, Typed>) : AskAnswer

    data object Skipped : AskAnswer
}
