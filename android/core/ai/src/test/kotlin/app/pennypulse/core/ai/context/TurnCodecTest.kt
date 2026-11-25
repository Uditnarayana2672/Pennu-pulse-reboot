package app.pennypulse.core.ai.context

import app.pennypulse.domain.result.PennyResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class TurnCodecTest {
    @Test fun decodesEachOfTheSixTurnActions() {
        val tools = decode("tools", """[{"id":"query_ledger","args":{"amount_min":"{S.safe_today}"}}]""")
        assertEquals("query_ledger", assertIs<TurnAction.Tools>(tools.action).calls.single().id)
        val ask =
            decode(
                "ask",
                """{"kind":"goal","text":"Which goal?","options":[{"label":"Travel","value":"travel"}],"why_user_only":"Not in records","looked_at":["r1"]}""",
            )
        assertEquals(listOf("r1"), assertIs<TurnAction.Ask>(ask.action).lookedAt)
        val propose = decode("propose", """{"action":"set_budget","args":{"amount":"{r2.total}"},"why":"Based on spending"}""")
        assertIs<TurnAction.Propose>(propose.action)
        assertIs<TurnAction.Expand>(decode("expand", """{"toolset":"ACCOUNTS","why":"Need balances"}""").action)
        val answer = decode("answer", """{"text":"Used {r2.total}","covers":["g1"],"visual":{"kind":"TABLE"},"followups":["budget_health"]}""")
        assertEquals(listOf("g1"), assertIs<TurnAction.Answer>(answer.action).covers)
        assertEquals("wrong_playbook", assertIs<TurnAction.Stop>(decode("stop", """{"reason":"wrong_playbook"}""").action).reason)
        assertEquals("Visible note", answer.note)
    }

    @Test fun decodesAddSkipAndReplaceWithoutRunningThem() {
        val result = TurnCodec.decode(
            """{"action":"stop","note":"Revising","stop":{"reason":"done"},"plan_update":{
            "add":[{"tool":"query_ledger","args":{"date":"today"},"why":"details"}],
            "skip":[{"id":"r1","why":"redundant"}],
            "replace":[{"id":"r2","tool":"get_entry","why":"inspect"}],"reason":"Changed goal"}}""",
        )
        val plan = checkNotNull(assertIs<PennyResult.Ok<ModelTurn>>(result).value.planUpdate)
        assertEquals("query_ledger", plan.add.single().tool)
        assertEquals("r1", plan.skip.single().id)
        assertEquals("r2", plan.replace.single().id)
        assertEquals("get_entry", plan.replace.single().step.tool)
    }

    @Test fun rejectsMissingAmbiguousOrMalformedTurnShapesAndThinking() {
        val invalid = listOf(
            "[", "[]", "null", """{"action":"stop","stop":{"reason":"done"}}""",
            """{"action":"stop","note":"","stop":{"reason":"done"},"answer":{"text":"other"}}""",
            """{"action":"stop","note":"","stop":{"reason":"done"},"thinking":"private"}""",
            """{"action":"stop","note":"","stop":{"reason":false}}""",
            """{"action":"answer","note":"","answer":{"text":"missing coverage"}}""",
            """{"action":"ask","note":"","ask":{"kind":"goal","text":"Where?","options":[],"why_user_only":"private"}}""",
            """{"action":"tools","note":"","tools":[]}""",
        )
        invalid.forEach { assertIs<PennyResult.Err>(TurnCodec.decode(it), it) }
    }

    @Test fun aProposalCarriesOneRowInArgsOrSeveralInRowsButNeverBoth() {
        val several =
            decode(
                "propose",
                """{"action":"set_budget","rows":[{"category":"a","amount":"{r1.row1.limit}"},{"category":"b","amount":"{r1.row2.limit}"}],"why":"Plan"}""",
            )
        val propose = assertIs<TurnAction.Propose>(several.action)
        assertEquals(listOf("a", "b"), propose.rows.map { (it.getValue("category") as kotlinx.serialization.json.JsonPrimitive).content })
        val one = assertIs<TurnAction.Propose>(decode("propose", """{"action":"set_budget","args":{"category":"a"},"why":"One"}""").action)
        assertEquals(1, one.rows.size)
        val invalid = listOf(
            """{"action":"propose","note":"","propose":{"action":"set_budget","args":{},"rows":[{}],"why":"both"}}""",
            """{"action":"propose","note":"","propose":{"action":"set_budget","why":"neither"}}""",
            """{"action":"propose","note":"","propose":{"action":"set_budget","rows":[],"why":"none"}}""",
            """{"action":"propose","note":"","propose":{"action":"set_budget","rows":[${(1..21).joinToString { "{}" }}],"why":"too many"}}""",
        )
        invalid.forEach { assertIs<PennyResult.Err>(TurnCodec.decode(it), it) }
    }

    private fun decode(action: String, payload: String) =
        assertIs<PennyResult.Ok<ModelTurn>>(TurnCodec.decode("""{"action":"$action","note":"Visible note","$action":$payload}""")).value
}
