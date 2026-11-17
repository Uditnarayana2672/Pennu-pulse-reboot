package app.pennypulse.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.pennypulse.domain.port.ThemePreference
import app.pennypulse.domain.theme.ThemeId
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class ThemeDataStore

/** The selected theme, in its own DataStore file so it can be read before anything else on launch. */
@Singleton
class ThemeStore @Inject constructor(@ThemeDataStore private val store: DataStore<Preferences>) : ThemePreference {
    private val key = stringPreferencesKey("theme")

    override val theme: Flow<ThemeId> = store.data.map { ThemeId.parse(it[key]) }.distinctUntilChanged()

    suspend fun current(): ThemeId = theme.first()

    /**
     * The theme at launch. With nothing stored yet the choice is made once and written down: an install that already has data
     * ([hasData]) keeps Midnight, the look it always had; a fresh install gets [ThemeId.NEW_INSTALL_DEFAULT] (PP-Q40). A stored
     * choice, even Midnight, is never touched, so [hasData] is not asked again.
     */
    suspend fun settle(hasData: suspend () -> Boolean): ThemeId {
        store.data.first()[key]?.let { return ThemeId.parse(it) }
        val chosen = if (hasData()) ThemeId.MIDNIGHT else ThemeId.NEW_INSTALL_DEFAULT
        var result = chosen
        store.edit { prefs ->
            // A theme picked while the data check ran wins.
            prefs[key]?.let { result = ThemeId.parse(it) } ?: run { prefs[key] = chosen.key }
        }
        return result
    }

    override suspend fun set(theme: ThemeId) {
        store.edit { it[key] = theme.key }
    }
}
