package app.pennypulse.core.ai.privacy

import app.pennypulse.domain.money.Money
import java.math.BigDecimal

/**
 * People and goal amounts for the calls built on a [TokenTable] (understanding and explanation; the agent's own masking is in
 * [AgentPrivacy]). A person is a name Penny remembers, or one the text itself introduces as a friend or colleague. Nothing looser:
 * the understanding model still needs brands and ordinary words.
 */
object PeopleMasker {
    private val INTRODUCED = Regex(
        """(?i:\b(?:friend|colleague)) ([\p{Lu}][\p{L}\p{M}'’-]+)""",
    )

    /**
     * P18, DT-C12: who a debt is owed to ("borrowed from Asha", "owe Asha", "Asha se udhaar liya"). The person is named by the
     * debt itself, so the name is masked as a person even when Penny does not remember them and however it is cased: the words in the
     * message are never sent, and the counterparty is read back from the user's own words on the phone. A word that only says who in
     * general ("my", "bank") is not a name.
     */
    private const val NAME = """([\p{L}\p{M}'’-]{2,})"""
    private const val AMOUNT = """(?: ₹?\d[\d,.]*k?(?: rs| rupees| rupaye)?)?"""
    private val DEBT_AFTER_CUE = Regex(
        """(?i:\b(?:(?:borrowed|borrow|loan|lent|udhaar|udhar)$AMOUNT (?:from|by)|owed to|owe|उधार लिया)) $NAME""",
    )
    private val DEBT_BEFORE_CUE = Regex(
        """(?i:$NAME (?:se|ko|से|को)$AMOUNT (?:udhaar|udhar|loan|karz|qarz|lena|dena|liya|diya|उधार|कर्ज))""",
    )
    private val NOT_A_PERSON = setOf(
        "a", "an", "the", "my", "me", "you", "him", "her", "them", "some", "someone", "bank", "friend", "colleague", "mere", "mera", "meri", "apne",
        "ek", "kisi", "paise", "paisa", "app", "company", "office",
    )

    private fun debtNames(text: String): List<String> =
        (DEBT_AFTER_CUE.findAll(text) + DEBT_BEFORE_CUE.findAll(text)).map { it.groupValues[1] }.filter { it.lowercase() !in NOT_A_PERSON }.toList()

    fun names(text: String, identity: Identity): List<String> =
        (identity.people + INTRODUCED.findAll(text).map { it.groupValues[1] } + debtNames(text)).filter { it.length >= MIN_NAME }.distinct()
            .filterNot { name -> identity.names.any { it.equals(name, ignoreCase = true) } }

    fun mask(text: String, names: List<String>, identity: Identity, table: TokenTable): String {
        var masked = text
        for (name in names.sortedByDescending(String::length)) {
            val pattern = wordRegex(name)
            if (pattern.containsMatchIn(masked)) masked = pattern.replace(masked, table.put(PlaceholderType.PERSON, Held.Text(name)).token)
        }
        for (hit in privateSpans(masked, identity.privateAmounts).asReversed()) {
            masked = masked.replaceRange(hit, table.put(PlaceholderType.RESULT, Held.Text(masked.substring(hit))).token)
        }
        return masked
    }

    /** Where a private amount is written in [text], its currency mark included. Dates and placeholders are not read as numbers. */
    internal fun privateSpans(text: String, amounts: List<Money>): List<IntRange> {
        if (amounts.isEmpty()) return emptyList()
        val wanted = amounts.map { BigDecimal.valueOf(it.minor).abs().movePointLeft(2) }
        val readable = HIDDEN.replace(text) { " ".repeat(it.value.length) }
        return Numbers.find(readable).filter { found -> wanted.any { it.compareTo(found.value) == 0 } }.map { found ->
            val mark = CURRENCY.find(text.substring(0, found.range.first))
            (mark?.range?.first ?: found.range.first)..found.range.last
        }
    }

    private const val MIN_NAME = 2
    private val HIDDEN = Regex("""\b\d{4}-\d{2}-\d{2}\b|\{[^\}]*\}""")
    private val CURRENCY = Regex("""(?:₹|\brs\.?|\bINR)\s*$""", RegexOption.IGNORE_CASE)
}
