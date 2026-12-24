package app.pennypulse.core.ailocal

import app.pennypulse.core.ai.harness.CloudCall
import app.pennypulse.core.ai.harness.CloudReadiness
import app.pennypulse.core.ai.harness.CloudSink
import app.pennypulse.core.ai.harness.ContextSnapshot
import app.pennypulse.core.ai.harness.HarnessContext
import app.pennypulse.core.ai.harness.Router
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.harness.Task
import app.pennypulse.core.ai.harness.UnderstanderFactory
import app.pennypulse.core.ai.harness.UnderstandingValidator
import app.pennypulse.core.ai.prepare.LogLine
import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.core.ai.privacy.KeptItem
import app.pennypulse.domain.ai.AccountChoice
import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.Direction
import app.pennypulse.domain.ai.LearnedHint
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.localmodel.NoteCloudStop
import app.pennypulse.domain.localmodel.NoteEntry
import app.pennypulse.domain.localmodel.NoteGap
import app.pennypulse.domain.localmodel.NoteLeftover
import app.pennypulse.domain.localmodel.NoteOpen
import app.pennypulse.domain.localmodel.NoteRead
import app.pennypulse.domain.localmodel.NoteReader
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.Proposal
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/** Port: the category this person usually files a word under ("noodles" → Food), from their own saved entries. */
fun interface WordHistory {
    suspend fun hints(words: List<String>): List<LearnedHint>
}

/**
 * Home's note box. Each entry goes through the chat's own steps (prepare → understand → check → route), in this order:
 *
 * 1. the phone's own rules: names, this person's history, and the kinds of things people buy;
 * 2. Penny cloud, only for an entry the rules could not finish, and only when the plan, the sign-in and the notice allow it;
 * 3. the text model on the phone, when it is installed and the cloud could not help: its category is a guess and goes to review.
 *
 * Every complete entry is returned; an entry with no account said takes the primary account. What is missing from the rest is
 * reported so Penny can ask. The words that are not the amount, date or account always become the description.
 */
class PennyNoteReader(
    private val context: HarnessContext,
    private val path: LocalPath,
    private val cloud: UnderstanderFactory,
    private val validator: UnderstandingValidator,
    private val router: Router,
    private val newRequestId: () -> String,
    private val history: WordHistory = WordHistory { emptyList() },
) : NoteReader {
    override suspend fun read(
        text: String,
        day: LocalDate?,
    ): PennyResult<NoteRead> = coroutineScope {
        // "yesterday" in an older day's note means the day before that note.
        val ctx = context.snapshot().let { if (day == null) it else it.copy(today = day) }
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val pieces = lines.map { line -> LogLine.split(line).flatMap(LogLine::items).map { onPhone(it, ctx) } }
        val gate = CloudGate(ctx)
        val slots = Semaphore(CLOUD_AT_ONCE)
        val asked = pieces.map { line ->
            line.map { p -> async { if (p.canBeHelped) slots.withPermit { inCloud(p, ctx, gate) } else p } }
        }.map { it.awaitAll() }
        // One entry at a time: one model, one thread.
        val model = path.readsNotes()
        val read = asked.map { line -> line.map { p -> if (model && p.canBeHelped) byModel(p, ctx) else p.result } }

        val entries = mutableListOf<NoteEntry>()
        val leftover = mutableListOf<NoteLeftover>()
        val open = mutableListOf<NoteOpen>()
        lines.zip(read).forEach { (line, results) ->
            results.forEach { r -> entries += r.entries.map { it.copy(line = line) } }
            val missing = results.flatMap { it.open }.map { it.copy(line = line) }
            open += missing
            missing.firstOrNull()?.let { leftover += NoteLeftover(line, it.gap) }
        }
        PennyResult.Ok(NoteRead(entries, leftover, if (leftover.isEmpty()) NoteCloudStop.NONE else gate.stop, open))
    }

    private class Piece(val input: PreparedInput, val result: Read) {
        /** A missing amount or account is for the person to say; a reader can only read what is written. */
        val canBeHelped: Boolean get() = result.open.any { it.gap == NoteGap.CATEGORY || it.gap == NoteGap.UNREAD }
    }

    /** What one piece of a line gave: the entries that are complete, and what is still missing from the rest. */
    private data class Read(val entries: List<NoteEntry> = emptyList(), val open: List<NoteOpen> = emptyList()) {
        /** A second reader's answer is taken only when it leaves less to ask. */
        fun beats(other: Read) = open.size < other.open.size && entries.size >= other.entries.size
    }

    private fun gap(
        input: PreparedInput,
        gap: NoteGap,
    ): Read {
        val item = LogLine.noteWords(input, input.words.indices, input.amounts.firstOrNull()?.id, null).joinToString(" ") { input.words[it].text }
        return Read(open = listOf(NoteOpen("", gap, item, amount = input.amounts.singleOrNull()?.value)))
    }

    private suspend fun onPhone(
        text: String,
        ctx: ContextSnapshot,
    ): Piece {
        val input = LogLine.clean(
            Preparer.prepare(
                PrepareRequest(
                    text = text,
                    language = ctx.language,
                    today = ctx.today,
                    categories = ctx.categories,
                    accounts = ctx.accounts,
                    learned = ctx.learned + history.hints(text.split(' ').filter { it.isNotBlank() }),
                    recentEntries = ctx.recentEntries,
                    workflows = emptyList(),
                ),
            ),
        )
        if (input.amounts.isEmpty()) return Piece(input, gap(input, NoteGap.AMOUNT))
        if (isTransfer(input)) return Piece(input, gap(input, NoteGap.TRANSFER))
        return Piece(input, entries(LocalUnderstander(RuleModel(RULES)).understand(input), input, ctx))
    }

    private suspend fun byModel(
        piece: Piece,
        ctx: ContextSnapshot,
    ): Read {
        val understood = (path.understand(piece.input) as? PennyResult.Ok)?.value ?: return piece.result
        return entries(understood, piece.input, ctx).takeIf { it.beats(piece.result) } ?: piece.result
    }

    private suspend fun inCloud(
        piece: Piece,
        ctx: ContextSnapshot,
        gate: CloudGate,
    ): Piece {
        if (!gate.open) return piece
        val call = CloudCall(newRequestId(), emptyList(), ctx.identity, ctx.accountNames, gate, meanings = ctx.meanings)
        val answer = withTimeoutOrNull(CLOUD_LIMIT_MS) { cloud.forQuestion(call).understand(piece.input) }
        if (answer == null) gate.failed()
        val understood = (answer as? PennyResult.Ok)?.value ?: return piece
        return entries(understood, piece.input, ctx).takeIf { it.beats(piece.result) }?.let { Piece(piece.input, it) } ?: piece
    }

    /** Money moving between the person's own accounts: that needs both accounts, which the full form asks for. */
    private fun isTransfer(input: PreparedInput): Boolean {
        val accounts = LogLine.accounts(input, input.words.indices).size
        val words = input.words.map { it.text.lowercase() }
        return accounts > 1 || words.any { it in TRANSFER_WORDS } || (accounts == 1 && words.any { it in MOVE_WORDS })
    }

    private fun entries(
        understood: Understanding,
        input: PreparedInput,
        ctx: ContextSnapshot,
    ): Read {
        val checked = validator.check(inOwnWords(understood, input), input)
        if (checked.segments.any { (it.fields as? SegmentFields.Log)?.direction == Direction.TRANSFER }) return gap(input, NoteGap.TRANSFER)
        val rows = router.route(checked, input).filterIsInstance<Task.Propose>().flatMap { it.rows }.map { it.proposal }
        if (rows.isEmpty()) return gap(input, NoteGap.UNREAD)
        val primary = ctx.accounts.firstOrNull { it.isDefault }?.id ?: ctx.accounts.singleOrNull()?.id
        val read = rows.mapIndexed { i, row ->
            val guessed = understood.confidence["category[$i]"]?.permille == LlmModel.MODEL
            entryOf(row, primary, ctx.today, guessed)
        }
        return Read(read.flatMap { it.entries }, read.flatMap { it.open })
    }

    /** Whoever read the line, the account it names and the description come from the person's own words, by code. */
    private fun inOwnWords(
        u: Understanding,
        input: PreparedInput,
    ): Understanding =
        u.copy(
            segments = u.segments.map { s ->
                val f = s.fields as? SegmentFields.Log ?: return@map s
                val range = s.words.first.coerceAtLeast(0)..s.words.last.coerceAtMost(input.words.lastIndex)
                val account = LogLine.account(input, range)?.let { AccountChoice.Existing(it.id) } ?: f.account
                val note = LogLine.noteWords(input, range, (f.amount as? AmountChoice.Candidate)?.id, (account as? AccountChoice.Existing)?.id)
                s.copy(fields = f.copy(account = account, noteWords = note))
            },
        )

    /** A complete entry, or the first thing missing from it. */
    private fun entryOf(
        p: Proposal.Log,
        primary: String?,
        today: LocalDate,
        guessed: Boolean,
    ): Read {
        fun missing(gap: NoteGap) = Read(open = listOf(NoteOpen("", gap, p.note ?: p.words.orEmpty(), p.mode, p.amount, p.categoryId)))
        val amount = p.amount ?: return missing(NoteGap.AMOUNT)
        if (p.mode == AddMode.TRANSFER) return missing(NoteGap.TRANSFER)
        val account = p.accountId ?: primary ?: return missing(NoteGap.ACCOUNT)
        val category = p.categoryId ?: return missing(NoteGap.CATEGORY)
        // Money already spent: a day ahead ("friday" with a future verb) is taken as today, like the chat's form does.
        val date = p.date?.takeIf { !it.isAfter(today) } ?: today
        val entry = NoteEntry(
            p.words.orEmpty(), p.mode, amount, category, account, date, p.note, p.time, p.daypart, guessed, accountSaid = p.accountId != null,
        )
        return Read(listOf(entry))
    }

    /** Whether the cloud may be asked, and why it could not help; one for the whole note, so one refusal stops the other lines too. */
    private inner class CloudGate(ctx: ContextSnapshot) : CloudSink {
        @Volatile var stop: NoteCloudStop = when {
            !path.cloudAllowed() -> NoteCloudStop.LIMIT
            ctx.cloud == CloudReadiness.NEEDS_SIGN_IN -> NoteCloudStop.SIGN_IN
            ctx.cloud == CloudReadiness.NEEDS_NOTICE -> NoteCloudStop.NOTICE
            else -> NoteCloudStop.NONE
        }
            private set

        val open: Boolean get() = stop == NoteCloudStop.NONE

        fun failed() {
            stop = NoteCloudStop.FAILED
        }

        override suspend fun shaped(payload: String, maskedText: String, kept: Set<KeptItem>, startMs: Long, endMs: Long) = Unit

        override suspend fun blocked(leaks: List<String>, startMs: Long, endMs: Long) = failed()

        override suspend fun stopped(stop: Stop) {
            this.stop = when (stop) {
                Stop.NeedsSignIn -> NoteCloudStop.SIGN_IN
                Stop.NeedsCloudNotice -> NoteCloudStop.NOTICE
                Stop.Offline -> NoteCloudStop.OFFLINE
                is Stop.LimitReached, is Stop.Locked -> NoteCloudStop.LIMIT
                else -> NoteCloudStop.FAILED
            }
        }
    }

    private companion object {
        const val RULES = "note-rules"
        const val CLOUD_AT_ONCE = 3
        const val CLOUD_LIMIT_MS = 20_000L

        val TRANSFER_WORDS = setOf("transfer", "transferred", "withdraw", "withdrew", "withdrawal", "withdrawn")

        /** Only with an account named: "moved 500 to savings", not "movers 500". */
        val MOVE_WORDS = setOf("move", "moved", "shifted")
    }
}
