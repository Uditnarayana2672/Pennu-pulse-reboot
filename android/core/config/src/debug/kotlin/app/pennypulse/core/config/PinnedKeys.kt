package app.pennypulse.core.config

/** Debug builds trust the dev key only (public half; the private key is outside the repo). */
internal object PinnedKeys {
    val keys: Map<String, String> = mapOf(
        "dev-1" to "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEBrQrFFzZxpLpftGQ/MGlzaUN9wKUNLfjpng12vUxYN7RBknd/dV2sLqsEzCAbsxvZl7UIW9VukRp/rItsr8JLQ==",
    )
}
