package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.SetupKind
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.debt.DebtField
import app.pennypulse.domain.debt.DebtSchedule
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.Proposal
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * P18 Phase 4 (DT-C11): a debt said in chat becomes a review row, with the model only pointing at what the phone found. The model is
 * scripted (the reply a cloud model would give); the real preparer, validator and router run. The test clock is 2026-11-22.
 */
class DebtSetupChatTest {
    private val clock = MutableClock()
    private val desk = FakeDesk()
    private val model = ScriptedModel()
    private val validator = UnderstandingValidator(WorkflowCatalog { null }, Fixture.allowAll)
    private val schedule = DebtSchedule(clock)

    private fun harness(language: Language) =
        Harness(
            context = HarnessContext { Fixture.context().snapshot().copy(language = language) },
            understanders = model,
            validator = validator,
            router = Router(Fixture.ids()),
            desk = desk,
            gate = Fixture.allowAll,
            clock = clock,
            newRequestId = { "req" },
            questions = RecordingAnswerer(),
            local = LocalModelReady { false },
        )

    private fun reply(build: (PreparedInput) -> SegmentFields.Setup) {
        model.next = { p -> PennyResult.Ok(Understanding(listOf(Segment(0..p.words.lastIndex, Intent.SETUP, build(p))), "fake")) }
    }

    private suspend fun send(
        text: String,
        language: Language = Language.EN,
    ): Proposal.CreateCategory {
        harness(language).handle(UserMessage(text)).toList()
        return desk.batches.getValue("b1").proposals.single() as Proposal.CreateCategory
    }

    @Test fun en_bikeLoan4200AMonth14LeftIsAnEmiProposalNamedBikeLoan() = runTest {
        reply { p ->
            SegmentFields.Setup(
                SetupKind.CREATE_CATEGORY,
                nameWords = p.at("bike")..p.at("loan"),
                amountId = p.amountAt("4200"),
                bucket = Bucket.DEBT,
                debtType = DebtType.EMI,
                emisLeftId = p.amountAt("14"),
            )
        }
        val row = send("bike loan 4200 a month 14 left")
        assertEquals("Bike loan", row.name)
        assertEquals(Bucket.DEBT, row.bucket)
        val input = assertNotNull(row.debt).toInput(schedule)
        assertEquals(DebtType.EMI, input.type)
        assertEquals(Money.rupees(4_200), input.emiAmount)
        // 14 EMIs left counted by month from the test clock's month (November 2026): this month is the first, so the last is December 2027.
        assertEquals(YearMonth.of(2026, 11).plusMonths(13), input.lastDueMonth)
        assertEquals(14, schedule.emisLeft(input.toDetail("x", schedule.today())))
        assertTrue(row.debt!!.problems(schedule).isEmpty())
    }

    @Test fun hiLatn_bikeKaEmi4200_14BaakiIsTheSameProposal() = runTest {
        reply { p ->
            SegmentFields.Setup(
                SetupKind.CREATE_CATEGORY,
                nameWords = p.at("bike")..p.at("bike"),
                amountId = p.amountAt("4200"),
                debtType = DebtType.EMI,
                emisLeftId = p.amountAt("14"),
            )
        }
        val row = send("bike ka EMI 4200, 14 baaki", Language.HINGLISH)
        assertEquals("Bike", row.name)
        assertEquals(Bucket.DEBT, row.bucket, "a debt type makes a Debt category even when the bucket was not said")
        val input = assertNotNull(row.debt).toInput(schedule)
        assertEquals(Triple(DebtType.EMI, Money.rupees(4_200), YearMonth.of(2027, 12)), Triple(input.type, input.emiAmount, input.lastDueMonth))
    }

    @Test fun borrowed20000FromAshaPayBackBy15JanKeepsTheTotalTheCounterpartyAndTheNormalisersDate() = runTest {
        reply { p ->
            SegmentFields.Setup(
                SetupKind.CREATE_CATEGORY,
                nameWords = p.at("Asha")..p.at("Asha"),
                amountId = p.amountAt("20000"),
                debtType = DebtType.BORROWED,
                dueDateId = p.dateRanges.single().id,
                counterpartyWords = p.at("Asha")..p.at("Asha"),
            )
        }
        val row = send("borrowed 20000 from Asha pay back by 15 Jan")
        val input = assertNotNull(row.debt).toInput(schedule)
        assertEquals(DebtType.BORROWED, input.type)
        assertEquals(Money.rupees(20_000), input.totalOwed)
        assertEquals("Asha", input.counterparty)
        // The preparer finds "15 Jan" as a one-day range, resolved to the latest 15 Jan (this January); a debt falls due ahead, so the next one.
        assertEquals(LocalDate.of(2026, 1, 15), model.inputs.single().dateRanges.single().from)
        assertEquals(LocalDate.of(2027, 1, 15), input.dueOn)
        assertTrue(row.debt!!.problems(schedule).isEmpty())
    }

    @Test fun aOneTimeDebtWithNoDateIsFlaggedOnTheDueDate() = runTest {
        reply { p ->
            SegmentFields.Setup(
                SetupKind.CREATE_CATEGORY,
                nameWords = p.at("fees")..p.at("fees"),
                amountId = p.amountAt("9000"),
                debtType = DebtType.ONE_TIME,
            )
        }
        val row = send("fees 9000 due")
        assertEquals(listOf(DebtField.DUE_ON), assertNotNull(row.debt).problems(schedule).map { it.field })
    }

    @Test fun aReferenceToAnAmountThatIsNotInTheMessageIsDroppedAndFlagged() = runTest {
        val text = "bike loan 4200 a month"
        val input = Preparer.prepare(PrepareRequest(text, Language.EN, Fixture.today))
        val said = SegmentFields.Setup(
            SetupKind.CREATE_CATEGORY,
            nameWords = input.at("bike")..input.at("loan"),
            amountId = input.amountAt("4200"),
            debtType = DebtType.EMI,
            emisLeftId = "a9",
            dueDayId = "a8",
            dueDateId = "d7",
            counterpartyWords = 40..41,
        )
        val checked = validator.check(Understanding(listOf(Segment(0..input.words.lastIndex, Intent.SETUP, said)), "fake"), input)
        val fields = checked.segments.single().fields as SegmentFields.Setup
        assertNull(fields.emisLeftId)
        assertNull(fields.dueDayId)
        assertNull(fields.dueDateId)
        assertNull(fields.counterpartyWords)
        assertEquals(input.amountAt("4200"), fields.amountId, "what was real is kept")
        assertEquals(
            setOf(
                "emis_left" to FlagReason.NOT_A_CANDIDATE,
                "due_day" to FlagReason.NOT_A_CANDIDATE,
                "due_date" to FlagReason.UNKNOWN_ID,
                "counterparty" to FlagReason.NOT_IN_MESSAGE,
            ),
            checked.flags.map { it.field to it.reason }.toSet(),
        )

        // And through the harness: the row is made with the field empty, and the one debt validator asks for it.
        model.next = { PennyResult.Ok(Understanding(listOf(Segment(0..it.words.lastIndex, Intent.SETUP, said)), "fake")) }
        val row = send(text)
        assertEquals(listOf(DebtField.EMIS_LEFT), assertNotNull(row.debt).problems(schedule).map { it.field })
    }

    @Test fun aDueDateThatSpansSeveralDaysIsNotADueDateAndIsFlagged() {
        val input = Preparer.prepare(PrepareRequest("fees 9000 from 12 Nov to 15 Nov", Language.EN, Fixture.today))
        val said = SegmentFields.Setup(
            SetupKind.CREATE_CATEGORY,
            nameWords = input.at("fees")..input.at("fees"),
            amountId = input.amountAt("9000"),
            debtType = DebtType.ONE_TIME,
            dueDateId = input.dateRanges.single().id,
        )
        val checked = validator.check(Understanding(listOf(Segment(0..input.words.lastIndex, Intent.SETUP, said)), "fake"), input)
        assertNull((checked.segments.single().fields as SegmentFields.Setup).dueDateId)
        assertEquals(listOf("due_date" to FlagReason.UNKNOWN_ID), checked.flags.map { it.field to it.reason })
    }
}
