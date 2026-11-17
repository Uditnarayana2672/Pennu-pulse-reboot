package app.pennypulse.domain.gate

/** Port: may the user use this feature right now? (LLD 05). Until step 3 the app wires a gate that allows everything. */
fun interface FeatureGate {
    fun canUse(key: String): Boolean
}
