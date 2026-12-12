package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.prepare.WorkflowCard
import app.pennypulse.core.ai.privacy.AccountName
import app.pennypulse.core.ai.privacy.Identity
import app.pennypulse.core.ai.privacy.KeptItem
import app.pennypulse.core.ai.tools.BehaviourRequest
import app.pennypulse.domain.ai.AccountOption
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.EntryOption
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.LearnedHint
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.Understander
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.EntryValues
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.domain.voice.SpokenQuestion
import java.time.LocalDate

/**
 * One message from the person. [locked] when the app is locked (chat needs unlock, R15). [channel] is [Channel.VOICE] for words that were
 * spoken (P14 E3); every gate and every write path treats it exactly like typed text.
 */
data class UserMessage(
    val text: String,
    val locked: Boolean = false,
    val channel: Channel = Channel.CHAT,
    /** A spoken question handed to a new chat: already understood, so no model reads it again (LLD 22 §13). */
    val spoken: SpokenQuestion? = null,
)

/**
 * The short profile that goes with an explanation (LLD 21 §11.1, approved by Udit 22 Nov 2026: exactly these three fields and nothing
 * else): whether quotes are set to encouraging only, the current logging streak in days, and how many whole months Penny has been used.
 * None of it is identity or financial core. The intention, buckets and every other setting stay on the phone.
 */
data class ProfileCard(val encouragingOnly: Boolean = false, val streakDays: Int = 0, val monthsUsing: Int = 0) {
    companion object {
        /** [monthsUsing] counts whole months from [since] to [today] (in [zone]); 0 when unknown or in the future. Never negative. */
        fun of(
            encouragingOnly: Boolean,
            streakDays: Int,
            since: java.time.Instant?,
            today: LocalDate,
            zone: java.time.ZoneId,
        ): ProfileCard =
            ProfileCard(
                encouragingOnly,
                streakDays.coerceAtLeast(0),
                since?.let { java.time.temporal.ChronoUnit.MONTHS.between(it.atZone(zone).toLocalDate(), today).toInt().coerceAtLeast(0) } ?: 0,
            )
    }
}

/** What the phone knows when a message arrives (LLD 21 §4), read fresh for every message. Nothing here leaves the phone unshaped. */
data class ContextSnapshot(
    val language: Language,
    val today: LocalDate,
    val categories: List<CategoryOption> = emptyList(),
    val accounts: List<AccountOption> = emptyList(),
    /** Other words the user uses for an account ("HDFC wala"): masked like the name (LLD 09). */
    val accountAliases: Map<String, List<String>> = emptyMap(),
    val learned: List<LearnedHint> = emptyList(),
    val recentEntries: List<EntryOption> = emptyList(),
    val workflows: List<WorkflowCard> = emptyList(),
    val identity: Identity = Identity(),
    val profile: ProfileCard = ProfileCard(),
    /** Gates 5 and 6 (LLD 21 §7.3): whether a message may leave the phone now, or first needs sign-in or the one-time cloud notice. */
    val cloud: CloudReadiness = CloudReadiness.READY,
    /** Words the user told Penny the meaning of, as category hints for the cloud's understanding call only. */
    val meanings: List<LearnedHint> = emptyList(),
    /** What is left to spend today, minor units, as Home shows it; null with no budget. Routes a small amount to the instant answer (LLD 24 N4). */
    val safeToday: Long? = null,
) {
    val accountNames: List<AccountName> get() = accounts.map { AccountName(it.id, it.name, accountAliases[it.id].orEmpty()) }
}

/** Gates 5 and 6, in that order: signed in, then the one-time cloud notice seen (P13 part H). */
enum class CloudReadiness { READY, NEEDS_SIGN_IN, NEEDS_NOTICE }

/** Port: reads the [ContextSnapshot] from the phone's stores (wired in :core:aicloud). */
fun interface HarnessContext {
    suspend fun snapshot(): ContextSnapshot
}

/** Port: where the cloud adapter reports what it did, as it happens, so the trace shows real events (S7-C11). */
interface CloudSink {
    /** The privacy floor ran from [startMs] to [endMs] (clock millis) and [payload] is exactly what is about to be sent. */
    suspend fun shaped(
        payload: String,
        maskedText: String,
        kept: Set<KeptItem>,
        startMs: Long,
        endMs: Long,
    )

    /** The final check found [leaks]; nothing was sent. */
    suspend fun blocked(
        leaks: List<String>,
        startMs: Long,
        endMs: Long,
    )

    suspend fun stopped(stop: Stop)

    /** The model answered; [text] is its reply exactly as it came, before the phone read it (the cloud step's "What came back"). */
    suspend fun replied(text: String) {}

    /** The call was cut ([reason]) and is tried once more under the same request id, so it cannot be counted twice. */
    suspend fun retried(reason: String) {}
}

/** One question's cloud context: one [requestId] for the question and every ask-back reply to it (PP-D48, R4). */
data class CloudCall(
    val requestId: String,
    val turns: List<String>,
    val identity: Identity,
    val accounts: List<AccountName>,
    val sink: CloudSink,
    val localStep: suspend () -> RunStep? = { null },
    val meanings: List<LearnedHint> = emptyList(),
)

/**
 * Port: whether this message is understood on the phone (P13 part I, S7-C13): a local model is installed and usable and the plan
 * allows `slm_logging`. Then the cloud gates (allowance, sign-in, cloud notice) are not checked before understanding; if the local
 * model fails and the message falls back to the cloud, the server and the cloud caller apply them.
 */
fun interface LocalModelReady {
    suspend fun ready(): Boolean

    companion object {
        val NONE = LocalModelReady { false }
    }
}

/** Port: makes the cloud [Understander] for one question (P13 part E answer: the domain port stays as it is). */
fun interface UnderstanderFactory {
    fun forQuestion(call: CloudCall): Understander
}

/** Port: the review form's batches as the harness needs them (LLD 07). Implemented over ProposalIntake and ProposalService. */
interface ProposalDesk {
    /** Validates [rows] and stores them: into the open batch [intoBatch] while it has room (R9), else new batches of at most 15. */
    suspend fun propose(
        transcript: String,
        rows: List<Proposal>,
        intoBatch: String?,
    ): List<String>

    suspend fun batch(batchId: String): ProposalBatch?

    suspend fun update(
        batchId: String,
        row: Proposal,
    )

    suspend fun remove(
        batchId: String,
        rowId: String,
    )
}

/**
 * A question the router handed on: its workflow and slots, the prepared message and the question's request id. [last] is the previous
 * question's workflow and slots ("and last month?", LLD 21 §8.11). [identity] and [accounts] let an explanation go through the
 * privacy floor (LLD 09).
 */
data class QuestionTask(
    val question: SegmentFields.Question,
    val input: PreparedInput,
    val requestId: String,
    val waitingRows: Int,
    val last: ConversationState.LastWorkflow? = null,
    val identity: Identity = Identity(),
    val accounts: List<AccountName> = emptyList(),
    val profile: ProfileCard = ProfileCard(),
    val segments: List<app.pennypulse.domain.ai.Segment> = emptyList(),
    val confidence: Int? = null,
    val segmentConfidence: Map<Int, Int> = emptyMap(),
    val alreadyCounted: Boolean = false,
    /** A spending follow-up the phone already read ("and weekends?"). */
    val spend: BehaviourRequest? = null,
    /** No model turn for this question: it can't be reached (offline, no uses left, not signed in), so the phone's answer stands. */
    val localOnly: Boolean = false,
    /** An affordability follow-up the phone already read: the case with its one change (LLD 24 N34). */
    val afford: app.pennypulse.domain.affordability.AffordCase? = null,
    /** "Tell me more" on an affordability answer: read-only model turns over the same case (N31b). */
    val tellMore: Boolean = false,
    /** The data version the case was built on, so a follow-up can say the numbers moved. */
    val affordSince: Long? = null,
    /** The "Can I afford?" sheet (AF17): same engine and report, fixed ask wording, no model and no use counted. */
    val manual: Boolean = false,
)

/** One step a port opened in the trace; ends once, finished or failed (S7-C11). */
interface RunStep {
    suspend fun finish(result: String)

    suspend fun fail(reason: String)
}

/** How a port writes into the live trace of the message it serves: events, and steps whose ids and times the harness keeps. */
interface RunTrace {
    suspend fun emit(e: HarnessEvent)

    suspend fun begin(
        name: StepName,
        where: Where,
        tool: String,
    ): RunStep
}

/** Port: answers a question that picked a workflow (part F's runner). Returns the slots it used, kept for a follow-up. */
fun interface QuestionAnswerer {
    suspend fun answer(
        task: QuestionTask,
        trace: RunTrace,
    ): Map<String, String>

    companion object {
        val NOT_YET =
            QuestionAnswerer { task, trace ->
                trace.emit(HarnessEvent.Replied(HarnessTexts.template(task.input.language, TemplateKind.NOT_YET)))
                emptyMap()
            }
    }
}

/** A setup, edit, delete, undo, setting, navigation, help or learned-words part of a message. */
data class ChatTask(val intent: Intent, val fields: SegmentFields, val words: IntRange, val input: PreparedInput)

/** Port: runs [ChatTask]s (part G). The default says it can't yet; nothing is written. */
fun interface ChatTasks {
    suspend fun run(
        task: ChatTask,
        trace: RunTrace,
        state: ConversationState,
    )

    companion object {
        val NOT_YET = ChatTasks { task, trace, _ -> trace.emit(HarnessEvent.Replied(HarnessTexts.template(task.input.language, TemplateKind.NOT_YET))) }
    }
}

/** Port: settings that apply at once with Undo (LLD 21 §7.4). Over the action layer, so the gate and the action's own rules apply. */
interface SettingsDesk {
    /** Applies [key] = [value] (a value id, a time `HH:mm`) and returns the id that puts it back; an error when it can't be done. */
    suspend fun apply(
        key: String,
        value: String,
    ): PennyResult<String>

    suspend fun undo(undoId: String): PennyResult<Unit>

    /** Whether [key] = [value] is something the app can do (checked before a confirm card is offered). */
    suspend fun canWrite(
        key: String,
        value: String,
    ): Boolean
}

/**
 * Port: saved entries as chat edits, deletes and undoes them (P13 part G, AI-U07). Only [delete] and [undoBatch] change anything, and the
 * harness calls them only after the person confirmed (a dialog, or Undo within five seconds of a save): chat never deletes by itself.
 */
interface EntryDesk {
    /** The entry as it is saved now; null when it is gone or is a transfer. */
    suspend fun load(id: String): EntryValues?

    /** Ids of this period's entries whose note, category or account contains [text]. */
    suspend fun search(text: String): List<String>

    /** `delete_transaction` after the person said yes in the confirm dialog. */
    suspend fun delete(id: String): PennyResult<Unit>

    /** Takes back a batch that was just saved, in one transaction. */
    suspend fun undoBatch(batchId: String): PennyResult<Unit>
}
