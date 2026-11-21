package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.prepare.WorkflowCard
import app.pennypulse.core.ai.privacy.AccountName
import app.pennypulse.core.ai.privacy.Identity
import app.pennypulse.core.ai.privacy.KeptItem
import app.pennypulse.domain.ai.AccountOption
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.EntryOption
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.LearnedHint
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.Understander
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import java.time.LocalDate

/** One message from the person. [locked] when the app is locked (chat needs unlock, R15). */
data class UserMessage(val text: String, val locked: Boolean = false)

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
) {
    val accountNames: List<AccountName> get() = accounts.map { AccountName(it.id, it.name, accountAliases[it.id].orEmpty()) }
}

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
}

/** One question's cloud context: one [requestId] for the question and every ask-back reply to it (PP-D48, R4). */
data class CloudCall(val requestId: String, val turns: List<String>, val identity: Identity, val accounts: List<AccountName>, val sink: CloudSink)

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

/** A question the router handed on: its workflow and slots, the prepared message and the question's request id. */
data class QuestionTask(val question: SegmentFields.Question, val input: PreparedInput, val requestId: String, val waitingRows: Int)

/** Port: answers a question that picked a workflow (part F builds the runner). The default says it can't yet. */
fun interface QuestionAnswerer {
    suspend fun answer(
        task: QuestionTask,
        emit: suspend (HarnessEvent) -> Unit,
    )

    companion object {
        val NOT_YET = QuestionAnswerer { task, emit -> emit(HarnessEvent.Replied(HarnessTexts.template(task.input.language, TemplateKind.NOT_YET))) }
    }
}

/** A setup, edit, delete, undo, setting, navigation, help or learned-words part of a message. */
data class ChatTask(val intent: Intent, val fields: SegmentFields, val words: IntRange, val input: PreparedInput)

/** Port: runs [ChatTask]s (part G). The default says it can't yet; nothing is written. */
fun interface ChatTasks {
    suspend fun run(
        task: ChatTask,
        emit: suspend (HarnessEvent) -> Unit,
    )

    companion object {
        val NOT_YET = ChatTasks { task, emit -> emit(HarnessEvent.Replied(HarnessTexts.template(task.input.language, TemplateKind.NOT_YET))) }
    }
}
