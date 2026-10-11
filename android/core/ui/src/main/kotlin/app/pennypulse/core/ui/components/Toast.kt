package app.pennypulse.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.semibold
import kotlinx.coroutines.delay

data class ToastMessage(val title: String, val subtitle: String? = null, val id: Long = 0)

/** One toast at a time, shown for 2.8s like the comp (`flash`). */
@Stable
class ToastController {
    var current: ToastMessage? by mutableStateOf(null)
        private set
    private var counter = 0L

    fun show(title: String, subtitle: String? = null) {
        current = ToastMessage(title, subtitle, ++counter)
    }

    fun dismiss() {
        current = null
    }
}

val LocalToast = compositionLocalOf { ToastController() }

/** Wraps the app: content plus the toast, bottom 96px, 16px side margins, ink fill (comp `hasToast`). */
@Composable
fun ToastHost(controller: ToastController = remember { ToastController() }, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalToast provides controller) {
        Box(Modifier.fillMaxSize()) {
            content()
            val msg = controller.current
            androidx.compose.runtime.LaunchedEffect(msg?.id) {
                if (msg != null) {
                    delay(2_800)
                    controller.dismiss()
                }
            }
            AnimatedVisibility(
                visible = msg != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                msg?.let { PennyToast(it.title, it.subtitle) }
            }
        }
    }
}

@Composable
fun PennyToast(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r14)
    Row(
        modifier.padding(start = PennyTheme.spacing.screen, end = PennyTheme.spacing.screen, bottom = 96.dp).fillMaxWidth()
            .shadow(14.dp, shape, ambientColor = c.bgDeep, spotColor = c.bgDeep)
            .background(c.ink, shape)
            .padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s12)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
    ) {
        TablerIcon("check", size = 17.dp, tint = c.inkOnFill)
        Column(Modifier.weight(1f)) {
            BasicText(title, style = PennyTheme.type.s13.semibold().colored(c.inkOnFill))
            if (subtitle != null) {
                BasicText(
                    subtitle,
                    style = PennyTheme.type.s115.colored(c.inkOnFill.copy(alpha = 0.66f)),
                    modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                )
            }
        }
    }
}
