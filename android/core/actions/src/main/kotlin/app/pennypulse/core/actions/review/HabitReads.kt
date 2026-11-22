package app.pennypulse.core.actions.review

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.port.HomeReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.RecordsReader
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.LearnedPreferences
import app.pennypulse.domain.review.PreferenceKind
import app.pennypulse.domain.review.ProposalStore
import app.pennypulse.domain.rules.PostLogHistory
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/* Habit and review reads for the starting workflows (P13 part F, LLD 21 §7.1). All lock-unsafe reads. */

private fun spec(
    name: ActionName,
    vararg fields: Pair<String, Sensitivity>,
) = ActionSpec(name, ActionKind.READ, FeatureKey.READS_BASIC, lockSafe = false, outputFields = fields.map { OutputField(it.first, it.second) })

/** No-spend days the user confirmed in a period, up to today (the same count Post-Log Insights shows, LLD 06). */
data class NoSpendDays(val count: Int, val from: LocalDate, val to: LocalDate)

/** `no_spend_days` (READ): all PUBLIC. Input: period id, null for current. */
class NoSpendDaysAction(
    private val periods: PeriodNavigator,
    private val records: RecordsReader,
    private val history: PostLogHistory,
    private val clock: Clock,
) : Action<String?, NoSpendDays> {
    override val spec = spec(NAME, "count" to Sensitivity.PUBLIC, "from" to Sensitivity.PUBLIC, "to" to Sensitivity.PUBLIC)

    override suspend fun run(
        input: String?,
        ctx: ActionContext,
    ): PennyResult<NoSpendDays> {
        val span = records.observe(input ?: periods.prepareCurrent()).first()?.span ?: return PennyResult.Err(PennyError.NotFound)
        val to = minOf(span.endsOn, LocalDate.now(clock))
        if (to.isBefore(span.startsOn)) return PennyResult.Ok(NoSpendDays(0, span.startsOn, span.startsOn))
        return PennyResult.Ok(NoSpendDays(history.noSpendDays(span.startsOn, to), span.startsOn, to))
    }

    companion object {
        val NAME = ActionName("no_spend_days")
    }
}

/** The logging streak as Home shows it (S-HO-12): [current] includes today once something is logged today. */
data class StreakStatus(val current: Int, val longest: Int, val freezesLeft: Int, val loggedToday: Boolean)

/** `streak_status` (READ): all PUBLIC. Not found before onboarding. */
class StreakStatusAction(private val home: HomeReader) : Action<Unit, StreakStatus> {
    override val spec = spec(
        NAME,
        "current" to Sensitivity.PUBLIC,
        "longest" to Sensitivity.PUBLIC,
        "freezes_left" to Sensitivity.PUBLIC,
        "logged_today" to Sensitivity.PUBLIC,
    )

    override suspend fun run(
        input: Unit,
        ctx: ActionContext,
    ): PennyResult<StreakStatus> {
        val view = home.observe().first()
        if (!view.hasProfile) return PennyResult.Err(PennyError.NotFound)
        val s = view.model?.streak ?: return PennyResult.Ok(StreakStatus(0, 0, 0, view.loggedToday))
        return PennyResult.Ok(StreakStatus(s.current, s.longest, s.freezesLeft, s.loggedToday))
    }

    companion object {
        val NAME = ActionName("streak_status")
    }
}

/** Entries waiting in review forms (LLD 07): how many forms and rows, and how many rows are ready to save. */
data class OpenProposals(val batches: Int, val rows: Int, val ready: Int)

/** `list_open_proposals` (READ): counts only, all PUBLIC. */
class ListOpenProposalsAction(private val store: ProposalStore) : Action<Unit, OpenProposals> {
    override val spec = spec(NAME, "batches" to Sensitivity.PUBLIC, "rows" to Sensitivity.PUBLIC, "ready" to Sensitivity.PUBLIC)

    override suspend fun run(
        input: Unit,
        ctx: ActionContext,
    ): PennyResult<OpenProposals> {
        val open = store.observeOpen().first()
        val rows = open.flatMap { it.proposals }
        return PennyResult.Ok(OpenProposals(open.size, rows.size, rows.count { it.isComplete }))
    }

    companion object {
        val NAME = ActionName("list_open_proposals")
    }
}

/** One thing Penny learned from the user's own edits: their [word] and what it now means ([target], a category or account name). */
data class LearnedItem(val word: String, val kind: PreferenceKind, val target: String, val confirmations: Int)

/**
 * `list_learned` (READ, LLD 21 §13): the user's words are NOTE (their own text) and the targets CORE (they may be account names), so
 * nothing of it reaches the cloud. Most confirmed first; an item whose category or account is gone is left out.
 */
class ListLearnedAction(private val learned: LearnedPreferences, private val categories: CategoryReader, private val accounts: AccountReader) :
    Action<Unit, List<LearnedItem>> {
    override val spec = spec(NAME, "word" to Sensitivity.NOTE, "target" to Sensitivity.CORE, "confirmations" to Sensitivity.PUBLIC)

    override suspend fun run(
        input: Unit,
        ctx: ActionContext,
    ): PennyResult<List<LearnedItem>> {
        val accountNames = accounts.observeAccountsWithBalances().first().associate { it.account.id to it.account.name }
        val items = learned.observeAll().first().sortedByDescending { it.confirmations }.mapNotNull { p ->
            val target = when (p.kind) {
                PreferenceKind.WORD_TO_CATEGORY -> categories.get(p.valueId)?.name
                PreferenceKind.WORD_TO_ACCOUNT -> accountNames[p.valueId]
            } ?: return@mapNotNull null
            LearnedItem(p.word, p.kind, target, p.confirmations)
        }
        return PennyResult.Ok(items)
    }

    companion object {
        val NAME = ActionName("list_learned")
    }
}
