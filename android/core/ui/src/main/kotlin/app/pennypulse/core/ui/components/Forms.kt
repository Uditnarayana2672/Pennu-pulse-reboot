package app.pennypulse.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.HairlineWidth
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.core.ui.theme.semibold
import app.pennypulse.domain.period.PeriodPlanner
import java.util.Locale

/** Section label above a field: 10.5px uppercase, .06em tracking, `mutedDim`. */
@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier, bottomSpace: Dp = PennyTheme.spacing.s7) {
    BasicText(text.uppercase(Locale.ROOT), style = PennyTheme.type.label, modifier = modifier.padding(bottom = bottomSpace))
}

/** The comp's text input: `surface` fill, 0.5px border, radius 10, 14sp. [padding] is 13 on pages and 11x12 in sheets. */
@Composable
fun PennyTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    textAlign: TextAlign = TextAlign.Start,
    contentDescription: String? = null,
    horizontalPadding: Dp = PennyTheme.spacing.s13,
    verticalPadding: Dp = PennyTheme.spacing.s13,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    textStyle: TextStyle = PennyTheme.type.s14,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r10)
    val a11y = contentDescription?.let { Modifier.semantics { this.contentDescription = it } } ?: Modifier
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        visualTransformation = visualTransformation,
        textStyle = textStyle.copy(textAlign = textAlign),
        cursorBrush = SolidColor(c.ink),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier.fillMaxWidth().then(a11y),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).background(c.surface, shape).pennyBorder(c.hairlineMedium, shape)
                    .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    BasicText(
                        placeholder,
                        style = textStyle.colored(c.mutedDim).copy(textAlign = textAlign),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                inner()
            }
        },
    )
}

/** Two- or three-way segmented control: Expense / Income (S-CA-1). */
@Composable
fun SegmentedTabs(labels: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val outer = RoundedCornerShape(PennyTheme.radii.r11)
    Row(
        modifier.fillMaxWidth().background(c.surface, outer).pennyBorder(c.hairline, outer).padding(PennyTheme.spacing.s3),
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s2),
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selectedIndex
            val shape = RoundedCornerShape(PennyTheme.radii.r9)
            Box(
                Modifier.weight(1f).padding(vertical = 0.dp)
                    .background(if (on) c.surfaceRaised else Color.Transparent, shape)
                    .clickable(
                        interactionSource = remember {
                            MutableInteractionSource()
                        },
                        indication = null,
                        role = Role.Tab,
                    ) { onSelect(i) }
                    .semantics { selected = on },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    label,
                    style = PennyTheme.type.s125.colored(if (on) c.ink else c.mutedDim),
                    modifier = Modifier.padding(vertical = PennyTheme.spacing.s8),
                )
            }
        }
    }
}

/** One cell of a 1..N choice row: flexibility 1-5 (S-CA-4) and the salary-date grid. */
@Composable
fun ChoiceCell(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 34.25.dp,
    radius: Dp = PennyTheme.radii.r9,
    description: String? = null,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(radius)
    Box(
        modifier.height(height)
            .background(if (selected) c.ink else c.surface, shape)
            .pennyBorder(c.hairline, shape)
            .clickable(
                interactionSource = remember {
                    MutableInteractionSource()
                },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics {
                this.selected = selected
                if (description != null) contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = PennyTheme.type.s125.colored(if (selected) c.inkOnFill else c.muted))
    }
}

/** Flexibility 1-5 as five equal cells with 5px gaps (comp `catFlexChoices`). */
@Composable
fun FlexibilityRow(value: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s5)) {
        for (n in 1..5) {
            ChoiceCell(n.toString(), selected = value == n, onClick = {
                onSelect(n)
            }, modifier = Modifier.weight(1f), description = "Flexibility $n of 5")
        }
    }
}

/**
 * The salary-date grid (S-ON-2, S-SE-2): 28 cells in 7 columns, radius 10, 6px gaps, then one full-width
 * "Last day of the month" cell that selects [PeriodPlanner.LAST_DAY].
 */
@Composable
fun SalaryDayGrid(
    selectedDay: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    cellHeight: Dp = 38.dp,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
        for (week in PeriodPlanner.SALARY_DAY_RANGE.chunked(7)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                for (day in week) {
                    ChoiceCell(
                        day.toString(),
                        selected = day == selectedDay,
                        onClick = { onSelect(day) },
                        modifier = Modifier.weight(1f),
                        height = cellHeight,
                        radius = PennyTheme.radii.r10,
                        description = stringResource(R.string.ui_salary_day, day),
                    )
                }
            }
        }
        ChoiceCell(
            stringResource(R.string.ui_salary_last_day),
            selected = selectedDay == PeriodPlanner.LAST_DAY,
            onClick = { onSelect(PeriodPlanner.LAST_DAY) },
            modifier = Modifier.fillMaxWidth(),
            height = cellHeight,
            radius = PennyTheme.radii.r10,
        )
    }
}

/** A selectable starter tile (onboarding step 2): radius 11, 11x12 padding, ink fill when chosen. [icon] receives the ink to draw with. */
@Composable
fun ChoiceTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (tint: Color) -> Unit,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    Row(
        modifier
            .background(if (selected) c.ink else c.surface, shape)
            .pennyBorder(if (selected) c.ink else c.hairline, shape)
            .clickable(
                interactionSource = remember {
                    MutableInteractionSource()
                },
                indication = null,
                role = Role.Checkbox,
                onClick = onClick,
            )
            .semantics { this.selected = selected }
            .padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s11),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
    ) {
        icon(if (selected) c.inkOnFill else c.ink)
        BasicText(label, style = PennyTheme.type.s125.medium().colored(if (selected) c.inkOnFill else c.ink))
    }
}

/**
 * Page header of the comp's `.topbar`: a `surface` bar with a hairline under it, a chevron back button (38dp, 48dp target),
 * the 17sp medium title in the theme's heading face, and trailing actions (New, Categories, Accounts, Settings).
 */
@Composable
fun PennyTopBar(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    PennyHeaderBar(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4)) {
            if (onBack != null) HeaderChevron("chevron-left", stringResource(R.string.ui_back), enabled = true, onClick = onBack)
            BasicText(
                title,
                style = PennyTheme.type.s17.semibold().copy(
                    fontWeight = FontWeight.Medium,
                    fontFamily = PennyTheme.type.headingFamily,
                    letterSpacing = (-0.01).em,
                ),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
            content = trailing,
        )
    }
}

/** "＋ New": the comp's solid accent button, 12sp medium, radius 9, 7/12 padding; the touch target is 48dp. */
@Composable
fun OutlineAction(text: String, glyph: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r9)
    Row(
        modifier.defaultMinSize(minHeight = 48.dp).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.background(c.accent, shape).padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s7),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s5),
        ) {
            if (glyph != null) TablerIcon(glyph, size = 14.dp, tint = c.onAccent)
            BasicText(text, style = PennyTheme.type.s12.medium().colored(c.onAccent))
        }
    }
}

/** Square icon button with a hairline border (the bell, 32px / radius 10). */
@Composable
fun SquareIconButton(glyph: String, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier, dot: Boolean = false) {
    val shape = RoundedCornerShape(PennyTheme.radii.r10)
    Box(modifier.size(48.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(32.dp).pennyBorder(PennyTheme.colors.hairline, shape), contentAlignment = Alignment.Center) {
            TablerIcon(glyph, size = 16.dp, contentDescription = contentDescription)
            if (dot) {
                Box(
                    Modifier.align(
                        Alignment.TopEnd,
                    ).padding(
                        top = 6.dp,
                        end = 7.dp,
                    ).size(5.dp).background(PennyTheme.colors.ink, RoundedCornerShape(PennyTheme.radii.pill)),
                )
            }
        }
    }
}

/** The comp's dashed "New …" button: 0.5px dashed hairline, radius 11, 12sp muted label with a plus, centred. */
@Composable
fun AddRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val radius = PennyTheme.radii.r11
    val shape = RoundedCornerShape(radius)
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).clickable(role = Role.Button, onClick = onClick)
            .drawBehind {
                val w = HairlineWidth.toPx().coerceAtLeast(1f)
                val dash = PathEffect.dashPathEffect(floatArrayOf(DASH.dp.toPx(), DASH.dp.toPx()))
                drawRoundRect(
                    c.hairline,
                    topLeft = Offset(w / 2, w / 2),
                    size = Size(size.width - w, size.height - w),
                    cornerRadius = CornerRadius(radius.toPx()),
                    style = Stroke(w, pathEffect = dash),
                )
            }
            .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6, Alignment.CenterHorizontally),
    ) {
        TablerIcon("plus", size = 14.dp, tint = c.muted)
        BasicText(text, style = PennyTheme.type.s12.colored(c.muted))
    }
}

private const val DASH = 3

/** An on/off switch in the app's monochrome language: ink track when on, raised surface when off. 48dp touch target. */
@Composable
fun PennySwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, contentDescription: String? = null) {
    val c = PennyTheme.colors
    val track = RoundedCornerShape(PennyTheme.radii.pill)
    Box(
        modifier.size(width = 56.dp, height = 48.dp)
            .clickable(
                interactionSource = remember {
                    MutableInteractionSource()
                },
                indication = null,
                role = Role.Switch,
            ) { onCheckedChange(!checked) }
            .semantics {
                this.selected = checked
                if (contentDescription != null) this.contentDescription = contentDescription
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(
                width = 40.dp,
                height = 24.dp,
            ).background(if (checked) c.ink else c.surfaceRaised, track).pennyBorder(if (checked) c.ink else c.hairlineMedium, track),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(
                Modifier.padding(
                    horizontal = 3.dp,
                ).size(18.dp).background(if (checked) c.inkOnFill else c.muted, RoundedCornerShape(PennyTheme.radii.pill)),
            )
        }
    }
}
