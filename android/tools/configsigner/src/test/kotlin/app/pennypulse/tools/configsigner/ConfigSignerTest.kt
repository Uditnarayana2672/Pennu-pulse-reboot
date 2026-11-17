package app.pennypulse.tools.configsigner

import app.pennypulse.domain.result.PennyResult
import app.pennypulse.formats.ConfigVerifier
import java.io.File
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ConfigSignerTest {
    @Test fun whatTheToolSignsTheAppVerifierAccepts() {
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val source = """{"meta":{"schemaVersion":1,"configVersion":7,"channel":"test","issuedAt":"x"}}"""
        val signed = signBytes(source.toByteArray(), Base64.getEncoder().encodeToString(pair.private.encoded), "k1")
        val pub = Base64.getEncoder().encodeToString(pair.public.encoded)
        val result = ConfigVerifier(mapOf("k1" to pub)).verify(signed)
        assertEquals(7, assertIs<PennyResult.Ok<*>>(result).value.let { (it as app.pennypulse.formats.VerifiedConfig).configVersion })
    }

    @Test fun keygenRefusesAFolderInsideAGitRepository() {
        val repo = File.createTempFile("repo", "").apply {
            delete()
            mkdirs()
        }
        File(repo, ".git").mkdirs()
        assertTrue(insideGitRepository(File(repo, "keys")))
        assertFailsWith<ToolError> { keygen(File(repo, "keys"), "k1") }
        assertTrue(!File(repo, "keys").exists())
        repo.deleteRecursively()
    }

    @Test fun keygenWritesTheKeyOutsideARepository() {
        val dir = File.createTempFile("keys", "").apply {
            delete()
            mkdirs()
        }
        // The temp folder is outside any repo, so this must succeed.
        keygen(dir, "k2")
        assertTrue(File(dir, "k2.key").exists())
        dir.deleteRecursively()
    }
}
