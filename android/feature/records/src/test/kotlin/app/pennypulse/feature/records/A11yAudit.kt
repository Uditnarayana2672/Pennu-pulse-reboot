package app.pennypulse.feature.records

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule

/**
 * S-NF-3 audit over the merged semantics tree: every control that can be tapped must have a spoken label (text or content
 * description) and a touch target of at least 48dp x 48dp. [exempt] names the labels of controls that are known and recorded in
 * docs/progress.md section 6 (the comp's dense chips, decision #19) instead of silently passing.
 */
fun ComposeContentTestRule.auditTouchTargets(exempt: Set<String> = emptySet()): List<String> {
    val problems = mutableListOf<String>()
    val nodes: SemanticsNodeInteractionCollection = onAllNodes(hasClickAction())
    val count = nodes.fetchSemanticsNodes().size
    for (i in 0 until count) {
        val node = nodes[i].fetchSemanticsNode()
        val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
        val description = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
        // The Tabler glyph font draws icons from private-use codepoints, so their Text is not a label: the description wins.
        val label = description.ifBlank { text }
        if (label.isBlank()) problems += "unlabelled clickable at ${node.boundsInRoot}"
        if (label in exempt) continue
        val density = node.layoutInfo.density.density
        val widthDp = node.size.width / density
        val heightDp = node.size.height / density
        if (heightDp < 47f || widthDp < 47f) problems += "'$label' is ${widthDp.toInt()}x${heightDp.toInt()}dp"
    }
    return problems
}
