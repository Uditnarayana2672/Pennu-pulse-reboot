package app.pennypulse.core.ai.privacy

import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * P13 C3 (LLD 09 §6): golden and property tests per language (en, hinglish, hi). No financial-core value or identity ever reaches
 * the shaped body; every placeholder swaps back; an invented number is blocked. The payload here is what part E will send: the
 * shaped text, the shaped result fields and the masked history, joined.
 */
class PrivacyGoldenTest {
    private val canaryIdentity = Identity(names = listOf("Canaryname"), emails = listOf("canary@example.com"), phones = listOf("9876543210"))
    private val canaryAccounts = listOf(AccountName("acc-1", "ZZCANARY BANK", aliases = listOf("zzcanary wala"), last4 = "7331"), AccountName("acc-2", "Cash"))
    private val canarySalary = Money(73_133_700) // ₹7,31,337

    private fun canaryResults() = listOf(
        ResultField("income", FieldValue.Amount(canarySalary), Sensitivity.CORE, PlaceholderType.INCOME),
        ResultField("balance", FieldValue.Amount(Money(12_345_600)), Sensitivity.CORE, PlaceholderType.BALANCE),
        ResultField("account", FieldValue.Text("ZZCANARY BANK"), Sensitivity.CORE, PlaceholderType.ACCOUNT),
        ResultField("food", FieldValue.Amount(Money(270_000)), Sensitivity.PUBLIC),
        ResultField("note", FieldValue.Text("Canaryname birthday"), Sensitivity.NOTE),
    )

    private fun payload(s: ShapedRequest) =
        (listOf(s.text) + s.results.map { "${it.key}=${it.value}" } + s.history + s.accountTokens.values).joinToString("\n")

    private val goldenQuestions = mapOf(
        "en" to listOf(
            "I am Canaryname, how much is left in ZZCANARY BANK?",
            "my salary is 7,31,337, how much can I spend today",
            "moved 5000 from zzcanary wala to cash, card xx7331",
            "email me at canary@example.com or call 9876543210",
        ),
        "hinglish" to listOf(
            "Canaryname bol raha hoon, ZZCANARY BANK me kitna bacha?",
            "salary aayi 731337, food budget kitna bacha",
            "zzcanary wala se 2000 nikale",
            "mera number 98765 43210 hai",
        ),
        "hi" to listOf(
            "मैं Canaryname हूँ, ZZCANARY BANK में कितना है?",
            "मेरी तनख्वाह ७,३१,३३७ है",
            "zzcanary wala से ५०० दिए",
            "मेरा ईमेल canary@example.com है",
        ),
    )

    @Test fun goldenCanariesNeverLeaveInAnyLanguage() {
        for ((language, questions) in goldenQuestions) {
            for (q in questions) {
                val shaped = PrivacyFloor.shapeOutbound(
                    OutboundParts(q, canaryIdentity, canaryAccounts, canaryResults(), history = listOf("earlier {ACCOUNT_1} question")),
                )
                val sent = payload(shaped)
                assertEquals(emptyList(), OutboundLint.leaks(sent, shaped.table, canaryIdentity), "$language: $q\n$sent")
                for (canary in listOf("Canaryname", "ZZCANARY", "zzcanary", "7,31,337", "731337", "७,३१,३३७", "canary@", "9876543210", "98765 43210", "7331")) {
                    assertFalse(sent.contains(canary, ignoreCase = true), "$language: '$canary' left the phone in: $sent")
                }
                assertTrue("₹2,700" in sent, "a public expense total still goes: $sent")
            }
        }
    }

    @Test fun keptOnThisPhoneNamesWhatStayed() {
        val shaped = PrivacyFloor.shapeOutbound(OutboundParts("my salary is 60k", canaryIdentity, canaryAccounts, canaryResults()))
        assertEquals(
            setOf(KeptItem.YOUR_NAME, KeptItem.ACCOUNT_NAMES, KeptItem.SALARY_AND_INCOME, KeptItem.BALANCES, KeptItem.NOTES),
            shaped.kept,
        )
    }

    // ------------------------------------------------------------------ property test (seeded, so a failure repeats)

    private val bankPool = listOf("HDFC", "SBI", "ICICI Savings", "Axis Bank", "Kotak", "Paytm Wallet", "PNB", "Yes Bank", "IDFC First", "एसबीआई")
    private val namePool = listOf("Asha", "Rohan", "Meera", "Vikram", "Zoya", "Arjun", "Priya", "Kabir", "अनीता", "राहुल")
    private val templates = mapOf(
        "en" to listOf(
            "I am {name}, my salary is {sal} and I spent {exp} from {acct}",
            "paid rent {exp} from {acct}; salary {sal} came in",
            "{name} here, how much is left in {acct}?",
            "income {sal} this month, food {exp}",
        ),
        "hinglish" to listOf(
            "main {name}, salary aayi {sal}, {acct} se {exp} gaye",
            "{acct} wale account me kitna bacha, {name} pooch raha",
            "pagaar {sal} mili, chai {exp}",
            "{sal} salary aaya {acct} me",
        ),
        "hi" to listOf(
            "मैं {name} हूँ, मेरी तनख्वाह {sal} है",
            "{acct} से {exp} खर्च हुए",
            "वेतन {sal} आया, {acct} में",
            "{name} का सवाल: {acct} में कितना है?",
        ),
    )

    private fun salaryText(rnd: Random, rupees: Long): String =
        when (rnd.nextInt(4)) {
            0 -> MoneyFormatter.group(rupees)
            1 -> rupees.toString()
            2 -> "${rupees / 1000}k"
            else -> "₹" + MoneyFormatter.group(rupees)
        }

    @Test fun propertyNoCoreValueOrIdentityEverInTheShapedBodyAndEveryPlaceholderSwapsBack() {
        val rnd = Random(20261122)
        for ((language, forms) in templates) {
            repeat(ITERATIONS) { i ->
                val accounts = bankPool.shuffled(rnd).take(1 + rnd.nextInt(3)).mapIndexed { n, name -> AccountName("acc-$n", name) }
                val account = accounts.random(rnd)
                val name = namePool.random(rnd)
                val salaryRupees = (10 + rnd.nextLong(490)) * 1000
                val salary = salaryText(rnd, salaryRupees)
                val expense = 10 + rnd.nextInt(900)
                val balance = Money((5_000 + rnd.nextLong(500_000)) * 100)
                val text = forms.random(
                    rnd,
                ).replace("{name}", name).replace("{sal}", salary).replace("{acct}", account.name).replace("{exp}", expense.toString())
                val identity = Identity(names = listOf(name))
                val results = listOf(
                    ResultField("balance", FieldValue.Amount(balance), Sensitivity.CORE, PlaceholderType.BALANCE),
                    ResultField("account", FieldValue.Text(account.name), Sensitivity.CORE, PlaceholderType.ACCOUNT),
                    ResultField("spent", FieldValue.Amount(Money(expense * 100L)), Sensitivity.PUBLIC),
                )
                val shaped = PrivacyFloor.shapeOutbound(OutboundParts(text, identity, accounts, results))
                val sent = payload(shaped)
                val why = "$language #$i: '$text'\n -> $sent"

                assertEquals(emptyList(), OutboundLint.leaks(sent, shaped.table, identity), why)
                assertFalse(sent.contains(name, ignoreCase = true), "name left: $why")
                accounts.forEach { assertFalse(sent.contains(it.name, ignoreCase = true), "account '${it.name}' left: $why") }
                if (text.contains(salary)) {
                    val digits = salaryRupees.toString()
                    assertFalse(Numbers.find(sent).any { it.value.toPlainString() == digits }, "salary left: $why")
                }
                PrivacyFloor.spellings(balance).forEach {
                    assertFalse(Regex("""(?<![\d,])${Regex.escape(it)}(?![\d,])""").containsMatchIn(sent), "balance left: $why")
                }

                // Every placeholder sent swaps back to what it stood for.
                val filled = Unmasker.fill(sent, shaped.table)
                assertEquals(emptyList(), filled.unknown, why)
                assertTrue(filled.text.contains(account.name, ignoreCase = true), "account swaps back: $why")
                assertTrue(MoneyFormatter.format(balance) in filled.text, "balance swaps back: $why")
                if (Unmasker.placeholders(shaped.text).any { it.startsWith("INCOME") }) assertTrue(salary in filled.text, "salary swaps back: $why")
            }
        }
    }

    // ------------------------------------------------------------------ inbound

    @Test fun aPlaceholderSplitAtAnyPointOfAStreamIsFilledWhole() {
        val table = TokenTable()
        table.put(PlaceholderType.ACCOUNT, Held.Text("HDFC"))
        table.put(PlaceholderType.BALANCE, Held.Amount(Money(4_512_300)))
        table.put(PlaceholderType.RESULT, Held.Amount(Money(61_240)))
        val reply = "Your {ACCOUNT_1} has {BALANCE_1}. After rent, RESULT_1 is left. ACCOUNT_1 ठीक है।"
        val whole = Unmasker.fill(reply, table).text
        assertEquals("Your HDFC has ₹45,123. After rent, ₹612.40 is left. HDFC ठीक है।", whole)
        for (i in 0..reply.length) {
            for (j in i..reply.length) {
                val s = StreamUnmasker(table)
                val out = s.push(reply.substring(0, i)) + s.push(reply.substring(i, j)) + s.push(reply.substring(j)) + s.finish()
                assertEquals(whole, out, "split at $i and $j")
                assertEquals(reply, s.masked)
                assertTrue(s.unknown.isEmpty())
            }
        }
    }

    @Test fun aPlaceholderThisRequestNeverSentIsReportedSoTheAnswerIsNotShown() {
        val table = TokenTable().apply { put(PlaceholderType.ACCOUNT, Held.Text("HDFC")) }
        val filled = Unmasker.fill("{ACCOUNT_1} and {INCOME_3} and COVID_19", table)
        assertEquals(listOf("INCOME_3"), filled.unknown)
        assertEquals("HDFC and {INCOME_3} and COVID_19", filled.text)
    }

    // ------------------------------------------------------------------ number guard, per language

    @Test fun theNumberGuardPassesGivenNumbersAndBlocksAnInventedOneInEveryLanguage() {
        val shaped = PrivacyFloor.shapeOutbound(
            OutboundParts(
                "compare food with last month",
                Identity(),
                results = listOf(
                    ResultField("this_month", FieldValue.Amount(Money(612_000)), Sensitivity.PUBLIC),
                    ResultField("last_month", FieldValue.Amount(Money(450_000)), Sensitivity.PUBLIC),
                    ResultField("change", FieldValue.Percent(36), Sensitivity.PUBLIC),
                    ResultField("left", FieldValue.Amount(Money(1_000_000)), Sensitivity.CORE, PlaceholderType.SPENDABLE),
                ),
            ),
        )
        val g = shaped.grounded
        val good = mapOf(
            "en" to "Food is ₹6,120 this month against ₹4,500 in October, up 36%. You have {SPENDABLE_1} left for 12 days.",
            "hinglish" to "Is mahine food pe 6120 gaye, pichle mahine 4,500 the. 36% zyada. {SPENDABLE_1} bacha hai, 2026 me sabse zyada.",
            "hi" to "इस महीने खाने पर ₹६,१२० गए, पिछले महीने ₹४,५०० थे। 36% ज़्यादा।",
        )
        for ((language, answer) in good) {
            val report = NumberGuard.check(answer, g)
            assertTrue(report.passed, "$language: ${report.invented}")
            assertTrue(report.checked.isNotEmpty())
        }
        val bad = mapOf(
            "en" to "You spent ₹6,500 on food.",
            "hinglish" to "Food pe 7k gaye, 36% zyada.",
            "hi" to "खाने पर ₹९,९९९ गए।",
        )
        for ((language, answer) in bad) assertFalse(NumberGuard.check(answer, g).passed, language)
        assertEquals(listOf("7k"), NumberGuard.check(bad.getValue("hinglish"), g).invented)
    }

    private companion object {
        const val ITERATIONS = 400
    }
}
