package app.pennypulse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.data.home.HomeRepository
import app.pennypulse.core.ui.components.IconResolver
import app.pennypulse.domain.lock.AppLockSettings
import app.pennypulse.domain.repo.AppLockRepository
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.OnboardingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Where the app starts (architecture D3): no profile means Welcome, otherwise the shell. */
@HiltViewModel
class AppViewModel @Inject constructor(
    val onboarding: OnboardingRepository,
    home: HomeRepository,
    private val icons: IconCatalogRepository,
    lockRepo: AppLockRepository,
    val lock: AppLockCoordinator,
) : ViewModel() {
    private val _start = MutableStateFlow<String?>(null)
    val startRoute: StateFlow<String?> = _start.asStateFlow()
    private val _resolver = MutableStateFlow(IconResolver.Empty)
    val iconResolver: StateFlow<IconResolver> = _resolver.asStateFlow()

    /** Drives the notification dot (the comp's `notifDot`): shown until something is logged today. */
    val loggedToday: StateFlow<Boolean> =
        home.observe().map { it.streak.loggedToday }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val lockSettings: StateFlow<AppLockSettings> = lockRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppLockSettings())

    init {
        viewModelScope.launch {
            _resolver.value = IconResolver(icons.all())
            _start.value = if (onboarding.profileExists()) Routes.HOME else Routes.WELCOME
        }
    }
}

object Routes {
    const val WELCOME = "welcome"
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val RECORDS = "records"
    const val BUDGET = "budget"
    const val ANALYSIS = "analysis"
    const val ADD = "add"

    /** The + page with an optional pre-filled date (the never-miss-twice catch-up, S-HO-12). `add` alone still matches. */
    const val ADD_PATTERN = "add?date={date}"

    fun add(date: java.time.LocalDate?): String = if (date == null) ADD else "add?date=$date"
    const val CATEGORIES = "categories"
    const val CATEGORIES_NEW = "categories/new/{kind}"
    const val ACCOUNTS_NEW = "accounts/new"
    const val LOCK_SETTINGS = "lock-settings"
    const val SETTINGS = "settings"
    const val ACCOUNTS = "accounts"
    const val RESTORE = "restore"
    const val REPLAY = "replay"
    const val SET_PIN = "set-pin"
}
