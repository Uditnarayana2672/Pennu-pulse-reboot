package app.pennypulse.formats

import kotlinx.serialization.json.Json

/** One thing wrong with a file. [path] says where (e.g. "steps[1].action"), [code] says what. Never thrown, always listed. */
data class Problem(val path: String, val code: String)

/** The one JSON setting every frozen format is read with: unknown fields are ignored, never a crash (P9-C6). */
val FormatJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}
