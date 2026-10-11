package app.pennypulse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder

private data class Tab(val route: String, val label: String, val glyph: String)

private val tabs =
    listOf(
        Tab("home", "Home", "home"),
        Tab("records", "Records", "receipt-2"),
        Tab("budget", "Budget", "target-arrow"),
        Tab("analysis", "Analysis", "chart-histogram"),
    )

/**
 * Prompt 1 ships an empty shell: the navigation host, the bottom bar and the "+" button exist so every later prompt
 * only has to replace one placeholder with a real route. No feature screens yet.
 */
@Composable
fun PennyPulseRoot() {
    PennyTheme {
        val nav = rememberNavController()
        val route =
            nav
                .currentBackStackEntryAsState()
                .value
                ?.destination
                ?.route ?: "home"
        Column(Modifier.fillMaxSize().background(PennyTheme.colors.bg).statusBarsPadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                NavHost(nav, startDestination = "home") {
                    (tabs.map { it.route } + "add").forEach { r ->
                        composable(r) { EmptyShellScreen(r) }
                    }
                }
            }
            BottomBar(route) { target ->
                nav.navigate(target) {
                    launchSingleTop = true
                    popUpTo("home")
                }
            }
        }
    }
}

@Composable
private fun EmptyShellScreen(route: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        BasicText(
            "Penny Pulse · $route",
            style = PennyTheme.type.s13.colored(PennyTheme.colors.mutedDim),
        )
    }
}

@Composable
private fun BottomBar(
    current: String,
    onNavigate: (String) -> Unit,
) {
    val c = PennyTheme.colors
    Column(Modifier.fillMaxWidth().background(c.bg)) {
        Box(Modifier.fillMaxWidth().size(width = 1.dp, height = androidx.compose.ui.unit.Dp.Hairline).background(c.dividerSoft))
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 10.dp, end = 10.dp, top = 9.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavItem(tabs[0], current == tabs[0].route, Modifier.weight(1f), onNavigate)
            NavItem(tabs[1], current == tabs[1].route, Modifier.weight(1f), onNavigate)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val shape = RoundedCornerShape(PennyTheme.radii.r16)
                Box(
                    Modifier
                        .padding(top = 0.dp)
                        .size(46.dp)
                        .shadow(10.dp, shape, ambientColor = c.bgDeep, spotColor = c.bgDeep)
                        .background(c.ink, shape)
                        .pennyBorder(c.ink, shape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onNavigate("add") },
                    contentAlignment = Alignment.Center,
                ) { TablerIcon("plus", size = 22.dp, tint = c.inkOnFill, contentDescription = "Add") }
            }
            NavItem(tabs[2], current == tabs[2].route, Modifier.weight(1f), onNavigate)
            NavItem(tabs[3], current == tabs[3].route, Modifier.weight(1f), onNavigate)
        }
    }
}

@Composable
private fun NavItem(
    tab: Tab,
    selected: Boolean,
    modifier: Modifier,
    onNavigate: (String) -> Unit,
) {
    val c = PennyTheme.colors
    val tint = if (selected) c.ink else c.ink.copy(alpha = 0.4f)
    Column(
        modifier
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onNavigate(tab.route) }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement =
        androidx.compose.foundation.layout.Arrangement
            .spacedBy(4.dp),
    ) {
        TablerIcon(tab.glyph, size = 19.dp, tint = tint, contentDescription = tab.label)
        BasicText(
            tab.label,
            style =
            PennyTheme.type.s95
                .medium()
                .colored(tint),
        )
    }
}
