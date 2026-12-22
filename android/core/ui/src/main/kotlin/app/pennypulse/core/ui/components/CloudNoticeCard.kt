package app.pennypulse.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.heading
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium

/**
 * Gate 6 (LLD 21 §7.3, PP-D60): the one-time card before anything typed first leaves this phone, in the chat or from Home's note box.
 * What is sent, what stays, and the question-log switch (on by default). Not now sends nothing.
 */
@Composable
fun CloudNoticeCard(
    questionLog: Boolean,
    onQuestionLog: (Boolean) -> Unit,
    onDecline: () -> Unit,
    onAccept: () -> Unit,
) {
    PennyCard(Modifier.fillMaxWidth()) { CloudNotice(questionLog, onQuestionLog, onDecline, onAccept, Modifier.padding(PennyTheme.spacing.s14)) }
}

/** The notice's content alone, for a place that is already a card. */
@Composable
fun CloudNotice(
    questionLog: Boolean,
    onQuestionLog: (Boolean) -> Unit,
    onDecline: () -> Unit,
    onAccept: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = PennyTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
        BasicText(stringResource(R.string.ui_cloud_notice_title), style = PennyTheme.type.s16.medium().heading(PennyTheme.type.headingFamily))
        NoticeLine(stringResource(R.string.ui_cloud_notice_sent_label), stringResource(R.string.ui_cloud_notice_sent))
        NoticeLine(stringResource(R.string.ui_cloud_notice_kept_label), stringResource(R.string.ui_cloud_notice_kept))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(stringResource(R.string.ui_cloud_notice_log), style = PennyTheme.type.s125.colored(c.ink))
                BasicText(
                    stringResource(R.string.ui_cloud_notice_log_detail),
                    style = PennyTheme.type.s11.colored(c.muted).leading(1.45f),
                    modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                )
            }
            PennySwitch(questionLog, onQuestionLog, contentDescription = stringResource(R.string.ui_cloud_notice_log))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            PennyButton(
                stringResource(R.string.ui_cloud_notice_not_now),
                onDecline,
                Modifier.weight(1f),
                style = ButtonStyle.Quiet,
                size = ButtonSize.Compact,
            )
            PennyButton(stringResource(R.string.ui_cloud_notice_continue), onAccept, Modifier.weight(1f), size = ButtonSize.Compact)
        }
    }
}

@Composable
private fun NoticeLine(
    label: String,
    text: String,
) {
    Column {
        BasicText(label, style = PennyTheme.type.s105.medium().colored(PennyTheme.colors.muted))
        BasicText(text, style = PennyTheme.type.s125.colored(PennyTheme.colors.ink).leading(1.45f), modifier = Modifier.padding(top = PennyTheme.spacing.s2))
    }
}
