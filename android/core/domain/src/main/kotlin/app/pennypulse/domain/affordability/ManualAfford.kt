package app.pennypulse.domain.affordability

import java.time.LocalDate

/**
 * What the manual "Can I afford?" sheet collects (LLD 24 AF17): the amount, by when (optional), and an EMI offer when there is one (the
 * months and the monthly payment). Money is minor units. It is a form, not a message: nothing is read from words, so nothing is guessed.
 */
data class AffordForm(val amountMinor: Long, val by: LocalDate? = null, val offerMonths: Int? = null, val offerMonthlyMinor: Long? = null)

/** The sheet's fields to a case for the same engine the chat uses; null when the form is not a request yet (no amount, or a half-filled offer). */
object ManualAfford {
    fun case(
        form: AffordForm,
        today: LocalDate,
    ): AffordCase? {
        if (form.amountMinor <= 0) return null
        val months = form.offerMonths
        val monthly = form.offerMonthlyMinor
        // An offer needs both numbers, or neither.
        if ((months == null) != (monthly == null)) return null
        val offer = if (months != null && monthly != null) {
            if (months !in 1..EmiOffer.MAX_MONTHS || monthly <= 0) return null
            EmiOffer("o1", months, monthlyMinor = monthly)
        } else {
            null
        }
        val draft = RequestDraft(
            amounts = listOf(AmountMention(form.amountMinor)),
            deadline = form.by?.let { DeadlineMention(it) },
            strength = if (offer != null) PaymentStrength.EMI_CONSIDERING else PaymentStrength.NONE,
            offers = listOfNotNull(offer),
        )
        val ready = RequestNormaliser.normalise(draft, today, today) as? Normalised.Ready ?: return null
        return AffordCase(ready.request)
    }

    /** "₹1,25,000" or "1250.50" in minor units; null when it is not a positive amount with at most two decimals. */
    fun amount(text: String): Long? {
        val clean = text.filter { it.isDigit() || it == '.' }
        if (clean.isEmpty() || clean.count { it == '.' } > 1) return null
        val whole = clean.substringBefore('.')
        val fraction = clean.substringAfter('.', "")
        if (whole.isEmpty() || whole.length > MAX_DIGITS || fraction.length > 2) return null
        return (whole + fraction.padEnd(2, '0')).toLongOrNull()?.takeIf { it > 0 }
    }

    /** "2026-01-12", "12-1-2026", "12/1/26", or "12-1" (this year, or next when that day has passed); null when it is not a day on or after [today]. */
    fun day(
        text: String,
        today: LocalDate,
    ): LocalDate? {
        val parts = text.trim().split('-', '/', '.').map { it.trim() }
        if (parts.any { it.isEmpty() || !it.all(Char::isDigit) }) return null
        val date = runCatching {
            when {
                parts.size == 3 && parts[0].length == 4 -> LocalDate.of(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
                parts.size == 3 -> LocalDate.of(parts[2].toInt().let { if (it < 100) it + 2000 else it }, parts[1].toInt(), parts[0].toInt())
                parts.size == 2 -> LocalDate.of(today.year, parts[1].toInt(), parts[0].toInt()).let { if (it < today) it.plusYears(1) else it }
                else -> null
            }
        }.getOrNull()
        return date?.takeIf { it >= today }
    }

    private const val MAX_DIGITS = 12
}
