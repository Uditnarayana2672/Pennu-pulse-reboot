package app.pennypulse.feature.analysis

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.components.ChoiceChip
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyTag
import app.pennypulse.core.ui.components.TokenIcon
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.heading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.core.ui.theme.semibold
import app.pennypulse.domain.analysis.SpeedLane
import app.pennypulse.domain.analysis.SpeedTrack
import app.pennypulse.domain.behaviour.DayAmount
import app.pennypulse.domain.behaviour.ForecastResult
import app.pennypulse.domain.behaviour.Trajectory
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import kotlin.math.roundToInt

/**
 * Where the running month is heading (Udit, 22 Dec 2026, moved here from Home): the whole month, or the one category picked. The line is
 * what was spent, the dashes what is expected from the usual rate and the bills still due, and the level is the limit. Drag along it to
 * read a day.
 */
@Composable
internal fun ForecastCard(forecast: ForecastResult, waiting: Int) {
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    // Only what has money in it or a limit on it: an unused category has no line to draw.
    val choices = forecast.categories.filter { it.categoryId != null && (it.trajectory.actual.minor > 0 || it.trajectory.plan != null) }
    val category = choices.firstOrNull { it.categoryId == picked }
    val t = category?.trajectory ?: forecast.overall
    PennyCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = PennyTheme.spacing.s14), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
            val side = Modifier.padding(horizontal = PennyTheme.spacing.s14)
            BasicText(stringResource(R.string.forecast_title), style = PennyTheme.type.s135.medium().heading(PennyTheme.type.headingFamily), modifier = side)
            Row(
                Modifier.horizontalScroll(rememberScrollState()).then(side),
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
            ) {
                ChoiceChip(stringResource(R.string.forecast_all), selected = category == null, onClick = { picked = null })
                choices.forEach { ch -> ChoiceChip(ch.name, selected = ch === category, onClick = { picked = ch.categoryId }) }
            }
            Headline(t, forecast, side)
            ForecastLine(t, forecast, category?.name ?: stringResource(R.string.forecast_all), side)
            Notes(t, side)
            if (waiting > 0) {
                BasicText(
                    pluralStringResource(R.plurals.forecast_waiting, waiting, waiting),
                    style = PennyTheme.type.s11.colored(PennyTheme.colors.warn),
                    modifier = side,
                )
            }
        }
    }
}

@Composable
private fun Headline(t: Trajectory, forecast: ForecastResult, modifier: Modifier) {
    val c = PennyTheme.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BasicText(MoneyFormatter.formatRounded(if (t.projected) t.total else t.actual), style = PennyTheme.type.s22.medium())
            BasicText(
                if (t.projected) {
                    stringResource(
                        R.string.forecast_by,
                        DateLabels.dayMonth(forecast.period.endsOn),
                    )
                } else {
                    stringResource(R.string.forecast_so_far)
                },
                style = PennyTheme.type.s115.colored(c.muted),
            )
        }
        if (t.plan == null) {
            BasicText(stringResource(R.string.forecast_no_limit), style = PennyTheme.type.s115.colored(c.muted))
        } else if (t.projected || t.over) {
            val tone = if (t.over) c.neg else c.pos
            PennyTag(
                if (t.over) {
                    stringResource(R.string.forecast_over, MoneyFormatter.formatRounded(t.excess))
                } else {
                    stringResource(R.string.forecast_under, MoneyFormatter.formatRounded(t.headroom))
                },
                background = tone.copy(alpha = TAG_ALPHA),
                contentColor = tone,
            )
        }
    }
}

@Composable
private fun Notes(t: Trajectory, modifier: Modifier) {
    val c = PennyTheme.colors
    val low = t.low
    val high = t.high
    val crossing = t.crossing
    val lines = listOfNotNull(
        crossing?.let { day ->
            if (t.actualByDay.any {
                    it.date == day
                }
            ) {
                stringResource(R.string.forecast_passed)
            } else {
                stringResource(R.string.forecast_crosses, DateLabels.dayMonth(day))
            }
        },
        if (low != null &&
            high != null
        ) {
            stringResource(R.string.forecast_range, MoneyFormatter.formatRounded(low), MoneyFormatter.formatRounded(high))
        } else {
            null
        },
        if (t.projected) null else stringResource(R.string.forecast_thin),
    )
    if (lines.isNotEmpty()) BasicText(lines.joinToString(" · "), style = PennyTheme.type.s11.colored(c.muted), modifier = modifier)
}

@Composable
private fun ForecastLine(t: Trajectory, forecast: ForecastResult, name: String, modifier: Modifier) {
    val c = PennyTheme.colors
    val measurer = rememberTextMeasurer()
    val color = c.c1
    val ahead = t.forecastByDay.takeIf { it.size > 1 }.orEmpty()
    // Every day of the period once: today belongs to what was spent.
    val days = t.actualByDay + ahead.drop(1)
    val size = forecast.period.lengthInDays
    val today = t.actualByDay.lastIndex
    var at by remember(t) { mutableStateOf<Int?>(null) }
    val end = DateLabels.dayMonth(forecast.period.endsOn)
    val description = stringResource(
        R.string.forecast_cd,
        name,
        MoneyFormatter.formatRounded(t.actual),
        MoneyFormatter.formatRounded(t.total),
        end,
        t.plan?.let { stringResource(R.string.forecast_key_limit, MoneyFormatter.formatRounded(it)) } ?: stringResource(R.string.forecast_no_limit),
    )
    Column(modifier) {
        val read = at?.let { days.getOrNull(it) }
        // The reading takes the key's place, so nothing moves under the finger.
        Row(
            Modifier.fillMaxWidth().height(KEY_H),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
        ) {
            if (read != null) {
                BasicText(
                    stringResource(R.string.forecast_point, DateLabels.dayMonth(read.date), MoneyFormatter.formatRounded(read.amount)),
                    style = PennyTheme.type.s115.medium(),
                )
            } else {
                Key(color, dashed = false, stringResource(R.string.forecast_key_spent))
                if (ahead.isNotEmpty()) Key(color, dashed = true, stringResource(R.string.forecast_key_ahead))
                t.plan?.let { Key(c.ink, dashed = true, stringResource(R.string.forecast_key_limit, MoneyFormatter.formatRounded(it))) }
            }
        }
        val axis = PennyTheme.type.s95.colored(c.muted)
        val todayLabel = stringResource(R.string.forecast_today)
        val band = if (t.low != null && t.high != null && ahead.isNotEmpty()) t.band() else null
        Canvas(
            Modifier.fillMaxWidth().height(PLOT_H + FOOT).semantics { contentDescription = description }
                .pointerInput(t) {
                    fun day(x: Float) = (x / this.size.width * (size - 1)).roundToInt().coerceIn(0, days.lastIndex)
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        at = day(down.position.x)
                        horizontalDrag(down.id) { change ->
                            at = day(change.position.x)
                            change.consume()
                        }
                        at = null
                    }
                },
        ) {
            val base = PLOT_H.toPx()
            val top = maxOf(days.maxOf { it.amount.minor }, t.plan?.minor ?: 0, band?.second?.maxOf { it.minor } ?: 0, 1L) * HEADROOM
            val step = this.size.width / (size - 1).coerceAtLeast(1)
            fun point(i: Int, m: Money) = Offset(i * step, base * (1f - m.minor / top))
            drawLine(c.axis, Offset(0f, base), Offset(this.size.width, base), 1.dp.toPx())
            band?.let { (low, high) ->
                val path = Path()
                high.forEachIndexed { i, m -> point(today + i, m).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
                for (i in low.indices.reversed()) point(today + i, low[i]).let { path.lineTo(it.x, it.y) }
                path.close()
                drawPath(path, color.copy(alpha = AREA_ALPHA))
            }
            val spent = line(t.actualByDay, 0, ::point)
            val area = Path().apply {
                addPath(spent)
                lineTo(today * step, base)
                lineTo(0f, base)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = FILL_ALPHA), Color.Transparent), endY = base))
            t.plan?.let { point(0, it).y.let { y -> drawLine(c.ink, Offset(0f, y), Offset(this.size.width, y), 1.dp.toPx(), pathEffect = dash(2f, 4f)) } }
            val stroke = 2.dp.toPx()
            if (ahead.isNotEmpty()) {
                drawPath(line(ahead, today, ::point), color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dash(5f, 5f)))
                dot(point(size - 1, ahead.last().amount), if (t.over) c.neg else color, c.surface)
            }
            drawPath(spent, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            dot(point(today, t.actual), color, c.surface)
            at?.let { i ->
                drawLine(c.muted, Offset(i * step, 0f), Offset(i * step, base), 1.dp.toPx())
                dot(point(i, days[i].amount), color, c.surface)
            }
            axisLabels(
                measurer.measure(DateLabels.dayMonth(forecast.period.startsOn), axis),
                measurer.measure(todayLabel, axis.copy(color = c.ink)),
                measurer.measure(end, axis),
                today * step,
                base + AXIS_GAP.toPx(),
            )
        }
    }
}

/** First day, today and last day; today wins the space. */
private fun DrawScope.axisLabels(first: TextLayoutResult, now: TextLayoutResult, last: TextLayoutResult, at: Float, y: Float) {
    val x = (at - now.size.width / 2f).coerceIn(0f, size.width - now.size.width)
    val gap = AXIS_GAP.toPx()
    drawText(now, topLeft = Offset(x, y))
    if (first.size.width + gap < x) drawText(first, topLeft = Offset(0f, y))
    if (x + now.size.width + gap < size.width - last.size.width) drawText(last, topLeft = Offset(size.width - last.size.width, y))
}

/** The expected line's low and high ends, opening from today in step with it. */
private fun Trajectory.band(): Pair<List<Money>, List<Money>> {
    val start = actual.minor
    val usual = total.minor - start
    fun towards(end: Money) = forecastByDay.map { p ->
        Money(if (usual == 0L) end.minor else start + (p.amount.minor - start) * (end.minor - start) / usual)
    }
    return towards(low ?: total) to towards(high ?: total)
}

private fun line(points: List<DayAmount>, from: Int, at: (Int, Money) -> Offset): Path =
    Path().apply { points.forEachIndexed { i, p -> at(from + i, p.amount).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }

private fun DrawScope.dash(on: Float, off: Float) = PathEffect.dashPathEffect(floatArrayOf(on.dp.toPx(), off.dp.toPx()))

private fun DrawScope.dot(at: Offset, color: Color, ring: Color) {
    drawCircle(ring, 6.dp.toPx(), at)
    drawCircle(color, 4.dp.toPx(), at)
}

@Composable
private fun Key(color: Color, dashed: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s5)) {
        Canvas(Modifier.size(KEY_W, 2.dp)) {
            val y = size.height / 2
            drawLine(color, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round, if (dashed) dash(3f, 4f) else null)
        }
        BasicText(label, style = PennyTheme.type.s105.colored(PennyTheme.colors.muted))
    }
}

/**
 * "Moving too fast" as a race along the month (Udit, 22 Dec 2026): each limit runs from the first day to the last, and stands on the day
 * its money should have lasted to. The line across every lane is today; the stretch past it is money spent before its day.
 */
@Composable
internal fun SpeedCard(track: SpeedTrack) {
    val c = PennyTheme.colors
    val end = DateLabels.dayMonth(track.period.endsOn)
    PennyCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(PennyTheme.spacing.s14)) {
            BasicText(stringResource(R.string.speed_title), style = PennyTheme.type.s135.medium().heading(PennyTheme.type.headingFamily))
            BasicText(
                stringResource(R.string.speed_sub),
                style = PennyTheme.type.s11.colored(c.muted),
                modifier = Modifier.padding(top = PennyTheme.spacing.s2),
            )
            Scale(track, end)
            track.lanes.forEach { Lane(it, track, end) }
        }
    }
}

/** The month above the lanes: its first day, today over its line, and its last day. */
@Composable
private fun Scale(track: SpeedTrack, end: String) {
    val c = PennyTheme.colors
    val style = PennyTheme.type.s95.colored(c.muted)
    Box(Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s10)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val x = (maxWidth - RUNNER) * (track.pace.tenths / WHOLE) + RUNNER / 2
            val half = TODAY_W / 2
            val left = (x - half).coerceIn(0.dp, maxWidth - TODAY_W)
            if (left > TODAY_W) BasicText(DateLabels.dayMonth(track.period.startsOn), style = style)
            if (left + TODAY_W * 2 < maxWidth) BasicText(end, style = style, modifier = Modifier.align(Alignment.TopEnd))
            BasicText(
                stringResource(R.string.forecast_today),
                style = style.colored(c.ink).copy(textAlign = TextAlign.Center),
                modifier = Modifier.offset(x = left).width(TODAY_W),
            )
        }
    }
}

@Composable
private fun Lane(lane: SpeedLane, track: SpeedTrack, end: String) {
    val c = PennyTheme.colors
    val over = lane.over
    val hot = if (over != null) c.neg else c.warn
    val pace = track.pace.tenths / WHOLE
    val run = lane.position.tenths / WHOLE
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(top = PennyTheme.spacing.s6, bottom = PennyTheme.spacing.s8)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(LANE_H), contentAlignment = Alignment.CenterStart) {
            val length = maxWidth - RUNNER
            Canvas(Modifier.fillMaxWidth().height(LANE_H)) {
                val pad = RUNNER.toPx() / 2
                val span = size.width - pad * 2
                val y = size.height / 2
                val thick = TRACK_H.toPx()
                fun x(share: Float) = pad + span * share
                drawLine(c.track, Offset(x(0f), y), Offset(x(1f), y), thick, StrokeCap.Round)
                drawLine(c.muted.copy(alpha = SPENT_ALPHA), Offset(x(0f), y), Offset(x(minOf(pace, run)), y), thick, StrokeCap.Round)
                if (run > pace) {
                    // The stretch past today heats up towards the runner.
                    drawRect(
                        Brush.horizontalGradient(listOf(hot.copy(alpha = SPENT_ALPHA), hot), startX = x(pace), endX = x(run)),
                        Offset(x(pace), y - thick / 2),
                        Size(x(run) - x(pace), thick),
                    )
                }
                // The finish: the last day.
                drawLine(c.muted, Offset(x(1f), y - thick), Offset(x(1f), y + thick), 2.dp.toPx(), StrokeCap.Round)
                drawLine(c.ink, Offset(x(pace), 0f), Offset(x(pace), size.height), 1.5.dp.toPx(), pathEffect = dash(3f, 3f))
            }
            Box(
                Modifier.offset(x = length * run).size(RUNNER).background(c.surface, CircleShape).background(hot.copy(alpha = TAG_ALPHA), CircleShape)
                    .pennyBorder(hot, CircleShape),
                contentAlignment = Alignment.Center,
            ) { TokenIcon(lane.icon, size = 15.dp) }
        }
        Row(Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s4), verticalAlignment = Alignment.CenterVertically) {
            BasicText(lane.name, style = PennyTheme.type.s125.semibold(), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Box(Modifier.size(DOT).background(hot, RoundedCornerShape(PennyTheme.radii.pill)))
            BasicText(
                if (over != null) {
                    stringResource(R.string.speed_over, MoneyFormatter.formatRounded(over))
                } else {
                    pluralStringResource(R.plurals.speed_ahead, lane.daysAhead, lane.daysAhead)
                },
                style = PennyTheme.type.s12.medium(),
                modifier = Modifier.padding(start = PennyTheme.spacing.s5),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s2)) {
            BasicText(
                lane.runsOutOn?.let { stringResource(R.string.speed_runs_out, DateLabels.dayMonth(it)) }
                    ?: stringResource(R.string.speed_used, MoneyFormatter.formatRounded(lane.spent), MoneyFormatter.formatRounded(lane.limit)),
                style = PennyTheme.type.s105.colored(c.muted),
                modifier = Modifier.weight(1f),
            )
            BasicText(
                if (lane.perDay.minor > 0) {
                    stringResource(R.string.speed_per_day, MoneyFormatter.formatRounded(lane.perDay), end)
                } else {
                    stringResource(R.string.speed_done, end)
                },
                style = PennyTheme.type.s105.colored(c.muted),
            )
        }
    }
}

private const val TAG_ALPHA = 0.14f
private const val HEADROOM = 1.12f
private const val AREA_ALPHA = 0.12f
private const val FILL_ALPHA = 0.22f
private const val SPENT_ALPHA = 0.35f
private const val WHOLE = 1000f

private val PLOT_H = 150.dp
private val FOOT = 22.dp
private val AXIS_GAP = 6.dp
private val KEY_H = 22.dp
private val KEY_W = 14.dp
private val RUNNER = 30.dp
private val LANE_H = 38.dp
private val TRACK_H = 6.dp
private val TODAY_W = 44.dp
private val DOT = 7.dp
