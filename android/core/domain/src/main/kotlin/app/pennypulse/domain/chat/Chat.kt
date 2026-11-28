package app.pennypulse.domain.chat

import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow

// Step 5 (LLD 11 §1-§2): the Ask Penny thread and where it is kept. The trace grew in step 7 (P13 part H).

enum class ChatRole { USER, ASSISTANT, NOTE }

/** Where a trace step ran: on this phone (tag `ok`) or in Penny cloud (tag `hi`), THEME.md §5. */
enum class StepPlace { PHONE, CLOUD }

/** A step's status, shown by its dot and rail (P13 Phase 0 answer c): running `signal`, done `ok`, failed `bad`. */
enum class StepStatus { RUNNING, DONE, FAILED }

/** One line of "What came back" in a step's detail: a result's name and its value as the app formatted it. */
data class DataRow(val label: String, val value: String)

/**
 * What a cloud step's detail shows (S7-C11): [sent] exactly as it left the phone, placeholders included; [kept] the kinds of data that
 * stayed (KeptItem names); [reply] what came back, before the phone swapped placeholders; [swaps] each placeholder and the value filled
 * in on the phone; the number guard's count of [checked] numbers and the [invented] ones (null when no guard ran).
 */
data class CloudDetail(
    val sent: String,
    val kept: List<String> = emptyList(),
    val reply: String? = null,
    val swaps: List<DataRow> = emptyList(),
    val checked: Int? = null,
    val invented: List<String> = emptyList(),
)

/**
 * One line of the transparency trace: the step's key ([name], turned into words by the screen), where it ran, the tool in mono, its
 * one-line result, its status and real time in [ms] (null while running). [data] is what a phone step read; [cloud] what a cloud step
 * sent and got; [reasoning] only lines the model returned as a field (never written by the app); [retry] marks a second attempt under
 * the same request id.
 */
data class TraceStep(
    val name: String,
    val place: StepPlace,
    val tool: String,
    val result: String? = null,
    val status: StepStatus = StepStatus.DONE,
    val ms: Long? = null,
    val data: List<DataRow> = emptyList(),
    val cloud: CloudDetail? = null,
    val reasoning: List<String> = emptyList(),
    val retry: Boolean = false,
    val goal: String? = null,
    val notes: List<String> = emptyList(),
)

/**
 * The trace between a question and its answer (PP-D68). [sent] is the last text that left the phone, placeholders included
 * (`{food_pct}`, `ACCOUNT_1`); null means nothing left the phone. [kept] names what stayed on the phone.
 */
data class AnswerSection(val title: String, val text: String, val visual: String? = null, val followups: List<String> = emptyList())

data class Trace(
    val steps: List<TraceStep>,
    val durationMs: Long,
    val sent: String? = null,
    val kept: List<String> = emptyList(),
    val sections: List<AnswerSection> = emptyList(),
) {
    val leftPhone: Boolean get() = sent != null || steps.any { it.place == StepPlace.CLOUD }

    /** Cloud calls that really happened: cloud steps that finished or failed, a retry counted as its own call. */
    val cloudCalls: Int get() = steps.count { it.place == StepPlace.CLOUD && it.status != StepStatus.RUNNING }

    val running: Boolean get() = steps.any { it.status == StepStatus.RUNNING }
}

/**
 * One message in the thread. [visuals] are chart specs in visual format v1 (LLD 11 §3) kept as JSON: the domain does not draw
 * them. [proposalBatchId] links the review form when the message proposed entries.
 */
data class ChatMessage(
    val id: String,
    val conversationId: String,
    val role: ChatRole,
    val text: String,
    val createdAt: Instant,
    val trace: Trace? = null,
    val visuals: List<String> = emptyList(),
    val proposalBatchId: String? = null,
)

/** Port: the chat history in its own database file, so the Drive backup can never include it (PP-D69). */
interface ChatStore {
    /** The messages of the current conversation, oldest first. */
    fun observeCurrent(): Flow<List<ChatMessage>>

    /** Adds a message to the current chat; with no current chat, starts one. When that happens is [ChatSessions]'s business. */
    suspend fun append(
        role: ChatRole,
        text: String,
        trace: Trace? = null,
        visuals: List<String> = emptyList(),
        proposalBatchId: String? = null,
    ): ChatMessage

    /** Ends the current chat: the next message starts a fresh one. Nothing is saved for a chat nobody writes in. */
    suspend fun startNew()

    /** Deletes whole chats whose last message is before [cutoff]. Returns how many messages went. */
    suspend fun deleteBefore(cutoff: Instant): Int

    /** Settings → Penny AI → Delete all chats now. */
    suspend fun deleteAll()
}

object ChatRules {
    const val AGENT_CHECKPOINT_DIRECTORY = "agent-ledgers"

    /** PP-D69: chats are kept on the phone for 2 months. */
    val RETENTION: Duration = Duration.ofDays(60)

    /** LLD 22 §10.1: back after this long in the background, the app opens a new chat. */
    val NEW_SESSION_AFTER_BACKGROUND: Duration = Duration.ofMinutes(30)

    /** A chat title, Penny's or the user's, is at most this long (P16b Phase 0 Q2). */
    const val TITLE_MAX = 45

    /** LLD 22 §10.4: the history preview is the start of Penny's last answer. */
    const val PREVIEW_MAX = 60

    /** LLD 22 §10.5: a resumed chat carries this many of its old messages to the model. */
    const val RESUME_HISTORY = 10

    /** How many of the user's last messages an understanding call carries (LLD 21 §9.3). */
    const val UNDERSTANDING_TURNS = 3

    /** The stored code of a note for a question Penny asked in a chat that has since ended: `ask_expired|<question>`. */
    const val ASK_EXPIRED = "ask_expired"
}

/** The 2-month rule (PP-D69), run daily and on app start. */
class ChatRetention(private val store: ChatStore, private val clock: Clock) {
    suspend fun run(): Int = store.deleteBefore(Instant.now(clock).minus(ChatRules.RETENTION))
}

/** Settings → Penny AI → Chat background: see-through over the page you were on (default), or the theme's solid background. */
enum class ChatBackground { TRANSLUCENT, SOLID }

/** Port: how the chat looks. Kept on the phone with the theme; not in the backup. */
interface ChatPreferences {
    val background: Flow<ChatBackground>

    suspend fun set(background: ChatBackground)
}
