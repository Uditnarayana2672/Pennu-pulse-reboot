package app.pennypulse

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import app.pennypulse.core.data.TourStore
import app.pennypulse.core.ui.components.TourCopy
import app.pennypulse.core.ui.components.TourState
import app.pennypulse.core.ui.components.TourStep

/**
 * The first-run app tour, as a fixed script:
 *
 *  1. Home ⚙ Settings      tap it → Settings opens on 1b; Next → 2
 *  1b. Settings, themes     pick a theme (the tips follow it); Next → back to Home, 2
 *  2. Home ⋮                tap it → the menu opens and the tour waits for it to close; Next → 3
 *  3. + (bottom bar)        tap it → the + page; the tour resumes on return; Next → 4
 *  4. Budget (opened for you)    how to set a limit; Next → 5
 *  5. Records (opened for you)   Next → 6
 *  6. Analysis (opened for you)  Done → Home, finished
 *
 * "Skip tour" ends it at any step. Progress is saved after every step, so the tour survives the app being closed. Separately, the
 * first visit to Settings after the tour shows the theme tip (1b) on its own once.
 */
class TourDirector internal constructor(
    private val tour: TourState,
    private val context: Context,
    private val nav: NavHostController,
    private val appViewModel: AppViewModel,
) {
    /** The last step written: the saved copy arrives a few frames later, and until then this one is the truth. */
    internal var written: String? = null

    private fun save(value: String) {
        written = value
        appViewModel.setTourStep(value)
    }

    /** True while the standalone theme tip is shown (first Settings visit outside the tour). */
    internal var standalone by mutableStateOf(false)

    fun copy(step: TourStep): TourCopy {
        val (title, body) = when (step) {
            TourStep.SETTINGS -> R.string.tour_settings_title to R.string.tour_settings_body
            TourStep.THEMES -> R.string.tour_themes_title to R.string.tour_themes_body
            TourStep.MENU -> R.string.tour_menu_title to R.string.tour_menu_body
            TourStep.ADD -> R.string.tour_add_title to R.string.tour_add_body
            TourStep.BUDGET -> R.string.tour_budget_title to R.string.tour_budget_body
            TourStep.RECORDS -> R.string.tour_records_title to R.string.tour_records_body
            TourStep.ANALYSIS -> R.string.tour_analysis_title to R.string.tour_analysis_body
        }
        val last = step == TourStep.ANALYSIS && !standalone
        return TourCopy(
            title = context.getString(title),
            body = context.getString(body),
            counter = if (standalone) context.getString(R.string.tour_tip) else context.getString(R.string.tour_counter, number(step), SHOWN.size),
            next = context.getString(if (last) R.string.tour_done else R.string.tour_next),
            skip = context.getString(if (standalone) R.string.tour_close else R.string.tour_skip),
        )
    }

    fun next() {
        val step = tour.step ?: return
        if (standalone) {
            finishStandalone()
            return
        }
        when (step) {
            TourStep.THEMES -> {
                appViewModel.settingsIntroDone()
                go(TourStep.MENU)
                nav.popBackStack()
            }
            else -> go(afterNext(step))
        }
    }

    fun skip() {
        if (standalone) {
            finishStandalone()
        } else {
            tour.step = null
            save(TourStore.DONE)
        }
    }

    /** The spotlighted control was used for real: it does its own job, and the tour moves to where that leads. */
    fun targetTapped(step: TourStep) {
        if (standalone) return
        val next = when (step) {
            TourStep.SETTINGS -> TourStep.THEMES
            TourStep.MENU -> TourStep.ADD
            TourStep.ADD -> TourStep.BUDGET
            else -> return
        }
        tour.step = next
        save(next.name)
    }

    internal fun go(step: TourStep?) {
        // Move the on-screen step now: the saved one arrives a frame later, and the tab effect must not act on the old step.
        tour.step = step
        if (step == null) {
            save(TourStore.DONE)
            navigateTab(Routes.HOME)
        } else {
            save(step.name)
        }
    }

    internal fun navigateTab(route: String) {
        nav.navigate(route) {
            launchSingleTop = true
            popUpTo(Routes.HOME)
        }
    }

    private fun finishStandalone() {
        appViewModel.settingsIntroDone()
        standalone = false
        tour.step = null
    }

    companion object {
        /** The steps the counter counts; the theme tip shares the Settings number. */
        private val SHOWN = listOf(TourStep.SETTINGS, TourStep.MENU, TourStep.ADD, TourStep.BUDGET, TourStep.RECORDS, TourStep.ANALYSIS)

        fun number(step: TourStep): Int = if (step == TourStep.THEMES) 1 else SHOWN.indexOf(step) + 1

        fun afterNext(step: TourStep): TourStep? = when (step) {
            TourStep.SETTINGS, TourStep.THEMES -> TourStep.MENU
            TourStep.MENU -> TourStep.ADD
            TourStep.ADD -> TourStep.BUDGET
            TourStep.BUDGET -> TourStep.RECORDS
            TourStep.RECORDS -> TourStep.ANALYSIS
            TourStep.ANALYSIS -> null
        }

        /** The tab a step opens by itself. */
        fun tabFor(step: TourStep): String? = when (step) {
            TourStep.BUDGET -> Routes.BUDGET
            TourStep.RECORDS -> Routes.RECORDS
            TourStep.ANALYSIS -> Routes.ANALYSIS
            else -> null
        }
    }
}

private val shellTabs = setOf(Routes.HOME, Routes.RECORDS, Routes.BUDGET, Routes.ANALYSIS)

/** Keeps [tour] in step with the saved progress and the current screen, and opens the tabs the script visits by itself. */
@Composable
internal fun rememberTourDirector(tour: TourState, nav: NavHostController, route: String, appViewModel: AppViewModel): TourDirector {
    val context = LocalContext.current
    val director = remember(tour, nav) { TourDirector(tour, context, nav, appViewModel) }
    tour.onTargetTapped = director::targetTapped
    val stored by appViewModel.tourStep.collectAsStateWithLifecycle()
    val introSeen by appViewModel.settingsIntroSeen.collectAsStateWithLifecycle()

    LaunchedEffect(stored, route, introSeen) {
        if (director.written == stored) director.written = null // the saved copy has caught up
        @Suppress("NAME_SHADOWING")
        val stored = if (stored == TOUR_LOADING) stored else director.written ?: stored
        when {
            stored == TOUR_LOADING -> Unit
            // First time on Home with a budget: start.
            stored == null -> if (route == Routes.HOME) director.go(TourStep.SETTINGS)
            stored != TourStore.DONE -> {
                director.standalone = false
                tour.step = TourStep.entries.firstOrNull { it.name == stored }
            }
            route == Routes.SETTINGS && !introSeen -> {
                director.standalone = true
                tour.step = TourStep.THEMES
            }
            !(director.standalone && route == Routes.SETTINGS) -> {
                director.standalone = false
                tour.step = null
            }
        }
    }

    var previous by remember { mutableStateOf(route) }
    LaunchedEffect(tour.step, route) {
        val step = tour.step
        if (step != null && !director.standalone) {
            val tab = TourDirector.tabFor(step)
            if (tab != null && route in shellTabs && route != tab) director.navigateTab(tab)
            // Backed out of Settings without pressing Next on the theme tip: carry on from the menu.
            if (step == TourStep.THEMES && route == Routes.HOME && previous == Routes.SETTINGS) director.go(TourStep.MENU)
        }
        previous = route
    }
    return director
}
