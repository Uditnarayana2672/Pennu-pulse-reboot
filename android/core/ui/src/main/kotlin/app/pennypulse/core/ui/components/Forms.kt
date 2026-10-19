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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.core.ui.theme.semibold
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

/** The 28-cell salary-date grid (S-ON-2, S-SE-2): 7 columns, 38px cells, radius 10, 6px gaps. */
@Composable
fun SalaryDayGrid(selectedDay: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
        for (week in (1..28).chunked(7)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                for (day in week) {
                    ChoiceCell(
                        day.toString(),
                        selected = day == selectedDay,
                        onClick = { onSelect(day) },
                        modifier = Modifier.weight(1f),
                        height = 38.dp,
                        radius = PennyTheme.radii.r10,
                        description = "Day $day of the month",
                    )
                }
            }
        }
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
 * Page header: back arrow, 16sp semibold title, trailing actions (Categories, Accounts, Settings).
 * The comp's header is 10 + 32 + 12 = 54dp with the arrow at x=16 and the title at x=44. The touch targets are 48dp, so the
 * row is laid out as 2 + 48 + 4 and the back target starts 15dp left of the arrow (the arrow stays centred in it) and the
 * title is pulled back by the same overlap: pixel-identical, with a 48dp target.
 */
@Composable
fun PennyTopBar(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(start = if (onBack != null) 1.dp else PennyTheme.spacing.screen, end = PennyTheme.spacing.screen)
            .padding(top = PennyTheme.spacing.s2, bottom = PennyTheme.spacing.s5),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((-5).dp)) {
            if (onBack != null) {
                Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onBack), contentAlignment = Alignment.Center) {
                    TablerIcon("arrow-left", size = 18.dp, contentDescription = stringResource(R.string.ui_back))
                }
            }
            BasicText(title, style = PennyTheme.type.s16.semibold().copy(letterSpacing = (-0.01).em))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
            content = trailing,
        )
    }
}

/** "＋ New": 12sp, radius 9, `hairlineStrong` border (Categories header). */
@Composable
fun OutlineAction(text: String, glyph: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(PennyTheme.radii.r9)
    Row(
        modifier.defaultMinSize(minHeight = 48.dp).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.pennyBorder(
                PennyTheme.colors.hairlineStrong,
                shape,
            ).padding(horizontal = PennyTheme.spacing.s11, vertical = PennyTheme.spacing.s8),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
        ) {
            if (glyph != null) TablerIcon(glyph, size = 14.dp, tint = PennyTheme.colors.ink)
            BasicText(text, style = PennyTheme.type.s12)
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

/** Dashed-border "Add a …" row used at the foot of pickers. */
@Composable
fun AddRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).pennyBorder(PennyTheme.colors.hairlineStrong, shape).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9),
    ) {
        TablerIcon("plus", size = 16.dp)
        BasicText(text, style = PennyTheme.type.s13)
    }
}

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
