package app.pennypulse.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.pennypulse.domain.theme.ThemeId
import java.io.File
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** PP-Q40: a fresh install starts in Lilac; an install that already has data keeps the Midnight it always had; a choice is never undone. */
class ThemeStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val scopes = mutableListOf<CoroutineScope>()

    private fun store(file: File = File(folder.root, "theme.preferences_pb")): ThemeStore {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also(scopes::add)
        return ThemeStore(PreferenceDataStoreFactory.create(scope = scope) { file })
    }

    @Test fun aFreshInstallStartsInLilacAndRemembersIt() = runBlocking {
        val store = store()
        assertEquals(ThemeId.LILAC, store.settle { false })
        // Even if data appears later, the choice made at first launch stands.
        assertEquals(ThemeId.LILAC, store.settle { true })
        assertEquals(ThemeId.LILAC, store.current())
    }

    @Test fun anInstallThatAlreadyHasDataKeepsMidnight() = runBlocking {
        val store = store()
        assertEquals(ThemeId.MIDNIGHT, store.settle { true })
        assertEquals(ThemeId.MIDNIGHT, store.settle { false })
        assertEquals(ThemeId.MIDNIGHT, store.current())
    }

    @Test fun aStoredChoiceIsNeverTouchedAndTheDataCheckIsNotAsked() = runBlocking {
        val store = store()
        store.set(ThemeId.PARCHMENT)
        assertEquals(ThemeId.PARCHMENT, store.settle { error("the data check must not run when a theme is stored") })
        store.set(ThemeId.MIDNIGHT)
        assertEquals(ThemeId.MIDNIGHT, store.settle { error("an explicit Midnight is a choice too") })
    }

    @Test fun aThemePickedWhileTheDataCheckRunsWins() = runBlocking {
        val store = store()
        val settled = store.settle {
            store.set(ThemeId.ROYAL)
            false
        }
        assertEquals(ThemeId.ROYAL, settled)
        assertEquals(ThemeId.ROYAL, store.current())
    }

    @Test fun anUnknownKeyStillMeansMidnight() {
        assertEquals(ThemeId.MIDNIGHT, ThemeId.parse(null))
        assertEquals(ThemeId.MIDNIGHT, ThemeId.parse("not-a-theme"))
        assertEquals(ThemeId.LILAC, ThemeId.parse("lilac"))
    }
}
