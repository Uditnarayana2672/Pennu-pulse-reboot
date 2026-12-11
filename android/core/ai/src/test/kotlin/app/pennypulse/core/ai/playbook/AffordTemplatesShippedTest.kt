package app.pennypulse.core.ai.playbook

import app.pennypulse.domain.affordability.ReportKeys
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** N30: every layered-report key has a template in all three languages, in all three shipped content files, and the three agree. */
class AffordTemplatesShippedTest {
    private val files = listOf("../../../config/source/test.json", "../../../config/source/prod.json")
    private val bundled = "../../app/src/main/assets/content/bundled.json"
    private val extra = listOf("distress", "security", "chip.contribution")

    private fun items(path: String): Map<String, String> {
        val root = Json.parseToJsonElement(File(path).readText()).jsonObject
        val content = root["content"]?.jsonObject ?: root
        return content.getValue("items").jsonArray.map { it.jsonObject }
            .filter { it.getValue("id").jsonPrimitive.content.startsWith("t-tmpl.afford") }
            .associate { it.getValue("id").jsonPrimitive.content to it.getValue("body").jsonPrimitive.content }
    }

    @Test fun `every report key and the fixed lines exist in en, hinglish and hi in every content file`() {
        val keys = ReportKeys.ALL.map { "tmpl.afford.$it" } + extra.map { "tmpl.afford.$it" }
        for (path in files + bundled) {
            val have = items(path)
            val missing = keys.flatMap { key -> listOf("en", "hinglish", "hi").map { "t-$key-$it" } }.filter { it !in have }
            assertTrue(missing.isEmpty(), "$path is missing $missing")
        }
    }

    @Test fun `the three content files carry the same affordability templates`() {
        val reference = items(bundled)
        assertTrue(reference.isNotEmpty())
        for (path in files) assertEquals(reference, items(path), path)
    }
}
