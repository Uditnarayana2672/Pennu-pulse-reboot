package app.pennypulse.domain.behaviour

/**
 * The behaviour engine's tunable numbers (LLD 23, signed config `behaviour.*`). Each has the LLD default, so a missing or invalid config
 * changes nothing. Ratios are whole percents (no floating point anywhere in the engine).
 */
data class BehaviourRules(
    /** Category template keys whose spending is a commitment (LLD 23 §4.3, decision 9 and P17 Phase 0 Q3). */
    val commitmentTemplates: Set<String> = DEFAULT_COMMITMENT_TEMPLATES,
    val coverage: CoverageRules = CoverageRules(),
    val kinds: KindRules = KindRules(),
    val routine: RoutineRules = RoutineRules(),
    val addOn: AddOnRules = AddOnRules(),
    val smallLeak: SmallLeakRules = SmallLeakRules(),
    val occasion: OccasionRules = OccasionRules(),
    val repayment: RepaymentRules = RepaymentRules(),
    val drift: DriftRules = DriftRules(),
    val forecast: ForecastRules = ForecastRules(),
    /** Extra claim-guard words from config, per language code. They only add to the built-in lists, so config can't weaken the guard. */
    val claimWords: Map<String, Map<String, Set<String>>> = emptyMap(),
) {
    companion object {
        val DEFAULT_COMMITMENT_TEMPLATES = setOf("emi_loans", "rent_housing", "bills", "insurance", "subscriptions", "mobile_internet")
    }
}

/** `behaviour.coverage` (LLD 23 §4.5, SB8). */
data class CoverageRules(
    /** Below this share of observed days a window gets no rates, routines or ordinary forecast. */
    val minSharePct: Int = 50,
    /** ... nor with fewer observed days than this. */
    val minObservedDays: Int = 10,
    /** A day with no entries is observed (bracketed) when the user logged on this share of the 14 days before it, and either side of it. */
    val bracketLoggedSharePct: Int = 80,
    val bracketLookbackDays: Int = 14,
)

/** `behaviour.kinds` (LLD 23 §5.11): category kinds, pace by kind and the daily allowance. */
data class KindRules(
    /** Average distinct purchase days per period at or above this: gradual. */
    val gradualMinDays: Int = 8,
    /** At or below this: lumpy. Between the two: mixed. */
    val lumpyMaxDays: Int = 3,
    /** The top two purchases at or above this share of a category's spend also make it lumpy. */
    val lumpyTopTwoPct: Int = 60,
    /** History rule for fixed: 1..[fixedMaxPayments] payments in each of the last 2–3 periods, amounts within [fixedAmountBandPct]. */
    val fixedMaxPayments: Int = 2,
    val fixedAmountBandPct: Int = 10,
    /** Spent % minus elapsed % above this many tenths of a point is ahead of pace (the Budget screen's slack, 5 points). */
    val paceSlackTenths: Int = 50,
    /** In the first [earlyDays] days of a period a category is flagged only when [earlyMinPct] of its limit is used. */
    val earlyDays: Int = 3,
    val earlyMinPct: Int = 25,
    /** Weekend days at or above this many percent of weekday days (in [weekendPeriods] periods) split the daily allowance. */
    val weekendRatioPct: Int = 130,
    val weekendPeriods: Int = 2,
    /**
     * The kind with no history yet, by category template (decided with Udit, 28 Nov). A category in none of these lists (one the user
     * made) projects nothing until its own data decides: it is paced like a lumpy one.
     */
    val gradualTemplates: Set<String> = setOf("food", "groceries", "transport", "fuel", "cafe"),
    val lumpyTemplates: Set<String> = setOf("shopping", "gifts", "festivals", "trips", "repairs", "health", "education", "personal_care"),
    val mixedTemplates: Set<String> = setOf("entertainment", "fitness", "pets", "family_support", "other"),
)

/** Where the current rules come from: the verified config on the phone, defaults in tests. */
fun interface BehaviourRulesSource {
    fun rules(): BehaviourRules
}

/**
 * Committed spend (SB6, LLD 23 §4.3 and §5.11 "Fixed"): EMI, rent, bills. It is "paid" or "due", never "over pace", and never a cut
 * candidate. This decides it per category from what is known without history; [ProfileBuilder] adds the history rule (1–2 payments per
 * period at a steady amount) and the per-entry nature.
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
