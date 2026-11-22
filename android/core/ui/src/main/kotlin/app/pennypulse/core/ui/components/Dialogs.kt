package app.pennypulse.core.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.HairlineWidth
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.heading
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder

private const val BADGE_TINT = 0.15f

/**
 * The comp's `.dlgov` + `.dlg` (P7): the `.55` scrim, 14dp of margin, and a `surface` card with a 0.5px line, radius 18 and 16dp
 * of padding. [centered] is the delete confirmation; the editors sit 64dp below the top. The whole overlay is lifted by the
 * keyboard (`imePadding`) and the card scrolls, so the keyboard never covers a field or the Save button (P7 §0.3.2). A tap on the
 * scrim or back closes it; TalkBack announces [title] as the pane.
 */
@Composable
fun PennyDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    centered: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    TourBlocker()
    BackHandler(onBack = onDismiss)
    val c = PennyTheme.colors
    val dismissLabel = stringResource(R.string.ui_dismiss)
    val shape = RoundedCornerShape(PennyTheme.radii.r18)
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(c.scrim).clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ).semantics { contentDescription = dismissLabel },
        )
        Box(
            Modifier.fillMaxSize().imePadding().padding(
                start = PennyTheme.spacing.s14,
                end = PennyTheme.spacing.s14,
                bottom = PennyTheme.spacing.s14,
                top = if (centered) PennyTheme.spacing.s14 else top + DIALOG_TOP,
            ),
            contentAlignment = if (centered) Alignment.Center else Alignment.TopCenter,
        ) {
            Column(
                modifier
                    .fillMaxWidth()
                    .semantics { paneTitle = title }
                    .shadow(PennyTheme.spacing.s9, shape, ambientColor = c.shadow, spotColor = c.shadow)
                    .background(c.surface, shape)
                    .pennyBorder(c.hairline, shape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                    .verticalScroll(rememberScrollState())
                    .padding(PennyTheme.spacing.s16),
                content = content,
            )
        }
    }
}

/** `.dlgov{padding-top:64px}`: how far below the status bar an editor dialog starts. */
private val DIALOG_TOP = 64.dp

/** `dlgHead`: an optional leading tile, the title (16sp heading face) over an optional 11sp subtitle, and a 32dp close button. */
@Composable
fun DialogHeader(
    title: String,
    onClose: () -> Unit,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val c = PennyTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(bottom = PennyTheme.spacing.s16),
        verticalAlignment = if (leading != null) Alignment.CenterVertically else Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(if (leading != null) PennyTheme.spacing.s11 else PennyTheme.spacing.s10),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            BasicText(
                title,
                style = PennyTheme.type.s16.medium().heading(PennyTheme.type.headingFamily).copy(letterSpacing = TITLE_TRACKING.em),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                BasicText(
                    subtitle,
                    style = PennyTheme.type.s11.colored(c.muted).leading(SUB_LEADING),
                    modifier = Modifier.padding(top = PennyTheme.spacing.s3),
                )
            }
        }
        // `.iconbtn` at 32dp with `margin:-6px -6px 0 0`; its 48dp touch target overflows.
        Box(Modifier.size(32.dp).offset(x = 6.dp, y = (-6).dp), contentAlignment = Alignment.Center) {
            Box(Modifier.requiredSize(48.dp).clickable(role = Role.Button, onClick = onClose), contentAlignment = Alignment.Center) {
                TablerIcon("x", size = 17.dp, tint = c.muted, contentDescription = stringResource(R.string.ui_dismiss))
            }
        }
    }
}

private const val TITLE_TRACKING = -0.01f
private const val SUB_LEADING = 1.45f

/** `.fl`: 10sp uppercase, .08em, `muted`, 7dp above its field. */
@Composable
fun DialogLabel(text: String, modifier: Modifier = Modifier) {
    BasicText(
        text.uppercase(java.util.Locale.ROOT),
        style = PennyTheme.type.s10.copy(letterSpacing = LABEL_TRACKING.em).colored(PennyTheme.colors.muted),
        modifier = modifier.padding(bottom = PennyTheme.spacing.s7),
    )
}

private const val LABEL_TRACKING = 0.08f

/**
 * The dialog inputs: `.inp` (plain, 14.5sp), `.amtbox` ([prefix] "₹", 18sp tabular) and `.searchbox` ([glyph] "search", 13sp). `bg` fill,
 * 0.5px line that turns `accent` on focus, radius 11, at least 48dp tall (S-NF-3). [focusRequester] lets a dialog autofocus it.
 */
@Composable
fun DialogInput(
    value: String,
    onValueChange: (String) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    prefix: String? = null,
    glyph: String? = null,
    focusRequester: FocusRequester? = null,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val style = when {
        prefix != null -> PennyTheme.type.s18
        glyph != null -> PennyTheme.type.s13
        else -> PennyTheme.type.s145
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(c.ink),
        interactionSource = interaction,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier.fillMaxWidth().then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
            .semantics { this.contentDescription = contentDescription },
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).background(c.bg, shape).pennyBorder(if (focused) c.accent else c.hairline, shape)
                    .padding(horizontal = if (glyph != null) PennyTheme.spacing.s11 else PennyTheme.spacing.s12),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (glyph != null) PennyTheme.spacing.s8 else PennyTheme.spacing.s6),
            ) {
                if (glyph != null) TablerIcon(glyph, size = 15.dp, tint = c.mutedDim)
                if (prefix != null) BasicText(prefix, style = PennyTheme.type.s17.colored(c.muted))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) BasicText(placeholder, style = style.colored(c.mutedDim), maxLines = 1)
                    inner()
                }
            }
        },
    )
}

/** `.pickrow`: a choice in a picker dialog. `bg`, 0.5px line (accent and a second inner line when chosen), radius 11. */
@Composable
fun PickRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    trailingStyle: TextStyle? = null,
    leading: @Composable () -> Unit,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).background(c.bg, shape)
            .pennyBorder(if (selected) c.accent else c.hairline, shape)
            .then(if (selected) Modifier.border(HairlineWidth, c.accent, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s11),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
    ) {
        leading()
        BasicText(title, style = PennyTheme.type.s13, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailing != null) BasicText(trailing, style = trailingStyle ?: PennyTheme.type.s12.colored(c.muted))
    }
}

/** `.dashed`: "Add an account" / "New category" at the end of a picker. 0.5px dashed `muted` line, radius 11, plus glyph, 12.5sp ink. */
@Composable
fun DashedRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val radius = PennyTheme.radii.r11
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(radius)).clickable(role = Role.Button, onClick = onClick)
            .drawBehind {
                val w = HairlineWidth.toPx().coerceAtLeast(1f)
                drawRoundRect(
                    c.muted,
                    topLeft = Offset(w / 2, w / 2),
                    size = Size(size.width - w, size.height - w),
                    cornerRadius = CornerRadius(radius.toPx()),
                    style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH.dp.toPx(), DASH.dp.toPx()))),
                )
            }
            .padding(PennyTheme.spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9),
    ) {
        TablerIcon("plus", size = 16.dp, tint = c.ink)
        BasicText(text, style = PennyTheme.type.s125)
    }
}

private const val DASH = 3

/** `.chip` (11sp, radius 9, 32dp) as used for buckets and leftovers; [upper] is the leftovers chips' uppercase .05em. */
@Composable
fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, upper: Boolean = false) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r9)
    val shown = if (upper) text.uppercase(java.util.Locale.ROOT) else text
    // The visible chip is 32dp tall like the comp's and sets the layout. A transparent 48x48dp-minimum touch target sits over it and
    // overflows, so a short label ("All", 36dp wide) still gets a full target without moving anything (S-NF-3, P8 part A).
    Box(modifier.height(32.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.height(32.dp).background(if (selected) c.accent else Color.Transparent, shape)
                .pennyBorder(if (selected) c.accent else c.hairline, shape).padding(horizontal = PennyTheme.spacing.s11)
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                shown,
                style = PennyTheme.type.s11.copy(letterSpacing = if (upper) CHIP_TRACKING.em else 0.em).colored(if (selected) c.onAccent else c.muted),
                softWrap = false,
            )
        }
        Box(
            Modifier.matchParentSize().atLeastTouchSize()
                .clickable(role = Role.RadioButton, onClick = onClick)
                .semantics {
                    this.selected = selected
                    this.text = AnnotatedString(shown)
                },
        )
    }
}

private const val CHIP_TRACKING = 0.05f

/**
 * A chip that does something when tapped (`design/ai-trace` `.btnchip`): follow-ups and ask-back amounts under Penny's answer, "Yes"
 * and "No". 11.5sp `ink` on `surface`, hairline border, radius 9, 32dp tall with a 48dp touch target. [accent] colours the label.
 */
@Composable
fun ActionChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, accent: Boolean = false) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r9)
    Box(modifier.height(32.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.height(32.dp).background(c.surface, shape).pennyBorder(c.hairline, shape).padding(horizontal = PennyTheme.spacing.s10)
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            BasicText(text, style = PennyTheme.type.s115.colored(if (accent) c.accent else c.ink), softWrap = false)
        }
        Box(
            Modifier.matchParentSize().atLeastTouchSize().clickable(role = Role.Button, onClick = onClick).semantics {
                this.text = AnnotatedString(text)
            },
        )
    }
}

/** Grows a node to at least 48x48dp around its own centre while reporting its original size, so nothing around it moves. */
private fun Modifier.atLeastTouchSize(): Modifier =
    layout { measurable, constraints ->
        val min = 48.dp.roundToPx()
        val width = maxOf(constraints.maxWidth, min)
        val height = maxOf(constraints.maxHeight, min)
        val placeable = measurable.measure(Constraints.fixed(width, height))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place((constraints.maxWidth - width) / 2, (constraints.maxHeight - height) / 2)
        }
    }

/** `.flexbox` x5: flexibility 1-5 as equal boxes, 6dp apart, the chosen one filled `accent`. */
@Composable
fun FlexBoxes(value: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r10)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
        for (n in 1..5) {
            val on = value == n
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).background(if (on) c.accent else c.bg, shape).pennyBorder(if (on) c.accent else c.hairline, shape)
                    .clickable(role = Role.RadioButton) { onSelect(n) }.semantics { selected = on },
                contentAlignment = Alignment.Center,
            ) { BasicText(n.toString(), style = PennyTheme.type.s13.colored(if (on) c.onAccent else c.muted)) }
        }
    }
}

/** `.emptybox`: a dashed 0.5px `line`, radius 13, centred 11.5sp `muted` at 1.5 line height. */
@Composable
fun EmptyBox(text: String, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val radius = PennyTheme.radii.r13
    Box(
        modifier.fillMaxWidth().drawBehind {
            val w = HairlineWidth.toPx().coerceAtLeast(1f)
            drawRoundRect(
                c.hairline,
                topLeft = Offset(w / 2, w / 2),
                size = Size(size.width - w, size.height - w),
                cornerRadius = CornerRadius(radius.toPx()),
                style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH.dp.toPx(), DASH.dp.toPx()))),
            )
        }.padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s16),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = PennyTheme.type.s115.colored(c.muted).leading(EMPTY_LEADING).copy(textAlign = TextAlign.Center))
    }
}

private const val EMPTY_LEADING = 1.5f

/** `.errline`: 11sp `bad`, 8dp above. */
@Composable
fun ErrorLine(text: String, modifier: Modifier = Modifier) {
    BasicText(
        text,
        style = PennyTheme.type.s11.colored(PennyTheme.colors.bad),
        modifier = modifier.padding(top = PennyTheme.spacing.s8).semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/**
 * `@keyframes shake` (300ms, -5 / +5 / 0dp sideways): plays once each time [trigger] changes to a value above 0. A required field
 * left empty on Save shakes with it (P7 §0.2.6).
 */
fun Modifier.shake(trigger: Int): Modifier = composed {
    val offset = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger > 0) {
            offset.animateTo(
                0f,
                keyframes {
                    durationMillis = SHAKE_MS
                    0f at 0
                    -SHAKE_DP at SHAKE_MS / 4
                    SHAKE_DP at SHAKE_MS * 3 / 4
                    0f at SHAKE_MS
                },
            )
        }
    }
    graphicsLayer { translationX = offset.value * density }
}

private const val SHAKE_MS = 300
private const val SHAKE_DP = 5f

/**
 * A yes/no question in a [PennyDialog]: a tinted badge, the question, one line naming what it acts on, then a quiet [no] and a
 * filled [yes]. [danger] paints the badge and "yes" in `bad` (the delete confirmation).
 */
@Composable
fun PennyConfirmDialog(
    glyph: String,
    title: String,
    summary: String,
    no: String,
    yes: String,
    onNo: () -> Unit,
    onYes: () -> Unit,
    danger: Boolean = true,
) {
    val c = PennyTheme.colors
    val tone = if (danger) c.bad else c.accent
    PennyDialog(title, onNo, centered = true) {
        Column(
            Modifier.fillMaxWidth().padding(
                start = PennyTheme.spacing.s4,
                end = PennyTheme.spacing.s4,
                top = PennyTheme.spacing.s6,
                bottom = PennyTheme.spacing.s2,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(48.dp).background(tone.copy(alpha = BADGE_TINT), CircleShape), contentAlignment = Alignment.Center) {
                TablerIcon(glyph, size = 21.dp, tint = tone)
            }
            BasicText(
                title,
                style = PennyTheme.type.s16.medium().heading(PennyTheme.type.headingFamily).copy(textAlign = TextAlign.Center),
                modifier = Modifier.padding(top = PennyTheme.spacing.s12),
            )
            BasicText(
                summary,
                style = PennyTheme.type.s11.colored(c.muted).leading(1.45f).copy(textAlign = TextAlign.Center),
                modifier = Modifier.padding(top = PennyTheme.spacing.s7),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s18), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9)) {
            PennyButton(no, onNo, Modifier.weight(1f), style = ButtonStyle.Quiet, size = ButtonSize.Compact, radius = PennyTheme.radii.r11)
            PennyButton(
                yes,
                onYes,
                Modifier.weight(1f),
                style = if (danger) ButtonStyle.Danger else ButtonStyle.Primary,
                size = ButtonSize.Compact,
                radius = PennyTheme.radii.r11,
            )
        }
    }
}
