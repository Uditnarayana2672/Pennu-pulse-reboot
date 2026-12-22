package app.pennypulse.formats

import app.pennypulse.domain.voice.VoiceModelManifest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * The voice model manifest in the signed config: section `models`, key `voice` (docs/formats/config.md). Null when the section is absent;
 * [VoiceModelManifest.Parsed.Invalid] when it does not parse, which means no model is offered, never a guessed one.
 */
fun ConfigPayload.voiceManifest(): VoiceModelManifest.Parsed? {
    val section = (models as? JsonObject)?.get("voice") ?: return null
    return VoiceModelManifest.parse(section.toPlain())
}

internal fun JsonElement.toPlain(): Any? =
    when (this) {
        is JsonNull -> null
        is JsonObject -> mapValues { it.value.toPlain() }
        is JsonArray -> map { it.toPlain() }
        is JsonPrimitive -> if (isString) content else booleanOrNull ?: content.toLongOrNull() ?: doubleOrNull
    }
