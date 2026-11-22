package app.pennypulse.feature.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.auth.SignInResult
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.ToastAction
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.money.MoneyFormatter

/** Hosts Ask Penny over the page it was opened from (layer 5), with the save toast and its Undo. [onClose] hides it. */
@Composable
fun ChatHost(
    viewModel: ChatViewModel,
    onClose: () -> Unit,
    onSeePlans: () -> Unit = {},
    onOpenScreen: (screenId: String, periodId: String?, categoryId: String?) -> Unit = { _, _, _ -> },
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
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { e ->
            when (e) {
                is ChatEffect.Saved -> toast.show(
                    res.getString(R.string.chat_saved_toast, e.batch.count, MoneyFormatter.format(e.batch.total)),
                    pulse = true,
                    action = ToastAction(res.getString(R.string.chat_undo)) {
                        viewModel.undo(e.batch.batchId)
                        toast.show(res.getString(R.string.chat_undone))
                    },
                )
                is ChatEffect.SettingApplied -> toast.show(
                    e.text,
                    action = ToastAction(e.undoLabel) {
                        viewModel.undoSetting(e.undoId)
                        toast.show(res.getString(R.string.chat_setting_undone))
                    },
                )
                is ChatEffect.OpenScreen -> onOpenScreen(e.screenId, e.periodId, e.categoryId)
            }
        }
    }
    ChatOverlay(
        state,
        ChatActions(
            onClose = onClose,
            onInput = viewModel::setInput,
            onSend = viewModel::send,
            onNewChat = viewModel::newChat,
            onToggleTrace = viewModel::toggleTrace,
            onAmount = viewModel::setAmount,
            onNote = viewModel::setNote,
            onCategory = viewModel::openCategory,
            onAccount = viewModel::openAccount,
            onRemove = viewModel::remove,
            onDiscard = viewModel::discard,
            onSave = viewModel::save,
            onPick = viewModel::pick,
            onClosePicker = viewModel::closePicker,
            onSeePlans = onSeePlans,
        ),
    )
}

/** Whether the page under the chat should be blurred: only when the chat is see-through. */
@Composable
fun chatSeeThrough(viewModel: ChatViewModel): Boolean =
    viewModel.state.collectAsStateWithLifecycle().value.background == ChatBackground.TRANSLUCENT

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
