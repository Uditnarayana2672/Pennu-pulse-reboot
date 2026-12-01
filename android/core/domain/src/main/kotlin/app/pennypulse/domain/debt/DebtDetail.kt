package app.pennypulse.domain.debt

import app.pennypulse.domain.money.Money
import java.time.LocalDate
import java.time.YearMonth

/** What kind of debt a Debt category carries (P18, DT-C2). */
enum class DebtType(val stored: String) {
    /** A loan paid in monthly instalments. */
    EMI("emi"),

    /** Money borrowed from someone, with no fixed schedule. */
    BORROWED("borrowed"),

    /** Any other debt that falls due once. */
    ONE_TIME("one_time"),
    ;

    /** The icon a new debt of this type starts with (the icon picker still works as for any category). */
    val defaultIcon: String
        get() = when (this) {
            EMI -> "tabler:receipt"
            BORROWED -> "tabler:users"
            ONE_TIME -> "tabler:wallet"
        }

    companion object {
        fun parse(stored: String): DebtType? = entries.firstOrNull { it.stored == stored }

        /** The icon a category carries before the user picks one, and the defaults above: all of them are replaced when the type changes. */
        const val UNSET_ICON = "tabler:dots"

        val defaultIcons: Set<String> = entries.map { it.defaultIcon }.toSet() + UNSET_ICON
    }
}

/**
 * What a form, onboarding or a chat action supplies for a debt, before it has a category or a creation day. Same fields as
 * [DebtDetail]; [toDetail] completes it.
 */
data class DebtInput(
    val type: DebtType,
    val emiAmount: Money? = null,
    val lastDueMonth: YearMonth? = null,
    val dueDay: Int? = null,
    val totalOwed: Money? = null,
    val counterparty: String? = null,
    val dueOn: LocalDate? = null,
) {
    fun toDetail(
        categoryId: String,
        createdOn: LocalDate,
    ) = DebtDetail(categoryId, type, createdOn, emiAmount, lastDueMonth, dueDay, totalOwed, counterparty, dueOn)
}

/**
 * The schedule of one Debt category (DT-C2). Which fields are used depends on [type]:
 *  - [DebtType.EMI]: [emiAmount], [lastDueMonth] and optionally [dueDay];
 *  - [DebtType.BORROWED]: [totalOwed], optionally [dueOn];
 *  - [DebtType.ONE_TIME]: [totalOwed] and [dueOn].
 * [counterparty] is the lender or the person owed. [createdOn] is the local date the debt was entered: what was already spent on the
 * category before it does not reduce what is owed. The amount still owed is computed, never stored.
 */
data class DebtDetail(
    val categoryId: String,
    val type: DebtType,
    val createdOn: LocalDate,
    val emiAmount: Money? = null,
    val lastDueMonth: YearMonth? = null,
    val dueDay: Int? = null,
    val totalOwed: Money? = null,
    val counterparty: String? = null,
    val dueOn: LocalDate? = null,
)
