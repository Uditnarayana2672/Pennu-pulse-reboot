package app.pennypulse.domain.voice

import app.pennypulse.domain.gate.GateDecision
import kotlinx.coroutines.flow.Flow

/** What the device check found for the voice model (S8-C7). Decided from the device, not in the gate (Phase 0 answer o). */
enum class VoiceDeviceSupport { SUPPORTED, NEEDS_SPACE, UNSUPPORTED }

/** What the Voice model screen offers (S8-C4). */
enum class VoiceModelOffer {
    /** Allowed: Download. */
    DOWNLOAD,

    /** Allowed, but not enough free space: say how much is needed, offer no download. */
    NEEDS_SPACE,

    /** Locked: the existing pack offer, then Download. */
    PURCHASE_PACK,

    /** The phone cannot run it, or the gate says so: the row says so and no download is offered. */
    UNSUPPORTED,

    /** Switched off for everyone: no row. */
    HIDDEN,
    ;

    companion object {
        fun decide(gate: GateDecision, support: VoiceDeviceSupport): VoiceModelOffer =
            when {
                gate is GateDecision.Hidden -> HIDDEN
                support == VoiceDeviceSupport.UNSUPPORTED || gate is GateDecision.Unsupported || gate is GateDecision.LimitReached -> UNSUPPORTED
                gate is GateDecision.Locked -> PURCHASE_PACK
                support == VoiceDeviceSupport.NEEDS_SPACE -> NEEDS_SPACE
                else -> DOWNLOAD
            }
    }
}

/** Why the last install stopped, as the screen words it. [OTHER] covers every code the screen has no words for. */
enum class VoiceModelProblem { NO_SPACE, NETWORK, APP_TOO_OLD, DAMAGED, SLOW_PHONE, OTHER }

/** Everything the Voice model screen and the mic entry points show. Values come from the manifest, the device check and the install record. */
data class VoiceModelView(
    val offer: VoiceModelOffer,
    val install: VoiceInstallState,
    val problem: VoiceModelProblem? = null,
    /** The installed version, when a model is in place. */
    val version: String? = null,
    val doneBytes: Long = 0,
    val totalBytes: Long = 0,
    /** From the manifest; 0 when there is none. */
    val sizeBytes: Long = 0,
    val needsRamMb: Int = 0,
    val needsSdk: Int = 0,
    val phoneRamMb: Long = 0,
    val fitsPhone: Boolean = false,
    /** Bytes the phone still needs to free before it can download; 0 when there is room. */
    val spaceShortBytes: Long = 0,
    /** The engine a tap on the mic would use now, null when neither is ready. */
    val engine: SpeechEngine? = null,
) {
    /** True when there is something to show: a manifest, an installed model or a download in flight. */
    val running: Boolean get() = install in setOf(VoiceInstallState.DOWNLOADING, VoiceInstallState.VERIFYING, VoiceInstallState.SELF_TEST)
}

enum class VoiceRestoreResult { RESTORED, NOTHING_TO_RESTORE, NEEDS_SIGN_IN, NOT_NOW }

/**
 * The Voice model screen's and the mic's view of the model: state, progress and the few things a person can do (S8-C4, C6).
 * Implemented in :app over the installer, the download job, the gate and the existing billing restore. Features never see :core:voice.
 */
interface VoiceModelController {
    /** Refreshes while collected: faster while a download runs. */
    val view: Flow<VoiceModelView>

    /** Starts (or resumes) the download. Does nothing unless the offer is DOWNLOAD. Wi-Fi only. */
    fun download()

    fun pause()

    /** Cancel: the job stops and the parts are thrown away. */
    suspend fun cancel()

    /** Delete from Settings: every file gone, voice model unloaded. */
    suspend fun remove()

    /** Uses the existing purchase restore. Asks for sign-in first when needed (the result says so). */
    suspend fun restore(): VoiceRestoreResult
}
