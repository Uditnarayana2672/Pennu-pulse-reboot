package app.pennypulse.domain.affordability

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The "Can I afford?" sheet's form (LLD 24 AF17) becomes the same request the chat builds, or nothing. */
class ManualAffordTest {
    private val today = LocalDate.of(2026, 12, 3)

    @Test fun anAmountAloneMakesARequest() {
        val case = assertNotNull(ManualAfford.case(AffordForm(4_500_000L), today))
        assertEquals(4_500_000L, case.request.amount)
        assertEquals(emptyList(), case.request.offers)
    }

    @Test fun aDateAndAnOfferAreCarried() {
        val form = AffordForm(6_000_000L, LocalDate.of(2027, 1, 12), 6, 1_100_000L)
        val request = assertNotNull(ManualAfford.case(form, today)).request
        assertEquals(LocalDate.of(2027, 1, 12), request.deadline)
        assertEquals(listOf(6), request.offers.map { it.months })
    }

    @Test fun anOfferNeedsBothNumbers() {
        assertNull(ManualAfford.case(AffordForm(6_000_000L, null, 6, null), today))
        assertNull(ManualAfford.case(AffordForm(6_000_000L, null, null, 1_100_000L), today))
        assertNull(ManualAfford.case(AffordForm(6_000_000L, null, 0, 1_100_000L), today))
    }

    @Test fun noAmountNoRequest() {
        assertNull(ManualAfford.case(AffordForm(0L), today))
    }

    @Test fun amountsAreReadInMinorUnits() {
        assertEquals(12_500_000L, ManualAfford.amount("₹1,25,000"))
        assertEquals(125_050L, ManualAfford.amount("1250.5"))
        assertNull(ManualAfford.amount("12.345"))
        assertNull(ManualAfford.amount("1.2.3"))
        assertNull(ManualAfford.amount("0"))
        assertNull(ManualAfford.amount(""))
    }

    @Test fun datesMustBeOnOrAfterToday() {
        assertEquals(LocalDate.of(2027, 1, 12), ManualAfford.day("12-1-2027", today))
        assertEquals(LocalDate.of(2027, 1, 12), ManualAfford.day("2027-01-12", today))
        assertEquals(LocalDate.of(2026, 12, 20), ManualAfford.day("20/12", today))
        assertEquals(LocalDate.of(2027, 1, 2), ManualAfford.day("2-1", today), "a day already past this year means next year")
        assertEquals(today, ManualAfford.day("3-12-2026", today))
        assertNull(ManualAfford.day("2-12-2026", today))
        assertNull(ManualAfford.day("31-2-2027", today))
        assertNull(ManualAfford.day("soon", today))
    }
}
