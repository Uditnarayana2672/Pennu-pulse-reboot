package app.pennypulse.core.aicloud

import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.harness.RunTrace
import app.pennypulse.core.ai.harness.StepName
import app.pennypulse.core.ai.harness.TemplateKind
import app.pennypulse.core.ai.harness.Texts
import app.pennypulse.core.ai.harness.Where
import app.pennypulse.core.ai.privacy.GroundedNumbers
import app.pennypulse.core.ai.privacy.KeptItem
import app.pennypulse.core.ai.privacy.NumberGuard
import app.pennypulse.core.ai.privacy.OutboundLint
import app.pennypulse.core.ai.privacy.OutboundParts
import app.pennypulse.core.ai.privacy.PrivacyFloor
import app.pennypulse.core.ai.privacy.Unmasker
import app.pennypulse.core.ai.workflow.ExplainCall
import app.pennypulse.core.ai.workflow.Explained
import app.pennypulse.core.ai.workflow.Explainer
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * The cloud explanation of an E workflow (LLD 21 §11, LLD 09 §4, purpose `workflow_explain`). The step results go through the privacy
 * floor (CORE values become placeholders, notes are dropped), the exact payload passes the canary check or nothing is sent, and the
 * call reuses the question's request id, so the route call and the explanation are one use (PP-D48). The reply is checked before it
 * is shown (§11.2): a sentence that recommends a product is removed with the "explains, doesn't recommend" line, the answer is cut at a
 * sentence after [MAX_SENTENCES] sentences, every number must be one the model was given, and every placeholder one this request sent.
 * Any failure shows the numbers instead (no rewrite round in step 7). A three-field profile card goes with the results.
 */
class CloudExplainer(private val converse: AiConverse, private val appVersion: AppVersion, private val texts: Texts) : Explainer {
    override suspend fun explain(
        call: ExplainCall,
        trace: RunTrace,
    ): Explained {
        val task = call.task
        val lang = task.input.language
        val privacy = trace.begin(StepName.PRIVACY, Where.PHONE, "PrivacyFloor.shapeOutbound")
        val shaped = PrivacyFloor.shapeOutbound(
            OutboundParts(text = task.input.text, identity = task.identity, accounts = task.accounts, results = call.results, keepWords = true),
        )
        val body = buildJsonObject {
            put("question", shaped.text)
            put("workflow", call.workflowId)
            put("instruction", call.instruction)
            putJsonArray("results") {
                shaped.results.forEach { r ->
                    addJsonObject {
                        put("key", r.key)
                        put("value", r.value)
                    }
                }
            }
            // The profile card (LLD 21 §11.1), exactly the three fields Udit approved on 22 Nov 2026; see ProfileCard.
            putJsonObject("profile") {
                put("encouraging_only", task.profile.encouragingOnly)
                put("streak_days", task.profile.streakDays)
                put("months_using", task.profile.monthsUsing)
            }
            put("language", lang.stored)
        }
        val context = buildJsonObject {
            put("language", lang.stored)
            put("appVersion", appVersion.name)
            put("workflowId", call.workflowId)
            putJsonArray("actions") {}
            put("rephrased", false)
        }
        val payload = buildJsonObject {
            put("body", body)
            put("context", context)
        }.toString()
        val leaks = OutboundLint.leaks(payload, shaped.table, task.identity)
        if (leaks.isNotEmpty()) {
            privacy.fail("not sent: ${leaks.joinToString()}")
            return Explained.NotShown("privacy")
        }
        val kept = shaped.kept + KeptItem.BALANCES + KeptItem.OTHER_TRANSACTIONS
        privacy.finish("${kept.size} kinds kept on this phone")
        trace.emit(HarnessEvent.Sent(payload))
        trace.emit(HarnessEvent.Kept(kept))

        var cloud = trace.begin(StepName.ANSWER, Where.CLOUD, TOOL)
        val result = converse.call(task.requestId, PURPOSE, body, context) { reason ->
            // A cut connection: this attempt failed and the same request is sent once more, so it can't be counted twice.
            cloud.fail(reason)
            trace.emit(HarnessEvent.Retrying)
            cloud = trace.begin(StepName.ANSWER, Where.CLOUD, TOOL)
        }
        val reply = when (result) {
            is ConverseResult.Stopped -> {
                cloud.fail(result.stop.toString())
                return Explained.NotShown("cloud", result.stop)
            }
            is ConverseResult.Answered -> result.text.also {
                trace.emit(HarnessEvent.CloudReply(it))
                cloud.finish("${sentences(it).size} sentences")
            }
        }

        val guard = trace.begin(StepName.GUARD, Where.PHONE, "NumberGuard.check")
        val (kept2, removedAdvice) = withoutAdvice(sentences(reply))
        val masked = kept2.take(MAX_SENTENCES).joinToString(" ").trim()
        if (masked.isEmpty()) {
            guard.fail("nothing left to show")
            return Explained.NotShown("empty")
        }
        // The card's two numbers were given to the model too, so "your 45-day streak" is not an invented number.
        val given = shaped.grounded + GroundedNumbers.of(counts = listOf(task.profile.streakDays.toLong(), task.profile.monthsUsing.toLong()))
        val report = NumberGuard.check(masked, given)
        trace.emit(HarnessEvent.Guarded(report.checked.size, report.invented))
        if (!report.passed) {
            guard.fail("${report.checked.size} numbers checked, invented: ${report.invented.joinToString()}")
            return Explained.NotShown("number_guard")
        }
        val filled = Unmasker.fill(masked, shaped.table)
        if (filled.unknown.isNotEmpty()) {
            guard.fail("unknown placeholders: ${filled.unknown.joinToString()}")
            return Explained.NotShown("placeholder")
        }
        trace.emit(HarnessEvent.Swapped(Unmasker.swaps(masked, shaped.table)))
        guard.finish("${report.checked.size} numbers checked, 0 invented")
        val text = if (removedAdvice) "${filled.text} ${texts.template(lang, TemplateKind.NO_ADVICE)}" else filled.text
        return Explained.Text(text.trim())
    }

    companion object {
        const val PURPOSE = "workflow_explain"
        private const val TOOL = "ai-converse workflow_explain"
        const val MAX_SENTENCES = 4

        private val SENTENCE_END = Regex("""(?<=[.!?।])\s+""")

        /** Products a person could be told to buy: funds, shares, deposits, crypto, gold, property, insurance (English, Hinglish, Hindi). */
        private val PRODUCT =
            Regex(
                """\b(fund|funds|stock|stocks|share|shares|sip|etf|bond|bonds|crypto|bitcoin|gold|nifty|sensex|ppf|nps|fd|fds|""" +
                    """fixed deposit|fixed deposits|real estate|property|insurance|policy|policies|mutual fund|mutual funds)\b|""" +
                    """फंड|शेयर|स्टॉक|सोना|सोने|बीमा|पॉलिसी|एफडी|क्रिप्टो""",
                RegexOption.IGNORE_CASE,
            )

        /** Telling someone to act: buy, invest in, consider, should, better to, go for ... Past tense ("you bought") only reports, so it is not here. */
        private val RECOMMEND =
            Regex(
                """\b(buy|buying|invest in|investing in|invest more|put money|park|consider|considering|recommend|recommended|suggest|""" +
                    """should|better to|good time to|go for|switch to|opt for|worth buying|worth investing|""" +
                    """kharid|kharido|kharidna|kharidein|lelo|le lo|lena chahiye|invest karo|invest karein|karna chahiye|chahiye)\b|""" +
                    """खरीद|निवेश करें|निवेश करो|लेना चाहिए|करना चाहिए|चाहिए""",
                RegexOption.IGNORE_CASE,
            )

        fun sentences(text: String): List<String> = text.trim().split(SENTENCE_END).map { it.trim() }.filter { it.isNotEmpty() }

        /** §11.2: a sentence naming a product AND telling to buy or invest is a recommendation; it is removed. */
        fun withoutAdvice(sentences: List<String>): Pair<List<String>, Boolean> {
            val kept = sentences.filterNot { PRODUCT.containsMatchIn(it) && RECOMMEND.containsMatchIn(it) }
            return kept to (kept.size != sentences.size)
        }
    }
}
