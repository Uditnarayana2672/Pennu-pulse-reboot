package app.pennypulse.domain.affordability

enum class Tier { T0, T1, T2 }

/** N4 (the domain part): T2 is a large request. T0, the instant "fits today's safe-to-spend" answer, is the harness's (part D). */
object Tiers {
    /**
     * T0 (N4): fits today's safe-to-spend (the Home figure, [safeToSpendToday]), is an everyday want or need, and has no deadline, offer,
     * loan or payment hint. It is answered from a template with no engine and no asks.
     */
    fun isMicro(
        request: AffordRequest,
        safeToSpendToday: Long,
    ): Boolean =
        request.amount <= safeToSpendToday &&
            request.type == RequestType.PURCHASE &&
            (request.bucket == app.pennypulse.domain.model.Bucket.WANTS || request.bucket == app.pennypulse.domain.model.Bucket.NEEDS) &&
            request.deadline == null &&
            request.offers.isEmpty() &&
            request.loan == null &&
            request.methodsAccepted == null

    fun of(
        request: AffordRequest,
        state: FinancialState,
        rules: AffordRules,
    ): Tier {
        val big =
            request.type == RequestType.RECURRING ||
                request.offers.isNotEmpty() ||
                state.opening <= 0L ||
                request.amount * 10_000L > rules.t2BalanceShareBps.toLong() * state.opening ||
                state.monthlyTakeHome > 0L &&
                request.amount * 10_000L > rules.t2IncomeShareBps.toLong() * state.monthlyTakeHome
        return if (big) Tier.T2 else Tier.T1
    }
}
