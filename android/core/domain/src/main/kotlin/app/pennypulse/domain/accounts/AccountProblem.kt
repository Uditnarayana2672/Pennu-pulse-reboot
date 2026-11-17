package app.pennypulse.domain.accounts

import app.pennypulse.domain.result.InvalidInputException
import app.pennypulse.domain.result.InvalidStateException

/** Account rules the user can break, as message keys (P8 part E). Arguments are listed where the words need them. */
enum class AccountProblem(val key: String) {
    NAME_REQUIRED("account_name_required"),
    TYPE_NOT_OFFERED("account_type_not_offered"),
    OPENING_BALANCE_REQUIRED("account_opening_balance_required"),

    /** Argument: the normalised name. */
    NAME_TAKEN("account_name_taken"),
    DEFAULT_TAKEN("account_default_taken"),

    /** Argument: how many transactions point at it. */
    IN_USE("account_in_use"),

    /** Argument: the account id. */
    NOT_FOUND("account_not_found"),
    ;

    fun input(
        message: String,
        vararg args: String,
    ) = InvalidInputException(FIELD, key, message, args.toList())

    fun state(
        message: String,
        vararg args: String,
    ) = InvalidStateException(FIELD, key, message, args.toList())

    companion object {
        const val FIELD = "account"

        fun fromKey(key: String?): AccountProblem? = entries.firstOrNull { it.key == key }
    }
}
