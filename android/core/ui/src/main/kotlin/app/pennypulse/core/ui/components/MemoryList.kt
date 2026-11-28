package app.pennypulse.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.pennyBorder

/** One remembered thing: its words, where it came from, and what TalkBack calls its ✕. */
data class MemoryRowUi(val id: String, val title: String, val subtitle: String?, val forgetLabel: String)

/** One group of "Things Penny knows about you" (layout design/p16b G, approved by Udit): each line with its own ✕. */
@Composable
fun MemoryGroup(rows: List<MemoryRowUi>, onForget: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r13)
    Column(modifier.fillMaxWidth().background(c.surface, shape).pennyBorder(c.hairline, shape).clip(shape)) {
        rows.forEachIndexed { index, row ->
            if (index > 0) RowDivider()
            Row(
                Modifier.fillMaxWidth().padding(start = PennyTheme.spacing.s13, top = PennyTheme.spacing.s4, bottom = PennyTheme.spacing.s4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(vertical = PennyTheme.spacing.s6)) {
                    BasicText(row.title, style = PennyTheme.type.s125.leading(1.4f))
                    row.subtitle?.let { BasicText(it, style = PennyTheme.type.s11.colored(c.muted), modifier = Modifier.padding(top = PennyTheme.spacing.s3)) }
                }
                Box(
                    Modifier.size(48.dp).clickable(role = Role.Button) { onForget(row.id) }.semantics { contentDescription = row.forgetLabel },
                    contentAlignment = Alignment.Center,
                ) { TablerIcon("x", size = 15.dp, tint = c.muted) }
            }
        }
    }
}
