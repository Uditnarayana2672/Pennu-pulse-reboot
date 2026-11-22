package app.pennypulse.domain.voice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VoiceManifestTest {
    private val hash = "a".repeat(64)

    private fun good(): MutableMap<String, Any?> = mutableMapOf(
        "modelId" to "whisper-tiny-int8",
        "version" to "1",
        "minAppVersion" to 1,
        "languages" to listOf("en", "hi"),
        "files" to listOf(
            mapOf("name" to "tiny-encoder.int8.onnx", "sizeBytes" to 13_000_000L, "sha256" to hash),
            mapOf("name" to "tiny-decoder.int8.onnx", "sizeBytes" to 90_000_000, "sha256" to hash.uppercase()),
        ),
    )

    private fun invalid(raw: Any?) = assertTrue(VoiceModelManifest.parse(raw) is VoiceModelManifest.Parsed.Invalid, "$raw")

    @Test fun aGoodManifestParsesWithDefaults() {
        val m = (VoiceModelManifest.parse(good()) as VoiceModelManifest.Parsed.Valid).manifest
        assertEquals(103_000_000L, m.totalBytes)
        assertEquals(VoiceDeviceBar(), m.deviceBar)
        assertEquals(emptyList(), m.selfTest)
        assertEquals(hash, m.files[1].sha256, "hashes are stored lower case")
    }

    @Test fun unknownFieldsAreIgnored() {
        val raw = good().apply { put("futureThing", mapOf("x" to 1)) }
        assertTrue(VoiceModelManifest.parse(raw) is VoiceModelManifest.Parsed.Valid)
    }

    @Test fun everyRequiredFieldMissingMeansNoModel() {
        listOf("modelId", "version", "minAppVersion", "languages", "files").forEach { invalid(good().apply { remove(it) }) }
        invalid(null)
        invalid("text")
    }

    @Test fun malformedValuesAreNeverGuessed() {
        invalid(good().apply { put("files", emptyList<Any>()) })
        invalid(good().apply { put("languages", emptyList<String>()) })
        invalid(good().apply { put("minAppVersion", 1.5) })
        invalid(good().apply { put("version", "../1") })
        invalid(good().apply { put("files", listOf(mapOf("name" to "a.onnx", "sizeBytes" to 0, "sha256" to hash))) })
        invalid(good().apply { put("files", listOf(mapOf("name" to "a.onnx", "sizeBytes" to 5, "sha256" to "abc"))) })
        invalid(good().apply { put("files", listOf(mapOf("name" to "../a.onnx", "sizeBytes" to 5, "sha256" to hash))) })
        invalid(
            good().apply {
                put(
                    "files",
                    listOf(
                        mapOf("name" to "a.onnx", "sizeBytes" to 5, "sha256" to hash),
                        mapOf(
                            "name" to "a.onnx",
                            "sizeBytes" to 5,
                            "sha256" to hash,
                        ),
                    ),
                )
            },
        )
    }

    @Test fun deviceBarAndSelfTestAreReadWhenPresent() {
        val raw = good().apply {
            put("deviceBar", mapOf("minSdk" to 28, "minRamMb" to 4096))
            put("selfTest", listOf(mapOf("file" to "clip1.wav", "expectedText" to "auto 250")))
        }
        val m = (VoiceModelManifest.parse(raw) as VoiceModelManifest.Parsed.Valid).manifest
        assertEquals(VoiceDeviceBar(minSdk = 28, minRamMb = 4096), m.deviceBar)
        assertEquals(listOf(VoiceSelfTestClip("clip1.wav", "auto 250")), m.selfTest)
        invalid(good().apply { put("deviceBar", mapOf("minSdk" to "x")) })
        invalid(good().apply { put("selfTest", listOf(mapOf("file" to "c.wav"))) })
    }
}
