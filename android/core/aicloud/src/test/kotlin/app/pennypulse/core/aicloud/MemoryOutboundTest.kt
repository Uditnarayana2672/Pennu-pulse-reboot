package app.pennypulse.core.aicloud

import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.LearnedHint
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.money.Money
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.Test

/** P16b part I: what memory changes about what leaves the phone. All names and figures are made up. */
class MemoryOutboundTest {
    private val kit = CloudKit()

    private val loggingOn = object : CloudConsent {
        override val noticeSeen = MutableStateFlow(true)
        override val questionLog = MutableStateFlow(true)

        override suspend fun accept(questionLog: Boolean) = Unit

        override suspend fun setQuestionLog(on: Boolean) = Unit
    }

    /** HL28, S10b-C7: the understanding call masks remembered people and goal amounts, in the question and in its words. */
    @Test fun theRouteCallMasksRememberedPeopleAndGoalAmounts() {
        val input = Preparer.prepare(
            PrepareRequest(
                "paid Zeenat 400 and my friend Kabeer 90000 for kirana",
                Language.EN,
                LocalDate.parse("2026-11-24"),
                listOf(CategoryOption("groceries", "Groceries", false)),
            ),
        )
        val identity = kit.identity.copy(people = listOf("Zeenat"), privateAmounts = listOf(Money(9_000_000)))
        val call = kit.call().copy(identity = identity, meanings = listOf(LearnedHint("kirana", "groceries")))
        val built = RouteRequest.build(input, call, "0.3.0")
        for (secret in listOf("Zeenat", "Kabeer", "90000")) assertFalse(secret in built.payload, "$secret: ${built.payload}")
        assertTrue("{PERSON_1}" in built.payload)
        assertTrue(""""word":"kirana","target":"groceries"""" in built.payload, "what the user said a word means reaches understanding")
        assertEquals(emptyList(), built.leaks)
    }

    /** S10b-C9, AL-35: a transcript never goes to the question log, and an end-of-chat call is not a use, even with none left. */
    @Test fun al35_theReflectCallNeverAsksToBeLoggedAndRunsWithNoUsesLeft() = runTest {
        val http = Scripted(kit.answer("{}"))
        val gate = FeatureGate { GateDecision.LimitReached(10, 10, LocalDate.parse("2026-12-01")) }
        val converse = kit.converse(http, consent = loggingOn, gate = gate)
        assertIs<ConverseResult.Answered>(converse.call("req-1", REFLECT_PURPOSE, JsonObject(emptyMap()), JsonObject(emptyMap())))
        assertTrue(""""qlog":false""" in http.bodies.single(), http.bodies.single())
        assertFalse(converse.alreadyCounted("req-1"))
    }
}
