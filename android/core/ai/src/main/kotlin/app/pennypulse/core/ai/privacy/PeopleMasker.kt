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

    fun names(text: String, identity: Identity): List<String> =
        (identity.people + INTRODUCED.findAll(text).map { it.groupValues[1] }).filter { it.length >= MIN_NAME }.distinct()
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
