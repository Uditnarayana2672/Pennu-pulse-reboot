package app.pennypulse.core.auth

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.IntegrityTokenRequest
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Play Integrity (classic request): the nonce carries the binding, which the server compares with what it expects. */
class PlayIntegritySource(private val context: Context) : IntegrityTokenSource {
    override suspend fun token(binding: String): IntegrityResult = try {
        val request = IntegrityTokenRequest.builder().setNonce(binding).build()
        IntegrityResult.Ok(IntegrityManagerFactory.create(context).requestIntegrityToken(request).awaitOrThrow().token())
    } catch (e: com.google.android.play.core.integrity.IntegrityServiceException) {
        IntegrityResult.Unavailable("integrity_${e.errorCode}")
    } catch (_: IllegalStateException) {
        IntegrityResult.Unavailable("integrity_unavailable")
    }
}

private suspend fun <T> Task<T>.awaitOrThrow(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
    addOnFailureListener { if (continuation.isActive) continuation.resumeWith(Result.failure(it)) }
    addOnCanceledListener { continuation.cancel() }
}
