package app.pennypulse.core.ai.harness

import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.CategoryChoice
import app.pennypulse.domain.ai.Direction
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.StatedTime
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.lock.AppLockState
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.voice.VoiceBlock
import app.pennypulse.domain.voice.VoiceIntakeResult
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** P14 E: spoken words reach the harness like typed text and come back as a result the logger and the Speak overlay can act on. */
class HarnessVoiceIntakeTest {
    private val desk = FakeDesk()
    private val model = ScriptedModel()
    private var readiness = CloudReadiness.READY
    private var requestIds = 0

    private val harness = Harness(
        context = HarnessContext { Fixture.context().snapshot().copy(cloud = readiness) },
        understanders = model,
        validator = UnderstandingValidator(WorkflowCatalog { null }) { Fixture.allowAll.canUse(it) },
        router = Router(Fixture.ids()),
        desk = desk,
        gate = FeatureGate { Fixture.allowAll.canUse(it) },
        clock = MutableClock(),
        newRequestId = { "req-${++requestIds}" },
    )
    private var locked = false
    private val intake = HarnessVoiceIntake(harness, AppLockState { locked })

    private fun log(p: PreparedInput, from: String, to: String) =
        Segment(
            p.at(from)..p.at(to),
            Intent.LOG,
            SegmentFields.Log(Direction.EXPENSE, AmountChoice.Candidate(p.amountAt(to)), CategoryChoice.Existing(Fixture.food.id)),
        )

    @Test fun twoSpokenEntriesAreProposedAsTwoRowsWithATrace() = runTest {
        model.next = { p -> PennyResult.Ok(Understanding(listOf(log(p, "auto", "250"), log(p, "dinner", "300")), "fake")) }
        val result = intake.submit("auto 250, dinner 300")
        assertEquals(2, assertIs<VoiceIntakeResult.Proposed>(result).rows)
        assertTrue(result.trace!!.steps.isNotEmpty())
        assertEquals(2, desk.rows().size)
    }

    /** P17 part B: each row keeps the time words inside its own words; the model never has to return them. */
    @Test fun eachRowKeepsItsOwnTimeWords() = runTest {
        model.next = { p -> PennyResult.Ok(Understanding(listOf(log(p, "lunch", "180"), log(p, "dinner", "300")), "fake")) }
        intake.submit("lunch around 1 180, dinner 300")
        val rows = desk.rows().filterIsInstance<Proposal.Log>()
        assertEquals(listOf(Daypart.LUNCH, Daypart.DINNER), rows.map { it.daypart })
        assertEquals(listOf<StatedTime?>(StatedTime.Approx(LocalTime.of(13, 0)), null), rows.map { it.time })
    }

    @Test fun aLockedQuickAddNeverSendsWordsToTheModel() = runTest {
        locked = true
        model.next = { p -> PennyResult.Ok(Understanding(listOf(log(p, "auto", "250")), "fake")) }
        assertEquals(VoiceBlock.APP_LOCKED, assertIs<VoiceIntakeResult.Blocked>(intake.submit("auto 250")).why)
        assertTrue(desk.batches.isEmpty())
        locked = false
        assertEquals(1, assertIs<VoiceIntakeResult.Proposed>(intake.submit("auto 250")).rows)
    }

    @Test fun aSpokenMessageNeedsSignInLikeATypedOne() = runTest {
        readiness = CloudReadiness.NEEDS_SIGN_IN
        assertEquals(VoiceBlock.SIGN_IN, assertIs<VoiceIntakeResult.Blocked>(intake.submit("auto 250")).why)
        assertTrue(desk.batches.isEmpty())
    }

    /** The harness answers words it cannot use with a short reply (never rows), so the screens show that line. */
    @Test fun wordsWithNothingInThemGetAReplyAndNoRows() = runTest {
        model.next = { PennyResult.Ok(Understanding(emptyList(), "fake")) }
        assertIs<VoiceIntakeResult.Replied>(intake.submit("hmm"))
        assertTrue(desk.batches.isEmpty())
    }
}
