package app.pennypulse.domain.debt

import app.pennypulse.domain.clockAt
import app.pennypulse.domain.d
import app.pennypulse.domain.money.Money
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P18: the three places that edit a debt share one draft and one validator. */
class DebtDraftTest {
    private val schedule = DebtSchedule(clockAt("2026-12-02"))

    @Test fun anEmiNeedsOnlyAnAmountAndEmisLeft_andShowsTheLastEmiLive() {
        val draft = DebtDraft(amount = "4200", emisLeft = "14")
        assertTrue(draft.problems(schedule).isEmpty())
        assertEquals(YearMonth.of(2028, 1), draft.lastEmi(schedule))
        assertEquals(Money.rupees(4_200), draft.toInput(schedule).emiAmount)
        assertNull(draft.toInput(schedule).dueDay)
    }

    @Test fun whatIsMissingIsReportedPerField() {
        assertEquals(setOf(DebtField.EMI_AMOUNT, DebtField.EMIS_LEFT), DebtDraft().problems(schedule).map { it.field }.toSet())
        assertEquals(listOf(DebtField.DUE_DAY), DebtDraft(amount = "4200", emisLeft = "3", dueDay = "40").problems(schedule).map { it.field })
        assertEquals(listOf(DebtField.DUE_DAY), DebtDraft(amount = "4200", emisLeft = "3", dueDay = "x").problems(schedule).map { it.field })
        assertNull(DebtDraft(emisLeft = "0").lastEmi(schedule))
    }

    @Test fun borrowedNeedsOnlyAnAmount_oneTimeAlsoADate() {
        assertTrue(DebtDraft(DebtType.BORROWED, amount = "20000").problems(schedule).isEmpty())
        assertEquals(listOf(DebtField.DUE_ON), DebtDraft(DebtType.ONE_TIME, amount = "9000").problems(schedule).map { it.field })
        assertTrue(DebtDraft(DebtType.ONE_TIME, amount = "9000", dueOn = d("2027-01-15")).problems(schedule).isEmpty())
        assertEquals("Asha", DebtDraft(DebtType.BORROWED, amount = "1", counterparty = " Asha ").toInput(schedule).counterparty)
    }

    @Test fun editingBringsTheSameMonthBack() {
        val detail = DebtDraft(amount = "4200.50", emisLeft = "14", dueDay = "5").toInput(schedule).toDetail("c", d("2026-12-02"))
        val back = DebtDraft.from(detail, schedule)
        assertEquals("4200.5", back.amount)
        assertEquals("14", back.emisLeft)
        assertEquals("5", back.dueDay)
        assertEquals(detail.lastDueMonth, back.lastEmi(schedule))
    }
}
