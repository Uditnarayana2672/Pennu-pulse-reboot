package app.pennypulse.domain.accounts

import java.time.Instant

data class BalanceObservation(val amountMinor: Long, val observedAt: Instant)

data class AccountMovement(
    val amountMinor: Long,
    val direction: String,
    val occurredAt: Instant,
    val transferRole: String? = null,
    val deleted: Boolean = false,
)

object AccountBalanceCalculator {
    /** Observations are in insertion order; the last inserted wins an equal-time tie. */
    fun calculateAt(observations: List<BalanceObservation>, txns: List<AccountMovement>, at: Instant): Long {
        val anchor = observations.filter { !it.observedAt.isAfter(at) }
            .fold<BalanceObservation, BalanceObservation?>(null) { latest, candidate ->
                if (latest == null || !candidate.observedAt.isBefore(latest.observedAt)) candidate else latest
            }
        return calculateDerivedBalance(anchor, txns, at)
    }

    fun calculateDerivedBalance(latestAnchor: BalanceObservation?, txns: List<AccountMovement>, at: Instant = Instant.MAX): Long {
        val anchor = requireNotNull(latestAnchor) { "No balance anchor exists at or before $at" }
        require(!anchor.observedAt.isAfter(at)) { "Balance anchor is after the requested time" }
        return txns.filter { !it.deleted && it.occurredAt.isAfter(anchor.observedAt) && !it.occurredAt.isAfter(at) }
            .fold(anchor.amountMinor) { balance, txn ->
                require(txn.amountMinor > 0) { "Transaction amount must be positive" }
                val signed = when (txn.direction) {
                    "in" -> txn.amountMinor
                    "out" -> -txn.amountMinor
                    "transfer" -> when (txn.transferRole) {
                        "from" -> -txn.amountMinor
                        "to" -> txn.amountMinor
                        else -> error("Transfer must have a from or to role")
                    }
                    else -> error("Unknown transaction direction: ${txn.direction}")
                }
                Math.addExact(balance, signed)
            }
    }
}
