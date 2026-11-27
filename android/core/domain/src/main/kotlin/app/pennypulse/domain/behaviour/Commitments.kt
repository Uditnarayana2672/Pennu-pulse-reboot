package app.pennypulse.domain.behaviour

/**
 * The behaviour engine's tunable numbers (LLD 23, signed config `behaviour.*`). Part A only needs the commitment list; later parts add
 * the routine, coverage and forecast thresholds here, each with the LLD default so a missing or invalid config changes nothing.
 */
data class BehaviourRules(
    /** Category template keys whose spending is a commitment (LLD 23 §4.3, decision 9 and P17 Phase 0 Q3). */
    val commitmentTemplates: Set<String> = DEFAULT_COMMITMENT_TEMPLATES,
) {
    companion object {
        val DEFAULT_COMMITMENT_TEMPLATES = setOf("emi_loans", "rent_housing", "bills", "insurance", "subscriptions", "mobile_internet")
    }
}

/** Where the current rules come from: the verified config on the phone, defaults in tests. */
fun interface BehaviourRulesSource {
    fun rules(): BehaviourRules
}

/**
 * Committed spend (SB6, LLD 23 §4.3 and §5.11 "Fixed"): EMI, rent, bills. It is "paid" or "due", never "over pace", and never a cut
 * candidate. Part A decides it per category from what is known without history; part C adds the RecurringDetector rule (1–2 posts per
 * period) and the per-entry nature.
 */
object Commitments {
    /**
     * First match wins, as in §4.3: a `recurring` row for the category, a commitment template, or the user's flexibility 1.
     * [alreadyCommitted] keeps the Budget screen's existing "committed" rows (flexibility 1, DEBT, EXCLUDED) fixed too, so a row the
     * screen labels committed never shows a pace verdict.
     */
    fun isFixed(
        templateKey: String?,
        flexibility: Int,
        hasRecurring: Boolean,
        rules: BehaviourRules,
        alreadyCommitted: Boolean = false,
    ): Boolean = hasRecurring || (templateKey != null && templateKey in rules.commitmentTemplates) || flexibility == 1 || alreadyCommitted
}
