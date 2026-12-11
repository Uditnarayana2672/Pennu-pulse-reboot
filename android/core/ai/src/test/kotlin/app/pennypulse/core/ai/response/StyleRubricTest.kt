package app.pennypulse.core.ai.response

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * LLD 24 §21.13 style rubric on recorded briefs: ten golden English answers per shape (80), each scored 1 to 5 on the seven criteria.
 * The scorer here is deterministic code, so the bar can be checked on every build; the offline reviewer-model run reads the same recorded
 * briefs and answers (tests/style/rubric-en.json) when a model is attached. Bar: average at least 4.0, no item below 3.
 */
class StyleRubricTest {
    private val criteria = listOf("answers_first", "specific", "personal", "meaningful_numbers", "readable", "right_length", "voice")
    private val context =
        listOf("vs", "plan", "usual", "last", "of", "%", "days", "before", "until", "above", "below", "under", "over", "from", "against", "since", "about")
    private val number = Regex("""\{r\d+\.[a-z_]+}|\d+%|\d+""")

    private fun score(brief: AnswerBrief): Map<String, Int> {
        val text = ResponsePipeline().offline(brief).text
        val options = StyleLint.Options(brief.shape, brief.language, Banned.defaults(brief.language), basisAllowed = brief.basis != null)
        val rules = StyleLint.lint(text, options).map { it.rule }
        val sentences = StyleLint.sentences(text)
        val lead = Regex("""^\*\*(.+?)\*\*""").find(text)?.groupValues?.get(1).orEmpty()
        val withNumbers = sentences.filter { number.containsMatchIn(it) }
        val explained = withNumbers.count { s -> context.any { s.lowercase().contains(it) } }
        val lower = text.lowercase()
        return mapOf(
            "answers_first" to if (text.startsWith("**") && lead.split(' ').size >= 5 && StyleLint.Rule.FILLER !in rules) 5 else 2,
            "specific" to if (sentences.isNotEmpty() && withNumbers.size * 2 >= sentences.size) {
                5
            } else if (withNumbers.isNotEmpty()) {
                4
            } else {
                2
            },
            "personal" to if ("you" in lower || "your" in lower) 5 else 3,
            "meaningful_numbers" to if (withNumbers.isEmpty()) 5 else (1 + 4 * explained / withNumbers.size).coerceIn(1, 5),
            "readable" to (5 - rules.count { it != StyleLint.Rule.LENGTH && it != StyleLint.Rule.BANNED && it != StyleLint.Rule.EXCLAMATION }).coerceAtLeast(1),
            "right_length" to if (StyleLint.Rule.LENGTH in rules) 2 else 5,
            "voice" to if (StyleLint.Rule.BANNED in rules || StyleLint.Rule.EXCLAMATION in rules || '!' in text) 2 else 5,
        )
    }

    @Test fun `every shape scores at least 4_0 on average with no item below 3, on ten golden answers each`() {
        val perShape = Shape.entries.associateWith { shape -> (0 until 10).map { i -> score(GoldenBriefs.of(shape, i)) } }
        assertEquals(10, perShape.getValue(Shape.VERDICT).size)
        val report = StringBuilder("{\n  \"language\": \"en\",\n  \"scorer\": \"deterministic rubric; reviewer-model run pending\",\n  \"shapes\": {\n")
        perShape.entries.forEachIndexed { n, (shape, scores) ->
            val average = scores.flatMap { it.values }.average()
            val lowest = scores.flatMap { it.values }.min()
            val byCriterion = criteria.joinToString(", ") { c -> "\"$c\": ${"%.2f".format(java.util.Locale.ROOT, scores.map { it.getValue(c) }.average())}" }
            report.append(
                "    \"${shape.key}\": {\"answers\": ${scores.size}, \"average\": ${"%.2f".format(
                    java.util.Locale.ROOT,
                    average,
                )}, \"lowest\": $lowest, $byCriterion}",
            )
            report.append(if (n < perShape.size - 1) ",\n" else "\n")
            assertTrue(average >= 4.0, "${shape.key} average $average")
            if (lowest < 3) kotlin.test.fail("${shape.key} lowest $lowest in ${scores.first { s -> s.values.any { it < 3 } }}")
        }
        report.append("  }\n}\n")
        val out = File("../../../tests/style").apply { mkdirs() }
        File(out, "rubric-en.json").writeText(report.toString())
    }
}
