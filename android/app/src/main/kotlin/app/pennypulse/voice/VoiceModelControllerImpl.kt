package app.pennypulse.voice

import android.content.Context
import app.pennypulse.core.billing.BillingService
import app.pennypulse.core.billing.RestoreOutcome
import app.pennypulse.core.voice.VoiceDeviceCheck
import app.pennypulse.core.voice.VoiceInstallReason
import app.pennypulse.core.voice.VoiceModelInstaller
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.voice.EngineChoice
import app.pennypulse.domain.voice.SpeechRoute
import app.pennypulse.domain.voice.VoiceDeviceSupport
import app.pennypulse.domain.voice.VoiceModelController
import app.pennypulse.domain.voice.VoiceModelOffer
import app.pennypulse.domain.voice.VoiceModelProblem
import app.pennypulse.domain.voice.VoiceModelView
import app.pennypulse.domain.voice.VoiceRestoreResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

/**
 * What the Voice model screen and the mic read and do (P14 part E0), over the installer, the download job, the gate and the existing
 * purchase restore. It only reads the gate (never a plan name, S8-C4) and the device check decides "this phone cannot run it".
 */
class VoiceModelControllerImpl(
    private val context: Context,
    private val installer: VoiceModelInstaller,
    private val downloads: VoiceDownloads,
    private val manifests: ConfigVoiceManifest,
    private val gate: FeatureGate,
    private val route: SpeechRoute,
    private val billing: BillingService,
) : VoiceModelController {
    override val view: Flow<VoiceModelView> =
        flow {
            while (true) {
                val v = compute()
                emit(v)
                delay(if (v.running) FAST_MS else SLOW_MS)
            }
        }.distinctUntilChanged()

    override fun download() {
        val manifest = manifests.current() ?: return
        val support = VoiceDeviceCheck.assess(voiceDeviceFacts(context), manifest, installer.stagedBytes())
        if (VoiceModelOffer.decide(gate.canUse(FeatureKeys.VOICE_LOCAL), support) == VoiceModelOffer.DOWNLOAD) downloads.start()
    }

    override fun pause() = downloads.pause()

    override suspend fun cancel() = downloads.cancel()

    override suspend fun remove() {
        downloads.pause()
        installer.remove()
    }

    override suspend fun restore(): VoiceRestoreResult =
        when (billing.restore()) {
            is RestoreOutcome.Restored -> VoiceRestoreResult.RESTORED
            RestoreOutcome.NothingToRestore -> VoiceRestoreResult.NOTHING_TO_RESTORE
            RestoreOutcome.NeedsSignIn -> VoiceRestoreResult.NEEDS_SIGN_IN
            RestoreOutcome.NotNow -> VoiceRestoreResult.NOT_NOW
        }

    @Suppress("CyclomaticComplexMethod")
    private suspend fun compute(): VoiceModelView {
        val record = installer.status()
        val manifest = manifests.current()
        val staged = installer.stagedBytes()
        val facts = voiceDeviceFacts(context)
        val support = manifest?.let { VoiceDeviceCheck.assess(facts, it, staged) } ?: VoiceDeviceSupport.UNSUPPORTED
        val offer = if (manifest == null && record.current == null) {
            VoiceModelOffer.HIDDEN
        } else {
            VoiceModelOffer.decide(gate.canUse(FeatureKeys.VOICE_LOCAL), support)
        }
        val progress = installer.progress.value
        val bar = manifest?.deviceBar
        val engine = when (val c = route.choose(null)) {
            is EngineChoice.Use -> c.engine
            is EngineChoice.AskPermission -> c.engine
            EngineChoice.NotAvailable -> null
        }
        return VoiceModelView(
            offer = offer,
            install = record.state,
            problem = record.reason?.let(::problem),
            version = record.current?.version,
            doneBytes = progress?.doneBytes ?: staged,
            totalBytes = progress?.totalBytes ?: manifest?.totalBytes ?: 0,
            sizeBytes = manifest?.totalBytes ?: record.current?.sizeBytes ?: 0,
            needsRamMb = bar?.minRamMb ?: 0,
            needsSdk = bar?.minSdk ?: 0,
            phoneRamMb = facts.totalRamBytes / MB,
            fitsPhone = support != VoiceDeviceSupport.UNSUPPORTED && manifest != null,
            spaceShortBytes = if (manifest == null) 0 else (bar!!.spaceFactor * manifest.totalBytes - facts.freeStorageBytes - staged).coerceAtLeast(0),
            engine = engine,
        )
    }

    private fun problem(reason: String): VoiceModelProblem =
        when (reason) {
            VoiceInstallReason.NO_SPACE -> VoiceModelProblem.NO_SPACE
            VoiceInstallReason.NETWORK, VoiceInstallReason.SHORT_FILE -> VoiceModelProblem.NETWORK
            VoiceInstallReason.APP_TOO_OLD -> VoiceModelProblem.APP_TOO_OLD
            VoiceInstallReason.HASH_MISMATCH, VoiceInstallReason.LOAD_FAILED -> VoiceModelProblem.DAMAGED
            VoiceInstallReason.BAD_CLIP -> VoiceModelProblem.SLOW_PHONE
            else -> VoiceModelProblem.OTHER
        }

    private companion object {
        const val MB = 1_048_576L
        const val FAST_MS = 500L
        const val SLOW_MS = 3_000L
    }
}
