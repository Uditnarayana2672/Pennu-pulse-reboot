package app.pennypulse.core.ai.tools

import app.pennypulse.core.actions.affordability.AffordQuery
import app.pennypulse.core.actions.affordability.ScenarioChange
import app.pennypulse.domain.affordability.AmountMention
import app.pennypulse.domain.affordability.DeadlineMention
import app.pennypulse.domain.affordability.EmiOffer
import app.pennypulse.domain.affordability.ItemKind
import app.pennypulse.domain.affordability.LoanTerms
import app.pennypulse.domain.affordability.Normalised
import app.pennypulse.domain.affordability.OfferType
import app.pennypulse.domain.affordability.PaidBy
import app.pennypulse.domain.affordability.PaymentStrength
import app.pennypulse.domain.affordability.RequestDraft
import app.pennypulse.domain.affordability.RequestNormaliser
import app.pennypulse.domain.affordability.RequestType
import app.pennypulse.domain.affordability.Tri
import app.pennypulse.domain.port.LedgerReader

/** The request a skill call describes: the normaliser (N2) turns the arguments into an [app.pennypulse.domain.affordability.AffordRequest]. */
internal suspend fun Arguments.affordQuery(
    ledger: LedgerReader,
    scenario: Boolean,
): AffordQuery {
    val today = input.prepared.today
    val periodEnd = ledger.history().periods.firstOrNull { today in it }?.endsOn ?: today.withDayOfMonth(today.lengthOfMonth())
    val draft = RequestDraft(
        amounts = listOf(AmountMention(requireAmount("amount"))),
        deadline = deadline(),
        itemWords = text("item"),
        itemKind = enumOr("item_kind", ItemKind.UNKNOWN),
        type = enumOr("type", RequestType.PURCHASE),
        strength = when (text("emi")) {
            "considering" -> PaymentStrength.EMI_CONSIDERING
            "only" -> PaymentStrength.EMI_ONLY
            "excluded" -> PaymentStrength.EMI_EXCLUDED
            else -> PaymentStrength.NONE
        },
        partialAllowed = when (text("partial")) {
            "yes" -> Tri.YES
            "no" -> Tri.NO
            else -> Tri.UNKNOWN
        },
        offers = listOfNotNull(offer()),
        loan = loan(),
    )
    val ready = RequestNormaliser.normalise(draft, today, periodEnd) as? Normalised.Ready ?: throw BadArg("amount")
    return AffordQuery(ready.request, if (scenario) change() else null, input.afford)
}

private fun Arguments.optInt(key: String): Int = text(key)?.toIntOrNull() ?: 0

private fun Arguments.requireAmount(key: String): Long = amount(key)?.minor?.takeIf { it > 0 } ?: throw BadArg(key)

private fun Arguments.deadline(): DeadlineMention? = when (val value = text("deadline")) {
    null -> null
    "this_month" -> DeadlineMention(thisMonth = true)
    else -> DeadlineMention(singleDay("deadline") ?: throw BadArg("deadline"))
}

private inline fun <reified T : Enum<T>> Arguments.enumOr(
    key: String,
    default: T,
): T = text(key)?.let { value -> enumValues<T>().firstOrNull { it.name.equals(value, ignoreCase = true) } ?: throw BadArg(key) } ?: default

private fun Arguments.offer(): EmiOffer? {
    val months = optInt("emi_months").takeIf { it > 0 } ?: return null
    return try {
        EmiOffer(
            id = "o1",
            months = months,
            monthlyMinor = amount("emi_amount")?.minor,
            downPaymentMinor = amount("emi_down")?.minor ?: 0L,
            firstEmiOn = singleDay("emi_first"),
            rateBps = optInt("emi_rate_bps").takeIf { it > 0 },
            type = text("emi_type")?.let { enumOr("emi_type", OfferType.UNKNOWN) } ?: OfferType.UNKNOWN,
            paidBy = text("emi_paid_by")?.let { enumOr("emi_paid_by", PaidBy.UNKNOWN) } ?: PaidBy.UNKNOWN,
            feeMinor = amount("emi_fee")?.minor,
        )
    } catch (_: IllegalArgumentException) {
        throw BadArg("emi_months")
    }
}

private fun Arguments.loan(): LoanTerms? {
    val months = optInt("loan_months").takeIf { it > 0 } ?: return null
    return try {
        LoanTerms(
            rateBps = optInt("loan_rate_bps"),
            months = months,
            downPaymentMinor = amount("loan_down")?.minor ?: 0L,
            startsOn = singleDay("loan_starts"),
            floating = text("loan_floating")?.toBooleanStrictOrNull() ?: false,
        )
    } catch (_: IllegalArgumentException) {
        throw BadArg("loan_months")
    }
}

private fun Arguments.change(): ScenarioChange = ScenarioChange(
    waitUntil = singleDay("wait_until"),
    extraIncome = amount("extra_income")?.minor,
    extraIncomeOn = singleDay("extra_income_on"),
    months = optInt("months").takeIf { it > 0 },
    downPaymentMinor = amount("down_payment")?.minor,
)
