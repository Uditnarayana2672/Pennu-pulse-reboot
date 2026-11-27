package app.pennypulse.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.formats.VisualSpec

/*
 * The month-end cards (LLD 23 §6.5, approved comp design/forecast-cards/comp.html), drawn from visual spec v2 variants. Display
 * only: nothing here is tappable. Every figure and word comes from the spec.
 */

private fun money(minor: Long) = MoneyFormatter.format(Money(minor))

/** One bar split into its parts, then each part with its amount. */
@Composable
internal fun SplitBar(spec: VisualSpec) {
    val c = PennyTheme.colors
    val points = spec.series.first().points
    val colors = points.indices.map { if (it == spec.greyIndex) c.donut.last() else c.series(it) }
    val total = points.sumOf { it.y.coerceAtLeast(0L) }.coerceAtLeast(1L)
    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
        Canvas(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(PennyTheme.radii.pill))) {
            val gap = 2.dp.toPx()
            val room = size.width - gap * (points.size - 1).coerceAtLeast(0)
            var x = 0f
            points.forEachIndexed { i, p ->
                val width = room * p.y.coerceAtLeast(0L) / total
                drawRect(colors[i], topLeft = Offset(x, 0f), size = Size(width, size.height))
                x += width + gap
            }
        }
        points.forEachIndexed { i, p ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
                Box(Modifier.size(8.dp).background(colors[i], RoundedCornerShape(PennyTheme.radii.r4 / 2)))
                BasicText(p.x, style = PennyTheme.type.s12, modifier = Modifier.weight(1f))
                BasicText(money(p.y), style = PennyTheme.type.s12.colored(c.muted))
            }
        }
    }
}

private val CELL = 22.dp
private val DOT = 10.dp
private val SMALL_DOT = 3.dp

/**
 * The habit card: three figures, then the period as a Monday-first calendar. A filled dot is a day it was paid, a ring a past
 * day with no payment logged, a small dot a day still to come; the legend says so in words.
 */
@Composable
internal fun HabitCalendar(spec: VisualSpec) {
    val c = PennyTheme.colors
    val points = spec.series.first().points
    val today = spec.todayIndex ?: points.lastIndex
    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9)) {
        Row {
            spec.stats.forEach { stat ->
                Column(Modifier.weight(1f)) {
                    BasicText(money(stat.value), style = PennyTheme.type.s16.medium())
                    BasicText(stat.label, style = PennyTheme.type.s105.colored(c.muted))
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4)) {
            Week { column ->
                BasicText(spec.columns.getOrElse(column) { "" }, style = PennyTheme.type.s95.colored(c.mutedDim).copy(textAlign = TextAlign.Center))
            }
            val cells: List<Int?> = List(spec.leadingBlanks) { null } + points.indices
            cells.chunked(DAYS_IN_WEEK).forEach { week ->
                Week { column ->
                    val day = week.getOrNull(column) ?: return@Week
                    when {
                        points[day].y > 0 -> Dot(Modifier.size(DOT).background(c.series(0), CircleShape))
                        day <= today -> Dot(Modifier.size(DOT).pennyBorder(c.mutedDim, CircleShape))
                        else -> Dot(Modifier.size(SMALL_DOT).background(c.mutedDim, CircleShape))
                    }
                }
            }
        }
        spec.note?.let { BasicText(it, style = PennyTheme.type.s105.colored(c.muted)) }
    }
}

private const val DAYS_IN_WEEK = 7

@Composable
private fun Week(cell: @Composable (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
        repeat(DAYS_IN_WEEK) { column -> Box(Modifier.width(CELL).height(14.dp), contentAlignment = Alignment.Center) { cell(column) } }
    }
}

@Composable
private fun Dot(modifier: Modifier) = Box(modifier)

/** What changes would do: each change with its saving, then all of them together under a divider. */
@Composable
internal fun ChangeList(spec: VisualSpec) {
    val c = PennyTheme.colors
    val series = spec.series.first()
    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9)) {
        series.points.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
                BasicText(p.x, style = PennyTheme.type.s12, modifier = Modifier.weight(1f))
                // The series name is the phrase around the amount ("save {value}").
                BasicText(series.name.replace("{value}", money(p.y)), style = PennyTheme.type.s12.colored(c.muted))
            }
        }
        if (spec.lines.isNotEmpty()) RowDivider()
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s2)) {
            spec.lines.forEachIndexed { i, line ->
                val style = if (i == 0) PennyTheme.type.s12.medium() else PennyTheme.type.s12.colored(c.muted)
                BasicText(line, style = style, modifier = Modifier.padding(top = if (i == 0) 0.dp else PennyTheme.spacing.s1))
            }
        }
    }
}
