package app.pennypulse

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.LocalTour
import app.pennypulse.core.ui.components.ProvideIcons
import app.pennypulse.core.ui.components.ToastHost
import app.pennypulse.core.ui.components.TourOverlay
import app.pennypulse.core.ui.components.TourState
import app.pennypulse.core.ui.components.TourStep
import app.pennypulse.core.ui.components.tourTarget
import app.pennypulse.core.ui.theme.BorderSpace
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.feature.accounts.AccountsRoute
import app.pennypulse.feature.add.AddRoute
import app.pennypulse.feature.analysis.AnalysisRoute
import app.pennypulse.feature.budget.BudgetRoute
import app.pennypulse.feature.categories.CategoriesRoute
import app.pennypulse.feature.home.HomeActions
import app.pennypulse.feature.home.HomeRoute
import app.pennypulse.feature.onboarding.OnboardingRoute
import app.pennypulse.feature.onboarding.ReplayGuardSheet
import app.pennypulse.feature.onboarding.WelcomeScreen
import app.pennypulse.feature.onboarding.lock.AppLockSettingsRoute
import app.pennypulse.feature.onboarding.lock.LockScreen
import app.pennypulse.feature.onboarding.lock.SetPinScreen
import app.pennypulse.feature.onboarding.lock.SetPinViewModel
import app.pennypulse.feature.records.RecordsRoute
import app.pennypulse.feature.settings.RestoreRoute
import app.pennypulse.feature.settings.SettingsRoute

private const val NEW_CATEGORY = "new_category_id"
private const val NEW_ACCOUNT = "new_account_id"

private data class Tab(val route: String, @StringRes val label: Int, val glyph: String)

private val tabs = listOf(
    Tab(Routes.HOME, R.string.nav_home, "home"),
    Tab(Routes.RECORDS, R.string.nav_records, "receipt-2"),
    Tab(Routes.BUDGET, R.string.nav_budget, "target-arrow"),
    Tab(Routes.ANALYSIS, R.string.nav_analysis, "chart-histogram"),
)
private val shellRoutes = tabs.map { it.route }.toSet()

/**
 * The navigation host (architecture D3). Locked => the lock screen replaces everything. Otherwise: Welcome and Onboarding
 * for a new install, the shell with its bottom bar for everyone else. Feature screens arrive in later prompts; Home, Records,
 * Budget, Analysis and + are still placeholders.
 */
@Composable
fun PennyPulseRoot(appViewModel: AppViewModel) {
    val theme by appViewModel.theme.collectAsStateWithLifecycle()
    PennyTheme(theme) {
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
    val tour = remember { TourState() }
    val director = rememberTourDirector(tour, nav, route, appViewModel)
    val open by appViewModel.openRequest.collectAsStateWithLifecycle()
    LaunchedEffect(open, route) {
        // A reminder tap opens the + page, but never in the middle of Welcome/onboarding.
        if (open != null && route !in setOf(Routes.WELCOME, Routes.ONBOARDING)) {
            nav.navigate(requireNotNull(open)) { launchSingleTop = true }
            appViewModel.openHandled()
        }
    }
    CompositionLocalProvider(LocalTour provides tour) {
        Box(Modifier.fillMaxSize()) {
            AppNavContent(nav, start, route, appViewModel, toast, context)
            TourOverlay(tour, { director.copy(it) }, director::next, director::skip)
        }
    }
}

@Composable
private fun AppNavContent(
    nav: NavHostController,
    start: String,
    route: String,
    appViewModel: AppViewModel,
    toast: app.pennypulse.core.ui.components.ToastController,
    context: android.content.Context,
) {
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
                composable(Routes.HOME) { HomeEntry(nav) }
                composable(Routes.RECORDS) { RecordsRoute(onLogExpense = { nav.navigate(Routes.ADD) }) }
                composable(Routes.ANALYSIS) { AnalysisRoute(onAddTransaction = { nav.navigate(Routes.ADD) }) }
                composable(Routes.BUDGET) { entry -> BudgetEntry(nav, entry) }
                composable(
                    "add?catchUp={catchUp}",
                    arguments = listOf(
                        navArgument("catchUp") {
                            type = NavType.BoolType
                            defaultValue = false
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
                        onReplayTour = {
                            appViewModel.replayTour()
                            nav.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive = false } }
                        },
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
                lockRoutes(nav, toast, context)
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

/** App-lock settings and the set/change-PIN screen. */
private fun NavGraphBuilder.lockRoutes(
    nav: NavHostController,
    toast: app.pennypulse.core.ui.components.ToastController,
    context: android.content.Context,
) {
    composable(Routes.LOCK_SETTINGS) {
        AppLockSettingsRoute(
            onBack = { nav.popBackStack() },
            onSetPin = { nav.navigate("set-pin") },
            onChangePin = { nav.navigate("set-pin?change=true") },
        )
    }
    composable(
        Routes.SET_PIN,
        arguments = listOf(
            navArgument(SetPinViewModel.ARG_CHANGE) {
                type = NavType.BoolType
                defaultValue = false
            },
        ),
    ) {
        SetPinScreen(
            onDone = { changed ->
                nav.popBackStack()
                if (changed) {
                    toast.show(context.getString(R.string.pin_changed_title), context.getString(R.string.pin_changed_sub))
                } else {
                    toast.show(context.getString(R.string.lock_on_title), context.getString(R.string.lock_on_sub))
                }
            },
            onCancel = { nav.popBackStack() },
        )
    }
}

@Composable
private fun HomeEntry(nav: NavHostController) {
    HomeRoute(
        HomeActions(
            onSetBudget = {
                nav.navigate(Routes.BUDGET) {
                    launchSingleTop = true
                    popUpTo(Routes.HOME)
                }
            },
            onLog = { nav.navigate(Routes.ADD) },
            onLogYesterday = { nav.navigate("add?catchUp=true") },
            onBudget = {
                nav.navigate(Routes.BUDGET) {
                    launchSingleTop = true
                    popUpTo(Routes.HOME)
                }
            },
            onSettings = { nav.navigate(Routes.SETTINGS) },
            onCategories = { nav.navigate(Routes.CATEGORIES) },
            onAccounts = { nav.navigate(Routes.ACCOUNTS) },
        ),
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

@Composable
private fun BottomBar(current: String, onNavigate: (String) -> Unit) {
    val c = PennyTheme.colors
    Row(
        Modifier.fillMaxWidth().background(c.surface)
            .drawBehind { drawLine(c.hairline, Offset(0f, BorderSpace.toPx() / 2), Offset(size.width, BorderSpace.toPx() / 2), BorderSpace.toPx()) }
            .navigationBarsPadding().padding(top = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        NavItem(tabs[0], current == tabs[0].route, Modifier.weight(1f), onNavigate)
        NavItem(tabs[1], current == tabs[1].route, Modifier.weight(1f).tourTarget(TourStep.RECORDS), onNavigate)
        // The comp's raised 50dp circle: 18dp above the bar's content line, accent fill, soft shadow.
        Box(Modifier.weight(1f), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier
                    .offset(y = (-18).dp)
                    .tourTarget(TourStep.ADD)
                    .shadow(10.dp, CircleShape, ambientColor = c.shadow, spotColor = c.shadow)
                    .size(50.dp)
                    .background(c.accent, CircleShape)
                    .clickable(role = Role.Button, onClick = { onNavigate(Routes.ADD) }),
                contentAlignment = Alignment.Center,
            ) {
                val addLabel = stringResource(R.string.nav_add)
                // The comp's plus path (M12 5v14M5 12h14, stroke 2.2 in a 24 box) drawn exactly, so it sits dead centre in the circle;
                // the icon font's plus glyph is not centred in its advance box.
                Canvas(Modifier.size(24.dp).semantics { contentDescription = addLabel }) {
                    val u = size.width / 24f
                    val w = 2.2f * u
                    drawLine(c.onAccent, Offset(12f * u, 5f * u), Offset(12f * u, 19f * u), w, StrokeCap.Round)
                    drawLine(c.onAccent, Offset(5f * u, 12f * u), Offset(19f * u, 12f * u), w, StrokeCap.Round)
                }
            }
        }
        NavItem(tabs[2], current == tabs[2].route, Modifier.weight(1f).tourTarget(TourStep.BUDGET), onNavigate)
        NavItem(tabs[3], current == tabs[3].route, Modifier.weight(1f).tourTarget(TourStep.ANALYSIS), onNavigate)
    }
}

@Composable
private fun NavItem(tab: Tab, selected: Boolean, modifier: Modifier, onNavigate: (String) -> Unit) {
    val c = PennyTheme.colors
    val tint = if (selected) c.accent else c.mutedDim
    Column(
        modifier.heightIn(min = 48.dp).clickable(
            interactionSource = remember {
                MutableInteractionSource()
            },
            indication = null,
            role = Role.Tab,
        ) { onNavigate(tab.route) }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
    ) {
        TablerIcon(tab.glyph, size = 20.dp, tint = tint, contentDescription = stringResource(tab.label))
        BasicText(stringResource(tab.label), style = PennyTheme.type.s95.colored(tint))
    }
}
