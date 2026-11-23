package app.pennypulse.core.voice

import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.voice.VoiceModelManifest

/** What the phone reports about itself. Read by an Android adapter in :app. */
data class VoiceDeviceFacts(val abis: Set<String>, val sdk: Int, val totalRamBytes: Long, val freeStorageBytes: Long)

enum class VoiceDeviceSupport { SUPPORTED, NEEDS_SPACE, UNSUPPORTED }

/** The device bar comes from the manifest (S8-C7, LLD 15 §1): ABI, Android version, RAM, and free space of [VoiceModelManifest.deviceBar] x size. */
object VoiceDeviceCheck {
    private const val MB = 1_048_576L

    /** [alreadyStagedBytes] is what a paused download already holds, so resuming does not ask for space twice. */
    fun assess(facts: VoiceDeviceFacts, manifest: VoiceModelManifest, alreadyStagedBytes: Long = 0): VoiceDeviceSupport {
        val bar = manifest.deviceBar
        return when {
            facts.abis.none { it in bar.abis } || facts.sdk < bar.minSdk || facts.totalRamBytes < bar.minRamMb * MB -> VoiceDeviceSupport.UNSUPPORTED
            facts.freeStorageBytes + alreadyStagedBytes < bar.spaceFactor * manifest.totalBytes -> VoiceDeviceSupport.NEEDS_SPACE
            else -> VoiceDeviceSupport.SUPPORTED
        }
    }
}

/** What the Voice model screen offers (S8-C4). The unsupported phone is decided here, from the device check, not in the gate (Phase 0 answer o). */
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
