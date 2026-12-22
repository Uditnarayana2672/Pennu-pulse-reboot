package app.pennypulse.core.ui.components

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay

/*
 * Penny's buddy: the chubby fuzzy mascot from Charan's home wireframe (changes suggested by charan/mascot, Udit 19 Dec 2026). A port of
 * its canvas code: the body is shaded once per pixel into a bitmap, the face and the particles are drawn every frame. World units, y up,
 * the ground at -0.70; the body is 1.28 units wide.
 */

/** What the buddy can act out. */
enum class MascotReaction(internal val seconds: Float, internal val still: Float) {
    /** Money came in: coins rain on it, it bounces with closed happy eyes and sparkles. */
    HAPPY(5.0f, 4.9f),

    /** An expense within today's allowance: one coin flies off, a small wince. */
    SPEND(2.4f, 0.9f),

    /** Today's allowance is overspent: coins leave, it droops and a tear rolls. */
    SAD(5.6f, 5.2f),

    /** A big spend: coins pour out while it sways blissfully, hearts float, one peek of worry. */
    DELULU(6.0f, 2.0f),

    /** A tap. */
    POKE(1.6f, 0.7f),
}

/** The buddy's state, shared by whoever decides its mood (the app shell) and the drawing. */
@Stable
class MascotState {
    internal var playing: MascotReaction? by mutableStateOf(null)
    internal var playKey by mutableLongStateOf(0L)

    /** Today's allowance is overspent: the idle pose droops until it isn't. */
    var low: Boolean by mutableStateOf(false)

    fun react(reaction: MascotReaction) {
        playing = reaction
        playKey++
    }
}

/** The buddy's body width; the canvas around it leaves room for falling coins and floating signs. */
val MASCOT_BODY = 52.dp

/**
 * Penny's buddy in a page's corner. A tap plays a little poke and calls [onClick] (Ask Penny). [still] stops the animation while
 * something covers the page. Lilac on dark themes, peach on light ones (Udit, 19 Dec 2026).
 */
@Composable
fun PennyMascotButton(label: String, state: MascotState, onClick: () -> Unit, modifier: Modifier = Modifier, still: Boolean = false, body: Dp = MASCOT_BODY) {
    val unit = body / (2 * A0)
    Box(modifier.size(unit * CANVAS_W, unit * CANVAS_H)) {
        PennyMascot(state, still = still, body = body)
        // The tap lands on the body only, so the coins and signs around it never steal taps from the page.
        Box(
            Modifier
                .offset(x = unit * (OX_UNITS - A0), y = unit * (OY_UNITS - (GROUND + 2 * B)))
                .size(unit * 2 * A0, unit * 2 * B)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                    state.react(MascotReaction.POKE)
                    onClick()
                }
                .semantics { contentDescription = label },
        )
    }
}

/** What Penny is doing where it stands in for the AI: waiting, hearing you, or working on an answer. */
enum class PennyMood { REST, LISTENING, THINKING }

/**
 * Penny's buddy as the AI's mark (Udit, 22 Dec 2026: the one picture of Penny everywhere): in the chat, the voice screens and the note
 * box. [size] is the space it takes, its body filling it; coins and signs may spill over. Listening, a ring breathes with [level];
 * thinking, it rocks from side to side. Decorative for TalkBack.
 */
@Composable
fun PennyMark(size: Dp, modifier: Modifier = Modifier, mood: PennyMood = PennyMood.REST, level: Float = 0f, still: Boolean = false) {
    val c = PennyTheme.colors
    val state = remember { MascotState() }
    val moving = !still && !reduceMotion()
    val voice by animateFloatAsState(if (mood == PennyMood.LISTENING) level.coerceIn(0f, 1f) else 0f, label = "voice")
    val rock = if (moving && mood == PennyMood.THINKING) {
        rememberInfiniteTransition(
            label = "rock",
        ).animateFloat(-ROCK_DEG, ROCK_DEG, infiniteRepeatable(tween(ROCK_MS), RepeatMode.Reverse), label = "rock").value
    } else {
        0f
    }
    val body = size * MARK_BODY
    val unit = body / (2 * A0)
    Box(
        modifier.size(size).drawBehind {
            if (mood != PennyMood.LISTENING) return@drawBehind
            val r = this.size.minDimension / 2
            drawCircle(c.accent.copy(alpha = RING_ALPHA), r * (1f + RING_GROW * voice))
        },
        contentAlignment = Alignment.TopStart,
    ) {
        PennyMascot(
            state,
            Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                .offset(x = size / 2 - unit * OX_UNITS, y = size / 2 - unit * (OY_UNITS - GROUND - B))
                .graphicsLayer {
                    rotationZ = rock
                    scaleX = 1f + VOICE_GROW * voice
                    scaleY = 1f + VOICE_GROW * voice
                },
            still = !moving,
            body = body,
        )
    }
}

private const val MARK_BODY = 0.94f
private const val ROCK_DEG = 7f
private const val ROCK_MS = 520
private const val RING_ALPHA = 0.16f
private const val RING_GROW = 0.45f
private const val VOICE_GROW = 0.08f

/** The buddy alone, decorative for TalkBack. [body] is the body's width; the canvas around it is sized from it. */
@Composable
fun PennyMascot(state: MascotState, modifier: Modifier = Modifier, still: Boolean = false, body: Dp = MASCOT_BODY) {
    val reduce = reduceMotion()
    val dark = PennyTheme.colors.isDark
    val unitPx = with(LocalDensity.current) { (body / (2 * A0)).toPx() }
    val sprites = remember(dark, unitPx) { MascotSprites(if (dark) LILAC else PEACH, (unitPx * SPRITE_SHARPNESS).roundToInt().coerceAtLeast(MIN_PPU)) }
    val clock = remember { MascotClock() }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(state.playKey) {
        clock.reaction = state.playing
        clock.reactionTime = 0f
        // With motion reduced a reaction is one still frame, shown for a moment and then back to idle, as on Charan's page.
        if (reduce && state.playing != null) {
            delay(STILL_REACTION_MS)
            state.playing = null
        }
    }
    if (!still && !reduce) {
        LaunchedEffect(Unit) {
            var last = 0L
            while (true) {
                withInfiniteAnimationFrameNanos { now ->
                    val dt = if (last == 0L) 0f else ((now - last) / NANOS).coerceIn(0f, MAX_STEP)
                    // Idle is slow: half the frames are enough there, which spares the battery while it sits in a corner.
                    if (last == 0L || clock.reaction != null || dt >= IDLE_FRAME) {
                        clock.step(dt, state.low)
                        last = now
                        frame = now
                    }
                }
            }
        }
    }
    val unit = body / (2 * A0)
    Canvas(modifier.size(unit * CANVAS_W, unit * CANVAS_H)) {
        frame // Read here, so each frame redraws without recomposing.
        val s = if (still || reduce) stillPose(state.playing, state.low) else clock.pose()
        drawIntoCanvas { c ->
            val canvas = c.nativeCanvas
            canvas.save()
            canvas.translate(OX_UNITS * unitPx, OY_UNITS * unitPx)
            canvas.scale(unitPx, -unitPx)
            MascotPainter.draw(canvas, s, sprites)
            canvas.restore()
        }
    }
}

/** Time and the reaction playing, advanced each frame; poses are worked out from them. */
private class MascotClock {
    var t = 0f
    var reaction: MascotReaction? = null
    var reactionTime = 0f
    private var low = 0f
    private var lowTarget = 0f

    fun step(dt: Float, isLow: Boolean) {
        t += dt
        lowTarget = if (isLow) 1f else 0f
        low += (lowTarget - low) * min(1f, dt * LOW_EASE)
        reaction?.let {
            reactionTime += dt
            if (reactionTime >= it.seconds) reaction = null
        }
    }

    fun pose(): Pose {
        val r = reaction ?: return Poses.idle(t, low)
        val s = Poses.of(r, reactionTime)
        val w = max(1 - sstep(0f, 0.2f, reactionTime), sstep(r.seconds - 0.45f, r.seconds, reactionTime))
        if (w > 0) s.mix(Poses.idle(t, low), w)
        return s
    }
}

/** Not moving: one telling frame of the reaction, else the idle pose. */
private fun stillPose(reaction: MascotReaction?, low: Boolean): Pose = reaction?.let { Poses.of(it, it.still) } ?: Poses.idle(0f, if (low) 1f else 0f)

internal sealed interface Particle {
    data class Coin(val x: Float, val y: Float, val r: Float, val spin: Float) : Particle
    data class Spark(val x: Float, val y: Float, val r: Float, val a: Float, val color: Int) : Particle
    data class Heart(val x: Float, val y: Float, val r: Float, val a: Float, val color: Int) : Particle
    data class Tear(val x: Float, val y: Float, val r: Float, val a: Float) : Particle
    data class Sign(val x: Float, val y: Float, val r: Float, val plus: Boolean, val a: Float, val color: Int) : Particle
}

/** One frame of the buddy: body squash, gaze, eyes, mouth, and the particles behind and in front of it. */
internal class Pose(val t: Float) {
    private val br = sin(2 * PI.toFloat() * t / BREATH)
    var x = 0f
    var jump = 0f
    var sx = 1 - 0.008f * br
    var sy = 1 + 0.014f * br
    var rot = 0f
    var sad = 0f
    var lx = 0f
    var ly = 0f
    var openL = 1f
    var openR = 1f
    var happyL = 0f
    var happyR = 0f
    var sadeye = 0f
    var star = 0f
    var lid = 0f
    var blush = 0.6f
    var smile = 0.5f
    var mopen = 0f
    var oh = 0f
    var mw = 0.085f
    var wob = 0f
    var brow = 0f
    var browtilt = 0f
    val back = mutableListOf<Particle>()
    val front = mutableListOf<Particle>()

    /** Eases every number towards [o] by [w], as the wireframe does at a reaction's start and end. */
    fun mix(o: Pose, w: Float) {
        fun m(a: Float, b: Float) = a + (b - a) * w
        x = m(x, o.x)
        jump = m(jump, o.jump)
        sx = m(sx, o.sx)
        sy = m(sy, o.sy)
        rot = m(rot, o.rot)
        sad = m(sad, o.sad)
        lx = m(lx, o.lx)
        ly = m(ly, o.ly)
        openL = m(openL, o.openL)
        openR = m(openR, o.openR)
        happyL = m(happyL, o.happyL)
        happyR = m(happyR, o.happyR)
        sadeye = m(sadeye, o.sadeye)
        star = m(star, o.star)
        lid = m(lid, o.lid)
        blush = m(blush, o.blush)
        smile = m(smile, o.smile)
        mopen = m(mopen, o.mopen)
        oh = m(oh, o.oh)
        mw = m(mw, o.mw)
        wob = m(wob, o.wob)
        brow = m(brow, o.brow)
        browtilt = m(browtilt, o.browtilt)
    }

    /** A point on the body (body-local units) in world units, for tears that follow the face. */
    fun toWorld(xl: Float, yl: Float): Pair<Float, Float> {
        val c = cos(rot)
        val sn = sin(rot)
        val vx = xl * sx
        val vy = (yl + B) * sy
        return (x + vx * c - vy * sn) to (GROUND + jump + vx * sn + vy * c)
    }
}

/** The wireframe's scenes, frame by frame (render_mascot.py and the page's buddy share them). */
internal object Poses {
    fun of(r: MascotReaction, t: Float): Pose = when (r) {
        MascotReaction.HAPPY -> happy(t)
        MascotReaction.SPEND -> spend(t)
        MascotReaction.SAD -> sad(t)
        MascotReaction.DELULU -> delulu(t)
        MascotReaction.POKE -> poke(t)
    }

    fun idle(t: Float, low: Float): Pose {
        val s = Pose(t)
        val u = t % IDLE_LOOP
        s.lid = 0.42f * (1 - low) + 0.15f * low
        s.lx = kf(u, floatArrayOf(0.8f, 0f, 1.1f, -0.9f, 1.8f, -0.9f, 2.2f, 0.9f, 2.9f, 0.9f, 3.3f, 0f, 8f, 0f))
        val o = blink(u, 0.5f, 3.6f, 6.2f)
        s.openL = o
        s.openR = o
        s.smile = 0.45f - 0.95f * low
        s.rot = 0.025f * sin(2 * PI.toFloat() * t / 4)
        s.sad = 0.8f * low
        s.sadeye = 0.7f * low
        s.brow = low
        s.browtilt = 0.8f
        s.blush = 0.6f - 0.25f * low
        s.wob = 0.4f * low
        s.sy *= 1 - 0.06f * low
        s.sx *= 1 + 0.04f * low
        return s
    }

    fun happy(t: Float): Pose {
        val s = Pose(t)
        val y0 = SKY + 0.1f
        listOf(0.9f to -0.10f, 1.15f to 0.12f, 1.4f to -0.02f, 1.65f to 0.09f, 1.9f to -0.06f).forEach { (td, x0) ->
            val u = (t - td) / 0.45f
            if (u >= 0 && u < 1.3f) s.back += Particle.Coin(x0, y0 - (y0 - (TOP - 0.12f)) * u * u, 0.085f, t * 9 + x0 * 30)
            val e = imp(t, td + 0.45f, 8f, 28f)
            s.sy -= 0.06f * e
            s.sx += 0.045f * e
        }
        s.ly = kf(t, floatArrayOf(0.7f, 0f, 1.0f, 0.9f, 2.0f, 0.9f, 2.3f, 0f))
        val wide = kf(t, floatArrayOf(0.8f, 1f, 1.0f, 1.2f, 2.1f, 1.2f, 2.3f, 1f)) * blink(t, 0.4f)
        s.openL = wide
        s.openR = wide
        s.oh = kf(t, floatArrayOf(0.9f, 0f, 1.1f, 0.8f, 2.1f, 0.8f, 2.3f, 0f))
        if (t >= 2.15f && t < 2.45f) {
            val q = sin(PI.toFloat() * (t - 2.15f) / 0.3f)
            s.sy -= 0.14f * q
            s.sx += 0.10f * q
        }
        listOf(Triple(2.45f, 0.5f, 0.30f), Triple(3.15f, 0.4f, 0.18f)).forEach { (t0, dur, hgt) ->
            if (t >= t0 && t < t0 + dur) {
                val u = (t - t0) / dur
                s.jump = hgt * 4 * u * (1 - u)
                s.sy += 0.09f * sin(PI.toFloat() * u)
                s.sx -= 0.05f * sin(PI.toFloat() * u)
            }
            val e = imp(t, t0 + dur, 9f, 26f)
            s.sy -= 0.10f * e
            s.sx += 0.07f * e
        }
        s.rot = 0.13f * sin(2 * PI.toFloat() * 2.0f * (t - 3.6f)) * sstep(3.6f, 3.8f, t) * (1 - sstep(4.4f, 4.8f, t))
        val hp = sstep(2.2f, 2.35f, t) * (1 - sstep(4.5f, 4.65f, t))
        s.happyL = hp
        s.happyR = hp
        s.mopen = 0.95f * sstep(2.25f, 2.45f, t) * (1 - sstep(4.45f, 4.7f, t))
        s.smile = 0.5f + 0.6f * sstep(4.4f, 4.7f, t)
        s.star = sstep(4.55f, 4.75f, t)
        s.blush = 0.6f + 0.4f * sstep(2.2f, 2.5f, t)
        listOf(2.5f, 3.2f, 3.9f).forEach { tb ->
            val age = (t - tb) / 0.8f
            if (age > 0 && age < 1) {
                for (i in 0 until 8) {
                    val ang = i * PI.toFloat() / 4 + tb
                    val rad = 0.62f + 0.36f * (1 - (1 - age).pow(2))
                    s.front += Particle.Spark(cos(ang) * rad, MID + 0.1f + sin(ang) * rad * 0.8f, 0.085f * sin(PI.toFloat() * age), 1f, GOLD)
                }
            }
        }
        listOf(2.4f to -0.86f, 2.9f to 0.84f, 3.4f to -0.74f, 3.9f to 0.76f).forEach { (ts, x0) ->
            val age = (t - ts) / 1.2f
            if (age > 0 && age < 1) s.front += Particle.Sign(x0, -0.25f + 0.7f * age, 0.07f, true, sin(PI.toFloat() * age), GREEN)
        }
        return s
    }

    fun sad(t: Float): Pose {
        val s = Pose(t)
        for (i in 0 until 6) {
            val te = 0.6f + i * 0.24f
            val u = (t - te) / 1.0f
            val side = if (i % 2 == 0) 1 else -1
            if (u >= 0 && u < 1) {
                s.back += Particle.Coin(
                    side * (0.05f + 0.75f * u.pow(1.3f)) + 0.04f * sin(u * 14 + i),
                    TOP - 0.10f + 1.25f * (1 - (1 - u).pow(2)),
                    0.08f * (1 - 0.3f * u),
                    t * 10 + i,
                )
            }
            s.sy -= 0.03f * imp(t, te, 10f, 30f)
        }
        listOf(0.9f to 0.82f, 1.4f to -0.84f, 1.9f to 0.74f, 2.4f to -0.76f).forEach { (ts, x0) ->
            val age = (t - ts) / 1.2f
            if (age > 0 && age < 1) s.front += Particle.Sign(x0, 0.6f * age, 0.07f, false, sin(PI.toFloat() * age), RED)
        }
        val watch = sstep(0.6f, 0.8f, t) * (1 - sstep(2.0f, 2.3f, t))
        val d = sstep(2.1f, 3.0f, t)
        s.ly = kf(t, floatArrayOf(0.5f, 0f, 0.8f, 0.9f, 2.1f, 0.9f, 2.6f, -0.6f, 6f, -0.6f))
        s.lx = 0.6f * sin((t - 0.6f) * 2.6f) * watch
        val o = (1 + 0.18f * watch) * (1 - 0.08f * d) * blink(t, 0.3f, 4.75f, w = 0.09f)
        s.openL = o
        s.openR = o
        s.oh = 0.7f * watch
        s.sy *= 1 - 0.11f * d
        s.sx *= 1 + 0.07f * d
        s.sad = d
        s.sadeye = d
        s.smile = 0.5f - 1.5f * d
        s.wob = d
        s.brow = sstep(0.8f, 1.1f, t)
        s.browtilt = 0.3f + 0.7f * d
        s.blush = 0.6f - 0.3f * d
        listOf(3.5f, 4.3f, 5.0f).forEach { ts -> if (t > ts) s.sy += 0.025f * exp(-(t - ts) * 7) * sin((t - ts) * 20) }
        listOf(-1 to 3.2f, 1 to 4.3f).forEach { (side, t0) ->
            val grow = sstep(t0, t0 + 0.6f, t)
            val fall = sstep(t0 + 0.6f, t0 + 1.3f, t)
            if (grow > 0 && fall < 1) {
                val (wx, wy) = s.toWorld(side * (0.27f + 0.04f * fall), 0.07f - 0.085f - 0.36f * fall * fall)
                s.front += Particle.Tear(wx, wy, 0.042f * grow, 1 - sstep(0.75f, 1.0f, fall))
            }
        }
        return s
    }

    fun delulu(t: Float): Pose {
        val s = Pose(t)
        for (i in 0 until 16) {
            val te = 0.5f + i * 0.3f
            val u = (t - te) / 0.8f
            val side = if (i % 2 == 1) 1 else -1
            if (u >= 0 &&
                u < 1
            ) {
                s.back += Particle.Coin(side * (0.05f + 0.95f * u) + 0.05f * sin(u * 12 + i), TOP - 0.10f + (1 - (1 - u).pow(2)), 0.075f, t * 12 + i)
            }
            s.sy -= 0.02f * imp(t, te, 10f, 30f)
        }
        val glance = sstep(0.45f, 0.6f, t) * (1 - sstep(0.9f, 1.05f, t))
        val bliss = sstep(0.95f, 1.1f, t)
        val peek = sstep(3.0f, 3.12f, t) * (1 - sstep(3.75f, 3.85f, t))
        val starp = sstep(4.6f, 4.8f, t)
        s.happyR = bliss * (1 - starp)
        s.happyL = bliss * (1 - peek) * (1 - starp)
        s.ly = 0.9f * glance + 0.8f * peek
        s.lx = -0.8f * peek
        s.oh = 0.6f * glance
        val o = 1 + 0.2f * glance
        val tw = if (t > 5.15f && t < 5.6f) 0.55f * abs(sin((t - 5.15f) * 38)) else 0f
        s.openR = o
        s.openL = o * (1 - tw)
        s.star = starp
        s.smile = 0.5f + 0.8f * bliss - 0.6f * peek
        s.mw = 0.085f * (1 + 0.45f * bliss)
        s.wob = peek + 0.25f * bliss
        s.rot = 0.09f * sin(2 * PI.toFloat() * 0.7f * (t - 1.0f)) * bliss * (1 - 0.7f * peek)
        s.jump = 0.02f * abs(sin(2 * PI.toFloat() * 1.4f * (t - 1.0f))) * bliss
        s.blush = 0.6f + 0.4f * bliss
        s.brow = peek
        s.browtilt = 0.8f
        listOf(1.8f, 3.9f).forEach { t0 ->
            val u = (t - t0) / 1.2f
            if (u > 0 && u < 1) {
                val (wx, wy) = s.toWorld(0.36f + 0.09f * u, 0.33f - 0.30f * u * u)
                s.front += Particle.Tear(wx, wy, 0.04f * sstep(0f, 0.2f, u), 1 - sstep(0.8f, 1.0f, u))
            }
        }
        var n = 0
        var ts = 1.2f
        while (ts < 5.2f) {
            val age = (t - ts) / 1.3f
            if (age > 0 && age < 1) {
                val side = if (n % 2 == 1) 1 else -1
                val x = side * (0.80f + 0.10f * sin(n * 2.1f)) + 0.04f * sin(age * 7 + n)
                val y = -0.35f + 0.95f * age
                val a = sin(PI.toFloat() * age)
                s.front += if (n % 3 == 2) Particle.Spark(x, y, 0.07f * a, 1f, GOLD) else Particle.Heart(x, y, 0.075f, a, PINK)
            }
            ts += 0.42f
            n++
        }
        return s
    }

    fun spend(t: Float): Pose {
        val s = Pose(t)
        val u = (t - 0.2f) / 0.9f
        if (u >= 0 && u < 1) s.back += Particle.Coin(0.05f + 0.7f * u.pow(1.3f), TOP - 0.10f + 1.2f * (1 - (1 - u).pow(2)), 0.08f * (1 - 0.3f * u), t * 10)
        s.sy -= 0.04f * imp(t, 0.2f, 10f, 30f)
        val w = sstep(0.15f, 0.35f, t) * (1 - sstep(1.2f, 1.6f, t))
        val age = (t - 0.4f) / 1.2f
        s.ly = 0.9f * w
        s.lx = 0.5f * w
        val o = (1 + 0.15f * w) * blink(t, 1.75f)
        s.openL = o
        s.openR = o
        s.oh = 0.6f * w
        s.brow = w
        s.browtilt = 0.4f
        s.smile = 0.5f - 0.6f * sstep(1.2f, 1.5f, t) * (1 - sstep(1.9f, 2.3f, t))
        if (age > 0 && age < 1) s.front += Particle.Sign(-0.8f, 0.1f + 0.5f * age, 0.07f, false, sin(PI.toFloat() * age), RED)
        return s
    }

    fun poke(t: Float): Pose {
        val s = Pose(t)
        val e = imp(t, 0.04f, 7f, 24f)
        val on = sstep(0f, 0.08f, t) * (1 - sstep(1.15f, 1.4f, t))
        s.sy -= 0.16f * e
        s.sx += 0.11f * e
        if (t >= 0.2f && t < 0.6f) {
            val u = (t - 0.2f) / 0.4f
            s.jump = 0.12f * 4 * u * (1 - u)
        }
        s.rot = 0.08f * sin(2 * PI.toFloat() * 3 * t) * on
        s.happyL = on
        s.happyR = on
        s.mopen = 0.6f * on
        s.blush = 0.6f + 0.4f * on
        val age = (t - 0.1f) / 1.2f
        if (age > 0 && age < 1) s.front += Particle.Heart(0.62f + 0.05f * sin(age * 8), 0.1f + 0.7f * age, 0.085f, sin(PI.toFloat() * age), PINK)
        return s
    }
}

/** The body's colours. Each is r, g, b in 0..1. */
internal class MascotPalette(val light: FloatArray, val shadow: FloatArray, val sheen: FloatArray, val muzzle: FloatArray)

private val LILAC = MascotPalette(
    floatArrayOf(0.80f, 0.70f, 1.00f),
    floatArrayOf(0.46f, 0.34f, 0.80f),
    floatArrayOf(0.96f, 0.90f, 1.0f),
    floatArrayOf(0.97f, 0.93f, 1.0f),
)
private val PEACH = MascotPalette(
    floatArrayOf(1.00f, 0.70f, 0.28f),
    floatArrayOf(0.86f, 0.36f, 0.10f),
    floatArrayOf(1.0f, 0.90f, 0.62f),
    floatArrayOf(1.0f, 0.93f, 0.74f),
)

/** The fuzzy body, shaded once: plain, and the greyer one a sad pose fades to. */
internal class MascotSprites(palette: MascotPalette, ppu: Int) {
    val plain: Bitmap = shade(palette, ppu, 0f)
    val sad: Bitmap = shade(palette, ppu, SAD_TINT)

    /** The 3×3 box average around (x, y), over the cells inside the grid: softens the body's height map before shading. */
    private fun blur3(z0: FloatArray, w: Int, h: Int, x: Int, y: Int): Float {
        var a = 0f
        var n = 0
        for (yy in max(y - 1, 0)..min(y + 1, h - 1)) {
            for (xx in max(x - 1, 0)..min(x + 1, w - 1)) {
                a += z0[yy * w + xx]
                n++
            }
        }
        return a / n
    }

    private fun shade(p: MascotPalette, ppu: Int, sadAmt: Float): Bitmap {
        val w = (2 * HW * ppu).roundToInt()
        val h = (2 * HH * ppu).roundToInt()
        val z0 = FloatArray(w * h)
        val z = FloatArray(w * h)
        val m = FloatArray(w * h)
        val nz = FloatArray(w * h)
        var seed = SEED
        for (i in nz.indices) {
            seed = seed * LCG_A + LCG_C
            nz[i] = (seed ushr 1).toFloat() / Int.MAX_VALUE.toFloat()
        }
        for (y in 0 until h) {
            for (x in 0 until w) {
                val xl = (x + 0.5f) / ppu - HW
                val yl = HH - (y + 0.5f) / ppu
                val aw = max(A0 * (1 - 0.13f * yl / B), 0.1f)
                val r = ((abs(xl) / aw).pow(2.5f) + (abs(yl) / B).pow(2.5f)).pow(0.4f)
                m[y * w + x] = 1 - r
                z0[y * w + x] = sqrt(max(0f, 1 - r * r))
            }
        }
        for (y in 0 until h) {
            for (x in 0 until w) z[y * w + x] = blur3(z0, w, h, x, y)
        }
        val k = 0.55f * ppu
        val px = IntArray(w * h)
        val col = FloatArray(3)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                val xl = (x + 0.5f) / ppu - HW
                val yl = HH - (y + 0.5f) / ppu
                val gx = (z[y * w + min(x + 1, w - 1)] - z[y * w + max(x - 1, 0)]) / 2
                val gy = (z[min(y + 1, h - 1) * w + x] - z[max(y - 1, 0) * w + x]) / 2
                val nx = -gx * k
                val ny = gy * k
                val inv = 1 / sqrt(nx * nx + ny * ny + 1)
                val diff = c01(0.5f + 0.5f * (nx * LIGHT_X + ny * LIGHT_Y + LIGHT_Z) * inv).pow(1.4f)
                val rim = (1 - inv).pow(2.2f)
                val n = nz[i]
                val grain = 1 + 0.045f * (n - 0.5f) * (1 + 1.5f * (1 - inv))
                val ao = 0.80f + 0.20f * c01((yl + B) / (0.5f * B))
                val mz = 0.55f * exp(-1.6f * ((xl / 0.30f).pow(2) + ((yl + 0.20f) / 0.20f).pow(2)))
                for (ch in 0..2) {
                    val v = (p.shadow[ch] + (p.light[ch] - p.shadow[ch]) * diff + rim * p.sheen[ch] * 0.32f) * grain * ao
                    col[ch] = v * (1 - mz) + p.muzzle[ch] * (0.78f + 0.22f * diff) * mz
                }
                if (sadAmt > 0) {
                    val gm = (col[0] + col[1] + col[2]) / 3
                    for (ch in 0..2) col[ch] += (gm * TINT[ch] - col[ch]) * sadAmt
                }
                val alpha = c01(m[i] * B / 0.018f + 0.5f + (n - 0.5f) * 0.35f)
                px[i] = (byte(alpha) shl 24) or (byte(col[0]) shl 16) or (byte(col[1]) shl 8) or byte(col[2])
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun byte(v: Float) = (c01(v) * 255 + 0.5f).toInt()
}

/** Draws a [Pose] on a canvas already set to world units, y up. */
private object MascotPainter {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val bitmap = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val rect = RectF()

    fun draw(c: android.graphics.Canvas, s: Pose, sprites: MascotSprites) {
        // The ground shadow, flatter as it jumps.
        val ss = max(0.4f, 1 - s.jump * 1.3f)
        c.save()
        c.translate(s.x, GROUND + 0.01f)
        c.scale(0.72f * ss * s.sx, 0.07f)
        fill.shader = RadialGradient(0f, 0f, 1f, argb(0.55f * ss, 0, 0, 0), argb(0f, 0, 0, 0), Shader.TileMode.CLAMP)
        oval(c, 0f, 0f, 1f, 1f, fill)
        fill.shader = null
        c.restore()
        s.back.forEach { particle(c, it) }
        c.save()
        c.translate(s.x, GROUND + s.jump)
        c.rotate(Math.toDegrees(s.rot.toDouble()).toFloat())
        c.scale(s.sx, s.sy)
        c.translate(0f, B)
        c.save()
        c.scale(1f, -1f)
        rect.set(-HW, -HH, HW, HH)
        bitmap.alpha = 255
        c.drawBitmap(sprites.plain, null, rect, bitmap)
        if (s.sad > 0.01f) {
            bitmap.alpha = (c01(s.sad) * 255).roundToInt()
            c.drawBitmap(sprites.sad, null, rect, bitmap)
        }
        c.restore()
        face(c, s)
        c.restore()
        s.front.forEach { particle(c, it) }
    }

    private fun face(c: android.graphics.Canvas, s: Pose) {
        val fx = s.lx * 0.035f
        val fy = s.ly * 0.03f
        for (sd in intArrayOf(-1, 1)) {
            c.save()
            c.translate(sd * 0.41f + fx, -0.10f + fy)
            c.scale(0.17f, 0.11f)
            fill.shader = RadialGradient(0f, 0f, 1f, argb(0.6f * c01(s.blush), 255, 105, 130), argb(0f, 255, 105, 130), Shader.TileMode.CLAMP)
            oval(c, 0f, 0f, 1f, 1f, fill)
            fill.shader = null
            c.restore()
        }
        eye(c, s, -1, s.openL, s.happyL, fx, fy)
        eye(c, s, 1, s.openR, s.happyR, fx, fy)
        if (s.brow > 0.02f) {
            stroke.color = DARK
            stroke.alpha = (c01(s.brow) * 255).roundToInt()
            stroke.strokeWidth = 0.026f * FS
            for (sd in intArrayOf(
                -1,
                1,
            )) {
                c.drawLine(sd * 0.20f + fx, 0.225f + fy + 0.035f * s.browtilt, sd * 0.34f + fx, 0.225f + fy - 0.035f * s.browtilt, stroke)
            }
        }
        val mx = fx
        val my = -0.17f + fy
        val mw = s.mw
        val h = 0.045f * s.smile
        val la = (1 - min(1f, s.mopen * 4)) * (1 - min(1f, s.oh * 3))
        if (la > 0.01f) {
            path.reset()
            for (i in 0..MOUTH_STEPS) {
                val x = -mw + 2 * mw * i / MOUTH_STEPS
                val y = -h + h * (x / mw).pow(2) + s.wob * 0.010f * sin(x * 75 + s.t * 11)
                if (i == 0) path.moveTo(mx + x, my + y) else path.lineTo(mx + x, my + y)
            }
            stroke.color = DARK
            stroke.alpha = (la * 255).roundToInt()
            stroke.strokeWidth = 0.028f * FS
            c.drawPath(path, stroke)
        }
        if (s.mopen > 0.02f) {
            val mwo = mw * (1 + 0.45f * s.mopen)
            val dp = 0.125f * s.mopen
            path.reset()
            path.moveTo(mx - mwo, my + 0.008f)
            path.lineTo(mx + mwo, my + 0.008f)
            path.quadTo(mx, my - 2 * dp, mx - mwo, my + 0.008f)
            path.close()
            c.save()
            fill.color = MAROON
            c.drawPath(path, fill)
            c.clipPath(path)
            fill.color = TONGUE
            oval(c, mx, my - dp * 0.95f, mwo * 0.55f, dp * 0.5f, fill)
            c.restore()
        }
        if (s.oh > 0.02f) {
            fill.color = MAROON
            oval(c, mx, my - 0.01f, 0.034f * min(1f, s.oh * 1.3f), 0.046f * s.oh, fill)
        }
    }

    private fun eye(c: android.graphics.Canvas, s: Pose, sd: Int, open: Float, hp: Float, fx: Float, fy: Float) {
        val ex = sd * 0.27f + fx
        val ey = 0.07f + fy
        val size = (1 + 0.28f * s.star) * FS
        val rx = 0.066f * size
        val ry = 0.082f * size * max(open, 0.08f)
        if (hp < 0.99f) {
            c.save()
            val a = 1 - hp
            val lid = max(s.lid, 0.30f * s.sadeye)
            if (lid > 0.001f) {
                val reach = rx * 1.6f
                fun ly(x: Float) = ey + ry * (1 - 2 * lid) - 0.75f * sd * x * s.sadeye
                path.reset()
                path.moveTo(ex - reach, ey - ry * 2)
                path.lineTo(ex + reach, ey - ry * 2)
                path.lineTo(ex + reach, ly(reach))
                path.lineTo(ex - reach, ly(-reach))
                path.close()
                c.clipPath(path)
            }
            fill.color = DARK
            fill.alpha = (a * 255).roundToInt()
            oval(c, ex, ey, rx, ry, fill)
            path.reset()
            rect.set(ex - rx, ey - ry, ex + rx, ey + ry)
            path.addOval(rect, Path.Direction.CW)
            c.clipPath(path)
            val wet = s.sadeye
            val wob = 0.004f * sin(s.t * 9) * wet
            val r1 = 0.30f * rx * (1 + 0.5f * s.star + 0.5f * wet)
            val r2 = 0.15f * rx * (1 + s.star + wet)
            fill.color = WHITE
            fill.alpha = (a * 255).roundToInt()
            oval(c, ex - 0.34f * rx - fx * 0.3f + wob, ey + 0.34f * ry, r1, r1, fill)
            fill.alpha = (a * 0.85f * 255).roundToInt()
            oval(c, ex + 0.32f * rx, ey - 0.34f * ry - wob, r2, r2, fill)
            if (s.star > 0.02f) {
                fill.color = STAR_EYE
                fill.alpha = (a * 0.9f * 255).roundToInt()
                star4(c, ex + 0.20f * rx, ey + 0.05f * ry, rx * 0.62f * s.star, fill)
            }
            fill.alpha = 255
            c.restore()
        }
        if (hp > 0.01f) {
            val w = 0.062f * FS
            path.reset()
            path.moveTo(ex - w, ey - 0.012f)
            path.quadTo(ex, ey + 0.052f * FS, ex + w, ey - 0.012f)
            stroke.color = DARK
            stroke.alpha = (hp * 255).roundToInt()
            stroke.strokeWidth = 0.034f * FS
            c.drawPath(path, stroke)
        }
    }

    private fun particle(c: android.graphics.Canvas, p: Particle) {
        when (p) {
            is Particle.Coin -> {
                val rx = p.r * max(0.3f, abs(cos(p.spin)))
                fill.color = COIN_EDGE
                oval(c, p.x, p.y, rx, p.r, fill)
                fill.color = COIN_FACE
                oval(c, p.x, p.y, rx * 0.8f, p.r * 0.8f, fill)
                stroke.color = COIN_RING
                stroke.strokeWidth = p.r * 0.12f
                rect.set(p.x - rx * 0.5f, p.y - p.r * 0.5f, p.x + rx * 0.5f, p.y + p.r * 0.5f)
                c.drawOval(rect, stroke)
                fill.color = COIN_SHINE
                oval(c, p.x - 0.32f * rx, p.y + 0.36f * p.r, 0.16f * rx, 0.16f * p.r, fill)
            }
            is Particle.Spark -> if (p.r > 0.004f) {
                fill.color = p.color
                fill.alpha = (c01(p.a) * 255).roundToInt()
                star4(c, p.x, p.y, p.r, fill)
            }
            is Particle.Heart -> {
                fill.color = p.color
                fill.alpha = (c01(p.a) * 255).roundToInt()
                val r = p.r
                path.reset()
                path.moveTo(p.x, p.y - r * 0.9f)
                path.cubicTo(p.x - r * 1.4f, p.y - r * 0.1f, p.x - r * 0.8f, p.y + r, p.x, p.y + r * 0.35f)
                path.cubicTo(p.x + r * 0.8f, p.y + r, p.x + r * 1.4f, p.y - r * 0.1f, p.x, p.y - r * 0.9f)
                c.drawPath(path, fill)
            }
            is Particle.Tear -> if (p.r > 0.003f) {
                val alpha = (c01(p.a) * 255).roundToInt()
                fill.color = TEAR
                fill.alpha = alpha
                oval(c, p.x, p.y, p.r, p.r, fill)
                path.reset()
                path.moveTo(p.x - p.r * 0.95f, p.y + p.r * 0.2f)
                path.lineTo(p.x, p.y + 2.4f * p.r)
                path.lineTo(p.x + p.r * 0.95f, p.y + p.r * 0.2f)
                c.drawPath(path, fill)
                fill.color = WHITE
                fill.alpha = alpha
                oval(c, p.x - 0.3f * p.r, p.y + 0.1f * p.r, 0.28f * p.r, 0.28f * p.r, fill)
            }
            is Particle.Sign -> {
                val alpha = (c01(p.a) * 255).roundToInt()
                fill.color = WHITE
                fill.alpha = alpha
                bars(c, p, 0.016f)
                fill.color = p.color
                fill.alpha = alpha
                bars(c, p, 0f)
            }
        }
        fill.alpha = 255
    }

    private fun bars(c: android.graphics.Canvas, p: Particle.Sign, e: Float) {
        c.drawRect(p.x - p.r - e, p.y - 0.3f * p.r - e, p.x + p.r + e, p.y + 0.3f * p.r + e, fill)
        if (p.plus) c.drawRect(p.x - 0.3f * p.r - e, p.y - p.r - e, p.x + 0.3f * p.r + e, p.y + p.r + e, fill)
    }

    private fun star4(c: android.graphics.Canvas, x: Float, y: Float, r: Float, paint: Paint) {
        val q = r * 0.14f
        path.reset()
        path.moveTo(x + r, y)
        path.quadTo(x + q, y + q, x, y + r)
        path.quadTo(x - q, y + q, x - r, y)
        path.quadTo(x - q, y - q, x, y - r)
        path.quadTo(x + q, y - q, x + r, y)
        path.close()
        c.drawPath(path, paint)
    }

    private fun oval(c: android.graphics.Canvas, x: Float, y: Float, rx: Float, ry: Float, paint: Paint) {
        rect.set(x - max(rx, EPS), y - max(ry, EPS), x + max(rx, EPS), y + max(ry, EPS))
        c.drawOval(rect, paint)
    }
}

private fun c01(v: Float) = v.coerceIn(0f, 1f)

private fun sstep(a: Float, b: Float, t: Float): Float {
    val u = c01((t - a) / (b - a))
    return u * u * (3 - 2 * u)
}

/** Keyframes as time, value pairs, eased between. */
private fun kf(t: Float, k: FloatArray): Float {
    if (t <= k[0]) return k[1]
    var i = 2
    while (i < k.size) {
        if (t <= k[i]) {
            var u = (t - k[i - 2]) / (k[i] - k[i - 2])
            u = u * u * (3 - 2 * u)
            return k[i - 1] + (k[i + 1] - k[i - 1]) * u
        }
        i += 2
    }
    return k[k.size - 1]
}

private fun blink(t: Float, vararg times: Float, w: Float = 0.07f): Float {
    var v = 1f
    for (tb in times) v = min(v, 1 - exp(-((t - tb) / w).pow(2)))
    return v
}

private fun imp(t: Float, t0: Float, decay: Float, freq: Float) = if (t < t0) 0f else exp(-(t - t0) * decay) * cos((t - t0) * freq)

private fun argb(a: Float, r: Int, g: Int, b: Int) = ((c01(a) * 255).roundToInt() shl 24) or (r shl 16) or (g shl 8) or b

private const val GROUND = -0.70f
private const val B = 0.55f
private const val A0 = 0.64f
private const val TOP = GROUND + 2 * B
private const val MID = GROUND + B
private const val HW = 0.80f
private const val HH = 0.64f

/** The wireframe's 132 × 150 canvas at 56 px a unit, in units, and where world (0, 0) sits in it. */
private const val CANVAS_W = 132f / 56f
private const val CANVAS_H = 150f / 56f
private const val OX_UNITS = CANVAS_W / 2
private const val OY_UNITS = (150f - 12f) / 56f + GROUND
private const val SKY = OY_UNITS
private const val FS = 1.15f
private const val BREATH = 2.6f
private const val IDLE_LOOP = 8f
private const val MOUTH_STEPS = 24
private const val EPS = 1e-4f
private const val LIGHT_X = -0.44f
private const val LIGHT_Y = 0.64f
private const val LIGHT_Z = 0.63f
private const val SAD_TINT = 0.45f
private val TINT = floatArrayOf(0.80f, 0.90f, 1.12f)
private const val SEED = 7
private const val LCG_A = 1664525
private const val LCG_C = 1013904223
private const val SPRITE_SHARPNESS = 1.25f
private const val MIN_PPU = 64
private const val LOW_EASE = 2.5f
private const val IDLE_FRAME = 1f / 31f
private const val MAX_STEP = 0.05f
private const val NANOS = 1_000_000_000f
private const val STILL_REACTION_MS = 2_500L

private const val DARK = 0xFF291717.toInt()
private const val MAROON = 0xFF5C1A21.toInt()
private const val TONGUE = 0xFFFF8090.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()
private const val STAR_EYE = 0xFFFFF7BF.toInt()
private const val TEAR = 0xFF80C7FF.toInt()
private const val COIN_EDGE = 0xFFCC8010.toInt()
private const val COIN_FACE = 0xFFFFD03A.toInt()
private const val COIN_RING = 0xFFD99414.toInt()
private const val COIN_SHINE = 0xCCFFFFE6.toInt()
private val GREEN = 0xFF38C773.toInt()
private val RED = 0xFFFF5C61.toInt()
private val GOLD = 0xFFFFF299.toInt()
private val PINK = 0xFFFF73A0.toInt()
