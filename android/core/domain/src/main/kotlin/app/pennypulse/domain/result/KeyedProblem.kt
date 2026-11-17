package app.pennypulse.domain.result

/**
 * A rule the user broke, thrown inside an adapter and returned at its edge as [PennyError.Validation] (LLD 03 §3, S1-C5).
 * [key] picks the words; [args] fill them. The exception message keeps today's English for logs and tests.
 */
interface KeyedProblem {
    val field: String
    val key: String
    val args: List<String>

    fun toError(): PennyError.Validation = PennyError.Validation(mapOf(field to key) + args.mapIndexed { i, a -> argKey(field, i) to a })

    companion object {
        /** Where argument [index] of [field]'s problem sits in [PennyError.Validation.fields]. */
        fun argKey(
            field: String,
            index: Int,
        ): String = "$field.$index"
    }
}

/** A bad input (a `require` that failed). */
class InvalidInputException(override val field: String, override val key: String, message: String, override val args: List<String> = emptyList()) :
    IllegalArgumentException(message),
    KeyedProblem

/** A state that forbids the write (a `check` that failed). */
class InvalidStateException(override val field: String, override val key: String, message: String, override val args: List<String> = emptyList()) :
    IllegalStateException(message),
    KeyedProblem
