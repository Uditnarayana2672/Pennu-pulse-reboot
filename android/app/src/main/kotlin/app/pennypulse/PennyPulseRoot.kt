package app.pennypulse

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.ProvideIcons
import app.pennypulse.core.ui.components.ToastHost
import app.pennypulse.core.ui.theme.BorderSpace
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.feature.accounts.AccountsRoute
import app.pennypulse.feature.add.AddRoute
import app.pennypulse.feature.budget.BudgetRoute
import app.pennypulse.feature.categories.CategoriesRoute
import app.pennypulse.feature.home.HomeRoute
import app.pennypulse.feature.home.HomeSheet
import app.pennypulse.feature.onboarding.OnboardingRoute
import app.pennypulse.feature.onboarding.ReplayGuardSheet
import app.pennypulse.feature.onboarding.WelcomeScreen
import app.pennypulse.feature.onboarding.lock.AppLockSettingsRoute
import app.pennypulse.feature.onboarding.lock.LockScreen
import app.pennypulse.feature.onboarding.lock.SetPinScreen
import app.pennypulse.feature.records.RecordsRoute
import app.pennypulse.feature.settings.RestoreRoute
import app.pennypulse.feature.settings.SettingsRoute

private const val NEW_CATEGORY = "new_category_id"
private const val NEW_ACCOUNT = "new_account_id"
private const val OPEN_SHEET = "open_sheet"

private data class Tab(val route: String, @StringRes val label: Int, val glyph: String)

private val tabs = listOf(
    Tab(Routes.HOME, R.string.tab_home, "home"),
    Tab(Routes.RECORDS, R.string.tab_records, "receipt-2"),
    Tab(Routes.BUDGET, R.string.tab_budget, "target-arrow"),
    Tab(Routes.ANALYSIS, R.string.tab_analysis, "chart-histogram"),
)
private val shellRoutes = tabs.map { it.route }.toSet()

/**
 * The navigation host (architecture D3). Locked => the lock screen replaces everything. Otherwise: Welcome and Onboarding
 * for a new install, the shell with its bottom bar for everyone else. Analysis is the one Phase 2 placeholder.
 */
@Composable
fun PennyPulseRoot(appViewModel: AppViewModel) {
    PennyTheme {
        val locked by appViewModel.lock.locked.collectAsStateWithLifecycle()
        val start by appViewModel.startRoute.collectAsStateWithLifecycle()
        val icons by appViewModel.iconResolver.collectAsStateWithLifecycle()
        val nav = rememberNavController()
        ProvideIcons(icons) {
            ToastHost {
                Box(Modifier.fillMaxSize().background(PennyTheme.colors.bg)) {
                    when {
                        locked == null || start == null -> Unit // reading settings: show the dark window, never a flash of content
                        locked == true -> LockScreen(onUnlocked = appViewModel.lock::unlocked)
                        else -> AppNav(nav, requireNotNull(start), appViewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppNav(nav: NavHostController, start: String, appViewModel: AppViewModel) {
    val toast = LocalToast.current
    val context = LocalContext.current
    val route = nav.currentBackStackEntryAsState().value?.destination?.route ?: start
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            NavHost(nav, startDestination = start) {
                composable(Routes.WELCOME) {
                    WelcomeScreen(
                        onStartFresh = { nav.navigate(Routes.ONBOARDING) },
                        onRestore = {
                            nav.navigate(Routes.RESTORE)
                        },
                    )
                }
                composable(Routes.ONBOARDING) {
                    OnboardingRoute(
                        onCreated = { _ ->
                            toast.show(context.getString(R.string.budget_created_title), context.getString(R.string.budget_created_sub))
                            nav.navigate(Routes.ADD) { popUpTo(Routes.WELCOME) { inclusive = true } }
                        },
                        onExit = { nav.popBackStack() },
                    )
                }
                composable(Routes.HOME) { entry -> HomeEntry(nav, entry) }
                composable(Routes.RECORDS) {
                    RecordsRoute(
                        onLogExpense = { nav.navigate(Routes.add(null)) },
                        onNotifications = {
                            // The daily-nudge sheet is Home content (S-HO-14): hand the request to Home's entry, then show Home.
                            runCatching { nav.getBackStackEntry(Routes.HOME).savedStateHandle[OPEN_SHEET] = HomeSheet.Notifications.name }
                            nav.navigate(Routes.HOME) {
                                launchSingleTop = true
                                popUpTo(Routes.HOME)
                            }
                        },
                        notificationDot = !appViewModel.loggedToday.collectAsStateWithLifecycle().value,
                    )
                }
                composable(Routes.ANALYSIS) { AnalysisPlaceholder() }
                composable(Routes.BUDGET) { entry -> BudgetEntry(nav, entry) }
                composable(
                    Routes.ADD_PATTERN,
                    arguments = listOf(
                        navArgument("date") {
                            type = NavType.StringType
                            nullable = true
                        },
                    ),
                ) { entry -> AddEntry(nav, entry) }
                composable(Routes.CATEGORIES_NEW) { entry ->
                    val kind = if (entry.arguments?.getString("kind") == "income") CategoryKind.INCOME else CategoryKind.EXPENSE
                    CategoriesRoute(
                        onBack = { nav.popBackStack() },
                        onCreated = { id ->
                            nav.previousBackStackEntry?.savedStateHandle?.set(NEW_CATEGORY, id)
                            nav.popBackStack()
                        },
                        startNew = kind,
                    )
                }
                composable(Routes.ACCOUNTS_NEW) {
                    AccountsRoute(
                        onBack = { nav.popBackStack() },
                        onCreated = { id ->
                            nav.previousBackStackEntry?.savedStateHandle?.set(NEW_ACCOUNT, id)
                            nav.popBackStack()
                        },
                        startNew = true,
                    )
                }
                composable(Routes.SETTINGS) {
                    SettingsRoute(
                        onBack = { nav.popBackStack() },
                        onCategories = { nav.navigate(Routes.CATEGORIES) },
                        onAccounts = { nav.navigate(Routes.ACCOUNTS) },
                        onReplay = { nav.navigate(Routes.REPLAY) },
                        onAppLock = { nav.navigate(Routes.LOCK_SETTINGS) },
                        onDeleted = { nav.navigate(Routes.WELCOME) { popUpTo(nav.graph.id) { inclusive = true } } },
                        onRestored = { nav.navigate(Routes.HOME) { popUpTo(nav.graph.id) { inclusive = true } } },
                    )
                }
                composable(Routes.ACCOUNTS) { AccountsRoute(onBack = { nav.popBackStack() }) }
                composable(Routes.RESTORE) {
                    RestoreRoute(onBack = { nav.popBackStack() }, onRestored = {
                        nav.navigate(Routes.HOME) { popUpTo(nav.graph.id) { inclusive = true } }
                    })
                }
                composable(Routes.REPLAY) {
                    var counts by remember { mutableStateOf<DataCounts?>(null) }
                    LaunchedEffect(Unit) {
                        val result = appViewModel.onboarding.counts()
                        if (!result.hasAny) {
                            nav.navigate(Routes.ONBOARDING) { popUpTo(Routes.REPLAY) { inclusive = true } }
                        } else {
                            counts = result
                        }
                    }
                    counts?.let { c ->
                        ReplayGuardSheet(c, onDeleteAll = {
                            nav.navigate(Routes.SETTINGS) {
                                popUpTo(Routes.REPLAY) { inclusive = true }
                                launchSingleTop = true
                            }
                        }, onCancel = { nav.popBackStack() })
                    }
                }
                composable(Routes.CATEGORIES) { CategoriesRoute(onBack = { nav.popBackStack() }) }
                composable(Routes.LOCK_SETTINGS) {
                    AppLockSettingsRoute(onBack = { nav.popBackStack() }, onSetPin = { nav.navigate(Routes.SET_PIN) })
                }
                composable(Routes.SET_PIN) {
                    SetPinScreen(onDone = {
                        nav.popBackStack()
                        toast.show(context.getString(R.string.lock_on_title), context.getString(R.string.lock_on_sub))
                    })
                }
            }
        }
        // The comp hides the bottom bar on the + page (its `showNav` list excludes 'add').
        if (route in shellRoutes) {
            BottomBar(route) { target ->
                nav.navigate(target) {
                    launchSingleTop = true
                    popUpTo(Routes.HOME)
                }
            }
        }
    }
}

/** Home. A sheet requested from another tab (the Records bell) arrives through this entry's saved state. */
@Composable
private fun HomeEntry(nav: NavHostController, entry: NavBackStackEntry) {
    val handle = entry.savedStateHandle
    val requested by handle.getStateFlow<String?>(OPEN_SHEET, null).collectAsStateWithLifecycle()
    HomeRoute(
        onBudget = {
            nav.navigate(Routes.BUDGET) {
                launchSingleTop = true
                popUpTo(Routes.HOME)
            }
        },
        onLog = { date -> nav.navigate(Routes.add(date)) },
        onSettings = { nav.navigate(Routes.SETTINGS) },
        onCategories = { nav.navigate(Routes.CATEGORIES) },
        onAccounts = { nav.navigate(Routes.ACCOUNTS) },
        requestedSheet = requested?.let { name -> HomeSheet.entries.firstOrNull { it.name == name } },
        onSheetRequestHandled = { handle[OPEN_SHEET] = null },
    )
}

/** "New category" hands the created id back through this entry's saved state (S-BU-14). */
@Composable
private fun BudgetEntry(nav: NavHostController, entry: NavBackStackEntry) {
    val handle = entry.savedStateHandle
    val created by handle.getStateFlow<String?>(NEW_CATEGORY, null).collectAsStateWithLifecycle()
    BudgetRoute(
        newCategoryId = created,
        onNewCategory = { nav.navigate("categories/new/expense") },
        onNewCategoryHandled = { handle[NEW_CATEGORY] = null },
    )
}

/** The + page: a category or account created from its pickers comes back the same way (S-AD-4, S-AC-7). */
@Composable
private fun AddEntry(nav: NavHostController, entry: NavBackStackEntry) {
    val handle = entry.savedStateHandle
    val category by handle.getStateFlow<String?>(NEW_CATEGORY, null).collectAsStateWithLifecycle()
    val account by handle.getStateFlow<String?>(NEW_ACCOUNT, null).collectAsStateWithLifecycle()
    val home = {
        nav.navigate(Routes.HOME) {
            launchSingleTop = true
            popUpTo(Routes.HOME)
        }
    }
    AddRoute(
        onClose = { home() },
        onSaved = { home() },
        onNewCategory = { mode -> nav.navigate("categories/new/${if (mode == AddMode.INCOME) "income" else "expense"}") },
        onNewAccount = { nav.navigate(Routes.ACCOUNTS_NEW) },
        newCategoryId = category,
        newAccountId = account,
        onHandoverConsumed = {
            handle[NEW_CATEGORY] = null
            handle[NEW_ACCOUNT] = null
        },
    )
}

/** Analysis is Phase 2 (decision D-12): the tab keeps the comp's locked placeholder. */
@Composable
private fun AnalysisPlaceholder() {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(PennyTheme.spacing.screen),
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
    ) {
        BasicText(stringResource(R.string.tab_analysis), style = PennyTheme.type.s24.medium(), modifier = Modifier.padding(top = PennyTheme.spacing.s16))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            TablerIcon("lock", size = 15.dp, tint = PennyTheme.colors.mutedDim)
            BasicText(stringResource(R.string.analysis_locked), style = PennyTheme.type.s13.colored(PennyTheme.colors.mutedDim))
        }
    }
}

@Composable
private fun BottomBar(current: String, onNavigate: (String) -> Unit) {
    val c = PennyTheme.colors
    Column(Modifier.fillMaxWidth().background(c.bg)) {
        Box(Modifier.fillMaxWidth().size(width = 1.dp, height = BorderSpace).background(c.dividerSoft))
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
                        .size(46.dp)
                        .shadow(10.dp, shape, ambientColor = c.bgDeep, spotColor = c.bgDeep)
                        .background(c.ink, shape)
                        .pennyBorder(c.ink, shape)
                        .clickable(
                            interactionSource = remember {
                                MutableInteractionSource()
                            },
                            indication = null,
                        ) { onNavigate(Routes.ADD) },
                    contentAlignment = Alignment.Center,
                ) { TablerIcon("plus", size = 22.dp, tint = c.inkOnFill, contentDescription = stringResource(R.string.tab_add)) }
            }
            NavItem(tabs[2], current == tabs[2].route, Modifier.weight(1f), onNavigate)
            NavItem(tabs[3], current == tabs[3].route, Modifier.weight(1f), onNavigate)
        }
    }
}

@Composable
private fun NavItem(tab: Tab, selected: Boolean, modifier: Modifier, onNavigate: (String) -> Unit) {
    val c = PennyTheme.colors
    val tint = if (selected) c.ink else c.ink.copy(alpha = 0.4f)
    Column(
        modifier.clickable(
            interactionSource = remember {
                MutableInteractionSource()
            },
            indication = null,
            role = Role.Tab,
        ) { onNavigate(tab.route) }.semantics { this.selected = selected }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val label = stringResource(tab.label)
        TablerIcon(tab.glyph, size = 19.dp, tint = tint, contentDescription = null)
        BasicText(label, style = PennyTheme.type.s95.medium().colored(tint))
    }
}
