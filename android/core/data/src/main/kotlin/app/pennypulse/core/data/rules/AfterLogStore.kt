package app.pennypulse.core.data.rules

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.pennypulse.core.data.ThemeDataStore
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.rules.AfterLogPrefs
import app.pennypulse.domain.rules.QuoteMode
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Settings → After you log (S4-C8), kept in the same preferences file as the theme (PP-D78). Not part of the backup. */
@Singleton
class AfterLogStore @Inject constructor(@ThemeDataStore private val store: DataStore<Preferences>) : AfterLogPreferences {
    override val prefs: Flow<AfterLogPrefs> = store.data.map { p ->
        AfterLogPrefs(
            checkUnusualAmounts = p[CHECK] ?: true,
            quotes = p[QUOTES]?.let { stored -> QuoteMode.entries.firstOrNull { it.name == stored } } ?: QuoteMode.ON,
            insights = p[INSIGHTS] ?: true,
        )
    }.distinctUntilChanged()

    override suspend fun set(prefs: AfterLogPrefs) {
        store.edit {
            it[CHECK] = prefs.checkUnusualAmounts
            it[QUOTES] = prefs.quotes.name
            it[INSIGHTS] = prefs.insights
        }
    }

    private companion object {
        val CHECK = booleanPreferencesKey("after_log_check_unusual")
        val QUOTES = stringPreferencesKey("after_log_quotes")
        val INSIGHTS = booleanPreferencesKey("after_log_insights")
    }
}
