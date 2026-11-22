package app.pennypulse.core.aicloud

import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.harness.ProfileCard
import app.pennypulse.core.ai.harness.QuestionTask
import app.pennypulse.core.ai.harness.RunStep
import app.pennypulse.core.ai.harness.RunTrace
import app.pennypulse.core.ai.harness.StepName
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.harness.TemplateKind
import app.pennypulse.core.ai.harness.Texts
import app.pennypulse.core.ai.harness.Where
import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.core.ai.privacy.FieldValue
import app.pennypulse.core.ai.privacy.ResultField
import app.pennypulse.core.ai.workflow.ExplainCall
import app.pennypulse.core.ai.workflow.Explained
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.chat.DataRow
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

/** P13 part F: the cloud explanation of a workflow (LLD 21 §11.2, LLD 09 §4). Invented figures (test-only). */
class CloudExplainerTest {
    private val kit = CloudKit()
    private val texts = Texts()

    private class Recorder : RunTrace {
        val events = mutableListOf<HarnessEvent>()
        val steps = mutableListOf<Pair<StepName, Where>>()
        val ends = mutableListOf<String>()

        override suspend fun emit(e: HarnessEvent) {
            events += e
        }

        override suspend fun begin(
            name: StepName,
            where: Where,
            tool: String,
        ): RunStep {
            steps += name to where
            return object : RunStep {
                override suspend fun finish(result: String) {
                    ends += "ok $result"
                }

                override suspend fun fail(reason: String) {
                    ends += "failed $reason"
                }
            }
        }
    }

    private val results =
        listOf(
            ResultField("s1.top_amount", FieldValue.Amount(Money(530_000)), Sensitivity.PUBLIC),
            ResultField("s2.saved", FieldValue.Amount(Money(1_100_000)), Sensitivity.CORE),
            ResultField("s2.saved_pct", FieldValue.Percent(22), Sensitivity.PUBLIC),
        )

    private fun call(
        language: Language = Language.EN,
        profile: ProfileCard = ProfileCard(),
    ) =
        ExplainCall(
            QuestionTask(
                SegmentFields.Question("month_summary"),
                Preparer.prepare(PrepareRequest("summarise my month", language, LocalDate.parse("2026-07-16"))),
                "req-q",
                0,
                identity = kit.identity,
                accounts = listOf(kit.hdfc),
                profile = profile,
            ),
            "month_summary",
            "Summarise the month.",
            results,
        )

    private suspend fun explain(
        reply: String,
        trace: Recorder = Recorder(),
        http: Scripted = Scripted(kit.answer(reply)),
        profile: ProfileCard = ProfileCard(),
    ): Pair<Explained, Scripted> = CloudExplainer(kit.converse(http), AppVersion("1"), texts).explain(call(profile = profile), trace) to http

    @Test fun privateResultsLeaveAsPlaceholdersAndAreFilledBackOnThePhone() = runTest {
        val trace = Recorder()
        val (out, http) = explain("You saved {RESULT_1}, which is 22% of income. Food was ₹5,300.", trace)
        assertEquals(Explained.Text("You saved ₹11,000, which is 22% of income. Food was ₹5,300."), out)
        val sent = http.bodies.single()
        assertFalse("11,000" in sent || "1100000" in sent || "11000" in sent, "the saved amount never left the phone")
        assertTrue("{RESULT_1}" in sent && "₹5,300" in sent && "22%" in sent)
        assertTrue(""""purpose":"workflow_explain"""" in sent && """"requestId":"req-q"""" in sent, "same request id as the question (PP-D48)")
        assertEquals(listOf(StepName.PRIVACY to Where.PHONE, StepName.ANSWER to Where.CLOUD, StepName.GUARD to Where.PHONE), trace.steps)
        assertTrue(trace.events.any { it is HarnessEvent.Sent } && trace.events.any { it is HarnessEvent.Kept })
        assertEquals("ok 2 numbers checked, 0 invented", trace.ends.last())
    }

    /** The profile card (LLD 21 §11.1): exactly the three fields Udit approved on 22 Nov 2026, nothing else about the person. */
    @Test fun theProfileCardIsExactlyTheThreeApprovedFields() = runTest {
        val (_, http) = explain("Food was ₹5,300.", profile = ProfileCard(encouragingOnly = true, streakDays = 12, monthsUsing = 5))
        val sent = Json.parseToJsonElement(http.bodies.single()).jsonObject
        val profile = sent.getValue("body").jsonObject.getValue("profile").jsonObject
        assertEquals(setOf("encouraging_only", "streak_days", "months_using"), profile.keys)
        assertEquals("true", profile.getValue("encouraging_only").toString())
        assertEquals("12", profile.getValue("streak_days").toString())
        assertEquals("5", profile.getValue("months_using").toString())
        val all = http.bodies.single()
        assertFalse("intention" in all || "income" in all.lowercase() || kit.identity.names.any { it in all }, "nothing else about the person goes with it")
    }

    /** The card's numbers were given to the model, so the guard must not call "your 45-day streak" invented; any other number still is. */
    @Test fun aStreakTheCardGaveIsNotInventedButAnotherNumberIs() = runTest {
        val card = ProfileCard(streakDays = 45, monthsUsing = 7)
        assertEquals(Explained.Text("Your 45 day streak is going well."), explain("Your 45 day streak is going well.", profile = card).first)
        assertEquals(Explained.Text("You have used Penny for 7 months."), explain("You have used Penny for 7 months.", profile = card).first)
        assertEquals(Explained.NotShown("number_guard"), explain("Your 46 day streak is going well.", profile = card).first)
    }

    @Test fun anInventedNumberIsNeverShown() = runTest {
        val trace = Recorder()
        val (out, _) = explain("Food was ₹6,000 this month.", trace)
        assertEquals(Explained.NotShown("number_guard"), out)
        assertTrue(trace.ends.last().startsWith("failed") && "6,000" in trace.ends.last())
    }

    @Test fun aPlaceholderThisRequestNeverSentIsNeverShown() = runTest {
        assertEquals(Explained.NotShown("placeholder"), explain("You saved {RESULT_7}.").first)
    }

    @Test fun aRecommendationIsRemovedAndPennySaysItDoesNotRecommend() = runTest {
        val (out, _) = explain("You saved 22% of income. You should invest in an index fund.")
        assertEquals(Explained.Text("You saved 22% of income. ${texts.template(Language.EN, TemplateKind.NO_ADVICE)}"), out)
    }

    /** Review fix: only a few phrasings were caught ("consider buying gold" got through). Sentences that tell the person to act on a product go. */
    @Test fun recommendationsInManyPhrasingsAndLanguagesAreRemoved() {
        val advice = listOf(
            "Consider buying gold with the money you saved.",
            "You should put more into your SIP every month.",
            "It is a good time to invest in a mutual fund.",
            "Switch to a fixed deposit for better returns.",
            "I recommend an index fund for this.",
            "It would be better to buy shares of a bank.",
            "Aapko gold kharidna chahiye.",
            "Mutual fund mein invest karo.",
            "आपको सोना खरीदना चाहिए।",
            "एफडी में निवेश करें।",
            "Go for insurance with the leftover amount.",
        )
        for (line in advice) {
            val (kept, removed) = CloudExplainer.withoutAdvice(listOf("Food is up.", line))
            assertEquals(listOf("Food is up."), kept, line)
            assertTrue(removed, line)
        }
    }

    /** The other side: describing the person's own numbers is what Penny is for, and must not be cut. */
    @Test fun plainDescriptionsOfTheUsersOwnNumbersAreKept() {
        val fine = listOf(
            "You saved 22% of your income this month.",
            "You bought gold for 5,000 rupees on 3 Jul.",
            "Food is 12% over its limit, mostly from two big entries.",
            "Your biggest entry was rent, 5,000 rupees.",
            "Is mahine aapne khane pe zyada kharch kiya.",
            "इस महीने खाने पर ज़्यादा खर्च हुआ।",
        )
        for (line in fine) assertEquals(listOf(line) to false, CloudExplainer.withoutAdvice(listOf(line)), line)
    }

    @Test fun aLongAnswerIsCutAtTheFourthSentence() = runTest {
        val (out, _) = explain("One. Two. Three. Four. Five.")
        assertEquals(Explained.Text("One. Two. Three. Four."), out)
    }

    @Test fun whenTheCloudIsUnavailableNothingIsShownAndTheStopIsKept() = runTest {
        val (out, _) = explain("", http = Scripted(kit.err(503, "ServiceBusy")))
        assertEquals(Explained.NotShown("cloud", Stop.Busy), out)
    }

    @Test fun anythingTheCanaryCheckFindsIsNotSent() = runTest {
        val leaky = call().let { it.copy(results = it.results + ResultField("s3.note", FieldValue.Text("HDFC"), Sensitivity.PUBLIC)) }
        val http = Scripted()
        val out = CloudExplainer(kit.converse(http), AppVersion("1"), texts).explain(leaky, Recorder())
        assertIs<Explained.NotShown>(out)
        assertTrue(http.bodies.isEmpty())
    }

    // ------------------------------------------------------------------ P13 part H: what the cloud step's detail shows
    @Test fun theTraceGetsTheMaskedReplyTheSwapAndTheGuard() = runTest {
        val trace = Recorder()
        explain("You saved {RESULT_1}, which is 22% of income.", trace)
        assertEquals(
            "You saved {RESULT_1}, which is 22% of income.",
            trace.events.filterIsInstance<HarnessEvent.CloudReply>().single().text,
            "as it came, before the swap",
        )
        assertEquals(listOf(DataRow("RESULT_1", "₹11,000")), trace.events.filterIsInstance<HarnessEvent.Swapped>().single().rows)
        assertEquals(HarnessEvent.Guarded(1, emptyList()), trace.events.filterIsInstance<HarnessEvent.Guarded>().single())
    }

    @Test fun aBlockedAnswerStillReportsWhatTheGuardFoundAndSwapsNothing() = runTest {
        val trace = Recorder()
        explain("You spent 9,999 on food.", trace)
        val guard = trace.events.filterIsInstance<HarnessEvent.Guarded>().single()
        assertEquals(listOf("9,999"), guard.invented)
        assertTrue(trace.events.none { it is HarnessEvent.Swapped })
    }

    @Test fun aCutConnectionShowsAsAFailedStepAndARetryOfTheSameRequest() = runTest {
        val trace = Recorder()
        val http = Scripted(java.io.IOException("cut"), kit.answer("Food was ₹5,300."))
        val (out, _) = explain("", trace, http)
        assertIs<Explained.Text>(out)
        assertEquals(listOf(StepName.PRIVACY, StepName.ANSWER, StepName.ANSWER, StepName.GUARD), trace.steps.map { it.first })
        assertEquals("failed no_answer", trace.ends[1])
        assertTrue(trace.events.contains(HarnessEvent.Retrying))
        assertTrue(http.bodies.all { """"requestId":"req-q"""" in it }, "the same request id, so it counts once")
    }
}
