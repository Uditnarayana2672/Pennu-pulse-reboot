package app.pennypulse.core.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.Trace
import java.util.Locale

/**
 * The transparency trace (THEME.md §5, PP-D68): a collapsible card between a question and its answer. Header: chevron, summary
 * ("Worked 2.1 s · 6 steps · nothing left this phone") and a lock in `ok`. Open: each step with its dot (`ok` on the phone, `hi`
 * in the cloud, pulsing `hi` while [running]), friendly name, where it ran, the tool in mono `hi` and its one-line result; then
 * "Sent to Penny cloud" with placeholders as `soft` mono chips, and "Kept on this phone". The same card serves Speak (step 8).
 */
@Composable
fun TracePanel(
    trace: Trace,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    running: Boolean = false,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r13)
    val open = expanded || running
    val summary = if (running) {
        trace.steps.lastOrNull()?.name.orEmpty() + "…"
    } else {
        stringResource(
            if (trace.leftPhone) R.string.ui_trace_summary_sent else R.string.ui_trace_summary_local,
            seconds(trace.durationMs),
            trace.steps.size,
        )
    }
    val state = stringResource(if (open) R.string.ui_trace_open else R.string.ui_trace_closed)
    Column(modifier.fillMaxWidth().background(c.surface, shape).pennyBorder(c.hairline, shape)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = state }.padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s10),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
        ) {
            TablerIcon("chevron-right", size = 14.dp, tint = c.muted, modifier = Modifier.rotate(if (open) OPEN_DEGREES else 0f))
            BasicText(summary, style = PennyTheme.type.s12.colored(c.muted), modifier = Modifier.weight(1f), maxLines = 2)
            if (!running) TablerIcon("lock", size = 13.dp, tint = c.ok)
        }
        if (open) {
            Column(Modifier.padding(start = PennyTheme.spacing.s12, end = PennyTheme.spacing.s12, bottom = PennyTheme.spacing.s12)) {
                trace.steps.forEachIndexed { i, step -> TraceStepRow(step.name, step.place, step.tool, step.result, running && i == trace.steps.lastIndex) }
                if (!running) {
                    trace.sent?.let { sent ->
                        TraceBox(stringResource(R.string.ui_trace_sent)) {
                            BasicText(placeholders(sent), style = PennyTheme.type.s11.copy(fontFamily = FontFamily.Monospace).colored(c.ink))
                        }
                    }
                    if (trace.kept.isNotEmpty()) {
                        TraceBox(stringResource(R.string.ui_trace_kept)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s5),
                                verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s5),
                            ) {
                                trace.kept.forEach { KeptChip(it) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val OPEN_DEGREES = 90f
private const val PULSE_MS = 800
private const val PULSE_LOW = 0.35f
private const val MS_PER_TENTH = 100

private fun seconds(ms: Long): String {
    val tenths = (ms + MS_PER_TENTH / 2) / MS_PER_TENTH
    return "${tenths / 10}.${tenths % 10}"
}

@Composable
private fun TraceStepRow(
    name: String,
    place: StepPlace,
    tool: String,
    result: String?,
    running: Boolean,
) {
    val c = PennyTheme.colors
    val dot = if (place == StepPlace.CLOUD || running) c.hi else c.ok
    val pulse = if (running) {
        val t = rememberInfiniteTransition(label = "trace")
        val a by t.animateFloat(PULSE_LOW, 1f, infiniteRepeatable(tween(PULSE_MS), RepeatMode.Reverse), label = "dot")
        a
    } else {
        1f
    }
    Row(Modifier.fillMaxWidth().padding(vertical = PennyTheme.spacing.s6), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11)) {
        Box(Modifier.padding(top = PennyTheme.spacing.s5).size(7.dp).alpha(pulse).background(dot, CircleShape))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4)) {
                BasicText(name, style = PennyTheme.type.s12.colored(c.ink), modifier = Modifier.weight(1f, fill = false))
                BasicText(
                    "· " + stringResource(if (place == StepPlace.CLOUD) R.string.ui_trace_cloud else R.string.ui_trace_phone),
                    style = PennyTheme.type.s10.colored(c.mutedDim),
                )
            }
            BasicText(
                tool,
                style = PennyTheme.type.s105.copy(fontFamily = FontFamily.Monospace).colored(c.hi),
                modifier = Modifier.padding(top = PennyTheme.spacing.s2),
            )
            if (result != null && !running) {
                BasicText("⎿ $result", style = PennyTheme.type.s11.colored(c.muted), modifier = Modifier.padding(top = PennyTheme.spacing.s2))
            }
        }
    }
}

@Composable
private fun TraceBox(
    label: String,
    content: @Composable () -> Unit,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r10)
    Column(Modifier.padding(top = PennyTheme.spacing.s8).fillMaxWidth().background(c.bg, shape).pennyBorder(c.divider, shape).padding(PennyTheme.spacing.s10)) {
        BasicText(
            label.uppercase(Locale.ROOT),
            style = PennyTheme.type.s10.medium().colored(c.muted),
            modifier = Modifier.padding(bottom = PennyTheme.spacing.s6),
        )
        content()
    }
}

@Composable
private fun KeptChip(text: String) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.pill)
    BasicText(
        text,
        style = PennyTheme.type.s105.colored(c.muted),
        modifier = Modifier.pennyBorder(c.hairline, shape).padding(horizontal = PennyTheme.spacing.s8, vertical = PennyTheme.spacing.s3),
    )
}

/** Placeholders in what was sent (`ACCOUNT_1`, `RESULT_2`, `{food_pct}`) become `soft` mono chips (THEME.md §8). */
private val PLACEHOLDER = Regex("""\{[a-z0-9_]+\}|\b[A-Z]+_\d+\b""")

@Composable
private fun placeholders(text: String): AnnotatedString {
    val c = PennyTheme.colors
    return buildAnnotatedString {
        var at = 0
        PLACEHOLDER.findAll(text).forEach { m ->
            append(text.substring(at, m.range.first))
            pushStyle(SpanStyle(background = c.soft, color = c.onSoft))
            append(m.value)
            pop()
            at = m.range.last + 1
        }
        append(text.substring(at))
    }
}

/** A place dot outside a trace: hi for the cloud, ok for the phone (the route chip). */
@Composable
fun PlaceDot(
    cloud: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = PennyTheme.colors
    Box(modifier.size(7.dp).background(if (cloud) c.hi else c.ok, CircleShape))
}

/** The route chip in the chat's top bar (THEME.md §5): "On this phone" with an `ok` dot, or "Penny cloud · N left" with `hi`. */
@Composable
fun RouteChip(
    text: String,
    cloud: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.pill)
    Row(
        modifier.background(c.surface, shape).pennyBorder(c.hairline, shape).padding(horizontal = PennyTheme.spacing.s10, vertical = PennyTheme.spacing.s6),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
    ) {
        PlaceDot(cloud)
        BasicText(text, style = PennyTheme.type.s11.colored(c.muted), maxLines = 1)
    }
}
