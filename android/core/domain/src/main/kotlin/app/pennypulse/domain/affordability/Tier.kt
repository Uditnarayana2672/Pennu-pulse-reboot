package app.pennypulse.domain.affordability

enum class Tier { T1, T2 }

/** N4 (the domain part): T2 is a large request. T0, the instant "fits today's safe-to-spend" answer, is the harness's (part D). */
object Tiers {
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
