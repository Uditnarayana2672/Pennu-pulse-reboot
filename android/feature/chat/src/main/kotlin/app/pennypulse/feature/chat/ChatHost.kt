package app.pennypulse.feature.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.auth.SignInResult
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.PennyConfirmDialog
import app.pennypulse.core.ui.components.ToastAction
import app.pennypulse.core.ui.components.rememberMicPermission
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.voice.SpeechUi

/** Hosts Ask Penny over the page it was opened from (layer 5), with the save toast and its Undo. [onClose] hides it. */
@Composable
fun ChatHost(
    viewModel: ChatViewModel,
    onClose: () -> Unit,
    onSeePlans: () -> Unit = {},
    onOpenScreen: (screenId: String, periodId: String?, categoryId: String?, entryIds: List<String>) -> Unit = { _, _, _, _ -> },
    onVoiceModel: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val res = LocalContext.current.resources
    val context = LocalContext.current
    // A cloud question needs sign-in (moment 2 of PP-D30): Google's sheet opens at once, then the question is asked again.
    LaunchedEffect(state.signInRequested) {
        if (state.signInRequested) {
            val activity = context.findActivity()
            viewModel.signInDone(if (activity != null) viewModel.authSession.signIn(activity) else SignInResult.NoGoogleAccount)
        }
    }
    LaunchedEffect(viewModel) { viewModel.refreshMic() }
    // The microphone is asked the first time the mic is used, never at app start (S8-C10).
    val askMic = rememberMicPermission(viewModel::voicePermission)
    LaunchedEffect(state.voice is SpeechUi.NeedsPermission) { if (state.voice is SpeechUi.NeedsPermission) askMic() }
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { e ->
            when (e) {
                is ChatEffect.Saved -> toast.show(
                    // With no new entry there is no money to total.
                    if (e.batch.total == Money.ZERO) {
                        res.getString(R.string.chat_saved_toast_changes, e.batch.count)
                    } else {
                        res.getString(R.string.chat_saved_toast, e.batch.count, MoneyFormatter.format(e.batch.total))
                    },
                    pulse = true,
                    // Only logged entries can be taken back; an edit or a setup row would stay while the toast said it was undone.
                    action = if (e.batch.undoable) {
                        ToastAction(res.getString(R.string.chat_undo)) {
                            viewModel.undo(e.batch.batchId)
                            toast.show(res.getString(R.string.chat_undone))
                        }
                    } else {
                        null
                    },
                )
                ChatEffect.Deleted -> toast.show(res.getString(R.string.chat_deleted))
                is ChatEffect.SettingApplied -> toast.show(
                    e.text,
                    action = ToastAction(e.undoLabel) { viewModel.undoSetting(e.undoId) },
                )
                is ChatEffect.OpenScreen -> onOpenScreen(e.screenId, e.periodId, e.categoryId, e.entryIds)
                ChatEffect.OpenVoiceModel -> {
                    toast.show(res.getString(R.string.chat_voice_download))
                    onVoiceModel()
                }
                ChatEffect.SettingUndone -> toast.show(res.getString(R.string.chat_setting_undone))
            }
        }
    }
    // Gate 5 (LLD 21 §7.3): one sheet that says why, before Google's own.
    if (state.signInAsk) {
        PennyConfirmDialog(
            glyph = "brand-google",
            title = stringResource(R.string.chat_signin_title),
            summary = stringResource(R.string.chat_signin_body),
            no = stringResource(R.string.chat_signin_no),
            yes = stringResource(R.string.chat_signin_yes),
            onNo = viewModel::notNowSignIn,
            onYes = viewModel::continueSignIn,
            danger = false,
        )
    }
    state.deleteAsk?.let { ask ->
        PennyConfirmDialog(
            glyph = "trash",
            title = stringResource(R.string.chat_delete_title),
            summary = listOfNotNull(ask.title, MoneyFormatter.formatExact(ask.amount), DateLabels.weekdayDayMonth(ask.date)).joinToString(" · "),
            no = stringResource(R.string.chat_delete_no),
            yes = stringResource(R.string.chat_delete_yes),
            onNo = viewModel::keepEntry,
            onYes = viewModel::confirmDelete,
        )
    }
    ChatOverlay(
        state,
        ChatActions(
            onClose = {
                viewModel.leaveChat()
                onClose()
            },
            onInput = viewModel::setInput,
            onSend = viewModel::send,
            onNewChat = viewModel::newChat,
            memory = memoryActions(viewModel),
            history = historyActions(viewModel),
            onToggleTrace = viewModel::toggleTrace,
            onAmount = viewModel::setAmount,
            onNote = viewModel::setNote,
            onTime = viewModel::setTime,
            onCategory = viewModel::openCategory,
            onAccount = viewModel::openAccount,
            onRemove = viewModel::remove,
            onDiscard = viewModel::discard,
            onSave = viewModel::save,
            onPick = viewModel::pick,
            onClosePicker = viewModel::closePicker,
            onSeePlans = onSeePlans,
            onToggleStep = viewModel::toggleStep,
            onChip = viewModel::tapChip,
            onSuggest = viewModel::suggest,
            onAfford = viewModel::checkAfford,
            onFeedback = viewModel::feedback,
            onNoticeLog = viewModel::setNoticeQuestionLog,
            onNoticeAccept = viewModel::acceptNotice,
            onNoticeDecline = viewModel::declineNotice,
            onMicStart = viewModel::startVoice,
            onMicLock = viewModel::lockVoice,
            onMicFinish = viewModel::finishVoice,
            onMicCancel = viewModel::cancelVoice,
            onVoiceTryAgain = viewModel::voiceTryAgain,
            onVoiceSend = viewModel::sendSpoken,
        ),
    )
}

private fun memoryActions(viewModel: ChatViewModel) = ChatMemoryActions(
    onSee = viewModel::seeMemory,
    onKeepGoal = viewModel.memories::keepGoal,
    onDropGoal = viewModel.memories::dropGoal,
    onForgetAll = viewModel.memories::forgetEverything,
    onKeepAll = viewModel.memories::keepEverything,
)

private fun historyActions(viewModel: ChatViewModel) = ChatHistoryActions(
    onOpen = viewModel.history::open,
    onClose = viewModel.history::close,
    onOpenChat = viewModel.history::openChat,
    onOptions = viewModel.history::options,
    onAskRename = viewModel.history::askRename,
    onRename = viewModel.history::rename,
    onAskRemove = viewModel.history::askRemove,
    onRemove = viewModel.history::remove,
    onCloseDialog = viewModel.history::closeDialog,
)

/** Whether the page under the chat should be blurred: only when the chat is see-through. */
@Composable
fun chatSeeThrough(viewModel: ChatViewModel): Boolean =
    viewModel.state.collectAsStateWithLifecycle().value.background == ChatBackground.TRANSLUCENT

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
