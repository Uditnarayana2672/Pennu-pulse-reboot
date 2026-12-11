package app.pennypulse.domain.affordability

/**
 * N21: among options that are safe and eligible, the hackathon order: completes by the deadline; needs no spending changes; lowest total
 * paid; starts earlier; fewer payments; passes the stress test; then a fixed method order and the lowest offer id, so ties are always
 * broken the same way (AF-C4). Among plans that meet the deadline, USE_CUSHION ranks after every plan that keeps the cushion and a
 * conditional option (seller "Not sure") after a sure one (AF-E45). The envelope and the fallback are never ranked.
 */
internal object Ranker {
    private val METHOD_ORDER = listOf(Method.FULL_NOW, Method.WAIT_FULL, Method.PARTIAL, Method.EMI_OFFER, Method.CARD_FLOAT, Method.CUTS, Method.USE_CUSHION)

    val order: Comparator<PlanOption> =
        compareBy<PlanOption>({ !it.meetsDeadline }, { it.usesCushion }, { it.conditional }, { it.cuts.isNotEmpty() }, { it.totalPaid })
            .thenBy { it.firstPaymentDate }
            .thenBy { it.payments.size }
            .thenBy { it.tight }
            .thenBy { METHOD_ORDER.indexOf(it.method) }
            .thenBy { it.offerId ?: "" }

    fun rank(options: List<PlanOption>): List<PlanOption> = options.filter { it.recommendable }.sortedWith(order)
}
