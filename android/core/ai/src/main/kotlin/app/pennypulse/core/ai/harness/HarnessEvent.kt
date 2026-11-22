package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.privacy.KeptItem
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.review.EntryValues
import java.time.LocalDate

/** Where a step ran (S7-C11): the trace tags it "This phone" or "Penny cloud". */
enum class Where { PHONE, CLOUD }

/** The harness steps the trace names; [key] is stored in the trace and turned into words by the screen. */
enum class StepName(val key: String) {
    PREPARE("prepare"),
    PRIVACY("privacy"),
    UNDERSTAND("understand"),
    CHECK("check"),
    ROUTE("route"),
    PROPOSE("propose"),
    ASK("ask"),
    ANSWER("answer"),

    /** One workflow step: an action run on the phone (LLD 21 §10.3). */
    RUN("run"),

    /** The number guard and placeholder fill on a cloud explanation (LLD 21 §11.2). */
    GUARD("guard"),
}

/** Why the harness stopped before an answer. The chat shows its own note for each. */
sealed interface Stop {
    data object NeedsSignIn : Stop

    /** Not in the plan, or switched off. */
    data object Locked : Stop

    data class LimitReached(val used: Int, val limit: Int, val resetsOn: LocalDate) : Stop

    data object RateLimited : Stop

    /** The server paused cloud answers (breaker or daily cap). */
    data object Busy : Stop

    data object DeviceNotVerified : Stop

    data object Offline : Stop

    /** The privacy check found something that must not leave the phone: nothing was sent (LLD 09 §2 step 4). */
    data object PrivacyBlocked : Stop

    /** The app is locked: chat needs unlock (R15). */
    data object AppLocked : Stop

    data class Failed(val code: String) : Stop
}

/** What a chip does when tapped. */
sealed interface ChipAction {
    data class Paid(val amount: Money) : ChipAction

    data object PaidDifferent : ChipAction

    data object NotPaid : ChipAction

    /** Sends [text] as the next message (suggestion chips). */
    data class Say(val text: String) : ChipAction

    /** Puts a setting that was applied at once back as it was (LLD 21 §7.4). */
    data class UndoSetting(val undoId: String) : ChipAction

    /** Opens a screen (help cards, "Open Export"). */
    data class Open(val screenId: String) : ChipAction
}

data class Chip(val label: String, val action: ChipAction)

/** Penny's ask-back for one row (§9). [text] is null for the second ask, which is chips only. */
data class AskCard(val batchId: String, val rowId: String, val text: String?, val chips: List<Chip>, val second: Boolean)

/**
 * The live events of one message (S7-C11, LLD 08 §7). Each is emitted when the real thing happens; times are measured with the injected
 * clock, never made up. [StepStarted.stepId] ties a step's start to its end.
 */
sealed interface HarnessEvent {
    data class StepStarted(val stepId: Int, val name: StepName, val where: Where, val tool: String) : HarnessEvent

    data class StepFinished(val stepId: Int, val result: String, val elapsedMs: Long) : HarnessEvent

    data class StepFailed(val stepId: Int, val reason: String, val elapsedMs: Long) : HarnessEvent

    /** Exactly what left the phone. */
    data class Sent(val payload: String) : HarnessEvent

    /** What stayed on the phone ("Kept on this phone" chips). */
    data class Kept(val items: Set<KeptItem>) : HarnessEvent

    /** A reason line the model returned as a field; never written by the app. */
    data class Reasoning(val text: String) : HarnessEvent

    /** Rows went into the review form; [joined] when they joined the chat's open batch (R9). */
    data class Proposed(val batchIds: List<String>, val rows: Int, val joined: Boolean) : HarnessEvent

    data class Asked(val card: AskCard) : HarnessEvent

    /** A delete waits for the person's yes in a dialog (LLD 21 §7, AI-U07): nothing is deleted until they confirm. */
    data class ConfirmDelete(val entryId: String, val entry: EntryValues) : HarnessEvent

    /** The chat opens a screen for the person: navigation, and every account-level action (H9). Nothing runs from chat. */
    data class OpenScreen(val screenId: String, val periodId: String? = null, val categoryId: String? = null) : HarnessEvent

    data class Replied(val text: String, val chips: List<Chip> = emptyList(), val visuals: List<String> = emptyList()) : HarnessEvent

    /** A question waits until the form [batchId] is saved or discarded, at most two minutes (R8). */
    data class Waiting(val batchId: String) : HarnessEvent

    data class Stopped(val stop: Stop) : HarnessEvent

    data class Done(val totalMs: Long, val steps: Int) : HarnessEvent
}
