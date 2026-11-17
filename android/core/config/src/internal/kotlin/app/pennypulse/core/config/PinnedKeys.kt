package app.pennypulse.core.config

/** Testers' builds trust both keys (public halves). Fixed at build time; downloaded config can never add a key. */
internal object PinnedKeys {
    val keys: Map<String, String> = mapOf(
        "dev-1" to "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEBrQrFFzZxpLpftGQ/MGlzaUN9wKUNLfjpng12vUxYN7RBknd/dV2sLqsEzCAbsxvZl7UIW9VukRp/rItsr8JLQ==",
        "prod-1" to "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE2ZrBsuMsxQ5IWW7OM7G9fWBFqvEOHbEOL7S/uObtQgQ3fG9Bom8uKVO0j8EyBcPHkhh9RlHzLFhZiBTcPg5Gog==",
    )
}
