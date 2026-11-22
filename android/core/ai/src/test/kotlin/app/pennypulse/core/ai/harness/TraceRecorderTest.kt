package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.privacy.KeptItem
import app.pennypulse.domain.chat.DataRow
import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.StepStatus
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/** P13 part H (S7-C11): the trace is a fold of the real events, live as well as finished; nothing is added that did not happen. */
class TraceRecorderTest {
    private fun started(
        id: Int,
        name: StepName,
        where: Where = Where.PHONE,
        tool: String = name.key,
    ) = HarnessEvent.StepStarted(id, name, where, tool)

    @Test fun aStepWithNoEndYetIsRunningAndHasNoTime() {
        val trace = TraceRecorder.fold(listOf(started(1, StepName.PREPARE), HarnessEvent.StepFinished(1, "4 words", 12), started(2, StepName.RUN)))!!
        assertEquals(listOf(StepStatus.DONE, StepStatus.RUNNING), trace.steps.map { it.status })
        assertEquals(listOf(12L, null), trace.steps.map { it.ms })
        assertTrue(trace.running)
        assertFalse(trace.copy(steps = trace.steps.take(1)).running)
    }

    @Test fun nothingStartedMeansNoTrace() {
        assertNull(TraceRecorder.fold(listOf(HarnessEvent.Stopped(Stop.Locked()), HarnessEvent.Done(0, 0))))
    }

    @Test fun aFailedStepKeepsItsReasonAsTheResult() {
        val trace = TraceRecorder.fold(listOf(started(1, StepName.RUN), HarnessEvent.StepFailed(1, "not_found", 5)))!!
        assertEquals(StepStatus.FAILED, trace.steps.single().status)
        assertEquals("not_found", trace.steps.single().result)
    }

    @Test fun stepDataBelongsToTheStepRunningWhenItCame() {
        val rows = listOf(DataRow("spent", "₹2,300"), DataRow("left", "₹700"))
        val trace = TraceRecorder.fold(
            listOf(
                started(1, StepName.ROUTE),
                HarnessEvent.StepFinished(1, "ok", 1),
                started(2, StepName.RUN, tool = "budget_status(period=this)"),
                HarnessEvent.StepData(rows),
                HarnessEvent.StepFinished(2, "2 values", 30),
            ),
        )!!
        assertEquals(emptyList(), trace.steps[0].data)
        assertEquals(rows, trace.steps[1].data)
    }

    @Test fun sentAndKeptGoToTheNextCloudStepAndTheReplySwapAndGuardToTheLastOne() {
        val trace = TraceRecorder.fold(
            listOf(
                started(1, StepName.PRIVACY),
                HarnessEvent.StepFinished(1, "3 kinds kept", 4),
                HarnessEvent.Sent("""{"question":"why {RESULT_1}"}"""),
                HarnessEvent.Kept(setOf(KeptItem.BALANCES, KeptItem.SALARY_AND_INCOME)),
                started(2, StepName.ANSWER, Where.CLOUD),
                HarnessEvent.CloudReply("About RESULT_1 a day."),
                HarnessEvent.StepFinished(2, "1 sentences", 2_300),
                started(3, StepName.GUARD),
                HarnessEvent.Guarded(9, emptyList()),
                HarnessEvent.Swapped(listOf(DataRow("RESULT_1", "₹612"))),
                HarnessEvent.StepFinished(3, "9 numbers checked, 0 invented", 4),
                HarnessEvent.Done(2_400, 3),
            ),
        )!!
        assertNull(trace.steps[0].cloud, "a phone step has no cloud detail")
        val cloud = trace.steps[1].cloud!!
        assertEquals("""{"question":"why {RESULT_1}"}""", cloud.sent)
        assertEquals(listOf("BALANCES", "SALARY_AND_INCOME"), cloud.kept)
        assertEquals("About RESULT_1 a day.", cloud.reply)
        assertEquals(listOf(DataRow("RESULT_1", "₹612")), cloud.swaps)
        assertEquals(9, cloud.checked)
        assertEquals(StepPlace.CLOUD, trace.steps[1].place)
        assertEquals(2_400, trace.durationMs)
        assertEquals(1, trace.cloudCalls)
    }

    @Test fun reasoningIsOnlyWhatTheModelReturnedAndSitsUnderItsCloudStep() {
        val trace = TraceRecorder.fold(
            listOf(
                HarnessEvent.Sent("{}"),
                started(1, StepName.UNDERSTAND, Where.CLOUD),
                HarnessEvent.StepFinished(1, "question", 900),
                started(2, StepName.CHECK),
                HarnessEvent.StepFinished(2, "1 parts", 2),
                HarnessEvent.Reasoning("Food grew most, so look there first."),
            ),
        )!!
        assertEquals(listOf("Food grew most, so look there first."), trace.steps[0].reasoning)
        assertEquals(emptyList(), trace.steps[1].reasoning)
    }

    @Test fun aRetryCarriesTheSamePayloadAndIsMarked() {
        val trace = TraceRecorder.fold(
            listOf(
                HarnessEvent.Sent("payload"),
                started(1, StepName.UNDERSTAND, Where.CLOUD),
                HarnessEvent.StepFailed(1, "no_answer", 10_000),
                HarnessEvent.Retrying,
                started(2, StepName.UNDERSTAND, Where.CLOUD),
            ),
        )!!
        assertEquals(listOf(false, true), trace.steps.map { it.retry })
        assertEquals(listOf("payload", "payload"), trace.steps.map { it.cloud?.sent })
        assertEquals(1, trace.cloudCalls, "the retry is still running, so only the failed call counts so far")
    }
}
