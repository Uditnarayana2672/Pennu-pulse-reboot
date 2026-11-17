package app.pennypulse.domain.result

import java.time.LocalDate

/**
 * Why a use case or action did not succeed (LLD 03 §3). Every error carries a message KEY,
 * never user-facing text: the UI turns the key into a localised string.
 * [Unexpected] holds a code only, so nothing about the user's data can be logged with it.
 */
sealed interface PennyError {
    val messageKey: String

    /** Every bad field at once, so a form can mark them all together. Map of field to problem key. */
    data class Validation(val fields: Map<String, String>) : PennyError {
        override val messageKey: String get() = "error_validation"
    }

    data object NotFound : PennyError {
        override val messageKey: String get() = "error_not_found"
    }

    data class Conflict(val reason: String) : PennyError {
        override val messageKey: String get() = "error_conflict"
    }

    data class NotAllowed(val reason: String) : PennyError {
        override val messageKey: String get() = "error_not_allowed"
    }

    data object Locked : PennyError {
        override val messageKey: String get() = "error_locked"
    }

    data class NeedsConfirmation(val promptKey: String) : PennyError {
        override val messageKey: String get() = promptKey
    }

    data class Unavailable(val retryable: Boolean) : PennyError {
        override val messageKey: String get() = "error_unavailable"
    }

    data class QuotaExhausted(val resetsOn: LocalDate) : PennyError {
        override val messageKey: String get() = "error_quota_exhausted"
    }

    data class Unexpected(val code: String) : PennyError {
        override val messageKey: String get() = "error_unexpected"
    }
}
