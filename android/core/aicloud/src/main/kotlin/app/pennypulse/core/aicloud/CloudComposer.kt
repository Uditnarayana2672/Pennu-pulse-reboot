package app.pennypulse.core.aicloud

import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.harness.StepName
import app.pennypulse.core.ai.harness.Where
import app.pennypulse.core.ai.privacy.GroundedNumbers
import app.pennypulse.core.ai.response.ComposeContext
import app.pennypulse.core.ai.response.ComposeRequest
import app.pennypulse.core.ai.response.Composed
import app.pennypulse.core.ai.response.Composer
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * The cloud composer (LLD 24 §21.12, purpose `compose`): one call that writes the answer inside the shape the brief names, in Penny's
 * voice. What leaves the phone is the answer brief (money as references only), the masked session thread, the shape's exemplars and,
 * on a repair or rewrite, the sentences that failed. The exact payload passes [ComposeContext.leakCheck] or nothing is sent. The repair
 * and rewrite calls reuse the question's request id, so the answer is one use (PP-D48).
 */
class CloudComposer(private val converse: AiConverse, private val appVersion: AppVersion) : Composer {
    override suspend fun compose(
        request: ComposeRequest,
        context: ComposeContext,
    ): Composed {
        val brief = request.brief
        val body = buildJsonObject {
            put("brief", brief.toJson())
            put("thread", request.thread)
            putJsonArray("exemplars") {
                request.exemplars.forEach { e ->
                    addJsonObject {
                        put("question", e.question)
                        put("brief", e.brief)
                        put("answer", e.answer)
                    }
                }
            }
            request.repair?.let { failures ->
                putJsonArray("repair") {
                    failures.forEach { f ->
                        addJsonObject {
                            put("sentence", f.sentence)
                            put("reason", f.reason)
                        }
                    }
                }
            }
            request.rewrite?.let { violations ->
                putJsonArray("rewrite") {
                    violations.forEach { v ->
                        addJsonObject {
                            put("rule", v.rule.name)
                            put("detail", v.detail)
                        }
                    }
                }
            }
            request.previous?.let { put("previous", it) }
            put("language", brief.language)
        }
        val meta = buildJsonObject {
            put("language", brief.language)
            put("appVersion", appVersion.name)
            put("workflowId", brief.intent)
            putJsonArray("actions") {}
            put("rephrased", false)
        }
        val payload = buildJsonObject {
            put("body", body)
            put("context", meta)
        }.toString()
        val leaks = context.leakCheck(payload)
        if (leaks.isNotEmpty()) {
            context.trace?.begin(StepName.PRIVACY, Where.PHONE, "OutboundLint")?.fail("not sent: ${leaks.joinToString()}")
            return Composed.Unavailable("privacy")
        }
        context.trace?.emit(HarnessEvent.Sent(payload))
        var cloud = context.trace?.begin(StepName.ANSWER, Where.CLOUD, TOOL)
        val result = converse.call(context.requestId, PURPOSE, body, meta) { reason ->
            cloud?.fail(reason)
            context.trace?.emit(HarnessEvent.Retrying)
            cloud = context.trace?.begin(StepName.ANSWER, Where.CLOUD, TOOL)
        }
        return when (result) {
            is ConverseResult.Stopped -> {
                cloud?.fail(result.stop.toString())
                Composed.Unavailable("cloud", result.stop)
            }
            is ConverseResult.Answered -> {
                context.trace?.emit(HarnessEvent.CloudReply(result.text))
                cloud?.finish("${result.text.length} characters")
                Composed.Text(result.text.trim(), GroundedNumbers.of(texts = listOf(brief.toJson().toString(), request.thread)))
            }
        }
    }

    companion object {
        const val PURPOSE = "compose"
        private const val TOOL = "ai-converse compose"
    }
}
