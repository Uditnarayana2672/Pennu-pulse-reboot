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
import app.pennypulse.domain.format.DateLabels
import java.time.LocalDate

@Composable
fun MemoryRoute(onBack: () -> Unit, viewModel: MemoryViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    MemoryScreen(state, onBack, viewModel::forget, viewModel::forgetWord, viewModel::forgetAll)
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

private fun day(date: LocalDate) = DateLabels.dayMonth(date)
