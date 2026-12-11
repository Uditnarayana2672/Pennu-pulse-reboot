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
    /** N20 (part B): the stress test. Listed here so the signed block is complete. */
    val stressSalaryDelayDays: Int = 3,
    val stressEssentialUpliftBps: Int = 1_000,
) {
    init {
        require(horizonMinDays in 1..horizonMaxDays) { "afford_horizon_range" }
        require(envelopeRoundMinor > 0) { "afford_envelope_round" }
    }
}

/** Where the current rules come from: the verified config on the phone, defaults in tests. */
fun interface AffordRulesSource {
    fun rules(): AffordRules
}
