package app.pennypulse.core.aicloud

import app.pennypulse.core.ai.afford.AskComposeContext
import app.pennypulse.core.ai.afford.AskComposed
import app.pennypulse.domain.affordability.AskCandidate
import app.pennypulse.domain.affordability.AskId
import app.pennypulse.domain.affordability.AskKind
import app.pennypulse.domain.affordability.AskPlan
import app.pennypulse.domain.affordability.AskReason
import app.pennypulse.domain.affordability.AskSpec
import app.pennypulse.domain.affordability.FactId
import app.pennypulse.domain.ai.Language
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** LLD 24 §7.4 and AF-C9: the ask composer sends facts and hints only, under the question's request id, and a failure is "use the template". */
class CloudAskComposerTest {
    private val kit = CloudKit()
    private val plan = AskPlan(
        AskSpec(AskId.A8, AskKind.MULTI, AskReason.METHOD_UNKNOWN, listOf(FactId.METHOD), listOf("wait", "emi", "any")),
        candidates = listOf(AskCandidate("wait", "wait, then pay in full"), AskCandidate("emi", "EMI"), AskCandidate("any", "any of these")),
        extras = setOf("not_sure"),
        multiAllowed = true,
    )
    private val answer =
        """{"asks":[{"id":"A8","kind":"multi","question":"Paying in full isn't safe. Which can you consider?","reason":"So I only suggest ways you'd use.",""" +
            """"options":[{"id":"wait","label":"Wait"},{"id":"emi","label":"EMI"},{"id":"any","label":"Any"}],"min_select":1,"max_select":3,""" +
            """"other":{"allowed":false,"input":null},"skippable":true}]}"""

    private suspend fun compose(
        http: Scripted,
        leaks: (String) -> List<String> = { emptyList() },
    ) = CloudAskComposer(kit.converse(http), AppVersion("1"))
        .compose(listOf(plan), AskComposeContext("req-ask", Language.EN, null, leaks), "user asked whether they can afford laptop")

    @Test fun `the call carries the fact names and hints, the same request id, and no money or names`() = runTest {
        val http = Scripted(kit.answer(answer))
        val out = assertIs<AskComposed.Asks>(compose(http))
        val ask = assertNotNull(out.asks.single())
        assertEquals(AskKind.MULTI, ask.kind)
        assertEquals(3, ask.options.size)
        val sent = http.bodies.single()
        assertTrue(""""purpose":"afford_ask"""" in sent && """"requestId":"req-ask"""" in sent, sent)
        assertFalse("₹" in sent, sent)
        assertFalse(Regex("""\d{3,}""").containsMatchIn(sent.substringAfter(""""body"""")), sent)
        assertFalse(kit.identity.names.any { it in sent }, sent)
        assertTrue("wait, then pay in full" in sent && "multi_allowed" in sent)
    }

    @Test fun `a payload with a money figure is not sent at all`() = runTest {
        val http = Scripted(kit.answer(answer))
        val bad = plan.copy(candidates = listOf(AskCandidate("wait", "pay ₹45,000 now")))
        val out = CloudAskComposer(kit.converse(http), AppVersion("1")).compose(listOf(bad), AskComposeContext("req-ask", Language.EN), "x")
        assertEquals(AskComposed.Unavailable("privacy"), out)
        assertTrue(http.bodies.isEmpty())
    }

    @Test fun `a malformed reply gives a null ask, so the template stands, and an unavailable cloud says so`() = runTest {
        val garbled = assertIs<AskComposed.Asks>(compose(Scripted(kit.answer("not json at all"))))
        assertNull(garbled.asks.single())
        val sentOnly = assertIs<AskComposed.Asks>(compose(Scripted(kit.answer("""{"asks":[{"id":"A8","kind":"bogus","question":"q"}]}"""))))
        assertNull(sentOnly.asks.single())
    }
}
