package app.pennypulse.core.ai.afford

import app.pennypulse.core.ai.harness.Chip
import app.pennypulse.core.ai.harness.ChipAction
import app.pennypulse.domain.affordability.AffordCase
import app.pennypulse.domain.affordability.CutCandidate
import app.pennypulse.domain.affordability.FactWrite
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.review.Proposal

/**
 * The Save cards of LLD 24 N13 and N14, and the cut picker's proposals (N27). Every one is a row in the review form the person saves or
 * discards, so a write goes through ActionExecutor and is never done by the dialogue itself (AF-C8): the monthly income and the salary
 * day as settings the existing rules apply, a new EMI as the Debt form pre-filled (P18), a lower limit for each cut.
 *
 * A new balance has no review row (it is an anchor on the account, ADR-01), so it is a chip that opens Accounts. A card due day has no
 * card account to write to until cards exist (Q7).
 */
object FactProposals {
    private const val PAISE = 100L

    fun rows(
        case: AffordCase,
        limits: Map<String, Long>,
        categories: List<CutCandidate>,
        language: Language,
        ids: IdGenerator,
    ): List<Proposal> {
        val saves = case.writes.mapNotNull { w ->
            when (w) {
                is FactWrite.Income -> Proposal.SettingChange(ids.newId(), "monthly_income", w.minor.toString())
                is FactWrite.SalaryDay -> Proposal.SettingChange(
                    ids.newId(),
                    Proposal.SettingChange.SALARY_DATE,
                    if (w.day ==
                        PeriodPlanner.LAST_DAY
                    ) {
                        "last"
                    } else {
                        w.day.toString()
                    },
                )
                is FactWrite.Debt -> Proposal.CreateCategory(
                    ids.newId(),
                    DEBT_NAME.of(language),
                    income = false,
                    debt = DebtDraft(type = DebtType.EMI, amount = w.minor?.let { (it / PAISE).toString() }.orEmpty()),
                )
                is FactWrite.Balance, is FactWrite.CardDue -> null
            }
        }
        val cuts = case.session.cuts.orEmpty().mapNotNull { c ->
            val limit = limits[c.categoryId] ?: return@mapNotNull null
            if (categories.none { it.id == c.categoryId }) return@mapNotNull null
            Proposal.SetLimit(ids.newId(), c.categoryId, Money(if (c.stop) 0L else (limit - c.reduceBy).coerceAtLeast(0L)))
        }
        return saves + cuts
    }

    /**
     * "I took the EMI" (N33): the Debt form pre-filled from the offer the answer chose (P18): the monthly payment, the number of EMIs left
     * and the day of the month it falls on. Like every proposal it waits in the review form for the person to check and save.
     */
    fun tookEmi(
        session: AffordSession,
        language: Language,
        ids: IdGenerator,
    ): Proposal? {
        val offer = session.emi ?: return null
        val monthly = offer.monthlyMinor?.takeIf { it > 0 } ?: return null
        return Proposal.CreateCategory(
            ids.newId(),
            DEBT_NAME.of(language),
            income = false,
            debt = DebtDraft(
                type = DebtType.EMI,
                amount = (monthly / PAISE).toString(),
                emisLeft = offer.months.toString(),
                dueDay = offer.firstEmiOn?.dayOfMonth?.toString().orEmpty(),
            ),
        )
    }

    /** "Update my balances": opens Accounts, where a new balance is an anchor (ADR-01). Null when no balance was changed. */
    fun balanceChip(
        case: AffordCase,
        language: Language,
    ): Chip? = if (case.writes.any { it is FactWrite.Balance }) Chip(BALANCE_CHIP.of(language), ChipAction.Open("accounts")) else null

    private class Words(val en: String, val hinglish: String, val hi: String) {
        fun of(language: Language) =
            when (language) {
                Language.EN -> en
                Language.HINGLISH -> hinglish
                Language.HI -> hi
            }
    }

    private val DEBT_NAME = Words("New EMI", "Nayi EMI", "नई EMI")
    private val BALANCE_CHIP = Words("Update my balances", "Balance update karo", "बैलेंस अपडेट करें")
}
