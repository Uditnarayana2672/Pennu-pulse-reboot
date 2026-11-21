package app.pennypulse.formats

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Workflow file format v1 (docs/formats/README.md). The samples are frozen: old files must keep parsing. */
class WorkflowFormatTest {
    private val actions = setOf("savings_this_month", "get_budget_status", "budget_pace")

    private fun load(name: String) = checkNotNull(javaClass.classLoader.getResource("workflows/$name.json")).readText()

    @Test fun monthlySavingsParsesAndValidates() {
        val file = FormatJson.decodeFromString(WorkflowFile.serializer(), load("monthly_savings"))
        assertEquals("monthly_savings", file.id)
        assertEquals(VisualKind.STAT, file.visual?.kind)
        assertEquals(emptyList(), WorkflowValidator.validate(file, actions))
    }

    @Test fun budgetTightParsesAndValidates() {
        assertEquals(emptyList(), WorkflowValidator.parseAndValidate(load("budget_tight"), actions))
    }

    @Test fun brokenSampleReportsEveryProblemAndNeverThrows() {
        val problems = WorkflowValidator.parseAndValidate(load("broken"), actions)
        assertEquals(
            setOf(Problem("id", "empty"), Problem("version", "version_below_1"), Problem("steps[0].action", "unknown_action")),
            problems.toSet(),
        )
    }

    @Test fun noStepsIsAProblem() {
        val file = WorkflowFile(id = "x", version = 1)
        assertEquals(listOf(Problem("steps", "no_steps")), WorkflowValidator.validate(file, actions))
    }

    /** PP-D103 R7: the seven slot types, stored by name; a type this build does not know makes the workflow invalid here. */
    @Test fun slotTypesParseByStoredNameAndAnUnknownOneIsAProblem() {
        assertEquals(
            listOf("Period", "Category", "Account", "Amount", "Words", "Count", "Direction"),
            SlotType.entries.map { it.stored },
        )
        SlotType.entries.forEach { assertEquals(it, Slot("s", it.stored).slotType) }
        val file = WorkflowFile(
            id = "x",
            version = 1,
            slots = listOf(Slot("period", "Period"), Slot("who", "Merchant")),
            steps = listOf(Step("budget_pace")),
        )
        assertEquals(listOf(Problem("slots[1].type", "unknown_slot_type")), WorkflowValidator.validate(file, actions))
    }

    @Test fun malformedJsonIsAProblemNotACrash() {
        assertTrue(WorkflowValidator.parseAndValidate("{not json", actions).isNotEmpty())
    }
}
