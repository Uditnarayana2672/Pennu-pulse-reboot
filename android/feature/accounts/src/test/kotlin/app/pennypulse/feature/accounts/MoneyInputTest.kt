package app.pennypulse.feature.accounts

import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import org.junit.Test

class MoneyInputTest {
    @Test fun parsesPaiseWithoutRounding() {
        assertEquals(12345678901234567L, MoneyInput.parse("123456789012345.67"))
        assertEquals(-123L, MoneyInput.parse("-1.23"))
        assertEquals(0L, MoneyInput.parse(""))
    }

    @Test fun rejectsFractionalPaiseAndOverflow() {
        listOf("1.001", "92233720368547758.08", "1e3", "oops").forEach { value -> assertFails { MoneyInput.parse(value) } }
    }

    @Test fun prefillsExactlyEvenAtLongBounds() {
        listOf(Long.MIN_VALUE, Long.MAX_VALUE, -1L, 101L).forEach { assertEquals(it, MoneyInput.parse(MoneyInput.rupees(it))) }
    }

    @Test fun onlyChangedBalancesProduceACorrection() {
        assertNull(MoneyInput.correction("12.3", 1230L))
        assertEquals(1231L, MoneyInput.correction("12.31", 1230L))
        assertEquals(0L, MoneyInput.correction("", null))
    }
}
