package app.pennypulse.core.ai.afford

import app.pennypulse.domain.affordability.AskId
import app.pennypulse.domain.affordability.AskKind
import app.pennypulse.domain.affordability.InputKind

/** One option of an ask, worded in the user's language. [id] is the engine's. */
data class SheetOption(val id: String, val label: String)

/** One row of the facts card: [shown] is the value the app used, already formatted for the screen ("₹9,100", "1st"), or null when blank. */
data class SheetRow(val key: String, val label: String, val input: InputKind, val shown: String?)

/** One field of a form. [prefill] is what the message already said. */
data class SheetField(val key: String, val label: String, val input: InputKind, val optional: Boolean, val options: List<SheetOption>, val prefill: String?)

/** One category row of the cut picker. [amount] is what the picker suggests cutting, in whole rupees as typed; [max] is the most it may be. */
data class CutRow(val categoryId: String, val name: String, val amount: String, val max: String)

/**
 * The cut picker (N27): pre-filled rows and a live line. [preview] re-runs the engine with the edited amounts (whole rupees by category id)
 * and returns the line the screen shows ("Still ₹2,300 short" / "Safe by 12 Jan"); it is pure and fast, so it runs on every edit.
 */
class CutSheet(val rows: List<CutRow>, val live: String, val preview: (Map<String, String>) -> String)

/**
 * What the chat draws for an affordability ask (LLD 24 §7.4, §7.7): its options, or the rows of a facts card, or the fields of a form, or
 * the cut picker. The reply goes back as one string (see [AffordReplies]); the harness never sees a figure the user typed except as that reply.
 */
class AskSheet(
    val id: AskId,
    val kind: AskKind,
    val reason: String?,
    val options: List<SheetOption>,
    val multi: Boolean,
    val other: InputKind?,
    val skippable: Boolean,
    val rows: List<SheetRow> = emptyList(),
    val fields: List<SheetField> = emptyList(),
    val cut: CutSheet? = null,
    /** The button that sends the card: "All correct", "Check this offer", "Use these cuts". Null for plain option asks. */
    val confirm: String? = null,
    val skip: String? = null,
) {
    /** True when the ask is a card or a form of its own rather than a few options to tap. */
    val needsCard: Boolean get() = rows.isNotEmpty() || fields.isNotEmpty() || cut != null || multi
}
