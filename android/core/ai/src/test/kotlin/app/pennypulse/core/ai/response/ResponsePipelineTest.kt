package app.pennypulse.core.ai.response

import app.pennypulse.core.ai.privacy.GroundedNumbers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** LLD 24 §21 (P19 part E): every shape renders and composes inside StyleLint, the guards repair sentence by sentence, the verdict is held. */
class ResponsePipelineTest {
    private val grounded = GroundedNumbers.of(counts = listOf(1L, 3L, 22L, 80L))
    private val guards = listOf<SentenceGuard>(AdviceSentenceGuard, NumberSentenceGuard(grounded))

    private class Fake(private val replies: ArrayDeque<Composed>) : Composer {
        val requests = ArrayList<ComposeRequest>()

        override suspend fun compose(
            request: ComposeRequest,
            context: ComposeContext,
        ): Composed {
            requests += request
            return replies.removeFirstOrNull() ?: Composed.Unavailable("empty")
        }
    }

    private fun fake(vararg text: String) = Fake(ArrayDeque(text.map { Composed.Text(it, grounded) }))

    private fun options(brief: AnswerBrief) = StyleLint.Options(
        brief.shape,
        brief.language,
        Banned.defaults(brief.language),
        basisAllowed = brief.basis != null,
    )

    @Test fun `every shape template passes StyleLint on every golden brief`() {
        for (brief in GoldenBriefs.ALL) {
            val out = ResponsePipeline().offline(brief)
            val violations = StyleLint.lint(out.text, options(brief))
            assertTrue(violations.isEmpty(), "${brief.shape} ${brief.facts.first().id}: $violations\n${out.text}")
            assertEquals(FinalAnswer.Source.TEMPLATE, out.source)
        }
    }

    @Test fun `a composed answer in every shape that follows the rules is shown as written`() = runTest {
        for (shape in Shape.entries) {
            val brief = GoldenBriefs.of(shape, 0)
            val text = ShapeRenderer.render(brief).text
            val out = ResponsePipeline(fake(text)).answer(brief, "", ComposeContext("req-1"), guards)
            assertEquals(FinalAnswer.Source.COMPOSED, out.source, "$shape ${out.note}")
            assertEquals(text, out.text)
        }
    }

    @Test fun `an invented number is regenerated once, the rest of the answer is kept`() = runTest {
        val brief = GoldenBriefs.of(Shape.DIAGNOSIS, 1)
        val good = ShapeRenderer.render(brief).text
        val bad = good.replaceFirst("the highest category this month", "the highest category this month at 7,777 a week")
        val composer =
            fake(
                bad,
                "**groceries** is on track for {r1.total} against a {r1.plan} plan (+13% vs plan), the highest category this month and rising for three months.",
            )
        val out = ResponsePipeline(composer).answer(brief, "", ComposeContext("req-2"), guards)
        assertEquals(FinalAnswer.Source.REPAIRED, out.source, "${out.note} / ${out.text}")
        assertFalse("7,777" in out.text, out.text)
        assertTrue("Weekend orders" in out.text, out.text)
        assertEquals(2, composer.requests.size)
        assertEquals(1, composer.requests.last().repair?.size)
    }

    @Test fun `an invented number that cannot be repaired is dropped and the rest is kept`() = runTest {
        val brief = GoldenBriefs.of(Shape.DIAGNOSIS, 2)
        val good = ShapeRenderer.render(brief).text
        val bad = "$good Prices rose 8,123 percent last year."
        val out = ResponsePipeline(fake(bad, "Still 8,123 invented.")).answer(brief, "", ComposeContext("req-3"), guards)
        assertEquals(FinalAnswer.Source.REPAIRED, out.source)
        assertFalse("8,123" in out.text, out.text)
        assertTrue(out.text.startsWith("**"), out.text)
    }

    @Test fun `advice on a product is dropped without a rewrite`() = runTest {
        val brief = GoldenBriefs.of(Shape.DIAGNOSIS, 3)
        val bad = ShapeRenderer.render(brief).text + " You should invest in a mutual fund instead."
        val composer = fake(bad)
        val out = ResponsePipeline(composer).answer(brief, "", ComposeContext("req-4"), guards)
        assertFalse("mutual fund" in out.text, out.text)
        assertEquals(1, composer.requests.size)
    }

    @Test fun `a lead that says the opposite of the engine verdict gives the template`() = runTest {
        val brief = GoldenBriefs.of(Shape.VERDICT, 4)
        val wrong = "**Yes, you can buy it today.** " + ShapeRenderer.render(brief).text.substringAfter("\n\n")
        val out = ResponsePipeline(fake(wrong)).answer(brief, "", ComposeContext("req-5"), guards)
        assertEquals(FinalAnswer.Source.TEMPLATE, out.source)
        assertEquals("verdict", out.note)
        assertTrue(out.text.startsWith("**Not in full today"), out.text)
    }

    @Test fun `more than 30 percent of sentences dropped gives the template`() = runTest {
        val brief = GoldenBriefs.of(Shape.PROGRESS, 5)
        val bad = "**Good month, 9,999 saved.** Spent 8,888 less. Saved 7,777 more. It is fine."
        val out = ResponsePipeline(fake(bad, "x 1,111", "y 2,222", "z 3,333")).answer(brief, "", ComposeContext("req-6"), guards)
        assertEquals(FinalAnswer.Source.TEMPLATE, out.source)
        assertEquals("dropped", out.note)
    }

    @Test fun `no cloud, locked or out of allowance gives the template and never throws`() = runTest {
        val brief = GoldenBriefs.of(Shape.HEADS_UP, 0)
        val out = ResponsePipeline().answer(brief, "", ComposeContext("req-7"), guards)
        assertEquals(FinalAnswer.Source.TEMPLATE, out.source)
        assertEquals("no_cloud", out.note)
    }

    @Test fun `filler and a missing bold lead are mended, banned phrases get one rewrite`() = runTest {
        val brief = GoldenBriefs.of(Shape.QUICK_FACT, 0)
        val body = ShapeRenderer.render(brief).text
        val plain = "Sure, " + body.replace("**", "").replaceFirst("{r1.total}", "{r1.total}")
        val fixed = ResponsePipeline(fake(plain)).answer(brief, "", ComposeContext("req-8"), guards)
        assertTrue(fixed.text.startsWith("**"), fixed.text)
        assertFalse(fixed.text.lowercase().startsWith("**sure"), fixed.text)

        val banned = body + " I hope this helps."
        val rewrite = fake(banned, body)
        val out = ResponsePipeline(rewrite).answer(brief, "", ComposeContext("req-9"), guards)
        assertFalse("hope this helps" in out.text.lowercase(), out.text)
        assertEquals(2, rewrite.requests.size)
        assertTrue(rewrite.requests.last().rewrite!!.any { it.rule == StyleLint.Rule.BANNED })
    }

    @Test fun `the compose request carries the exemplars of the shape and the thread, never a number of the user's`() = runTest {
        val brief = GoldenBriefs.of(Shape.VERDICT, 0)
        val composer = fake(ShapeRenderer.render(brief).text)
        ResponsePipeline(composer).answer(brief, "ASKED t1 can I afford a phone", ComposeContext("req-10"), guards)
        val request = composer.requests.single()
        assertEquals(1, request.exemplars.size)
        assertEquals("ASKED t1 can I afford a phone", request.thread)
        val json = request.brief.toJson().toString()
        assertTrue("{r1.balance}" in json)
        assertFalse(Regex("""\d{4,}""").containsMatchIn(json.replace(Regex("""\d{4}-\d{2}-\d{2}"""), "")), json)
    }

    @Test fun `the brief round trips through its frozen JSON`() {
        for (brief in GoldenBriefs.ALL.filterIndexed { n, _ -> n % 10 == 0 }) {
            val back = AnswerBrief.fromJson(brief.toJson())
            assertEquals(brief.copy(basis = brief.basis), back)
        }
        // The frozen format: a full brief has exactly the documented top-level keys, and a v2 brief is not read as v1.
        val full = GoldenBriefs.of(Shape.VERDICT, 0).copy(visual = BriefVisual("LINE", "forecast", "projection"), headsUpPrefix = true)
        assertEquals(AnswerBrief.KEYS.toSet(), full.toJson().keys)
        assertEquals(null, AnswerBrief.fromJson(kotlinx.serialization.json.JsonObject(full.toJson() + ("v" to kotlinx.serialization.json.JsonPrimitive(2)))))
    }
}
