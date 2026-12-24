package app.pennypulse.feature.settings

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.DialogHeader
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyConfirmDialog
import app.pennypulse.core.ui.components.PennyDialog
import app.pennypulse.core.ui.components.PickRow
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.sms.SmsLoggingState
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
    /** Adding and removing test entries from a file; null hides the rows. */
    val testData: SettingsTestData? = null,
)

/** The test-entry rows. The words are made by the app, which knows the file; this screen only lays them out. */
data class SettingsTestData(
    val onPick: () -> Unit,
    /** The "remove imported entries" row; null while there is nothing to remove. */
    val removeLabel: String? = null,
    val onRemove: () -> Unit = {},
    /** What a picked file would add, why it was refused, or what the last run did. */
    val message: String? = null,
    /** The button that does what [message] describes; null when there is nothing to confirm. */
    val confirmLabel: String? = null,
    val onConfirm: () -> Unit = {},
    val onCancel: () -> Unit = {},
)

/** Settings → Penny AI (step 5): how the chat looks, what Penny knows about you, and deleting the chats. */
@Composable
internal fun PennyAiSection(
    penny: PennyAi,
    onSheet: (String) -> Unit,
) {
    SettingsSection(stringResource(R.string.penny_ai)) {
        SettingsRow(stringResource(R.string.chat_background), backgroundLabel(penny.background)) { onSheet(SHEET_CHAT_BACKGROUND) }
        // The comp's Voice logging row; hidden when the gate says so (Phase 0 answer: Hidden = no row).
        val voice = penny.voice
        if (voice != null && voice.offer != VoiceModelOffer.HIDDEN) {
            SettingsRow(stringResource(R.string.voice_logging), voiceValue(voice), onClick = penny.onVoiceModel)
        }
        SmsRow(penny.sms, penny.onSms) { onSheet(SHEET_SMS) }
        SettingsSwitchRow(stringResource(R.string.question_log), penny.questionLog, penny.onQuestionLog)
        SettingsNavigationValue(
            stringResource(R.string.memory_title),
            if (penny.known == 0) stringResource(R.string.memory_none) else pluralStringResource(R.plurals.memory_count, penny.known, penny.known),
            penny.onMemory,
        )
        SettingsNavigation(stringResource(R.string.delete_chats), "trash") { onSheet(SHEET_DELETE_CHATS) }
        SettingsNote(stringResource(R.string.chat_history_note))
    }
}

/** A row whose label is too long for the fixed label column: the label, then what it holds under it. */
@Composable
private fun SettingsNavigationValue(label: String, value: String, onClick: () -> Unit) {
    RowDivider()
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s10),
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s3),
    ) {
        BasicText(label, style = PennyTheme.type.s125)
        BasicText(value, style = PennyTheme.type.s11.colored(PennyTheme.colors.muted))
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
        tools.testData?.let { TestDataRows(it) }
        SettingsNote(stringResource(R.string.dev_tools_note))
        tools.lastCrash?.let { CrashRow(it, tools.onCopyCrash, tools.onClearCrash) }
    }
}

@Composable
private fun TestDataRows(data: SettingsTestData) {
    SettingsNavigation(stringResource(R.string.dev_import_entries), "download", data.onPick)
    data.removeLabel?.let { SettingsNavigation(it, "trash", data.onRemove) }
    val message = data.message ?: return
    Column(
        Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s10),
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
    ) {
        BasicText(message, style = PennyTheme.type.s13)
        data.confirmLabel?.let { label ->
            Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
                PennyButton(label, data.onConfirm, Modifier.weight(1f), size = ButtonSize.Compact)
                PennyButton(
                    stringResource(R.string.dev_import_cancel),
                    data.onCancel,
                    Modifier.weight(1f),
                    style = ButtonStyle.Secondary,
                    size = ButtonSize.Compact,
                )
            }
        }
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

/** Hidden where the build or the plan has no bank messages; without a model or a plan it says what is missing. */
@Composable
private fun SmsRow(state: SmsLoggingState, onSwitch: (Boolean) -> Unit, onAskFirst: () -> Unit) {
    if (!state.offered) return
    val label = stringResource(R.string.sms_logging)
    if (!state.canRead && !state.enabled) {
        SettingsRow(label, stringResource(R.string.sms_needs_model))
    } else {
        SettingsSwitchRow(label, state.enabled) { on -> if (on) onAskFirst() else onSwitch(false) }
    }
}

/** What Google Play asks to be said before the permission: what is read, what is kept and what may leave the phone. */
@Composable
internal fun SmsConsentDialog(onDone: (Boolean) -> Unit) {
    val context = LocalContext.current
    val denied = stringResource(R.string.sms_denied)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        val allowed = granted.isNotEmpty() && granted.values.all { it }
        if (!allowed) Toast.makeText(context, denied, Toast.LENGTH_LONG).show()
        onDone(allowed)
    }
    PennyConfirmDialog(
        glyph = "bell",
        title = stringResource(R.string.sms_logging),
        summary = stringResource(R.string.sms_consent),
        no = stringResource(R.string.sms_not_now),
        yes = stringResource(R.string.sms_allow),
        onNo = { onDone(false) },
        onYes = { ask.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)) },
        danger = false,
    )
}

internal const val SHEET_SMS = "sms"
internal const val SHEET_CHAT_BACKGROUND = "chat_background"
internal const val SHEET_DELETE_CHATS = "delete_chats"
