package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.context.AgentLane
import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ai.context.TurnAskOption
import app.pennypulse.core.ai.models.*
import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.SetupKind
import java.time.LocalDate
import kotlin.test.*

class LaneAndReplyTest {
    @Test fun lanesAfterUnderstanding() {
        for (intent in Intent.entries - Intent.QUESTION) {
            val simple = intent in setOf(Intent.CHITCHAT, Intent.NOT_A_LOG, Intent.OUT_OF_SCOPE, Intent.UNCLEAR)
            assertEquals(if (simple) AgentLane.L0 else AgentLane.L1, LaneSelector.select(intent, false, false, null))
        }
        fun question(book: Boolean, template: Boolean, confidence: Int?, policy: Boolean = false) =
            LaneSelector.select(Intent.QUESTION, book, template, confidence, policy)
        assertEquals(AgentLane.L1, question(false, true, 990))
        assertEquals(AgentLane.L2, question(true, false, 750))
        assertEquals(AgentLane.L3, question(true, false, 300))
        assertEquals(AgentLane.L3, question(false, false, null))
        assertEquals(AgentLane.L0, question(false, false, null, true))
    }

    @Test fun mixedSetupJudgementAndFollowupsUseOnlyTheirOwnSegments() {
        fun resolve(text: String, fields: SegmentFields, previous: String? = null): Segment {
            val input = Preparer.prepare(PrepareRequest(text, Language.EN, LocalDate.of(2026, 11, 25)))
            val intent = if (fields is SegmentFields.Setup) Intent.SETUP else Intent.QUESTION
            return LaneSelector.resolve(Segment(input.words.indices, intent, fields), input, previous)
        }
        val setup = SegmentFields.Setup(SetupKind.SET_LIMIT)
        val q = SegmentFields.Question(null)
        assertEquals(Intent.QUESTION, resolve("set my budget based on this month", setup).intent)
        assertEquals(Intent.SETUP, resolve("plan food 8000", setup.copy(amountId = "a1")).intent)
        assertEquals("can_i_spend", (resolve("is 300 for lunch too much?", q).fields as SegmentFields.Question).workflowId)
        assertEquals("compare_last_month", (resolve("and last month?", q, "compare_last_month").fields as SegmentFields.Question).workflowId)
        assertEquals(null, (resolve("how often do I eat out?", q, "compare_last_month").fields as SegmentFields.Question).workflowId)
    }

    @Test fun modelChainsFilterCapabilitiesBeforeApplyingConfiguredOrder() {
        val clock = MutableClock()
        var phone = DeviceState()
        val router = ModelRouter({ mapOf("understand" to listOf("cloud.small", "local.understand", "code")) }, { phone }, clock)
        fun chain(task: ModelTask = ModelTask.UNDERSTAND, ready: Boolean = true, warm: Boolean = false, allowed: Boolean = true) =
            router.chain(task, ready, warm, allowed)
        assertEquals(listOf("cloud.small", "local.understand"), chain())
        assertEquals(listOf("cloud.small"), chain(ready = false))
        assertEquals(listOf("code", "local.understand", "cloud.small"), chain(ModelTask.ASK_REPLY))
        for (task in listOf(ModelTask.LOOP, ModelTask.EXPLAIN)) assertEquals(listOf("cloud.small"), chain(task))
        for (state in listOf(DeviceState(locked = true), DeviceState(online = false))) {
            phone = state
            assertEquals(listOf("local.understand"), chain())
        }
        for (state in listOf(DeviceState(hot = true), DeviceState(saver = true))) {
            phone = state
            assertEquals(listOf("cloud.small"), chain())
            assertEquals(listOf("local.understand"), chain(warm = true, allowed = false))
        }
        router.busy()
        clock.now = clock.now.plusSeconds(299)
        assertEquals(emptyList(), chain(ModelTask.LOOP))
        clock.now = clock.now.plusSeconds(1)
        assertEquals(listOf("cloud.small"), chain(ModelTask.LOOP))
    }

    @Test fun pendingAskSeparatesAnswersFromNewRequests() {
        assertEquals(AskResolver.Outcome.NEW_REQUEST, AskResolver.classify(listOf(Intent.QUESTION)))
        assertEquals(AskResolver.Outcome.NEW_REQUEST, AskResolver.classify(listOf(Intent.LOG)))
        assertEquals(AskResolver.Outcome.ANSWER, AskResolver.classify(listOf(Intent.ANSWER_TO_ASK)))
        assertEquals(AskResolver.Outcome.BOTH, AskResolver.classify(listOf(Intent.ANSWER_TO_ASK, Intent.LOG)))
        assertEquals(AskResolver.Outcome.UNCLEAR, AskResolver.classify(listOf(Intent.UNCLEAR)))
    }

    @Test fun optionOrdinalMultipleOrKindOtherwiseUseUnderstanding() {
        val options = listOf("Food", "Travel", "Fuel").map { TurnAskOption(it, it.lowercase(), null) }
        val ask = TurnAction.Ask("preference", "Which?", options, "", emptyList())
        assertEquals("travel", AskResolver.option(ask, "Second"))
        assertEquals("travel", AskResolver.option(ask, "2"))
        assertEquals("food", AskResolver.option(ask, "FOOD"))
        assertEquals("food, travel, fuel", AskResolver.option(ask, "all three"))
        assertEquals("food, travel", AskResolver.option(ask.copy(options = options.take(2)), "both"))
        assertNull(AskResolver.option(ask, "record lunch"))
        fun parse(
            kind: String,
            text: String,
        ) = AskResolver.parse(ask.copy(kind = kind), Preparer.prepare(PrepareRequest(text, Language.EN, LocalDate.of(2026, 11, 25))))
        assertEquals("yes", parse("confirm_assumption", "yes"))
        assertEquals("₹500", parse("income_amount", "₹500"))
        assertNull(parse("income_amount", "log lunch ₹500"))
    }

    @Test fun al08Al40PolicyOnlyGetsTheScreenAndPersonalDataKeepsItsOwnLane() {
        fun lane(text: String, hasBook: Boolean) =
            LaneSelector.select(Intent.QUESTION, hasBook, false, null, LaneSelector.policyOnly(text))
        assertEquals(AgentLane.L0, lane("What is the refund policy?", false))
        assertEquals(AgentLane.L2, lane("How does my budget look?", true))
        assertEquals(AgentLane.L3, lane("How does my subscription affect my spending?", false))
    }
}
