package app.pennypulse.core.voice

import app.pennypulse.domain.voice.VoiceInstallState
import java.io.File
import java.util.Properties

enum class VoiceInstallEvent { START, INTERRUPTED, DOWNLOADED, VERIFIED, PASSED, SLOW_OR_WRONG, FAILED, CANCELLED, REMOVED }

/**
 * The allowed moves of the voice model's life (LLD 15 §3, S8-C6), and nothing else: an install cannot skip its hash check or its
 * self-test. UPDATING is not a state here: it is "a usable model is installed and another version is on its way" ([VoiceInstalled.chooserState]).
 */
object VoiceInstallMachine {
    private val settled = setOf(VoiceInstallState.NOT_INSTALLED, VoiceInstallState.READY, VoiceInstallState.MARGINAL, VoiceInstallState.FAILED)
    private val running = setOf(VoiceInstallState.DOWNLOADING, VoiceInstallState.VERIFYING, VoiceInstallState.SELF_TEST)

    fun next(from: VoiceInstallState, event: VoiceInstallEvent): VoiceInstallState? =
        when (event) {
            VoiceInstallEvent.START -> VoiceInstallState.DOWNLOADING.takeIf { from in settled || from == VoiceInstallState.PAUSED }
            VoiceInstallEvent.INTERRUPTED -> VoiceInstallState.PAUSED.takeIf { from in running }
            VoiceInstallEvent.DOWNLOADED -> VoiceInstallState.VERIFYING.takeIf { from == VoiceInstallState.DOWNLOADING }
            VoiceInstallEvent.VERIFIED -> VoiceInstallState.SELF_TEST.takeIf { from == VoiceInstallState.VERIFYING }
            VoiceInstallEvent.PASSED -> VoiceInstallState.READY.takeIf { from == VoiceInstallState.SELF_TEST }
            VoiceInstallEvent.SLOW_OR_WRONG -> VoiceInstallState.MARGINAL.takeIf { from == VoiceInstallState.SELF_TEST }
            VoiceInstallEvent.FAILED -> VoiceInstallState.FAILED.takeIf { from in running || from == VoiceInstallState.PAUSED }
            VoiceInstallEvent.CANCELLED -> VoiceInstallState.NOT_INSTALLED.takeIf {
                from in running ||
                    from == VoiceInstallState.PAUSED ||
                    from == VoiceInstallState.FAILED
            }
            VoiceInstallEvent.REMOVED -> VoiceInstallState.NOT_INSTALLED.takeIf { from in settled || from == VoiceInstallState.PAUSED }
        }
}

/** What the self-test found. Ratios are per thousand: no floating point in stored values. */
data class VoiceSelfTestReport(
    val clips: Int,
    val amountClips: Int,
    val amountsRight: Int,
    val wordErrorPermille: Int,
    val realTimeFactorPermille: Int,
    val passed: Boolean,
)

/** The model that is in place and usable. File names come from the manifest roles, so a new model needs no code. */
data class InstalledVoice(
    val version: String,
    val modelId: String,
    val marginal: Boolean,
    val sizeBytes: Long,
    val encoder: String,
    val decoder: String,
    val tokens: String,
    val vad: String,
    val report: VoiceSelfTestReport? = null,
)

/**
 * The voice model as stored on the phone. [current] is the usable model (READY or MARGINAL); while another version installs, [state] shows
 * the install and [current] keeps working (S8-C6: a failed file never replaces a working one). [reason] says why the last try stopped.
 */
data class VoiceInstalled(
    val state: VoiceInstallState = VoiceInstallState.NOT_INSTALLED,
    val current: InstalledVoice? = null,
    val pendingVersion: String? = null,
    val reason: String? = null,
) {
    /** What EngineChooser reads. A usable model with a newer one installing is UPDATING. */
    val chooserState: VoiceInstallState
        get() = if (current != null && state !in setOf(VoiceInstallState.READY, VoiceInstallState.MARGINAL)) VoiceInstallState.UPDATING else state

    /** A record left mid-install (the app was closed) waits as PAUSED: downloaded parts stay and the next try carries on. */
    fun settled(): VoiceInstalled =
        when (state) {
            VoiceInstallState.DOWNLOADING, VoiceInstallState.VERIFYING, VoiceInstallState.SELF_TEST -> copy(state = VoiceInstallState.PAUSED)
            else -> this
        }

    /** The record to keep when a try for a new version stops with [why]: the working model's own state, or FAILED when there is none. */
    fun stoppedWith(why: String): VoiceInstalled =
        current?.let { VoiceInstalled(if (it.marginal) VoiceInstallState.MARGINAL else VoiceInstallState.READY, it, null, why) }
            ?: VoiceInstalled(VoiceInstallState.FAILED, null, null, why)
}

/** Port: the record, on the phone, never in the backup. Small files, so not suspending. */
interface VoiceModelStore {
    fun read(): VoiceInstalled

    fun write(model: VoiceInstalled)
}

/** The record as a properties file in `models/voice`, written to a temp file and renamed so it is never half written. */
class FileVoiceModelStore(private val file: File) : VoiceModelStore {
    override fun read(): VoiceInstalled {
        if (!file.exists()) return VoiceInstalled()
        val p = Properties().apply { runCatching { file.inputStream().use { load(it) } } }
        val current = p.getProperty("version")?.let { v ->
            InstalledVoice(
                version = v,
                modelId = p.getProperty("modelId").orEmpty(),
                marginal = p.getProperty("marginal") == "true",
                sizeBytes = p.getProperty("size")?.toLongOrNull() ?: 0,
                encoder = p.getProperty("encoder") ?: return VoiceInstalled(),
                decoder = p.getProperty("decoder") ?: return VoiceInstalled(),
                tokens = p.getProperty("tokens") ?: return VoiceInstalled(),
                vad = p.getProperty("vad") ?: return VoiceInstalled(),
                report = p.getProperty("clips")?.toIntOrNull()?.let { clips ->
                    VoiceSelfTestReport(
                        clips,
                        p.getProperty("amountClips")?.toIntOrNull() ?: 0,
                        p.getProperty("amountsRight")?.toIntOrNull() ?: 0,
                        p.getProperty("wer")?.toIntOrNull() ?: 0,
                        p.getProperty("rtf")?.toIntOrNull() ?: 0,
                        p.getProperty("passed") == "true",
                    )
                },
            )
        }
        return VoiceInstalled(
            state = VoiceInstallState.entries.firstOrNull { it.name == p.getProperty("state") } ?: VoiceInstallState.NOT_INSTALLED,
            current = current,
            pendingVersion = p.getProperty("pending"),
            reason = p.getProperty("reason"),
        )
    }

    override fun write(model: VoiceInstalled) {
        val p = Properties()
        p["state"] = model.state.name
        model.pendingVersion?.let { p["pending"] = it }
        model.reason?.let { p["reason"] = it }
        model.current?.let { c ->
            p["version"] = c.version
            p["modelId"] = c.modelId
            p["marginal"] = c.marginal.toString()
            p["size"] = c.sizeBytes.toString()
            p["encoder"] = c.encoder
            p["decoder"] = c.decoder
            p["tokens"] = c.tokens
            p["vad"] = c.vad
            c.report?.let { r ->
                p["clips"] = r.clips.toString()
                p["amountClips"] = r.amountClips.toString()
                p["amountsRight"] = r.amountsRight.toString()
                p["wer"] = r.wordErrorPermille.toString()
                p["rtf"] = r.realTimeFactorPermille.toString()
                p["passed"] = r.passed.toString()
            }
        }
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.outputStream().use { p.store(it, null) }
        check(tmp.renameTo(file)) { "could not save the voice model record" }
    }
}
