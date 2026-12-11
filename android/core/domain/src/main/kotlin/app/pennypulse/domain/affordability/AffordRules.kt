package app.pennypulse.domain.affordability

/**
 * Every tunable number of the affordability engine (LLD 24 §10, AF-C7). Money is in minor units, ratios in basis points
 * (10,000 = 100%), so no floating point is needed. The defaults here are the LLD's; the signed config `afford.*` overrides them.
 */
data class AffordRules(
    /** N4: a purchase above this share of the balance, or of the monthly income, is tier T2. */
    val t2BalanceShareBps: Int = 2_500,
    val t2IncomeShareBps: Int = 5_000,
    /** N6 freshness. */
    val balanceDays: Int = 7,
    val salaryDeltaBps: Int = 1_000,
    val salaryDays: Int = 60,
    val commitmentsCheckIncomeShareBps: Int = 1_000,
    val gapIncomeShareBps: Int = 1_000,
    /** N15 horizon, in days from today. */
    val horizonMinDays: Int = 90,
    val horizonMaxDays: Int = 365,
    /** N8: an entry above this multiple of its category's median is a one-off spike and is left out of averages. */
    val spikeMultiple: Int = 3,
    /** N8: below this share of spending logged (over the last anchors) an unlogged-spending residual is added. */
    val captureRateFloorBps: Int = 9_000,
    /** N11: the default cushion is this many tenths of a month (10 = one month) of committed plus essential spending. */
    val cushionDefaultMonthsTenths: Int = 10,
    /** N9: a salary entry of at least this share of the expected amount means "already received" this period. */
    val salaryReceivedShareBps: Int = 8_000,
    /** N7 dedup: two amounts within this share of each other are the same item. */
    val dedupToleranceBps: Int = 200,
    /** N6: fewer logged days than this ever is "thin history" (confidence at most C). */
    val thinHistoryDays: Int = 10,
    /** N17: the EMI envelope is computed for these month counts. */
    val envelopeMonths: List<Int> = listOf(3, 6, 9, 12, 18, 24),
    /** N17: the envelope's monthly payment is rounded down to this many minor units (₹100). */
    val envelopeRoundMinor: Long = 10_000L,
    /** N19 guardrails G2..G5 (LLD 24 §6): debt load, extra cost, effective yearly rate, tenure. Shares are basis points. */
    val debtLoadWantsBps: Int = 3_000,
    val debtLoadNeedsBps: Int = 4_000,
    val debtLoadEmergencyBps: Int = 5_000,
    val emiCostWantsBps: Int = 500,
    val emiCostNeedsBps: Int = 1_200,
    val rateWarnBps: Int = 1_800,
    val rateRejectBps: Int = 2_400,
    val tenureMonths: Map<ItemKind, Int> = DEFAULT_TENURE,
    /** N19 cost inputs: the default processing fee (minor units, before GST), GST, and the card rate assumed inside a no-cost EMI. */
    val emiDefaultFeeMinor: Long = 69_900L,
    val gstBps: Int = 1_800,
    val assumedCardRateBps: Int = 1_600,
    /** N17: the assumed yearly rates the EMI envelope's cost bands are shown at. */
    val envelopeRatesBps: List<Int> = listOf(0, 1_300, 1_800),
    /** N20: the stress test. */
    val stressSalaryDelayDays: Int = 3,
    val stressEssentialUpliftBps: Int = 1_000,
    /** §7 and N12: the most asks per request (a facts card or a form counts as one). */
    val maxAsks: Int = 3,
    /** §7.3 value-of-information ranges: how far a missing fact may plausibly be from what is known. */
    val voiBalanceDownBps: Int = 2_000,
    val voiIncomeBps: Int = 1_000,
    val voiIncomeDays: Int = 3,
    val voiFixedCostsUpBps: Int = 2_000,
    val voiFirstEmiDays: Int = 30,
    /** N27: the most one category can be cut by (share of its expected amount) and the most changes in one plan. */
    val cutMaxShareBps: Int = 5_000,
    val cutMaxChanges: Int = 3,
    /** §7.2 long loans: the default processing fee as a share of the loan, and the extra rate a floating loan is stressed with. */
    val loanDefaultFeeBps: Int = 100,
    val loanFloatingStressBps: Int = 100,
    /** §7.5: an offer whose implied yearly rate is outside this range does not fit its own numbers (not in §10; fixed by the LLD text). */
    val offerRateMaxBps: Int = 6_000,
    val offerRateMinBps: Int = -100,
    /** N6 ASK_IS_EMI: a repeating payment must be at least this share of the monthly income to be worth asking about. */
    val repeatMinIncomeShareBps: Int = 500,
) {
    init {
        require(horizonMinDays in 1..horizonMaxDays) { "afford_horizon_range" }
        require(envelopeRoundMinor > 0) { "afford_envelope_round" }
        require(rateWarnBps <= rateRejectBps) { "afford_rate_order" }
        require(maxAsks >= 0 && cutMaxChanges >= 1 && cutMaxShareBps in 1..10_000) { "afford_ask_cut_range" }
    }

    companion object {
        /** LLD 24 §6 N19 G5: the longest sensible EMI by item kind. Education follows the loan's own schedule, so it has no cap here. */
        val DEFAULT_TENURE: Map<ItemKind, Int> = mapOf(
            ItemKind.PHONE to 12,
            ItemKind.LAPTOP to 18,
            ItemKind.APPLIANCE_FURNITURE to 24,
            ItemKind.TWO_WHEELER to 36,
            ItemKind.CAR to 60,
            ItemKind.TRAVEL to 6,
            ItemKind.CLOTHES_EVENTS_GIFTS to 3,
            ItemKind.MEDICAL to 24,
            ItemKind.UNKNOWN to 12,
        )
    }
}

/** Where the current rules come from: the verified config on the phone, defaults in tests. */
fun interface AffordRulesSource {
    fun rules(): AffordRules
}
