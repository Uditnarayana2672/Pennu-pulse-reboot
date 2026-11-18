package app.pennypulse.core.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme

private const val FLASH_MS = 900
private val FLASH_STROKE = 1.5.dp

/**
 * THEME.md §6 "Fill from voice": a `hi` ring that fades out over 0.9 s, once for every new [key] above zero. With Android's
 * "Remove animations" on (Reduce motion) nothing is drawn.
 */
fun Modifier.fillFlash(
    key: Int,
    radius: Dp = 12.dp,
): Modifier = composed {
    val alpha = remember { Animatable(0f) }
    val resolver = LocalContext.current.contentResolver
    val color = PennyTheme.colors.hi
    LaunchedEffect(key) {
        if (key > 0 && Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f) {
            alpha.snapTo(1f)
            alpha.animateTo(0f, tween(FLASH_MS))
        }
    }
    drawWithContent {
        drawContent()
        if (alpha.value > 0f) {
            val stroke = FLASH_STROKE.toPx()
            drawRoundRect(color.copy(alpha = alpha.value), cornerRadius = CornerRadius(radius.toPx()), style = Stroke(stroke))
        }
    }
}
