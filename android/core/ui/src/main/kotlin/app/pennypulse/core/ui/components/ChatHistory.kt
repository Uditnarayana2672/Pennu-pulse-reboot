package app.pennypulse.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.HairlineWidth
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder

// P16b part G: Chat history and what a reopened chat shows (layouts design/p16b A, C and F, approved by Udit).

/** One chat in the history: its title, when it was last used and the start of Penny's last answer. */
data class ChatHistoryRowUi(val id: String, val title: String, val date: String, val preview: String?)

/** The grouped list of chats, newest first. A tap opens a chat; a long press (TalkBack: "[optionsLabel]") offers rename and delete. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatHistoryList(
    rows: List<ChatHistoryRowUi>,
    optionsLabel: String,
    onOpen: (String) -> Unit,
    onOptions: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r13)
    Column(modifier.fillMaxWidth().background(c.surface, shape).pennyBorder(c.hairline, shape).clip(shape)) {
        rows.forEachIndexed { index, row ->
            if (index > 0) RowDivider()
            Column(
                Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .combinedClickable(role = Role.Button, onLongClickLabel = optionsLabel, onLongClick = { onOptions(row.id) }) { onOpen(row.id) }
                    .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s11),
                verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s3),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
                    BasicText(
                        row.title,
                        style = PennyTheme.type.s125,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    BasicText(row.date, style = PennyTheme.type.s105.colored(c.mutedDim))
                }
                row.preview?.let { BasicText(it, style = PennyTheme.type.s11.colored(c.muted), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

/** A question Penny asked in a chat that has since ended: kept to read, with a dashed line round it and nothing to tap. */
@Composable
fun ExpiredCard(title: String, body: String, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val radius = PennyTheme.radii.r14
    Column(
        modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(radius))
            .drawBehind {
                val width = HairlineWidth.toPx().coerceAtLeast(1f)
                drawRoundRect(
                    c.mutedDim,
                    topLeft = Offset(width / 2, width / 2),
                    size = Size(size.width - width, size.height - width),
                    cornerRadius = CornerRadius(radius.toPx()),
                    style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH.dp.toPx(), DASH.dp.toPx()))),
                )
            }
            .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s11),
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s3),
    ) {
        BasicText(title, style = PennyTheme.type.s12.medium().colored(c.muted).leading(1.45f))
        BasicText(body, style = PennyTheme.type.s11.colored(c.mutedDim).leading(1.45f))
    }
}

private const val DASH = 4

/** A clock with a turning arrow. Drawn here because the bundled Tabler subset has no `history` glyph. */
@Composable
fun HistoryGlyph(contentDescription: String, modifier: Modifier = Modifier) {
    val tint = PennyTheme.colors.ink
    Canvas(modifier.size(19.dp).semantics { this.contentDescription = contentDescription }) {
        // Tabler's own 24-unit grid, so it sits with the other header icons.
        val unit = size.width / GRID
        fun at(x: Float, y: Float) = Offset(x * unit, y * unit)
        val stroke = Stroke(STROKE * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawArc(tint, -165f, 300f, useCenter = false, topLeft = at(3.5f, 3.5f), size = Size(17f * unit, 17f * unit), style = stroke)
        val lines = Path().apply {
            moveTo(12f * unit, 8f * unit)
            lineTo(12f * unit, 12f * unit)
            lineTo(15f * unit, 14f * unit)
            moveTo(3f * unit, 5f * unit)
            lineTo(3.5f * unit, 10f * unit)
            lineTo(8.5f * unit, 9.5f * unit)
        }
        drawPath(lines, tint, style = stroke)
    }
}

private const val GRID = 24f
private const val STROKE = 1.7f
