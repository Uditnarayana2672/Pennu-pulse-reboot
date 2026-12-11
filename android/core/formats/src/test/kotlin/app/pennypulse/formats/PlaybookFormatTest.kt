package app.pennypulse.formats

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Playbook file, workflow format v2 (docs/formats/playbook-v2.md). The two samples are frozen: old files must keep parsing. */
class PlaybookFormatTest {
    private val reads = setOf(
        "budget_pace", "query_ledger", "compare_months", "category_trend", "safe_to_spend", "budget_basis", "get_budget_status",
        "recurring_detector", "suggest_limits",
    )
    private val writes = setOf("set_budget", "copy_budgets_from_last_month")

    private fun load(name: String) = checkNotNull(javaClass.classLoader.getResource("playbooks/$name.json")).readText()

    @Test fun theFrozenSamplesParseAndValidate() {
        listOf("overspend_why", "plan_budget").forEach { name ->
            assertEquals(emptyList(), PlaybookValidator.parseAndValidate(load(name), reads, writes), name)
        }
        val plan = FormatJson.decodeFromString(PlaybookFile.serializer(), load("plan_budget"))
        assertEquals(2, plan.format)
        assertEquals(listOf("set_budget", "copy_budgets_from_last_month"), plan.agent.mayPropose)
        assertEquals(listOf("r1", "r2", "r3"), plan.open.map { it.id })
    }

    @Test fun aBrokenFileReportsEveryProblemAndNeverThrows() {
        val problems = PlaybookValidator.parseAndValidate(load("broken"), reads, writes).map { it.code }.toSet()
        assertEquals(
            setOf(
                "not_format_2", "empty", "step_ids_must_be_r1_to_rN", "unknown_read", "unknown_slot", "unknown_mode", "unknown_write",
                "propose_needs_investigate", "template_required",
            ),
            problems,
        )
        assertEquals(listOf(Problem("$", "malformed")), PlaybookValidator.parseAndValidate("{not json", reads, writes))
    }

    @Test fun aPlaybookThatMayProposeMustBeAnInvestigation() {
        val file = FormatJson.decodeFromString(PlaybookFile.serializer(), load("plan_budget"))
        val explain = file.copy(agent = file.agent.copy(mode = Playbooks.MODE_EXPLAIN))
        assertTrue(Problem("agent.mode", "propose_needs_investigate") in PlaybookValidator.validate(explain, reads, writes))
    }

    @Test fun aV1FileReadsAsAV2PlaybookAndKeepsItsMeaning() {
        val v1 = FormatJson.decodeFromString(
            WorkflowFile.serializer(),
            checkNotNull(javaClass.classLoader.getResource("workflows/budget_tight.json")).readText(),
        )
        val v2 = Playbooks.fromV1(v1)
        assertEquals(Playbooks.FORMAT, v2.format)
        assertEquals(v1.id, v2.id)
        assertEquals(v1.steps.map { it.action }, v2.open.map { it.action })
        assertEquals(v1.steps.indices.map { "r${it + 1}" }, v2.open.map { it.id })
        assertEquals(v1.explain.template, v2.answer.template)
        assertEquals(if (v1.explain.instruction != null) Playbooks.MODE_EXPLAIN else Playbooks.MODE_NONE, v2.agent.mode)
        assertEquals(emptyList(), v2.agent.extraTools)
        assertEquals(emptyList(), v2.agent.mayPropose)
        assertTrue(!v2.agent.mayRevisePlan && !v2.agent.mayAsk)
    }

    @Test fun aPhoneThatPredatesV2ReadsAV2FileAsAV1FileWithNoStepsAndSkipsIt() {
        // Why playbooks ship in their own config section: even if one landed in `workflows`, it would not run as a v1 workflow.
        val asV1 = FormatJson.decodeFromString(WorkflowFile.serializer(), load("overspend_why"))
        assertEquals(emptyList(), asV1.steps)
        assertTrue(WorkflowValidator.validate(asV1, reads).any { it.code == "no_steps" })
    }

    @Test fun everyPlaybookInTheTestSourceValidatesAndKeepsItsV1Twin() {
        val bytes = File("../../../config/source/test.json").readBytes()
        val payload = (ConfigPayloadParser.parse(bytes) as app.pennypulse.domain.result.PennyResult.Ok).value
        val playbooks = checkNotNull(payload.playbooks as? kotlinx.serialization.json.JsonArray).map {
            FormatJson.decodeFromJsonElement(PlaybookFile.serializer(), it)
        }
        val v1 = (payload.workflows as kotlinx.serialization.json.JsonArray).map { FormatJson.decodeFromJsonElement(WorkflowFile.serializer(), it) }
        val allReads = File("../../../docs/formats/action-names.txt").readLines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        assertEquals(
            listOf(
                "overspend_why",
                "budget_health",
                "month_summary",
                "can_i_spend",
                "compare_last_month",
                "plan_budget",
                "diagnose_spending",
                "afford_purchase",
            ),
            playbooks.map {
                it.id
            },
        )
        playbooks.forEach { assertEquals(emptyList(), PlaybookValidator.validate(it, allReads, writes), it.id) }
        // The other 21 workflows stay v1, and each converted one keeps its v1 file so a phone from before v2 still answers it.
        assertEquals(26, v1.size)
        // diagnose_spending (P17 part F) and afford_purchase (P19 part D) are new: they replace the paths of v1 files, which stay for older phones (SB14).
        playbooks.filter {
            it.id !in NEW_PLAYBOOKS
        }.forEach { p -> assertTrue(v1.any { it.id == p.id }, "${p.id} must keep its v1 file") }
        assertNull(v1.firstOrNull { it.id in NEW_PLAYBOOKS })
        listOf("overspend_why", "budget_tight", "where_money_went").forEach { id -> assertTrue(v1.any { it.id == id }, "$id v1 stays") }
    }

    private companion object {
        val NEW_PLAYBOOKS = setOf("plan_budget", "diagnose_spending", "afford_purchase")
    }
}
