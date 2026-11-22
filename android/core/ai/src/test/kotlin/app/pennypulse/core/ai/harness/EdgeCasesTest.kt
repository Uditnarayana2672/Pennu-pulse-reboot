package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.AskBack
import app.pennypulse.domain.ai.AskReply
import app.pennypulse.domain.ai.AskTemplate
import app.pennypulse.domain.ai.CategoryChoice
import app.pennypulse.domain.ai.DateChoice
import app.pennypulse.domain.ai.Direction
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.LearnedHint
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.Tense
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.EntryField
import app.pennypulse.domain.review.FieldFlag
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * P13 part J1: one named test per LLD 21 §19 failure case (FC-127..FC-192) that step 7 handles on the phone's side of the harness.
 * Each test is called `fcNNN_...` so `grep fc1` finds them; FCs proven by a test elsewhere carry the same prefix there. The list,
 * with the FCs step 7 does not cover and why, is in docs/progress.md (P13 part J).
 */
class EdgeCasesTest {
    private val clock = MutableClock()
    private val desk = FakeDesk()
    private val model = ScriptedModel()
    private val answers = RecordingAnswerer()
    private var gate: FeatureGate = Fixture.allowAll
    private val known = mutableSetOf("budget_status_category", "spend_compare")
    private val workflows = WorkflowCatalog { id -> if (id in known) WorkflowInfo(id, FeatureKeys.WORKFLOWS, runnable = true) else null }
    private var requestIds = 0

    private val harness by lazy {
        Harness(
            context = Fixture.context(),
            understanders = model,
            validator = UnderstandingValidator(workflows) { gate.canUse(it) },
            router = Router(Fixture.ids()),
            desk = desk,
            gate = FeatureGate { gate.canUse(it) },
            clock = clock,
            newRequestId = { "req-${++requestIds}" },
            questions = answers,
        )
    }

    private val today = Fixture.today

    private fun prepare(
        text: String,
        language: Language = Language.EN,
    ) = Preparer.prepare(PrepareRequest(text, language, today))

    private fun amounts(
        text: String,
        language: Language = Language.EN,
    ) = prepare(text, language).amounts.map { it.value.minor }

    private fun reply(build: (PreparedInput) -> List<Segment>) {
        model.next = { PennyResult.Ok(Understanding(build(it), "fake")) }
    }

    private fun log(
        p: PreparedInput,
        from: String,
        to: String,
        amount: AmountChoice,
        category: CategoryChoice = CategoryChoice.Existing(Fixture.food.id),
        ask: AskBack? = null,
        direction: Direction = Direction.EXPENSE,
    ) = Segment(p.at(from)..p.at(to), Intent.LOG, SegmentFields.Log(direction, amount, category), ask)

    private fun whole(
        p: PreparedInput,
        intent: Intent,
        fields: SegmentFields,
    ) = Segment(0..p.words.lastIndex, intent, fields)

    private suspend fun send(text: String) = harness.handle(UserMessage(text)).toList()

    private fun List<HarnessEvent>.asked() = filterIsInstance<HarnessEvent.Asked>().map { it.card }

    private fun List<HarnessEvent>.replies() = filterIsInstance<HarnessEvent.Replied>().map { it.text }

    // ------------------------------------------------------------------ amounts (the preparer finds them, the model picks by id)
    @Test fun fc127_aCountNextToMoneyIsACandidateButOnlyTheRupeeAmountIsStrong() {
        val p = prepare("5 eggs 40 rupees")
        assertEquals(listOf(500L, 4_000L), p.amounts.map { it.value.minor })
        assertEquals(listOf(4_000L), p.amounts.filter { it.strong }.map { it.value.minor })
    }

    @Test fun fc128_countTimesPriceIsAComputedCandidateAndUnclearAsksUnitOrTotal() = runTest {
        assertEquals(listOf(30_000L), prepare("2 coffee 150 each").amounts.filter { it.computed }.map { it.value.minor })
        assertEquals(listOf(4_500L), prepare("3 chai 15 wala", Language.HINGLISH).amounts.filter { it.computed }.map { it.value.minor })

        reply { p -> listOf(log(p, "chai", "wala", AmountChoice.NoneSaid, ask = AskBack(AskTemplate.ASK_UNIT_OR_TOTAL, p.at("chai")..p.at("chai")))) }
        val card = send("3 chai 15 wala").asked().single()
        assertTrue(card.text.orEmpty().contains("each chai"), card.text)
        assertNull(desk.rows().single().amount, "money is never guessed")
    }

    @Test fun fc129_twoFiftyIsTwoHundredFiftyAnd2point5IsReadAsRupeesAndPaise() {
        assertEquals(listOf(25_000L), amounts("auto two fifty"))
        assertEquals(listOf(250L), amounts("phone bill 2.5"), "the model asks or decides, code never multiplies")
    }

    @Test fun fc130_aRangeIsNeverAnAmountAndTheAskNamesTheItem() = runTest {
        assertEquals(emptyList(), amounts("auto 300-400"), "a range is not split into a guess")
        assertEquals(listOf(30_000L, 40_000L), amounts("auto 300 ya 400", Language.HINGLISH))
        reply { p -> listOf(log(p, "auto", "auto", AmountChoice.NoneSaid, ask = AskBack(AskTemplate.ASK_WHICH_AMOUNT, p.at("auto")..p.at("auto")))) }
        val card = send("auto 300-400").asked().single()
        assertTrue(card.text.orEmpty().startsWith("Was auto"), card.text)
        assertNull(desk.rows().single().amount)
    }

    @Test fun fc131_numberWordsInEveryLanguageBecomeRupees() {
        assertEquals(listOf(15_000L), amounts("dedh sau", Language.HINGLISH))
        assertEquals(listOf(350_000L), amounts("saade teen hazaar", Language.HINGLISH))
        assertEquals(listOf(17_500_000L), amounts("paune do lakh", Language.HINGLISH))
        assertEquals(listOf(25_000L), amounts("चाय २५०", Language.HI))
        assertEquals(listOf(150_000L), amounts("1.5k shoes"))
        assertEquals(listOf(20_000_000L), amounts("car 2L"))
    }

    @Test fun fc133_aCorrectionKeepsBothNumbersAndTheLaterOneIsLogged() = runTest {
        reply { p -> listOf(log(p, "auto", "200", AmountChoice.Candidate(p.amountAt("200")), CategoryChoice.Existing(Fixture.transport.id))) }
        send("auto 250 no sorry 200")
        assertEquals(20_000L, desk.rows().single().amount?.minor)
    }

    @Test fun fc134_aBusNumberIsNotMoneyAndAModelPickOfANonCandidateIsRefused() = runTest {
        assertEquals(listOf(1_500L), amounts("bus 21A 15"))
        reply { p -> listOf(log(p, "bus", "15", AmountChoice.Candidate("a9"), CategoryChoice.Existing(Fixture.transport.id))) }
        val events = send("bus 21A 15")
        assertNull(desk.rows().single().amount, "an id the phone never offered is emptied, never guessed")
        assertTrue(events.asked().single().text.orEmpty().startsWith("How much did you spend on bus"))
    }

    @Test fun fc135_numbersInsideANameAreCandidatesAndOnlyThePickedOneIsLogged() = runTest {
        assertTrue(40_000L in amounts("Domino's 2 for 1 pizza 400"))
        reply { p -> listOf(log(p, "Domino's", "400", AmountChoice.Candidate(p.amountAt("400")))) }
        send("Domino's 2 for 1 pizza 400")
        assertEquals(40_000L, desk.rows().single().amount?.minor)
    }

    @Test fun fc136_theRestOfATotalIsAComputedCandidateForTheLastPart() {
        val p = prepare("spent 1000 today: auto 200, lunch 300, rest shopping")
        assertEquals(listOf(50_000L), p.amounts.filter { it.computed }.map { it.value.minor })
        val hinglish = prepare("1000 kharch kiye: auto 200, lunch 300, baaki shopping", Language.HINGLISH)
        assertEquals(listOf(50_000L), hinglish.amounts.filter { it.computed }.map { it.value.minor })
    }

    @Test fun fc137_aTipIsItsOwnCandidateSoItBecomesItsOwnRow() = runTest {
        assertEquals(listOf(60_000L, 6_000L), amounts("dinner 600 + 60 tip"))
        reply { p ->
            listOf(
                log(p, "dinner", "600", AmountChoice.Candidate(p.amountAt("600"))),
                log(p, "60", "tip", AmountChoice.Candidate(p.amountAt("60"))),
            )
        }
        send("dinner 600 + 60 tip")
        assertEquals(listOf(60_000L, 6_000L), desk.rows().map { it.amount?.minor })
    }

    // ------------------------------------------------------------------ is it a log at all
    @Test fun fc140_aQuotedAmountIsNotLoggedAndPennyAsksWhatWasPaid() = runTest {
        reply { p ->
            listOf(
                log(
                    p,
                    "auto",
                    "maange",
                    AmountChoice.NotPaid,
                    CategoryChoice.Existing(Fixture.transport.id),
                    AskBack(
                        AskTemplate.ASK_PAID_AMOUNT,
                        p.at("auto")..p.at("auto"),
                    ),
                ),
            )
        }
        val card = send("auto driver ne 250 maange").asked().single()
        assertEquals("How much did you pay for auto?", card.text)
        assertNull(desk.rows().single().amount)
    }

    @Test fun fc141_aFuturePaymentAsksDidYouPayAndNoLogsNothing() = runTest {
        reply { p -> listOf(log(p, "rent", "hai", AmountChoice.NoneSaid, ask = AskBack(AskTemplate.ASK_DID_PAY, p.at("rent")..p.at("rent")))) }
        val card = send("kal rent 15000 dena hai").asked().single()
        assertEquals("Have you already paid for rent?", card.text)

        reply { p -> listOf(whole(p, Intent.ANSWER_TO_ASK, SegmentFields.AnswerToAsk(AskReply.NOT_PAID))) }
        val events = send("nahi abhi nahi")
        assertTrue(desk.rows().isEmpty(), "nothing logged")
        assertTrue(events.replies().single().startsWith("Not logged: rent"))
    }

    @Test fun fc142_aNegationIsNotALogAndGetsATemplateReply() = runTest {
        reply { p -> listOf(whole(p, Intent.NOT_A_LOG, SegmentFields.None)) }
        val events = send("didn't pay the auto")
        assertTrue(desk.proposed.isEmpty())
        assertEquals(1, events.replies().size)
    }

    @Test fun fc143_kalIsYesterdayOrTomorrowByTheVerb() {
        val past = prepare("kal auto pe 250 lage", Language.HINGLISH).dates.single()
        assertEquals(today.minusDays(1) to Tense.PAST, past.value to past.tense)
        assertEquals(today.plusDays(1), prepare("kal rent 15000 dena hai", Language.HINGLISH).dates.single().value)
        assertEquals(listOf(today.minusDays(1), today.plusDays(1)), prepare("kal 500", Language.HINGLISH).dates.map { it.value })
        assertEquals(today.minusDays(1), prepare("कल ऑटो में 250 लगे", Language.HI).dates.single().value)
    }

    @Test fun fc144_aSharedBillTheUserPaidIsLoggedInFullWithNoQuestion() = runTest {
        reply { p -> listOf(log(p, "dinner", "600", AmountChoice.Candidate(p.amountAt("600")))) }
        val events = send("dinner 600 with Ravi, I paid")
        assertEquals(60_000L, desk.rows().single().amount?.minor)
        assertTrue(events.asked().isEmpty())
    }

    @Test fun fc145_someoneElsePayingAsksWhoPaid() = runTest {
        reply { p -> listOf(log(p, "dinner", "dinner", AmountChoice.NoneSaid, ask = AskBack(AskTemplate.ASK_DIRECTION, p.at("dinner")..p.at("dinner")))) }
        assertEquals("Did you pay for dinner?", send("Ravi paid 600 for dinner").asked().single().text)
    }

    @Test fun fc146_moneyGivenToSomeoneIsAnExpenseForNow() = runTest {
        reply { p -> listOf(log(p, "gave", "500", AmountChoice.Candidate(p.amountAt("500")), CategoryChoice.NoneFits)) }
        send("gave Ravi 500")
        val row = desk.rows().single()
        assertEquals(50_000L, row.amount?.minor)
        assertEquals(app.pennypulse.domain.budget.AddMode.EXPENSE, row.mode)
    }

    @Test fun fc147_aRefundIsIncomeInAnIncomeCategory() = runTest {
        reply { p ->
            listOf(log(p, "refund", "300", AmountChoice.Candidate(p.amountAt("300")), CategoryChoice.Existing(Fixture.salary.id), direction = Direction.INCOME))
        }
        send("refund 300 aaya")
        val row = desk.rows().single()
        assertEquals(app.pennypulse.domain.budget.AddMode.INCOME, row.mode)
        assertEquals(Fixture.salary.id, row.categoryId)
    }

    // ------------------------------------------------------------------ categories and accounts
    @Test fun fc151_noCategoryFitsNamesANewOneThatIsOnlyMadeOnSave() = runTest {
        reply { p -> listOf(log(p, "kapda", "400", AmountChoice.Candidate(p.amountAt("400")), CategoryChoice.New(p.at("kapda")..p.at("kapda")))) }
        send("kapda 400")
        val row = desk.rows().single()
        assertEquals("Kapda" to null, row.newCategoryName to row.categoryId)
        assertFalse(row.isComplete && row.categoryId != null, "nothing is created before Save")
    }

    @Test fun fc152_aBrandIsNeverANewCategoryWhenItIsALearnedWord() {
        val input = Preparer.prepare(
            PrepareRequest("zomato 450", Language.EN, today, categories = listOf(Fixture.food), learned = listOf(LearnedHint("zomato", Fixture.food.id))),
        )
        val u = Understanding(listOf(log(input, "zomato", "450", AmountChoice.Candidate("a1"), CategoryChoice.New(0..0))), "fake")
        val checked = UnderstandingValidator(workflows) { GateDecision.Allowed }.check(u, input)
        assertTrue((checked.understanding.segments.single().fields as SegmentFields.Log).category !is CategoryChoice.New)
    }

    @Test fun fc156_noAccountSaidUsesTheDefaultMarkedAsAGuess() = runTest {
        reply { p -> listOf(log(p, "lunch", "300", AmountChoice.Candidate(p.amountAt("300")))) }
        send("lunch 300")
        val row = desk.rows().single()
        assertEquals(Fixture.cash.id, row.accountId)
        assertEquals(FieldFlag.GUESSED, row.flags[EntryField.ACCOUNT])
    }

    // ------------------------------------------------------------------ messages
    @Test fun fc167_mixedScriptsInOneMessageAreAllRead() {
        assertEquals(listOf(2_000L, 5_600L), amounts("chai 20 aur दूध 56", Language.HINGLISH))
    }

    @Test fun fc168_anEmojiStaysAWordAndTheAmountComesFromTheNormaliser() {
        val p = prepare("🍕 450")
        assertEquals(listOf(45_000L), p.amounts.map { it.value.minor })
        assertTrue(p.words.any { it.text == "🍕" })
    }

    // ------------------------------------------------------------------ plans and config mid-chat
    @Test fun fc186_aPlanChangeMidChatAppliesToTheNextMessage() = runTest {
        reply { p -> listOf(log(p, "auto", "250", AmountChoice.Candidate("a1"))) }
        send("auto 250")
        assertEquals(1, desk.rows().size)

        gate = FeatureGate { if (it == FeatureKeys.CHAT_LOGGING) GateDecision.Locked else GateDecision.Allowed }
        reply { p -> listOf(log(p, "tea", "20", AmountChoice.Candidate("a1"))) }
        val events = send("tea 20")
        assertEquals(HarnessEvent.Stopped(Stop.Locked(FeatureKeys.CHAT_LOGGING)), events.filterIsInstance<HarnessEvent.Stopped>().single())
        assertEquals(1, desk.proposed.size, "the earlier form is untouched, the new message adds nothing")
    }

    @Test fun fc187_aFollowUpToAWorkflowTheConfigRemovedGetsCantAnswerYet() = runTest {
        reply { p -> listOf(whole(p, Intent.QUESTION, SegmentFields.Question("spend_compare"))) }
        send("compare food with last month")
        assertEquals("spend_compare", answers.asked.single().question.workflowId)

        known -= "spend_compare"
        val replied = send("and transport?").filterIsInstance<HarnessEvent.Replied>().single()
        assertEquals("I can't answer that yet.", replied.text)
        assertEquals(1, answers.asked.size)
    }

    @Test fun fc192_noDateSaidIsTodayOnTheLocalCalendarShownOnTheRow() = runTest {
        reply { p ->
            listOf(
                Segment(
                    0..1,
                    Intent.LOG,
                    SegmentFields.Log(Direction.EXPENSE, AmountChoice.Candidate("a1"), CategoryChoice.Existing(Fixture.food.id), date = DateChoice.NotSaid),
                ),
            )
        }
        send("today dinner 400")
        assertEquals(Fixture.today, desk.rows().single().date)
        // The snapshot's today comes from LocalDate.now(clock) in the phone's zone (PhoneContext), never UTC: 00:40 IST is the 23rd.
        val ist = java.time.ZoneId.of("Asia/Kolkata")
        assertEquals(LocalDate.parse("2026-11-23"), LocalDate.now(java.time.Clock.fixed(java.time.Instant.parse("2026-11-22T19:10:00Z"), ist)))
    }
}
