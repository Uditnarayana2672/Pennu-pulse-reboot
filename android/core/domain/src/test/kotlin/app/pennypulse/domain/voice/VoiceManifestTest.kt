package app.pennypulse.domain.voice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VoiceManifestTest {
    private val hash = "a".repeat(64)

    private fun good(): MutableMap<String, Any?> = mutableMapOf(
        "modelId" to "whisper-tiny-int8",
        "version" to "1",
        "baseUrl" to "https://models.example.test/voice/1",
        "minAppVersion" to 1,
        "languages" to listOf("en", "hi"),
        "files" to listOf(
            file("tiny-encoder.int8.onnx", 13_000_000L, "encoder"),
            file("tiny-decoder.int8.onnx", 90_000_000, "decoder", hash.uppercase()),
            file("tokens.txt", 800_000, "tokens"),
            file("silero_vad.onnx", 2_300_000, "vad"),
            file("clip1.wav", 90_000, "clip"),
        ),
        "selfTest" to listOf(mapOf("file" to "clip1.wav", "expectedText" to "auto 250")),
    )

    private fun file(name: String, size: Number, role: String, sha: String = hash) = mapOf("name" to name, "sizeBytes" to size, "sha256" to sha, "role" to role)

    private fun invalid(raw: Any?) = assertTrue(VoiceModelManifest.parse(raw) is VoiceModelManifest.Parsed.Invalid, "$raw")

    @Test fun aGoodManifestParsesWithDefaults() {
        val m = (VoiceModelManifest.parse(good()) as VoiceModelManifest.Parsed.Valid).manifest
        assertEquals(106_190_000L, m.totalBytes)
        assertEquals(VoiceDeviceBar(), m.deviceBar)
        assertEquals(1, m.selfTest.size)
        assertEquals(hash, m.files[1].sha256, "hashes are stored lower case")
    }

    @Test fun unknownFieldsAreIgnored() {
        val raw = good().apply { put("futureThing", mapOf("x" to 1)) }
        assertTrue(VoiceModelManifest.parse(raw) is VoiceModelManifest.Parsed.Valid)
    }

    @Test fun everyRequiredFieldMissingMeansNoModel() {
        listOf("modelId", "version", "baseUrl", "minAppVersion", "languages", "files", "selfTest").forEach { invalid(good().apply { remove(it) }) }
        invalid(null)
        invalid("text")
    }

    @Test fun malformedValuesAreNeverGuessed() {
        invalid(good().apply { put("files", emptyList<Any>()) })
        invalid(good().apply { put("baseUrl", "http://models.example.test/v1") })
        invalid(good().apply { put("baseUrl", "https://") })
        invalid(good().apply { put("languages", emptyList<String>()) })
        invalid(good().apply { put("minAppVersion", 1.5) })
        invalid(good().apply { put("version", "../1") })
        invalid(good().apply { put("files", listOf(mapOf("name" to "a.onnx", "sizeBytes" to 0, "sha256" to hash, "role" to "encoder"))) })
        invalid(good().apply { put("files", listOf(mapOf("name" to "a.onnx", "sizeBytes" to 5, "sha256" to "abc", "role" to "encoder"))) })
        invalid(good().apply { put("files", listOf(mapOf("name" to "../a.onnx", "sizeBytes" to 5, "sha256" to hash, "role" to "encoder"))) })
        invalid(good().apply { put("files", (this["files"] as List<*>) + file("tokens.txt", 5, "clip")) }) // the same name twice
    }

    @Test fun aManifestWithNoSelfTestClipIsRefused() {
        invalid(good().apply { put("selfTest", emptyList<Any>()) })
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
        invalid(good().apply { put("selfTest", listOf(mapOf("file" to "tokens.txt", "expectedText" to "x"))) })
    }

    @Test fun everyModelRoleIsRequiredExactlyOnceAndRolesAreNeverGuessed() {
        invalid(good().apply { put("files", (this["files"] as List<*>).drop(1)) })
        invalid(good().apply { put("files", (this["files"] as List<*>) + file("again.onnx", 5, "encoder")) })
        invalid(good().apply { put("files", (this["files"] as List<*>) + file("x.bin", 5, "mystery")) })
        invalid(good().apply { put("files", (this["files"] as List<*>) + mapOf("name" to "x.bin", "sizeBytes" to 5, "sha256" to hash)) })
    }
}
