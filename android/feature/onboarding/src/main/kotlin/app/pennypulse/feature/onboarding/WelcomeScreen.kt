package app.pennypulse.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyLogo
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium

/**
 * First launch only (S-ON-1). Not in the comp: designed from PennyTheme tokens in the comp's visual language (S-ON-10).
 * "Restore" is a stub until Prompt 3; Google sign-in appears only on that path.
 */
@Composable
fun WelcomeScreen(onStartFresh: () -> Unit, onRestore: () -> Unit) {
    val c = PennyTheme.colors
    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = PennyTheme.spacing.s24),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        PennyLogo(size = 64.dp)
        BasicText(
            stringResource(R.string.welcome_title),
            style = PennyTheme.type.s26.medium().copy(letterSpacing = (-0.02).em),
            modifier = Modifier.padding(top = PennyTheme.spacing.s22),
        )
        BasicText(
            stringResource(R.string.welcome_body),
            style = PennyTheme.type.s135.colored(c.mutedDim).leading(1.5f).copy(textAlign = TextAlign.Center),
            modifier = Modifier.padding(top = PennyTheme.spacing.s12),
        )
        Spacer(Modifier.weight(1.2f))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            PennyButton(stringResource(R.string.welcome_start_fresh), onStartFresh, Modifier.fillMaxWidth())
            PennyButton(stringResource(R.string.welcome_restore), onRestore, Modifier.fillMaxWidth(), style = ButtonStyle.Secondary)
        }
        BasicText(
            stringResource(R.string.welcome_restore_note),
            style = PennyTheme.type.s115.colored(c.mutedDim).copy(textAlign = TextAlign.Center),
            modifier = Modifier.padding(top = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s20),
        )
        Spacer(Modifier.height(0.dp))
    }
}
