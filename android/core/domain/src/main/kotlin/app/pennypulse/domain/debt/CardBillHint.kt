package app.pennypulse.domain.debt

/**
 * P18: a name that looks like a credit card bill. Cards work better as an account, because paying the bill is a transfer and spends
 * are not counted twice. Only a hint: the user can still save it. The phrases are the ones people actually type, in English, Latin
 * Hindi and Devanagari; there is no category-name normaliser to lean on.
 */
object CardBillHint {
    private val phrases = listOf(
        "credit card", "creditcard", "card bill", "cc bill", "cc payment", "card payment", "card ka bill", "cc ka bill",
        "क्रेडिट कार्ड", "कार्ड बिल", "कार्ड का बिल",
    )

    fun looksLikeCardBill(name: String): Boolean {
        val text = name.lowercase().replace(Regex("\\s+"), " ").trim()
        return phrases.any { text.contains(it) }
    }
}
