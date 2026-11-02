package app.pennypulse.domain

import app.pennypulse.domain.money.ExpressionError
import app.pennypulse.domain.money.ExpressionEvaluator
import app.pennypulse.domain.money.ExpressionResult
import app.pennypulse.domain.money.Keypad
import app.pennypulse.domain.money.KeypadResult
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MoneyFormatterTest {
    @Test fun formatsWholeRupeesWithLakhCroreGrouping() {
        assertEquals("₹0", MoneyFormatter.format(Money(0)))
        assertEquals("₹999", MoneyFormatter.format(Money.rupees(999)))
        assertEquals("₹1,000", MoneyFormatter.format(Money.rupees(1000)))
        assertEquals("₹26,250", MoneyFormatter.format(Money.rupees(26250)))
        assertEquals("₹1,00,000", MoneyFormatter.format(Money.rupees(100000)))
        assertEquals("₹12,34,567", MoneyFormatter.format(Money.rupees(1234567)))
        assertEquals("₹9,99,99,99,999", MoneyFormatter.format(Money.MAX_ENTRY))
    }

    @Test fun showsPaiseOnlyWhenNonZero() {
        assertEquals("₹120.50", MoneyFormatter.format(Money(12050)))
        assertEquals("₹0.05", MoneyFormatter.format(Money(5)))
        assertEquals("₹120", MoneyFormatter.format(Money(12000)))
    }

    @Test fun negativeAmountsCarryTheSignBeforeTheRupeeSymbol() {
        assertEquals("-₹1,234", MoneyFormatter.format(Money.rupees(-1234)))
        assertEquals("-₹5", MoneyFormatter.formatRounded(Money(-500)))
    }

    @Test fun roundedFormatRoundsHalfUpToWholeRupees() {
        assertEquals("₹4,719", MoneyFormatter.formatRounded(Money(471_897)))
        assertEquals("₹1", MoneyFormatter.formatRounded(Money(50)))
        assertEquals("₹0", MoneyFormatter.formatRounded(Money(49)))
    }
}

class ExpressionEvaluatorTest {
    private fun ok(expr: String) = (ExpressionEvaluator.evaluate(expr) as ExpressionResult.Ok).amount.minor

    private fun err(expr: String) = (ExpressionEvaluator.evaluate(expr) as ExpressionResult.Error).error

    // C-01
    @Test fun addsAndSubtractsLeftToRight() {
        assertEquals(19500, ok("120+80-5"))
        assertEquals(26000, ok("260"))
        assertEquals(12050, ok("120.5"))
        assertEquals(12005, ok("120.05"))
    }

    @Test fun trailingOperatorEvaluatesTheCompletePartWithoutCrashing() = assertEquals(5000, ok("50+"))

    @Test fun leadingOperatorIsATypedError() {
        assertEquals(ExpressionError.LeadingOperator, err("+5"))
        assertEquals(ExpressionError.LeadingOperator, err("-5"))
    }

    @Test fun doubledOperatorIsATypedError() = assertEquals(ExpressionError.DoubledOperator, err("5++5"))

    @Test fun secondDecimalPointInOneTermIsAMalformedNumber() = assertEquals(ExpressionError.MalformedNumber, err("5..5"))

    @Test fun threeDecimalPlacesAreRejected() = assertEquals(ExpressionError.TooManyDecimals, err("1.234"))

    @Test fun aSecondDecimalPointInALaterTermIsAllowedInThatTerm() = assertEquals(150 + 250, ok("1.5+2.5"))

    @Test fun emptyInputIsATypedError() = assertEquals(ExpressionError.Empty, err(""))

    @Test fun termsAreNeverDroppedSilently() {
        assertEquals(ExpressionError.EmptyTerm, err("5+."))
    }

    // C-02
    @Test fun amountAtTheCapIsAccepted() = assertEquals(Money.MAX_ENTRY.minor, ok("9999999999"))

    @Test fun amountOneRupeeOverTheCapIsRejected() = assertEquals(ExpressionError.AmountTooLarge, err("10000000000"))

    @Test fun fifteenDigitInputIsRejectedNotOverflowed() = assertEquals(ExpressionError.AmountTooLarge, err("999999999999999"))

    @Test fun sumsThatPassTheCapAreRejected() = assertEquals(ExpressionError.AmountTooLarge, err("9999999999+1"))

    // C-03
    @Test fun negativeResultIsATypedErrorAndNotSaveable() {
        assertEquals(ExpressionError.NegativeResult, err("5-10"))
        assertFalse(ExpressionEvaluator.isSaveable(ExpressionEvaluator.evaluate("5-10")))
    }

    @Test fun zeroIsNotSaveable() {
        assertEquals(0, ok("0"))
        assertFalse(ExpressionEvaluator.isSaveable(ExpressionEvaluator.evaluate("0")))
        assertFalse(ExpressionEvaluator.isSaveable(ExpressionEvaluator.evaluate("5-5")))
    }

    @Test fun positiveAmountIsSaveable() = assertTrue(ExpressionEvaluator.isSaveable(ExpressionEvaluator.evaluate("0.01")))

    @Test fun unicodeMinusIsAcceptedAsSubtraction() = assertEquals(1500, ok("20−5"))
}

class KeypadTest {
    private fun press(vararg keys: String): String {
        var e = ""
        for (k in keys) {
            val r = Keypad.press(e, k)
            e =
                when (r) {
                    is KeypadResult.Updated -> r.expression
                    is KeypadResult.Rejected -> r.expression
                }
        }
        return e
    }

    @Test fun digitsAccumulate() = assertEquals("260", press("2", "6", "0"))

    @Test fun doubleZeroKeyAppendsTwoZeros() = assertEquals("500", press("5", "00"))

    @Test fun leadingOperatorIsRejected() {
        assertTrue(Keypad.press("", "+") is KeypadResult.Rejected)
        assertTrue(Keypad.press("", "-") is KeypadResult.Rejected)
    }

    @Test fun doubledOperatorIsRejected() = assertEquals("5+", press("5", "+", "+", "-"))

    @Test fun secondDecimalPointInTheSameTermIsRejected() = assertEquals("5.5", press("5", ".", "5", "."))

    @Test fun secondTermMayHaveItsOwnDecimalPoint() = assertEquals("5.5+2.5", press("5", ".", "5", "+", "2", ".", "5"))

    @Test fun thirdDecimalDigitIsRejected() = assertEquals("1.23", press("1", ".", "2", "3", "4"))

    @Test fun backspaceRemovesTheLastCharacterAndNeverCrashesWhenEmpty() {
        assertEquals("2", press("2", "6", "del"))
        assertEquals("", press("del"))
    }

    @Test fun equalsCollapsesTheExpressionToItsValue() {
        assertEquals("195", press("1", "2", "0", "+", "8", "0", "-", "5", "="))
        assertEquals("120.5", press("1", "2", "0", ".", "5", "0", "="))
    }

    @Test fun equalsOnAnEmptyExpressionStaysEmpty() = assertEquals("", press("="))

    @Test fun equalsWithANegativeResultIsRejectedAndKeepsTheExpression() = assertEquals("5-10", press("5", "-", "1", "0", "="))

    @Test fun enteringADigitThatBreaksTheCapIsRejected() {
        val r = Keypad.press("9999999999", "9")
        assertTrue(r is KeypadResult.Rejected && r.reason == ExpressionError.AmountTooLarge)
        assertEquals("9999999999", (r as KeypadResult.Rejected).expression)
    }

    @Test fun displayShowsSpacedOperators() {
        assertEquals("120 + 80 − 5", Keypad.display("120+80-5"))
        assertEquals("0", Keypad.display(""))
    }

    /** P7 §0.2.3: the amount line uses Indian grouping for whole rupees; decimals stay as typed. */
    @Test fun theAmountLineUsesIndianGrouping() {
        assertEquals("1,25,000.5 + 2,000", Keypad.display("125000.5+2000"))
        assertEquals("9,99,99,99,999", Keypad.display("9999999999"))
        assertEquals("1,000.0505", Keypad.display("1000.0505"))
        assertEquals("12,34,567 − 1,000.", Keypad.display("1234567-1000."))
        assertEquals("999", Keypad.display("999"))
    }
}
