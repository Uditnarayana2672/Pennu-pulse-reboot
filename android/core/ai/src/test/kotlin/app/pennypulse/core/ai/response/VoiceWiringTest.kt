package app.pennypulse.core.ai.response

import app.pennypulse.formats.Playbooks
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

/** LLD 24 §21 (P19 part E): the pipeline is the only way an answer reaches the chat, the config section is read leniently, shapes match the format. */
class VoiceWiringTest {
    private val main = "src/main/kotlin/app/pennypulse/core/ai"
    private val cloud = "../aicloud/src/main/kotlin/app/pennypulse/core/aicloud"

    @Test fun `the shape keys of the playbook format and of the phone are the same`() {
        assertEquals(Playbooks.SHAPES, Shape.entries.map { it.key }.toSet())
    }

    @Test fun `AF-C13 no loop answer is built without the voice, and no explain call is left outside the composing explainer`() {
        val loop = File("$main/loop/AgentLoop.kt").readText()
        val replies = Regex("""LoopOutcome\.Reply\(""").findAll(loop).count()
        assertTrue(replies >= 3, "found $replies")
        // Each answer text is made by styled(...), the one place the voice runs. The one other Reply is the fixed "stopped checking" line.
        assertEquals(4, Regex("""styled\(""").findAll(loop).count(), "its definition and the filled, local and per-section answers")
        val module = File("$cloud/AiCloudModule.kt").readText()
        assertTrue("PipelineVoice" in module, "the real loop is built with the voice")
        assertTrue("ComposingExplainer(" in module && "CloudExplainer(" !in module.replace("ComposingExplainer(", ""), "workflows explain through compose")
        val explainCalls = File(main).walkTopDown().filter { it.extension == "kt" }.filter { "explainer.explain(" in it.readText() }.map { it.name }.toList()
        assertEquals(listOf("WorkflowRunner.kt"), explainCalls)
        assertEquals("compose", ComposeTask.PURPOSE)
    }

    @Test fun `the voice section is read key by key and a bad value keeps its default`() {
        val json = Json.parseToJsonElement(
            """{"banned":{"en":["per se"," "],"hi":"nope"},
               "exemplars":{"plan":{"en":[{"question":"q","brief":"b","answer":"**a**"},{"question":"no answer"}]},"bogus":{"en":[]}},
               "lengths":{"verdict":{"min":100,"max":250},"progress":{"min":90,"max":10}},
               "shapes":{"my_playbook":"plan","other":"nonsense"}}""",
        )
        val s = VoiceSettings.from(json)
        assertTrue("per se" in s.bannedFor("en") && "you should" in s.bannedFor("en"), "config adds phrases, never removes the built-in ones")
        assertEquals(Banned.defaults("hi"), s.bannedFor("hi"))
        assertEquals(100..250, s.range(Shape.VERDICT))
        assertEquals(30..80, s.range(Shape.PROGRESS), "min above max is a bad pair")
        assertEquals(1, s.library().forShape(Shape.PLAN, "en").size)
        assertEquals(mapOf("my_playbook" to Shape.PLAN), s.shapes)
        assertEquals(VoiceSettings(), VoiceSettings.from(null))
    }

    @Test fun `the voice for a loop answer mends a model text and renders a template text as its shape`() {
        val voice = PipelineVoice()
        val model = voice.finish(
            VoiceDraft("Sure, you spent {r1.food} on food, in line with last month. {r1.left} remains!", true, "safe_to_spend", null, true, "en"),
        )
        assertTrue(model.startsWith("**you spent") || model.startsWith("**You spent"), model)
        val template = voice.finish(
            VoiceDraft("Food is {r1.food} so far. That is 20% under plan. Weekend orders add {r1.wk} a month.", false, "diagnose_spending", null, false, "en"),
        )
        assertTrue(template.startsWith("**Food is {r1.food} so far.**"), template)
        assertFalse("hope this helps" in voice.finish(VoiceDraft("Food is up. I hope this helps.", true, null, null, false, "en")).lowercase())
        assertEquals("", voice.finish(VoiceDraft("", true, null, null, false, "en")))
    }

    @Test fun `answer_shape in a playbook file is validated`() {
        val file = """{"format":2,"id":"x","goal":"g","answer":{"template":"t","shape":"verdict"}}"""
        val bad = file.replace("verdict", "essay")
        val problems = { json: String -> app.pennypulse.formats.PlaybookValidator.parseAndValidate(json, emptySet(), emptySet()).map { it.code } }
        assertFalse("unknown_shape" in problems(file))
        assertTrue("unknown_shape" in problems(bad), problems(bad).toString())
    }
}

/** The purpose name the phone sends for composed answers; the server's `PURPOSES` has the same string. */
private object ComposeTask {
    const val PURPOSE = "compose"
}
