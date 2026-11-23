package app.pennypulse.domain.voice

/** What a file is for. The four model roles are required once each; clips are the self-test recordings shipped inside the download. */
enum class VoiceFileRole(val key: String) {
    ENCODER("encoder"),
    DECODER("decoder"),
    TOKENS("tokens"),
    VAD("vad"),
    CLIP("clip"),
}

data class VoiceModelFile(val name: String, val sizeBytes: Long, val sha256: String, val role: VoiceFileRole)

/** A clip shipped inside the model download and the text it must give (Part C3). */
data class VoiceSelfTestClip(val file: String, val expectedText: String)

/** Device bar from the manifest; absent fields take the S8-C7 defaults. */
data class VoiceDeviceBar(val minSdk: Int = 26, val abis: List<String> = listOf("arm64-v8a"), val minRamMb: Int = 3_072, val spaceFactor: Int = 2)

/**
 * The signed config section that describes the voice model (S8-C6, LLD 15 §2). Swapping the model is a new manifest, not code.
 */
data class VoiceModelManifest(
    val modelId: String,
    val version: String,
    /** Where the files are: `https` only, the file name is added to it. The host decides what a version is, the app never builds a path. */
    val baseUrl: String,
    val files: List<VoiceModelFile>,
    val languages: List<String>,
    val minAppVersion: Int,
    val deviceBar: VoiceDeviceBar,
    val selfTest: List<VoiceSelfTestClip>,
) {
    val totalBytes: Long get() = files.sumOf { it.sizeBytes }

    fun file(role: VoiceFileRole): VoiceModelFile? = files.firstOrNull { it.role == role }

    sealed interface Parsed {
        data class Valid(val manifest: VoiceModelManifest) : Parsed

        /** No model is offered. The reason is for logs and tests only. */
        data class Invalid(val reason: String) : Parsed
    }

    companion object {
        private const val HTTPS = "https://"
        private val sha = Regex("^[0-9a-fA-F]{64}$")
        private val plainName = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*$")

        /**
         * [raw] is what a JSON reader gives: maps, lists, strings, numbers. Unknown fields are ignored; a missing or
         * malformed required field gives [Parsed.Invalid] and never a guess.
         */
        fun parse(raw: Any?): Parsed {
            val root = raw.asMap() ?: return bad("not an object")
            val modelId = root.text("modelId") ?: return bad("modelId")
            val version = root.text("version")?.takeIf { plainName.matches(it) } ?: return bad("version")
            val baseUrl = root.text("baseUrl")?.takeIf { it.startsWith("https://") && it.length > HTTPS.length && ' ' !in it } ?: return bad("baseUrl")
            val minApp = root.int("minAppVersion") ?: return bad("minAppVersion")
            val languages = (root["languages"] as? List<*>)?.map { (it as? String)?.takeIf(String::isNotBlank) }
            if (languages.isNullOrEmpty() || languages.any { it == null }) return bad("languages")
            val files = parseFiles(root["files"]) ?: return bad("files")
            val bar = parseBar(root["deviceBar"]) ?: return bad("deviceBar")
            if (!hasEachModelRoleOnce(files)) return bad("files: each of encoder, decoder, tokens, vad exactly once")
            val clips = parseClips(root["selfTest"])?.takeIf { it.isNotEmpty() } ?: return bad("selfTest: at least one clip is required")
            val clipFiles = files.filter { it.role == VoiceFileRole.CLIP }.map { it.name }.toSet()
            if (clips.any { it.file !in clipFiles }) return bad("selfTest: a clip is not a file of role clip")
            return Parsed.Valid(VoiceModelManifest(modelId, version, baseUrl, files, languages.filterNotNull(), minApp, bar, clips))
        }

        private fun parseFiles(raw: Any?): List<VoiceModelFile>? {
            val list = (raw as? List<*>)?.takeIf { it.isNotEmpty() } ?: return null
            val files = list.map { f ->
                val m = f.asMap() ?: return null
                VoiceModelFile(
                    name = m.text("name")?.takeIf { plainName.matches(it) } ?: return null,
                    sizeBytes = m.long("sizeBytes")?.takeIf { it > 0 } ?: return null,
                    sha256 = m.text("sha256")?.takeIf { sha.matches(it) }?.lowercase() ?: return null,
                    role = VoiceFileRole.entries.firstOrNull { it.key == m.text("role") } ?: return null,
                )
            }
            return files.takeIf { f -> f.map { it.name }.toSet().size == f.size }
        }

        private fun hasEachModelRoleOnce(files: List<VoiceModelFile>): Boolean =
            listOf(VoiceFileRole.ENCODER, VoiceFileRole.DECODER, VoiceFileRole.TOKENS, VoiceFileRole.VAD).all { r -> files.count { it.role == r } == 1 }

        private fun parseBar(raw: Any?): VoiceDeviceBar? {
            if (raw == null) return VoiceDeviceBar()
            val m = raw.asMap() ?: return null
            val d = VoiceDeviceBar()
            return VoiceDeviceBar(
                minSdk = m.optInt("minSdk", d.minSdk) ?: return null,
                abis = m.optStrings("abis", d.abis) ?: return null,
                minRamMb = m.optInt("minRamMb", d.minRamMb) ?: return null,
                spaceFactor = m.optInt("spaceFactor", d.spaceFactor) ?: return null,
            )
        }

        private fun parseClips(raw: Any?): List<VoiceSelfTestClip>? {
            return (raw as? List<*>)?.map { c ->
                val m = c.asMap() ?: return null
                VoiceSelfTestClip(
                    file = m.text("file")?.takeIf { plainName.matches(it) } ?: return null,
                    expectedText = m.text("expectedText") ?: return null,
                )
            }
        }

        private fun bad(reason: String) = Parsed.Invalid(reason)

        private fun Any?.asMap(): Map<*, *>? = this as? Map<*, *>
        private fun Map<*, *>.text(k: String): String? = (this[k] as? String)?.takeIf { it.isNotBlank() }
        private fun Map<*, *>.long(k: String): Long? = (this[k] as? Number)?.let { n ->
            val d = n.toDouble()
            if (d == Math.floor(d) && !d.isInfinite()) n.toLong() else null
        }
        private fun Map<*, *>.int(k: String): Int? = long(k)?.takeIf { it in 0..Int.MAX_VALUE }?.toInt()
        private fun Map<*, *>.optInt(k: String, default: Int): Int? = if (k in this) int(k)?.takeIf { it > 0 } else default
        private fun Map<*, *>.optStrings(k: String, default: List<String>): List<String>? =
            if (k !in this) default else (this[k] as? List<*>)?.map { it as? String ?: return null }?.takeIf { it.isNotEmpty() }
    }
}
