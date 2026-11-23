package app.pennypulse.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyTopBar
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.theme.PennyTheme

/** Settings → Open-source licences (P14 answer n): a plain list of what voice runs on. */
@Composable
fun LicencesScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PennyTopBar(stringResource(R.string.licences), onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(PennyTheme.spacing.s14)) {
            PennyCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) {
                    licenceRows.forEachIndexed { i, id ->
                        if (i > 0) RowDivider()
                        BasicText(
                            stringResource(id),
                            style = PennyTheme.type.s125,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12),
                        )
                    }
                }
            }
        }
    }
}

private val licenceRows = listOf(R.string.licences_sherpa, R.string.licences_whisper, R.string.licences_silero)
