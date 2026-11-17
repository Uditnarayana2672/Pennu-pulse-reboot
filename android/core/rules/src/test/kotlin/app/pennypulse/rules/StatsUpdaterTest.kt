package app.pennypulse.rules

import app.pennypulse.domain.event.DomainEventBus
import app.pennypulse.domain.event.TransactionDeleted
import app.pennypulse.domain.event.TransactionSaved
import app.pennypulse.domain.event.TxnDirection
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.rules.AmountStat
import app.pennypulse.domain.rules.KeywordCategoryStat
import app.pennypulse.domain.rules.RuleStatsSnapshot
import app.pennypulse.domain.rules.RuleStatsStore
import app.pennypulse.domain.rules.StatSample
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** A3: the stats tables from fixed data; save refreshes, edit and delete rebuild, and doing it twice changes nothing (S4-C3). */
class StatsUpdaterTest {
    private val today = LocalDate.of(2026, 8, 11)
    private val clock = Clock.fixed(Instant.parse("2026-08-11T06:00:00Z"), ZoneOffset.UTC)

    private fun s(id: String, cat: String, minor: Long, note: String?, daysAgo: Long = 1, at: String = "2026-08-0${(daysAgo % 9) + 1}T10:00:00Z") =
        StatSample(id, cat, minor, note, today.minusDays(daysAgo), at)

    private val history = listOf(
        s("1", "groceries", 4_000, "5 eggs"),
        s("2", "groceries", 4_200, "eggs and milk"),
        s("3", "groceries", 3_800, "eggs"),
        s("4", "food", 24_000, null),
        s("5", "clothing", 120_000, "shirt"),
    )

    @Test fun computeBuildsAllThreeTables() {
        val stats = StatsUpdater.compute(history, today)
        assertEquals(KeywordCategoryStat("eggs", "groceries", 3, "2026-08-02T10:00:00Z"), stats.keywordCategories.single { it.keyword == "eggs" })
        assertEquals(AmountStat(4_000, 200, 3), stats.keywordAmounts.single { it.keyword == "eggs" }.stat)
        assertEquals(AmountStat(4_000, 200, 3), stats.categoryAmounts.single { it.categoryId == "groceries" }.stat)
        assertEquals(setOf("eggs", "milk", "and", "shirt"), stats.keywordAmounts.map { it.keyword }.toSet())
    }

    private class FakeStore(var samples: List<StatSample>) : RuleStatsStore {
        var tables = RuleStatsSnapshot(emptyList(), emptyList(), emptyList())
        var full = 0
        var partial = 0

        override suspend fun expenseSamples() = samples

        override suspend fun replaceAll(stats: RuleStatsSnapshot) {
            full++
            tables = stats
        }

        override suspend fun replace(categoryId: String, keywords: Set<String>, stats: RuleStatsSnapshot) {
            partial++
            tables = RuleStatsSnapshot(
                tables.keywordCategories.filterNot { it.keyword in keywords } + stats.keywordCategories,
                tables.keywordAmounts.filterNot { it.keyword in keywords } + stats.keywordAmounts,
                tables.categoryAmounts.filterNot { it.categoryId == categoryId } + stats.categoryAmounts,
            )
        }
    }

    private fun saved(id: String, edit: Boolean = false, direction: TxnDirection = TxnDirection.OUT) =
        TransactionSaved(id, direction, 1, "groceries", null, Channel.MANUAL, isEdit = edit, isBackfill = false, occurredOn = today)

    private fun sorted(t: RuleStatsSnapshot) = Triple(t.keywordCategories.toSet(), t.keywordAmounts.toSet(), t.categoryAmounts.toSet())

    @Test fun aNewSaveRefreshesItsCategoryAndKeywordsAndMatchesAFullRebuild() = runTest {
        val store = FakeStore(history.dropLast(0))
        val updater = StatsUpdater(store, DomainEventBus(), clock)
        updater.rebuild()
        store.samples = history + s("6", "groceries", 4_100, "eggs", daysAgo = 0)
        updater.onEvent(saved("6"))
        updater.onEvent(saved("6"))
        assertEquals(1, store.full)
        assertEquals(2, store.partial)
        assertEquals(sorted(StatsUpdater.compute(store.samples, today)), sorted(store.tables), "partial refresh == rebuild, and idempotent")
    }

    @Test fun editsAndDeletesRebuildIncomeAndTransfersDoNothing() = runTest {
        val store = FakeStore(history)
        val updater = StatsUpdater(store, DomainEventBus(), clock)
        updater.onEvent(saved("1", edit = true))
        updater.onEvent(TransactionDeleted("1", "groceries", 4_000))
        assertEquals(2, store.full)
        updater.onEvent(saved("x", direction = TxnDirection.IN))
        updater.onEvent(saved("x", direction = TxnDirection.TRANSFER))
        updater.onEvent(TransactionDeleted("t", null, 500))
        assertEquals(2, store.full)
        assertEquals(0, store.partial)
        assertTrue(store.tables.categoryAmounts.isNotEmpty())
    }
}
