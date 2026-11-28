package app.pennypulse.feature.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyConfirmDialog
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium

data class ChatMemoryActions(
    val onSee: () -> Unit = {},
    val onKeepGoal: () -> Unit = {},
    val onDropGoal: () -> Unit = {},
    val onForgetAll: () -> Unit = {},
    val onKeepAll: () -> Unit = {},
)

/** "Penny remembered 2 things · See", and the goal asked once. */
@Composable
internal fun Notice(item: ChatItem, actions: ChatMemoryActions) {
    when (item) {
        is ChatItem.Remembered -> RememberedLine(item.count, actions.onSee)
        is ChatItem.Goal -> GoalCard(item.goal, actions)
        else -> Unit
    }
}

@Composable
private fun RememberedLine(count: Int, onSee: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            pluralStringResource(R.plurals.chat_remembered, count, count),
            style = PennyTheme.type.s11.colored(PennyTheme.colors.mutedDim),
        )
        Box(
            Modifier.heightIn(min = PennyTheme.spacing.s20).clickable(role = Role.Button, onClick = onSee)
                .padding(horizontal = PennyTheme.spacing.s8, vertical = PennyTheme.spacing.s12),
        ) {
            BasicText(stringResource(R.string.chat_remembered_see), style = PennyTheme.type.s11.medium().colored(PennyTheme.colors.accent))
        }
    }
}

@Composable
private fun GoalCard(goal: GoalAsk, actions: ChatMemoryActions) {
    PennyCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(PennyTheme.spacing.s13), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
            BasicText(stringResource(R.string.chat_goal_ask, goal.text), style = PennyTheme.type.s135.leading(1.5f))
            Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
                PennyButton(
                    stringResource(R.string.chat_goal_no),
                    actions.onDropGoal,
                    Modifier.weight(1f),
                    style = ButtonStyle.Quiet,
                    size = ButtonSize.Compact,
                )
                PennyButton(stringResource(R.string.chat_goal_keep), actions.onKeepGoal, Modifier.weight(1f), size = ButtonSize.Compact)
            }
        }
    }
}

/** "Forget everything about me" waits for this yes (AL-33). */
@Composable
internal fun ForgetAllDialog(actions: ChatMemoryActions) {
    PennyConfirmDialog(
        glyph = "trash",
        title = stringResource(R.string.chat_forget_title),
        summary = stringResource(R.string.chat_forget_summary),
        no = stringResource(R.string.chat_forget_no),
        yes = stringResource(R.string.chat_forget_yes),
        onNo = actions.onKeepAll,
        onYes = actions.onForgetAll,
    )
}
