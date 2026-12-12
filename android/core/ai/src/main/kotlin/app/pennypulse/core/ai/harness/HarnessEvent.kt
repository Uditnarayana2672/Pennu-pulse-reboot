package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ai.privacy.KeptItem
import app.pennypulse.domain.affordability.AffordForm
import app.pennypulse.domain.behaviour.LinkRequest
import app.pennypulse.domain.chat.AnswerSection
import app.pennypulse.domain.chat.DataRow
import app.pennypulse.domain.gate.FeatureKeys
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

    /** Not in the plan, or switched off. [key] names the feature, so the chat says which one (P13 part H). */
    data class Locked(val key: String = FeatureKeys.CLOUD_ALLOWANCE) : Stop

    /** Gate 6 (LLD 21 §7.3): the first message that would leave this phone waits for the one-time cloud notice. Nothing was sent. */
    data object NeedsCloudNotice : Stop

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

    /**
     * R10: the local model could not answer (not loaded, too slow, crashed) and the plan has no cloud route to fall back on. Nothing was
     * sent; the person can try again or use the + page.
     */
    data object LocalUnavailable : Stop

    data class Failed(val code: String) : Stop
}

/** What a chip does when tapped. */
sealed interface ChipAction {
    data class AnswerOption(val id: String, val question: String, val value: String) : ChipAction

    data class Escalate(val requestId: String) : ChipAction
    data class Resume(val requestId: String) : ChipAction

    data class Paid(val amount: Money) : ChipAction

    data object PaidDifferent : ChipAction

    data object NotPaid : ChipAction

    /** Sends [text] as the next message (suggestion chips). */
    data class Say(val text: String) : ChipAction

    /** Puts a setting that was applied at once back as it was (LLD 21 §7.4). */
    data class UndoSetting(val undoId: String) : ChipAction

    /** Opens a screen (help cards, "Open Export"). */
    data class Open(val screenId: String) : ChipAction

    /** Opens Records on exactly these entries (a finding's evidence, LLD 23 §8.5). The ids never leave the phone. */
    data class Evidence(val periodId: String?, val entryIds: List<String>) : ChipAction

    /**
     * "Yes, it was": the money that came in settled this payment. It goes to the review form; nothing counts until Save (part H).
     * [title] is that row's sentence. The ids never leave the phone.
     */
    data class ConfirmLink(val link: LinkRequest, val title: String) : ChipAction

    /** "No": the pair is remembered at once and never asked about again (§5.8). [reply] is what Penny says. */
    data class RejectLink(val fromId: String, val toId: String, val reply: String) : ChipAction

    /** Runs a workflow on the phone with no model (the composer's suggestion chips): free, works offline and with the allowance used. */
    data class RunWorkflow(val workflowId: String) : ChipAction

    /** The "Can I afford?" sheet's Check (AF17): runs on the phone with no model, free and offline. */
    data class CheckAfford(val form: AffordForm) : ChipAction
}

data class Chip(val label: String, val action: ChipAction)

/** Penny's ask-back for one row (§9). [text] is null for the second ask, which is chips only. */
data class AskCard(val batchId: String, val rowId: String, val text: String?, val chips: List<Chip>, val second: Boolean)

/**
 * The live events of one message (S7-C11, LLD 08 §7). Each is emitted when the real thing happens; times are measured with the injected
 * clock, never made up. [StepStarted.stepId] ties a step's start to its end.
 */
sealed interface HarnessEvent {
    data class Goal(val title: String?) : HarnessEvent

    data class StepStarted(val stepId: Int, val name: StepName, val where: Where, val tool: String) : HarnessEvent

    /** The cloud call that just failed is sent once more under the same request id (so it can't be counted twice): the next step is it. */
    data object Retrying : HarnessEvent

    data class StepFinished(val stepId: Int, val result: String, val elapsedMs: Long) : HarnessEvent

    data class StepFailed(val stepId: Int, val reason: String, val elapsedMs: Long) : HarnessEvent

    /** Exactly what left the phone. */
    data class Sent(val payload: String) : HarnessEvent

    /** What stayed on the phone ("Kept on this phone" chips). */
    data class Kept(val items: Set<KeptItem>) : HarnessEvent

    /** What the running phone step read, as the app formatted it (its "What came back"). Emitted before the step finishes. */
    data class StepData(val rows: List<DataRow>) : HarnessEvent

    /** What the last cloud call returned, before any placeholder was swapped: the route's tool calls, or the explanation as written. */
    data class CloudReply(val text: String) : HarnessEvent

    /** Placeholders filled in on the phone, each with its value (the cloud never saw the values). */
    data class Swapped(val rows: List<DataRow>) : HarnessEvent

    /** The number guard on a cloud answer (LLD 21 §11.2): [checked] numbers, of which [invented] were not given to the model. */
    data class Guarded(val checked: Int, val invented: List<String>) : HarnessEvent

    /** A reason line the model returned as a field; never written by the app. */
    data class Reasoning(val text: String, val onPhone: Boolean = false) : HarnessEvent

    /** Rows went into the review form; [joined] when they joined the chat's open batch (R9). */
    data class Proposed(
        val batchIds: List<String>,
        val rows: Int,
        val joined: Boolean,
        /** Set when the rows are a playbook's advice: saving them goes into the advice log (LLD 22 §11.4). */
        val advisedBy: String? = null,
    ) : HarnessEvent

    /** "Forget everything about me": nothing is forgotten until the person says yes in the dialog (AL-33). */
    data class ConfirmForgetAll(val done: String) : HarnessEvent

    data class Asked(val card: AskCard) : HarnessEvent

    /** A delete waits for the person's yes in a dialog (LLD 21 §7, AI-U07): nothing is deleted until they confirm. */
    data class ConfirmDelete(val entryId: String, val entry: EntryValues) : HarnessEvent

    /** The chat opens a screen for the person: navigation, and every account-level action (H9). Nothing runs from chat. */
    data class OpenScreen(val screenId: String, val periodId: String? = null, val categoryId: String? = null) : HarnessEvent

    data class RetryDraft(val text: String) : HarnessEvent

    /** The voice harness leaves a spoken question to the chat (LLD 22 §13): nothing was answered here. */
    data class AskInChat(val question: app.pennypulse.domain.voice.SpokenQuestion) : HarnessEvent

    /** The complete local answer, shown while the model polishes it (SB3). Never stored: the [Replied] that follows replaces it. */
    data class Draft(val text: String, val visuals: List<String> = emptyList()) : HarnessEvent

    data class AgentAsked(val ask: TurnAction.Ask) : HarnessEvent

    data class Replied(
        val text: String,
        val chips: List<Chip> = emptyList(),
        val visuals: List<String> = emptyList(),
        val feedbackId: String? = null,
        val sections: List<AnswerSection> = emptyList(),
    ) : HarnessEvent

    /** A question waits until the form [batchId] is saved or discarded, at most two minutes (R8). */
    data class Waiting(val batchId: String) : HarnessEvent

    /** The user asked to rename this chat (LLD 22 §10.3). The chat holds the title; nothing is sent anywhere. */
    data class RenameChat(val title: String) : HarnessEvent

    /** What this message turned out to be about; the chat's first one gives it its title (LLD 22 §10.3). */
    data class Topic(val title: String) : HarnessEvent

    data class Stopped(val stop: Stop) : HarnessEvent

    data class Done(val totalMs: Long, val steps: Int) : HarnessEvent
}
