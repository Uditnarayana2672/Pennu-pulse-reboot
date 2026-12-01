package app.pennypulse.domain.debt

import app.pennypulse.domain.model.Bucket
import java.time.LocalDate

/** The fields a debt can be wrong in, so a form can mark the right one. */
enum class DebtField { EMI_AMOUNT, EMIS_LEFT, DUE_DAY, TOTAL_OWED, DUE_ON, NAME }

/** One thing wrong with a debt. */
data class DebtProblem(val field: DebtField, val code: String)

/**
 * The one validator for a debt (DT-C8, P18 Phase 4): the category form, onboarding and the chat actions all call it, so they can
 * never disagree. Returns every problem, empty when the debt can be saved.
 */
object DebtValidator {
    const val MAX_DUE_DAY = 31

    /** An amount is above zero and within the one-entry cap (C-02), so no schedule maths can overflow. */
    private fun inRange(amount: app.pennypulse.domain.money.Money?) = amount != null && amount.minor in 1..app.pennypulse.domain.money.Money.MAX_ENTRY.minor

    fun validate(
        detail: DebtDetail,
        schedule: DebtSchedule,
        today: LocalDate = schedule.today(),
    ): List<DebtProblem> =
        buildList {
            when (detail.type) {
                DebtType.EMI -> {
                    if (!inRange(detail.emiAmount)) add(DebtProblem(DebtField.EMI_AMOUNT, "emi_amount_positive"))
                    if (detail.lastDueMonth == null || schedule.emisLeft(detail, today) < 1) add(DebtProblem(DebtField.EMIS_LEFT, "emis_left_at_least_one"))
                    detail.dueDay?.let { if (it !in 1..MAX_DUE_DAY) add(DebtProblem(DebtField.DUE_DAY, "due_day_1_to_31")) }
                }
                DebtType.BORROWED -> if (!inRange(detail.totalOwed)) add(DebtProblem(DebtField.TOTAL_OWED, "amount_owed_positive"))
                DebtType.ONE_TIME -> {
                    if (!inRange(detail.totalOwed)) add(DebtProblem(DebtField.TOTAL_OWED, "amount_owed_positive"))
                    if (detail.dueOn == null) add(DebtProblem(DebtField.DUE_ON, "due_date_required"))
                }
            }
        }
}

/** What changing a category's type does to its debt schedule (DT-C9). */
enum class DebtChange {
    /** Nothing to do for the schedule. */
    NONE,

    /** Becoming Debt: the debt form opens and its required fields must be filled before saving. */
    NEEDS_DETAILS,

    /** Leaving Debt: the schedule is soft-deleted, derived limits stop from the current period, and a flexibility must be chosen. */
    DROPS_DETAILS,
}

object DebtTypeRules {
    /** Debt flexibility is always 1 and never shown (DT-C3). */
    const val DEBT_FLEXIBILITY = 1

    fun change(
        from: Bucket?,
        to: Bucket,
    ): DebtChange =
        when {
            to == Bucket.DEBT && from != Bucket.DEBT -> DebtChange.NEEDS_DETAILS
            from == Bucket.DEBT && to != Bucket.DEBT -> DebtChange.DROPS_DETAILS
            else -> DebtChange.NONE
        }

    /** The flexibility a category of [bucket] is stored with: always 1 for Debt, whatever was asked; otherwise [requested]. */
    fun flexibilityFor(
        bucket: Bucket,
        requested: Int?,
    ): Int? = if (bucket == Bucket.DEBT) DEBT_FLEXIBILITY else requested

    /** Leaving Debt needs the user to choose a flexibility (1..5): there is nothing to fall back to. */
    fun needsFlexibilityChoice(
        change: DebtChange,
        requested: Int?,
    ): Boolean = change == DebtChange.DROPS_DETAILS && requested == null
}
