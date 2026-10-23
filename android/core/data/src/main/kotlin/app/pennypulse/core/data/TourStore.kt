package app.pennypulse.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Where the first-run tour is: null before it starts, a step name while it runs, [DONE] once finished or skipped.
 * Kept beside the theme (same small DataStore) because both are read before the first screen and neither is user data.
 */
@Singleton
class TourStore @Inject constructor(@ThemeDataStore private val store: DataStore<Preferences>) {
    private val stepKey = stringPreferencesKey("tour_step")
    private val introKey = booleanPreferencesKey("settings_intro_seen")

    val step: Flow<String?> = store.data.map { it[stepKey] }.distinctUntilChanged()
    val settingsIntroSeen: Flow<Boolean> = store.data.map { it[introKey] ?: false }.distinctUntilChanged()

    suspend fun current(): String? = step.first()

    suspend fun setStep(step: String) {
        store.edit { it[stepKey] = step }
    }

    suspend fun setSettingsIntroSeen() {
        store.edit { it[introKey] = true }
    }

    /** "Replay app tour" in Settings. */
    suspend fun restart() {
        store.edit {
            it.remove(stepKey)
            it.remove(introKey)
        }
    }

    companion object {
        const val DONE = "done"
    }
}
