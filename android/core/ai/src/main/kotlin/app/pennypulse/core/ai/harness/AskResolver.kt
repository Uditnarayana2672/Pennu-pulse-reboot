package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ai.prepare.FrameParser
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.PreparedInput

object AskResolver {
    private const val ANY_PERIOD = "period"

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

    fun option(ask: TurnAction.Ask, text: String): String? {
        val value = text.trim().lowercase()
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
