package app.pennypulse.core.ai.privacy

import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.money.Money
import java.math.BigDecimal
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/** LLD 09: the pieces of the privacy floor one by one. */
class PartsTest {
    @Test fun aTableNumbersPerTypeAndGivesTheSameValueTheSamePlaceholder() {
        val t = TokenTable()
        assertEquals("{ACCOUNT_1}", t.put(PlaceholderType.ACCOUNT, Held.Text("HDFC")).token)
        assertEquals("{ACCOUNT_2}", t.put(PlaceholderType.ACCOUNT, Held.Text("SBI")).token)
        assertEquals("{ACCOUNT_1}", t.put(PlaceholderType.ACCOUNT, Held.Text("HDFC")).token)
        assertEquals("{INCOME_1}", t.put(PlaceholderType.INCOME, Held.Amount(Money(6_000_000))).token)
        assertEquals(Held.Text("SBI"), t.valueOf("{ACCOUNT_2}"))
        assertEquals(Held.Text("SBI"), t.valueOf("ACCOUNT_2"))
        assertNull(t.valueOf("ACCOUNT_3"))
    }

    @Test fun numbersAreReadInEveryWayTheyAreWritten() {
        fun values(text: String) = Numbers.find(text).map { it.value.toPlainString() }
        assertEquals(listOf("123456", "123456", "1500", "250.5"), values("₹1,23,456 or 123,456 then 1500 and 250.50"))
        assertEquals(listOf("1500", "250000", "30000000"), values("1.5k, 2.5 lakh and 3 cr"))
        assertEquals(listOf("1500"), values("₹१,५००"))
        assertEquals(listOf("66", "19"), values("66% used by 19 Nov"))
        assertEquals(emptyList(), values("{RESULT_1} and ACCOUNT_2"))
    }

    @Test fun identityLeavesNothingBehindAndNoDigitsInItsPlace() {
        val r = IdentityScrubber.scrub(
            "I am Udit, mail udit.n@gmail.com, UPI udit@okhdfc, call +91 98765 43210, card 4111 1111 1111 1111, paid 250",
            Identity(names = listOf("Udit")),
        )
        assertEquals("I am [name], mail [contact], UPI [contact], call [phone], card [number], paid 250", r.text)
        assertEquals(setOf(KeptItem.YOUR_NAME, KeptItem.CONTACT_DETAILS), r.kept)
    }

    @Test fun onlyTheUsersOwnAccountsAreMaskedIncludingAliasesAndLastFourAfterACue() {
        val t = TokenTable()
        val accounts = listOf(AccountName("a1", "HDFC", aliases = listOf("hdfc wala")), AccountName("a2", "SBI savings", last4 = "4321"))
        val out = AccountMasker.mask("paid from hdfc wala, moved to SBI Savings xx4321, ICICI card, spent 4321", accounts, t)
        assertEquals("paid from {ACCOUNT_1}, moved to {ACCOUNT_2} {ACCOUNT_2}, ICICI card, spent 4321", out)
    }

    @Test fun anAmountNearAnIncomeWordIsMaskedInEveryLanguageButAClauseBreakStopsIt() {
        fun mask(text: String) = CoreMasker.maskIncome(text, CoreMasker.DEFAULT_INCOME_WORDS, TokenTable())
        assertEquals("my salary is {INCOME_1} now", mask("my salary is 60k now"))
        assertEquals("salary aaya {INCOME_1}", mask("salary aaya 45,000"))
        assertEquals("{INCOME_1} salary credit hua", mask("45000 salary credit hua"))
        assertEquals("मेरी तनख्वाह {INCOME_1} है", mask("मेरी तनख्वाह ५०००० है"))
        assertEquals("salary aayi, dinner 300", mask("salary aayi, dinner 300"))
        assertEquals("auto 250", mask("auto 250"))
    }

    @Test fun coreFieldsBecomePlaceholdersPublicStaysNotesAndIdentityAreDropped() {
        val t = TokenTable()
        val accounts = listOf(AccountName("a1", "HDFC"))
        val (fields, kept) = CoreMasker.project(
            listOf(
                ResultField("food", FieldValue.Amount(Money(270_000)), Sensitivity.PUBLIC),
                ResultField("balance", FieldValue.Amount(Money(4_512_300)), Sensitivity.CORE, PlaceholderType.BALANCE),
                ResultField("account", FieldValue.Text("HDFC"), Sensitivity.CORE, PlaceholderType.ACCOUNT),
                ResultField("saved_of_income", FieldValue.Percent(18), Sensitivity.PUBLIC),
                ResultField("note", FieldValue.Text("Ravi's birthday"), Sensitivity.NOTE),
            ),
            t,
            accounts,
        )
        assertEquals(
            listOf(
                ShapedField("food", "₹2,700"),
                ShapedField("balance", "{BALANCE_1}"),
                ShapedField("account", "{ACCOUNT_1}"),
                ShapedField("saved_of_income", "18%"),
            ),
            fields,
        )
        assertEquals(setOf(KeptItem.BALANCES, KeptItem.ACCOUNT_NAMES, KeptItem.NOTES), kept)
    }

    @Test fun theLintFindsAHeldValueOrIdentityLeftInThePayload() {
        val t = TokenTable()
        t.put(PlaceholderType.INCOME, Held.Amount(Money(73_133_700)))
        t.put(PlaceholderType.ACCOUNT, Held.Text("ZZCANARY BANK"))
        val id = Identity(names = listOf("Canaryname"), phones = listOf("+91 98765 43210"))
        assertEquals(emptyList(), OutboundLint.leaks("""{"text":"auto 250 from {ACCOUNT_1}"}""", t, id))
        assertEquals(listOf("INCOME_1"), OutboundLint.leaks("salary 7,31,337", t, id))
        assertEquals(listOf("INCOME_1"), OutboundLint.leaks("salary 731,337.00", t, id))
        assertEquals(listOf("ACCOUNT_1", "name", "phone"), OutboundLint.leaks("zzcanary bank of Canaryname 9876543210", t, id))
        assertTrue(OutboundLint.leaks("spent 731", t, id).isEmpty(), "a different, smaller number is not a leak")
    }

    @Test fun groundedAmountsMatchExactAndToTheRupee() {
        val g = GroundedNumbers.of(amounts = listOf(Money(61_240)))
        assertTrue(g.contains(BigDecimal("612.4")))
        assertTrue(g.contains(BigDecimal("612")))
        assertFalse(g.contains(BigDecimal("613")))
    }
}
