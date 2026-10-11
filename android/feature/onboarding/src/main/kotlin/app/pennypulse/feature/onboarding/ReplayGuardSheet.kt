package app.pennypulse.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennySheet
import app.pennypulse.core.ui.components.SheetHeader
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.domain.onboarding.ReplayDecision
import app.pennypulse.domain.onboarding.ReplayGuard
import app.pennypulse.domain.repo.OnboardingRepository
import kotlinx.coroutines.launch

/** "n transactions · n categories · n periods · n limits", the same line the delete-everything sheet shows. */
fun DataCounts.summary(): String = "$transactions transactions · $categories categories · $periods periods · $limits limits"

/** S-ON-9: Replay onboarding must not silently create a second budget. */
@Composable
fun ReplayGuardSheet(counts: DataCounts, onDeleteAll: () -> Unit, onCancel: () -> Unit) {
    PennySheet(onDismiss = onCancel) {
        SheetHeader("alert-triangle", stringResource(R.string.replay_title), counts.summary())
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12)) {
            BasicText(
                stringResource(R.string.replay_body, counts.summary()),
                style = PennyTheme.type.s125.colored(PennyTheme.colors.muted).leading(1.45f),
            )
            PennyButton(stringResource(R.string.replay_delete_all), onDeleteAll, Modifier.fillMaxWidth())
            PennyButton(stringResource(R.string.replay_cancel), onCancel, Modifier.fillMaxWidth(), style = ButtonStyle.Secondary)
            Column(Modifier.padding(bottom = PennyTheme.spacing.s16)) {}
        }
    }
}

/**
 * Entry point for Settings' "Replay onboarding" (wired in Prompt 3). Decides first run / replay / blocked from real
 * data, shows the guard when data exists, and only continues to onboarding when it is safe.
 */
@Composable
fun ReplayOnboardingGate(repository: OnboardingRepository, onProceed: () -> Unit, onCancel: () -> Unit) {
    var blocked by remember { mutableStateOf<DataCounts?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        when (val d = ReplayGuard.decide(repository.profileExists(), repository.counts())) {
            is ReplayDecision.Blocked -> blocked = d.counts
            else -> onProceed()
        }
    }
    blocked?.let { counts ->
        ReplayGuardSheet(
            counts = counts,
            onDeleteAll = {
                scope.launch {
                    repository.deleteAllData()
                    blocked = null
                    onProceed()
                }
            },
            onCancel = onCancel,
        )
    }
}
