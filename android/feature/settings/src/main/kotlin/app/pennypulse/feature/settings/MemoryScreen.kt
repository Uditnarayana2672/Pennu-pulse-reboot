package app.pennypulse.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.EmptyBox
import app.pennypulse.core.ui.components.FieldLabel
import app.pennypulse.core.ui.components.MemoryGroup
import app.pennypulse.core.ui.components.MemoryRowUi
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyConfirmDialog
import app.pennypulse.core.ui.components.PennyTopBar
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.LinkedMoney
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.money.MoneyFormatter
import java.time.LocalDate

@Composable
fun MemoryRoute(onBack: () -> Unit, viewModel: MemoryViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    MemoryScreen(state, onBack, viewModel::forget, viewModel::forgetWord, viewModel::forgetAll, viewModel::forgetChoice, viewModel::removeLink)
}

/**
 * "Things Penny knows about you" (LLD 22 §11.1, layout design/p16b G): everything remembered, by group, each line removable, and
 * "Forget all". Words learned from edits are listed here too; the old "Things Penny has learned" dialog is gone.
 */
@Composable
fun MemoryScreen(
    state: MemoryUiState,
    onBack: () -> Unit,
    onForget: (String) -> Unit,
    onForgetWord: (String) -> Unit,
    onForgetAll: () -> Unit,
    onForgetChoice: (ChoiceLine) -> Unit = {},
    onRemoveLink: (LinkedMoney) -> Unit = {},
    startConfirming: Boolean = false,
) {
    var confirming by rememberSaveable { mutableStateOf(startConfirming) }
    Column(Modifier.fillMaxSize().background(PennyTheme.colors.bg)) {
        PennyTopBar(stringResource(R.string.memory_title), onBack = onBack)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(PennyTheme.spacing.s14),
            verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
        ) {
            if (state.empty) {
                if (state.loaded) EmptyBox(stringResource(R.string.memory_empty))
            } else {
                Group(R.string.memory_people, state.people, onForget)
                Group(R.string.memory_meanings, state.meanings, onForget)
                Group(R.string.memory_habits, state.habits, onForget)
                Group(R.string.memory_goals, state.goals, onForget, kept = true)
                if (state.words.isNotEmpty()) {
                    FieldLabel(stringResource(R.string.memory_words), Modifier.padding(top = PennyTheme.spacing.s10))
                    MemoryGroup(
                        state.words.map {
                            MemoryRowUi(it.id, it.word, stringResource(R.string.learned_target, it.target), stringResource(R.string.learned_forget, it.word))
                        },
                        onForgetWord,
                    )
                }
                SpendSections(state.spending, onForgetChoice)
                CameBack(state.cameBack, onRemoveLink)
                if (state.forgettable > 0) {
                    PennyButton(
                        stringResource(R.string.learned_forget_all),
                        { confirming = true },
                        Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s12),
                        style = ButtonStyle.Secondary,
                        size = ButtonSize.Compact,
                    )
                }
            }
        }
    }
    if (confirming) {
        PennyConfirmDialog(
            glyph = "trash",
            title = stringResource(R.string.memory_forget_title),
            summary = stringResource(R.string.memory_forget_summary),
            no = stringResource(R.string.memory_forget_no),
            yes = stringResource(R.string.memory_forget_yes),
            onNo = { confirming = false },
            onYes = {
                confirming = false
                onForgetAll()
            },
        )
    }
}

@Composable
private fun Group(title: Int, lines: List<KnownLine>, onForget: (String) -> Unit, kept: Boolean = false) {
    if (lines.isEmpty()) return
    FieldLabel(stringResource(title), Modifier.padding(top = PennyTheme.spacing.s10))
    val source = if (kept) R.string.memory_kept else R.string.memory_said
    MemoryGroup(
        lines.map { MemoryRowUi(it.id, it.text, stringResource(source, day(it.on)), stringResource(R.string.learned_forget, it.text)) },
        onForget,
    )
}

/** "What you keep or can cut", "Names for your habits" and, only when something is hidden, "Hidden". */
@Composable
private fun SpendSections(lines: SpendChoiceLines, onForget: (ChoiceLine) -> Unit) {
    SpendGroup(R.string.memory_choices, lines.choices, onForget) { line ->
        val value = stringResource(if (line.keeps) R.string.memory_choice_keep else R.string.memory_choice_flexible)
        val detail = if (line.onePeriod) stringResource(R.string.memory_choice_one_period, value) else value
        title(line.subject) to detail
    }
    SpendGroup(R.string.memory_names, lines.names, onForget) { line -> line.label to title(line.subject) }
    SpendGroup(R.string.memory_hidden, lines.hidden, onForget) { line -> title(line.subject) to stringResource(R.string.memory_hidden_detail) }
}

@Composable
private fun <T : ChoiceLine> SpendGroup(heading: Int, lines: List<T>, onForget: (ChoiceLine) -> Unit, text: @Composable (T) -> Pair<String, String>) {
    if (lines.isEmpty()) return
    FieldLabel(stringResource(heading), Modifier.padding(top = PennyTheme.spacing.s10))
    val rows = lines.map { line ->
        val (title, detail) = text(line)
        val forget = if (line is ChoiceLine.Hidden) R.string.memory_show_again else R.string.learned_forget
        MemoryRowUi(line.id, title, detail, stringResource(forget, title))
    }
    MemoryGroup(rows, { id -> lines.firstOrNull { it.id == id }?.let(onForget) })
}

@Composable
private fun title(subject: ChoiceSubject): String {
    val category = subject.category ?: stringResource(R.string.memory_gone_category)
    return when (subject) {
        is ChoiceSubject.Category -> category
        is ChoiceSubject.Habit -> {
            val name = subject.name
            val part = subject.daypart
            when {
                name != null -> stringResource(R.string.memory_habit_named, category, name)
                part != null -> stringResource(R.string.memory_habit_part, category, stringResource(daypartName(part)))
                else -> stringResource(R.string.memory_habit_similar, category)
            }
        }
        is ChoiceSubject.OneOff -> stringResource(R.string.memory_one_off, category, day(subject.on))
        is ChoiceSubject.Trend -> stringResource(R.string.memory_trend, category)
    }
}

private fun daypartName(part: Daypart): Int = when (part) {
    Daypart.MORNING -> R.string.memory_morning
    Daypart.LUNCH -> R.string.memory_lunch
    Daypart.AFTERNOON -> R.string.memory_afternoon
    Daypart.EVENING -> R.string.memory_evening
    Daypart.DINNER -> R.string.memory_dinner
    Daypart.NIGHT -> R.string.memory_night
}

/** "Money that came back", only when there is some (part H answer 4). Removing a line changes no entry. */
@Composable
private fun CameBack(links: List<LinkedMoney>, onRemove: (LinkedMoney) -> Unit) {
    if (links.isEmpty()) return
    FieldLabel(stringResource(R.string.memory_came_back), Modifier.padding(top = PennyTheme.spacing.s10))
    val rows = links.map { link ->
        val title = stringResource(R.string.memory_came_back_title, MoneyFormatter.format(link.amount), day(link.back.date))
        val detail = stringResource(
            R.string.memory_came_back_detail,
            MoneyFormatter.format(link.spent.amount),
            link.spent.categoryName ?: stringResource(R.string.memory_gone_category),
            day(link.spent.date),
        )
        MemoryRowUi(link.back.id + link.spent.id, title, detail, stringResource(R.string.memory_came_back_remove, title))
    }
    MemoryGroup(rows, { id -> links.firstOrNull { it.back.id + it.spent.id == id }?.let(onRemove) })
}

private fun day(date: LocalDate) = DateLabels.dayMonth(date)
