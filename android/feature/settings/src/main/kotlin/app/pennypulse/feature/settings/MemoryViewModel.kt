package app.pennypulse.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.behaviour.LinkPair
import app.pennypulse.core.actions.behaviour.RemoveLinkAction
import app.pennypulse.domain.behaviour.LinkedMoney
import app.pennypulse.domain.behaviour.SpendChoiceStore
import app.pennypulse.domain.behaviour.TxnLinkStore
import app.pennypulse.domain.memory.MemoryKind
import app.pennypulse.domain.memory.MemoryLine
import app.pennypulse.domain.memory.MemoryStatus
import app.pennypulse.domain.memory.MemoryStore
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.review.LearnedPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One memory line as the screen lists it, in the user's own words, with the day they said it. */
data class KnownLine(val id: String, val text: String, val on: LocalDate)

data class MemoryUiState(
    val loaded: Boolean = false,
    val people: List<KnownLine> = emptyList(),
    val meanings: List<KnownLine> = emptyList(),
    /** Preferences and routines. */
    val habits: List<KnownLine> = emptyList(),
    val goals: List<KnownLine> = emptyList(),
    val words: List<LearnedRow> = emptyList(),
    /** What the user said about their spending (P17 part G). */
    val spending: SpendChoiceLines = SpendChoiceLines(),
    /** Money the user said came back for a payment (part H). Not something "Forget all" removes: it changes what a payment cost. */
    val cameBack: List<LinkedMoney> = emptyList(),
) {
    val count: Int get() = forgettable + cameBack.size

    /** What "Forget all" clears. */
    val forgettable: Int get() = people.size + meanings.size + habits.size + goals.size + words.size + spending.count
    val empty: Boolean get() = count == 0
}

/** What Penny knows about the user, as both Settings' row and the screen read it. A goal not yet kept is not listed. */
internal fun knownAboutUser(
    memory: MemoryStore,
    learned: LearnedPreferences,
    categories: CategoryReader,
    accounts: AccountReader,
    zone: ZoneId,
    choices: SpendChoiceStore,
    links: TxnLinkStore,
): Flow<MemoryUiState> {
    val spending = combine(choices.observe(), categories.observe(CategoryKind.EXPENSE)) { data, e ->
        SpendChoiceLines.of(data, e.associate { it.category.id to it.category.name })
    }
    val words = combine(
        learned.observeAll(),
        categories.observe(CategoryKind.EXPENSE),
        categories.observe(CategoryKind.INCOME),
        accounts.observeAccountsWithBalances(),
    ) { prefs, e, i, a ->
        val names = (e + i).associate { it.category.id to it.category.name } + a.associate { it.account.id to it.account.name }
        prefs.mapNotNull { p -> names[p.valueId]?.let { LearnedRow(p.id, p.word, it) } }
    }
    return combine(memory.observeLines(), words, spending, links.observe()) { lines, rows, spent, cameBack ->
        fun of(vararg kinds: MemoryKind) = lines.filter { it.status == MemoryStatus.ACTIVE && it.kind in kinds }.map { it.known(zone) }
        MemoryUiState(
            loaded = true,
            people = of(MemoryKind.PERSON),
            meanings = of(MemoryKind.CATEGORY_MEANING),
            habits = of(MemoryKind.PREFERENCE, MemoryKind.ROUTINE),
            goals = of(MemoryKind.GOAL),
            words = rows,
            spending = spent,
            cameBack = cameBack.sortedByDescending { it.back.date },
        )
    }
}

private fun MemoryLine.known(zone: ZoneId) = KnownLine(id, text, createdAt.atZone(zone).toLocalDate())

/**
 * "Things Penny knows about you". Forgetting changes only Penny's own memory on this phone, never Records, so it calls the ports
 * directly rather than an action, as the learned words always have. It deletes at once.
 */
@HiltViewModel
class MemoryViewModel @Inject constructor(
    private val memory: MemoryStore,
    private val learned: LearnedPreferences,
    categories: CategoryReader,
    accounts: AccountReader,
    zone: ZoneId,
    private val choices: SpendChoiceStore,
    links: TxnLinkStore,
    private val actions: ActionExecutor,
) : ViewModel() {
    val state = knownAboutUser(memory, learned, categories, accounts, zone, choices, links)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), MemoryUiState())

    fun forget(id: String) {
        viewModelScope.launch { memory.remove(id) }
    }

    fun forgetWord(id: String) {
        viewModelScope.launch { learned.remove(id) }
    }

    /** Removing a choice, a name or a hidden item puts things back as if it had never been said. */
    fun forgetChoice(line: ChoiceLine) {
        viewModelScope.launch {
            when (line) {
                is ChoiceLine.Choice -> choices.removePreference(line.preference.target, line.preference.key, line.preference.periodId)
                is ChoiceLine.Name -> choices.removeLabel(line.signature, line.kind)
                is ChoiceLine.Hidden -> choices.restore(line.signature)
            }
        }
    }

    /** Undoes "yes, it was". It changes what chat counts, so it goes through the executor like any such write. */
    fun removeLink(link: LinkedMoney) {
        viewModelScope.launch { actions.execute(RemoveLinkAction.NAME, LinkPair(link.back.id, link.spent.id), ActionContext.MANUAL) }
    }

    /** Every line, the advice log (AL-33), the learned words and the spending choices listed beside them. */
    fun forgetAll() {
        viewModelScope.launch {
            memory.clear()
            learned.clear()
            choices.clear()
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}
