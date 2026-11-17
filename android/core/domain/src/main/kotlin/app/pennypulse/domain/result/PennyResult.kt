package app.pennypulse.domain.result

/**
 * What every new use case and action returns (LLD 03 §3). No exception crosses a layer boundary:
 * adapters catch their own and turn them into [PennyError.Unavailable] or [PennyError.Unexpected].
 */
sealed interface PennyResult<out T> {
    data class Ok<out T>(val value: T) : PennyResult<T>

    data class Err(val error: PennyError) : PennyResult<Nothing>
}

inline fun <T, R> PennyResult<T>.map(transform: (T) -> R): PennyResult<R> =
    when (this) {
        is PennyResult.Ok -> PennyResult.Ok(transform(value))
        is PennyResult.Err -> this
    }

inline fun <T, R> PennyResult<T>.flatMap(transform: (T) -> PennyResult<R>): PennyResult<R> =
    when (this) {
        is PennyResult.Ok -> transform(value)
        is PennyResult.Err -> this
    }

fun <T> PennyResult<T>.getOrNull(): T? = (this as? PennyResult.Ok)?.value
