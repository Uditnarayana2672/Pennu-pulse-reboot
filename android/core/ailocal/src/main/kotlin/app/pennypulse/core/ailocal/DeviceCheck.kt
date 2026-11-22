package app.pennypulse.core.ailocal

/** What the phone reports about itself (read by an Android adapter in :app). */
data class DeviceFacts(val arm64: Boolean, val sdk: Int, val totalRamBytes: Long, val freeStorageBytes: Long)

/**
 * The bar a phone must clear (LLD 15 §1). Defaults are the decided ones; they move to config with the model manifest (step 11).
 * [minRamBytes] is 5.5 GB because a "6 GB" phone reports a little less than 6 GB to apps.
 */
data class DeviceBar(val minSdk: Int = ANDROID_12, val minRamBytes: Long = 5_500_000_000L, val modelSizeBytes: Long = DEFAULT_MODEL_BYTES) {
    companion object {
        const val ANDROID_12 = 31
        const val DEFAULT_MODEL_BYTES = 800_000_000L
    }
}

/**
 * Can this phone run the local model (LLD 15 §1, I3)? SUPPORTED, or SUPPORTED but needs space for the download, or UNSUPPORTED (not
 * 64-bit ARM, older than Android 12, or less RAM than the bar). MARGINAL comes later, from the self-test on the real model. The gate
 * reads it through `DeviceCapability`: UNSUPPORTED makes `slm_logging` Unsupported.
 */
enum class DeviceSupport { SUPPORTED, NEEDS_SPACE, MARGINAL, UNSUPPORTED }

object DeviceCheck {
    fun assess(
        facts: DeviceFacts,
        bar: DeviceBar = DeviceBar(),
    ): DeviceSupport =
        when {
            !facts.arm64 || facts.sdk < bar.minSdk || facts.totalRamBytes < bar.minRamBytes -> DeviceSupport.UNSUPPORTED
            facts.freeStorageBytes < 2 * bar.modelSizeBytes -> DeviceSupport.NEEDS_SPACE
            else -> DeviceSupport.SUPPORTED
        }
}
