package app.pennypulse.core.ailocal

import app.pennypulse.domain.ai.Confidence

/** Port: a small text model on the phone (Qwen2.5-0.5B-Instruct via MediaPipe in :app). One prompt in, its whole reply out. */
interface TextGenerator : AutoCloseable {
    suspend fun generate(prompt: String): String
}

/**
 * The local text model (Charan's home, 19 Dec 2026): the rules answer every question, and the small model is asked only which category
 * fits when the rules don't know. Measured on 22 Dec 2026 on 30 everyday lines, Qwen 0.5B picked the right category 3 times by option
 * number and 9 times by name, so it is asked for a name, one line at a time, and its pick is only ever a guess ([MODEL]): the note box
 * asks Penny cloud first and sends a guess to review. A reply that is not one of the names leaves the rules' answer.
 */
class LlmModel(override val id: String, private val generator: TextGenerator, private val rules: LoadedModel = RuleModel("rules")) : LoadedModel {
    override suspend fun answer(
        state: String,
        questions: List<Question>,
    ): List<Choice> =
        rules.answer(state, questions).mapIndexed { i, rule ->
            val q = questions[i]
            if (q.id.substringBefore('[') != CATEGORY || rule.confidence.permille >= ASK_BELOW) return@mapIndexed rule
            val named = pick(generator.generate(prompt(q)), q.options) ?: return@mapIndexed rule
            Choice(named, Confidence(MODEL))
        }

    override fun close() = generator.close()

    companion object {
        private const val CATEGORY = "category"

        /** The rules' "likely" (a kind of thing) and above stand; only an unsure rule answer goes to the model. */
        const val ASK_BELOW = 700

        /** At or above every [LocalThresholds] bar, under the rules' "sure". */
        const val MODEL = 750

        internal fun prompt(q: Question): String {
            val names = q.options.filter { it.id != NONE }.joinToString(", ") { it.label }
            val thing = q.context.split(' ').filter { w -> w.none(Char::isDigit) }.joinToString(" ")
            return "You sort personal expenses in India into categories. Reply with one category name from the list and nothing else.\n\n" +
                "Categories: $names\n\nExpense: $thing\nCategory:"
        }

        /** The option whose name the reply is (its first line, in any case); the longest when one name holds another. */
        internal fun pick(
            reply: String,
            options: List<Option>,
        ): Int? {
            val said = reply.trim().lineSequence().firstOrNull().orEmpty().trim(' ', '.', '"', '*').lowercase()
            return options.indices.filter { options[it].id != NONE && options[it].label.lowercase() == said }.maxByOrNull { options[it].label.length }
        }

        private const val NONE = "none"
    }
}
