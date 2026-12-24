package app.pennypulse.domain.sms

import app.pennypulse.domain.money.Money
import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest

/** One text message as the phone holds it. The words are read and then forgotten: only [BankSms] fields are ever stored. */
data class SmsMessage(val sender: String, val body: String, val receivedAt: java.time.Instant)

/** What a bank message says happened. [counterparty] is who the money went to or came from, as the bank writes them. */
data class BankSms(
    val amount: Money,
    val credit: Boolean,
    val counterparty: String?,
    val bank: String?,
    val last4: String?,
    val onCard: Boolean,
    /** The bank's reference, or a fingerprint of the message: the same transaction is never logged twice. */
    val reference: String,
)

sealed interface SmsVerdict {
    /** Not about money that has moved: left alone, and never shown to any model. */
    data object NotBank : SmsVerdict

    data class Read(val sms: BankSms) : SmsVerdict

    /**
     * A bank message the fixed patterns could not settle. [masked] has account numbers, references and balances hidden and is the only
     * form a model may see; an answer counts only when its amount is one of [amounts]. [guess] carries what the patterns did read.
     */
    data class Unsure(val masked: String, val amounts: List<Money>, val guess: BankSms) : SmsVerdict
}

/**
 * Reads Indian bank and card alerts with fixed patterns, on the phone (Udit, 25 Dec 2026: templates and the phone model first, the
 * cloud only when they fail). Anything from a phone number, a one-time password, a request, a reminder, a failed payment or an offer
 * is not a transaction.
 */
object BankSmsParser {
    private val PHONE_NUMBER = Regex("""^\+?[\d\s-]+$""")
    private val NOT_A_PAYMENT = Regex(
        """\botp\b|one[- ]time|password|verification code|has requested|requested money|request(ed)? (for )?(rs|inr|₹)|collect request|""" +
            """\bwill be\b|\bwould be\b|\bis due\b|\bdue on\b|\bdue by\b|overdue|\bfailed\b|declined|unsuccessful|not successful|""" +
            """pre-?approved|apply now|congratulations|eligible for|get up ?to|\bwin\b|\bloan offer\b|\bmandate\b""",
        RegexOption.IGNORE_CASE,
    )
    private val BANKING_WORDS = Regex("""\b(a/c|acct|account|card|upi|bank|neft|imps|rtgs|wallet)\b""", RegexOption.IGNORE_CASE)
    private val AMOUNT = Regex("""(?:₹|\brs\b\.?|\binr\b)\s*:?\s*([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
    private val BARE_AMOUNT = Regex("""\b(?:debited|credited)\s+(?:by|with|for)\s+([\d,]+(?:\.\d{1,2})?)\b""", RegexOption.IGNORE_CASE)
    private val BALANCE_BEFORE = Regex("""(bal(ance)?|limit|lmt|avl|available|outstanding|\bdue)\W*(is|of)?\W*$""", RegexOption.IGNORE_CASE)
    private val MOVED = Regex("""\b(debited|spent|sent|withdrawn|deducted|credited|received|deposited|refunded)\b""", RegexOption.IGNORE_CASE)
    private val SPENT_LOOSELY = Regex("""\b(txn|tnx|purchase|paid|transferred|payment)\b""", RegexOption.IGNORE_CASE)
    private val CREDIT_WORDS = setOf("credited", "received", "deposited", "refunded")

    private val DEBIT_PAYEE = listOf(
        Regex("""\btrf to ([^\n]+)""", RegexOption.IGNORE_CASE),
        Regex(""";\s*([^;\n]+?)\s+credited""", RegexOption.IGNORE_CASE),
        Regex("""\bUPI[/-](?:P2[MAP][/-])?\d+[/-]([^\n/]+)""", RegexOption.IGNORE_CASE),
        Regex("""\bVPA\s+([\w.\-]+@[\w.\-]+)""", RegexOption.IGNORE_CASE),
        Regex("""\bto\s+([^\n]+)""", RegexOption.IGNORE_CASE),
        Regex("""\bat\s+([^\n]+)""", RegexOption.IGNORE_CASE),
    )
    private val CREDIT_PAYEE = listOf(
        Regex("""\bVPA\s+([\w.\-]+@[\w.\-]+)""", RegexOption.IGNORE_CASE),
        Regex("""\bfrom\s+([^\n]+)""", RegexOption.IGNORE_CASE),
    )
    private val UPI_ID = Regex("""[\w.\-]{2,}@[a-z]{2,}""", RegexOption.IGNORE_CASE)
    private val PAYEE_ENDS = Regex(
        """\s+(?:on|ref|refno|upi|via|by|using|avl|bal|not|if|dt|at|to|from|is|was|has)\b.*|\s+\d{1,2}[-/]\w{2,3}[-/]\d{2,4}.*|\.(?:\s.*)?$|[;,(!].*|\s+-.*""",
        RegexOption.IGNORE_CASE,
    )
    private val OWN_SIDE = Regex("""a/c|\bacct\b|\baccount\b|\bbank\b|\byour\b|\bcard\b|\bdispute\b|\bblock\b""", RegexOption.IGNORE_CASE)
    private val ACCOUNT_DIGITS = Regex(
        """\b(a/c|acct|account|ac|card)\b\.?\s*(?:no\b\.?|number|ending(?:\s+(?:in|with))?)?\s*[:.]?\s*[x*]*\s*(\d{3,6})\b""",
        RegexOption.IGNORE_CASE,
    )
    private val REFERENCE = Regex(
        """(?:\bref(?:erence)?\b\.?\s*(?:no\b\.?|num(?:ber)?)?|\brefno\b|\brrn\b|\butr\b|\bupi\b)\s*(?:is\s*)?[:#./\-]?\s*(?:P2[MAP]/)?(\d{9,})""",
        RegexOption.IGNORE_CASE,
    )
    private val LONG_NUMBER = Regex("""\d{4,}""")
    private val GREETING = Regex("""\bdear\s+(?!upi|customer)[^,\n]{1,40},""", RegexOption.IGNORE_CASE)
    private val BANK_NAMED = Regex("""\b([A-Z][A-Za-z]+) Bank\b""")

    /** A piece of the bank's sender id → the name people give the bank. */
    private val SENDERS = listOf(
        "HDFC" to "HDFC", "ICICI" to "ICICI", "AXIS" to "Axis", "KOTAK" to "Kotak", "IDFC" to "IDFC", "YESB" to "Yes Bank", "INDUS" to "IndusInd",
        "SBI" to "SBI", "PNB" to "PNB", "BOB" to "Bank of Baroda", "CANB" to "Canara", "UNION" to "Union Bank", "IDBI" to "IDBI", "FED" to "Federal",
        "RBL" to "RBL", "AUBANK" to "AU", "PAYTM" to "Paytm", "AMEX" to "Amex", "CITI" to "Citi", "HSBC" to "HSBC", "IOB" to "IOB", "AIRBNK" to "Airtel",
        "ONECRD" to "OneCard", "SLICE" to "Slice", "JUPITR" to "Jupiter",
    )
    private const val LOOK_BEHIND = 24
    private const val PAYEE_MAX = 40

    fun parse(message: SmsMessage): SmsVerdict {
        val sender = message.sender.trim()
        val body = message.body.trim()
        if (PHONE_NUMBER.matches(sender) || NOT_A_PAYMENT.containsMatchIn(body)) return SmsVerdict.NotBank
        val bank = SENDERS.firstOrNull { sender.contains(it.first, ignoreCase = true) }?.second
        val moved = MOVED.find(body) ?: SPENT_LOOSELY.find(body)
        if (moved == null || (bank == null && !BANKING_WORDS.containsMatchIn(body))) return SmsVerdict.NotBank
        val amounts = amounts(body)
        if (amounts.isEmpty()) return SmsVerdict.NotBank

        val credit = moved.value.lowercase() in CREDIT_WORDS
        val account = ACCOUNT_DIGITS.find(body)
        val sms = BankSms(
            amount = amounts.first(),
            credit = credit,
            counterparty = payee(body, credit),
            bank = bank ?: BANK_NAMED.find(body)?.groupValues?.get(1),
            last4 = account?.groupValues?.get(2),
            onCard = body.contains("card", ignoreCase = true),
            reference = reference(sender, body),
        )
        return if (amounts.size == 1) SmsVerdict.Read(sms) else SmsVerdict.Unsure(mask(body), amounts, sms)
    }

    /** The figures that could be the payment: balances and limits are not. */
    private fun payments(body: String): List<MatchResult> =
        (AMOUNT.findAll(body) + BARE_AMOUNT.findAll(body)).filterNot { isBalance(body, it) }.toList()

    private fun isBalance(
        body: String,
        found: MatchResult,
    ) = BALANCE_BEFORE.containsMatchIn(body.substring(maxOf(0, found.range.first - LOOK_BEHIND), found.range.first))

    private fun amounts(body: String): List<Money> = payments(body).mapNotNull { money(it.groupValues[1]) }.distinct()

    private fun money(text: String): Money? {
        val value = text.replace(",", "").toBigDecimalOrNull() ?: return null
        val paise = value.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP)
        return Money(paise.toLong()).takeIf { it.minor > 0 && paise <= BigDecimal(Money.MAX_ENTRY.minor) }
    }

    private fun payee(body: String, credit: Boolean): String? {
        val patterns = if (credit) CREDIT_PAYEE else DEBIT_PAYEE
        return patterns.asSequence()
            .flatMap { pattern -> pattern.findAll(body).map { it.groupValues[1] } }
            .mapNotNull { clean(it) }
            .firstOrNull()
            ?: UPI_ID.find(body)?.value
    }

    private fun clean(raw: String): String? {
        val name = raw.trim().removePrefix("VPA ").replace(PAYEE_ENDS, "").trim().trimEnd('.', ':', '-')
        val isTime = name.matches(Regex("""[\d:.\s-]+.*"""))
        return name.takeIf { it.length in 2..PAYEE_MAX && !isTime && !OWN_SIDE.containsMatchIn(it) }
    }

    private fun reference(sender: String, body: String): String {
        REFERENCE.find(body)?.let { return "sms:${it.groupValues[1]}" }
        // The bank's own part of a sender id ("VK-BANKID-S"): the letters around it change with the network.
        val words = "${sender.split('-').maxBy { it.length }}|${body.replace(Regex("""\s+"""), " ")}"
        val hash = MessageDigest.getInstance("SHA-256").digest(words.toByteArray())
        return "sms#" + hash.joinToString("") { "%02x".format(it) }.take(HASH_CHARS)
    }

    /** One line, with names in greetings, balances and every long number hidden; only the candidate amounts stay. */
    private fun mask(body: String): String {
        val named = body.replace(GREETING, "Dear customer,")
        val keep = payments(named).mapNotNull { it.groups[1]?.range }
        val balances = AMOUNT.findAll(named).filter { isBalance(named, it) }.mapNotNull { it.groups[1]?.range }.toList()
        val hide = balances + LONG_NUMBER.findAll(named).map { it.range }.filter { found -> keep.none { found.first in it } }
        val text = StringBuilder(named)
        hide.sortedByDescending { it.first }.fold(named.length) { notAfter, range ->
            if (range.last < notAfter) {
                text.replace(range.first, range.last + 1, "XXXX")
                range.first
            } else {
                notAfter
            }
        }
        return text.toString().replace(Regex("""\s+"""), " ")
    }

    private const val HASH_CHARS = 32
}
