package app.pennypulse.core.ai.response

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** LLD 24 §21.5 mood, §21.6 session thread, §21.7 shapes, §21.8 lint rules, §21.10 exemplars. */
class VoiceRulesTest {
    @Test fun `mood near_broke puts a heads-up in front of a verdict, distress replaces the shape`() {
        val broke = MoodSignals.of(MoodInput(lowestHeadroom = -100L))
        assertEquals(listOf(Mood.NEAR_BROKE), broke)
        val verdict = ShapeSelector.select("afford_purchase", moods = broke)
        assertEquals(Shape.VERDICT, verdict.shape)
        assertTrue(verdict.headsUpPrefix)
        val distress = ShapeSelector.select("afford_purchase", moods = MoodSignals.of(MoodInput(distressWords = true, lowestHeadroom = -1L)))
        assertEquals(Shape.TOUGH_MOMENT, distress.shape)
        assertFalse(distress.headsUpPrefix)
    }

    @Test fun `a quick read is never given a heads-up, and doing_well needs under pace with fewer than 15 days left`() {
        assertFalse(ShapeSelector.select("safe_to_spend", simpleRead = true, moods = listOf(Mood.NEAR_BROKE)).headsUpPrefix)
        assertEquals(listOf(Mood.DOING_WELL), MoodSignals.of(MoodInput(overPacePercent = -12, daysLeft = 9)))
        assertTrue(MoodSignals.of(MoodInput(overPacePercent = -12, daysLeft = 20)).isEmpty())
        assertEquals(listOf(Mood.OVER_BUDGET), MoodSignals.of(MoodInput(overPacePercent = 11)))
    }

    @Test fun `the playbook to shape table of section 21_7`() {
        val expected = mapOf(
            "safe_to_spend" to Shape.QUICK_FACT, "diagnose_spending" to Shape.DIAGNOSIS, "overspend_why" to Shape.DIAGNOSIS,
            "budget_tight" to Shape.DIAGNOSIS, "plan_budget" to Shape.PLAN, "compare_months" to Shape.COMPARISON,
            "afford_purchase" to Shape.VERDICT, "can_i_spend" to Shape.VERDICT, "streak" to Shape.PROGRESS, "forecast_warning" to Shape.HEADS_UP,
        )
        expected.forEach { (id, shape) -> assertEquals(shape, ShapeSelector.select(id).shape, id) }
        assertEquals(Shape.PLAN, ShapeSelector.select("afford_purchase", declared = "plan").shape, "answer.shape wins")
    }

    @Test fun `several questions get one section each with a shape of its own`() {
        val sections = ShapeSelector.sections(
            listOf(ShapeSelector.Question("safe_to_spend", simpleRead = true), ShapeSelector.Question("diagnose_spending")),
        )
        assertEquals(listOf(Shape.QUICK_FACT, Shape.DIAGNOSIS), sections.map { it.shape })
    }

    @Test fun `the second question receives the first question's FOUND line, masked`() {
        val thread = SessionThread { it.replace("Asha", "{P1}") }
        val t1 = thread.asked("why am I broke by the 25th")
        thread.found(t1, "groceries over plan {r1.groc_over} (24%) after paying Asha")
        thread.asked("can I afford the phone")
        val links = thread.links()
        assertEquals(listOf("t1: groceries over plan {r1.groc_over} (24%) after paying {P1} (found earlier in this chat)"), links)
        assertTrue(thread.covers("groceries"))
        assertTrue("FOUND t1 groceries over plan" in thread.render())
        assertFalse("Asha" in thread.render())
    }

    @Test fun `sensitive statements are never kept`() {
        val thread = SessionThread()
        assertFalse(thread.said("I have cancer and need treatment"))
        assertTrue(thread.said("salary came late last month"))
        assertFalse("cancer" in thread.render())
        assertTrue("SAID salary came late last month" in thread.render())
    }

    @Test fun `the thread folds the oldest items away and stays within 400 tokens`() {
        val thread = SessionThread()
        repeat(60) {
            val t = thread.asked("question number $it about something fairly long to make the thread grow quickly")
            thread.found(t, "finding $it ${"detail ".repeat(12)}")
        }
        assertTrue(thread.tokenCount() <= SessionThread.MAX_TOKENS, "${thread.tokenCount()} tokens")
        assertTrue("question number 59" in thread.render())
        assertFalse("question number 0 " in thread.render())
        thread.clear()
        assertTrue(thread.isEmpty)
    }

    @Test fun `StyleLint finds each readability rule and fix repairs the formatting ones`() {
        val o = StyleLint.Options(Shape.QUICK_FACT)
        val bad = "Great question! ₹4500 spent on food!"
        val rules = StyleLint.lint(bad, o).map { it.rule }.toSet()
        assertTrue(StyleLint.Rule.BOLD_LEAD in rules && StyleLint.Rule.FILLER in rules && StyleLint.Rule.MONEY_FORMAT in rules, "$rules")
        assertTrue(StyleLint.Rule.BANNED in rules, "$rules")
        val tooMany = "**Lead.**\n\n- a\n- b\n- c\n- d"
        assertTrue(StyleLint.Rule.BULLETS in StyleLint.lint(tooMany, o).map { it.rule })
        val fixed = StyleLint.fix("Sure, {r1.spent} spent on food so far, in line with last month at this point. {r1.left} remains for the next 11 days.")
        assertTrue(fixed.startsWith("**{r1.spent} spent on food so far, in line with last month at this point.**"), fixed)
        assertTrue(StyleLint.lint(fixed, o).isEmpty(), "${StyleLint.lint(fixed, o)}")
    }

    @Test fun `headings only above 150 words, money in Indian grouping, an exclamation after a number is mended`() {
        val o = StyleLint.Options(Shape.VERDICT)
        assertTrue(StyleLint.Rule.HEADING in StyleLint.lint("**Lead sentence here.**\n\n## Why\n" + "word ".repeat(100), o).map { it.rule })
        assertTrue(StyleLint.lint("**Lead.** ₹4,50,000 and ₹45,000.", StyleLint.Options(Shape.QUICK_FACT)).none { it.rule == StyleLint.Rule.MONEY_FORMAT })
        assertTrue(StyleLint.Rule.MONEY_FORMAT in StyleLint.lint("**Lead.** ₹450,000 is a lot.", StyleLint.Options(Shape.QUICK_FACT)).map { it.rule })
        assertEquals("**Saved 5.** More.", StyleLint.fix("Saved 5! More.").replace("**Saved 5.**", "**Saved 5.**"))
    }

    @Test fun `exemplars ship in English for the six target shapes and the missing work list is exact`() {
        val library = ExemplarLibrary()
        listOf(Shape.QUICK_FACT, Shape.DIAGNOSIS, Shape.VERDICT, Shape.PROGRESS, Shape.HEADS_UP, Shape.TOUGH_MOMENT).forEach {
            assertTrue(library.forShape(it, "en").isNotEmpty(), it.name)
        }
        val missing = library.missing()
        assertTrue("voice.exemplars.plan.en" in missing && "voice.exemplars.comparison.en" in missing)
        assertEquals(8 * 2, missing.count { it.endsWith(".hinglish") || it.endsWith(".hi") })
        assertTrue(library.forShape(Shape.VERDICT, "hinglish").isEmpty(), "Hinglish exemplars are never invented")
        assertTrue(library.with(mapOf("voice.exemplars.plan.en" to listOf(ExemplarLibrary.Exemplar("q", "b", "a")))).forShape(Shape.PLAN, "en").size == 1)
    }
}
