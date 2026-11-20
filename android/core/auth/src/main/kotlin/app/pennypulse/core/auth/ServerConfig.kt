package app.pennypulse.core.auth

/**
 * Where the thin server is and which Google client the sign-in token is for. Both are public values, set per build
 * by :app. An empty [googleWebClientId] means sign-in is not set up yet: the app says so instead of failing oddly.
 */
data class ServerConfig(val baseUrl: String, val googleWebClientId: String) {
    val signInConfigured: Boolean get() = googleWebClientId.isNotBlank()

    fun url(function: String): String = "${baseUrl.trimEnd('/')}/$function"
}
