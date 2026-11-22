package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.harness.ConversationState.RowAsk
import app.pennypulse.domain.ai.AskReply
import app.pennypulse.domain.ai.AskTemplate
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter

/**
 * Ask-backs (H10, LLD 21 §9): a fixed question per template and language with one slot word from the user's text, asked only about
 * money. At most two asks per row; the second is chips only. Amounts in the text and chips are the preparer's candidates, formatted
 * by code.
 */
object AskBack {
    /** What a reply did to the row. */
    sealed interface Outcome {
        data class Filled(val amount: Money) : Outcome

        data object NotPaid : Outcome

        /** Ask once more, chips only. */
        data object AskAgain : Outcome

        /** No more questions: the row stays grey in the form (§9.2). */
        data object Parked : Outcome
    }

    fun card(
        ask: RowAsk,
        texts: Texts = Texts(),
    ): AskCard {
        val lang = ask.language
        val money = ask.candidates.map(MoneyFormatter::format)
        if (ask.asked >= 1) {
            val chips =
                ask.candidates.map { Chip(texts.chip(lang, HarnessTexts.Chip.PAID, mapOf("a" to MoneyFormatter.format(it))), ChipAction.Paid(it)) } +
                    Chip(texts.chip(lang, HarnessTexts.Chip.PAID_DIFFERENT), ChipAction.PaidDifferent) +
                    Chip(texts.chip(lang, HarnessTexts.Chip.NOT_PAID), ChipAction.NotPaid)
            return AskCard(ask.batchId, ask.rowId, null, chips, second = true)
        }
        val slots = mapOf(
            "item" to ask.item,
            "a" to money.getOrElse(0) { "" },
            "b" to money.getOrElse(1) { "" },
            "price" to money.getOrElse(0) { "" },
        )
        val chips = when (ask.template) {
            AskTemplate.ASK_WHICH_ENTRY -> emptyList()
            else -> ask.candidates.map { Chip(MoneyFormatter.format(it), ChipAction.Paid(it)) }
        }
        return AskCard(ask.batchId, ask.rowId, texts.ask(lang, ask.template, slots), chips, second = false)
    }

    /** §9.2's table. [amount] is the value of the reply's amount candidate, when it named one. */
    fun resolve(
        reply: AskReply,
        amount: Money?,
        ask: RowAsk,
    ): Outcome =
        when (reply) {
            AskReply.AMOUNT -> amount?.let(Outcome::Filled) ?: again(ask)
            AskReply.PAID_AS_ASKED -> amount?.let(Outcome::Filled) ?: ask.candidates.singleOrNull()?.let(Outcome::Filled) ?: again(ask)
            AskReply.NOT_PAID -> Outcome.NotPaid
            AskReply.DEFER -> Outcome.Parked
            AskReply.RESTATED -> again(ask)
        }

    private fun again(ask: RowAsk): Outcome = if (ask.asked < ConversationState.MAX_ASKS) Outcome.AskAgain else Outcome.Parked
}
