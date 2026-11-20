package app.pennypulse.core.entitlements

/**
 * The entitlement keys this build trusts (public halves; the private key is only in the server's secrets). One server serves
 * every build type today, so every build pins the same key. A second key can be added here to rotate without an update.
 */
object PinnedEntKeys {
    val keys: Map<String, String> = mapOf(
        "ent-1" to "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEJ96a31jly2aE9fQ5/tR6o3siJPByJRUJVavY3oSf/PDBUnrVyx265TBzBv1tETgWztJ6pl45eGtAobqNJuZgAQ==",
    )
}
