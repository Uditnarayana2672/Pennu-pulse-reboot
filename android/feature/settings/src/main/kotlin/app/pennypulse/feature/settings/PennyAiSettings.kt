package app.pennypulse.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.DialogHeader
import app.pennypulse.core.ui.components.EmptyBox
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyConfirmDialog
import app.pennypulse.core.ui.components.PennyDialog
import app.pennypulse.core.ui.components.PickRow
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.voice.VoiceInstallState
import app.pennypulse.domain.voice.VoiceModelOffer
import app.pennypulse.domain.voice.VoiceModelView

/**
 * The internal-testing rows (debug and internal builds only): stand-ins for voice and live answers until steps 7 and 8 (PP-D73),
 * and the last crash's stack trace so a tester without adb can copy it.
 */
data class SettingsDevTools(
    val onTryReview: () -> Unit,
    val onTryChat: () -> Unit,
    val onTrySpeak: () -> Unit = {},
    val lastCrash: String? = null,
    val onCopyCrash: () -> Unit = {},
    val onClearCrash: () -> Unit = {},
    /** P13 part I4: the local model's state in words ("Ready · rules-0.1 · 20/20 amounts · median 3 ms"); null hides the rows. */
    val localModel: String? = null,
    val onLoadModel: () -> Unit = {},
    val onRemoveModel: (() -> Unit)? = null,
)

/** Settings → Penny AI (step 5): how the chat looks, what Penny has learned from your edits, and deleting the chats. */
@Composable
internal fun PennyAiSection(
    background: ChatBackground,
    learnedCount: Int,
    questionLog: Boolean,
    onQuestionLog: (Boolean) -> Unit,
    voice: VoiceModelView?,
    onVoiceModel: () -> Unit,
    onSheet: (String) -> Unit,
) {
    SettingsSection(stringResource(R.string.penny_ai)) {
        SettingsRow(stringResource(R.string.chat_background), backgroundLabel(background)) { onSheet(SHEET_CHAT_BACKGROUND) }
        // The comp's Voice logging row; hidden when the gate says so (Phase 0 answer: Hidden = no row).
        if (voice != null &&
            voice.offer != VoiceModelOffer.HIDDEN
        ) {
            SettingsRow(stringResource(R.string.voice_logging), voiceValue(voice), onClick = onVoiceModel)
        }
        SettingsSwitchRow(stringResource(R.string.question_log), questionLog, onQuestionLog)
        SettingsRow(
            stringResource(R.string.learned),
            if (learnedCount == 0) stringResource(R.string.learned_none) else pluralStringResource(R.plurals.learned_count, learnedCount, learnedCount),
        ) { onSheet(SHEET_LEARNED) }
        SettingsNavigation(stringResource(R.string.delete_chats), "trash") { onSheet(SHEET_DELETE_CHATS) }
        SettingsNote(stringResource(R.string.chat_history_note))
    }
}

private val INSTALLED = setOf(VoiceInstallState.READY, VoiceInstallState.MARGINAL, VoiceInstallState.UPDATING)

@Composable
private fun voiceValue(view: VoiceModelView): String =
    stringResource(
        when {
            view.install in INSTALLED -> R.string.voice_value_ready
            view.running || view.install == VoiceInstallState.PAUSED -> R.string.voice_value_busy
            view.offer == VoiceModelOffer.UNSUPPORTED -> R.string.voice_value_unsupported
            else -> R.string.voice_value_download
        },
    )

@Composable
internal fun DevToolsSection(tools: SettingsDevTools) {
    SettingsSection(stringResource(R.string.dev_tools)) {
        SettingsNavigation(stringResource(R.string.dev_try_review), "sparkles", tools.onTryReview)
        SettingsNavigation(stringResource(R.string.dev_try_chat), "sparkles", tools.onTryChat)
        SettingsNavigation(stringResource(R.string.dev_try_speak), "sparkles", tools.onTrySpeak)
        tools.localModel?.let { status ->
            SettingsRow(stringResource(R.string.dev_local_model), status)
            SettingsNavigation(stringResource(R.string.dev_load_model), "download", tools.onLoadModel)
            tools.onRemoveModel?.let { SettingsNavigation(stringResource(R.string.dev_remove_model), "trash", it) }
        }
        SettingsNote(stringResource(R.string.dev_tools_note))
        tools.lastCrash?.let { CrashRow(it, tools.onCopyCrash, tools.onClearCrash) }
    }
}

/** The first lines of the last crash, and buttons to copy the whole trace or clear it. */
@Composable
private fun CrashRow(
    trace: String,
    onCopy: () -> Unit,
    onClear: () -> Unit,
) {
    val c = PennyTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s10),
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
    ) {
        BasicText(stringResource(R.string.dev_last_crash), style = PennyTheme.type.s13)
        BasicText(trace.lineSequence().take(CRASH_PREVIEW_LINES).joinToString("\n"), style = PennyTheme.type.s105.colored(c.muted))
        Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            PennyButton(stringResource(R.string.dev_copy_crash), onCopy, Modifier.weight(1f), style = ButtonStyle.Secondary, size = ButtonSize.Compact)
            PennyButton(stringResource(R.string.dev_clear_crash), onClear, Modifier.weight(1f), style = ButtonStyle.Secondary, size = ButtonSize.Compact)
        }
    }
}

private const val CRASH_PREVIEW_LINES = 4

@Composable
private fun backgroundLabel(background: ChatBackground): String =
    stringResource(if (background == ChatBackground.TRANSLUCENT) R.string.chat_background_see_through else R.string.chat_background_solid)

/** See-through (default): the chat sits over the page you were on, blurred. Solid: the theme's own background. */
@Composable
internal fun ChatBackgroundDialog(
    current: ChatBackground,
    onDismiss: () -> Unit,
    onPick: (ChatBackground) -> Unit,
) {
    val title = stringResource(R.string.chat_background)
    PennyDialog(title, onDismiss) {
        DialogHeader(title, onDismiss, subtitle = stringResource(R.string.chat_background_sub))
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
            ChatBackground.entries.forEach { bg ->
                PickRow(backgroundLabel(bg), selected = bg == current, onClick = { onPick(bg) }) {}
            }
        }
    }
}

/** Every learned word and where it points, each removable, and "Forget all" (LLD 07 §5). */
@Composable
internal fun LearnedDialog(
    rows: List<LearnedRow>,
    onForget: (String) -> Unit,
    onForgetAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PennyTheme.colors
    val title = stringResource(R.string.learned)
    PennyDialog(title, onDismiss) {
        DialogHeader(title, onDismiss, subtitle = stringResource(R.string.learned_sub))
        if (rows.isEmpty()) {
            EmptyBox(stringResource(R.string.learned_empty))
            return@PennyDialog
        }
        Column {
            rows.forEachIndexed { i, row ->
                if (i > 0) RowDivider()
                Row(Modifier.fillMaxWidth().padding(vertical = PennyTheme.spacing.s6), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BasicText(row.word, style = PennyTheme.type.s13)
                        BasicText(stringResource(R.string.learned_target, row.target), style = PennyTheme.type.s11.colored(c.muted))
                    }
                    val forget = stringResource(R.string.learned_forget, row.word)
                    Box(
                        Modifier.size(48.dp).clickable(role = Role.Button) { onForget(row.id) }.semantics { contentDescription = forget },
                        contentAlignment = Alignment.Center,
                    ) { TablerIcon("x", size = 15.dp, tint = c.muted) }
                }
            }
        }
        PennyButton(
            stringResource(R.string.learned_forget_all),
            onForgetAll,
            Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s12),
            style = ButtonStyle.Secondary,
            size = ButtonSize.Compact,
        )
    }
}

@Composable
internal fun DeleteChatsDialog(
    onNo: () -> Unit,
    onYes: () -> Unit,
) {
    PennyConfirmDialog(
        glyph = "trash",
        title = stringResource(R.string.delete_chats_title),
        summary = stringResource(R.string.delete_chats_summary),
        no = stringResource(R.string.delete_chats_no),
        yes = stringResource(R.string.delete_chats_yes),
        onNo = onNo,
        onYes = onYes,
    )
}

internal const val SHEET_CHAT_BACKGROUND = "chat_background"
internal const val SHEET_LEARNED = "learned"
internal const val SHEET_DELETE_CHATS = "delete_chats"
