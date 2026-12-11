package app.pennypulse.core.aicloud

import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.harness.ProfileCard
import app.pennypulse.core.ai.harness.QuestionTask
import app.pennypulse.core.ai.harness.RunStep
import app.pennypulse.core.ai.harness.RunTrace
import app.pennypulse.core.ai.harness.StepName
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.harness.Where
import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.core.ai.privacy.FieldValue
import app.pennypulse.core.ai.privacy.ResultField
import app.pennypulse.core.ai.response.ResponsePipeline
import app.pennypulse.core.ai.response.SessionThread
import app.pennypulse.core.ai.workflow.ExplainCall
import app.pennypulse.core.ai.workflow.Explained
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.money.Money
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Test

/** LLD 24 §21 (P19 part E): the workflow explanation through purpose `compose`, with the same privacy floor as before. Invented figures. */
class ComposingExplainerTest {
    private val kit = CloudKit()
    private val thread = SessionThread()

    private class Recorder : RunTrace {
        val events = mutableListOf<HarnessEvent>()

        override suspend fun emit(e: HarnessEvent) {
            events += e
        }

        override suspend fun begin(
            name: StepName,
            where: Where,
            tool: String,
        ): RunStep = object : RunStep {
            override suspend fun finish(result: String) = Unit

            override suspend fun fail(reason: String) = Unit
        }
    }

    private val results = listOf(
        ResultField("s1.top_amount", FieldValue.Amount(Money(530_000)), Sensitivity.PUBLIC),
        ResultField("s2.saved", FieldValue.Amount(Money(1_100_000)), Sensitivity.CORE),
        ResultField("s2.saved_pct", FieldValue.Percent(22), Sensitivity.PUBLIC),
    )

    private fun call(extra: List<ResultField> = emptyList()) = ExplainCall(
        QuestionTask(
            SegmentFields.Question("total_spent"),
            Preparer.prepare(PrepareRequest("how much did I save", Language.EN, LocalDate.parse("2026-07-16"))),
            "req-c",
            0,
            identity = kit.identity,
            accounts = listOf(kit.hdfc),
            profile = ProfileCard(streakDays = 12, monthsUsing = 5),
        ),
        "total_spent",
        "Summarise.",
        results + extra,
    )

    private suspend fun explain(
        http: Scripted,
        trace: Recorder = Recorder(),
        extra: List<ResultField> = emptyList(),
    ) = ComposingExplainer(kit.converse(http), AppVersion("1"), { composer -> ResponsePipeline(composer) }, thread).explain(call(extra), trace)

    private val good = "**You saved {RESULT_1}, which is 22% of your income.** " +
        "Your top category cost ₹5,300 and you have logged 12 days in a row, so the month looks steady."

    @Test fun `compose carries the brief with references and never the private amount, and the placeholder is filled on the phone`() = runTest {
        val http = Scripted(kit.answer(good))
        val out = explain(http)
        val text = assertIs<Explained.Text>(out).text
        assertTrue(text.startsWith("**You saved ₹11,000, which is 22% of your income.**"), text)
        val sent = http.bodies.single()
        assertTrue(""""purpose":"compose"""" in sent && """"requestId":"req-c"""" in sent, "same request id as the question (PP-D48)")
        assertFalse("11,000" in sent || "1100000" in sent || "11000" in sent, "the saved amount never left the phone: $sent")
        assertTrue("{RESULT_1}" in sent && "₹5,300" in sent)
        assertFalse(kit.identity.names.any { it in sent }, "no name in the compose body")
        val body = Json.parseToJsonElement(sent).jsonObject.getValue("body").jsonObject
        assertEquals(setOf("brief", "thread", "exemplars", "language"), body.keys)
        assertEquals("QUICK_FACT", body.getValue("brief").jsonObject.getValue("shape").toString().trim('"'))
    }

    @Test fun `an invented number is rewritten once under the same request id and the rest is kept`() = runTest {
        val bad = good.replace("so the month looks steady", "so the month looks 9,999 percent steady")
        val http = Scripted(kit.answer(bad), kit.answer("so the month looks steady."))
        val text = assertIs<Explained.Text>(explain(http)).text
        assertFalse("9,999" in text, text)
        assertEquals(2, http.bodies.size)
        assertTrue(http.bodies.all { """"requestId":"req-c"""" in it })
        assertTrue(""""repair"""" in http.bodies.last())
    }

    @Test fun `when the cloud says no the stop is kept so the existing notices still work`() = runTest {
        val out = explain(Scripted(kit.err(503, "ServiceBusy")))
        assertEquals(Explained.NotShown("cloud", Stop.Busy), out)
    }

    @Test fun `anything the canary finds is not sent and the answer is not shown from the cloud`() = runTest {
        val http = Scripted()
        val out = explain(http, extra = listOf(ResultField("s3.note", FieldValue.Text("HDFC"), Sensitivity.PUBLIC)))
        assertIs<Explained.NotShown>(out)
        assertTrue(http.bodies.isEmpty())
    }

    @Test fun `the second question carries the first question's finding in the thread`() = runTest {
        explain(Scripted(kit.answer(good)))
        val http = Scripted(kit.answer(good))
        explain(http)
        val sent = http.bodies.single()
        assertTrue("FOUND t1 You saved" in sent || "FOUND t1" in sent, sent)
    }
}
