package app.pennypulse.domain.gate

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** P9 A2: docs/formats/feature-keys.txt is append-only. A key may be added, never removed or renamed. */
class FeatureKeysTest {
    private val listed = File("../../../docs/formats/feature-keys.txt").readLines().map { it.trim() }.filter { it.isNotEmpty() }

    @Test fun everyListedKeyStillExistsInCode() {
        val missing = listed - FeatureKeys.ALL.toSet()
        assertTrue(missing.isEmpty(), "feature keys removed or renamed: $missing")
    }

    @Test fun allConstantsAreDistinctAndListed() {
        assertEquals(FeatureKeys.ALL.size, FeatureKeys.ALL.toSet().size)
        val unlisted = FeatureKeys.ALL - listed.toSet()
        assertTrue(unlisted.isEmpty(), "add new keys to docs/formats/feature-keys.txt: $unlisted")
    }

    @Test fun lld05KeysAreAllPresent() {
        assertEquals(14, FeatureKeys.ALL.size)
        assertEquals(setOf("screens_all", "reads_basic"), FeatureKeys.ALWAYS_ON)
    }
}
