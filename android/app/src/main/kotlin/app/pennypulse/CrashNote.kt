package app.pennypulse

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Debug and internal builds only: keeps the last crash's stack trace in app storage so a tester without adb can copy it from
 * Settings → Internal testing and send it. Nothing leaves the phone on its own; release builds never install it.
 */
@Singleton
class CrashNote @Inject constructor(@ApplicationContext private val context: Context, private val clock: Clock) {
    private val file = File(context.filesDir, FILE_NAME)

    /** Wraps the default handler: write the trace, then let the system crash the app as before. */
    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { file.writeText(describe(thread.name, error)) }
            previous?.uncaughtException(thread, error)
        }
    }

    fun read(): String? = runCatching { file.takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() } }.getOrNull()

    fun clear() {
        file.delete()
    }

    fun copy(text: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(FILE_NAME, text))
    }

    private fun describe(threadName: String, error: Throwable): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }
        return "Penny Pulse ${BuildConfig.VERSION_NAME} (${BuildConfig.BUILD_TYPE}) · ${Instant.now(clock)} · thread $threadName\n$trace"
    }

    private companion object {
        const val FILE_NAME = "last_crash.txt"
    }
}
