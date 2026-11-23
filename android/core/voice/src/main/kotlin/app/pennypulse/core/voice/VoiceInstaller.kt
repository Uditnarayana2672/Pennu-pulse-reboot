package app.pennypulse.core.voice

import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.voice.VoiceDeviceSupport
import app.pennypulse.domain.voice.VoiceFileRole
import app.pennypulse.domain.voice.VoiceInstallState
import app.pennypulse.domain.voice.VoiceModelFile
import app.pennypulse.domain.voice.VoiceModelManifest
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Why an install did not happen or stopped. Codes, for the screen to word and for tests. */
object VoiceInstallReason {
    const val LOCKED = "locked"
    const val HIDDEN = "hidden"
    const val UNSUPPORTED_GATE = "unsupported"
    const val UNSUPPORTED_DEVICE = "unsupported_device"
    const val NO_SPACE = "no_space"
    const val APP_TOO_OLD = "app_too_old"
    const val NETWORK = "network"
    const val SHORT_FILE = "short_file"
    const val HASH_MISMATCH = "hash_mismatch"
    const val BAD_CLIP = "bad_clip"
    const val LOAD_FAILED = "load_failed"
    const val CRASHED = "crashed"
    const val MOVE_FAILED = "move_failed"
}

data class VoiceProgress(val doneBytes: Long, val totalBytes: Long)

/** Port: fetches one file of the manifest into [target], carrying on from the bytes already there. Only the approved host (the manifest's `baseUrl`). */
fun interface ModelDelivery {
    suspend fun fetch(manifest: VoiceModelManifest, file: VoiceModelFile, target: File, onBytes: (Long) -> Unit): PennyResult<Unit>
}

/**
 * Installs the voice model from the manifest (S8-C6, Part C1): gate and device bar first, then download into a staging folder, check every
 * hash, self-test, and only then move it into `root/<version>`. Until the new one passes, the old one keeps working; a bad file or a failed
 * test never replaces it. Pausing is cancelling the coroutine: the parts stay and the next [install] carries on. [root] is `models/voice`.
 */
class VoiceModelInstaller(
    private val root: File,
    private val store: VoiceModelStore,
    private val delivery: ModelDelivery,
    private val tester: VoiceSelfTester,
    private val deviceFacts: () -> VoiceDeviceFacts,
    private val gate: () -> GateDecision,
    private val appVersion: Int,
    private val releaseVoice: suspend () -> Unit,
    private val io: CoroutineDispatcher,
) {
    private val lock = Mutex()

    @Volatile private var active = false
    private val progressFlow = MutableStateFlow<VoiceProgress?>(null)

    /** Bytes done of the running download, null when none runs. */
    val progress: StateFlow<VoiceProgress?> = progressFlow

    /** The record. A record that says "downloading" while nothing runs (the app was closed) reads as paused. */
    fun status(): VoiceInstalled = store.read().let { if (active) it else it.settled() }

    suspend fun install(manifest: VoiceModelManifest): VoiceInstalled =
        lock.withLock {
            active = true
            try {
                withContext(io) { run(manifest) }
            } finally {
                active = false
                progressFlow.value = null
            }
        }

    /** Throws away a paused or failed download's parts. A working model stays; with none the state is NOT_INSTALLED. */
    suspend fun discardPending(): VoiceInstalled =
        lock.withLock {
            withContext(io) {
                val now = store.read().settled()
                val next = VoiceInstallMachine.next(now.state, VoiceInstallEvent.CANCELLED)
                stagingDirs().forEach { it.deleteRecursively() }
                val kept = when {
                    next == null -> now
                    now.current != null -> VoiceInstalled(if (now.current.marginal) VoiceInstallState.MARGINAL else VoiceInstallState.READY, now.current)
                    else -> VoiceInstalled()
                }
                kept.also { store.write(it) }
            }
        }

    /** Settings → delete: unloaded, every file gone, state NOT_INSTALLED. Does nothing while a download runs: stop that first. */
    suspend fun remove(): VoiceInstalled {
        if (active) return status()
        return lock.withLock {
            releaseVoice()
            withContext(io) {
                val now = store.read().settled()
                if (VoiceInstallMachine.next(now.state, VoiceInstallEvent.REMOVED) == null) return@withContext now
                root.listFiles()?.filter { it.isDirectory }?.forEach { it.deleteRecursively() }
                VoiceInstalled().also { store.write(it) }
            }
        }
    }

    private suspend fun run(manifest: VoiceModelManifest): VoiceInstalled {
        val before = store.read().settled()
        val staging = File(root, STAGING_PREFIX + manifest.version)
        refusal(before, manifest, stagedBytes(staging))?.let { reason -> return before.copy(reason = reason).also { store.write(it) } }
        if (before.current?.version == manifest.version && before.state in setOf(VoiceInstallState.READY, VoiceInstallState.MARGINAL)) return before
        var state = move(before.state, VoiceInstallEvent.START)
        store.write(before.copy(state = state, pendingVersion = manifest.version, reason = null))
        try {
            staging.mkdirs()
            download(manifest, staging)?.let { return stopped(before, it) }
            state = move(state, VoiceInstallEvent.DOWNLOADED).also { save(before, manifest, it) }
            verify(manifest, staging)?.let { return stopped(before, it, discardParts = true) }
            state = move(state, VoiceInstallEvent.VERIFIED).also { save(before, manifest, it) }
            releaseVoice()
            val report = selfTest(manifest, staging) ?: return stopped(before, VoiceInstallReason.LOAD_FAILED, discardParts = true)
            if (report.failure != null) return stopped(before, report.failure, discardParts = true)
            state = move(state, if (report.report?.passed != false) VoiceInstallEvent.PASSED else VoiceInstallEvent.SLOW_OR_WRONG)
            return promote(manifest, staging, state, report.report) ?: stopped(before, VoiceInstallReason.MOVE_FAILED, discardParts = true)
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                store.write(
                    store.read().let {
                        it.copy(
                            state =
                            VoiceInstallMachine.next(it.state, VoiceInstallEvent.INTERRUPTED) ?: it.state,
                        )
                    },
                )
            }
            throw e
        }
    }

    private fun refusal(before: VoiceInstalled, manifest: VoiceModelManifest, staged: Long): String? =
        when (gate()) {
            GateDecision.Allowed -> null
            GateDecision.Locked -> VoiceInstallReason.LOCKED
            GateDecision.Hidden -> VoiceInstallReason.HIDDEN
            else -> VoiceInstallReason.UNSUPPORTED_GATE
        } ?: when {
            manifest.minAppVersion > appVersion -> VoiceInstallReason.APP_TOO_OLD
            before.current?.version == manifest.version && before.state in setOf(VoiceInstallState.READY, VoiceInstallState.MARGINAL) -> null
            else -> when (VoiceDeviceCheck.assess(deviceFacts(), manifest, staged)) {
                VoiceDeviceSupport.UNSUPPORTED -> VoiceInstallReason.UNSUPPORTED_DEVICE
                VoiceDeviceSupport.NEEDS_SPACE -> VoiceInstallReason.NO_SPACE
                VoiceDeviceSupport.SUPPORTED -> null
            }
        }

    /** Returns a reason when the download stopped. Files already complete are skipped, partial ones carry on. */
    private suspend fun download(manifest: VoiceModelManifest, staging: File): String? {
        var done = 0L
        progressFlow.value = VoiceProgress(0, manifest.totalBytes)
        for (file in manifest.files) {
            coroutineContext.ensureActive()
            val target = File(staging, file.name)
            if (target.exists() && target.length() > file.sizeBytes) target.delete()
            if (target.length() < file.sizeBytes) {
                val base = done
                val result = delivery.fetch(manifest, file, target) { bytes -> progressFlow.value = VoiceProgress(base + bytes, manifest.totalBytes) }
                if (result is PennyResult.Err) return VoiceInstallReason.NETWORK
            }
            if (target.length() != file.sizeBytes) return VoiceInstallReason.SHORT_FILE
            done += file.sizeBytes
            progressFlow.value = VoiceProgress(done, manifest.totalBytes)
        }
        return null
    }

    /** A file whose hash differs is deleted, so the next try fetches it again; the ones that matched stay. */
    private suspend fun verify(manifest: VoiceModelManifest, staging: File): String? {
        for (file in manifest.files) {
            val target = File(staging, file.name)
            if (sha256(target) != file.sha256) {
                target.delete()
                return VoiceInstallReason.HASH_MISMATCH
            }
        }
        return null
    }

    private class Tested(val report: VoiceSelfTestReport?, val failure: String?)

    private suspend fun selfTest(manifest: VoiceModelManifest, staging: File): Tested? {
        if (manifest.selfTest.isEmpty()) return Tested(null, null)
        val files = filesOf(manifest, staging) ?: return null
        val clips = manifest.selfTest.map { VoiceSelfTestInput(it, File(staging, it.file)) }
        return when (val r = tester.run(files, clips)) {
            is PennyResult.Ok -> Tested(r.value, null)
            is PennyResult.Err -> Tested(null, (r.error as? PennyError.Unexpected)?.code ?: VoiceInstallReason.LOAD_FAILED)
        }
    }

    private fun filesOf(manifest: VoiceModelManifest, dir: File): VoiceModelFiles? {
        fun f(role: VoiceFileRole) = manifest.file(role)?.let { File(dir, it.name) }
        return VoiceModelFiles(
            f(VoiceFileRole.ENCODER) ?: return null,
            f(VoiceFileRole.DECODER) ?: return null,
            f(VoiceFileRole.TOKENS) ?: return null,
            f(VoiceFileRole.VAD) ?: return null,
        )
    }

    /** Staging folder → `root/<version>`, then the record, then the old version's folder. A crash in between leaves a folder the next install removes. */
    private fun promote(manifest: VoiceModelManifest, staging: File, state: VoiceInstallState, report: VoiceSelfTestReport?): VoiceInstalled? {
        val target = File(root, manifest.version)
        target.deleteRecursively()
        if (!staging.renameTo(target)) return null
        fun name(role: VoiceFileRole): String? = manifest.file(role)?.name
        val installed = InstalledVoice(
            version = manifest.version,
            modelId = manifest.modelId,
            marginal = state == VoiceInstallState.MARGINAL,
            sizeBytes = manifest.totalBytes,
            encoder = name(VoiceFileRole.ENCODER) ?: return null,
            decoder = name(VoiceFileRole.DECODER) ?: return null,
            tokens = name(VoiceFileRole.TOKENS) ?: return null,
            vad = name(VoiceFileRole.VAD) ?: return null,
            report = report,
        )
        val record = VoiceInstalled(state, installed)
        store.write(record)
        root.listFiles()?.filter { it.isDirectory && it.name != manifest.version }?.forEach { it.deleteRecursively() }
        return record
    }

    /** The try ends without a new model: the old one (or FAILED) is the record. Parts stay unless they cannot be trusted. */
    private fun stopped(before: VoiceInstalled, reason: String, discardParts: Boolean = false): VoiceInstalled {
        if (discardParts) stagingDirs().forEach { it.deleteRecursively() }
        return before.stoppedWith(reason).also { store.write(it) }
    }

    private fun save(before: VoiceInstalled, manifest: VoiceModelManifest, state: VoiceInstallState) =
        store.write(before.copy(state = state, pendingVersion = manifest.version, reason = null))

    private fun stagingDirs(): List<File> = root.listFiles()?.filter { it.isDirectory && it.name.startsWith(STAGING_PREFIX) }.orEmpty()

    /** Bytes of a paused download that are already on the phone (resuming does not ask for the space twice). */
    fun stagedBytes(): Long = stagingDirs().sumOf { stagedBytes(it) }

    private fun stagedBytes(staging: File): Long = staging.listFiles()?.sumOf { it.length() } ?: 0L

    private fun move(from: VoiceInstallState, event: VoiceInstallEvent): VoiceInstallState =
        requireNotNull(VoiceInstallMachine.next(from, event)) { "voice install: $event is not allowed from $from" }

    private suspend fun sha256(file: File): String? {
        if (!file.exists()) return null
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                coroutineContext.ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val STAGING_PREFIX = ".staging-"
        const val BUFFER = 64 * 1024
    }
}

/**
 * Hands the installed files to [VoiceHost] on every load (S8-C4, Part C4). The gate is asked each time, so moving `voice_local` to pack-only
 * (or switching it off) takes effect on the next use without deleting the file. Null: nothing to load, or not allowed.
 */
class VoiceModelLocator(private val root: File, private val store: VoiceModelStore, private val gate: () -> GateDecision) {
    fun files(): VoiceModelFiles? {
        if (gate() !is GateDecision.Allowed) return null
        val c = store.read().current ?: return null
        val dir = File(root, c.version)
        val files = VoiceModelFiles(File(dir, c.encoder), File(dir, c.decoder), File(dir, c.tokens), File(dir, c.vad))
        return files.takeIf { listOf(it.encoder, it.decoder, it.tokens, it.vad).all(File::isFile) }
    }

    /** For EngineChooser. */
    fun installState(): VoiceInstallState = store.read().settled().chooserState

    companion object {
        /** The key the installer and the locator are asked about. */
        const val KEY = FeatureKeys.VOICE_LOCAL
    }
}
