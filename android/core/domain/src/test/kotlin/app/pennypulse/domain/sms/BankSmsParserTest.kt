package app.pennypulse.domain.sms

import app.pennypulse.domain.money.Money
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Made-up messages in the shapes Indian banks send. */
class BankSmsParserTest {
    private fun message(
        body: String,
        sender: String = "VM-HDFCBK-S",
    ) = SmsMessage(sender, body, Instant.parse("2026-08-11T10:00:00Z"))

    private fun read(
        body: String,
        sender: String = "VM-HDFCBK-S",
    ) = (BankSmsParser.parse(message(body, sender)) as SmsVerdict.Read).sms

    @Test
    fun `a card payment to a payment id`() {
        val sms = read("Tnx Rs 115\n on HDFC Bank Card 1111 at shop@examplebank by UPI 400000000001")
        assertEquals(Money(11500), sms.amount)
        assertFalse(sms.credit)
        assertEquals("shop@examplebank", sms.counterparty)
        assertEquals("HDFC", sms.bank)
        assertEquals("1111", sms.last4)
        assertTrue(sms.onCard)
        assertEquals("sms:400000000001", sms.reference)
    }

    @Test
    fun `money sent from an account`() {
        val sms = read("Sent Rs.250.00\nFrom HDFC Bank A/C *1111\nTo CORNER CAFE\nOn 11/08/26\nRef 400000000002\nNot You? Call 18000000000")
        assertEquals(Money(25000), sms.amount)
        assertEquals("CORNER CAFE", sms.counterparty)
        assertEquals("1111", sms.last4)
        assertEquals("sms:400000000002", sms.reference)
    }

    @Test
    fun `an amount with no currency mark`() {
        val sms = read("Dear UPI user A/C X1111 debited by 120.0 on date 11Aug26 trf to CITY BUS Refno 400000000003. -SBI", "AD-SBIUPI")
        assertEquals(Money(12000), sms.amount)
        assertEquals("CITY BUS", sms.counterparty)
        assertEquals("SBI", sms.bank)
    }

    @Test
    fun `the payee named after a semicolon`() {
        val sms = read("ICICI Bank Acct XX111 debited for Rs 500.00 on 11-Aug-26; CORNER CAFE credited. UPI:400000000004.", "AX-ICICIT")
        assertEquals("CORNER CAFE", sms.counterparty)
        assertFalse(sms.credit)
    }

    @Test
    fun `money received, with the balance left out of the amount`() {
        val sms = read("Rs.25,000.00 credited to HDFC Bank A/c XX1111 on 01-08-26 by NEFT from ACME PRIVATE LTD. Avl bal INR 40,000.00")
        assertEquals(Money(2_500_000), sms.amount)
        assertTrue(sms.credit)
        assertEquals("ACME PRIVATE LTD", sms.counterparty)
    }

    @Test
    fun `the same message gives the same reference without a bank number`() {
        val body = "Rs.40 spent on Kotak Bank Card x1111 at TEA STALL on 11-08-26"
        assertEquals(read(body, "VK-KOTAKB").reference, read(body, "JD-KOTAKB").reference)
    }

    @Test
    fun `what is not a payment is left alone`() {
        listOf(
            "123456 is your OTP for a transaction of Rs 500 on HDFC Bank card",
            "CORNER CAFE has requested Rs 500 from your account by UPI",
            "Rs 500 will be debited from your A/c XX1111 on 15-08-26",
            "Your UPI payment of Rs 500 from HDFC Bank has failed",
            "Congratulations! You are eligible for a loan of Rs 5,00,000 from HDFC Bank",
            "Your HDFC Bank card statement is ready. Total due Rs 4,000",
        ).forEach { assertEquals(SmsVerdict.NotBank, BankSmsParser.parse(message(it)), it) }
    }

    @Test
    fun `a message from a phone number is never read`() {
        assertEquals(SmsVerdict.NotBank, BankSmsParser.parse(message("I sent Rs 500 to your account", "+919800000000")))
    }

    @Test
    fun `two figures are left for a model, with numbers hidden`() {
        val verdict = BankSmsParser.parse(
            message("Dear Asha Rao, Rs 100 debited and Rs 5 cashback on HDFC Bank A/c 111122223333. Avl Bal Rs 9000"),
        ) as SmsVerdict.Unsure
        assertEquals(listOf(Money(10000), Money(500)), verdict.amounts)
        assertFalse(verdict.masked.contains("111122223333"))
        assertFalse(verdict.masked.contains("9000"))
        assertFalse(verdict.masked.contains("Asha"))
    }
}
