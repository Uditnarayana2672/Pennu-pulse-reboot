package app.pennypulse.core.actions

import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private class FakeWrite : Action<Int, Int> {
    var runs = 0
    override val spec =
        ActionSpec(
            name = ActionName("double_it"),
            kind = ActionKind.WRITE,
            featureKey = FeatureKey.SCREENS_ALL,
            lockSafe = false,
            outputFields = listOf(OutputField("value", Sensitivity.PUBLIC)),
            aliases = setOf(ActionName("twice")),
        )

    override suspend fun run(
        input: Int,
        ctx: ActionContext,
    ): PennyResult<Int> {
        runs++
        return PennyResult.Ok(input * 2)
    }
}

private class FakeDelete : Action<String, Unit> {
    var runs = 0
    override val spec = ActionSpec(ActionName("delete_it"), ActionKind.DESTRUCTIVE, FeatureKey.SCREENS_ALL, false, emptyList())

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<Unit> {
        runs++
        return PennyResult.Ok(Unit)
    }
}

private class RecordingSink : ReviewSink {
    val proposed = mutableListOf<Pair<ActionName, Any?>>()

    override suspend fun propose(
        name: ActionName,
        input: Any?,
        ctx: ActionContext,
    ): PennyResult<Unit> {
        proposed += name to input
        return PennyResult.Ok(Unit)
    }
}

class ActionExecutorTest {
    private val write = FakeWrite()
    private val delete = FakeDelete()
    private val catalog = SetActionCatalog(setOf(write, delete))
    private val manual = ActionContext(Channel.MANUAL, locked = false)

    private fun executor(
        gateOpen: Boolean = true,
        sink: ReviewSink = NoReviewSink,
    ) = ActionExecutor(catalog, PolicyEngine { if (gateOpen) GateDecision.Allowed else GateDecision.Locked }, sink)

    @Test fun unknownNameIsNotFoundAndNeverGuessed() =
        runTest {
            assertEquals(PennyResult.Err(PennyError.NotFound), executor().execute(ActionName("double"), 2, manual))
        }

    @Test fun runDecisionRunsTheActionByNameOrAlias() =
        runTest {
            assertEquals(PennyResult.Ok(4), executor().execute(ActionName("double_it"), 2, manual))
            assertEquals(PennyResult.Ok(6), executor().execute(ActionName("twice"), 3, manual))
            assertEquals(2, write.runs)
        }

    @Test fun closedGateIsNotAllowedAndNothingRuns() =
        runTest {
            assertEquals(PennyResult.Err(PennyError.NotAllowed("gate_closed")), executor(gateOpen = false).execute(ActionName("double_it"), 2, manual))
            assertEquals(0, write.runs)
        }

    @Test fun lockedDenialIsLocked() =
        runTest {
            assertEquals(PennyResult.Err(PennyError.Locked), executor().execute(ActionName("double_it"), 2, manual.copy(locked = true)))
            assertEquals(0, write.runs)
        }

    @Test fun destructiveNeedsConfirmationThenRunsWithAProposalId() =
        runTest {
            val first = executor().execute(ActionName("delete_it"), "t1", manual)
            assertEquals(PennyResult.Err(PennyError.NeedsConfirmation("confirm_delete_it")), first)
            assertEquals(0, delete.runs)
            assertEquals(PennyResult.Ok(Unit), executor().execute(ActionName("delete_it"), "t1", manual.copy(confirmedBy = Confirmation.Dialog)))
            assertEquals(1, delete.runs)
        }

    @Test fun writeFromVoiceGoesToReviewAndSavesNothing() =
        runTest {
            val sink = RecordingSink()
            val result = executor(sink = sink).execute(ActionName("twice"), 5, ActionContext(Channel.VOICE, locked = false))
            assertSame<Any?>(Proposed, (result as PennyResult.Ok).value)
            assertEquals<List<Pair<ActionName, Any?>>>(listOf(ActionName("double_it") to 5), sink.proposed)
            assertEquals(0, write.runs)
        }

    @Test fun untilStep5ReviewIsUnavailable() =
        runTest {
            val result = executor().execute(ActionName("double_it"), 5, ActionContext(Channel.CHAT, locked = false))
            assertEquals(PennyResult.Err(PennyError.Unavailable(retryable = false)), result)
            assertEquals(0, write.runs)
        }
}

class SetActionCatalogTest {
    @Test fun findsByNameAndAlias() {
        val write = FakeWrite()
        val catalog = SetActionCatalog(setOf(write, FakeDelete()))
        assertSame(write, catalog.find(ActionName("double_it")))
        assertSame(write, catalog.find(ActionName("twice")))
        assertNull(catalog.find(ActionName("missing")))
        assertEquals(listOf("delete_it", "double_it"), catalog.all().map { it.name.value })
    }

    @Test fun emptySetIsAValidCatalog() {
        assertTrue(SetActionCatalog(emptySet()).all().isEmpty())
    }

    @Test fun duplicateNameIsRejectedAtConstruction() {
        assertFailsWith<IllegalArgumentException> { SetActionCatalog(setOf(FakeWrite(), FakeWrite())) }
    }

    @Test fun aliasClashingWithAnotherNameIsRejected() {
        val clash =
            object : Action<Unit, Unit> {
                override val spec =
                    ActionSpec(ActionName("other"), ActionKind.READ, FeatureKey.READS_BASIC, false, emptyList(), aliases = setOf(ActionName("double_it")))

                override suspend fun run(
                    input: Unit,
                    ctx: ActionContext,
                ) = PennyResult.Ok(Unit)
            }
        assertFailsWith<IllegalArgumentException> { SetActionCatalog(setOf(FakeWrite(), clash)) }
    }
}
