package app.pennypulse.domain.debt

import app.pennypulse.domain.money.ExpressionEvaluator
import app.pennypulse.domain.money.ExpressionResult
import app.pennypulse.domain.money.Money
import java.time.LocalDate
import java.time.YearMonth

/**
 * What the debt fields hold while the user types (P18): the category form, the debt sheet and onboarding's mini-form share it, so the
 * three can never disagree about what is valid. Text fields stay text; [toInput] reads them, and [problems] is [DebtValidator]'s answer.
 * [amount] is the monthly EMI for an EMI and the amount owed for the other two. There is no lender field (Udit, 2 Dec).
 */
data class DebtDraft(
    val type: DebtType = DebtType.EMI,
    val amount: String = "",
    val emisLeft: String = "",
    val dueDay: String = "",
    val counterparty: String = "",
    val dueOn: LocalDate? = null,
) {
    /** The live "Last EMI: Mar 2028" line: null until EMIs left holds a whole number from 1. */
    fun lastEmi(schedule: DebtSchedule): YearMonth? =
        emisLeft.trim().toIntOrNull()?.takeIf { it >= 1 }?.let { schedule.lastEmiMonth(it) }

    fun toInput(schedule: DebtSchedule): DebtInput =
        when (type) {
            DebtType.EMI -> DebtInput(DebtType.EMI, emiAmount = money(amount), lastDueMonth = lastEmi(schedule), dueDay = day())
            DebtType.BORROWED, DebtType.ONE_TIME ->
                DebtInput(type, totalOwed = money(amount), counterparty = counterparty.trim().ifEmpty { null }, dueOn = dueOn)
        }

    fun problems(schedule: DebtSchedule): List<DebtProblem> =
        DebtValidator.validate(toInput(schedule).toDetail("draft", schedule.today()), schedule)

    /** A day that is not a whole number reads as 0, which the validator rejects. A blank day is simply not given. */
    private fun day(): Int? = dueDay.trim().takeIf { it.isNotEmpty() }?.let { it.toIntOrNull() ?: 0 }

    private fun money(text: String): Money? = (ExpressionEvaluator.evaluate(text) as? ExpressionResult.Ok)?.amount?.takeIf { it.minor > 0L }

    companion object {
        /** The draft for editing an existing schedule: EMIs left is counted from [today], so the same month comes back. */
        fun from(
            detail: DebtDetail,
            schedule: DebtSchedule,
            today: LocalDate = schedule.today(),
        ): DebtDraft =
            DebtDraft(
                type = detail.type,
                amount = plain(detail.emiAmount ?: detail.totalOwed),
                emisLeft = schedule.emisLeft(detail, today).takeIf { detail.type == DebtType.EMI && it >= 1 }?.toString().orEmpty(),
                dueDay = detail.dueDay?.toString().orEmpty(),
                counterparty = detail.counterparty.orEmpty(),
                dueOn = detail.dueOn,
            )

        /** 4200 for ₹4,200 and 4200.5 for ₹4,200.50: the text an amount field would hold. */
        fun plain(money: Money?): String {
            val minor = money?.minor ?: return ""
            val rupees = minor / 100
            val paise = (minor % 100).toInt()
            return if (paise == 0) rupees.toString() else "$rupees.${paise.toString().padStart(2, '0').trimEnd('0')}"
        }
    }
}
