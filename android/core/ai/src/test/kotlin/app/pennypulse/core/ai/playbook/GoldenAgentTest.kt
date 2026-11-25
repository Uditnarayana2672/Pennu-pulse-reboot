package app.pennypulse.core.ai.playbook

import app.pennypulse.core.ai.context.AgentLane
import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.harness.LaneSelector
import app.pennypulse.core.ai.loop.AgentRequest
import app.pennypulse.core.ai.loop.LoopGoal
import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.SlotValue
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.review.Proposal
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@Serializable
data class RecordedAgent(val workflow: String?, val slots: Map<String, String>, val turns: List<JsonObject>)

@Serializable
data class GoldenAgentCase(
    val id: String,
    val language: String,
    val text: String,
    val lane: String,
    val playbook: String?,
    val slots: Map<String, String>,
    val mustContain: List<String>,
    val mustNotAsk: List<String>,
    val reads: List<String>,
    val recording: RecordedAgent,
    val questions: List<String> = listOf(text),
    val amountMinor: Long? = null,
) {
    override fun toString() = id
}

/** A wire-turn recording replaces the model. Slot resolution, tool dispatch, grounded answers and review rows run on the JVM. */
@RunWith(Parameterized::class)
class GoldenAgentTest(private val case: GoldenAgentCase) : PlaybookReplayFixture() {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<GoldenAgentCase> {
            val cases = File("../../../docs/test-plans/golden-agent.jsonl").readLines().map { Json.decodeFromString<GoldenAgentCase>(it) }
            require(cases.distinctBy { it.id }.size == cases.size)
            for (lang in listOf("en", "hinglish", "hi")) {
                val local = cases.filter { it.language == lang }
                require(local.distinctBy { it.text }.size >= 60)
                require(local.count { it.questions.size > 1 } >= 10 && local.count { it.playbook == "plan_budget" } >= 10)
            }
            return cases
        }
    }

    @Test fun replay() = runTest {
        recordedFacts = true
        val req = request(case.text)
        val language = Language.entries.single { it.stored == case.language }
        val input = Preparer.prepare(PrepareRequest(case.text, language, req.context.question.today, req.context.question.categories))
        val recording = case.recording
        val fields = SegmentFields.Question(recording.workflow, recording.slots.mapValues { SlotValue.Id(it.value) })
        val segment = LaneSelector.resolve(Segment(input.words.indices, Intent.QUESTION, fields), input, null)
        val question = assertIs<SegmentFields.Question>(segment.fields)
        val book = playbooks[question.workflowId]
        val simple = question.workflowId in setOf("balance_all", "safe_to_spend_today")
        val lane = LaneSelector.select(segment.intent, book != null, simple, null, LaneSelector.policyOnly(case.text))
        if (lane == AgentLane.L1 || lane == AgentLane.L0) {
            assertEquals(case.lane, lane.name)
            assertEquals(case.playbook, question.workflowId)
            assertEquals(case.slots, question.slots.mapValues { assertIs<SlotValue.Id>(it.value).id })
            val (reply, reads) = if (simple) {
                app.pennypulse.core.ai.workflow.WorkflowRunnerTest().replaySimple(checkNotNull(question.workflowId), language, case.text)
            } else {
                LaneSelector.policyReply(case.text) to emptyList()
            }
            assertEquals(case.reads, reads)
            case.mustContain.forEach { assertTrue(it in reply.text || reply.chips.any { chip -> chip.label == it }) }
            assertEquals(0, modelCalls)
            return@runTest
        }
        assertEquals(case.playbook, book?.id)
        assertEquals(case.lane, lane.name)
        case.amountMinor?.let { assertEquals(it, input.amounts.single().value.minor) }
        val goals = case.questions.mapIndexed { index, text -> LoopGoal("g${index + 1}", index, text) }
        val request = req.copy(
            id = case.id,
            context = req.context.copy(question = input, lane = lane),
            goals = goals,
            slots = question.slots.mapValues { (_, slot) -> assertIs<SlotValue.Id>(slot).id },
        )
        val turns = recording.turns.map { it.toString() }.toTypedArray()
        if (book != null) {
            val result = runner(*turns).run(book, request, trace)
            if (case.playbook == "plan_budget") {
                assertIs<PlaybookOutcome.Proposed>(result)
                val limit = assertIs<Proposal.SetLimit>(proposed.single().single())
                assertEquals("next", limit.periodId)
                assertEquals(Money(300_000), limit.amount)
            } else {
                assertEquals(PlaybookOutcome.Done, result)
            }
            val card = bodies.first().getValue("layers").jsonObject.getValue("C5").jsonObject.getValue("playbook").jsonObject
            assertEquals(case.slots, card.getValue("slots").jsonObject.mapValues { it.value.jsonPrimitive.content })
        } else {
            assertEquals(AgentLane.L3, lane)
            replayLoop(*turns).run(AgentRequest(request.id, request.context, goals, request.privacy), trace)
        }
        assertEquals(case.reads.sorted(), calls.map { it.first }.sorted())
        assertEquals(turns.size, modelCalls)
        assertTrue(events.filterIsInstance<HarnessEvent.AgentAsked>().none { it.ask.kind in case.mustNotAsk })
        val reply = events.filterIsInstance<HarnessEvent.Replied>().single()
        case.mustContain.forEach { assertTrue(it in reply.text, "Missing $it in ${reply.text}") }
        if (goals.size > 1) assertEquals(case.questions, reply.sections.map { it.title })
    }
}
