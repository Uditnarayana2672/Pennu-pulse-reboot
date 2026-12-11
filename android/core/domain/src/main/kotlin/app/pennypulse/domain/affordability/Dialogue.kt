package app.pennypulse.domain.affordability

import java.time.LocalDate

/** The ask catalogue of LLD 24 §7.7. A3, A4 and A5 are rows of the facts card A2 (least friction: one card, not three questions). */
enum class AskId { A1, A2, A6, A7, A8, A9, A10, A11, A13, A14 }

/** The shared ask template's kinds (LLD 22 §12, decided 2 Dec). */
enum class AskKind { SINGLE, MULTI, CONFIRM, CONFIRM_FACTS, FORM, SAVE }

/** Why the engine asks, as a code. The model words it; the code is what tests and traces see. */
enum class AskReason {
    AMOUNT_MISSING,
    FOREIGN_CURRENCY,
    FACTS_CHECK,
    CARD_DUE,
    REPEATING_PAYMENT,
    METHOD_UNKNOWN,
    PARTIAL_ALLOWED,
    PARTIAL_DATE,
    OFFER_EXISTS,
    OFFER_FACTS,
    OFFER_INCONSISTENT,
    LOAN_START,
    NEEDED_NOW,
    CUTS_OPEN,
}

/**
 * What the engine decides about an ask (§7.1): which one, what kind, for which facts, and the candidate ids (the options that carry
 * numbers or dates are the engine's, the model only words them). No wording lives here.
 */
data class AskSpec(
    val id: AskId,
    val kind: AskKind,
    val reason: AskReason,
    val facts: List<FactId>,
    val candidates: List<String> = emptyList(),
    val required: Boolean = false,
    /** Set for a consistency ask: what did not fit, so the ask can offer the likely fix. */
    val inconsistencies: List<Inconsistency> = emptyList(),
)

enum class ReportWhy { SAFE, SILENT, ASKS_EXHAUSTED, NOTHING_LEFT_TO_ASK, WISHLIST_DECLINED, CUTS_DECLINED, CUTS_APPLIED }

sealed interface DialogueStep {
    /** Ask this next. The caller counts it in the session and calls the planner again with the answer applied (N22). */
    data class Ask(val spec: AskSpec) : DialogueStep

    /** Open the cut picker pre-filled with the optimiser's result (N27). */
    data class CutPicker(val suggestion: CutOutcome) : DialogueStep

    /** "It can wait": the wishlist proposal; [on] is the earliest safe date in full, null when it is not within a year (N26). */
    data class Wishlist(val on: LocalDate?) : DialogueStep

    /** Enough: build the answer. [assumptions] are the VOI skips and the facts that mattered but were not asked (AF-E93). */
    data class Report(val why: ReportWhy, val assumptions: List<Assumption> = emptyList()) : DialogueStep
}

enum class OfferAnswer { UNASKED, HAS_OFFER, SEEN_NO_NUMBERS, NO_OFFER }

/**
 * The case's dialogue state: what was asked and answered. Immutable; each answer makes a new one. A fact is never asked twice in a case
 * (§7.5), and the cap counts asks, not facts: a facts card or a form is one (§7.6).
 */
data class DialogueSession(
    val asksUsed: Int = 0,
    val asked: Set<AskId> = emptySet(),
    val askedFacts: Set<FactId> = emptySet(),
    val offerAnswer: OfferAnswer = OfferAnswer.UNASKED,
    val neededNow: Tri = Tri.UNKNOWN,
    val cutsOpen: Tri = Tri.UNKNOWN,
    /** The cuts the user confirmed in the picker; null until then. */
    val cuts: List<SpendingChange>? = null,
) {
    fun after(spec: AskSpec): DialogueSession = copy(asksUsed = asksUsed + 1, asked = asked + spec.id, askedFacts = askedFacts + spec.facts)
}
