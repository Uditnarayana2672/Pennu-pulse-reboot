package app.pennypulse.domain.affordability

import app.pennypulse.domain.model.Bucket
import java.time.LocalDate

/** One amount found in the message: "45k" is 4,500,000 minor; "40-50k" has [upToMinor]; the "2k" of "45k + 2k delivery" [addsToPrevious]. */
data class AmountMention(val minor: Long, val upToMinor: Long? = null, val approximate: Boolean = false, val addsToPrevious: Boolean = false)

/** How firmly the message talks about EMI (AF22). */
enum class PaymentStrength { NONE, EMI_CONSIDERING, EMI_ONLY, EMI_EXCLUDED }

data class DeadlineMention(val date: LocalDate? = null, val thisMonth: Boolean = false)

/**
 * What the understanding step found in the message (N1), in plain data. The normaliser turns it into an [AffordRequest]; the language
 * work (words to amounts and dates) is done before it, so everything here is deterministic.
 */
data class RequestDraft(
    val amounts: List<AmountMention> = emptyList(),
    /** "$500": no live rates on the phone, so the rupee amount is asked (AF-E03). */
    val foreignCurrency: Boolean = false,
    val deadline: DeadlineMention? = null,
    val itemWords: String? = null,
    val categoryId: String? = null,
    /** The category's bucket; unknown means WANTS (safer). */
    val bucket: Bucket? = null,
    val itemKind: ItemKind = ItemKind.UNKNOWN,
    val type: RequestType = RequestType.PURCHASE,
    val recurringEvery: Cadence? = null,
    val strength: PaymentStrength = PaymentStrength.NONE,
    /** A saved payment preference; an explicit statement in the message always beats it (AF-E85). */
    val savedMethods: Set<Method>? = null,
    val offers: List<EmiOffer> = emptyList(),
    val partialAllowed: Tri = Tri.UNKNOWN,
    val priceLater: Long? = null,
    val mode: Mode = Mode.INTERACTIVE,
    val loan: LoanTerms? = null,
)

sealed interface Normalised {
    data class Ready(val request: AffordRequest, val assumptions: List<Assumption>) : Normalised

    /** No amount in the message or the session: ask A1 (AF-E01). */
    data object NeedsAmount : Normalised

    /** A foreign-currency amount: ask for the rupee amount (AF-E03). */
    data object NeedsRupeeAmount : Normalised
}

/** N2, the domain side: a [RequestDraft] to an [AffordRequest] with the assumptions made on the way. */
object RequestNormaliser {
    fun normalise(
        draft: RequestDraft,
        today: LocalDate,
        periodEnd: LocalDate,
    ): Normalised {
        if (draft.foreignCurrency) return Normalised.NeedsRupeeAmount
        val assumptions = mutableListOf<Assumption>()
        val amount = amount(draft.amounts, assumptions) ?: return Normalised.NeedsAmount
        val deadline = deadline(draft.deadline, today, periodEnd, assumptions)
        val partial = draft.type in OptionGenerator.PARTIAL_TYPES
        val request = AffordRequest(
            amount = amount,
            itemWords = draft.itemWords,
            categoryId = draft.categoryId,
            bucket = draft.bucket ?: Bucket.WANTS,
            itemKind = draft.itemKind,
            type = if (draft.recurringEvery != null) RequestType.RECURRING else draft.type,
            recurringEvery = draft.recurringEvery,
            deadline = deadline,
            priceLater = draft.priceLater,
            offers = draft.offers,
            partialAllowed = draft.partialAllowed,
            // A loan is paid in instalments: unless the message says otherwise it is the only way asked about.
            methodsAccepted = methodsAccepted(
                if (draft.loan != null && draft.strength == PaymentStrength.NONE) PaymentStrength.EMI_ONLY else draft.strength,
                partial,
                draft.savedMethods,
            ),
            mode = draft.mode,
            loan = draft.loan,
        )
        return Normalised.Ready(request, assumptions)
    }

    /**
     * The amount: the first main amount (a range gives its upper bound, the safer one), plus any amount joined to it with "+" or "and"
     * ("45k + 2k delivery" is 47,000). Null when there is none.
     */
    fun amount(
        mentions: List<AmountMention>,
        assumptions: MutableList<Assumption> = mutableListOf(),
    ): Long? {
        val main = mentions.firstOrNull { !it.addsToPrevious } ?: return null
        val joined = mentions.dropWhile { !it.addsToPrevious }.filter { it.addsToPrevious }
        if (main.upToMinor != null) assumptions += Assumption(AssumptionCode.RANGE_UPPER_BOUND)
        if (main.approximate) assumptions += Assumption(AssumptionCode.APPROXIMATE_AMOUNT)
        return (main.upToMinor ?: main.minor) + joined.sumOf { it.minor }
    }

    /** A date in the past is today, said out loud; "this month" is the end of the current budget period (N2). */
    fun deadline(
        mention: DeadlineMention?,
        today: LocalDate,
        periodEnd: LocalDate,
        assumptions: MutableList<Assumption> = mutableListOf(),
    ): LocalDate? {
        mention ?: return null
        val date = mention.date ?: return if (mention.thisMonth) periodEnd else null
        if (date.isBefore(today)) {
            assumptions += Assumption(AssumptionCode.DEADLINE_IN_PAST)
            return today
        }
        return date
    }

    /** AF22: the message's strength, else a saved preference, else unknown (null). The message always wins. */
    fun methodsAccepted(
        strength: PaymentStrength,
        partialEligible: Boolean,
        saved: Set<Method>?,
    ): Set<Method>? {
        val partial = if (partialEligible) setOf(Method.PARTIAL) else emptySet()
        return when (strength) {
            PaymentStrength.NONE -> saved
            PaymentStrength.EMI_CONSIDERING -> setOf(Method.FULL_NOW, Method.WAIT_FULL, Method.EMI_OFFER) + partial
            PaymentStrength.EMI_ONLY -> setOf(Method.EMI_OFFER)
            PaymentStrength.EMI_EXCLUDED -> setOf(Method.FULL_NOW, Method.WAIT_FULL) + partial
        }
    }
}
