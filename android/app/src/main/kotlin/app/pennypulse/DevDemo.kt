package app.pennypulse

import app.pennypulse.core.actions.review.ProposalIntake
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatStore
import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.Trace
import app.pennypulse.domain.chat.TraceStep
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.review.EntryField
import app.pennypulse.domain.review.FieldFlag
import app.pennypulse.domain.review.ProposalOrigin
import app.pennypulse.domain.review.ProposedEntry
import app.pennypulse.formats.Point
import app.pennypulse.formats.Series
import app.pennypulse.formats.VisualCodec
import app.pennypulse.formats.VisualKind
import app.pennypulse.formats.VisualSpec
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * Debug-only stand-ins (PP-D73) so the step 5 shells can be tried before voice (step 8) and live answers (step 7) exist. Shown only
 * in debug and internal builds (Settings → Internal testing). They use the user's own categories and accounts; the amounts are
 * fixed round test figures, and nothing is saved unless the user taps Save.
 */
class DevDemo @Inject constructor(
    private val intake: ProposalIntake,
    private val chat: ChatStore,
    private val categories: CategoryReader,
    private val accounts: AccountReader,
    private val ids: IdGenerator,
) {
    /** Three spoken entries: one ready, one with a guessed account, one naming a category that does not exist yet. */
    suspend fun voiceBatch() {
        val cats = categories.observe(CategoryKind.EXPENSE).first().map { it.category }.filter { !it.archived }
        val account = accounts.observeAccountsWithBalances().first().firstOrNull { !it.account.isArchived }?.account
        val first = cats.getOrNull(0) ?: return
        val second = cats.getOrNull(1) ?: first
        val entries = listOf(
            entry(12_000, first.id, null, note = "test one"),
            entry(45_000, second.id, account?.id, note = "test two").let { e ->
                if (account != null) e.copy(flags = mapOf(EntryField.ACCOUNT to FieldFlag.GUESSED)) else e
            },
            entry(80_000, null, null, note = "test three", newCategory = "Test category"),
        )
        intake.propose(ProposalOrigin.VOICE, "Test: three entries from your own categories", entries)
    }

    /** A question, an answer with its trace and two charts, and two proposed entries under it. */
    suspend fun chatAnswer() {
        val cats = categories.observe(CategoryKind.EXPENSE).first().map { it.category }.filter { !it.archived }.take(DEMO_CATEGORIES)
        if (cats.isEmpty()) return
        chat.append(ChatRole.USER, "Test: where did my money go this week?")
        val trace = Trace(
            steps = listOf(
                TraceStep("Read this week's spending", StepPlace.PHONE, "get_spending(period: week)", "${cats.size} categories"),
                TraceStep("Swapped private words for placeholders", StepPlace.PHONE, "mask_private", "account names → ACCOUNT_1"),
                TraceStep("Asked Penny cloud to explain it", StepPlace.CLOUD, "explain_result", "1 request"),
                TraceStep("Put your words back", StepPlace.PHONE, "unmask", "ACCOUNT_1 → your account"),
            ),
            durationMs = 2_100,
            sent = "Explain spending by category {top_category} is {top_pct} of the week, ACCOUNT_1 paid most",
            kept = listOf("Your name", "Salary & income", "Balances", "Account names & numbers", "Other transactions"),
        )
        val bars = VisualSpec(
            kind = VisualKind.HBAR,
            title = "Test chart: this week by category",
            unit = "INR",
            series = listOf(Series("Spent", points = cats.mapIndexed { i, c -> Point(c.name, (DEMO_CATEGORIES - i) * 25_000L) })),
            alt = "Test chart of spending by category",
        )
        val share = bars.copy(kind = VisualKind.DONUT, title = "Test chart: share of the week")
        val batchId = intake.propose(
            ProposalOrigin.NL_TEXT,
            null,
            listOf(entry(9_900, cats.first().id, null, note = "test four"), entry(25_000, cats.last().id, null, note = "test five")),
        ).firstOrNull()
        chat.append(
            ChatRole.ASSISTANT,
            "This is a test answer. Live answers arrive with Penny's agent. The charts and the two entries below show how they will look.",
            trace = trace,
            visuals = listOf(VisualCodec.encode(bars), VisualCodec.encode(share)),
            proposalBatchId = batchId,
        )
    }

    private fun entry(
        minor: Long,
        categoryId: String?,
        accountId: String?,
        note: String,
        newCategory: String? = null,
    ) = ProposedEntry(ids.newId(), AddMode.EXPENSE, Money(minor), categoryId, accountId, null, note, newCategoryName = newCategory, words = note)

    private companion object {
        const val DEMO_CATEGORIES = 4
    }
}
