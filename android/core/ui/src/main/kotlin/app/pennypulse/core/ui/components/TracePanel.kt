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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.chat.CloudDetail
import app.pennypulse.domain.chat.DataRow
import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.StepStatus
import app.pennypulse.domain.chat.Trace
import app.pennypulse.domain.chat.TraceStep
import java.util.Locale

/**
 * The transparency trace (THEME.md §5, PP-D68, S7-C11; layout `design/ai-trace`). A card between a question and its answer.
 *
 * Header: chevron, a status dot (`signal` pulsing while running, `ok` when done), the summary ("Working · Read your records…" while it
 * runs, "Worked 2.1 s · 6 steps · …" after) and "private" with a lock in `ok`. Open while running; collapsed when done, reopened by tap.
 *
 * Each step: a dot and rail showing its status (done `ok`, running `signal`, failed `bad`; Phase 0 answer c), its friendly name, a
 * tag for where it ran ("This phone" `ok`, "Penny cloud" `hi`), its real time, the tool in mono `hi` and the result line with ⎿. Lines
 * the model returned as its reasoning sit under their step. Tapping a step opens its detail: a phone step shows the tool call and
 * what came back; a cloud step shows exactly what was sent, what was kept, what came back, and the placeholder swap and number guard
 * done on the phone. Nothing here is drawn from anything but the stored [Trace].
 */
@Composable
fun TracePanel(
    trace: Trace,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    openSteps: Set<Int> = emptySet(),
    onToggleStep: (Int) -> Unit = {},
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r14)
    val running = trace.running
    val open = expanded || running
    val state = stringResource(if (open) R.string.ui_trace_open else R.string.ui_trace_closed)
    Column(modifier.fillMaxWidth().background(c.surface, shape).pennyBorder(c.hairline, shape)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = state }.padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s11),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
        ) {
            TablerIcon("chevron-right", size = 14.dp, tint = c.muted, modifier = Modifier.rotate(if (open) OPEN_DEGREES else 0f))
            StatusDot(if (running) StepStatus.RUNNING else StepStatus.DONE, HEAD_DOT)
            BasicText(summary(trace), style = PennyTheme.type.s12.colored(c.ink), modifier = Modifier.weight(1f), maxLines = 2)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4)) {
                TablerIcon("lock", size = 12.dp, tint = c.ok)
                BasicText(stringResource(R.string.ui_trace_private), style = PennyTheme.type.s105.colored(c.ok))
            }
        }
        if (open) {
            Column(
                Modifier.fillMaxWidth().pennyBorderTop().padding(
                    start = PennyTheme.spacing.s12,
                    end = PennyTheme.spacing.s12,
                    top = PennyTheme.spacing.s6,
                    bottom = PennyTheme.spacing.s10,
                ),
            ) {
                trace.steps.withIndex().groupBy { it.value.goal }.forEach { (goal, steps) ->
                    goal?.let { BasicText(it, style = PennyTheme.type.s12.medium(), modifier = Modifier.padding(vertical = PennyTheme.spacing.s6)) }
                    steps.forEach { (i, step) ->
                        StepRow(step, i in openSteps, last = i == trace.steps.lastIndex, retriedNext = trace.steps.getOrNull(i + 1)?.retry == true) {
                            onToggleStep(i)
                        }
                    }
                }
            }
        }
    }
}

private const val OPEN_DEGREES = 90f
private const val PULSE_MS = 800
private const val PULSE_SCALE = 1.5f
private const val PULSE_LOW = 0.45f
private const val MS_PER_TENTH = 100
private const val MS_PER_SECOND = 1_000L
private val HEAD_DOT = 7.dp
private val OPEN_BLEED = 8.dp
private val STEP_DOT = 9.dp
private const val TAG_FILL_PHONE = 0.10f
private const val TAG_FILL_CLOUD = 0.12f

@Composable
private fun summary(trace: Trace): String {
    if (trace.running) {
        val current = trace.steps.lastOrNull { it.status == StepStatus.RUNNING } ?: trace.steps.lastOrNull()
        return stringResource(R.string.ui_trace_working, current?.let { stepName(it) }.orEmpty())
    }
    val seconds = seconds(trace.durationMs)
    val steps = pluralStringResource(R.plurals.ui_trace_steps, trace.steps.size, trace.steps.size)
    return if (trace.leftPhone) {
        val calls = pluralStringResource(R.plurals.ui_trace_cloud_calls, trace.cloudCalls, trace.cloudCalls)
        stringResource(R.string.ui_trace_summary_cloud, seconds, steps, calls)
    } else {
        stringResource(R.string.ui_trace_summary_local, seconds, steps)
    }
}

private fun seconds(ms: Long): String {
    val tenths = (ms + MS_PER_TENTH / 2) / MS_PER_TENTH
    return "${tenths / 10}.${tenths % 10}"
}

/** "38 ms" under a second, "1.6 s" from a second. Real measured time only. */
@Composable
private fun duration(ms: Long): String =
    if (ms < MS_PER_SECOND) stringResource(R.string.ui_trace_ms, ms) else stringResource(R.string.ui_trace_s, seconds(ms))

/** The friendly name of a stored step key; a key this build does not know is shown as it is. */
@Composable
fun stepName(step: TraceStep): String {
    val name = when (step.name) {
        "prepare" -> stringResource(R.string.ui_step_prepare)
        "privacy" -> stringResource(R.string.ui_step_privacy)
        "understand" -> stringResource(R.string.ui_step_understand)
        "check" -> stringResource(R.string.ui_step_check)
        "route" -> stringResource(R.string.ui_step_route)
        "propose" -> stringResource(R.string.ui_step_propose)
        "ask" -> stringResource(R.string.ui_step_ask)
        "answer" -> stringResource(R.string.ui_step_answer)
        "run" -> stringResource(R.string.ui_step_run)
        "guard" -> stringResource(R.string.ui_step_guard)
        else -> step.name
    }
    return if (step.retry) stringResource(R.string.ui_step_retry, name) else name
}

@Composable
private fun statusColor(status: StepStatus): Color =
    when (status) {
        StepStatus.DONE -> PennyTheme.colors.ok
        StepStatus.RUNNING -> PennyTheme.colors.signal
        StepStatus.FAILED -> PennyTheme.colors.bad
    }

/** A status dot; the running one pulses every 0.8 s unless Reduce motion is on (THEME.md §6). */
@Composable
private fun StatusDot(
    status: StepStatus,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val pulse = status == StepStatus.RUNNING && !reduceMotion()
    var scale = 1f
    var alpha = 1f
    if (pulse) {
        val t = rememberInfiniteTransition(label = "trace")
        val k by t.animateFloat(0f, 1f, infiniteRepeatable(tween(PULSE_MS), RepeatMode.Reverse), label = "dot")
        scale = 1f + (PULSE_SCALE - 1f) * k
        alpha = 1f - (1f - PULSE_LOW) * k
    }
    Box(modifier.size(size).scale(scale).alpha(alpha).background(statusColor(status), CircleShape))
}

/** Android's "Remove animations": the duration scale is 0. */
@Composable
fun reduceMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return android.provider.Settings.Global.getFloat(resolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}

/** The comp's `.steps{border-top: 0.5px solid divider}`. */
@Composable
private fun Modifier.pennyBorderTop(): Modifier {
    val divider = PennyTheme.colors.divider
    return drawBehind { drawLine(divider, Offset.Zero, Offset(size.width, 0f)) }
}

@Composable
private fun StepRow(
    step: TraceStep,
    open: Boolean,
    last: Boolean,
    retriedNext: Boolean,
    onToggle: () -> Unit,
) {
    val c = PennyTheme.colors
    val running = step.status == StepStatus.RUNNING
    val label = stringResource(if (open) R.string.ui_trace_open else R.string.ui_trace_closed)
    val raised = c.surfaceRaised
    val radius = PennyTheme.radii.r12
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min)
            // The open step sits on a `raised` panel that reaches a little past the rail (`design/ai-trace` screens 2 and 3).
            .then(
                if (open) {
                    Modifier.drawBehind {
                        val out = OPEN_BLEED.toPx()
                        drawRoundRect(
                            raised,
                            topLeft = Offset(-out, -out / 2),
                            size = androidx.compose.ui.geometry.Size(size.width + 2 * out, size.height + out),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius.toPx()),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .clickable(enabled = !running, role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = label },
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
    ) {
        Column(Modifier.width(12.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            StatusDot(step.status, STEP_DOT, Modifier.padding(top = PennyTheme.spacing.s5))
            if (!last || running) {
                Box(
                    Modifier.padding(top = PennyTheme.spacing.s3).width(2.dp).weight(1f).heightIn(min = 10.dp)
                        .background(statusColor(step.status), RoundedCornerShape(PennyTheme.radii.r4)),
                )
            }
        }
        Column(Modifier.weight(1f).padding(bottom = PennyTheme.spacing.s9)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                BasicText(stepName(step), style = PennyTheme.type.s125.colored(c.ink), maxLines = 1)
                PlaceTag(step.place)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    BasicText(
                        if (running) stringResource(R.string.ui_trace_running) else step.ms?.let { duration(it) }.orEmpty(),
                        style = PennyTheme.type.s105.colored(c.mutedDim),
                        maxLines = 1,
                    )
                }
            }
            BasicText(step.tool, style = mono(PennyTheme.type.s105).colored(c.hi), modifier = Modifier.padding(top = PennyTheme.spacing.s3))
            if (!running && !open) step.result?.let { ResultLine(it, step.status) }
            if (step.status == StepStatus.FAILED && retriedNext) {
                BasicText(
                    stringResource(R.string.ui_trace_retried),
                    style = PennyTheme.type.s11.colored(c.muted).leading(1.45f),
                    modifier = Modifier.padding(top = PennyTheme.spacing.s3),
                )
            }
            step.notes.forEach { BasicText(it, style = PennyTheme.type.s12.colored(c.muted).leading(1.5f)) }
            step.reasoning.forEach { Reasoning(it) }
            if (open) StepDetail(step)
        }
    }
}

@Composable
private fun ResultLine(
    result: String,
    status: StepStatus,
) {
    val c = PennyTheme.colors
    val text = if (result == NO_ANSWER) stringResource(R.string.ui_trace_no_answer) else result
    BasicText(
        "⎿ $text",
        style = PennyTheme.type.s11.colored(if (status == StepStatus.FAILED) c.bad else c.muted).leading(1.45f),
        modifier = Modifier.padding(top = PennyTheme.spacing.s3),
    )
}

/** The failed attempt's reason when a cut connection is retried (AiConverse.NO_ANSWER). */
private const val NO_ANSWER = "no_answer"

/** "This phone" (`ok`) or "Penny cloud" (`hi`): 9.5sp, 500, uppercase, .05em, on a 10–12% fill of its colour. */
@Composable
private fun PlaceTag(place: StepPlace) {
    val c = PennyTheme.colors
    val cloud = place == StepPlace.CLOUD
    val color = if (cloud) c.hi else c.ok
    val text = stringResource(if (cloud) R.string.ui_trace_cloud else R.string.ui_trace_phone).uppercase(Locale.ROOT)
    BasicText(
        text,
        style = PennyTheme.type.pill.colored(color),
        maxLines = 1,
        modifier = Modifier.background(color.copy(alpha = if (cloud) TAG_FILL_CLOUD else TAG_FILL_PHONE), RoundedCornerShape(PennyTheme.radii.pill))
            .padding(horizontal = PennyTheme.spacing.s7, vertical = PennyTheme.spacing.s2),
    )
}

/** A line the model returned as its reasoning (never written by the app), in the comp's `.think` block. */
@Composable
private fun Reasoning(text: String) {
    val c = PennyTheme.colors
    Column(
        Modifier.padding(top = PennyTheme.spacing.s6).fillMaxWidth().background(c.surfaceRaised, RoundedCornerShape(PennyTheme.radii.r11))
            .padding(horizontal = PennyTheme.spacing.s11, vertical = PennyTheme.spacing.s9),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
            TablerIcon("sparkles", size = 11.dp, tint = c.muted)
            BasicText(stringResource(R.string.ui_trace_reasoning).uppercase(Locale.ROOT), style = sectionLabel().colored(c.muted))
        }
        BasicText(text, style = PennyTheme.type.s12.colored(c.ink).leading(1.5f), modifier = Modifier.padding(top = PennyTheme.spacing.s4))
        BasicText(
            stringResource(R.string.ui_trace_reasoning_source),
            style = PennyTheme.type.s10.colored(c.mutedDim),
            modifier = Modifier.padding(top = PennyTheme.spacing.s5),
        )
    }
}

@Composable
private fun StepDetail(step: TraceStep) {
    val c = PennyTheme.colors
    Column(Modifier.padding(top = PennyTheme.spacing.s8), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
        val cloud = step.cloud
        if (step.place == StepPlace.CLOUD && cloud != null) {
            CloudBoxes(step, cloud)
        } else {
            DetailBox(stringResource(R.string.ui_trace_tool_call)) { Code(step.tool) }
            if (step.data.isNotEmpty()) {
                DetailBox(stringResource(R.string.ui_trace_came_back)) { Rows(step.data) }
                Caption(stringResource(R.string.ui_trace_by_code))
            }
            step.result?.let { ResultLine(it, step.status) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                TintChip(listOfNotNull(stringResource(R.string.ui_trace_ran_here), step.ms?.let { duration(it) }).joinToString(" · "), c.ok)
                TintChip(stringResource(R.string.ui_trace_nothing_sent), c.ok)
            }
        }
    }
}

@Composable
private fun CloudBoxes(
    step: TraceStep,
    cloud: CloudDetail,
) {
    val c = PennyTheme.colors
    DetailBox(stringResource(R.string.ui_trace_sent_exactly), accent = c.hi) { Code(cloud.sent, placeholders = true) }
    if (cloud.kept.isNotEmpty()) {
        DetailBox(stringResource(R.string.ui_trace_kept)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                cloud.kept.forEach { KeptChip(keptName(it)) }
            }
        }
    }
    cloud.reply?.let { reply -> DetailBox(stringResource(R.string.ui_trace_came_back)) { Code(reply, placeholders = true) } }
    if (cloud.swaps.isNotEmpty() || cloud.checked != null) {
        DetailBox(stringResource(R.string.ui_trace_then_here)) {
            val lines = cloud.swaps.map { "${it.label} → ${it.value}" } + listOfNotNull(
                cloud.checked?.let { stringResource(R.string.ui_trace_guard, it, it - cloud.invented.size, cloud.invented.size) },
            )
            Code(lines.joinToString("\n"), placeholders = true)
        }
    }
    step.result?.let { ResultLine(it, step.status) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
        TintChip(
            listOfNotNull(stringResource(R.string.ui_trace_cloud), step.ms?.let { duration(it) }).joinToString(" · ").uppercase(Locale.ROOT),
            c.hi,
            style = PennyTheme.type.pill,
        )
        TintChip(stringResource(R.string.ui_trace_one_request), c.ok)
    }
    Caption(stringResource(R.string.ui_trace_model), color = c.muted)
}

/** A detail box (`.box`); [accent] colours its border and label (the `hi` "Sent to Penny cloud" box). */
@Composable
private fun DetailBox(
    label: String,
    accent: Color? = null,
    content: @Composable () -> Unit,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r12)
    Column(
        Modifier.fillMaxWidth().background(c.surface, shape).pennyBorder(accent ?: c.hairline, shape)
            .padding(horizontal = PennyTheme.spacing.s11, vertical = PennyTheme.spacing.s10),
    ) {
        BasicText(
            label.uppercase(Locale.ROOT),
            style = sectionLabel().colored(accent ?: c.mutedDim),
            modifier = Modifier.padding(bottom = PennyTheme.spacing.s6),
        )
        content()
    }
}

/** The comp's `.code`: mono 10.5, line-height 1.55, on the page colour, radius 9; placeholders as `soft` chips when asked. */
@Composable
private fun Code(
    text: String,
    placeholders: Boolean = false,
) {
    val c = PennyTheme.colors
    val style = mono(PennyTheme.type.s105).colored(c.ink).leading(1.55f)
    Box(
        Modifier.fillMaxWidth().background(
            c.bg,
            RoundedCornerShape(PennyTheme.radii.r9),
        ).padding(horizontal = PennyTheme.spacing.s9, vertical = PennyTheme.spacing.s8),
    ) {
        if (placeholders) BasicText(placeholderText(text), style = style) else BasicText(text, style = style)
    }
}

@Composable
private fun Rows(rows: List<DataRow>) {
    val c = PennyTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s3)) {
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
                BasicText(r.label, style = mono(PennyTheme.type.s105).colored(c.muted), modifier = Modifier.weight(1f))
                BasicText(r.value, style = PennyTheme.type.s11.colored(c.ink))
            }
        }
    }
}

@Composable
private fun Caption(
    text: String,
    color: Color = PennyTheme.colors.mutedDim,
) {
    BasicText(text, style = PennyTheme.type.s105.colored(color).leading(1.45f))
}

@Composable
private fun KeptChip(text: String) = TintChip(text, PennyTheme.colors.ok)

/** The comp's `.kchip`: text in [color] on a 10% fill of it, radius 9. */
@Composable
private fun TintChip(
    text: String,
    color: Color,
    style: TextStyle = PennyTheme.type.s105,
) {
    BasicText(
        text,
        style = style.colored(color),
        modifier = Modifier.background(color.copy(alpha = TAG_FILL_PHONE), RoundedCornerShape(PennyTheme.radii.r9))
            .padding(horizontal = PennyTheme.spacing.s8, vertical = PennyTheme.spacing.s4),
    )
}

/** The words for a kept kind (KeptItem names); anything else is shown as stored. */
@Composable
private fun keptName(key: String): String =
    when (key) {
        "YOUR_NAME" -> stringResource(R.string.ui_kept_name)
        "CONTACT_DETAILS" -> stringResource(R.string.ui_kept_contact)
        "SALARY_AND_INCOME" -> stringResource(R.string.ui_kept_income)
        "BALANCES" -> stringResource(R.string.ui_kept_balances)
        "ACCOUNT_NAMES" -> stringResource(R.string.ui_kept_accounts)
        "NOTES" -> stringResource(R.string.ui_kept_notes)
        "HOLDINGS_AND_NET_WORTH" -> stringResource(R.string.ui_kept_holdings)
        "OTHER_TRANSACTIONS" -> stringResource(R.string.ui_kept_other)
        else -> key
    }

/** Section label: 10sp, 500, uppercase, .09em (THEME.md §3). */
@Composable
private fun sectionLabel(): TextStyle = PennyTheme.type.s10.medium().copy(letterSpacing = PennyTheme.type.s10.fontSize * LABEL_TRACKING)

private const val LABEL_TRACKING = 0.09f

private fun mono(style: TextStyle): TextStyle = style.copy(fontFamily = FontFamily.Monospace, fontFeatureSettings = null)

/** Placeholders in what was sent (`ACCOUNT_1`, `RESULT_2`, `{food_pct}`) become `soft` mono chips (THEME.md §8). */
private val PLACEHOLDER = Regex("""\{[A-Za-z0-9_]+\}|\b[A-Z]+_\d+\b""")

@Composable
private fun placeholderText(text: String): AnnotatedString {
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
