package app.pennypulse.core.ui.components

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.OrbPalette
import app.pennypulse.core.ui.theme.OrbPalettes
import app.pennypulse.core.ui.theme.PennyTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** What Penny's mark is doing: at rest, hearing the microphone, or working on an answer. */
enum class OrbState { REST, LISTENING, THINKING }

/**
 * The motion of "Penny AI CFO mark", frame by frame: the same speeds and blends as the design file. States blend over about half a
 * second. [form] runs 0 to 1 in one second while the body condenses from fog.
 */
internal class OrbMotion(forming: Boolean) {
    var clock = 0f
    var t = 0f
    var thinkT = 0f
    var vortex = 0f
    var form = if (forming) 0f else 1f
    var listen = 0f
    var think = 0f
    var level = 0f

    fun step(seconds: Float, state: OrbState, voice: Float, speed: Float) {
        val dt = seconds.coerceIn(0f, MAX_STEP)
        clock += dt * speed
        form = (form + dt).coerceAtMost(1f)
        val blend = 1f - exp(-dt * STATE_BLEND)
        listen += ((if (state == OrbState.LISTENING) 1f else 0f) - listen) * blend
        think += ((if (state == OrbState.THINKING) 1f else 0f) - think) * blend
        level += (voice.coerceIn(0f, 1f) - level) * (1f - exp(-dt * LEVEL_BLEND))
        t += dt * FLOW * (1f + LISTEN_FASTER * listen) * speed
        thinkT += dt * speed
        vortex += dt * VORTEX * think * speed
    }

    private companion object {
        const val MAX_STEP = 0.05f
        const val STATE_BLEND = 5f
        const val LEVEL_BLEND = 14f
        const val FLOW = 0.32f
        const val LISTEN_FASTER = 0.2f
        const val VORTEX = 1.1f
    }
}

/** The body fills this share of the square it is drawn in; the rest holds its glow and rings. */
private const val BODY_SHARE = 0.62f

/** At rest the motion is slow enough for half the frames, which saves the battery while it sits in a corner. */
private const val REST_FRAME = 1f / 31f
private const val REDUCED_SPEED = 0.33f
private const val NANOS = 1_000_000_000f

/**
 * Penny in a page's bottom-right corner: a tap opens Ask Penny. [formKey] changes each time the app comes to the front, so the mark
 * condenses from fog and settles to rest. [still] stops it while something covers the page.
 */
@Composable
fun PennyOrbButton(label: String, onClick: () -> Unit, formKey: Any, modifier: Modifier = Modifier, still: Boolean = false) {
    Box(
        modifier.size(ORB_BUTTON_TOUCH)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        PennyOrb(ORB_CORNER, still = still, formKey = formKey)
    }
}

/** The corner mark's body, inside a touch target as big as the + button. */
val ORB_CORNER = 46.dp
private val ORB_BUTTON_TOUCH = 50.dp

/**
 * Penny, the AI mark: [size] is the width of the glossy body; its glow spills outside without taking layout space. [still] draws it
 * at rest without moving. A new [formKey] makes it condense from fog again. [level] is the microphone's loudness while listening.
 * Decorative for TalkBack: whoever places it says what it means.
 */
@Composable
fun PennyOrb(
    size: Dp,
    modifier: Modifier = Modifier,
    state: OrbState = OrbState.REST,
    level: Float = 0f,
    still: Boolean = false,
    formKey: Any? = null,
) {
    val reduce = reduceMotion()
    val motion = remember(formKey) { OrbMotion(forming = formKey != null && !still && !reduce) }
    var frame by remember(formKey) { mutableLongStateOf(0L) }
    val voice by rememberUpdatedState(level)
    val doing by rememberUpdatedState(state)
    if (!still) {
        LaunchedEffect(motion) {
            var last = 0L
            while (true) {
                // An endless animation: tests and the system's animation switch treat it as one.
                withInfiniteAnimationFrameNanos { now ->
                    val seconds = if (last == 0L) 0f else (now - last) / NANOS
                    val resting = doing == OrbState.REST && motion.form >= 1f && motion.listen < 0.01f && motion.think < 0.01f
                    if (last == 0L || !resting || seconds >= REST_FRAME) {
                        motion.step(seconds, doing, voice, if (reduce) REDUCED_SPEED else 1f)
                        last = now
                        frame = now
                    }
                }
            }
        }
    }
    val painter = rememberOrbPainter(sampleFor(size))
    val palette = OrbPalettes.of(PennyTheme.colors.themeId)
    val dark = PennyTheme.colors.isDark
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.requiredSize(size / BODY_SHARE)) {
            frame // Read here, so each frame redraws without recomposing.
            painter.draw(this, motion, palette, dark)
        }
    }
}

internal fun interface OrbPainter {
    fun draw(scope: DrawScope, motion: OrbMotion, palette: OrbPalette, dark: Boolean)
}

/** A small mark reads a smaller copy of the picture: the shader has no mipmaps, so a large one would shimmer. */
private fun sampleFor(size: Dp): Int = when {
    size <= TINY -> 4
    size <= SMALL -> 2
    else -> 1
}

private val TINY = 32.dp
private val SMALL = 80.dp

/** The picture is decoded once for each size it is read at; there are three. */
private object OrbPictures {
    private val decoded = HashMap<Int, Bitmap?>()

    @Synchronized
    fun of(resources: Resources, sample: Int): Bitmap? = decoded.getOrPut(sample) {
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inSampleSize = sample
        }
        BitmapFactory.decodeResource(resources, R.drawable.penny_orb, options)
    }
}

@Composable
private fun rememberOrbPainter(sample: Int): OrbPainter {
    val resources = LocalContext.current.resources
    return remember(resources, sample) {
        val picture = OrbPictures.of(resources, sample)
        // Android 13 and newer run the design's own shader. Where it can't (older phones, test renderers), the picture moves instead.
        val shader = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && picture != null) {
            runCatching { ShaderPainter(picture) }.getOrNull()
        } else {
            null
        }
        shader ?: PicturePainter(picture?.asImageBitmap())
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class ShaderPainter(picture: Bitmap) : OrbPainter {
    private val shader = RuntimeShader(ORB_SHADER).apply {
        val texture = BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        texture.filterMode = BitmapShader.FILTER_MODE_LINEAR
        setInputShader("uTex", texture)
        setFloatUniform("uTexSize", picture.width.toFloat())
    }
    private val brush = ShaderBrush(shader)

    override fun draw(scope: DrawScope, motion: OrbMotion, palette: OrbPalette, dark: Boolean) = with(scope) {
        shader.setFloatUniform("uRes", size.width, size.height)
        shader.setFloatUniform("uClock", motion.clock)
        shader.setFloatUniform("uT", motion.t)
        shader.setFloatUniform("uForm", motion.form)
        shader.setFloatUniform("uListen", motion.listen)
        shader.setFloatUniform("uThink", motion.think)
        shader.setFloatUniform("uLevel", motion.level)
        shader.setFloatUniform("uThinkT", motion.thinkT)
        shader.setFloatUniform("uVortex", motion.vortex)
        shader.setFloatUniform("uDark", if (dark) 1f else 0f)
        shader.setFloatUniform("uRecolor", if (palette.recolor) 1f else 0f)
        color("uDeep", palette.deep)
        color("uMid", palette.mid)
        color("uVein", palette.vein)
        color("uBase", palette.base)
        color("uAura", palette.aura)
        color("uLight", palette.light)
        drawRect(brush)
    }

    private fun color(name: String, value: Color) = shader.setFloatUniform(name, value.red, value.green, value.blue)
}

/**
 * Without the shader: the design's picture, in its own colours, breathing and swaying; rings while listening and a few lights
 * circling while thinking.
 */
private class PicturePainter(private val picture: ImageBitmap?) : OrbPainter {
    override fun draw(scope: DrawScope, motion: OrbMotion, palette: OrbPalette, dark: Boolean) = with(scope) {
        val image = picture ?: return@with
        val formed = 1f - (1f - motion.form) * (1f - motion.form)
        val grow = formed * (1f + BREATH * sin(motion.t * 1.1f) + SWELL * motion.listen * motion.level)
        val side = (size.minDimension * PICTURE_SHARE * grow).roundToInt()
        if (motion.listen > 0.01f) {
            repeat(RINGS) { ring ->
                val phase = (motion.clock * RING_SPEED + ring / RINGS.toFloat()) % 1f
                drawCircle(
                    palette.vein.copy(alpha = (1f - phase) * motion.listen * (0.2f + 0.5f * motion.level)),
                    radius = size.minDimension * (RING_FROM + RING_SPREAD * phase),
                    style = Stroke(width = max(1f, size.minDimension / 90f)),
                )
            }
        }
        val twist = SWAY * sin(motion.t * 0.37f) + TWIST * motion.think * sin(motion.thinkT * 0.9f)
        rotate(twist) {
            drawImage(
                image,
                dstOffset = IntOffset(((size.width - side) / 2).roundToInt(), ((size.height - side) / 2).roundToInt()),
                dstSize = IntSize(side, side),
                alpha = formed,
            )
        }
        if (motion.think > 0.01f) {
            repeat(LIGHTS) { i ->
                val angle = motion.vortex * 1.6f + i * 2f * PI.toFloat() / LIGHTS
                val orbit = size.minDimension * LIGHT_ORBIT
                drawCircle(
                    palette.base.copy(alpha = motion.think),
                    radius = size.minDimension * LIGHT_SIZE,
                    center = Offset(center.x + orbit * cos(angle), center.y + orbit * sin(angle) * 0.85f),
                )
            }
        }
    }

    private companion object {
        const val PICTURE_SHARE = 0.72f
        const val BREATH = 0.012f
        const val SWELL = 0.06f
        const val SWAY = 2f
        const val TWIST = 14f
        const val RINGS = 3
        const val RING_SPEED = 0.6f
        const val RING_FROM = 0.33f
        const val RING_SPREAD = 0.12f
        const val LIGHTS = 5
        const val LIGHT_ORBIT = 0.2f
        const val LIGHT_SIZE = 0.012f
    }
}
