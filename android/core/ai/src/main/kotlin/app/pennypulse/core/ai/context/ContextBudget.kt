package app.pennypulse.core.ai.context

import app.pennypulse.formats.ConfigPayload
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

enum class ContextLayer { C1, C2, C3, C4, C5, C6, C7, C8, C9, C11 }

data class ContextBudget(val input: Int, val layers: Map<ContextLayer, Int> = DEFAULT_LAYERS) {
    fun forLayer(layer: ContextLayer): Int = layers[layer] ?: DEFAULT_LAYERS.getValue(layer)

    companion object {
        private val DEFAULT_LAYERS = mapOf(
            ContextLayer.C1 to 1_300, ContextLayer.C2 to 1_800, ContextLayer.C3 to 200,
            ContextLayer.C4 to 300, ContextLayer.C5 to 450, ContextLayer.C6 to 6_000,
            ContextLayer.C7 to 350, ContextLayer.C8 to 100, ContextLayer.C9 to 1_500, ContextLayer.C11 to 40,
        )

        /** Uses the app's verified payload. Missing or invalid overrides leave the LLD defaults in force. */
        fun from(config: ConfigPayload, plan: String): ContextBudget {
            val tier = plan.takeIf { it in setOf("free", "pro", "max") } ?: "free"
            val defaults = mapOf("free" to 6_000, "pro" to 8_000, "max" to 10_000)
            val section = config.limits["agentContext"] as? JsonObject
            val perPlan = section?.get("inputTokens") as? JsonObject
            val perLayer = section?.get("layerTokens") as? JsonObject
            val input = perPlan.tokens(tier) ?: defaults.getValue(tier)
            val layers = DEFAULT_LAYERS.mapValues { (layer, fallback) -> perLayer.tokens(layer.name) ?: fallback }
            return ContextBudget(input, layers)
        }

        private fun JsonObject?.tokens(key: String): Int? =
            (this?.get(key) as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull?.takeIf { it in 1..100_000 }
    }
}

/** Conservative, deterministic estimate from serialized JSON length. C1 is reserved separately on the phone. */
internal fun estimatedTokens(text: String): Int = (text.length + 3) / 4
