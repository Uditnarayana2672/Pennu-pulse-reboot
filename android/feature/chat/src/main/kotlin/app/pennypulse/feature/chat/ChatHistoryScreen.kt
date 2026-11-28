package app.pennypulse.feature.chat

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.pennypulse.core.ui.components.ChatHistoryList
import app.pennypulse.core.ui.components.ChatHistoryRowUi
import app.pennypulse.core.ui.components.DialogHeader
import app.pennypulse.core.ui.components.DialogInput
import app.pennypulse.core.ui.components.EmptyBox
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyConfirmDialog
import app.pennypulse.core.ui.components.PennyDialog
import app.pennypulse.core.ui.components.PennyTopBar
import app.pennypulse.core.ui.components.PickRow
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.chat.ChatRules
import app.pennypulse.domain.chat.ChatSession
import app.pennypulse.domain.format.DateLabels

data class ChatHistoryActions(
    val onOpen: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onOpenChat: (String) -> Unit = {},
    val onOptions: (String) -> Unit = {},
    /** Null renames the chat that is open (a tap on the header title). */
    val onAskRename: (String?) -> Unit = {},
    val onRename: (String) -> Unit = {},
    val onAskRemove: (String) -> Unit = {},
    val onRemove: () -> Unit = {},
    val onCloseDialog: () -> Unit = {},
)

/** A chat from before titles existed is named by its day. */
@Composable
private fun titleOf(chat: ChatSession, history: HistoryUi): String =
    chat.title ?: stringResource(R.string.chat_untitled, DateLabels.dayMonth(chat.startedAt.atZone(history.zone).toLocalDate()))

/** Chat history (LLD 22 §10.4): newest first with its title, day and the start of Penny's last answer. Layout design/p16b C. */
@Composable
internal fun ChatHistoryPage(history: HistoryUi, actions: ChatHistoryActions) {
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        PennyTopBar(stringResource(R.string.chat_history), onBack = actions.onClose)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(PennyTheme.spacing.s14)) {
            if (history.chats.isEmpty()) {
                EmptyBox(stringResource(R.string.chat_history_empty))
            } else {
                val rows = history.chats.map { chat ->
                    val day = chat.lastMessageAt.atZone(history.zone).toLocalDate()
                    val date = when (day) {
                        history.today -> stringResource(R.string.chat_today)
                        history.today.minusDays(1) -> stringResource(R.string.chat_yesterday)
                        else -> DateLabels.dayMonth(day)
                    }
                    ChatHistoryRowUi(chat.id, titleOf(chat, history), date, chat.preview)
                }
                ChatHistoryList(rows, stringResource(R.string.chat_history_options), actions.onOpenChat, actions.onOptions)
            }
        }
    }
}

/** A chat's options, rename and delete confirm (layouts design/p16b D and E). */
@Composable
internal fun ChatDialogs(history: HistoryUi, actions: ChatHistoryActions) {
    history.options?.let { chat ->
        val title = titleOf(chat, history)
        PennyDialog(title, actions.onCloseDialog) {
            DialogHeader(title, actions.onCloseDialog)
            Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
                PickRow(stringResource(R.string.chat_rename), selected = false, onClick = { actions.onAskRename(chat.id) }) {}
                PickRow(stringResource(R.string.chat_remove), selected = false, onClick = { actions.onAskRemove(chat.id) }) {}
            }
        }
    }
    history.renaming?.let { chat ->
        val title = stringResource(R.string.chat_rename_title)
        var text by remember(chat.id) { mutableStateOf(chat.title.orEmpty()) }
        PennyDialog(title, actions.onCloseDialog) {
            DialogHeader(title, actions.onCloseDialog)
            DialogInput(text, { text = it.take(ChatRules.TITLE_MAX) }, contentDescription = title)
            PennyButton(
                stringResource(R.string.chat_rename_save),
                { actions.onRename(text) },
                Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s12),
                enabled = text.isNotBlank(),
            )
        }
    }
    history.removing?.let { chat ->
        PennyConfirmDialog(
            glyph = "trash",
            title = stringResource(R.string.chat_remove_title),
            summary = titleOf(chat, history),
            no = stringResource(R.string.chat_remove_keep),
            yes = stringResource(R.string.chat_remove),
            onNo = actions.onCloseDialog,
            onYes = actions.onRemove,
        )
    }
}
