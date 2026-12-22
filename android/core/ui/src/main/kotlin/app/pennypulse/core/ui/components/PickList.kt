package app.pennypulse.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored

/** One choice in a [PickListDialog]: [icon] is an icon token, [trailing] the small text on the right (a bucket, a balance). */
data class PickItem(val id: String, val name: String, val icon: String?, val trailing: String? = null)

/**
 * The logger's category and account pickers (S-AD-4, `pickAcct`), shared so every place that changes a category or an account shows the
 * same overlay: the list, the current one marked, and a dashed "New …" row at the end (Udit, 19 Dec 2026: never a plain dropdown).
 * [capsTrailing] sets the trailing text in small capitals (buckets) rather than as a figure (balances).
 */
@Composable
fun PickListDialog(
    title: String,
    subtitle: String?,
    items: List<PickItem>,
    selectedId: String?,
    addLabel: String,
    onPick: (String) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
    capsTrailing: Boolean = false,
    fallbackIcon: String = "tabler:wallet",
) {
    PennyDialog(title, onDismiss) {
        DialogHeader(title, onDismiss, subtitle = subtitle)
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
            items.forEach { item ->
                PickRow(
                    item.name,
                    selected = item.id == selectedId,
                    onClick = { onPick(item.id) },
                    trailing = item.trailing,
                    trailingStyle = if (capsTrailing) PennyTheme.type.s95.copy(letterSpacing = CAPS_TRACKING.em).colored(PennyTheme.colors.mutedDim) else null,
                ) {
                    IconTile(glyph = "", size = 28.dp, radius = PennyTheme.radii.r8, content = {
                        TokenIcon(item.icon ?: fallbackIcon, size = 16.dp, tint = PennyTheme.colors.muted)
                    })
                }
            }
        }
        DashedRow(addLabel, onAdd, Modifier.padding(top = PennyTheme.spacing.s9))
    }
}

private const val CAPS_TRACKING = 0.07f
