package app.pennypulse

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.DialogHeader
import app.pennypulse.core.ui.components.LocalLockSafe
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyDialog
import app.pennypulse.core.ui.components.ProvideIcons
import app.pennypulse.core.ui.components.ToastHost
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.voice.SpokenQuestion
import app.pennypulse.feature.accounts.NewAccountDialog
import app.pennypulse.feature.add.AddViewModel
import app.pennypulse.feature.add.LoggerHost
import app.pennypulse.feature.categories.NewCategoryDialog
import app.pennypulse.feature.speak.R as SpeakR
import app.pennypulse.feature.speak.ReviewHost
import app.pennypulse.feature.speak.ReviewViewModel
import app.pennypulse.feature.speak.SpeakHost
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay

/**
 * The app shortcuts' window (step 9, PP-D20): a see-through screen over whatever the phone was showing, so the full app never opens.
 * [MODE_ADD] asks Expense, Income or Transfer and then shows the logger; [MODE_SPEAK] starts recording at once and ends in the voice
 * result form or the filled logger. When the app lock is on the window is lock-safe (PP-D21): entries can be added, no balance, budget
 * or history is shown, and spoken words are not sent to the cloud. Tapping outside what is showing, or Back, closes it.
 */
@AndroidEntryPoint
class QuickAddActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()

    /** The latest shortcut's kind. A second shortcut tap while the window is up arrives in [onNewIntent] and starts that one afresh. */
    private var mode by mutableStateOf(MODE_ADD)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bar = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_ADD
        setContent {
            val theme by appViewModel.theme.collectAsStateWithLifecycle()
            val icons by appViewModel.iconResolver.collectAsStateWithLifecycle()
            val locked by appViewModel.lock.locked.collectAsStateWithLifecycle()
            PennyTheme(theme) {
                ProvideIcons(icons) {
                    ToastHost {
                        // Not read yet counts as locked, so nothing private flashes up before the lock state is known.
                        CompositionLocalProvider(LocalLockSafe provides (locked != false)) {
                            key(mode) {
                                QuickAddContent(
                                    mode,
                                    onFinish = ::finish,
                                    onVoiceModel = { openInApp(MainActivity.OPEN_VOICE_MODEL) },
                                    // This window can't show chat, so a spoken question goes on in the app (LLD 22 §13).
                                    onQuestion = { question ->
                                        appViewModel.spoken.put(question)
                                        openInApp(MainActivity.OPEN_SPOKEN)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_ADD
    }

    private fun openInApp(open: String) {
        startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, open).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        const val EXTRA_MODE = "quick_mode"
        const val MODE_ADD = "add"
        const val MODE_SPEAK = "speak"

        fun intent(context: Context, mode: String): Intent =
            Intent(context, QuickAddActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(EXTRA_MODE, mode)
    }
}

private enum class QuickStage { CHOOSE, LOGGER, SPEAK, AFTER }

/** How long a result stays up before the window closes on its own when nothing else happens (the toast leaves first). */
private const val GRACE_MS = 1_000L

@Composable
private fun QuickAddContent(mode: String, onFinish: () -> Unit, onVoiceModel: () -> Unit, onQuestion: (SpokenQuestion) -> Unit) {
    val logger: AddViewModel = hiltViewModel()
    val review: ReviewViewModel = hiltViewModel()
    val toast = LocalToast.current
    var stage by rememberSaveable {
        mutableStateOf(if (mode == QuickAddActivity.MODE_SPEAK) QuickStage.SPEAK else QuickStage.CHOOSE)
    }
    val loggerOpen = logger.state.collectAsStateWithLifecycle().value.open
    val reviewOpen = review.state.collectAsStateWithLifecycle().value.open
    var dialog by rememberSaveable { mutableStateOf<AddMode?>(null) }
    var accountDialog by rememberSaveable { mutableStateOf(false) }
    // A question said with entries: asked in the app once they are saved or discarded (PP-D42).
    var afterEntries by remember { mutableStateOf<SpokenQuestion?>(null) }
    // The logger opens a moment after it is asked to, so "closed" only counts once it has been seen open.
    var seenOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(loggerOpen) { if (loggerOpen) seenOpen = true }
    // When nothing is open any more and the toast has gone the window has nothing left to show. A short grace covers the gap between
    // a result and its toast, form or logger.
    LaunchedEffect(stage, loggerOpen, reviewOpen, toast.current, seenOpen) {
        val done = when (stage) {
            QuickStage.LOGGER -> seenOpen && !loggerOpen
            QuickStage.AFTER -> !loggerOpen && !reviewOpen
            QuickStage.CHOOSE, QuickStage.SPEAK -> false
        }
        if (done && !reviewOpen && toast.current == null) {
            delay(GRACE_MS)
            afterEntries?.let(onQuestion) ?: onFinish()
        }
    }
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures { onFinish() }
        },
    ) {
        when (stage) {
            QuickStage.CHOOSE -> KindChooser(
                onPick = { kind ->
                    logger.openAdd()
                    logger.setMode(kind)
                    stage = QuickStage.LOGGER
                },
                onDismiss = onFinish,
            )
            QuickStage.SPEAK -> SpeakHost(
                onClose = { stage = QuickStage.AFTER },
                onVoiceModel = onVoiceModel,
                onQuestion = { question, afterForm -> if (afterForm) afterEntries = question else onQuestion(question) },
            )
            QuickStage.LOGGER, QuickStage.AFTER -> Unit
        }
        LoggerHost(logger, onNewCategory = { dialog = it }, onNewAccount = { accountDialog = true }, onVoiceModel = onVoiceModel)
        ReviewHost(review) { e -> logger.openFilled(e.mode, e.amount, e.categoryId, e.accountId, e.date, e.note) }
        dialog?.let { kind ->
            NewCategoryDialog(
                if (kind == AddMode.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE,
                onCreated = {
                    logger.categoryCreated(it)
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
        if (accountDialog) {
            NewAccountDialog(
                onCreated = {
                    logger.accountCreated(it)
                    accountDialog = false
                },
                onDismiss = { accountDialog = false },
            )
        }
    }
}

/** The + shortcut's first step: what kind of entry. Three buttons, nothing else (least friction). */
@Composable
private fun KindChooser(onPick: (AddMode) -> Unit, onDismiss: () -> Unit) {
    val title = stringResource(R.string.nav_add)
    PennyDialog(title, onDismiss, centered = true) {
        DialogHeader(title, onDismiss)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
            PennyButton(stringResource(SpeakR.string.plus_expense), { onPick(AddMode.EXPENSE) }, Modifier.fillMaxWidth())
            PennyButton(stringResource(SpeakR.string.plus_income), { onPick(AddMode.INCOME) }, Modifier.fillMaxWidth(), style = ButtonStyle.Quiet)
            PennyButton(stringResource(SpeakR.string.plus_transfer), { onPick(AddMode.TRANSFER) }, Modifier.fillMaxWidth(), style = ButtonStyle.Quiet)
        }
    }
}
