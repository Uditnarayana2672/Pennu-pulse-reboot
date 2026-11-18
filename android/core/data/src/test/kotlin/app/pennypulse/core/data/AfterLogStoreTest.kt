package app.pennypulse.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.pennypulse.core.data.rules.AfterLogStore
import app.pennypulse.domain.rules.AfterLogPrefs
import app.pennypulse.domain.rules.QuoteMode
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** S4-C8, PP-D78: the three "After you log" settings live in the preferences file next to the theme; everything is on until the user says otherwise. */
class AfterLogStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val scopes = mutableListOf<CoroutineScope>()

    private fun store(): AfterLogStore {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also(scopes::add)
        return AfterLogStore(PreferenceDataStoreFactory.create(scope = scope) { folder.root.resolve("theme.preferences_pb") })
    }

    @Test fun everythingIsOnBeforeAnyChoice() = runBlocking {
        assertEquals(AfterLogPrefs(checkUnusualAmounts = true, quotes = QuoteMode.ON, insights = true), store().prefs.first())
    }

    @Test fun aChoiceIsKeptForAllThreeRows() = runBlocking {
        val store = store()
        val chosen = AfterLogPrefs(checkUnusualAmounts = false, quotes = QuoteMode.ENCOURAGING_ONLY, insights = false)
        store.set(chosen)
        assertEquals(chosen, store.prefs.first())
    }
}
