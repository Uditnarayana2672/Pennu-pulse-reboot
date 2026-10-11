package app.pennypulse.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme

/** The app mark from the comp's header: an ink rounded square (56/64, r18) with a pulse line in `inkOnFill`. */
@Composable
fun PennyLogo(modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val c = PennyTheme.colors
    Canvas(modifier.size(size)) {
        val k = this.size.width / 64f
        drawRoundRect(c.ink, Offset(4f * k, 4f * k), Size(56f * k, 56f * k), CornerRadius(18f * k, 18f * k))
        val pulse = Path().apply {
            moveTo(13f * k, 38f * k)
            relativeLineTo(8f * k, 0f)
            relativeLineTo(6f * k, -15f * k)
            relativeLineTo(8f * k, 26f * k)
            relativeLineTo(5.5f * k, -11f * k)
            lineTo(51f * k, 38f * k)
        }
        drawPath(pulse, c.inkOnFill, style = Stroke(6f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
