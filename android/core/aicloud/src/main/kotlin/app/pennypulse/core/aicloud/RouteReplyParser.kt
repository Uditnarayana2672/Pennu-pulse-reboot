package app.pennypulse.core.aicloud

import app.pennypulse.domain.ai.AccountChoice
import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.AskBack
import app.pennypulse.domain.ai.AskReply
import app.pennypulse.domain.ai.AskTemplate
import app.pennypulse.domain.ai.CategoryChoice
import app.pennypulse.domain.ai.Confidence
import app.pennypulse.domain.ai.DateChoice
import app.pennypulse.domain.ai.DeleteKind
import app.pennypulse.domain.ai.Direction
import app.pennypulse.domain.ai.EditField
import app.pennypulse.domain.ai.EntryTarget
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.LearnedAction
import app.pennypulse.domain.ai.OutOfScopeKind
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.SetupKind
import app.pennypulse.domain.ai.SlotValue
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Turns the relay's route reply `{"calls":[{"name","arguments"}]}` (server relay.ts; arguments are the model's raw JSON text) into one
 * [Understanding] (LLD 21 §5.4, S7-C7). One call is one segment. A call that does not parse, names an unknown tool, has a wrong type or
 * a missing required field becomes UNCLEAR for its words, never a guess. A broken call with no words of its own covers the whole
 * message when it is the only call, and is dropped otherwise. Account placeholders (`ACCOUNT_1`) are mapped back to the phone's ids.
 * Whether ids are real is the validator's job, not this one's.
 */
object RouteReplyParser {
    const val MODEL_ID = "cloud"

    /** The buckets a chat or voice setup can name (P18); the others are never chosen by words. */
    private val SETUP_BUCKETS = arrayOf(Bucket.NEEDS, Bucket.WANTS, Bucket.DEBT)

    private class Bad : Exception() {
        companion object {
            private const val serialVersionUID = 1L
        }
    }

    fun parse(
        reply: String,
        input: PreparedInput,
        accountTokens: Map<String, String>,
    ): Understanding {
        val whole = if (input.words.isEmpty()) null else 0..input.words.lastIndex
        // Anything but {"calls":[{...}, ...]} is no usable reply: never an exception (the reply is model output).
        val calls = try {
            (Json.parseToJsonElement(reply).jsonObject["calls"] as? JsonArray)?.map { it.jsonObject }
        } catch (_: IllegalArgumentException) {
            null
        }
        if (calls == null) return Understanding(listOfNotNull(whole?.let(::unclear)), MODEL_ID)
        val byToken = accountTokens.entries.associate { (id, token) -> token to id }
        val segments = calls.mapNotNull { c ->
            val args = (c["arguments"] as? JsonPrimitive)?.contentOrNull?.let {
                try {
                    Json.parseToJsonElement(it) as? JsonObject
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
            val words = args?.let { span(it["words"]) }
            try {
                val name = (c["name"] as? JsonPrimitive)?.contentOrNull ?: throw Bad()
                if (args == null || words == null) throw Bad()
                Call(args, byToken).segment(name, words)
            } catch (_: Bad) {
                (words ?: whole.takeIf { calls.size == 1 })?.let(::unclear)
            }
        }
        return Understanding(segments, MODEL_ID)
    }

    private fun unclear(words: IntRange) = Segment(words, Intent.UNCLEAR, SegmentFields.None)

    private fun span(e: Any?): IntRange? {
        val a = e as? JsonArray ?: return null
        if (a.size != 2) return null
        val from = (a[0] as? JsonPrimitive)?.intOrNull ?: return null
        val to = (a[1] as? JsonPrimitive)?.intOrNull ?: return null
        return from..to
    }

    private class Call(private val a: JsonObject, private val byToken: Map<String, String>) {
        fun bad(): Nothing = throw Bad()

        fun str(key: String): String? = (a[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

        fun need(key: String): String = str(key) ?: bad()

        fun span(key: String): IntRange? = if (a[key] == null) null else RouteReplyParser.span(a[key]) ?: bad()

        fun ints(key: String): List<Int> =
            (a[key] as? JsonArray ?: if (a[key] == null) JsonArray(emptyList()) else bad()).map { (it as? JsonPrimitive)?.intOrNull ?: bad() }

        fun bool(key: String): Boolean = (a[key] as? JsonPrimitive)?.booleanOrNull ?: false

        fun account(value: String): String = value.removePrefix("{").removeSuffix("}").let { byToken[it] ?: it }

        fun <E : Enum<E>> needEnum(
            key: String,
            values: Array<E>,
        ): E = enum(need(key), values) ?: bad()

        fun <E : Enum<E>> enum(
            value: String?,
            values: Array<E>,
        ): E? = value?.let { v -> values.firstOrNull { it.name.equals(v, ignoreCase = true) } ?: bad() }

        fun segment(
            name: String,
            words: IntRange,
        ): Segment =
            when (name) {
                "log_entry" -> Segment(words, Intent.LOG, log(), ask())
                "setup" -> Segment(
                    words,
                    Intent.SETUP,
                    SegmentFields.Setup(
                        kind = needEnum("kind", SetupKind.entries.toTypedArray()),
                        nameWords = span("name_words"),
                        categoryId = str("category"),
                        amountId = str("amount"),
                        accountType = str("account_type"),
                        bucket = enum(str("bucket"), SETUP_BUCKETS),
                        debtType = str("debt_type")?.let { v -> DebtType.parse(v) ?: bad() },
                        emisLeftId = str("emis_left"),
                        dueDayId = str("due_day"),
                        dueDateId = str("due_date"),
                        counterpartyWords = span("counterparty_words"),
                    ),
                )
                "edit_entry" -> Segment(words, Intent.EDIT, edit())
                "delete_item" -> Segment(words, Intent.DELETE, delete())
                "undo" -> Segment(words, Intent.UNDO, SegmentFields.None)
                "answer_question" -> Segment(words, Intent.QUESTION, question())
                "change_setting" -> Segment(words, Intent.SETTING, SegmentFields.Setting(need("setting"), need("value")))
                "open_screen" -> Segment(words, Intent.NAVIGATE, SegmentFields.Navigate(need("screen"), str("period"), str("category")))
                "help" -> Segment(words, Intent.HELP, SegmentFields.Help(need("topic")))
                "learned" -> Segment(
                    words,
                    Intent.LEARNED,
                    SegmentFields.Learned(needEnum("action", LearnedAction.entries.toTypedArray()), str("item")),
                )
                "answer_ask" -> Segment(
                    words,
                    Intent.ANSWER_TO_ASK,
                    SegmentFields.AnswerToAsk(needEnum("reply", AskReply.entries.toTypedArray()), str("amount")),
                )
                "reply_short" -> short(words)
                else -> bad()
            }

        private fun log(): SegmentFields.Log {
            val amount = when (val v = need("amount")) {
                "none_said" -> AmountChoice.NoneSaid
                "not_paid" -> AmountChoice.NotPaid
                else -> AmountChoice.Candidate(v)
            }
            val category = when (val v = str("category")) {
                null, "none" -> CategoryChoice.NoneFits
                "new" -> span("new_category_words")?.let(CategoryChoice::New) ?: CategoryChoice.NoneFits
                else -> CategoryChoice.Existing(v)
            }
            return SegmentFields.Log(
                direction = needEnum("direction", Direction.entries.toTypedArray()),
                amount = amount,
                category = category,
                account = accountChoice(str("account")),
                toAccount = accountChoice(str("to_account")),
                date = str("date")?.takeIf { it != "not_said" }?.let(DateChoice::Candidate) ?: DateChoice.NotSaid,
                noteWords = ints("note_words"),
            )
        }

        private fun accountChoice(v: String?): AccountChoice = if (v == null || v == "not_said") AccountChoice.NotSaid else AccountChoice.Existing(account(v))

        private fun ask(): AskBack? {
            val o = a["ask"] ?: return null
            val ask = o as? JsonObject ?: bad()
            val template = enum((ask["template"] as? JsonPrimitive)?.contentOrNull ?: bad(), AskTemplate.entries.toTypedArray()) ?: bad()
            return AskBack(template, RouteReplyParser.span(ask["slot_words"]) ?: bad())
        }

        private fun target(): EntryTarget? {
            val search = span("search_words")
            return when (val t = str("target")) {
                null -> search?.let(EntryTarget::Search)
                "last" -> EntryTarget.Last
                else -> EntryTarget.Recent(t)
            }
        }

        private fun edit(): SegmentFields.Edit {
            val field = needEnum("field", EditField.entries.toTypedArray())
            val value = when (field) {
                EditField.AMOUNT -> str("amount")
                EditField.CATEGORY -> str("category")
                EditField.ACCOUNT -> str("account")?.let(::account)
                EditField.DATE -> str("date")
                EditField.NOTE -> null
            }
            return SegmentFields.Edit(target() ?: bad(), field, value, ints("note_words"))
        }

        private fun delete(): SegmentFields.Delete {
            val kind = needEnum("kind", DeleteKind.entries.toTypedArray())
            val target = target()?.let { if (kind == DeleteKind.ACCOUNT && it is EntryTarget.Recent) EntryTarget.Recent(account(it.id)) else it }
                ?: if (kind == DeleteKind.ENTRY) EntryTarget.Last else bad()
            return SegmentFields.Delete(kind, target, str("date"))
        }

        private fun question(): SegmentFields.Question {
            val slots = mutableMapOf<String, SlotValue>()
            (a["slots"] as? JsonObject ?: if (a["slots"] == null) JsonObject(emptyMap()) else bad()).forEach { (k, v) ->
                val id = (v as? JsonPrimitive)?.contentOrNull ?: bad()
                slots[k] = if (id == "same_as_last") SlotValue.SameAsLast else SlotValue.Id(account(id))
            }
            (a["slot_words"] as? JsonObject)?.forEach { (k, v) -> slots[k] = SlotValue.Words(RouteReplyParser.span(v) ?: bad()) }
            return SegmentFields.Question(
                matchConfidence = when (str("match")) {
                    "high" -> Confidence(950)
                    "medium" -> Confidence(650)
                    "low" -> Confidence(250)
                    else -> null
                },
                workflowId = need("workflow").takeIf { it != "none_fits" },
                slots = slots,
                simpleRead = bool("simple_read"),
                reasoning = str("why")?.takeIf { it.isNotBlank() },
            )
        }

        private fun short(words: IntRange): Segment =
            when (need("kind")) {
                "chitchat" -> Segment(words, Intent.CHITCHAT, SegmentFields.None)
                "not_a_log" -> Segment(words, Intent.NOT_A_LOG, SegmentFields.None)
                "unclear" -> Segment(words, Intent.UNCLEAR, SegmentFields.None)
                "out_of_scope" -> Segment(
                    words,
                    Intent.OUT_OF_SCOPE,
                    SegmentFields.OutOfScope(enum(str("scope"), OutOfScopeKind.entries.toTypedArray()) ?: OutOfScopeKind.NON_MONEY),
                )
                else -> bad()
            }
    }
}
