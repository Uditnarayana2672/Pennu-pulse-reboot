package app.pennypulse.rules

import app.pennypulse.domain.event.DomainEvent
import app.pennypulse.domain.event.DomainEventBus
import app.pennypulse.domain.event.TransactionDeleted
import app.pennypulse.domain.event.TransactionSaved
import app.pennypulse.domain.event.TxnDirection
import app.pennypulse.domain.rules.CategoryAmountStat
import app.pennypulse.domain.rules.KeywordAmountStat
import app.pennypulse.domain.rules.KeywordCategoryStat
import app.pennypulse.domain.rules.RuleStatsRebuilder
import app.pennypulse.domain.rules.RuleStatsSnapshot
import app.pennypulse.domain.rules.RuleStatsStore
import app.pennypulse.domain.rules.StatSample
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps the mistake check's history up to date (LLD 06 §1, A3). Every update is recomputed from txn, so handling the same event
 * twice gives the same tables (S4-C3: idempotent). A new expense refreshes only its category and its note's keywords; an edit or a
 * delete can move an entry between keywords and categories, so it rebuilds everything, as does [rebuild] after a restore.
 */
class StatsUpdater(private val store: RuleStatsStore, private val events: DomainEventBus, private val clock: Clock) : RuleStatsRebuilder {
    private val lock = Mutex()

    /**
     * Listens on the bus for as long as [scope] lives, and rebuilds once at start: after the v3 migration the tables start empty,
     * and the recency weights move on with the calendar. A failed update is skipped; the next one recomputes from txn anyway.
     */
    fun start(scope: CoroutineScope): Job = scope.launch {
        launch { guarded { rebuild() } }
        events.events.collect { event -> guarded { onEvent(event) } }
    }

    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
            // Stats are a cache of txn: losing one update only delays the history until the next save or rebuild.
        }
    }

    suspend fun onEvent(event: DomainEvent) {
        when (event) {
            is TransactionSaved -> when {
                event.direction != TxnDirection.OUT -> Unit
                event.isEdit -> rebuild()
                else -> refresh(event.id)
            }
            is TransactionDeleted -> if (event.categoryId != null) rebuild()
        }
    }

    override suspend fun rebuild() = lock.withLock {
        store.replaceAll(compute(store.expenseSamples(), LocalDate.now(clock)))
    }

    private suspend fun refresh(id: String) = lock.withLock {
        val samples = store.expenseSamples()
        val saved = samples.firstOrNull { it.id == id } ?: return@withLock
        val keywords = NoteTokenizer.tokenize(saved.note).keywords.toSet()
        val relevant = samples.filter { it.categoryId == saved.categoryId || NoteTokenizer.tokenize(it.note).keywords.any(keywords::contains) }
        val all = compute(relevant, LocalDate.now(clock))
        store.replace(
            saved.categoryId,
            keywords,
            RuleStatsSnapshot(
                keywordCategories = all.keywordCategories.filter { it.keyword in keywords },
                keywordAmounts = all.keywordAmounts.filter { it.keyword in keywords },
                categoryAmounts = all.categoryAmounts.filter { it.categoryId == saved.categoryId },
            ),
        )
    }

    companion object {
        /** The three tables from scratch for [samples] as of [today]. Pure, so it is tested with fixed data. */
        fun compute(samples: List<StatSample>, today: LocalDate): RuleStatsSnapshot {
            fun weighted(s: StatSample) = s.amountMinor to RobustStats.weight(ChronoUnit.DAYS.between(s.occurredOn, today))
            val byKeyword = samples.flatMap { s -> NoteTokenizer.tokenize(s.note).keywords.map { it to s } }.groupBy({ it.first }, { it.second })
            val keywordCategories = byKeyword.flatMap { (keyword, rows) ->
                rows.groupBy { it.categoryId }.map { (categoryId, inCategory) ->
                    KeywordCategoryStat(keyword, categoryId, inCategory.size, inCategory.maxOf { it.createdAt })
                }
            }
            val keywordAmounts = byKeyword.mapNotNull { (keyword, rows) -> RobustStats.summarize(rows.map(::weighted))?.let { KeywordAmountStat(keyword, it) } }
            val categoryAmounts = samples.groupBy { it.categoryId }.mapNotNull { (categoryId, rows) ->
                RobustStats.summarize(rows.map(::weighted))?.let { CategoryAmountStat(categoryId, it) }
            }
            return RuleStatsSnapshot(keywordCategories, keywordAmounts, categoryAmounts)
        }
    }
}
