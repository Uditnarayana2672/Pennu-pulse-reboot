package app.pennypulse.core.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.voice.SpeechEngine
import app.pennypulse.domain.voice.SpeechUi
import app.pennypulse.domain.voice.VoiceBlock
import app.pennypulse.domain.voice.VoiceIntakeResult

private const val MIC_VIEWBOX = 24f
private const val MIC_STROKE = 1.8f
private val BAR_PROFILE = floatArrayOf(0.55f, 0.85f, 1f, 0.85f, 0.55f, 0.8f, 0.6f)
private const val BAR_MIN = 0.22f
private const val LEVEL_SMOOTH_MS = 90

/** The comp's mic glyph (`MIC`, 18 px, stroke 1.8), drawn here because the bundled icon font does not carry it. */
@Composable
fun MicIcon(tint: Color, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 18.dp) {
    Canvas(modifier.size(size)) {
        val k = this.size.width / MIC_VIEWBOX
        val stroke = Stroke(MIC_STROKE * k, cap = StrokeCap.Round)
        drawRoundRect(tint, Offset(9f * k, 3f * k), Size(6f * k, 11f * k), CornerRadius(3f * k), style = stroke)
        val arc = Path().apply {
            moveTo(5f * k, 11f * k)
            arcTo(androidx.compose.ui.geometry.Rect(5f * k, 4f * k, 19f * k, 18f * k), 180f, -180f, false)
            moveTo(12f * k, 18f * k)
            lineTo(12f * k, 21f * k)
        }
        drawPath(arc, tint, style = stroke)
    }
}

/**
 * The comp's `.micchip`: 44 x 44, radius 11, surface fill with a hairline; while listening it is the accent colour. [contentDescription]
 * is "Speak instead" in the logger. Tapping starts or stops; the composer builds its own press gesture on [MicIcon].
 */
@Composable
fun MicChip(
    listening: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = stringResource(R.string.ui_mic_speak_instead),
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    Box(
        modifier
            .size(44.dp)
            .background(if (listening) c.accent else c.surface, shape)
            .pennyBorder(if (listening) c.accent else c.hairline, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        MicIcon(if (listening) c.onAccent else c.ink)
    }
}

/**
 * The level meter. Bars follow the real microphone level ([level] 0..1), so there is no endless animation; with Android's "Remove
 * animations" on, the bars become one static level bar (THEME.md reduce motion).
 */
@Composable
fun LevelBars(
    level: Float,
    modifier: Modifier = Modifier,
    bars: Int = 5,
    barWidth: androidx.compose.ui.unit.Dp = 3.dp,
    height: androidx.compose.ui.unit.Dp = 24.dp,
    color: Color = PennyTheme.colors.hi,
) {
    val context = LocalContext.current
    val reduce = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val shown by animateFloatAsState(level.coerceIn(0f, 1f), tween(if (reduce) 0 else LEVEL_SMOOTH_MS), label = "level")
    if (reduce) {
        Box(
            modifier.width(
                (barWidth * bars) + (3.dp * (bars - 1)),
            ).height(barWidth).background(PennyTheme.colors.track, RoundedCornerShape(PennyTheme.radii.pill)),
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(shown).background(color, RoundedCornerShape(PennyTheme.radii.pill)))
        }
        return
    }
    Row(modifier.height(height), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(bars) { i ->
            val h = height * (BAR_MIN + (1f - BAR_MIN) * shown * BAR_PROFILE[i % BAR_PROFILE.size])
            Box(Modifier.width(barWidth).height(h).background(color, RoundedCornerShape(PennyTheme.radii.pill)))
        }
    }
}

/** The route chip with its engine (S8-C3): "On this phone · Penny voice" or "On this phone · Android". The dot is the comp's `--ok`. */
@Composable
fun EngineChip(engine: SpeechEngine, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val text = stringResource(if (engine == SpeechEngine.WHISPER_LOCAL) R.string.ui_engine_penny else R.string.ui_engine_android)
    Row(
        modifier.pennyBorder(
            c.hairline,
            RoundedCornerShape(PennyTheme.radii.pill),
        ).padding(horizontal = PennyTheme.spacing.s10, vertical = PennyTheme.spacing.s5),
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).background(c.ok, RoundedCornerShape(PennyTheme.radii.pill)))
        BasicText(text, style = PennyTheme.type.s11.colored(c.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The logger's listening strip (comp `.lglisten`): meter, live text and a Stop chip, between the note row and the keypad. [text] is the
 * Android route's partial words or "Listening…"; it keeps the newest words visible by showing the end of a long line.
 */
@Composable
fun ListeningStrip(level: Float, text: String, engine: SpeechEngine, onStop: () -> Unit, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r12)
    val listening = stringResource(R.string.ui_listening)
    androidx.compose.foundation.layout.Column(
        modifier.fillMaxWidth().background(c.surface, shape).pennyBorder(c.hairline, shape)
            .padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s10)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = if (text.isBlank()) listening else text
            },
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10), verticalAlignment = Alignment.CenterVertically) {
            LevelBars(level)
            Box(Modifier.weight(1f)) {
                BasicText(
                    text.ifBlank { listening },
                    style = PennyTheme.type.s125.colored(c.ink),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.StartEllipsis,
                )
            }
            val stop = stringResource(R.string.ui_voice_stop)
            BasicText(
                stop,
                style = PennyTheme.type.chip.colored(c.ink),
                modifier = Modifier.clickable(role = Role.Button, onClick = onStop).pennyBorder(c.hairlineMedium, RoundedCornerShape(PennyTheme.radii.r8))
                    .padding(horizontal = PennyTheme.spacing.s8, vertical = PennyTheme.spacing.s5),
            )
        }
        EngineChip(engine)
    }
}

/**
 * Asks for the microphone the first time a mic is tapped, never at app start (S8-C10). Returns a function that asks; [onResult] gets
 * `granted`, and `forever` when the system will not show the dialog again (then only the app's settings help: [openAppSettings]).
 */
@Composable
fun rememberMicPermission(onResult: (granted: Boolean, forever: Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val forever = !granted && context.findActivity()?.shouldShowRequestPermissionRationale(android.Manifest.permission.RECORD_AUDIO) == false
        onResult(granted, forever)
    }
    return { launcher.launch(android.Manifest.permission.RECORD_AUDIO) }
}

/** Opens this app's page in Android settings (the "Open settings" button). */
fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

/** The comp's `.prog`: a 6 px bar, `track` behind an `accent` fill. [fraction] is 0..1. */
@Composable
fun ThinProgress(fraction: Float, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.pill)
    Box(modifier.fillMaxWidth().height(6.dp).background(c.track, shape)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(c.accent, shape))
    }
}

/** A line and up to two actions where the listening strip was: permission refused, nothing heard, interrupted, not understood. */
@Composable
fun VoiceNotice(text: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r12)
    androidx.compose.foundation.layout.Column(
        modifier.fillMaxWidth().background(c.surface, shape).pennyBorder(c.hairline, shape)
            .padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s10)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
    ) {
        BasicText(text, style = PennyTheme.type.s125.colored(c.ink))
        Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) { actions() }
    }
}

/**
 * The words and buttons for the session states that are not listening (Phase 0 answer i): refused microphone ("Open settings", or
 * "Try again" the first time), nothing heard, interrupted (Send / Try again), engine failed. Draws nothing for any other state.
 */
@Composable
fun SpeechNotice(ui: SpeechUi, onTryAgain: () -> Unit, onSend: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    when (ui) {
        is SpeechUi.PermissionDenied -> VoiceNotice(stringResource(R.string.ui_voice_denied), modifier) {
            if (ui.forever) {
                ActionChip(stringResource(R.string.ui_voice_open_settings), { openAppSettings(context) }, accent = true)
            } else {
                ActionChip(stringResource(R.string.ui_voice_try_again), onTryAgain, accent = true)
            }
        }
        SpeechUi.NothingHeard -> VoiceNotice(stringResource(R.string.ui_voice_nothing), modifier) {
            ActionChip(stringResource(R.string.ui_voice_try_again), onTryAgain, accent = true)
        }
        is SpeechUi.Interrupted -> VoiceNotice(stringResource(R.string.ui_voice_interrupted), modifier) {
            if (ui.words.isNotBlank()) ActionChip(stringResource(R.string.ui_voice_send), { onSend(ui.words) }, accent = true)
            ActionChip(stringResource(R.string.ui_voice_try_again), onTryAgain)
        }
        SpeechUi.Failed -> VoiceNotice(stringResource(R.string.ui_voice_failed), modifier) {
            ActionChip(stringResource(R.string.ui_voice_try_again), onTryAgain, accent = true)
        }
        else -> Unit
    }
}

/** The line for a spoken message that did not become entries (not understood, or stopped by a gate). */
@Composable
fun VoiceResultNotice(result: VoiceIntakeResult, onTryAgain: () -> Unit, modifier: Modifier = Modifier) {
    val text = when {
        result is VoiceIntakeResult.Blocked && result.why == VoiceBlock.APP_LOCKED -> R.string.ui_voice_app_locked
        result is VoiceIntakeResult.Blocked -> R.string.ui_voice_blocked
        else -> R.string.ui_voice_unclear
    }
    VoiceNotice(stringResource(text), modifier) {
        if (result !is VoiceIntakeResult.Blocked) ActionChip(stringResource(R.string.ui_voice_try_again), onTryAgain, accent = true)
    }
}
