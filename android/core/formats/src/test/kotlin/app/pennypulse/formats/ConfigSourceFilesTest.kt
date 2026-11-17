package app.pennypulse.formats

import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.result.PennyResult
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** PP-D76: what each source file under config/source is allowed to contain. */
class ConfigSourceFilesTest {
    private fun load(name: String): ConfigPayload {
        val bytes = File("../../../config/source/$name.json").readBytes()
        return assertIs<PennyResult.Ok<ConfigPayload>>(ConfigPayloadParser.parse(bytes), "$name.json must parse").value
    }

    @Test fun prodEnablesOnlyTheKeysWhoseCodeExistsToday() {
        val prod = load("prod")
        assertEquals("prod", prod.meta.channel)
        assertEquals(FeatureKeys.ALWAYS_ON, prod.features.keys)
        assertTrue(prod.features.values.all { it == listOf("free") })
        assertTrue(prod.killSwitches.isEmpty())
    }

    @Test fun testMayEnableEveryKey() {
        val test = load("test")
        assertEquals("test", test.meta.channel)
        assertEquals(FeatureKeys.ALL.toSet(), test.features.keys)
    }

    @Test fun exampleIsNeverOnTheProdChannelAndCarriesPlaceholders() {
        val example = load("example")
        assertEquals("test", example.meta.channel)
        assertTrue(example.campaigns != null && example.content != null)
    }

    @Test fun everyConfigVersionIsAtLeastOne() {
        listOf("prod", "test", "example").forEach { assertTrue(load(it).meta.configVersion >= 1, it) }
    }
}
