package app.pennypulse.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.formats.Series
import app.pennypulse.formats.VisualSpec
import kotlin.math.roundToInt

/** The spec's lines as running totals, by role; every one after today starts at today. */
private class ForecastLines(spec: VisualSpec) {
    val actualSeries: Series = spec.series.first { it.role == Series.ROLE_PRIMARY }
    val actual: List<Long> = actualSeries.points.map { it.y }
    val ahead: List<Long>? = spec.values(Series.ROLE_FORECAST)
    val whatIf: List<Long>? = spec.values(Series.ROLE_WHAT_IF)
    val low: List<Long>? = spec.values(Series.ROLE_RANGE_LOW)
    val high: List<Long>? = spec.values(Series.ROLE_RANGE_HIGH)
    val limits: List<Long> = spec.series.filter { it.role == Series.ROLE_LIMIT }.map { it.points.first().y }
    val today: Int = spec.todayIndex ?: actual.lastIndex
    val axisSize: Int = actual.size + maxOf((ahead?.size ?: 1) - 1, 0)
    private val top: Float =
        (actual + ahead.orEmpty() + whatIf.orEmpty() + high.orEmpty() + limits).max().coerceAtLeast(1L) * HEADROOM

    /** A value's height as a share of the plot, 0 at the top. */
    fun share(y: Long): Float = 1f - y / top

    private fun VisualSpec.values(role: String) = series.firstOrNull { it.role == role }?.points?.map { it.y }
}

/** A line's value written beside where it ends; [at] is the line's height as a share of the plot, 0 at the top. */
private data class EndLabel(val at: Float, val text: String, val color: Color)

private val PLOT_HEIGHT = 140.dp

/** A category card's small chart, which has no axis of its own. */
private val CARD_PLOT_HEIGHT = 64.dp
private const val HEADROOM = 1.08f
private const val BAND_ALPHA = 0.14f

/**
 * The forecast line (LLD 23 §6.4, approved sketch): spending so far as a solid line, the usual forecast and a what-if dashed
 * after today, the budget as a dashed level, each line's end value beside it, today marked, and due payments ticked and
 * captioned. Every figure comes from the spec.
 */
@Composable
internal fun ForecastChart(spec: VisualSpec) {
    val c = PennyTheme.colors
    val lines = ForecastLines(spec)
    val labels = endLabels(spec, lines)
    val height = if (spec.todayLabel == null) CARD_PLOT_HEIGHT else PLOT_HEIGHT
    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s5)) {
        Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
            Plot(spec, lines, Modifier.weight(1f).height(height))
            EndLabels(labels, Modifier.height(height))
        }
        if (spec.todayLabel != null) AxisLabels(spec, lines, labels)
        spec.marks.forEach { BasicText("● ${it.label}", style = PennyTheme.type.s105.colored(c.muted)) }
        lines.low?.let { low ->
            val name = spec.series.first { it.role == Series.ROLE_RANGE_LOW }.name
            val range = "$name ${money(low.last())} – ${money(checkNotNull(lines.high).last())}"
            BasicText(range, style = PennyTheme.type.s105.colored(c.muted))
        }
        spec.note?.let { BasicText(it, style = PennyTheme.type.s105.colored(c.muted)) }
    }
}

private fun money(minor: Long) = MoneyFormatter.format(Money(minor))

@Composable
private fun endLabels(spec: VisualSpec, lines: ForecastLines): List<EndLabel> {
    val c = PennyTheme.colors
    return spec.series.mapNotNull { s ->
        val color = when (s.role) {
            Series.ROLE_FORECAST -> c.series(0)
            Series.ROLE_WHAT_IF -> c.series(1)
            Series.ROLE_LIMIT -> c.muted
            // With nothing projected, the actual line is the only one to name.
            Series.ROLE_PRIMARY -> c.series(0).takeIf { lines.ahead == null }
            else -> null
        }
        color?.let { EndLabel(lines.share(s.points.last().y), "${money(s.points.last().y)} ${s.name}", it) }
    }
}

@Composable
private fun Plot(spec: VisualSpec, lines: ForecastLines, modifier: Modifier) {
    val c = PennyTheme.colors
    val spent = c.series(0)
    val changed = c.series(1)
    Canvas(modifier) {
        val step = if (lines.axisSize > 1) size.width / (lines.axisSize - 1) else 0f
        fun at(index: Int, y: Long) = Offset(index * step, size.height * lines.share(y))
        drawLine(c.grid, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        band(lines, ::at, spent.copy(alpha = BAND_ALPHA))
        lines.limits.forEach { limit ->
            val y = size.height * lines.share(limit)
            drawLine(c.neg, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = dashes(3f, 4f))
        }
        val todayX = lines.today * step
        drawLine(c.mutedDim, Offset(todayX, 0f), Offset(todayX, size.height), 1.dp.toPx(), pathEffect = dashes(2f, 3f))
        lines.whatIf?.let { series(it, lines.today, ::at, changed, dashed = true) }
        lines.ahead?.let { series(it, lines.today, ::at, spent, dashed = true) }
        series(lines.actual, 0, ::at, spent, dashed = false)
        spec.marks.mapNotNull { it.index }.forEach { index ->
            val y = if (index <= lines.today) lines.actual.getOrNull(index) else lines.ahead?.getOrNull(index - lines.today)
            if (y != null) drawCircle(c.ink, 3.dp.toPx(), at(index, y))
        }
    }
}

/** The light band between the low and the high end, widening from today. */
private fun DrawScope.band(lines: ForecastLines, at: (Int, Long) -> Offset, color: Color) {
    val low = lines.low ?: return
    val high = lines.high ?: return
    val path = Path()
    high.forEachIndexed { i, y -> at(lines.today + i, y).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
    for (i in low.indices.reversed()) at(lines.today + i, low[i]).let { path.lineTo(it.x, it.y) }
    path.close()
    drawPath(path, color)
}

private fun DrawScope.dashes(on: Float, off: Float) = PathEffect.dashPathEffect(floatArrayOf(on.dp.toPx(), off.dp.toPx()))

private fun DrawScope.series(
    values: List<Long>,
    from: Int,
    at: (Int, Long) -> Offset,
    color: Color,
    dashed: Boolean,
) {
    val path = Path()
    values.forEachIndexed { i, y -> at(from + i, y).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
    drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = if (dashed) dashes(5f, 4f) else null))
}

/** The gutter right of the plot: each label centred on its line's end, pushed apart so close values never overlap. */
@Composable
private fun EndLabels(labels: List<EndLabel>, modifier: Modifier) {
    val sorted = labels.sortedBy { it.at }
    Layout(
        content = { sorted.forEach { BasicText(it.text, style = PennyTheme.type.s105.colored(it.color), maxLines = 1) } },
        modifier = modifier,
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        val height = constraints.maxHeight
        val tops = placeables.mapIndexed { i, p -> (sorted[i].at * height - p.height / 2f).roundToInt() }.toMutableList()
        for (i in tops.indices) tops[i] = maxOf(tops[i], if (i == 0) 0 else tops[i - 1] + placeables[i - 1].height)
        for (i in tops.indices.reversed()) {
            tops[i] = minOf(tops[i], (if (i == tops.lastIndex) height else tops[i + 1]) - placeables[i].height)
        }
        layout(placeables.maxOfOrNull { it.width } ?: 0, height) { placeables.forEachIndexed { i, p -> p.placeRelative(0, tops[i]) } }
    }
}

/** First day, today and last day, each under its place on the plot; the gutter's width is left free on the right. */
@Composable
private fun AxisLabels(spec: VisualSpec, lines: ForecastLines, labels: List<EndLabel>) {
    val c = PennyTheme.colors
    val actual = lines.actualSeries
    val today = lines.today
    val axisSize = lines.axisSize
    val first = actual.points.first().x
    val todayText = listOfNotNull(spec.todayLabel, actual.points.last().x).joinToString(" · ")
    val last = spec.series.firstOrNull { it.role == Series.ROLE_FORECAST }?.points?.last()?.x
    val style = PennyTheme.type.s95.colored(c.mutedDim)
    Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
        Layout(
            content = {
                BasicText(first, style = style, maxLines = 1)
                BasicText(todayText, style = style.colored(c.muted).copy(textAlign = TextAlign.Center), maxLines = 1)
                BasicText(last.orEmpty(), style = style, maxLines = 1)
            },
            modifier = Modifier.weight(1f),
        ) { measurables, constraints ->
            val (start, now, end) = measurables.map { it.measure(Constraints()) }
            val width = constraints.maxWidth
            val x = if (axisSize > 1) width * today / (axisSize - 1) else 0
            val nowX = (x - now.width / 2).coerceIn(0, maxOf(width - now.width, 0))
            layout(width, maxOf(start.height, now.height, end.height)) {
                // Today wins the space: an end label that would run into it is left out.
                if (start.width < nowX) start.placeRelative(0, 0)
                now.placeRelative(nowX, 0)
                if (width - end.width > nowX + now.width) end.placeRelative(width - end.width, 0)
            }
        }
        // The same labels, unseen, so the axis is exactly as wide as the plot above it.
        Layout(content = { labels.forEach { BasicText(it.text, style = PennyTheme.type.s105, maxLines = 1) } }) { measurables, _ ->
            val width = measurables.maxOfOrNull { it.measure(Constraints()).width } ?: 0
            layout(width, 0) {}
        }
    }
}
