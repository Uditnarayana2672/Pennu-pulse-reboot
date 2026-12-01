package app.pennypulse.core.ai.harness

import app.pennypulse.domain.ai.AccountChoice
import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.AskBack
import app.pennypulse.domain.ai.CategoryChoice
import app.pennypulse.domain.ai.DateChoice
import app.pennypulse.domain.ai.Direction
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.OutOfScopeKind
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.SetupKind
import app.pennypulse.domain.behaviour.StatedTime
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.review.EntryField
import app.pennypulse.domain.review.FieldFlag
import app.pennypulse.domain.review.Proposal
import java.time.LocalDate

/** A review-form row built from a LOG part, with its ask-back when the money is unclear (H10). */
data class LogRow(val proposal: Proposal.Log, val ask: AskBack?, val item: String, val candidates: List<Money>)

/** What the router decided for one message, in the order the harness runs it. */
sealed interface Task {
    /** The reply to Penny's open ask-back (§9.2). */
    data class AnswerAsk(val fields: SegmentFields.AnswerToAsk) : Task

    /** LOG parts become rows in the review form; nothing is written until the user saves (S7-C6). */
    data class Propose(val rows: List<LogRow>) : Task

    /** SETUP parts (categories, limits, copy last month, accounts) become rows in the review form, in the order that makes the result right (AI-U06). */
    data class Setup(val rows: List<Proposal>) : Task

    /** A question with a workflow. [waitsForForm] when the same message also logged something (R8, PP-D42). */
    data class Question(val fields: SegmentFields.Question, val waitsForForm: Boolean) : Task

    /** A question no workflow covers: "I can't answer that yet" and three chips (S7-C4). */
    data object CantAnswerYet : Task

    /** Setup, edit, delete, undo, settings, navigation, help, learned words, transfers: parts F and G. */
    data class Later(val task: ChatTask) : Task

    data class Template(val kind: TemplateKind) : Task

    data class Refuse(val kind: OutOfScopeKind) : Task
}

/**
 * LLD 21 §6: intent to task. Logs come first so a question in the same message can wait for the form (R8); a greeting next to anything
 * else is dropped (FC-169); a part that could not be understood gets one "I didn't get that" at the end. Amounts come only from the
 * preparer's candidates (S7-C6).
 */
class Router(private val ids: IdGenerator) {
    fun route(
        checked: Checked,
        input: PreparedInput,
    ): List<Task> {
        val segments = checked.segments
        val answers = segments.mapNotNull { (it.fields as? SegmentFields.AnswerToAsk)?.let(Task::AnswerAsk) }
        val logs = segments.filter { it.intent == Intent.LOG && (it.fields as SegmentFields.Log).direction != Direction.TRANSFER }
        val rows = logs.map { row(it, it.fields as SegmentFields.Log, input) }
        val setupParts = segments.filter { it.intent == Intent.SETUP && (it.fields as SegmentFields.Setup).kind != SetupKind.SET_INCOME_SPLIT }
        val setupRows = setupRows(setupParts, input)
        val others = mutableListOf<Task>()
        for (s in segments) {
            val task = when (s.intent) {
                Intent.LOG -> if (s in logs) null else Task.Later(ChatTask(s.intent, s.fields, s.words, input))
                Intent.QUESTION -> {
                    val q = s.fields as SegmentFields.Question
                    if (q.workflowId == null) Task.CantAnswerYet else Task.Question(q, waitsForForm = rows.isNotEmpty())
                }
                Intent.OUT_OF_SCOPE -> Task.Refuse((s.fields as SegmentFields.OutOfScope).kind)
                Intent.NOT_A_LOG -> Task.Template(TemplateKind.NOT_A_LOG)
                Intent.SETUP -> if (s in setupParts) null else Task.Later(ChatTask(s.intent, s.fields, s.words, input))
                Intent.EDIT, Intent.DELETE, Intent.UNDO, Intent.SETTING, Intent.NAVIGATE, Intent.HELP, Intent.LEARNED ->
                    Task.Later(ChatTask(s.intent, s.fields, s.words, input))
                Intent.ANSWER_TO_ASK, Intent.CHITCHAT, Intent.UNCLEAR -> null
            }
            if (task != null && task !in others) others += task
        }
        val tasks =
            answers + listOfNotNull(rows.takeIf { it.isNotEmpty() }?.let(Task::Propose), setupRows.takeIf { it.isNotEmpty() }?.let(Task::Setup)) + others
        val unclear = segments.any { it.intent == Intent.UNCLEAR } || segments.isEmpty()
        return when {
            unclear -> tasks + Task.Template(TemplateKind.UNCLEAR)
            tasks.isEmpty() -> listOf(Task.Template(TemplateKind.CHITCHAT))
            else -> tasks
        }
    }

    /**
     * Setup parts as review rows, ordered so the result is right whatever order they were said in: new categories and accounts, then
     * "same as last month", then the single limits (a limit the person named wins over the copied one). A part with no usable name or
     * category is dropped here; the validator already emptied every id that was not real.
     */
    private fun setupRows(
        parts: List<Segment>,
        input: PreparedInput,
    ): List<Proposal> {
        fun text(r: IntRange) = r.joinToString(" ") { input.words[it].text }
        fun name(r: IntRange?) = r?.let { text(it).replaceFirstChar { c -> c.uppercase() } }?.ifBlank { null }
        fun amount(id: String?) = id?.let { a -> input.amounts.firstOrNull { it.id == a }?.value }
        val made = mutableListOf<Proposal>()
        val copies = mutableListOf<Proposal>()
        val limits = mutableListOf<Proposal>()
        for (s in parts) {
            val f = s.fields as SegmentFields.Setup
            val said = text(s.words)
            when (f.kind) {
                SetupKind.CREATE_CATEGORY -> name(f.nameWords)?.let {
                    val debt = debtDraft(f, input)
                    made +=
                        Proposal.CreateCategory(
                            ids.newId(),
                            it,
                            income = false,
                            words = said,
                            bucket = if (debt !=
                                null
                            ) {
                                Bucket.DEBT
                            } else {
                                f.bucket
                            },
                            debt = debt,
                        )
                }
                SetupKind.CREATE_ACCOUNT -> name(f.nameWords)?.let {
                    made +=
                        Proposal.CreateAccount(ids.newId(), it, accountType(f.accountType), amount(f.amountId), said)
                }
                SetupKind.COPY_LAST_MONTH -> copies += Proposal.CopyBudgets(ids.newId(), said)
                SetupKind.SET_LIMIT -> {
                    val fresh = if (f.categoryId == null) name(f.nameWords) else null
                    if (f.categoryId != null || fresh != null) limits += Proposal.SetLimit(ids.newId(), f.categoryId, amount(f.amountId), fresh, said)
                }
                SetupKind.SET_INCOME_SPLIT -> Unit
            }
        }
        return made + copies.take(1) + limits
    }

    /**
     * What was said about a debt, as the draft the category form fills (P18). The model only pointed: every number is the amount the
     * preparer found ("14" is plain digits, read back as a count), the date is the preparer's, the counterparty is the user's own words.
     * Whether the draft is enough is [app.pennypulse.domain.debt.DebtValidator]'s call, made when the row is checked.
     */
    private fun debtDraft(
        f: SegmentFields.Setup,
        input: PreparedInput,
    ): DebtDraft? {
        val type = f.debtType ?: return null
        fun plain(id: String?) = DebtDraft.plain(id?.let { a -> input.amounts.firstOrNull { it.id == a }?.value })
        val who = f.counterpartyWords?.joinToString(" ") { input.words[it].text }?.replaceFirstChar { it.uppercase() }.orEmpty()
        return DebtDraft(
            type = type,
            amount = plain(f.amountId),
            emisLeft = plain(f.emisLeftId),
            dueDay = plain(f.dueDayId),
            counterparty = who,
            dueOn = f.dueDateId?.let { dueDate(it, input) },
        )
    }

    /**
     * The date the preparer found for [id]: a date candidate, or a written calendar day ("15 Jan"), which the preparer resolves to the
     * latest such day on or before today (it was made for the ledger). A debt falls due ahead, so a day found in the past means its next
     * coming one.
     */
    private fun dueDate(
        id: String,
        input: PreparedInput,
    ): LocalDate? {
        input.dates.firstOrNull { it.id == id }?.let { return it.value }
        val found = input.dateRanges.firstOrNull { it.id == id }?.from ?: return null
        return if (found.isBefore(input.today)) found.plusYears(1).takeIf { !it.isBefore(input.today) } else found
    }

    private fun accountType(said: String?) = said?.takeIf { it in ACCOUNT_TYPES } ?: DEFAULT_ACCOUNT_TYPE

    private fun row(
        s: Segment,
        f: SegmentFields.Log,
        input: PreparedInput,
    ): LogRow {
        fun text(r: IntRange) = r.joinToString(" ") { input.words[it].text }
        val amount = (f.amount as? AmountChoice.Candidate)?.let { c -> input.amounts.first { it.id == c.id }.value }
        val (categoryId, newName) = when (val c = f.category) {
            is CategoryChoice.Existing -> c.id to null
            is CategoryChoice.New -> null to text(c.words).replaceFirstChar { it.uppercase() }
            CategoryChoice.NoneFits -> null to null
        }
        val said = (f.account as? AccountChoice.Existing)?.id
        val account = said ?: input.accounts.firstOrNull { it.isDefault }?.id
        val date = (f.date as? DateChoice.Candidate)?.let { c -> input.dates.first { it.id == c.id }.value } ?: input.today
        val note = f.noteWords.joinToString(" ") { input.words[it].text }.ifBlank { null }
        // LLD 23 §4.1: time words count only inside this row's own words, so "lunch 180, dinner 250" gives each row its own part of day.
        val clock = input.times.firstOrNull { it.words.first in s.words }
        val stated = when {
            clock != null && clock.approx -> StatedTime.Approx(clock.value)
            clock != null -> StatedTime.Exact(clock.value)
            input.justNow.any { it.first in s.words } -> StatedTime.JustNow
            else -> null
        }
        val proposal = Proposal.Log(
            id = ids.newId(),
            mode = if (f.direction == Direction.INCOME) AddMode.INCOME else AddMode.EXPENSE,
            amount = amount,
            categoryId = categoryId,
            accountId = account,
            date = date,
            note = note,
            newCategoryName = newName,
            words = text(s.words),
            flags = if (said == null && account != null) mapOf(EntryField.ACCOUNT to FieldFlag.GUESSED) else emptyMap(),
            time = stated,
            daypart = input.dayparts.firstOrNull { it.words.first in s.words }?.daypart,
        )
        val candidates = input.amounts.filter { a -> a.words.first in s.words || a.words.last in s.words }.map { it.value }.distinct()
        return LogRow(proposal, s.ask, s.ask?.let { text(it.slotWords) } ?: text(s.words), candidates)
    }

    private companion object {
        val ACCOUNT_TYPES = setOf("cash", "bank", "wallet")
        const val DEFAULT_ACCOUNT_TYPE = "bank"
    }
}
