package app.pennypulse.core.ailocal

import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.io.File
import java.io.InputStream

/**
 * Where the local model is in its life (LLD 15 §3), for a model loaded from a file (I4). The download states (Downloading, Paused,
 * Verifying a hash from the manifest) join this machine with the Play AI pack (I5, after a real model exists).
 */
enum class InstallState { NOT_INSTALLED, COPYING, LOADING, SELF_TEST, READY, MARGINAL, FAILED }

enum class InstallEvent { START, SAVED, LOADED, PASSED, SLOW_OR_WRONG, FAILED, REMOVED }

/** The allowed moves, and nothing else: an install can't skip its self-test, and only a settled model can be removed. */
object InstallMachine {
    private val settled = setOf(InstallState.NOT_INSTALLED, InstallState.READY, InstallState.MARGINAL, InstallState.FAILED)

    fun next(
        from: InstallState,
        event: InstallEvent,
    ): InstallState? =
        when (event) {
            InstallEvent.START -> InstallState.COPYING.takeIf { from in settled }
            InstallEvent.SAVED -> InstallState.LOADING.takeIf { from == InstallState.COPYING }
            InstallEvent.LOADED -> InstallState.SELF_TEST.takeIf { from == InstallState.LOADING }
            InstallEvent.PASSED -> InstallState.READY.takeIf { from == InstallState.SELF_TEST }
            InstallEvent.SLOW_OR_WRONG -> InstallState.MARGINAL.takeIf { from == InstallState.SELF_TEST }
            InstallEvent.FAILED -> InstallState.FAILED.takeIf { from in setOf(InstallState.COPYING, InstallState.LOADING, InstallState.SELF_TEST) }
            InstallEvent.REMOVED -> InstallState.NOT_INSTALLED.takeIf { from in settled }
        }
}

/** The installed model as stored on the phone. [reason] says why the last install failed. */
data class InstalledModel(
    val state: InstallState = InstallState.NOT_INSTALLED,
    val path: String? = null,
    val modelId: String? = null,
    val sizeBytes: Long = 0,
    val sha256: String? = null,
    val report: SelfTestReport? = null,
    val reason: String? = null,
) {
    /** A model that passed (READY) or was kept although slow or wrong (MARGINAL: cloud preferred when the plan allows). */
    val usable: Boolean get() = path != null && (state == InstallState.READY || state == InstallState.MARGINAL)

    /**
     * Good enough for Home's note box: a slow model still reads notes, but one that got an amount wrong in
     * its self-test does not (money is never guessed).
     */
    val readsNotes: Boolean get() = usable && (state == InstallState.READY || report?.let { it.amountsRight == it.total } == true)

    /**
     * A record left mid-install (the app was closed while copying or testing) settles: the model that was in place before keeps its
     * last result, and with none the record is FAILED. Nothing is ever left half-installed.
     */
    fun settled(): InstalledModel =
        when (state) {
            InstallState.COPYING, InstallState.LOADING, InstallState.SELF_TEST ->
                if (path !=
                    null
                ) {
                    copy(
                        state = if (report?.passed ==
                            true
                        ) {
                            InstallState.READY
                        } else {
                            InstallState.MARGINAL
                        },
                    )
                } else {
                    InstalledModel(InstallState.FAILED, reason = INTERRUPTED)
                }
            else -> this
        }

    companion object {
        const val INTERRUPTED = "interrupted"
    }
}

/** Port: the installed model's record, on the phone, never in the backup. */
interface LocalModelStore {
    suspend fun read(): InstalledModel

    suspend fun write(model: InstalledModel)
}

/** A model file the storage holds. */
data class StoredFile(val path: String, val sizeBytes: Long, val sha256: String)

/** Port: model files in `noBackupFilesDir` (LLD 15 §3; never in Drive backup, re-installed on a new phone). */
interface ModelStorage {
    /** Copies the file to a staging place and hashes it. */
    suspend fun stage(open: () -> InputStream): PennyResult<StoredFile>

    /** Moves a staged file into place (atomically), replacing the installed one. */
    suspend fun promote(staged: StoredFile): StoredFile

    suspend fun delete(path: String)
}

/**
 * Installs a model from a file (I4, debug and internal builds): copy → load → 20-sentence self-test and speed check → READY or
 * MARGINAL. The installed model is replaced only when the new one loaded and was tested; a file no runtime reads, or one that breaks,
 * leaves the old model as it was (LLD 15 lifetime promise). Every move goes through [InstallMachine].
 */
class LocalModelInstaller(
    private val store: LocalModelStore,
    private val storage: ModelStorage,
    private val runtime: ModelRuntime,
    private val host: ModelHost,
    private val selfTest: SelfTest,
) {
    suspend fun install(open: () -> InputStream): InstalledModel {
        val before = store.read().settled()
        var state = move(before.state, InstallEvent.START)
        store.write(before.copy(state = state, reason = null))
        val staged = when (val r = storage.stage(open)) {
            is PennyResult.Ok -> r.value
            is PennyResult.Err -> return failed(before, state, reasonOf(r.error, "copy_failed"))
        }
        state = move(state, InstallEvent.SAVED)
        store.write(before.copy(state = state))
        val model = when (val r = runtime.load(File(staged.path))) {
            is PennyResult.Ok -> r.value
            is PennyResult.Err -> {
                storage.delete(staged.path)
                return failed(before, state, reasonOf(r.error, HostFailure.LOAD_FAILED.code))
            }
        }
        state = move(state, InstallEvent.LOADED)
        store.write(before.copy(state = state))
        val report = try {
            selfTest.run(model)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") ignored: Exception) {
            storage.delete(staged.path)
            return failed(before, state, HostFailure.CRASHED.code)
        } finally {
            model.close()
        }
        state = move(state, if (report.passed) InstallEvent.PASSED else InstallEvent.SLOW_OR_WRONG)
        host.release()
        val placed = storage.promote(staged)
        before.path?.takeIf { it != placed.path }?.let { storage.delete(it) }
        return InstalledModel(state, placed.path, model.id, placed.sizeBytes, placed.sha256, report).also { store.write(it) }
    }

    /** Settings → remove the local model: unloaded, its file deleted, the phone back to the cloud path. */
    suspend fun remove(): InstalledModel {
        val now = store.read().settled()
        val state = move(now.state, InstallEvent.REMOVED)
        host.release()
        now.path?.let { storage.delete(it) }
        return InstalledModel(state).also { store.write(it) }
    }

    /** A failed install keeps the model the phone had; with none, the record says FAILED and why. */
    private suspend fun failed(
        before: InstalledModel,
        state: InstallState,
        reason: String,
    ): InstalledModel {
        move(state, InstallEvent.FAILED)
        val kept = if (before.usable) before.copy(reason = reason) else InstalledModel(InstallState.FAILED, reason = reason)
        store.write(kept)
        return kept
    }

    private fun move(
        from: InstallState,
        event: InstallEvent,
    ): InstallState = requireNotNull(InstallMachine.next(from, event)) { "install: $event is not allowed from $from" }

    private fun reasonOf(
        e: PennyError,
        fallback: String,
    ): String =
        when (e) {
            is PennyError.NotAllowed -> e.reason
            is PennyError.Unexpected -> e.code
            else -> fallback
        }
}
