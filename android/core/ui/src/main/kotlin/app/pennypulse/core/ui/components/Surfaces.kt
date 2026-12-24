package app.pennypulse.core.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.AccentBorderWidth
import app.pennypulse.core.ui.theme.BorderSpace
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import kotlinx.coroutines.launch

/** Card: `surface` fill, 0.5px hairline, radius 14 (16 for the large ones). */
@Composable
fun PennyCard(
    modifier: Modifier = Modifier,
    radius: Dp = PennyTheme.radii.r14,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Box(modifier.background(PennyTheme.colors.surface, shape).pennyBorder(PennyTheme.colors.hairline, shape)) { content() }
}

/** One-pixel-half row divider (`border-top: 0.5px solid rgba(255,255,255,.06)`), optionally inset from the start. */
@Composable
fun RowDivider(
    modifier: Modifier = Modifier,
    inset: Dp = 0.dp,
    color: Color = PennyTheme.colors.divider,
) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = inset)
            .height(BorderSpace)
            .background(color),
    )
}

/** Rounded tile that holds a glyph: 36px / radius 11 in sheet headers; also used at other sizes by list rows. */
@Composable
fun IconTile(
    glyph: String,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    radius: Dp = PennyTheme.radii.r11,
    glyphSize: Dp = 18.dp,
    background: Color = PennyTheme.colors.surfaceRaised,
    tint: Color = PennyTheme.colors.mutedBright,
    contentDescription: String? = null,
    content: (@Composable () -> Unit)? = null,
) {
    Box(modifier.size(size).background(background, RoundedCornerShape(radius)), contentAlignment = Alignment.Center) {
        if (content != null) content() else TablerIcon(glyph, size = glyphSize, tint = tint, contentDescription = contentDescription)
    }
}

/**
 * Secondary is the outlined pair of a primary; Quiet is the dialog's "No" (`.btn-q`); Danger is a filled `bad` "Yes" (`.btn-danger`);
 * Outline is `.btn-o` ("+ New category": 1dp `accent` border, `accent` 13sp text, 12dp padding).
 */
enum class ButtonStyle { Primary, Secondary, Quiet, Danger, Outline }

/** Pages use 14px padding / 15sp (the + page save); sheets use 13px / 14sp (Save category, Save limit, Merge). */
enum class ButtonSize { Regular, Compact }

/** Full-width action button: ink fill / disabled `fillSubtle`; radius 10 (11 on the P7 surfaces), 14px padding, 15sp medium. */
@Composable
fun PennyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: ButtonStyle = ButtonStyle.Primary,
    size: ButtonSize = ButtonSize.Regular,
    radius: Dp = PennyTheme.radii.r10,
    glyph: String? = null,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(radius)
    val (bg, fg, border) =
        when {
            style == ButtonStyle.Secondary -> Triple(Color.Transparent, c.mutedBright, c.hairlineStrong)
            style == ButtonStyle.Quiet -> Triple(c.bg, c.ink, c.hairline)
            style == ButtonStyle.Danger -> Triple(c.bad, c.onBad, c.bad)
            style == ButtonStyle.Outline -> Triple(Color.Transparent, c.accent, c.accent)
            enabled -> Triple(c.ink, c.inkOnFill, c.ink)
            else -> Triple(c.fillSubtle, c.mutedDim, c.hairline)
        }
    val textStyle = (
        when {
            style == ButtonStyle.Outline -> PennyTheme.type.s13
            size == ButtonSize.Regular -> PennyTheme.type.s15
            else -> PennyTheme.type.s14
        }
        ).let {
        if (style == ButtonStyle.Quiet) it else it.medium()
    }.colored(fg)
    Row(
        modifier
            .heightIn(min = 48.dp) // S-NF-3: the comp's 43-46dp buttons are lifted to the 48dp minimum touch target
            .background(bg, shape)
            // The tap area comes BEFORE the hairline's own half-pixel padding, so it is the full 48dp and not 47.
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource =
                remember {
                    MutableInteractionSource()
                },
                indication = null,
                onClick = onClick,
            )
            .then(if (style == ButtonStyle.Outline) Modifier.border(AccentBorderWidth, border, shape) else Modifier.pennyBorder(border, shape))
            .padding(
                when {
                    style == ButtonStyle.Outline -> PennyTheme.spacing.s12
                    size == ButtonSize.Regular -> PennyTheme.spacing.s14
                    else -> PennyTheme.spacing.s13
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) TablerIcon(glyph, size = 16.dp, tint = fg)
        BasicText(text, style = textStyle)
    }
}

/** `.pillbtn` ("Set limit" on a not-budgeted row): 11sp medium `accent` on a 1dp `accent` border, radius 9; 48dp touch target overflows. */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r9)
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier.border(AccentBorderWidth, c.accent, shape).padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s7),
            contentAlignment = Alignment.Center,
        ) { BasicText(text, style = PennyTheme.type.s11.medium().colored(c.accent), softWrap = false) }
        Box(Modifier.matchParentSize().requiredHeight(48.dp).clickable(role = Role.Button, onClick = onClick))
    }
}

/** The comp's `.trashbtn`: a 50dp-wide outlined square holding one muted glyph, as tall as the button beside it. */
@Composable
fun OutlineIconButton(
    glyph: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    Box(
        modifier.width(50.dp).heightIn(min = 48.dp).pennyBorder(PennyTheme.colors.hairline, shape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { TablerIcon(glyph, size = 18.dp, tint = PennyTheme.colors.muted, contentDescription = contentDescription) }
}

/**
 * Classic is the sheet every screen had before P7. Grab and Full are the comp's `.sheet` / `.sheet.full` (P7): radius 20, a 38x4
 * handle, the `.55` scrim, back press and a downward drag of the handle (or of whatever the content marks with
 * [PennySheetScope.dragArea]) past [DISMISS_DRAG] or a fling dismiss it; a shorter drag snaps back.
 */
enum class SheetStyle { Classic, Grab, Full }

/**
 * The sheet's column. [dragArea] is what the content can attach the dismiss gesture to (the logger's top bar is part of its grab
 * area); [dismiss] closes the sheet the same way the scrim does, sliding it away first.
 */
interface PennySheetScope : ColumnScope {
    val dragArea: Modifier

    fun dismiss()
}

private class SheetScope(column: ColumnScope, override val dragArea: Modifier, private val onDismiss: () -> Unit) :
    PennySheetScope,
    ColumnScope by column {
    override fun dismiss() = onDismiss()
}

/** `.grab` in the comp: dragging further than this dismisses (`if(dy>100) onClose()`). */
val DISMISS_DRAG: Dp = 100.dp
private val FLING_VELOCITY: Dp = 1_000.dp // per second
private const val SHEET_SLIDE_MS = 220 // `.sheet{transition:transform .22s ease}`
private const val GRAB_MAX_HEIGHT = 0.92f
private const val CLASSIC_MAX_HEIGHT = 0.86f
const val SHEET_HANDLE_TAG = "sheet-handle"

/**
 * The bottom sheet of the comp. Classic: scrim `overlay`, panel `bg` with a 0.5px `hairlineStrong` top border, top radius 22, a 34x3
 * grab handle, content capped at 86% of the screen height. (The comp's 40px bottom radius belongs to its phone frame, not to the
 * sheet, so the panel runs square to the screen edge on a device.) See [SheetStyle] for the P7 styles.
 */
@Composable
fun PennySheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    style: SheetStyle = SheetStyle.Classic,
    header: (@Composable PennySheetScope.() -> Unit)? = null,
    content: @Composable PennySheetScope.() -> Unit,
) {
    if (style == SheetStyle.Classic) {
        ClassicSheet(onDismiss, modifier, content)
    } else {
        GrabSheet(onDismiss, modifier, style == SheetStyle.Full, header, content)
    }
}

@Composable
private fun ClassicSheet(onDismiss: () -> Unit, modifier: Modifier, content: @Composable PennySheetScope.() -> Unit) {
    TourBlocker()
    val c = PennyTheme.colors
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * CLASSIC_MAX_HEIGHT
    val dismissLabel = stringResource(R.string.ui_dismiss)
    val panelShape = RoundedCornerShape(topStart = PennyTheme.radii.r22, topEnd = PennyTheme.radii.r22)
    Box(
        Modifier.fillMaxSize().background(c.overlay).clickable(
            interactionSource =
            remember {
                MutableInteractionSource()
            },
            indication = null,
            onClick = onDismiss,
        ).semantics { contentDescription = dismissLabel },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .background(c.bg, panelShape)
                .pennyBorder(c.hairlineStrong, panelShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Top,
        ) {
            SheetHandle()
            SheetScope(this, Modifier, onDismiss).content()
        }
    }
}

@Composable
private fun GrabSheet(
    onDismiss: () -> Unit,
    modifier: Modifier,
    full: Boolean,
    header: (@Composable PennySheetScope.() -> Unit)?,
    content: @Composable PennySheetScope.() -> Unit,
) {
    TourBlocker()
    val c = PennyTheme.colors
    val density = LocalDensity.current
    val screen = LocalConfiguration.current.screenHeightDp.dp
    val scope = rememberCoroutineScope()
    // Starts below the screen and slides up, as the comp's `openOv` does.
    val offset = remember { Animatable(with(density) { screen.toPx() }) }
    var panelHeight by remember { mutableIntStateOf(0) }
    var leaving by remember { mutableStateOf(false) }
    val latestDismiss by rememberUpdatedState(onDismiss)
    val dismiss: () -> Unit = {
        if (!leaving) {
            leaving = true
            scope.launch {
                offset.animateTo(maxOf(panelHeight.toFloat(), offset.value), tween(SHEET_SLIDE_MS))
                latestDismiss()
            }
        }
    }
    LaunchedEffect(Unit) { offset.animateTo(0f, tween(SHEET_SLIDE_MS)) }
    BackHandler(onBack = dismiss)
    val threshold = with(density) { DISMISS_DRAG.toPx() }
    val fling = with(density) { FLING_VELOCITY.toPx() }
    val dragState = rememberDraggableState { delta -> scope.launch { offset.snapTo((offset.value + delta).coerceAtLeast(0f)) } }
    val dragArea = remember(dragState) {
        Modifier.draggable(
            dragState,
            Orientation.Vertical,
            onDragStopped = { velocity -> if (offset.value > threshold || velocity > fling) dismiss() else offset.animateTo(0f, tween(SHEET_SLIDE_MS)) },
        )
    }
    val dismissLabel = stringResource(R.string.ui_dismiss)
    val panelShape = RoundedCornerShape(topStart = PennyTheme.radii.r20, topEnd = PennyTheme.radii.r20)
    // `.sheet.full{top:20px}`: on a device the status bar is taller than 20dp, so the panel starts below whichever is larger.
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding().coerceAtLeast(PennyTheme.spacing.s20)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(c.scrim).clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = dismiss,
            ).semantics { contentDescription = dismissLabel },
        )
        Column(
            modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .then(if (full) Modifier.padding(top = top).fillMaxHeight() else Modifier.heightIn(max = screen * GRAB_MAX_HEIGHT))
                .onSizeChanged { panelHeight = it.height }
                .graphicsLayer { translationY = offset.value }
                .shadow(PennyTheme.spacing.s9, panelShape, ambientColor = c.shadow, spotColor = c.shadow)
                .background(c.bg, panelShape)
                .pennyBorder(c.hairline, panelShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                .then(if (full) Modifier else Modifier.verticalScroll(rememberScrollState())),
            verticalArrangement = Arrangement.Top,
        ) {
            val sheetScope = SheetScope(this, dragArea, dismiss)
            // The comp's `.grab`: the handle plus the [header] (the logger's top bar). The drag sits on this block, so a drag that starts
            // on a control in the header (a tab) still reaches it.
            Column(Modifier.fillMaxWidth().testTag(SHEET_HANDLE_TAG).then(dragArea)) {
                // `.handle{width:38px;height:4px;margin:8px auto 8px;background:var(--dim);opacity:.55}`, 20dp in the layout. Its spoken
                // "dismiss" node is 48dp tall (S-NF-3); it handles no touches itself, so overflowing the header steals nothing.
                Box(Modifier.fillMaxWidth().height(HANDLE_BAND), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.fillMaxWidth().requiredHeight(48.dp).semantics(mergeDescendants = true) {
                            contentDescription = dismissLabel
                            onClick(label = dismissLabel) {
                                dismiss()
                                true
                            }
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(width = 38.dp, height = 4.dp)
                                .background(c.mutedDim.copy(alpha = HANDLE_ALPHA), RoundedCornerShape(PennyTheme.radii.pill)),
                        )
                    }
                }
                header?.let { sheetScope.it() }
            }
            sheetScope.content()
        }
    }
}

private const val HANDLE_ALPHA = 0.55f
private val HANDLE_BAND = 20.dp

@Composable
fun SheetHandle() {
    Box(
        Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s16, bottom = PennyTheme.spacing.s12),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(
                    34.dp,
                ).size(width = 34.dp, height = 3.dp)
                .background(PennyTheme.colors.handle, RoundedCornerShape(PennyTheme.radii.pill)),
        )
    }
}

/** Header row of a sheet: icon tile, title (15sp medium) and a muted subtitle (11sp). */
@Composable
fun SheetHeader(
    glyph: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s20).padding(bottom = PennyTheme.spacing.s14),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
    ) {
        IconTile(glyph)
        Column(Modifier.weight(1f)) {
            BasicText(title, style = PennyTheme.type.s15.medium())
            BasicText(
                subtitle,
                style = PennyTheme.type.s11.colored(PennyTheme.colors.mutedDim),
                modifier = Modifier.padding(top = PennyTheme.spacing.s2),
            )
        }
    }
    RowDivider(color = PennyTheme.colors.dividerSoft)
}

/** The round "+" in the corner, where the buddy sits when there is nothing for it to read notes with. */
@Composable
fun PennyAddButton(description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    Box(
        modifier.padding(PennyTheme.spacing.s14).size(ADD_BUTTON).shadow(PennyTheme.spacing.s6, CircleShape, ambientColor = c.shadow, spotColor = c.shadow)
            .clip(CircleShape).background(c.accent).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { TablerIcon("plus", size = ADD_GLYPH, tint = c.onAccent) }
}

private val ADD_BUTTON = 52.dp
private val ADD_GLYPH = 24.dp
