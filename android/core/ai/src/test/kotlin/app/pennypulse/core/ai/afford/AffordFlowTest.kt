package app.pennypulse.core.ai.afford

import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.playbook.PlaybookOutcome
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.review.Proposal
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * LLD 24 §7.8 through the real playbook runner with a fake model: the question stops at the dialogue's ask, the reply goes back into the same
 * run, and the answer is the phone's own (no model call). "Can I buy a bike on EMI?" is asked once and ends in the EMI envelope.
 */
class AffordFlowTest : AffordFixture() {
    @Test fun `7_8 the bike question stops at the offer ask, the reply resumes the same run, and the phone answers with the envelope`() = runTest {
        val first = play.run(phoneOnly, request(), trace)
        val asked = assertIs<PlaybookOutcome.AffordAsk>(first)
        assertEquals("afford_choice", asked.ask.kind)
        assertTrue(events.none { it is HarnessEvent.Replied }, "nothing is answered while the ask is open")
        val resolved = assertIs<Resolved.Next>(dialogue.resolve(asked.case, asked.plan, "no", today, Language.EN))
        val second = play.run(phoneOnly, request(resolved.case), trace)
        assertEquals(PlaybookOutcome.Done, second)
        val reply = events.filterIsInstance<HarnessEvent.Replied>().single().text
        assertTrue("a month" in reply, reply)
        assertEquals(0, modelCalls, "no model call: the answer is the phone's own")
    }

    @Test fun `a case with writes offers Save cards as review rows and a balance chip, and writes nothing itself`() = runTest {
        val case = app.pennypulse.domain.affordability.AffordCase(
            app.pennypulse.domain.affordability.AffordRequest(amount = 9_000_000L),
            session = app.pennypulse.domain.affordability.DialogueSession(asksUsed = 3),
            writes = listOf(
                app.pennypulse.domain.affordability.FactWrite.Income(6_500_000L),
                app.pennypulse.domain.affordability.FactWrite.SalaryDay(15),
                app.pennypulse.domain.affordability.FactWrite.Balance(8_240_000L),
            ),
        )
        assertEquals(PlaybookOutcome.Done, play.run(phoneOnly, request(case), trace))
        val settings = proposed.filterIsInstance<Proposal.SettingChange>()
        assertEquals(listOf("monthly_income" to "6500000", "salary_date" to "15"), settings.map { it.key to it.value })
        val chips = events.filterIsInstance<HarnessEvent.Replied>().single().chips
        assertTrue(chips.any { it.label == "Update my balances" }, chips.toString())
    }
}
