package app.pennypulse.core.voice

import app.pennypulse.domain.voice.VoiceDeviceSupport
import app.pennypulse.domain.voice.VoiceModelManifest

/** What the phone reports about itself. Read by an Android adapter in :app. */
data class VoiceDeviceFacts(val abis: Set<String>, val sdk: Int, val totalRamBytes: Long, val freeStorageBytes: Long)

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
