package app.pennypulse.domain.localmodel

import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.StatedTime
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.voice.VoiceInstallState
import app.pennypulse.domain.voice.VoiceModelOffer
import app.pennypulse.domain.voice.VoiceModelView
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/**
 * Where one on-phone model stands for Home's note box (Charan's home, Udit 19 Dec 2026): the text box shows only with the text model
 * ready, Voice only with the voice model ready; a person who has the model in their plan but not on the phone gets a download.
 */
sealed interface ModelAvailability {
    /** Not in the plan, switched off, or the phone can't run it: nothing is shown for it. */
    data object NotOffered : ModelAvailability

    /** In the plan, not on the phone. [spaceShortBytes] > 0 means the phone must free that much first. */
    data class CanDownload(val sizeBytes: Long, val spaceShortBytes: Long = 0, val failed: Boolean = false) : ModelAvailability

    /** On its way: downloading, checking or testing. [paused] when the download waits (Wi-Fi, or the person paused it). */
    data class Downloading(val doneBytes: Long, val totalBytes: Long, val paused: Boolean = false) : ModelAvailability

    data object Ready : ModelAvailability

    companion object {
        /** The voice model as the note box sees it. MARGINAL still counts: it works, just slowly. */
        fun of(v: VoiceModelView): ModelAvailability =
            when {
                v.install == VoiceInstallState.READY || v.install == VoiceInstallState.MARGINAL || v.install == VoiceInstallState.UPDATING -> Ready
                v.offer == VoiceModelOffer.HIDDEN || v.offer == VoiceModelOffer.UNSUPPORTED || v.offer == VoiceModelOffer.PURCHASE_PACK -> NotOffered
                v.running || v.install == VoiceInstallState.PAUSED ->
                    Downloading(v.doneBytes, v.totalBytes, paused = v.install == VoiceInstallState.PAUSED)
                else -> CanDownload(v.sizeBytes, v.spaceShortBytes, failed = v.install == VoiceInstallState.FAILED)
            }

        /** What the gate and the install record say for a model with one file (the text model). */
        fun of(gate: GateDecision, install: TextModelInstall, sizeBytes: Long, spaceShortBytes: Long, phoneCanRun: Boolean): ModelAvailability =
            when {
                install.state == TextModelState.READY && gate is GateDecision.Allowed -> Ready
                gate !is GateDecision.Allowed || !phoneCanRun || sizeBytes <= 0 -> NotOffered
                install.state == TextModelState.DOWNLOADING || install.state == TextModelState.VERIFYING || install.state == TextModelState.SELF_TEST ->
                    Downloading(install.doneBytes, sizeBytes)
                install.state == TextModelState.PAUSED -> Downloading(install.doneBytes, sizeBytes, paused = true)
                else -> CanDownload(sizeBytes, spaceShortBytes, failed = install.state == TextModelState.FAILED)
            }
    }
}

/** The text model's install, as its record keeps it. */
enum class TextModelState { NOT_INSTALLED, DOWNLOADING, PAUSED, VERIFYING, SELF_TEST, READY, FAILED }

data class TextModelInstall(val state: TextModelState = TextModelState.NOT_INSTALLED, val doneBytes: Long = 0, val reason: String? = null)

/**
 * The local text model's download (Qwen2.5-0.5B-Instruct, hosted on R2 apart from the voice model). Implemented in :app over the
 * installer, the download job and the gate (`slm_logging`); features never see the runtime.
 */
interface TextModelController {
    val availability: Flow<ModelAvailability>

    /** Starts or resumes the download, over Wi-Fi only unless the person chose [mobileData]; nothing unless it is offered. */
    fun download(mobileData: Boolean = false)

    fun pause()

    /** Every file gone, the model unloaded. */
    suspend fun remove()
}

/** One line of a note, read into an entry Home can log as it is. */
data class NoteEntry(
    val line: String,
    val mode: AddMode,
    val amount: Money,
    val categoryId: String,
    val accountId: String,
    val date: LocalDate,
    val note: String?,
    val time: StatedTime? = null,
    val daypart: Daypart? = null,
    /** The category is the small on-phone model's guess, not a word the rules or this person's history know: it goes to review. */
    val guessed: Boolean = false,
    /** The line named the account; otherwise it is the primary one, which a later edit of the line leaves alone. */
    val accountSaid: Boolean = false,
)

/** Something in a line that could not be logged, with what could be read of it, so Penny can ask for the rest. */
data class NoteOpen(
    val line: String,
    val gap: NoteGap,
    val item: String,
    val mode: AddMode = AddMode.EXPENSE,
    val amount: Money? = null,
    val categoryId: String? = null,
)

/** Why a line could not be logged as written: it stays in the note so the person can fix it. */
enum class NoteGap { AMOUNT, CATEGORY, ACCOUNT, TRANSFER, UNREAD }

/** Why Penny cloud could not help with a line this phone couldn't finish; [NONE] when it did, or wasn't needed. */
enum class NoteCloudStop { NONE, SIGN_IN, NOTICE, OFFLINE, LIMIT, FAILED }

data class NoteLeftover(val line: String, val gap: NoteGap)

data class NoteRead(
    val entries: List<NoteEntry>,
    val leftover: List<NoteLeftover>,
    val cloud: NoteCloudStop = NoteCloudStop.NONE,
    val open: List<NoteOpen> = emptyList(),
)

/** Whether Penny cloud can read this person's notes: it is in their plan and they are signed in. */
fun interface NoteCloudAccess {
    suspend fun available(): Boolean
}

/**
 * Port: reads lines of a note, one or more entries per line (Udit, 22 Dec 2026: the text box works for everyone). The phone reads what it can by itself,
 * with the text model when it is installed; a line it can't finish goes to Penny cloud, masked like a chat message, when the plan, the
 * sign-in and the one-time notice allow it. An entry without an account takes the primary account. What is complete is returned as
 * entries; the rest comes back as [NoteRead.open] with what could be read, and its line in [NoteRead.leftover] (Udit, 25 Dec 2026).
 */
fun interface NoteReader {
    /** [day] is the day of the note: entries without a date of their own happened on it. Null means today. */
    suspend fun read(text: String, day: LocalDate?): PennyResult<NoteRead>
}

/**
 * The text model in the signed config, `models.text` (docs/formats/config.md): one file on its own host folder, separate from the voice
 * model (Charan's home item 8). A section that does not parse offers nothing, never a guessed file.
 */
data class TextModelManifest(
    val modelId: String,
    val version: String,
    val baseUrl: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val minAppVersion: Int,
    val minRamMb: Long,
    val minSdk: Int,
    /** Free space needed, as a multiple of the file: the part file plus the installed copy. */
    val spaceFactor: Long,
) {
    companion object {
        private val SHA = Regex("[0-9a-f]{64}")

        /** From the section's plain values (strings, longs, maps); null when anything required is missing or wrong. */
        @Suppress("CyclomaticComplexMethod")
        fun parse(section: Any?): TextModelManifest? {
            val m = section as? Map<*, *> ?: return null
            val file = m["file"] as? Map<*, *> ?: return null
            val bar = m["deviceBar"] as? Map<*, *> ?: emptyMap<String, Any>()
            val baseUrl = (m["baseUrl"] as? String)?.takeIf { it.startsWith("https://") } ?: return null
            val name = (file["name"] as? String)?.takeIf { it.isNotBlank() && '/' !in it } ?: return null
            val size = (file["sizeBytes"] as? Long)?.takeIf { it > 0 } ?: return null
            val sha = (file["sha256"] as? String)?.lowercase()?.takeIf { SHA.matches(it) } ?: return null
            return TextModelManifest(
                modelId = m["modelId"] as? String ?: return null,
                version = m["version"] as? String ?: return null,
                baseUrl = baseUrl,
                fileName = name,
                sizeBytes = size,
                sha256 = sha,
                minAppVersion = (m["minAppVersion"] as? Long)?.toInt() ?: 0,
                minRamMb = bar["minRamMb"] as? Long ?: 0,
                minSdk = (bar["minSdk"] as? Long)?.toInt() ?: 0,
                spaceFactor = bar["spaceFactor"] as? Long ?: 2,
            )
        }
    }
}
