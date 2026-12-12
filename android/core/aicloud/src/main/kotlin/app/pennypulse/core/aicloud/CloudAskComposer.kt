package app.pennypulse.core.aicloud

import app.pennypulse.core.ai.afford.AskComposeContext
import app.pennypulse.core.ai.afford.AskComposed
import app.pennypulse.core.ai.afford.AskComposer
import app.pennypulse.core.ai.afford.AskWire
import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.harness.StepName
import app.pennypulse.core.ai.harness.Where
import app.pennypulse.domain.affordability.AskPlan
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * The cloud ask composer (LLD 24 §7.4, purpose `afford_ask`, cloud.small): several asks in one call, under the question's own request id so
 * nothing is counted again. What leaves the phone is the fact names, neutral option hints and the digits a label may carry (the months of
 * an offer): no balance, income, price or name (AF-C9). A payload with a rupee sign or a longer number is not sent. Offline, locked, out
 * of allowance or any failure returns [AskComposed.Unavailable], and the caller uses the fixed template.
 */
class CloudAskComposer(private val converse: AiConverse, private val appVersion: AppVersion) : AskComposer {
    override suspend fun compose(
        plans: List<AskPlan>,
        context: AskComposeContext,
        topic: String,
    ): AskComposed {
        if (plans.isEmpty()) return AskComposed.Asks(emptyList())
        val body = AskWire.request(plans, context.language, topic)
        val meta = buildJsonObject {
            put("language", context.language.stored)
            put("appVersion", appVersion.name)
            put("workflowId", "afford_purchase")
            putJsonArray("actions") {}
            put("rephrased", false)
        }
        val payload = buildJsonObject {
            put("body", body)
            put("context", meta)
        }.toString()
        val leaks = context.leakCheck(payload) + figures(payload)
        if (leaks.isNotEmpty()) {
            context.trace?.begin(StepName.PRIVACY, Where.PHONE, "OutboundLint")?.fail("not sent: ${leaks.joinToString()}")
            return AskComposed.Unavailable("privacy")
        }
        context.trace?.emit(HarnessEvent.Sent(payload))
        var cloud = context.trace?.begin(StepName.ASK, Where.CLOUD, TOOL)
        val result = converse.call(context.requestId, PURPOSE, body, meta) { reason ->
            cloud?.fail(reason)
            context.trace?.emit(HarnessEvent.Retrying)
            cloud = context.trace?.begin(StepName.ASK, Where.CLOUD, TOOL)
        }
        return when (result) {
            is ConverseResult.Stopped -> {
                cloud?.fail(result.stop.toString())
                AskComposed.Unavailable("cloud")
            }
            is ConverseResult.Answered -> {
                context.trace?.emit(HarnessEvent.CloudReply(result.text))
                cloud?.finish("${result.text.length} characters")
                AskComposed.Asks(AskWire.parse(result.text, plans))
            }
        }
    }

    /** The ask carries no money: a rupee sign, or any number of three digits or more, means something that must not leave was put in. */
    private fun figures(payload: String): List<String> =
        buildList {
            if ('₹' in payload) add("rupee sign")
            if (LONG_NUMBER.containsMatchIn(payload)) add("number")
        }

    companion object {
        const val PURPOSE = "afford_ask"
        private const val TOOL = "ai-converse afford_ask"
        private val LONG_NUMBER = Regex("""\d{3,}""")
    }
}
