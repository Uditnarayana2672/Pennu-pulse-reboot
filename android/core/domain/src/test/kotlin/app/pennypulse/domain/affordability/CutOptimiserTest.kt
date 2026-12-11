package app.pennypulse.domain.affordability

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** LLD 24 N27 and AF-E47: the smallest set of at most three changes, flexible categories only, never below what is spent. */
class CutOptimiserTest {
    private val rules = AffordRules()
    private val optimiser = CutOptimiser(rules)
    private val engine = AffordEngine()
    private val christmas = LocalDate.of(2026, 12, 25)
    private val state = stateOf(factsWithWants())

    private fun request(amount: Long) = AffordRequest(amount = amount, deadline = christmas)

    @Test fun `N27 a small gap is closed by the flexibility 5 category alone`() {
        val req = request(r(17_000))
        val gap = optimiser.outcome(req, state, emptyList()).gap
        assertTrue(gap > 0L)
        val out = optimiser.suggest(req, state)
        assertTrue(out.closes, "gap left ${out.gap}")
        assertEquals(listOf("dining"), out.changes.map { it.categoryId })
        assertFalse(out.changes.single().stop) // reduce, not stop
    }

    @Test fun `N27 the reduction is the smallest whole rupee amount that closes the gap`() {
        val req = request(r(17_000))
        val change = optimiser.suggest(req, state).changes.single()
        assertEquals(0L, change.reduceBy % 100L)
        val lessByARupee = optimiser.outcome(req, state, listOf(change.copy(reduceBy = change.reduceBy - 100L)), 5_000)
        assertTrue(lessByARupee.gap > 0L)
        assertTrue(optimiser.outcome(req, state, listOf(change), 5_000).closes)
    }

    @Test fun `N27 when one category is not enough the next one is added, flexibility 5 first, then 4`() {
        val req = request(r(18_500))
        val out = optimiser.suggest(req, state)
        assertEquals(listOf("dining", "shopping"), out.changes.map { it.categoryId })
        assertTrue(out.closes)
    }

    @Test fun `AF-E47 cuts that cannot close the gap leave the remaining gap and the engine still says not affordable`() {
        val req = request(r(45_000))
        val out = optimiser.suggest(req, state)
        assertFalse(out.closes)
        assertTrue(out.gap > 0L)
        assertTrue(out.changes.size <= rules.cutMaxChanges)
        val d = engine.evaluate(req, state, out.changes)
        assertEquals(Status.NOT_AFFORDABLE, d.status)
    }

    @Test fun `N27 the cap is half of the expected amount, so a category is never stopped by the optimiser`() {
        val out = optimiser.suggest(request(r(45_000)), state)
        val dining = out.changes.first { it.categoryId == "dining" }
        assertTrue(dining.reduceBy <= r(3_000))
        assertTrue(out.changes.none { it.stop })
    }

    @Test fun `N27 never below what is already spent in the current period`() {
        val spent = factsWithWants().let { f -> f.copy(categories = f.categories.map { if (it.id == "dining") it.copy(spentCurrent = r(100)) else it }) }
        val s = stateOf(spent)
        val remaining = s.spending.periods.first().byCategory.getValue("dining")
        assertEquals(r(5_900), remaining) // limit 6,000, spent 100: 5,900 left to spend
        val cut = optimiser.apply(s, listOf(SpendingChange("dining", r(9_999))), christmas)
        assertEquals(0L, cut.spending.periods.first().byCategory.getValue("dining"))
        assertTrue(cut.spending.periods.all { p -> p.byCategory.values.all { it >= 0L } })
    }

    @Test fun `N19 only flexibility 4 and 5 can be cut, one change a category, at most 3 changes`() {
        assertTrue(optimiser.allowed(state, listOf(SpendingChange("dining", r(500)))))
        assertFalse(optimiser.allowed(state, listOf(SpendingChange("living", r(500)))))
        assertFalse(optimiser.allowed(state, listOf(SpendingChange("dining", r(500)), SpendingChange("dining", r(100)))))
        assertFalse(optimiser.allowed(state, listOf(SpendingChange("dining", 0L))))
        val d = engine.evaluate(request(r(17_000)), state, listOf(SpendingChange("living", r(5_000))))
        assertTrue(d.options.all { FailReason.CutNotAllowed in it.failReasons })
        assertEquals(Status.NOT_AFFORDABLE, d.status)
    }

    @Test fun `N27 the picker's live line re-runs the engine and reports the gap or the date it is safe by`() {
        val req = request(r(17_000))
        val none = optimiser.outcome(req, state, emptyList())
        val some = optimiser.outcome(req, state, listOf(SpendingChange("dining", r(1_000))))
        assertTrue(some.gap < none.gap)
        assertTrue(some.freed > 0L)
        val enough = optimiser.suggest(req, state)
        assertNotNull(enough.safeBy)
        assertTrue(!enough.safeBy!!.isAfter(christmas))
    }

    @Test fun `N27 the optimiser is deterministic and fast enough for a live picker`() {
        val req = request(r(18_500))
        val a = optimiser.suggest(req, state)
        val b = optimiser.suggest(req, state)
        assertEquals(a, b)
        optimiser.outcome(req, state, a.changes) // warm up
        val start = System.nanoTime()
        optimiser.outcome(req, state, a.changes)
        assertTrue((System.nanoTime() - start) / 1_000_000 < 50, "live re-run took too long")
    }

    @Test fun `N27 with the cuts in place paying in full is the CUTS option and is recommended`() {
        val req = request(r(17_000))
        val out = optimiser.suggest(req, state)
        val d = engine.evaluate(req, state, out.changes)
        assertEquals(Method.CUTS, d.chosen?.method)
        assertEquals(out.changes, d.chosen?.cuts)
        assertEquals(Status.AFFORDABLE_WITH_PLAN, d.status)
    }
}
