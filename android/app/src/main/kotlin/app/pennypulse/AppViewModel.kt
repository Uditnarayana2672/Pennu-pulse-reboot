package app.pennypulse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.ailocal.InstalledModel
import app.pennypulse.core.ailocal.LocalModelInstaller
import app.pennypulse.core.ailocal.LocalModelStore
import app.pennypulse.core.data.ThemeStore
import app.pennypulse.core.data.TourStore
import app.pennypulse.core.ui.components.IconResolver
import app.pennypulse.domain.lock.AppLockSettings
import app.pennypulse.domain.repo.AppLockRepository
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.OnboardingRepository
import app.pennypulse.domain.theme.ThemeId
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Where the app starts (architecture D3): no profile means Welcome, otherwise the shell. */
@HiltViewModel
class AppViewModel @Inject constructor(
    val onboarding: OnboardingRepository,
    private val icons: IconCatalogRepository,
    lockRepo: AppLockRepository,
    val lock: AppLockCoordinator,
    themeStore: ThemeStore,
    private val tour: TourStore,
    private val demo: DevDemo,
    private val crashNote: CrashNote,
    private val modelInstaller: LocalModelInstaller,
    private val modelStore: LocalModelStore,
    val spoken: SpokenInbox,
) : ViewModel() {
    /** Settings → Internal testing (debug and internal builds only): step 5's stand-ins for voice and live answers. */
    val devTools: Boolean = BuildConfig.BUILD_TYPE != RELEASE

    private val _lastCrash = MutableStateFlow<String?>(null)

    /** The last crash's stack trace, kept by [CrashNote] in test builds so it can be copied without adb. */
    val lastCrash: StateFlow<String?> = _lastCrash.asStateFlow()

    fun copyCrash() {
        _lastCrash.value?.let(crashNote::copy)
    }

    fun clearCrash() {
        crashNote.clear()
        _lastCrash.value = null
    }

    fun tryReview() {
        if (devTools) viewModelScope.launch { demo.voiceBatch() }
    }

    fun tryChat() {
        if (devTools) viewModelScope.launch { demo.chatAnswer() }
    }

    private val _localModel = MutableStateFlow<InstalledModel?>(null)

    /** P13 part I4 (test builds): the local model loaded from a file, its self-test and speed check; null while being read. */
    val localModel: StateFlow<InstalledModel?> = _localModel.asStateFlow()
    private val _modelBusy = MutableStateFlow(false)
    val modelBusy: StateFlow<Boolean> = _modelBusy.asStateFlow()

    fun readLocalModel() {
        if (devTools) viewModelScope.launch { _localModel.value = modelStore.read().settled() }
    }

    /** Copies the picked file into the model folder, loads it, runs the 20-sentence self-test, and keeps it only if it loaded. */
    fun loadModel(open: () -> java.io.InputStream) {
        if (!devTools || _modelBusy.value) return
        _modelBusy.value = true
        viewModelScope.launch {
            _localModel.value = modelInstaller.install(open)
            _modelBusy.value = false
        }
    }

    fun removeModel() {
        if (devTools) viewModelScope.launch { _localModel.value = modelInstaller.remove() }
    }

    /** The saved tour step: [TOUR_LOADING] until DataStore answers, then null (not started), a step name, or [TourStore.DONE]. */
    val tourStep: StateFlow<String?> = tour.step.stateIn(viewModelScope, SharingStarted.Eagerly, TOUR_LOADING)
    val settingsIntroSeen: StateFlow<Boolean> = tour.settingsIntroSeen.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    private val _open = MutableStateFlow<String?>(null)

    /** A screen a notification asked for, consumed once the app is unlocked. */
    val openRequest: StateFlow<String?> = _open.asStateFlow()

    fun requestOpen(route: String) {
        _open.value = route
    }

    fun openHandled() {
        _open.value = null
    }

    fun setTourStep(step: String) {
        viewModelScope.launch { tour.setStep(step) }
    }

    fun settingsIntroDone() {
        viewModelScope.launch { tour.setSettingsIntroSeen() }
    }

    fun replayTour() {
        viewModelScope.launch { tour.restart() }
    }

    /**
     * The chosen theme. The small DataStore read is awaited once so the first frame is already in the right theme, never a flash of
     * another one. With nothing stored, an install that already has a profile keeps Midnight and a fresh install starts in Lilac.
     */
    val theme: StateFlow<ThemeId> =
        themeStore.theme.stateIn(viewModelScope, SharingStarted.Eagerly, runBlocking { themeStore.settle { onboarding.profileExists() } })
    private val _start = MutableStateFlow<String?>(null)
    val startRoute: StateFlow<String?> = _start.asStateFlow()
    private val _resolver = MutableStateFlow(IconResolver.Empty)
    val iconResolver: StateFlow<IconResolver> = _resolver.asStateFlow()
    val lockSettings: StateFlow<AppLockSettings> = lockRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppLockSettings())

    init {
        // Two independent reads: run them side by side so the start route is not queued behind the icon catalogue (S-NF-1).
        viewModelScope.launch {
            val catalogue = async { icons.all() }
            _start.value = if (onboarding.profileExists()) Routes.HOME else Routes.WELCOME
            _resolver.value = IconResolver(catalogue.await())
        }
        if (devTools) viewModelScope.launch(Dispatchers.IO) { _lastCrash.value = crashNote.read() }
    }
}

const val TOUR_LOADING = "loading"

/** The build type that never shows Settings → Internal testing. */
private const val RELEASE = "release"

object Routes {
    /** Not a destination: an open request that shows the Ask Penny overlay (the app shortcut). */
    const val ASK_PENNY = "ask-penny"
    const val WELCOME = "welcome"
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val RECORDS = "records"
    const val BUDGET = "budget"
    const val ANALYSIS = "analysis"
    const val ADD = "add"
    const val CATEGORIES = "categories"
    const val LOCK_SETTINGS = "lock-settings"
    const val SETTINGS = "settings"
    const val ACCOUNTS = "accounts"
    const val ACCOUNTS_NEW = "accounts/new"
    const val MEMORY = "memory"
    const val RESTORE = "restore"
    const val REPLAY = "replay"
    const val VOICE_MODEL = "voice-model"
    const val LICENCES = "licences"
    const val SET_PIN = "set-pin?change={change}"

    /** The plans screen; [focus] is the plan to scroll to when the person arrives from a lock. */
    const val PLANS = "plans?focus={focus}"
    const val PLANS_ARG_FOCUS = "focus"

    fun plans(focus: String? = null): String = if (focus == null) "plans" else "plans?focus=$focus"
}
