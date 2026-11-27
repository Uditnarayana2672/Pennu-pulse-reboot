package app.pennypulse.core.config

import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.BehaviourRulesSource
import app.pennypulse.formats.ConfigPayload
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The signed config's `behaviour` section (docs/formats/config.md). Missing or invalid values keep the LLD 23 defaults. */
object BehaviourConfig {
    private val TEMPLATE_KEY = Regex("[a-z][a-z0-9_]{0,39}")

    fun from(payload: ConfigPayload): BehaviourRules {
        val section = payload.behaviour as? JsonObject ?: return BehaviourRules()
        val templates = (section["commitmentTemplates"] as? JsonArray)?.let { list ->
            list.map { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content }
                .takeIf { keys -> keys.all { it != null && TEMPLATE_KEY.matches(it) } }
                ?.filterNotNull()?.toSet()
        }
        return BehaviourRules(commitmentTemplates = templates ?: BehaviourRules.DEFAULT_COMMITMENT_TEMPLATES)
    }
}

/** Reads the current verified config each time, so a newer config applies on the next board build. */
class ConfigBehaviourRules(private val repository: ConfigRepository) : BehaviourRulesSource {
    override fun rules(): BehaviourRules = BehaviourConfig.from(repository.config.value.payload)
}
