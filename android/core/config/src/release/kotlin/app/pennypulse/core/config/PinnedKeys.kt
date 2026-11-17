package app.pennypulse.core.config

/** Release builds trust the prod key only (public half; the private key is outside the repo). */
internal object PinnedKeys {
    val keys: Map<String, String> = mapOf(
        "prod-1" to "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE2ZrBsuMsxQ5IWW7OM7G9fWBFqvEOHbEOL7S/uObtQgQ3fG9Bom8uKVO0j8EyBcPHkhh9RlHzLFhZiBTcPg5Gog==",
    )
}
