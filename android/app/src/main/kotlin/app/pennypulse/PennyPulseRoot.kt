package app.pennypulse

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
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
import app.pennypulse.core.ui.components.PennyOrbButton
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
import app.pennypulse.domain.voice.SpokenQuestion
import app.pennypulse.feature.accounts.AccountsRoute
import app.pennypulse.feature.accounts.NewAccountDialog
import app.pennypulse.feature.add.AddViewModel
import app.pennypulse.feature.add.LoggerHost
import app.pennypulse.feature.analysis.AnalysisRoute
import app.pennypulse.feature.budget.BudgetRoute
import app.pennypulse.feature.categories.CategoriesRoute
import app.pennypulse.feature.categories.NewCategoryDialog
import app.pennypulse.feature.chat.ChatHost
import app.pennypulse.feature.chat.ChatViewModel
import app.pennypulse.feature.chat.chatSeeThrough
import app.pennypulse.feature.home.HomeActions
import app.pennypulse.feature.home.HomeRoute
import app.pennypulse.feature.onboarding.OnboardingRoute
import app.pennypulse.feature.onboarding.ReplayGuardSheet
import app.pennypulse.feature.onboarding.WelcomeScreen
import app.pennypulse.feature.onboarding.lock.AppLockSettingsRoute
import app.pennypulse.feature.onboarding.lock.LockScreen
import app.pennypulse.feature.onboarding.lock.SetPinScreen
import app.pennypulse.feature.onboarding.lock.SetPinViewModel
import app.pennypulse.feature.plans.PlansRoute
import app.pennypulse.feature.records.RecordsRoute
import app.pennypulse.feature.settings.LicencesScreen
import app.pennypulse.feature.settings.MemoryRoute
import app.pennypulse.feature.settings.RestoreRoute
import app.pennypulse.feature.settings.SettingsDevTools
import app.pennypulse.feature.settings.SettingsRoute
import app.pennypulse.feature.settings.VoiceModelRoute
import app.pennypulse.feature.speak.PlusActions
import app.pennypulse.feature.speak.ReviewHost
import app.pennypulse.feature.speak.ReviewViewModel
import app.pennypulse.feature.speak.SpeakHold
import app.pennypulse.feature.speak.SpeakHost
import app.pennypulse.feature.speak.VoiceChatHost
import app.pennypulse.feature.speak.plusGesture
import app.pennypulse.testdata.settingsTestData
import kotlinx.coroutines.delay

private const val NEW_CATEGORY = "new_category_id"
private const val DIALOG_LOGGER_EXPENSE = "category:logger:expense"
private const val DIALOG_LOGGER_INCOME = "category:logger:income"
private const val DIALOG_BUDGET_CATEGORY = "category:budget"
private const val DIALOG_ACCOUNT = "account:logger"

/** THEME.md §5: the page under the Speak layer and the voice result form is blurred 14dp (Android 12+; scrim only below, FC-115). */
private val OVERLAY_BLUR = 14.dp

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
    // The logger is a sheet owned by the activity, drawn over whichever tab is showing (P7 §0.2.2), not a destination.
    val logger: AddViewModel = hiltViewModel()
    var chatOpen by rememberSaveable { mutableStateOf(false) }
    val opened = rememberAppOpens()
    val open by appViewModel.openRequest.collectAsStateWithLifecycle()
    LaunchedEffect(open, route) {
        // A reminder tap opens the logger, and the Ask Penny shortcut the chat, but never in the middle of Welcome/onboarding.
        if (open != null && route !in setOf(Routes.WELCOME, Routes.ONBOARDING)) {
            when (open) {
                Routes.ADD -> logger.openAdd()
                Routes.ASK_PENNY -> chatOpen = true
                else -> nav.navigate(requireNotNull(open)) { launchSingleTop = true }
            }
            appViewModel.openHandled()
        }
    }
    // Step 5: the voice result form sits over whatever page is open (layer 5), and that page is blurred under it (PP-D66).
    val review: ReviewViewModel = hiltViewModel()
    val reviewOpen = review.state.collectAsStateWithLifecycle().value.open
    // Ask Penny opens over the page you were on too (step 5); see-through blurs that page, solid hides it.
    val chat: ChatViewModel = hiltViewModel()
    val voice = rememberVoiceScreens()
    val plus = plusActions(logger, voice.hold) { voice.screenOpen = true }
    val askSpoken = { question: SpokenQuestion ->
        chat.askAloud(question.text, question)
        chatOpen = true
    }
    SpokenQuestions(appViewModel.spoken, route, reviewOpen || logger.state.collectAsStateWithLifecycle().value.open, askSpoken)
    // Read only while the chat is open, so chat.db is not watched the rest of the time.
    val chatSeeThrough = if (chatOpen) chatSeeThrough(chat) else false
    // P7 §0.4: "New category" and "New account" open as dialogs in place, over the logger or Budget, never as a separate screen.
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    CompositionLocalProvider(LocalTour provides tour) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().then(if (reviewOpen || voice.speakOpen || (chatOpen && chatSeeThrough)) Modifier.blur(OVERLAY_BLUR) else Modifier)) {
                val corner = cornerMark(opened, listOf(chatOpen, voice.covering, reviewOpen)) { chatOpen = true }
                AppNavContent(nav, start, route, appViewModel, logger, toast, context, onSpeak = { voice.speakOpen = true }, plus = plus, corner = corner) {
                    dialog =
                        DIALOG_BUDGET_CATEGORY
                }
            }
            if (route in shellRoutes) {
                LoggerHost(
                    logger,
                    onNewCategory = { mode -> dialog = if (mode == AddMode.INCOME) DIALOG_LOGGER_INCOME else DIALOG_LOGGER_EXPENSE },
                    onNewAccount = { dialog = DIALOG_ACCOUNT },
                    onVoiceModel = { nav.navigate(Routes.VOICE_MODEL) },
                )
            }
            if (chatOpen && route !in setOf(Routes.WELCOME, Routes.ONBOARDING)) {
                ChatHost(
                    chat,
                    onClose = { chatOpen = false },
                    onVoiceModel = {
                        chatOpen = false
                        nav.navigate(Routes.VOICE_MODEL)
                    },
                    onSeePlans = {
                        chatOpen = false
                        nav.navigate(Routes.plans("pro"))
                    },
                    onOpenScreen = { screen, periodId, _, entryIds ->
                        // Chat only opens the screen (H9); what happens there is the person's own tap.
                        chatOpen = false
                        if (screen == "add") logger.openAdd() else nav.openFromChat(screen, periodId, entryIds)
                    },
                )
            }
            VoiceLayers(
                voice,
                route,
                onVoiceModel = { nav.navigate(Routes.VOICE_MODEL) },
                onWords = { words ->
                    chat.askAloud(words)
                    chatOpen = true
                },
                onQuestion = { question, afterForm -> if (afterForm) appViewModel.spoken.put(question) else askSpoken(question) },
            )
            if (route !in setOf(Routes.WELCOME, Routes.ONBOARDING)) {
                ReviewHost(review) { e -> logger.openFilled(e.mode, e.amount, e.categoryId, e.accountId, e.date, e.note) }
            }
            when (dialog) {
                DIALOG_LOGGER_EXPENSE, DIALOG_LOGGER_INCOME -> NewCategoryDialog(
                    if (dialog == DIALOG_LOGGER_INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE,
                    onCreated = {
                        logger.categoryCreated(it) // selected on save (S-AD-4)
                        dialog = null
                    },
                    onDismiss = { dialog = null },
                )
                DIALOG_BUDGET_CATEGORY -> NewCategoryDialog(
                    CategoryKind.EXPENSE,
                    onCreated = {
                        // S-BU-14: straight on to Set limit for the new category.
                        nav.currentBackStackEntry?.savedStateHandle?.set(NEW_CATEGORY, it)
                        dialog = null
                    },
                    onDismiss = { dialog = null },
                )
                DIALOG_ACCOUNT -> NewAccountDialog(
                    onCreated = {
                        logger.accountCreated(it) // selected on save (S-AC-7)
                        dialog = null
                    },
                    onDismiss = { dialog = null },
                )
            }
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
    logger: AddViewModel,
    toast: app.pennypulse.core.ui.components.ToastController,
    context: android.content.Context,
    onSpeak: () -> Unit,
    plus: PlusActions,
    corner: CornerMark,
    onBudgetNewCategory: () -> Unit,
) {
    val onAskPenny = corner.onAskPenny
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
                        onCreated = { firstCategoryId ->
                            toast.show(context.getString(R.string.budget_created_title), context.getString(R.string.budget_created_sub))
                            nav.navigate(Routes.HOME) { popUpTo(Routes.WELCOME) { inclusive = true } }
                            logger.openAdd(categoryId = firstCategoryId) // S-ON-6
                        },
                        onExit = { nav.popBackStack() },
                    )
                }
                composable(Routes.HOME) { HomeEntry(nav, logger, onAskPenny) }
                composable(Routes.RECORDS) { entry ->
                    // The period (blank for the current one), then the entry ids.
                    val evidence by entry.savedStateHandle.getStateFlow<Array<String>?>(EVIDENCE, null).collectAsStateWithLifecycle()
                    RecordsRoute(
                        onLogExpense = { logger.openAdd() },
                        onEditTransaction = logger::openEdit,
                        evidence = evidence?.toList(),
                        onEvidenceShown = { entry.savedStateHandle[EVIDENCE] = null },
                    )
                }
                composable(Routes.ANALYSIS) { AnalysisRoute(onAddTransaction = { logger.openAdd() }) }
                composable(Routes.BUDGET) { entry -> BudgetEntry(entry, onBudgetNewCategory) }
                composable(Routes.SETTINGS) {
                    val devTools = settingsDevTools(appViewModel, onAskPenny, onSpeak)
                    SettingsRoute(
                        onBack = { nav.popBackStack() },
                        onCategories = { nav.navigate(Routes.CATEGORIES) },
                        onAccounts = { nav.navigate(Routes.ACCOUNTS) },
                        onReplay = { nav.navigate(Routes.REPLAY) },
                        onAppLock = { nav.navigate(Routes.LOCK_SETTINGS) },
                        onPlans = { nav.navigate(Routes.plans()) },
                        onVoiceModel = { nav.navigate(Routes.VOICE_MODEL) },
                        onMemory = { nav.navigate(Routes.MEMORY) },
                        onLicences = { nav.navigate(Routes.LICENCES) },
                        onDeleted = { nav.navigate(Routes.WELCOME) { popUpTo(nav.graph.id) { inclusive = true } } },
                        onRestored = { nav.navigate(Routes.HOME) { popUpTo(nav.graph.id) { inclusive = true } } },
                        onReplayTour = {
                            appViewModel.replayTour()
                            nav.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive = false } }
                        },
                        devTools = devTools,
                    )
                }
                accountRoutes(nav)
                composable(Routes.MEMORY) { MemoryRoute(onBack = { nav.popBackStack() }) }
                composable(Routes.VOICE_MODEL) { VoiceModelRoute(onBack = { nav.popBackStack() }, onPlans = { nav.navigate(Routes.plans()) }) }
                composable(Routes.LICENCES) { LicencesScreen(onBack = { nav.popBackStack() }) }
                composable(
                    Routes.PLANS,
                    arguments = listOf(
                        navArgument(Routes.PLANS_ARG_FOCUS) {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { entry ->
                    PlansRoute(onBack = { nav.popBackStack() }, focus = entry.arguments?.getString(Routes.PLANS_ARG_FOCUS))
                }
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
                composable(Routes.CATEGORIES) { CategoriesRoute(onBack = { nav.popBackStack() }, onAddAccount = { nav.navigate(Routes.ACCOUNTS_NEW) }) }
                lockRoutes(nav, toast, context)
            }
            if (route in shellRoutes) {
                PennyOrbButton(
                    stringResource(R.string.corner_ask_penny),
                    onAskPenny,
                    formKey = corner.opened,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = CornerInset, bottom = CornerInset),
                    still = corner.covered,
                )
            }
        }
        if (route in shellRoutes) {
            BottomBar(route, plus) { target ->
                nav.navigate(target) {
                    launchSingleTop = true
                    popUpTo(Routes.HOME)
                }
            }
        }
    }
}

/** Penny's corner mark: how many times the app has come to the front, whether something is drawn over the page, and its tap. */
private class CornerMark(val opened: Int, val covered: Boolean, val onAskPenny: () -> Unit)

private fun cornerMark(opened: Int, overlaysOpen: List<Boolean>, onAskPenny: () -> Unit) = CornerMark(opened, overlaysOpen.any { it }, onAskPenny)

/** Each time the app comes to the front, Penny's corner mark forms from fog again (Udit, 30 Nov 2026). */
@Composable
private fun rememberAppOpens(): Int {
    var opened by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { opened++ }
    return opened
}

/**
 * The two voice surfaces: the screen holding + opens, whose tick starts a new chat (Udit, 30 Nov 2026), and the Speak overlay
 * (P14 E4), opened here only from Settings → Internal testing; the Speak shortcut has its own window.
 */
private class VoiceScreens(screenState: MutableState<Boolean>, speakState: MutableState<Boolean>) {
    var screenOpen by screenState
    var speakOpen by speakState
    val hold = SpeakHold()
    val covering: Boolean get() = screenOpen || speakOpen
}

@Composable
private fun rememberVoiceScreens(): VoiceScreens {
    val screenState = rememberSaveable { mutableStateOf(false) }
    val speakState = rememberSaveable { mutableStateOf(false) }
    return remember { VoiceScreens(screenState, speakState) }
}

@Composable
private fun VoiceLayers(
    voice: VoiceScreens,
    route: String,
    onVoiceModel: () -> Unit,
    onWords: (String) -> Unit,
    onQuestion: (SpokenQuestion, afterForm: Boolean) -> Unit,
) {
    if (route in setOf(Routes.WELCOME, Routes.ONBOARDING)) return
    if (voice.screenOpen) {
        VoiceChatHost(
            holding = voice.hold.fingerDown,
            onSend = { words ->
                voice.screenOpen = false
                onWords(words)
            },
            onClose = { voice.screenOpen = false },
            onVoiceModel = onVoiceModel,
        )
    }
    if (voice.speakOpen) SpeakHost(onClose = { voice.speakOpen = false }, onVoiceModel = onVoiceModel, onQuestion = onQuestion)
}

private val CornerInset = 12.dp

/**
 * A spoken question that is waiting (LLD 22 §13, PP-D42) is asked once the app can show chat and nothing it was said with is still
 * open: the review form, or the logger a single entry fills. Entries need a moment to open their form, so the wait covers it.
 */
@Composable
private fun SpokenQuestions(inbox: SpokenInbox, route: String, entriesOpen: Boolean, ask: (SpokenQuestion) -> Unit) {
    val waiting by inbox.question.collectAsStateWithLifecycle()
    val askNow by rememberUpdatedState(ask)
    LaunchedEffect(waiting, route, entriesOpen) {
        if (waiting == null || entriesOpen || route in setOf(Routes.WELCOME, Routes.ONBOARDING)) return@LaunchedEffect
        delay(FORM_OPENS_MS)
        inbox.take()?.let(askNow)
    }
}

private const val FORM_OPENS_MS = 800L

/** What the + button does (step 9): tap logs, hold records through the Speak overlay, TalkBack gets the four kinds as actions. */
private fun plusActions(logger: AddViewModel, hold: SpeakHold, openSpeak: () -> Unit) =
    PlusActions(
        onTap = logger::openAdd,
        onHoldStart = {
            hold.held()
            openSpeak()
        },
        onRelease = hold::release,
        onExpense = { openLogger(logger, AddMode.EXPENSE) },
        onIncome = { openLogger(logger, AddMode.INCOME) },
        onTransfer = { openLogger(logger, AddMode.TRANSFER) },
        onSpeak = {
            hold.release()
            openSpeak()
        },
    )

/** TalkBack's Add expense / income / transfer on +: the logger opens already on that kind. */
private fun openLogger(logger: AddViewModel, mode: AddMode) {
    logger.openAdd()
    logger.setMode(mode)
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
private fun HomeEntry(nav: NavHostController, logger: AddViewModel, onAskPenny: () -> Unit) {
    HomeRoute(
        HomeActions(
            onSetBudget = {
                nav.navigate(Routes.BUDGET) {
                    launchSingleTop = true
                    popUpTo(Routes.HOME)
                }
            },
            onLog = { logger.openAdd() },
            onLogYesterday = { logger.openAdd(catchUp = true) },
            onBudget = {
                nav.navigate(Routes.BUDGET) {
                    launchSingleTop = true
                    popUpTo(Routes.HOME)
                }
            },
            onSettings = { nav.navigate(Routes.SETTINGS) },
            onCategories = { nav.navigate(Routes.CATEGORIES) },
            onAccounts = { nav.navigate(Routes.ACCOUNTS) },
            onAskPenny = onAskPenny,
        ),
    )
}

/** "+ New category" opens the dialog in place; the created id comes back through this entry's saved state (S-BU-14). */
@Composable
private fun BudgetEntry(entry: NavBackStackEntry, onNewCategory: () -> Unit) {
    val handle = entry.savedStateHandle
    val created by handle.getStateFlow<String?>(NEW_CATEGORY, null).collectAsStateWithLifecycle()
    BudgetRoute(
        newCategoryId = created,
        onNewCategory = onNewCategory,
        onNewCategoryHandled = { handle[NEW_CATEGORY] = null },
    )
}

@Composable
private fun BottomBar(current: String, plus: PlusActions, onNavigate: (String) -> Unit) {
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
                    .plusGesture(plus),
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

private const val EVIDENCE = "evidence"

/** Opens the screen chat asked for; with a finding's entries (an evidence chip), Records shows just those (LLD 23 §8.5). */
private fun NavController.openFromChat(screen: String, periodId: String?, entryIds: List<String>) {
    routeForChat(screen)?.let { navigate(it) { launchSingleTop = true } }
    if (screen == "records" && entryIds.isNotEmpty()) getBackStackEntry(Routes.RECORDS).savedStateHandle[EVIDENCE] = arrayOf(periodId.orEmpty()) + entryIds
}

/** The screen a chat message asked to open (P13 part G). Sections of Settings open Settings itself; chat never goes deeper. */
internal fun routeForChat(screenId: String): String? =
    when (screenId) {
        "home" -> Routes.HOME
        "records", "review" -> Routes.RECORDS
        "budget" -> Routes.BUDGET
        "analysis" -> Routes.ANALYSIS
        "categories" -> Routes.CATEGORIES
        "accounts" -> Routes.ACCOUNTS
        "app_lock" -> Routes.LOCK_SETTINGS
        "plans" -> Routes.plans()
        "settings", "backup", "export", "account", "delete_data" -> Routes.SETTINGS
        // "What do you know about me" and the old learned-words screen id (LLD 22 §11).
        "memory", "learned" -> Routes.MEMORY
        else -> null
    }

/** The Internal testing line for the local model (P13 part I4): its state, id, self-test and speed check, or why it failed. */
@Composable
private fun localModelText(
    model: app.pennypulse.core.ailocal.InstalledModel?,
    busy: Boolean,
): String {
    if (busy) return stringResource(R.string.local_model_busy)
    if (model == null) return ""
    val report = model.report?.let { stringResource(R.string.local_model_report, it.amountsRight, it.total, it.medianMs) }
    return when (model.state) {
        app.pennypulse.core.ailocal.InstallState.READY -> listOfNotNull(stringResource(R.string.local_model_ready), model.modelId, report)
        app.pennypulse.core.ailocal.InstallState.MARGINAL -> listOfNotNull(stringResource(R.string.local_model_marginal), model.modelId, report)
        app.pennypulse.core.ailocal.InstallState.FAILED -> listOfNotNull(stringResource(R.string.local_model_failed), model.reason)
        else -> listOf(stringResource(R.string.local_model_none))
    }.joinToString(" · ")
}

/** Settings → Internal testing (debug and internal builds): the step 5 stand-ins, the last crash and the local model (P13 part I4). */
@Composable
private fun settingsDevTools(
    appViewModel: AppViewModel,
    onAskPenny: () -> Unit,
    onSpeak: () -> Unit,
): SettingsDevTools? {
    if (!appViewModel.devTools) return null
    val lastCrash by appViewModel.lastCrash.collectAsStateWithLifecycle()
    val localModel by appViewModel.localModel.collectAsStateWithLifecycle()
    val modelBusy by appViewModel.modelBusy.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver
    // Any file can be picked: a runtime in this build reads it, or the install says why not.
    val pickModel = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { u -> appViewModel.loadModel { requireNotNull(resolver.openInputStream(u)) { "unreadable" } } }
    }
    LaunchedEffect(Unit) { appViewModel.readLocalModel() }
    val testData = settingsTestData()
    return SettingsDevTools(
        onTryReview = appViewModel::tryReview,
        onTryChat = {
            appViewModel.tryChat()
            onAskPenny()
        },
        onTrySpeak = onSpeak,
        lastCrash = lastCrash,
        onCopyCrash = appViewModel::copyCrash,
        onClearCrash = appViewModel::clearCrash,
        localModel = localModelText(localModel, modelBusy),
        onLoadModel = { if (!modelBusy) pickModel.launch(arrayOf("*/*")) },
        onRemoveModel = appViewModel::removeModel.takeIf { localModel?.usable == true },
        testData = testData,
    )
}

/** The Accounts page, and the same page with its "new account" form open (the card-bill hint's "Add as account", P18). */
private fun NavGraphBuilder.accountRoutes(nav: NavHostController) {
    composable(Routes.ACCOUNTS) { AccountsRoute(onBack = { nav.popBackStack() }) }
    composable(Routes.ACCOUNTS_NEW) { AccountsRoute(onBack = { nav.popBackStack() }, startNew = true) }
}
