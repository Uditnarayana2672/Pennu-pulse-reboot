package app.pennypulse.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import kotlin.math.roundToInt

/** The steps of the first-run app tour, in the order they are shown. */
enum class TourStep { SETTINGS, THEMES, MENU, ADD, BUDGET, RECORDS, ANALYSIS }

/** A control the tour can point at, and where it is on screen. */
internal data class TourAnchor(val step: TourStep, val priority: Int, val bounds: Rect)

/**
 * The tour's on-screen state. Screens register their controls with [tourTarget]; [TourOverlay] spotlights the current step's
 * highest-priority anchor that is actually on screen. Any open [PennySheet] hides the tour until it closes.
 */
@Stable
class TourState {
    var step: TourStep? by mutableStateOf(null)

    /** Called when the person uses the spotlighted control itself (it still does its normal job). */
    var onTargetTapped: (TourStep) -> Unit = {}
    private val anchors = mutableStateMapOf<String, TourAnchor>()
    private var blockers by mutableIntStateOf(0)
    private var nextId = 0

    internal fun newKey(step: TourStep, priority: Int) = "${step.name}#$priority#${nextId++}"

    internal fun register(key: String, step: TourStep, priority: Int, bounds: Rect) {
        anchors[key] = TourAnchor(step, priority, bounds)
    }

    internal fun unregister(key: String) {
        anchors.remove(key)
    }

    internal fun block() {
        blockers++
    }

    internal fun unblock() {
        blockers--
    }

    internal val visibleAnchor: TourAnchor?
        get() {
            val s = step ?: return null
            if (blockers > 0) return null
            return anchors.values.filter { it.step == s && it.bounds.width > 0f && it.bounds.height > 0f }.maxByOrNull { it.priority }
        }
}

val LocalTour = staticCompositionLocalOf<TourState?> { null }

/**
 * Marks this control as the spotlight for [step]; the highest [priority] on screen wins. The control keeps working during the tour:
 * a tap on it is only observed (never consumed) and reported through [TourState.onTargetTapped].
 */
fun Modifier.tourTarget(step: TourStep, priority: Int = 0): Modifier = composed {
    val tour = LocalTour.current ?: return@composed this
    val key = remember(tour) { tour.newKey(step, priority) }
    DisposableEffect(tour, key) { onDispose { tour.unregister(key) } }
    onGloballyPositioned { tour.register(key, step, priority, it.boundsInRoot()) }
        .pointerInput(tour, step) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val up = waitForUpOrCancellation(PointerEventPass.Initial)
                if (up != null && tour.step == step && tour.visibleAnchor != null) tour.onTargetTapped(step)
            }
        }
}

/** Hides the tour while the caller is on screen (sheets, dialogs). */
@Composable
fun TourBlocker() {
    val tour = LocalTour.current ?: return
    DisposableEffect(tour) {
        tour.block()
        onDispose { tour.unblock() }
    }
}

/** The words of one tooltip. */
data class TourCopy(val title: String, val body: String, val counter: String, val next: String, val skip: String)

/**
 * Dims the screen, cuts a rounded spotlight around the current anchor and places a themed tooltip beside it (below when it fits,
 * otherwise above). Everything outside the spotlight is blocked; the spotlighted control itself stays live.
 */
@Composable
fun TourOverlay(state: TourState, copy: (TourStep) -> TourCopy, onNext: () -> Unit, onSkip: () -> Unit) {
    val anchor = state.visibleAnchor ?: return
    val c = PennyTheme.colors
    val density = LocalDensity.current
    val pad = with(density) { SPOT_PADDING.toPx() }
    val spot = Rect(anchor.bounds.left - pad, anchor.bounds.top - pad, anchor.bounds.right + pad, anchor.bounds.bottom + pad)
    val radius = with(density) { PennyTheme.radii.r14.toPx() }
    val text = copy(anchor.step)
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
            drawRect(c.overlay)
            drawRoundRect(Color.Transparent, spot.topLeft, spot.size, CornerRadius(radius), blendMode = BlendMode.Clear)
            drawRoundRect(c.accent, spot.topLeft, spot.size, CornerRadius(radius), style = Stroke(RING.toPx()))
        }
        Blockers(spot)
        TooltipLayout(spot) { below ->
            Bubble(text, onNext, onSkip)
            Arrow(below)
        }
    }
}

/** Four tap-swallowing panes around [spot], so only the spotlighted control and the tooltip can be used. */
@Composable
private fun Blockers(spot: Rect) {
    val swallow = Modifier.pointerInput(Unit) { detectTapGestures { } }
    Layout(
        content = { repeat(4) { Box(swallow) } },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val l = spot.left.roundToInt().coerceIn(0, w)
        val t = spot.top.roundToInt().coerceIn(0, h)
        val r = spot.right.roundToInt().coerceIn(0, w)
        val b = spot.bottom.roundToInt().coerceIn(0, h)
        val panes = listOf(
            Triple(0, 0, Constraints.fixed(w, t)),
            Triple(0, b, Constraints.fixed(w, h - b)),
            Triple(0, t, Constraints.fixed(l, b - t)),
            Triple(r, t, Constraints.fixed(w - r, b - t)),
        )
        val placeables = measurables.mapIndexed { i, m -> m.measure(panes[i].third) }
        layout(w, h) { placeables.forEachIndexed { i, p -> p.place(panes[i].first, panes[i].second) } }
    }
}

@Composable
private fun Bubble(text: TourCopy, onNext: () -> Unit, onSkip: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r14)
    Column(
        Modifier.shadow(PennyTheme.spacing.s12, shape, ambientColor = c.shadow, spotColor = c.shadow)
            .background(c.surfaceRaised, shape).pennyBorder(c.hairlineStrong, shape)
            // Swallow taps on the bubble's empty space so they never reach the screen underneath.
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(start = PennyTheme.spacing.s16, end = PennyTheme.spacing.s8, top = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s4)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        BasicText(text.counter.uppercase(), style = PennyTheme.type.label.colored(c.accent))
        BasicText(text.title, style = PennyTheme.type.s15.medium(), modifier = Modifier.padding(top = PennyTheme.spacing.s6, end = PennyTheme.spacing.s8))
        BasicText(
            text.body,
            style = PennyTheme.type.s125.colored(c.muted).leading(1.45f),
            modifier = Modifier.padding(top = PennyTheme.spacing.s4, end = PennyTheme.spacing.s8),
        )
        Row(
            Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s4),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onSkip).padding(end = PennyTheme.spacing.s12),
                contentAlignment = Alignment.CenterStart,
            ) { BasicText(text.skip, style = PennyTheme.type.s12.colored(c.mutedDim)) }
            OutlineAction(text.next, null, onNext)
        }
    }
}

@Composable
private fun Arrow(pointsUp: Boolean) {
    val fill = PennyTheme.colors.surfaceRaised
    Canvas(Modifier.size(ARROW_W, ARROW_H)) {
        val p = Path().apply {
            if (pointsUp) {
                moveTo(0f, size.height)
                lineTo(size.width / 2, 0f)
                lineTo(size.width, size.height)
            } else {
                moveTo(0f, 0f)
                lineTo(size.width / 2, size.height)
                lineTo(size.width, 0f)
            }
            close()
        }
        drawPath(p, fill)
    }
}

/** Places the bubble (first child) next to [spot] inside the screen's side gutters, and the arrow (second child) between them. */
@Composable
private fun TooltipLayout(spot: Rect, content: @Composable (below: Boolean) -> Unit) {
    val density = LocalDensity.current
    val gutter = with(density) { PennyTheme.spacing.screen.roundToPx() }
    val gap = with(density) { ARROW_H.roundToPx() }
    val maxWidth = with(density) { BUBBLE_MAX.roundToPx() }
    var below by remember { mutableStateOf(true) }
    Layout(content = { content(below) }, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val bubble = measurables[0].measure(Constraints(maxWidth = minOf(w - 2 * gutter, maxWidth)))
        val arrow = measurables[1].measure(Constraints())
        val fitsBelow = spot.bottom + gap + bubble.height + gutter <= h
        if (fitsBelow != below) below = fitsBelow
        val x = (spot.center.x - bubble.width / 2f).roundToInt().coerceIn(gutter, maxOf(gutter, w - gutter - bubble.width))
        val y = if (fitsBelow) (spot.bottom + gap).roundToInt() else (spot.top - gap - bubble.height).roundToInt().coerceAtLeast(0)
        val ax = (spot.center.x - arrow.width / 2f).roundToInt().coerceIn(x + gutter, maxOf(x + gutter, x + bubble.width - gutter - arrow.width))
        val ay = if (fitsBelow) y - arrow.height + 1 else y + bubble.height - 1
        layout(w, h) {
            bubble.place(x, y)
            arrow.place(ax, ay)
        }
    }
}

private val SPOT_PADDING = 6.dp
private val RING = 2.dp
private val ARROW_W = 18.dp
private val ARROW_H = 9.dp
private val BUBBLE_MAX = 340.dp
