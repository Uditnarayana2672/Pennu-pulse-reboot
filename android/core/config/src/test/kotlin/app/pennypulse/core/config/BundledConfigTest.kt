package app.pennypulse.core.config

import app.pennypulse.domain.result.PennyResult
import app.pennypulse.formats.ConfigVerifier
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/** The copies shipped inside the app must verify exactly like a download, against the keys this build pins. */
class BundledConfigTest {
    private fun verify(path: String) = ConfigVerifier(PinnedKeys.keys).verify(File("../../app/src/$path/assets/config/bundled.json").readText())

    @Test fun debugBundledCopyVerifiesWithTheDevKeyOnTheTestChannel() {
        val ok = verify("debug") as PennyResult.Ok
        assertEquals("test", ok.value.payload.meta.channel)
        assertEquals("dev-1", ok.value.keyId)
    }

    @Test fun internalBundledCopyIsTheTestChannelToo() {
        val ok = verify("internal") as PennyResult.Ok
        assertEquals("test", ok.value.payload.meta.channel)
    }

    @Test fun thisBuildPinsExactlyTheKeysItShould() {
        // Debug trusts only the dev key. The release and internal sets are checked by their own build.
        assertTrue(PinnedKeys.keys.keys == setOf("dev-1"))
    }
}
