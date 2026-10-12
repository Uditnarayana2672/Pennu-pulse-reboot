package app.pennypulse.core.backup

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.test.*
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DriveTransportTest {
    @Test fun renameUsesSupportedPostWithPatchOverride() = runTest {
        val connection = StubConnection(URL("https://www.googleapis.com/drive/v3/files/id"))
        val drive = GoogleDriveTransport({ "fresh-token" }, { connection })
        drive.rename("id", "PennyPulse-2026.ppb")
        assertEquals("POST", connection.requestMethod)
        assertEquals("PATCH", connection.getRequestProperty("X-HTTP-Method-Override"))
        assertEquals("Bearer fresh-token", connection.getRequestProperty("Authorization"))
        assertEquals("PennyPulse-2026.ppb", org.json.JSONObject(connection.sent.toString("UTF-8")).getString("name"))
        assertFalse(connection.instanceFollowRedirects)
        assertTrue(connection.disconnected)
    }

    @Test fun uploadRejectsUntrustedSessionBeforeSendingCiphertext() = runTest {
        var requests = 0
        val drive = GoogleDriveTransport({ "token" }, { url ->
            requests++
            StubConnection(url, "https://attacker.example/upload")
        })
        assertFailsWith<IllegalArgumentException> { drive.uploadTemp(byteArrayOf(1), emptyMap()) }
        assertEquals(1, requests)
    }

    private class StubConnection(url: URL, private val location: String? = null) : HttpURLConnection(url) {
        val sent = ByteArrayOutputStream()
        var disconnected = false
        override fun connect() = Unit
        override fun disconnect() {
            disconnected = true
        }
        override fun usingProxy() = false
        override fun getResponseCode() = 200
        override fun getInputStream() = "{}".byteInputStream()
        override fun getOutputStream() = sent
        override fun getHeaderField(name: String?): String? = if (name == "Location") location else null
    }
}
