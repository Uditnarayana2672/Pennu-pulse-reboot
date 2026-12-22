package app.pennypulse.core.ailocal

import app.pennypulse.core.ai.prepare.LogLine
import app.pennypulse.domain.ai.AccountChoice
import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.AskBack
import app.pennypulse.domain.ai.AskReply
import app.pennypulse.domain.ai.AskTemplate
import app.pennypulse.domain.ai.CategoryChoice
import app.pennypulse.domain.ai.Confidence
import app.pennypulse.domain.ai.DateChoice
import app.pennypulse.domain.ai.Direction
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.Understanding

/**
 * When a local answer is sure enough (LLD 21 §5.3). In thousandths; they become config once a trained model is tuned on the test set.
 * Below [intent] a part is UNCLEAR; below [amount] or [direction] the amount is left empty and Penny asks (H10); below [workflow]
 * the question is "none fits".
 */
data class LocalThresholds(val intent: Int = 600, val amount: Int = 700, val direction: Int = 700, val workflow: Int = 500)

/**
 * The local adapter of the [app.pennypulse.domain.ai.Understander] port (S7-C7, LLD 21 §5.3, §5.6): Laya's two passes over the
 * runtime port, as a skeleton that runs whatever model is loaded.
 *
 * - Pass A asks, for every gap between words, whether a new part starts there; then the intent of each part.
 * - Pass B asks only the questions each part's intent needs, all parts in one batch, with options the phone supplies: for a LOG,
 *   direction, amount (its candidates + none + not paid), category, account and date; for a QUESTION, the workflow shortlist and
 *   whether it is a simple read. Intents whose pass B is not written yet (setup, edit, settings, navigation...) come back UNCLEAR,
 *   so the local-first factory hands them to the cloud when the plan allows.
 *
 * It returns ids and word ranges only, with the confidence of every answer; the validator after it is the same as for the cloud.
 */
class LocalUnderstander(private val model: LoadedModel, private val thresholds: LocalThresholds = LocalThresholds()) {
    suspend fun understand(input: PreparedInput): Understanding {
        val n = input.words.size
        if (n == 0) return Understanding(emptyList(), modelId())
        val state = state(input)
        val confidence = linkedMapOf<String, Confidence>()

        // Pass A, step 1: where the parts start.
        val gaps = (1 until n).map { i -> Question("cut_before[$i]", "${input.words[i - 1].text} | ${input.words[i].text}", YES_NO) }
        val cuts = if (gaps.isEmpty()) emptyList() else model.answer(state, gaps)
        val starts = listOf(0) + gaps.indices.filter { cuts.getOrNull(it)?.index == 1 }.map { it + 1 }
        val parts = starts.mapIndexed { i, from -> from until (starts.getOrNull(i + 1) ?: n) }

        // Pass A, step 2: the intent of each part.
        val intents = model.answer(
            state,
            parts.mapIndexed { s, r -> Question("intent[$s:${r.first}-${r.last}]", text(input, r), INTENTS) },
        )
        val kinds = parts.indices.map { s ->
            val c = intents.getOrNull(s)
            confidence["intent[$s]"] = c?.confidence ?: Confidence(0)
            val picked = c?.let { Intent.parse(INTENTS[it.index].id) } ?: Intent.UNCLEAR
            if ((c?.confidence?.permille ?: 0) < thresholds.intent) Intent.UNCLEAR else picked
        }

        // Pass B, step 1: the direction of each entry, so an expense is only ever offered expense categories.
        val byId = linkedMapOf<String, Pair<Question, Choice?>>()
        suspend fun ask(questions: List<Question>) {
            if (questions.isEmpty()) return
            val answers = model.answer(state, questions)
            questions.forEachIndexed { i, q -> byId[q.id] = q to answers.getOrNull(i) }
        }
        ask(parts.indices.filter { kinds[it] == Intent.LOG }.map { Question("direction[$it]", text(input, parts[it]), DIRECTIONS) })

        // Pass B, step 2: the other fields each intent needs, every part in one batch.
        ask(
            parts.indices.flatMap { s ->
                val income = byId["direction[$s]"]?.let { (q, c) -> q.options.getOrNull(c?.index ?: -1)?.id == "income" } == true
                passB(s, kinds[s], parts[s], input, income)
            },
        )
        byId.forEach { (id, qa) -> qa.second?.let { confidence[id] = it.confidence } }

        val segments = parts.indices.map { s -> segment(s, kinds[s], parts[s], byId, input) }
        return Understanding(segments, modelId(), confidence)
    }

    private fun modelId() = "$LOCAL_PREFIX${model.id}"

    private fun passB(
        s: Int,
        intent: Intent,
        r: IntRange,
        input: PreparedInput,
        income: Boolean,
    ): List<Question> {
        val ctx = text(input, r)
        return when (intent) {
            Intent.LOG -> listOfNotNull(
                Question(
                    "amount[$s]",
                    ctx,
                    input.amounts.filter { it.words.first in r }.map { a -> Option(a.id, text(input, a.words)) } + Option(NONE, "none") +
                        Option(NOT_PAID, "not paid"),
                ),
                Question(
                    "category[$s]",
                    categoryWords(input, r, income).joinToString(" ") { input.words[it].text },
                    input.categories.filter { !it.archived && it.income == income }.map { Option(it.id, it.name) } + Option(NONE, "none"),
                ).takeIf { taught(input, r, income) == null },
                Question(
                    "date[$s]",
                    ctx,
                    input.dates.filter {
                        it.words.first in r
                    }.map { Option(it.id, text(input, it.words)) } + Option(NOT_SAID, "not said"),
                ),
            )
            Intent.QUESTION -> listOf(
                Question("workflow[$s]", ctx, input.workflows.map { Option(it.id, it.id) } + Option(NONE, "none fits")),
                Question("simple_read[$s]", ctx, YES_NO),
            )
            else -> emptyList()
        }
    }

    private fun segment(
        s: Int,
        intent: Intent,
        r: IntRange,
        answers: Map<String, Pair<Question, Choice?>>,
        input: PreparedInput,
    ): Segment {
        val pick = { name: String ->
            answers["$name[$s]"]?.let { (q, c) -> q.options.getOrNull(c?.index ?: -1) to (c?.confidence?.permille ?: 0) } ?: (null to 0)
        }
        return when (intent) {
            Intent.LOG -> log(r, pick, input)
            Intent.QUESTION -> {
                val (workflow, sure) = pick("workflow")
                val id = workflow?.id?.takeIf { it != NONE && sure >= thresholds.workflow }
                Segment(r, Intent.QUESTION, SegmentFields.Question(id, simpleRead = pick("simple_read").first?.id == "yes"))
            }
            Intent.ANSWER_TO_ASK -> Segment(r, intent, SegmentFields.AnswerToAsk(AskReply.RESTATED))
            Intent.UNDO, Intent.CHITCHAT, Intent.NOT_A_LOG -> Segment(r, intent, SegmentFields.None)
            else -> Segment(r, Intent.UNCLEAR, SegmentFields.None)
        }
    }

    private fun log(
        r: IntRange,
        pick: (String) -> Pair<Option?, Int>,
        input: PreparedInput,
    ): Segment {
        val (dir, dirSure) = pick("direction")
        val (amount, amountSure) = pick("amount")
        val sure = amountSure >= thresholds.amount && dirSure >= thresholds.direction
        val choice = when (amount?.id) {
            null, NONE -> AmountChoice.NoneSaid
            NOT_PAID -> AmountChoice.NotPaid
            else -> if (sure) AmountChoice.Candidate(amount.id) else AmountChoice.NoneSaid
        }
        // Money is never guessed: an unsure amount stays empty and Penny asks (H10).
        val template = when {
            choice == AmountChoice.NotPaid -> AskTemplate.ASK_PAID_AMOUNT
            choice != AmountChoice.NoneSaid -> null
            amount == null || amount.id == NONE -> AskTemplate.ASK_MISSING_AMOUNT
            else -> AskTemplate.ASK_WHICH_AMOUNT
        }
        val direction = Direction.entries.firstOrNull { it.name.lowercase() == dir?.id } ?: Direction.EXPENSE
        val categoryId = taught(input, r, direction == Direction.INCOME) ?: pick("category").first?.id?.takeIf { it != NONE }
        val category = categoryId?.let { CategoryChoice.Existing(it) } ?: CategoryChoice.NoneFits
        // Names are matched by code, not guessed: an account is either said or it isn't.
        val account = LogLine.account(input, r)
        val date = pick("date").first?.id?.takeIf { it != NOT_SAID }?.let { DateChoice.Candidate(it) } ?: DateChoice.NotSaid
        val fields = SegmentFields.Log(
            direction,
            choice,
            category,
            account?.let { AccountChoice.Existing(it.id) } ?: AccountChoice.NotSaid,
            date = date,
            noteWords = LogLine.noteWords(input, r, amount?.id, account?.id),
        )
        return Segment(r, Intent.LOG, fields, template?.let { AskBack(it, r.first..r.first) })
    }

    /** The category this person's own words already go in: what they taught Penny or how they filed the same word before. */
    private fun taught(
        input: PreparedInput,
        r: IntRange,
        income: Boolean,
    ): String? {
        val said = categoryWords(input, r, income).map { input.words[it].text.lowercase() }.toSet()
        val usable = input.categories.filter { !it.archived && it.income == income }.map { it.id }.toSet()
        return input.learned.firstOrNull { it.targetId in usable && it.word.lowercase() in said }?.targetId
    }

    /**
     * The words that may say what it was for. The account's name is not one of them: "noodles 125 hdfc" is food, even with a category
     * called "HDFC Bank EMI". It counts only when the rest of the line names that category too ("hdfc emi 8500").
     */
    private fun categoryWords(
        input: PreparedInput,
        r: IntRange,
        income: Boolean,
    ): List<Int> {
        val account = LogLine.account(input, r)?.words.orEmpty().toSet()
        val rest = r.filter { it !in account }
        if (account.isEmpty()) return rest
        val key = { i: Int -> RuleModel.stem(input.words[i].text.lowercase()) }
        val byAccount = account.map(key).toSet()
        val byRest = rest.map(key).toSet()
        val both = input.categories.any { c ->
            val name = RuleModel.labelWords(c.name)
            !c.archived && c.income == income && name.any { it in byAccount } && name.any { it in byRest && it !in byAccount }
        }
        return if (both) r.toList() else rest
    }

    private fun text(
        input: PreparedInput,
        r: IntRange,
    ): String = r.mapNotNull { input.words.getOrNull(it)?.text }.joinToString(" ")

    companion object {
        /** The trace names the adapter by this prefix: "local model · rules-0.1" on a "This phone" step. */
        const val LOCAL_PREFIX = "local model · "
        private const val NONE = "none"
        private const val NOT_SAID = "not_said"
        private const val NOT_PAID = "not_paid"
        private val YES_NO = listOf(Option("no", "no"), Option("yes", "yes"))
        private val INTENTS = Intent.entries.map { Option(it.stored, it.stored) }
        private val DIRECTIONS = Direction.entries.map { Option(it.name.lowercase(), it.name.lowercase()) }

        /** What a model reads: language, words by index, and where amount and date candidates sit (values never; the phone has them). */
        fun state(input: PreparedInput): String =
            buildString {
                input.pendingAsk?.let {
                    appendLine("pending_ask ${it.agentKind ?: it.template.name} ${it.question.orEmpty()} ${it.candidateIds.joinToString()}")
                }
                appendLine("lang ${input.language.stored}")
                input.words.forEachIndexed { i, w -> appendLine("w $i ${w.text}") }
                input.amounts.forEach { appendLine("a ${it.id} ${it.words.first} ${it.words.last}") }
                input.dates.forEach { appendLine("d ${it.id} ${it.words.first} ${it.words.last}") }
            }
    }
}
