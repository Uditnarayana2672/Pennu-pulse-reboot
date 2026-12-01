package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.privacy.GroundedNumbers
import app.pennypulse.core.ai.privacy.NumberGuard
import app.pennypulse.domain.ai.AccountChoice
import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.AskBack
import app.pennypulse.domain.ai.AskReply
import app.pennypulse.domain.ai.AskTemplate
import app.pennypulse.domain.ai.CategoryChoice
import app.pennypulse.domain.ai.DateChoice
import app.pennypulse.domain.ai.DeleteKind
import app.pennypulse.domain.ai.Direction
import app.pennypulse.domain.ai.EditField
import app.pennypulse.domain.ai.EntryTarget
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.LearnedAction
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.SlotValue
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.GateDecision

/** Why the validator changed a field (LLD 21 §5.5). The trace shows these; the form highlights the emptied fields. */
enum class FlagReason {
    NOT_A_CANDIDATE,
    UNKNOWN_ID,
    ARCHIVED,
    WRONG_DIRECTION,
    NOT_IN_MESSAGE,
    EXISTING_NAME,
    SAME_ACCOUNT,
    NOT_RUNNABLE,
    NOT_ALLOWED,
    OVERLAP,

    /** The part's last word index was past the end of the message; it was cut back to the last word (a likely end-exclusive slip). */
    OUT_OF_RANGE,
    HAS_NUMBER,
    NO_PENDING_ASK,
}

/** One change on segment [segment] (an index of [Checked.understanding]'s segments). */
data class Flag(val segment: Int, val field: String, val reason: FlagReason)

/** A validated understanding: ordered, non-overlapping segments with only real ids, plus what was changed and how many parts were dropped. */
data class Checked(val understanding: Understanding, val flags: List<Flag>, val dropped: Int) {
    val segments: List<Segment> get() = understanding.segments
}

/**
 * LLD 21 §5.5 and §5.6: checks a model's [Understanding] against the [PreparedInput] it was given. It never guesses: a wrong amount is
 * emptied and asked about (money), any other wrong id is emptied and highlighted, a part it can't make sense of becomes UNCLEAR. The
 * same code runs whichever adapter understood the message (S7-C7).
 */
class UnderstandingValidator(private val workflows: WorkflowCatalog, private val gate: FeatureGate) {
    /** A counted route can use its last allowance for the rest of the same question. All feature and kill-switch checks still apply. */
    fun forCountedRequest(): UnderstandingValidator = UnderstandingValidator(workflows) { key ->
        val access = gate.canUse(key)
        if (key == app.pennypulse.domain.gate.FeatureKeys.WORKFLOWS && access is GateDecision.LimitReached) GateDecision.Allowed else access
    }

    fun check(
        u: Understanding,
        input: PreparedInput,
    ): Checked {
        val n = input.words.size
        var dropped = 0
        // A part that starts outside the message is dropped; one that only ends past it is cut back to the last word (a model that
        // counts the end as exclusive would otherwise lose a whole, valid part).
        val inRange = u.segments.filter { !it.words.isEmpty() && it.words.first in 0 until n }
        dropped += u.segments.size - inRange.size
        val clamped = inRange.filter { it.words.last >= n }.toSet()

        val flags = mutableListOf<Flag>()
        val out = mutableListOf<Segment>()
        val usedAmounts = mutableSetOf<String>()
        for (original in inRange.sortedBy { it.words.first }) {
            val s = if (original in clamped) original.copy(words = original.words.first..n - 1) else original
            val kept = keep(s, out, usedAmounts, input, original in clamped)
            if (kept == null) {
                dropped++
            } else {
                flags += kept.second
                out += kept.first
            }
        }
        return Checked(u.copy(segments = out), flags, dropped)
    }

    /** One segment trimmed after the ones kept so far and checked, with its flags; null when it is dropped (§5.6). */
    private fun keep(
        s: Segment,
        out: List<Segment>,
        usedAmounts: MutableSet<String>,
        input: PreparedInput,
        wasClamped: Boolean,
    ): Pair<Segment, List<Flag>>? {
        val start = maxOf(s.words.first, (out.lastOrNull()?.words?.last ?: -1) + 1)
        if (start > s.words.last) return null
        val local = mutableListOf<Flag>()
        val i = out.size
        if (wasClamped) local += Flag(i, "segment", FlagReason.OUT_OF_RANGE)
        if (start != s.words.first) local += Flag(i, "segment", FlagReason.OVERLAP)
        val seg = checkSegment(s.copy(words = start..s.words.last), input, i, local)
        // Two parts pointing at the same amount: the second is dropped.
        val amountId = ((seg.fields as? SegmentFields.Log)?.amount as? AmountChoice.Candidate)?.id
        if (amountId != null && !usedAmounts.add(amountId)) return null
        return seg to local
    }

    private fun fitsIntent(s: Segment): Boolean {
        val f = s.fields
        return when (s.intent) {
            Intent.LOG -> f is SegmentFields.Log
            Intent.SETUP -> f is SegmentFields.Setup
            Intent.EDIT -> f is SegmentFields.Edit
            Intent.DELETE -> f is SegmentFields.Delete
            Intent.QUESTION -> f is SegmentFields.Question
            Intent.SETTING -> f is SegmentFields.Setting
            Intent.NAVIGATE -> f is SegmentFields.Navigate
            Intent.HELP -> f is SegmentFields.Help
            Intent.LEARNED -> f is SegmentFields.Learned
            Intent.ANSWER_TO_ASK -> f is SegmentFields.AnswerToAsk
            Intent.OUT_OF_SCOPE -> f is SegmentFields.OutOfScope
            Intent.UNDO, Intent.CHITCHAT, Intent.NOT_A_LOG, Intent.UNCLEAR -> f is SegmentFields.None
        }
    }

    private fun checkSegment(
        s: Segment,
        input: PreparedInput,
        i: Int,
        flags: MutableList<Flag>,
    ): Segment {
        if (!fitsIntent(s)) return unclear(s)
        val ctx = Ctx(input, i, flags)
        return when (val f = s.fields) {
            is SegmentFields.Log -> ctx.log(s, f)
            is SegmentFields.Setup -> s.copy(fields = ctx.setup(f), ask = null)
            is SegmentFields.Edit -> ctx.edit(s, f)
            is SegmentFields.Delete -> ctx.delete(s, f)
            is SegmentFields.Question -> s.copy(fields = ctx.question(f), ask = null)
            is SegmentFields.Setting -> if (ctx.settingOk(f)) s.copy(ask = null) else unclear(s)
            is SegmentFields.Navigate -> ctx.navigate(f)?.let { s.copy(fields = it, ask = null) } ?: unclear(s)
            is SegmentFields.Help -> if (f.topicId in RouteCatalog.helpTopics) s.copy(ask = null) else unclear(s)
            is SegmentFields.Learned -> if (ctx.learnedOk(f)) s.copy(ask = null) else unclear(s)
            is SegmentFields.AnswerToAsk -> ctx.answer(f)?.let { s.copy(fields = it, ask = null) } ?: unclear(s)
            is SegmentFields.OutOfScope, SegmentFields.None -> s.copy(ask = null)
        }
    }

    private fun unclear(s: Segment) = Segment(s.words, Intent.UNCLEAR, SegmentFields.None)

    private inner class Ctx(val input: PreparedInput, val i: Int, val flags: MutableList<Flag>) {
        private val n = input.words.size
        private val amountIds = input.amounts.map { it.id }.toSet()
        private val dateIds = input.dates.map { it.id }.toSet()
        private val timeIds = input.times.map { it.id }.toSet()

        /** "15 Jan" is found as a one-day range, not as a date; a debt's due date may be either (P18). */
        private val singleDayRangeIds = input.dateRanges.filter { it.from != null && it.from == it.to }.map { it.id }.toSet()
        private val categories = input.categories.associateBy { it.id }
        private val accountIds = input.accounts.map { it.id }.toSet()
        private val recentIds = input.recentEntries.map { it.id }.toSet()

        fun flag(
            field: String,
            reason: FlagReason,
        ) {
            flags += Flag(i, field, reason)
        }

        fun inMessage(r: IntRange) = !r.isEmpty() && r.first >= 0 && r.last < n

        fun words(r: IntRange) = r.joinToString(" ") { input.words[it].text }

        fun amountOk(
            id: String?,
            field: String = "amount",
        ): String? = id?.let { if (it in amountIds) it else null.also { flag(field, FlagReason.NOT_A_CANDIDATE) } }

        fun log(
            s: Segment,
            f: SegmentFields.Log,
        ): Segment {
            var amount = f.amount
            if (amount is AmountChoice.Candidate && amount.id !in amountIds) {
                flag("amount", FlagReason.NOT_A_CANDIDATE)
                amount = AmountChoice.NoneSaid
            }
            val category = category(f.category, f.direction)
            val account = account(f.account, "account")
            var toAccount = if (f.direction == Direction.TRANSFER) account(f.toAccount, "to_account") else AccountChoice.NotSaid
            if (account is AccountChoice.Existing && toAccount == account) {
                flag("to_account", FlagReason.SAME_ACCOUNT)
                toAccount = AccountChoice.NotSaid
            }
            var date = f.date
            if (date is DateChoice.Candidate && date.id !in dateIds) {
                flag("date", FlagReason.UNKNOWN_ID)
                date = DateChoice.NotSaid
            }
            val notes = f.noteWords.filter { it in 0 until n }.distinct().sorted()
            // Money first (H10): an ask the model gave, or an amount it could not pick, empties the amount and asks.
            var ask = s.ask?.takeIf { it.template != AskTemplate.ASK_WHICH_ENTRY }?.let { a -> if (inMessage(a.slotWords)) a else a.copy(slotWords = s.words) }
            if (ask != null) amount = if (amount == AmountChoice.NotPaid) AmountChoice.NotPaid else AmountChoice.NoneSaid
            if (amount !is AmountChoice.Candidate && ask == null) {
                ask = AskBack(if (amount == AmountChoice.NotPaid) AskTemplate.ASK_PAID_AMOUNT else AskTemplate.ASK_MISSING_AMOUNT, s.words)
            }
            return s.copy(
                fields = f.copy(amount = amount, category = category, account = account, toAccount = toAccount, date = date, noteWords = notes),
                ask = ask,
            )
        }

        private fun category(
            c: CategoryChoice,
            direction: Direction,
        ): CategoryChoice =
            when (c) {
                is CategoryChoice.Existing -> {
                    val option = categories[c.id]
                    val reason = when {
                        option == null -> FlagReason.UNKNOWN_ID
                        option.archived -> FlagReason.ARCHIVED
                        direction != Direction.TRANSFER && option.income != (direction == Direction.INCOME) -> FlagReason.WRONG_DIRECTION
                        else -> null
                    }
                    if (reason == null) c else CategoryChoice.NoneFits.also { flag("category", reason) }
                }
                is CategoryChoice.New -> {
                    val reason = if (!inMessage(c.words)) {
                        FlagReason.NOT_IN_MESSAGE
                    } else {
                        val name = words(c.words)
                        val taken = input.categories.any { it.name.equals(name, ignoreCase = true) } ||
                            input.learned.any { it.word.equals(name, ignoreCase = true) }
                        if (taken) FlagReason.EXISTING_NAME else null
                    }
                    if (reason == null) c else CategoryChoice.NoneFits.also { flag("category", reason) }
                }
                CategoryChoice.NoneFits -> c
            }

        private fun account(
            a: AccountChoice,
            field: String,
        ): AccountChoice = if (a is AccountChoice.Existing && a.id !in accountIds) AccountChoice.NotSaid.also { flag(field, FlagReason.UNKNOWN_ID) } else a

        fun setup(f: SegmentFields.Setup): SegmentFields.Setup {
            val nameWords = f.nameWords?.takeIf { inMessage(it) } ?: null.also { if (f.nameWords != null) flag("name", FlagReason.NOT_IN_MESSAGE) }
            val categoryId = f.categoryId?.takeIf { it in categories && categories.getValue(it).archived.not() }
                ?: null.also { if (f.categoryId != null) flag("category", FlagReason.UNKNOWN_ID) }
            val counterparty = f.counterpartyWords?.takeIf { inMessage(it) }
                ?: null.also { if (f.counterpartyWords != null) flag("counterparty", FlagReason.NOT_IN_MESSAGE) }
            val dueDate =
                f.dueDateId?.takeIf { it in dateIds || it in singleDayRangeIds }
                    ?: null.also { if (f.dueDateId != null) flag("due_date", FlagReason.UNKNOWN_ID) }
            return f.copy(
                nameWords = nameWords,
                categoryId = categoryId,
                amountId = amountOk(f.amountId),
                emisLeftId = amountOk(f.emisLeftId, "emis_left"),
                dueDayId = amountOk(f.dueDayId, "due_day"),
                dueDateId = dueDate,
                counterpartyWords = counterparty,
            )
        }

        fun edit(
            s: Segment,
            f: SegmentFields.Edit,
        ): Segment {
            val targetOk = when (val t = f.target) {
                is EntryTarget.Recent -> t.id in recentIds
                EntryTarget.Last -> recentIds.isNotEmpty()
                is EntryTarget.Search -> inMessage(t.words)
            }
            val valueOk = when (f.field) {
                EditField.AMOUNT -> f.value in amountIds
                EditField.CATEGORY -> f.value != null && categories[f.value]?.archived == false
                EditField.ACCOUNT -> f.value in accountIds
                EditField.DATE -> f.value in dateIds
                EditField.NOTE -> true
            }
            if (!valueOk && f.value != null) flag("value", FlagReason.UNKNOWN_ID)
            val fields = f.copy(value = if (valueOk) f.value else null, noteWords = f.noteWords.filter { it in 0 until n })
            return whichEntry(s.copy(fields = fields, ask = null), targetOk)
        }

        fun delete(
            s: Segment,
            f: SegmentFields.Delete,
        ): Segment {
            val targetOk = when (val t = f.target) {
                is EntryTarget.Recent -> when (f.kind) {
                    DeleteKind.ENTRY -> t.id in recentIds
                    DeleteKind.CATEGORY, DeleteKind.LIMIT -> t.id in categories
                    DeleteKind.ACCOUNT -> t.id in accountIds
                }
                EntryTarget.Last -> f.kind == DeleteKind.ENTRY && recentIds.isNotEmpty()
                is EntryTarget.Search -> inMessage(t.words)
            }
            val dateId = f.dateId?.takeIf { it in dateIds } ?: null.also { if (f.dateId != null) flag("date", FlagReason.UNKNOWN_ID) }
            return whichEntry(s.copy(fields = f.copy(dateId = dateId), ask = null), targetOk)
        }

        /** An edit or delete whose target is not one of the supplied entries asks which one (§5.5, FC-164). */
        private fun whichEntry(
            s: Segment,
            targetOk: Boolean,
        ): Segment {
            if (targetOk) return s
            flag("target", FlagReason.UNKNOWN_ID)
            return s.copy(ask = AskBack(AskTemplate.ASK_WHICH_ENTRY, s.words))
        }

        fun question(f: SegmentFields.Question): SegmentFields.Question {
            val info = f.workflowId?.let { workflows.find(it) }
            val workflowId = when {
                f.workflowId == null -> null
                info == null || !info.runnable -> null.also { flag("workflow", FlagReason.NOT_RUNNABLE) }
                gate.canUse(info.featureKey) != GateDecision.Allowed -> null.also { flag("workflow", FlagReason.NOT_ALLOWED) }
                else -> info.id
            }
            val slots = f.slots.filterValues { v -> v !is SlotValue.Words || inMessage(v.words) }
            // The reason line is shown as written, so it may hold no number the user did not give (number guard, S7-C5).
            val reasoning = f.reasoning?.takeIf { NumberGuard.check(it, GroundedNumbers.of(texts = listOf(input.text))).passed }
                ?: null.also { if (f.reasoning != null) flag("reasoning", FlagReason.HAS_NUMBER) }
            return f.copy(workflowId = workflowId, slots = if (workflowId == null) emptyMap() else slots, reasoning = reasoning)
        }

        fun settingOk(f: SegmentFields.Setting): Boolean {
            val def = RouteCatalog.setting(f.key) ?: return false
            return f.valueId in def.values ||
                (def.takes == RouteCatalog.Takes.TIME && f.valueId in timeIds) ||
                (def.takes == RouteCatalog.Takes.AMOUNT && f.valueId in amountIds)
        }

        fun navigate(f: SegmentFields.Navigate): SegmentFields.Navigate? {
            if (f.screenId !in RouteCatalog.screens) return null
            return f.copy(
                periodId = f.periodId?.takeIf { it in RouteCatalog.periods },
                categoryId = f.categoryId?.takeIf { it in categories },
            )
        }

        fun learnedOk(f: SegmentFields.Learned): Boolean =
            f.action != LearnedAction.FORGET_ONE || f.itemId?.removePrefix("l")?.toIntOrNull()?.let { it in 1..input.learned.size } == true

        fun answer(f: SegmentFields.AnswerToAsk): SegmentFields.AnswerToAsk? {
            if (input.pendingAsk == null) {
                flag("ask", FlagReason.NO_PENDING_ASK)
                return null
            }
            val amountId = amountOk(f.amountId)
            // "220" that is not one of the candidates is no answer: Penny asks again, never guesses (§9.2).
            val reply = if (f.reply == AskReply.AMOUNT && amountId == null) AskReply.RESTATED else f.reply
            return f.copy(reply = reply, amountId = amountId)
        }
    }
}
