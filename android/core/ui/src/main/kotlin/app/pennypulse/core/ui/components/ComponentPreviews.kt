package app.pennypulse.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored

/*
 * One preview per shared component. The same composables back the screenshot tests in src/test, so what the IDE
 * shows is exactly what is compared against the committed golden images.
 */

@Composable
internal fun PreviewFrame(content: @Composable () -> Unit) {
    PennyTheme {
        Column(
            Modifier.background(PennyTheme.colors.bg).padding(16.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}

@Preview(widthDp = 390, name = "Chips")
@Composable
internal fun ChipsPreview() =
    PreviewFrame {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PennyChip("No rollover", selected = true, onClick = {})
            PennyChip("Carry leftovers", selected = false, onClick = {})
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PennyChip("Needs", selected = false, onClick = {})
            PennyChip("Wants", selected = true, onClick = {})
            PennyChip("impulse", selected = false, onClick = {})
        }
    }

@Preview(widthDp = 390, name = "Tags")
@Composable
internal fun TagsPreview() =
    PreviewFrame {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PennyTag("Over budget", selected = true)
            PennyTag("On track", selected = false)
            PennyTag("Pending decision")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RampStatusTag("On pace", 200)
            RampStatusTag("Over pace", 520)
            RampStatusTag("Over pace", 800)
            RampStatusTag("Breached", 1000)
        }
    }

@Preview(widthDp = 390, name = "Progress bars")
@Composable
internal fun ProgressBarsPreview() =
    PreviewFrame {
        BasicText("Ramp with pace marker", style = PennyTheme.type.label)
        listOf(0, 330, 520, 800, 920, 1000).forEach { PaceProgressBar(it, paceTenths = 452, fill = BarFill.Ramp) }
        BasicText("Plain ink", style = PennyTheme.type.label)
        PaceProgressBar(400, paceTenths = 452)
        BasicText("Empty (no limit)", style = PennyTheme.type.label)
        PaceProgressBar(0, paceTenths = null, fill = BarFill.Ramp)
    }

@Preview(widthDp = 390, name = "Dividers and icon tiles")
@Composable
internal fun DividersAndTilesPreview() =
    PreviewFrame {
        PennyCard {
            Column {
                Row(Modifier.padding(13.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    IconTile("tools-kitchen-2")
                    BasicText("Food", style = PennyTheme.type.s14)
                }
                RowDivider()
                Row(Modifier.padding(13.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    IconTile("basket", size = 28.dp, glyphSize = 15.dp)
                    BasicText("Groceries", style = PennyTheme.type.s14)
                }
                RowDivider(inset = 13.dp)
                BasicText(
                    "inset divider above",
                    style = PennyTheme.type.s11.colored(PennyTheme.colors.mutedDim),
                    modifier = Modifier.padding(13.dp),
                )
            }
        }
    }

@Preview(widthDp = 390, name = "Buttons")
@Composable
internal fun ButtonsPreview() =
    PreviewFrame {
        PennyButton("Save ₹260", onClick = {}, Modifier.fillMaxWidth())
        PennyButton("Pick a category", onClick = {}, Modifier.fillMaxWidth(), enabled = false)
        PennyButton("Cancel", onClick = {}, Modifier.fillMaxWidth(), style = ButtonStyle.Secondary)
    }

@Preview(widthDp = 390, heightDp = 560, name = "Bottom sheet")
@Composable
internal fun SheetPreview() {
    PennyTheme {
        androidx.compose.foundation.layout.Box(Modifier.background(PennyTheme.colors.bg).height(560.dp).fillMaxWidth()) {
            PennySheet(onDismiss = {}) {
                SheetHeader("tools-kitchen-2", "Food", "WANTS bucket")
                Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BasicText("Limit for this period", style = PennyTheme.type.label)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PennyChip("No rollover", selected = true, onClick = {})
                        PennyChip("Carry leftovers", selected = false, onClick = {})
                    }
                    PennyButton("Save limit", onClick = {}, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Preview(widthDp = 390, name = "Tabler icons")
@Composable
internal fun IconsPreview() =
    PreviewFrame {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            listOf("home", "receipt-2", "target-arrow", "chart-histogram", "flame", "bell", "plus", "unknown-name").forEach {
                TablerIcon(it, size = 22.dp)
            }
        }
    }

@Preview(widthDp = 390, name = "Form controls")
@Composable
internal fun FormControlsPreview() = PreviewFrame {
    FieldLabel("Name")
    PennyTextField("Food", {}, placeholder = "e.g. Outside food", horizontalPadding = 12.dp, verticalPadding = 11.dp)
    PennyTextField("", {}, placeholder = "Monthly income")
    SegmentedTabs(listOf("Expense", "Income"), selectedIndex = 0, onSelect = {})
    FlexibilityRow(value = 4, onSelect = {})
    SalaryDayGrid(selectedDay = 28, onSelect = {})
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PennySwitch(checked = true, onCheckedChange = {})
        PennySwitch(checked = false, onCheckedChange = {})
    }
}

@Preview(widthDp = 390, name = "Choice tiles")
@Composable
internal fun ChoiceTilesPreview() = PreviewFrame {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        ChoiceTile("Food", selected = true, onClick = {
        }, modifier = Modifier.weight(1f)) { TablerIcon("tools-kitchen-2", size = 16.dp, tint = it) }
        ChoiceTile("Groceries", selected = false, onClick = {
        }, modifier = Modifier.weight(1f)) { TablerIcon("basket", size = 16.dp, tint = it) }
    }
}

@Preview(widthDp = 390, name = "Top bar and toast")
@Composable
internal fun TopBarAndToastPreview() = PreviewFrame {
    PennyTopBar("Categories", onBack = {}) {
        OutlineAction("New", "plus", {})
        SquareIconButton("bell", "Notifications", {}, dot = true)
    }
    PennyToast("Saved · Food ₹260", "HDFC · ₹2,890 left this month · streak 15")
}

/** The save toast mid-pulse (THEME.md §6), with a post-log line in place of the second line, and the same toast with the pulse finished. */
@Preview(widthDp = 390, name = "Toast pulse")
@Composable
internal fun ToastPulsePreview() = PreviewFrame {
    PennyToast("Saved · Food ₹260", "Food now 82% used", pulse = 0.7f, onClick = {})
    PennyToast("Saved · Food ₹260", "Food now 82% used")
}

/** The save toast with each post-log card type in the second line: warning, quote, insight. */
@Preview(widthDp = 390, name = "Toast cards")
@Composable
internal fun ToastCardsPreview() = PreviewFrame {
    PennyToast("Saved · Food ₹260", "Food now 82% used", onClick = {})
    PennyToast("Saved · Food ₹260", "“Beware of little expenses; a small leak will sink a great ship.” — Benjamin Franklin", onClick = {})
    PennyToast("Saved · Food ₹260", "You are on pace to finish Food ₹1,200 under its limit.", onClick = {})
}

@Preview(widthDp = 390, name = "Icon picker")
@Composable
internal fun IconPickerPreview() = PreviewFrame {
    ProvideIcons(app.pennypulse.core.ui.preview.DevIcons.resolver) {
        IconPicker("", {}, app.pennypulse.core.ui.preview.DevIcons.choices, "tabler:utensils", {})
        IconPicker("zzz", {}, emptyList(), "", {})
    }
}
