package app.pennypulse.feature.speak

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.ReviewFormActions
import app.pennypulse.core.ui.components.ToastAction
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.review.Proposal

/**
 * Hosts the voice result form over whatever page is showing (layer 5, LLD 17 §1) and its toasts: "Saved 3 · ₹1,500" with Undo for
 * five seconds (LLD 07 §4), and "Filled from your voice" when a single entry opens the logger instead ([onOpenLogger], PP-D66).
 */
@Composable
fun ReviewHost(
    viewModel: ReviewViewModel,
    onOpenLogger: (Proposal.Log) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val res = LocalContext.current.resources
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { e ->
            when (e) {
                is ReviewEffect.OpenLogger -> {
                    onOpenLogger(e.entry)
                    toast.show(res.getString(R.string.review_filled_title), res.getString(R.string.review_filled_sub))
                }
                is ReviewEffect.Saved -> toast.show(
                    res.getString(R.string.review_saved_title, e.batch.count, MoneyFormatter.format(e.batch.total)),
                    res.getString(R.string.review_saved_sub),
                    pulse = true,
                    action = ToastAction(res.getString(R.string.review_undo)) {
                        viewModel.undo(e.batch.batchId)
                        toast.show(res.getString(R.string.review_undone))
                    },
                )
            }
        }
    }
    VoiceResultOverlay(
        state,
        ReviewActions(
            form = ReviewFormActions(
                onAmount = viewModel::setAmount,
                onCategory = viewModel::openCategory,
                onAccount = viewModel::openAccount,
                onNote = viewModel::setNote,
                onTime = viewModel::setTime,
                onRemove = viewModel::remove,
                onDiscard = viewModel::discard,
                onSave = viewModel::save,
            ),
            onClose = viewModel::discard,
            onClosePicker = viewModel::closePicker,
            onPickCategory = viewModel::pickCategory,
            onPickAccount = viewModel::pickAccount,
        ),
    )
}
