package app.pennypulse.domain.localmodel

import app.pennypulse.domain.gate.GateDecision
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.Test

class LocalModelsTest {
    private val sha = "a".repeat(64)

    private fun section(baseUrl: String = "https://models.example/text/1", sha256: String = sha, size: Long = 500) =
        mapOf(
            "modelId" to "qwen2.5-0.5b-instruct",
            "version" to "1",
            "baseUrl" to baseUrl,
            "file" to mapOf("name" to "qwen.task", "sizeBytes" to size, "sha256" to sha256),
            "deviceBar" to mapOf("minRamMb" to 3000L, "minSdk" to 26L),
        )

    @Test fun aWholeSectionParses() {
        val m = assertNotNull(TextModelManifest.parse(section()))
        assertEquals("qwen.task", m.fileName)
        assertEquals(3000L, m.minRamMb)
        assertEquals(2L, m.spaceFactor)
    }

    @Test fun plainHttpABadHashOrNoSizeOffersNothing() {
        assertNull(TextModelManifest.parse(section(baseUrl = "http://models.example/text/1")))
        assertNull(TextModelManifest.parse(section(sha256 = "xyz")))
        assertNull(TextModelManifest.parse(section(size = 0)))
        assertNull(TextModelManifest.parse(null))
    }

    @Test fun theNoteBoxSeesTheGateFirstThenTheInstall() {
        val none = TextModelInstall()
        assertEquals(ModelAvailability.NotOffered, ModelAvailability.of(GateDecision.Hidden, none, 500, 0, true))
        assertEquals(ModelAvailability.NotOffered, ModelAvailability.of(GateDecision.Allowed, none, 500, 0, phoneCanRun = false))
        assertEquals(ModelAvailability.CanDownload(500), ModelAvailability.of(GateDecision.Allowed, none, 500, 0, true))
        assertEquals(
            ModelAvailability.Downloading(200, 500, paused = true),
            ModelAvailability.of(GateDecision.Allowed, TextModelInstall(TextModelState.PAUSED, 200), 500, 0, true),
        )
        assertEquals(ModelAvailability.Ready, ModelAvailability.of(GateDecision.Allowed, TextModelInstall(TextModelState.READY), 500, 0, true))
    }
}
