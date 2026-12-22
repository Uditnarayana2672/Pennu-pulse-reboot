package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ai.prepare.FrameParser
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.PreparedInput

object AskResolver {
    private val CARD_REPLIES = listOf("cuts:", "skip:", "form:", "facts:", "choice:")

    private const val ANY_PERIOD = "period"
    private const val MAX_DAY = 31

    enum class Outcome { ANSWER, NEW_REQUEST, BOTH, UNCLEAR }

    fun classify(intents: List<Intent>): Outcome {
        val answer = Intent.ANSWER_TO_ASK in intents
        val newRequest = intents.any { it != Intent.ANSWER_TO_ASK && it != Intent.UNCLEAR }
        return when {
            answer && newRequest -> Outcome.BOTH
            answer -> Outcome.ANSWER
            newRequest -> Outcome.NEW_REQUEST
            else -> Outcome.UNCLEAR
        }
    }

    private const val AFFORD_MULTI = "afford_multi"
    private val ALL = setOf("both", "all", "all of them", "any", "any of them", "sab", "sabhi", "dono", "teeno", "सब", "दोनों", "सभी", "तीनों")
    private val SPLIT = Regex("""\s*(?:,|&|\band\b|\baur\b|\bor\b|\bya\b|और|या)\s*""", RegexOption.IGNORE_CASE)

    /** "wait and emi", "1, 2", "both": several options of an affordability multi-select ask (AF-E61), as their values joined by commas. */
    private fun several(ask: TurnAction.Ask, value: String): String? {
        if (value in ALL) return ask.options.map { it.value }.filter { it != "any" }.joinToString(",")
        val picked = value.split(SPLIT).filter { it.isNotBlank() }.map { token ->
            ask.options.firstOrNull { it.label.equals(token, true) || it.value.equals(token, true) }?.value
                ?: token.toIntOrNull()?.let { ask.options.getOrNull(it - 1)?.value }
        }
        return picked.takeIf { it.isNotEmpty() && it.none { v -> v == null } }?.filterNotNull()?.distinct()?.joinToString(",")
    }

    fun option(ask: TurnAction.Ask, text: String): String? {
        // A card's own reply ("cuts:…", "form:…", "skip:") is read by the dialogue, not matched against options: cards list none.
        if (ask.sheet?.needsCard == true && CARD_REPLIES.any { text.startsWith(it) }) return text
        val value = text.trim().lowercase()
        if (ask.kind == AFFORD_MULTI) return several(ask, value)
        ask.options.firstOrNull { it.label.equals(value, true) || it.value.equals(value, true) }?.let { return it.value }
        val ordinal = value.toIntOrNull() ?: listOf("first", "second", "third", "fourth").indexOf(value).plus(1)
        ask.options.getOrNull(ordinal - 1)?.let { return it.value }
        if ((value == "both" && ask.options.size == 2) || (value == "all three" && ask.options.size == 3)) {
            return ask.options.joinToString(", ") { it.value }
        }
        return null
    }

    fun parse(ask: TurnAction.Ask, input: PreparedInput): String? {
        val text = input.text.trim()
        val whole = input.words.indices
        val fits = when (ask.kind.lowercase()) {
            "income_amount", "amount", "unlogged_spend" -> input.amounts.any { it.words == whole }
            "which_period", "period", "date" -> input.dateRanges.any { it.words == whole } || input.dates.any { it.words == whole }
            "confirm_assumption" -> text.lowercase() in setOf("yes", "no", "haan", "nahi", "हाँ", "नहीं")
            "which_category", "category" -> input.categories.any { !it.archived && it.name.equals(text, true) }
            "which_account", "account" -> input.accounts.any { it.name.equals(text, true) }
            "afford_amount" -> input.amounts.any { it.words == whole && !it.computed }
            "afford_date" -> input.dates.any { it.words == whole }
            "afford_day" -> text.toIntOrNull() in 1..MAX_DAY
            "afford_number" -> text.toIntOrNull() != null
            "afford_percent" -> text.removeSuffix("%").trim().toDoubleOrNull() != null
            SpendChoiceTexts.CHOICE_KIND -> SpendAskReply.choice(text, ANY_PERIOD) != null
            // A short phrase that is no question, amount or spending request is the name.
            SpendChoiceTexts.NAME_KIND -> input.amounts.isEmpty() &&
                '?' !in text &&
                FrameParser.parse(input) == null &&
                SpendAskReply.words(text) in 1..SpendAskReply.NAME_WORDS
            else -> false
        }
        return text.takeIf { fits }
    }
}
