package app.pennypulse.formats

import app.pennypulse.domain.localmodel.TextModelManifest
import kotlinx.serialization.json.JsonObject

/** The text model manifest in the signed config: section `models`, key `text`. Null when absent or when it does not parse. */
fun ConfigPayload.textManifest(): TextModelManifest? {
    val section = (models as? JsonObject)?.get("text") ?: return null
    return TextModelManifest.parse(section.toPlain())
}
