package app.pennypulse.domain.ai

import app.pennypulse.domain.result.PennyResult
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

/** LLD 21 §5 (H11): the one understanding format. Its names are what both adapters and the training data use, so they are locked. */
class UnderstandingTest {
    @Test fun theFifteenIntentsOfV1AreLockedByStoredName() {
        assertEquals(
            listOf(
                "log", "setup", "edit", "delete", "undo", "question", "setting", "navigate", "help", "learned",
                "answer_to_ask", "chitchat", "not_a_log", "out_of_scope", "unclear",
            ),
            Intent.entries.map { it.stored },
        )
        Intent.entries.forEach { assertEquals(it, Intent.parse(it.stored)) }
        assertNull(Intent.parse("plan_question"), "plan-then-run is step 10, not an intent")
    }

    @Test fun confidenceIsThousandthsAndRefusesAnythingOutside() {
        assertEquals(1000, Confidence(Confidence.MAX).permille)
        assertFailsWith<IllegalArgumentException> { Confidence(-1) }
        assertFailsWith<IllegalArgumentException> { Confidence(1001) }
    }

    @Test fun wave1LanguagesUseTheConfigCodes() {
        assertEquals(listOf("en", "hinglish", "hi"), Language.entries.map { it.stored })
        assertNull(Language.parse("te"))
    }

    @Test fun theSixAskTemplatesOfTheTrainingPlanPlusWhichEntryExist() {
        assertEquals(7, AskTemplate.entries.size)
        assertEquals(AskTemplate.ASK_PAID_AMOUNT, AskTemplate.valueOf("ASK_PAID_AMOUNT"))
    }

    /** "auto 250, dinner 300": two LOG segments that pick candidates by id; the port hands it over unchanged. */
    @Test fun anUnderstanderReturnsSegmentsOfIdsAndWordRangesOnly() = runTest {
        val u = Understanding(
            segments = listOf(
                Segment(0..1, Intent.LOG, SegmentFields.Log(Direction.EXPENSE, AmountChoice.Candidate("a1"), CategoryChoice.Existing("c3"))),
                Segment(
                    2..3,
                    Intent.LOG,
                    SegmentFields.Log(Direction.EXPENSE, AmountChoice.Candidate("a2"), CategoryChoice.New(2..2), noteWords = listOf(2)),
                ),
            ),
            modelId = "fake",
        )
        val understander = Understander { PennyResult.Ok(u) }
        val input = PreparedInput("auto 250, dinner 300", Language.EN, emptyList(), LocalDate.parse("2026-11-22"))
        assertEquals(PennyResult.Ok(u), understander.understand(input))
    }
}
