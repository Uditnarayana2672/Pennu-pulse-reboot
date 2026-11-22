package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.domain.ai.AccountChoice
import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.AskReply
import app.pennypulse.domain.ai.AskTemplate
import app.pennypulse.domain.ai.CategoryChoice
import app.pennypulse.domain.ai.DeleteKind
import app.pennypulse.domain.ai.Direction
import app.pennypulse.domain.ai.EditField
import app.pennypulse.domain.ai.EntryOption
import app.pennypulse.domain.ai.EntryTarget
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.PendingAsk
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.SlotValue
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.money.Money
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/** LLD 21 §5.5 and §5.6, one test per row: the validator empties, asks, highlights or drops; it never guesses. */
class UnderstandingValidatorTest {
    private val workflows = WorkflowCatalog { id ->
        when (id) {
            "spend_in_period" -> WorkflowInfo(id, "reads_basic", runnable = true)
            "needs_new_action" -> WorkflowInfo(id, "workflows", runnable = false)
            "pro_only" -> WorkflowInfo(id, "pro_key", runnable = true)
            else -> null
        }
    }
    private val gate = FeatureGate { if (it == "pro_key") GateDecision.Locked else GateDecision.Allowed }
    private val validator = UnderstandingValidator(workflows, gate)

    private fun input(
        text: String,
        pending: Boolean = false,
    ) = Preparer.prepare(
        PrepareRequest(
            text = text,
            language = Language.EN,
            today = Fixture.today,
            categories = listOf(Fixture.transport, Fixture.food, Fixture.salary, Fixture.old),
            accounts = listOf(Fixture.hdfc, Fixture.cash),
            recentEntries = listOf(EntryOption("e1", Money(45_000), Fixture.food.id, Fixture.today, null)),
            pendingAsk = if (pending) PendingAsk(AskTemplate.ASK_PAID_AMOUNT, "row", emptyList(), 1) else null,
        ),
    )

    private fun logSeg(
        words: IntRange,
        amount: AmountChoice = AmountChoice.Candidate("a1"),
        category: CategoryChoice = CategoryChoice.Existing(Fixture.food.id),
        direction: Direction = Direction.EXPENSE,
        account: AccountChoice = AccountChoice.NotSaid,
        toAccount: AccountChoice = AccountChoice.NotSaid,
        notes: List<Int> = emptyList(),
    ) = Segment(words, Intent.LOG, SegmentFields.Log(direction, amount, category, account, toAccount, noteWords = notes))

    private fun check(
        text: String,
        vararg segments: Segment,
        pending: Boolean = false,
    ) = validator.check(Understanding(segments.toList(), "fake"), input(text, pending))

    private fun Checked.log(i: Int = 0) = segments[i].fields as SegmentFields.Log

    @Test fun anAmountThatIsNotACandidateIsEmptiedAndAsked() {
        val c = check("lunch 300", logSeg(0..1, AmountChoice.Candidate("a9")))
        assertEquals(AmountChoice.NoneSaid, c.log().amount)
        assertEquals(AskTemplate.ASK_MISSING_AMOUNT, c.segments[0].ask?.template)
        assertEquals(listOf(Flag(0, "amount", FlagReason.NOT_A_CANDIDATE)), c.flags)
    }

    @Test fun anUnknownCategoryIsEmptiedAndHighlightedNotAsked() {
        val c = check("lunch 300", logSeg(0..1, category = CategoryChoice.Existing("c-nope")))
        assertEquals(CategoryChoice.NoneFits, c.log().category)
        assertNull(c.segments[0].ask, "only money is asked about")
        assertEquals(FlagReason.UNKNOWN_ID, c.flags.single().reason)
    }

    @Test fun fc154_anArchivedCategoryIsFlaggedForRestoreOrPick() {
        val c = check("petrol 300", logSeg(0..1, category = CategoryChoice.Existing(Fixture.old.id)))
        assertEquals(CategoryChoice.NoneFits, c.log().category)
        assertEquals(FlagReason.ARCHIVED, c.flags.single().reason)
    }

    @Test fun fc159_anIncomeCategoryOnAnExpenseIsRefused() {
        val c = check("lunch 300", logSeg(0..1, category = CategoryChoice.Existing(Fixture.salary.id)))
        assertEquals(FlagReason.WRONG_DIRECTION, c.flags.single().reason)
    }

    @Test fun fc158_anUnknownAccountFallsBackToNotSaid() {
        val c = check("lunch 300", logSeg(0..1, account = AccountChoice.Existing("acc-icici")))
        assertEquals(AccountChoice.NotSaid, c.log().account)
    }

    @Test fun aNewCategoryMustBeTheUsersWordsAndNotAnExistingName() {
        val outside = check("kapda 400", logSeg(0..1, category = CategoryChoice.New(5..6)))
        assertEquals(FlagReason.NOT_IN_MESSAGE, outside.flags.single().reason)
        val existing = check("food 400", logSeg(0..1, category = CategoryChoice.New(0..0)))
        assertEquals(CategoryChoice.NoneFits, existing.log().category)
        assertEquals(FlagReason.EXISTING_NAME, existing.flags.single().reason)
        val fine = check("kapda 400", logSeg(0..1, category = CategoryChoice.New(0..0)))
        assertEquals(CategoryChoice.New(0..0), fine.log().category)
    }

    @Test fun noteWordsOutsideTheMessageAreDropped() {
        val c = check("lunch 300", logSeg(0..1, notes = listOf(0, 7)))
        assertEquals(listOf(0), c.log().noteWords)
    }

    @Test fun fc150_aTransferToTheSameAccountIsRefused() {
        val same = AccountChoice.Existing(Fixture.hdfc.id)
        val c = check("moved 5000", logSeg(0..1, direction = Direction.TRANSFER, account = same, toAccount = same))
        assertEquals(AccountChoice.NotSaid, c.log().toAccount)
        assertEquals(FlagReason.SAME_ACCOUNT, c.flags.single().reason)
    }

    @Test fun segmentsAreOrderedTrimmedAndEmptiesDropped() {
        val c = check(
            "auto 250 lunch 300",
            logSeg(2..3, AmountChoice.Candidate("a2")),
            logSeg(0..2, AmountChoice.Candidate("a1")),
            logSeg(9..12),
        )
        assertEquals(listOf(0..2, 3..3), c.segments.map { it.words })
        assertEquals(1, c.dropped)
        assertEquals(FlagReason.OVERLAP, c.flags.single().reason)
    }

    /** Review fix: a part ending one word too far (an end-exclusive slip) was dropped whole; it is now cut back and flagged. */
    @Test fun aPartThatOnlyEndsPastTheMessageIsCutBackNotDropped() {
        val c = check("auto 250", logSeg(0..2))
        assertEquals(listOf(0..1), c.segments.map { it.words })
        assertEquals(AmountChoice.Candidate("a1"), c.log().amount)
        assertEquals(0, c.dropped)
        assertEquals(listOf(Flag(0, "segment", FlagReason.OUT_OF_RANGE)), c.flags)
        // A part that starts outside the message is still dropped, and a negative start too.
        val gone = check("auto 250", logSeg(2..3), logSeg(-1..0))
        assertEquals(emptyList(), gone.segments)
        assertEquals(2, gone.dropped)
    }

    @Test fun twoPartsWithTheSameAmountKeepOnlyTheFirst() {
        val c = check("auto 250 lunch", logSeg(0..1), logSeg(2..2))
        assertEquals(1, c.segments.size)
        assertEquals(1, c.dropped)
    }

    @Test fun fc173_aWorkflowThisAppCannotRunOrTheGateLocksBecomesNoneFits() {
        fun q(id: String) = check("how much", Segment(0..1, Intent.QUESTION, SegmentFields.Question(id))).segments[0].fields as SegmentFields.Question
        assertEquals("spend_in_period", q("spend_in_period").workflowId)
        assertNull(q("needs_new_action").workflowId)
        assertNull(q("pro_only").workflowId)
        assertNull(q("made_up").workflowId)
    }

    @Test fun fc174_aReasonLineWithAnInventedNumberIsNotShown() {
        val f = SegmentFields.Question("spend_in_period", mapOf("words" to SlotValue.Words(8..9)), reasoning = "you spent 4500 on food")
        val q = check("how much on food", Segment(0..3, Intent.QUESTION, f)).segments[0].fields as SegmentFields.Question
        assertNull(q.reasoning)
        assertTrue(q.slots.isEmpty(), "slot words outside the message are dropped")
    }

    @Test fun fc164_anEditOfAnEntryThatIsNotOfferedAsksWhichOne() {
        val ok = check("last one 300", Segment(0..2, Intent.EDIT, SegmentFields.Edit(EntryTarget.Recent("e1"), EditField.AMOUNT, "a1")))
        assertNull(ok.segments[0].ask)
        val unknown = check("last one 300", Segment(0..2, Intent.EDIT, SegmentFields.Edit(EntryTarget.Recent("e9"), EditField.AMOUNT, "a1")))
        assertEquals(AskTemplate.ASK_WHICH_ENTRY, unknown.segments[0].ask?.template)
        val delete = check("delete it", Segment(0..1, Intent.DELETE, SegmentFields.Delete(DeleteKind.ENTRY, EntryTarget.Recent("e9"))))
        assertEquals(AskTemplate.ASK_WHICH_ENTRY, delete.segments[0].ask?.template)
    }

    @Test fun settingsScreensAndHelpMustBeFromTheLists() {
        fun intent(s: Segment) = check("set theme dark", s).segments[0].intent
        assertEquals(Intent.SETTING, intent(Segment(0..2, Intent.SETTING, SegmentFields.Setting("theme", "midnight"))))
        assertEquals(Intent.UNCLEAR, intent(Segment(0..2, Intent.SETTING, SegmentFields.Setting("theme", "neon"))))
        assertEquals(Intent.UNCLEAR, intent(Segment(0..2, Intent.NAVIGATE, SegmentFields.Navigate("casino"))))
        assertEquals(Intent.UNCLEAR, intent(Segment(0..2, Intent.HELP, SegmentFields.Help("nope"))))
        assertEquals(Intent.UNCLEAR, intent(Segment(0..2, Intent.LOG, SegmentFields.None)), "fields must fit the intent")
    }

    @Test fun anAnswerWithNoOpenAskIsUnclearAndAnUnknownAmountIsRestated() {
        val none = check("220", Segment(0..0, Intent.ANSWER_TO_ASK, SegmentFields.AnswerToAsk(AskReply.AMOUNT, "a1")))
        assertEquals(Intent.UNCLEAR, none.segments[0].intent)
        val wrong = check("220", Segment(0..0, Intent.ANSWER_TO_ASK, SegmentFields.AnswerToAsk(AskReply.AMOUNT, "a7")), pending = true)
        assertEquals(AskReply.RESTATED, (wrong.segments[0].fields as SegmentFields.AnswerToAsk).reply)
    }
}
