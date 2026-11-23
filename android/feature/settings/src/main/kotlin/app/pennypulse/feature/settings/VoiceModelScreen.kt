package app.pennypulse.feature.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.EmptyBox
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyConfirmDialog
import app.pennypulse.core.ui.components.PennyTopBar
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.components.ThinProgress
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.heading
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.domain.voice.SpeechEngine
import app.pennypulse.domain.voice.VoiceInstallState
import app.pennypulse.domain.voice.VoiceModelOffer
import app.pennypulse.domain.voice.VoiceModelView
import java.util.Locale

/** What the Voice model screen can do. Plain lambdas so the screen can be drawn for screenshots with no model behind it. */
data class VoiceModelActions(
    val onBack: () -> Unit = {},
    val onDownload: () -> Unit = {},
    val onPause: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onRemove: () -> Unit = {},
    val onRestore: () -> Unit = {},
    val onPlans: () -> Unit = {},
)

@Composable
fun VoiceModelRoute(onBack: () -> Unit, onPlans: () -> Unit, viewModel: VoiceModelViewModel = hiltViewModel()) {
    val view by viewModel.view.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val context = LocalContext.current
    val notifications = rememberNotificationAsk()
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { m -> toast.show(m.text ?: context.getString(m.res ?: R.string.voice_restore_failed)) }
    }
    view?.let { v ->
        VoiceModelScreen(
            v,
            VoiceModelActions(
                onBack = onBack,
                onDownload = {
                    notifications()
                    viewModel.download()
                },
                onPause = viewModel::pause,
                onCancel = viewModel::cancel,
                onRemove = viewModel::remove,
                onRestore = { viewModel.restore(context) },
                onPlans = onPlans,
            ),
        )
    }
}

/** The comp's `s-slm` "Local model" screen, reworded for the voice model (Phase 0 answer i). Every value comes from [view]. */
@Composable
fun VoiceModelScreen(view: VoiceModelView, actions: VoiceModelActions) {
    var confirmRemove by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        PennyTopBar(stringResource(R.string.voice_model_title), actions.onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(PennyTheme.spacing.s14),
            verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
        ) {
            Hero(view, actions) { confirmRemove = true }
            Facts(view)
            WhatItDoes()
        }
    }
    if (confirmRemove) {
        PennyConfirmDialog(
            glyph = "trash",
            title = stringResource(R.string.voice_remove_title),
            summary = "",
            no = stringResource(R.string.voice_remove_keep),
            yes = stringResource(R.string.voice_remove_confirm),
            onNo = { confirmRemove = false },
            onYes = {
                confirmRemove = false
                actions.onRemove()
            },
        )
    }
}

@Composable
private fun Hero(view: VoiceModelView, actions: VoiceModelActions, onAskRemove: () -> Unit) {
    val c = PennyTheme.colors
    PennyCard(Modifier.fillMaxWidth(), radius = PennyTheme.radii.r16) {
        Column(Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s16, vertical = PennyTheme.spacing.s18)) {
            BasicText(stringResource(R.string.voice_overline), style = PennyTheme.type.label)
            BasicText(
                buildAnnotatedString {
                    append(stringResource(R.string.voice_hero_a))
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = c.hi)) { append(stringResource(R.string.voice_hero_b)) }
                },
                style = PennyTheme.type.s22.medium().heading(PennyTheme.type.headingFamily).leading(HERO_LEADING),
                modifier = Modifier.padding(top = PennyTheme.spacing.s8),
            )
            BasicText(
                stringResource(R.string.voice_hero_body),
                style = PennyTheme.type.s125.colored(c.muted).leading(BODY_LEADING),
                modifier = Modifier.padding(top = PennyTheme.spacing.s8, bottom = PennyTheme.spacing.s14),
            )
            StateBlock(view, actions, onAskRemove)
        }
    }
}

@Composable
private fun StateBlock(view: VoiceModelView, actions: VoiceModelActions, onAskRemove: () -> Unit) {
    val gap = Arrangement.spacedBy(PennyTheme.spacing.s8)
    Column(Modifier.fillMaxWidth(), verticalArrangement = gap) {
        when {
            view.install == VoiceInstallState.READY || view.install == VoiceInstallState.MARGINAL || view.install == VoiceInstallState.UPDATING ->
                Installed(view, onAskRemove)
            view.install == VoiceInstallState.DOWNLOADING -> Progress(
                view,
                stringResource(R.string.voice_progress, bytes(view.doneBytes), bytes(view.totalBytes)),
                actions,
                paused = false,
            )
            view.install == VoiceInstallState.VERIFYING || view.install == VoiceInstallState.SELF_TEST ->
                Progress(view, stringResource(R.string.voice_checking), actions, paused = null)
            view.install == VoiceInstallState.PAUSED -> Progress(
                view,
                stringResource(R.string.voice_paused, bytes(view.doneBytes), bytes(view.totalBytes)),
                actions,
                paused = true,
            )
            else -> Offer(view, actions)
        }
    }
}

@Composable
private fun Installed(view: VoiceModelView, onAskRemove: () -> Unit) {
    val c = PennyTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8), verticalAlignment = Alignment.CenterVertically) {
        TablerIcon("check", size = 16.dp, tint = c.ok)
        BasicText(stringResource(R.string.voice_installed, view.version.orEmpty()), style = PennyTheme.type.s125.colored(c.ink))
    }
    if (view.install == VoiceInstallState.MARGINAL) {
        BasicText(stringResource(R.string.voice_marginal), style = PennyTheme.type.s11.colored(c.muted))
    }
    PennyButton(stringResource(R.string.voice_remove), onAskRemove, Modifier.fillMaxWidth(), style = ButtonStyle.Quiet, size = ButtonSize.Compact)
}

/** [paused]: false = downloading (Pause), true = paused (Resume), null = checking (no buttons). */
@Composable
private fun Progress(view: VoiceModelView, label: String, actions: VoiceModelActions, paused: Boolean?) {
    val fraction = if (view.totalBytes > 0) view.doneBytes.toFloat() / view.totalBytes else 0f
    ThinProgress(if (paused == null) 1f else fraction)
    BasicText(label, style = PennyTheme.type.s11.colored(PennyTheme.colors.muted))
    if (paused != null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            PennyButton(
                stringResource(if (paused) R.string.voice_resume else R.string.voice_pause),
                if (paused) actions.onDownload else actions.onPause,
                Modifier.weight(1f),
                size = ButtonSize.Compact,
            )
            PennyButton(stringResource(R.string.voice_cancel), actions.onCancel, Modifier.weight(1f), style = ButtonStyle.Quiet, size = ButtonSize.Compact)
        }
    }
}

@Composable
private fun Offer(view: VoiceModelView, actions: VoiceModelActions) {
    val c = PennyTheme.colors
    when (view.offer) {
        VoiceModelOffer.DOWNLOAD -> {
            if (view.install == VoiceInstallState.FAILED) {
                BasicText(stringResource(R.string.voice_stopped), style = PennyTheme.type.s11.colored(c.bad))
            }
            val text = if (view.install == VoiceInstallState.FAILED) {
                stringResource(R.string.voice_try_again)
            } else {
                stringResource(R.string.voice_download, bytes(view.sizeBytes))
            }
            PennyButton(text, actions.onDownload, Modifier.fillMaxWidth())
        }
        VoiceModelOffer.NEEDS_SPACE -> EmptyBox(stringResource(R.string.voice_no_space, bytes(view.spaceShortBytes)))
        VoiceModelOffer.PURCHASE_PACK -> {
            PennyButton(stringResource(R.string.voice_get_pack), actions.onPlans, Modifier.fillMaxWidth())
            PennyButton(
                stringResource(R.string.voice_restore),
                actions.onRestore,
                Modifier.fillMaxWidth(),
                style = ButtonStyle.Quiet,
                size = ButtonSize.Compact,
            )
        }
        VoiceModelOffer.UNSUPPORTED, VoiceModelOffer.HIDDEN -> EmptyBox(stringResource(R.string.voice_unsupported))
    }
}

@Composable
private fun Facts(view: VoiceModelView) {
    val c = PennyTheme.colors
    PennyCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Fact(stringResource(R.string.voice_fact_size), bytes(view.sizeBytes), first = true)
            Fact(stringResource(R.string.voice_fact_needs), stringResource(R.string.voice_needs_value, ram(view.needsRamMb.toLong()), view.needsSdk))
            Fact(
                stringResource(R.string.voice_fact_phone),
                stringResource(if (view.fitsPhone) R.string.voice_phone_ok else R.string.voice_phone_no, ram(view.phoneRamMb)),
                color = if (view.fitsPhone) c.ink else c.bad,
            )
            Fact(stringResource(R.string.voice_fact_updates), stringResource(R.string.voice_updates_value))
            Fact(
                stringResource(R.string.voice_fact_engine),
                stringResource(
                    when (view.engine) {
                        SpeechEngine.WHISPER_LOCAL -> R.string.voice_engine_penny
                        SpeechEngine.ANDROID_ON_DEVICE -> R.string.voice_engine_android
                        null -> R.string.voice_engine_none
                    },
                ),
            )
        }
    }
}

@Composable
private fun Fact(label: String, value: String, first: Boolean = false, color: androidx.compose.ui.graphics.Color = PennyTheme.colors.ink) {
    if (!first) RowDivider()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(label, style = PennyTheme.type.s125.colored(PennyTheme.colors.muted), modifier = Modifier.weight(1f))
        BasicText(value, style = PennyTheme.type.s125.colored(color))
    }
}

@Composable
private fun WhatItDoes() {
    PennyCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(PennyTheme.spacing.s13), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            BasicText(stringResource(R.string.voice_what_title), style = PennyTheme.type.s13.medium().heading(PennyTheme.type.headingFamily))
            OkLine(stringResource(R.string.voice_what_1), true)
            OkLine(stringResource(R.string.voice_what_2), true)
            OkLine(stringResource(R.string.voice_what_3), false)
        }
    }
}

@Composable
private fun OkLine(text: String, yes: Boolean) {
    val c = PennyTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8), verticalAlignment = Alignment.Top) {
        TablerIcon(if (yes) "check" else "x", size = 14.dp, tint = if (yes) c.ok else c.mutedDim)
        BasicText(text, style = PennyTheme.type.s12.colored(if (yes) c.ink else c.muted))
    }
}

private const val HERO_LEADING = 1.25f
private const val BODY_LEADING = 1.5f
private const val KB = 1_000L
private const val MB = KB * KB
private const val GB = MB * KB

@Composable
private fun bytes(n: Long): String =
    if (n >= GB) {
        stringResource(R.string.voice_size_gb, String.format(Locale.getDefault(), "%.1f", n.toDouble() / GB))
    } else {
        stringResource(R.string.voice_size_mb, ((n + MB / 2) / MB).toInt())
    }

@Composable
private fun ram(mb: Long): String = stringResource(R.string.voice_size_gb, String.format(Locale.getDefault(), "%.1f", mb.toDouble() / KB))

/** Asks for POST_NOTIFICATIONS once, on the first download tap (API 33+); the download runs either way (S8 part C, answer 5). */
@Composable
private fun rememberNotificationAsk(): () -> Unit {
    val context: Context = LocalContext.current
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}
    return {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
