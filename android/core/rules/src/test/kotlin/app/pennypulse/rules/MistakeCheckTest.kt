package app.pennypulse.rules

import app.pennypulse.domain.rules.AmountStat
import app.pennypulse.domain.rules.KeywordAmountStat
import app.pennypulse.domain.rules.KeywordCategoryStat
import app.pennypulse.domain.rules.MistakeCheckLimits
import app.pennypulse.domain.rules.RuleStatsReader
import app.pennypulse.domain.rules.RuleStatsSnapshot
import app.pennypulse.domain.rules.StatSample
import java.time.LocalDate
import kotlin.system.measureTimeMillis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** A5, written from LLD 06 §3 and Mistake Check.md: checks A-D, the scorer, suppression and one combined suggestion. */
class MistakeCheckTest {
    private val today = LocalDate.of(2026, 8, 11)
    private val active = CheckContext(setOf("groceries", "clothing", "food", "travel"))

    private fun sample(id: String, cat: String, minor: Long, note: String?) = StatSample(id, cat, minor, note, today.minusDays(3), "2026-08-08T10:00:00Z")

    /** The user's history: eggs ~₹40 under Groceries, lunches ~₹240 under Food (no note), shirts under Clothing. */
    private val history = buildList {
        add(sample("e1", "groceries", 4_000, "5 eggs"))
        add(sample("e2", "groceries", 4_200, "eggs"))
        add(sample("e3", "groceries", 3_800, "eggs"))
        repeat(5) { add(sample("f$it", "food", 24_000 + it * 500L, null)) }
        add(sample("l1", "food", 24_000, "lunch"))
        add(sample("l2", "food", 25_000, "lunch"))
        add(sample("l3", "food", 23_000, "lunch"))
        add(sample("s1", "clothing", 120_000, "shirt"))
    }

    private class Reader(private val t: RuleStatsSnapshot, var suppressedKeys: Set<String> = emptySet()) : RuleStatsReader {
        override suspend fun keywordCategories(keywords: Collection<String>): List<KeywordCategoryStat> = t.keywordCategories.filter { it.keyword in keywords }

        override suspend fun keywordAmounts(keywords: Collection<String>): List<KeywordAmountStat> = t.keywordAmounts.filter { it.keyword in keywords }

        override suspend fun categoryAmount(categoryId: String): AmountStat? = t.categoryAmounts.firstOrNull { it.categoryId == categoryId }?.stat

        override suspend fun suppressed(patternKeys: Collection<String>): Set<String> = patternKeys.filter { it in suppressedKeys }.toSet()
    }

    private fun checker(samples: List<StatSample> = history, limits: MistakeCheckLimits = MistakeCheckLimits(), suppressed: Set<String> = emptySet()) =
        MistakeCheck(Reader(StatsUpdater.compute(samples, today), suppressed)) { limits }

    private suspend fun check(minor: Long, cat: String, note: String?, c: MistakeCheck = checker()) = c.check(CheckDraft(minor, cat, note), active)

    @Test fun theEggsExampleGetsOneCombinedFix() = runTest {
        // Mistake Check.md: ₹400 under Clothing with "5 eggs" -> ₹40, Groceries.
        val s = check(40_000, "clothing", "5 eggs") as CheckOutcome.Suggest
        assertEquals(4_000, s.amountMinor)
        assertEquals("groceries", s.categoryId)
        assertEquals("eggs", s.keyword)
        assertEquals(4_000, s.usualMinor)
        assertTrue(MistakeKind.CATEGORY_MISMATCH in s.kinds && MistakeKind.EXTRA_ZERO in s.kinds)
        assertEquals(listOf("A|eggs|clothing", "B|eggs|5", "C|eggs|5"), s.patternKeys)
    }

    private data class Case(val name: String, val minor: Long, val cat: String, val note: String?, val amount: Long?, val category: String?)

    @Test fun table() = runTest {
        val cases = listOf(
            // The P10 "done when": 2,400 for a usual 240 lunch.
            Case("D: extra zero on a no-note lunch", 240_000, "food", null, 24_000, "food"),
            Case("B: extra zero on a noted lunch", 240_000, "food", "lunch", 24_000, "food"),
            Case("normal lunch", 24_000, "food", null, null, null),
            Case("normal noted lunch", 26_000, "food", "lunch", null, null),
            Case("normal eggs", 4_500, "groceries", "eggs", null, null),
            Case("A alone: eggs under Clothing at the right price", 4_000, "clothing", "eggs", 4_000, "groceries"),
            Case("B with ÷100", 400_000, "groceries", "eggs", 4_000, "groceries"),
            Case("C alone (medium) does not flag: ₹90 eggs", 9_000, "groceries", "eggs", null, null),
            Case("D needs 5x: ₹1,000 lunch is unusual, not extreme", 100_000, "food", null, null, null),
            Case("D needs a ÷10 fix: ₹1,730.50", 173_050, "food", null, null, null),
            Case("unknown words: nothing to compare", 99_999_00, "travel", "flight to goa", null, null),
            // Several known items: the amount checks are skipped, so only the category check speaks and the amount stays.
            Case("several known items: amount untouched", 40_000, "food", "eggs lunch", 40_000, "groceries"),
        )
        cases.forEach { c ->
            val out = check(c.minor, c.cat, c.note)
            if (c.amount == null) {
                assertEquals(CheckOutcome.LooksFine, out, c.name)
            } else {
                val s = out as? CheckOutcome.Suggest ?: error("${c.name}: expected a suggestion, got $out")
                assertEquals(c.amount, s.amountMinor, c.name)
                assertEquals(c.category, s.categoryId, c.name)
            }
        }
    }

    @Test fun coldStartNeverFlags() = runTest {
        val few = history.filter { it.id in setOf("e1", "e2", "f0", "f1", "f2", "f3") }
        assertEquals(CheckOutcome.LooksFine, check(40_000, "clothing", "eggs", checker(few)), "2 egg entries < 3")
        assertEquals(CheckOutcome.LooksFine, check(240_000, "food", null, checker(few)), "4 lunches < 5")
    }

    @Test fun aSuggestionNeverPointsToAnArchivedCategory() = runTest {
        val out = checker().check(CheckDraft(4_000, "clothing", "eggs"), CheckContext(setOf("clothing", "food")))
        assertEquals(CheckOutcome.LooksFine, out)
    }

    @Test fun itsRightSuppressesThatPatternButNotABiggerOne() = runTest {
        val c = checker(suppressed = setOf("D|food|6"))
        assertEquals(CheckOutcome.LooksFine, check(240_000, "food", null, c))
        assertTrue(check(2_400_000, "food", null, c) is CheckOutcome.Suggest, "another order of magnitude is a new pattern")
        // Suppressing A leaves B: the amount fix stays, the category does not change.
        val s = check(40_000, "clothing", "eggs", checker(suppressed = setOf("A|eggs|clothing"))) as CheckOutcome.Suggest
        assertEquals("clothing", s.categoryId)
        assertEquals(4_000, s.amountMinor)
    }

    @Test fun thresholdsComeFromConfig() = runTest {
        // With a 90% share rule, 3 of 4 eggs entries in Groceries (75%) is no longer a mismatch.
        val mixed = history + sample("e4", "food", 4_000, "eggs")
        assertTrue(check(4_000, "clothing", "eggs", checker(mixed)) is CheckOutcome.Suggest)
        assertEquals(CheckOutcome.LooksFine, check(4_000, "clothing", "eggs", checker(mixed, MistakeCheckLimits(categorySharePercent = 90))))
    }

    @Test fun runsWellUnderFiftyMilliseconds() = runTest {
        val big = (1..5_000).map { sample("b$it", "food", 20_000L + it % 50 * 100, "lunch item$it") } + history
        val c = checker(big)
        check(240_000, "food", "lunch", c)
        val ms = measureTimeMillis { repeat(10) { check(240_000, "food", "lunch", c) } } / 10
        assertTrue(ms < 50, "took $ms ms")
    }
}
