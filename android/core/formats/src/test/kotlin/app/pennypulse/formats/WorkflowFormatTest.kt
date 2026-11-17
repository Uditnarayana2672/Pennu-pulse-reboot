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

    @Test fun malformedJsonIsAProblemNotACrash() {
        assertTrue(WorkflowValidator.parseAndValidate("{not json", actions).isNotEmpty())
    }
}
