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

    override suspend fun set(theme: ThemeId) {
        store.edit { it[key] = theme.key }
    }
}
