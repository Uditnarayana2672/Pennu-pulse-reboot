package app.pennypulse.core.entitlements

import java.time.LocalDate
import java.time.ZoneId

/** This month's cloud allowance as the server last reported it (LLD 05 `UsageSource`). */
data class Usage(val used: Int, val limit: Int?, val resetsOn: LocalDate)

fun interface UsageSource {
    fun usage(): Usage?
}

/** The server resets allowances on the 1st in India time. */
val USAGE_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

/** Remembers the allowance from the server's replies (`done.usesLeft`, `QuotaExhausted`), so it survives a restart. */
class UsageTracker(initial: Usage?, private val persist: (Usage?) -> Unit) : UsageSource {
    @Volatile private var current: Usage? = initial

    override fun usage(): Usage? = current

    /** A cloud question was answered: the server says how many uses are left of [limit] (null limit = unlimited). */
    fun answered(limit: Int?, usesLeft: Int?, resetsOn: LocalDate) {
        val used = if (limit != null && usesLeft != null) (limit - usesLeft).coerceAtLeast(0) else 0
        set(Usage(used, limit, resetsOn))
    }

    /** The server refused a question: the allowance is used up. */
    fun exhausted(used: Int, limit: Int, resetsOn: LocalDate) = set(Usage(used, limit, resetsOn))

    fun clear() = set(null)

    private fun set(usage: Usage?) {
        current = usage
        persist(usage)
    }
}

/** Port: can this phone run the local model? A stub today; the model step fills it (LLD 15). */
fun interface DeviceCapability {
    fun canRunLocalModel(): Boolean
}

/** Until the model ships there is no way to know, so the phone is assumed able (the pack is hidden in prod by a kill switch). */
object AssumedCapable : DeviceCapability {
    override fun canRunLocalModel(): Boolean = true
}
