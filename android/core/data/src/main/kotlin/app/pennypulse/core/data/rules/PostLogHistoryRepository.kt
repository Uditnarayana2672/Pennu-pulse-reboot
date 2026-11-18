package app.pennypulse.core.data.rules

import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.ContentShownEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.content.ContentHistory
import app.pennypulse.domain.content.ContentType
import app.pennypulse.domain.event.TxnDirection
import app.pennypulse.domain.rules.CategoryFact
import app.pennypulse.domain.rules.EntryFact
import app.pennypulse.domain.rules.PeriodFact
import app.pennypulse.domain.rules.PostLogHistory
import app.pennypulse.domain.streak.StreakCalculator
import app.pennypulse.domain.streak.StreakEvaluation
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** What the quote and insight rules read after a save (LLD 06 §5-§6): plain reads of live rows, nothing is written. */
class PostLogHistoryRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock) : PostLogHistory {
    override suspend fun category(categoryId: String): CategoryFact? {
        val row = db.categoryDao().get(categoryId)?.takeIf { it.deletedAt == null } ?: return null
        // FC-40: "essential" is bucket NEEDS or flexibility 1.
        return CategoryFact(row.name, essential = row.defaultBucket == NEEDS || row.flexibility == MOST_FIXED)
    }

    override suspend fun entries(from: LocalDate, to: LocalDate): List<EntryFact> =
        db.txnDao().between(from.toString(), to.toString()).mapNotNull { row ->
            val direction = when (row.direction) {
                "out" -> TxnDirection.OUT
                "in" -> TxnDirection.IN
                else -> return@mapNotNull null
            }
            EntryFact(row.categoryId, direction, row.amountMinor, LocalDate.parse(row.occurredOnLocal))
        }

    override suspend fun period(txnId: String): PeriodFact? {
        val periodId = db.txnDao().get(txnId)?.budgetPeriodId ?: return null
        val periods = db.budgetPeriodDao().all()
        val current = periods.firstOrNull { it.id == periodId } ?: return null
        val start = LocalDate.parse(current.startsOn)
        val previous = periods.filter { LocalDate.parse(it.endsOn) < start }.maxByOrNull { it.endsOn }
        return PeriodFact(start, LocalDate.parse(current.endsOn), previous?.let { LocalDate.parse(it.startsOn) }, previous?.let { LocalDate.parse(it.endsOn) })
    }

    override suspend fun streak(): Int {
        val days = db.txnDao().manualCreatedDates().map(LocalDate::parse).toSet()
        return (StreakCalculator(clock).evaluate(days) as? StreakEvaluation.Evaluated)?.snapshot?.current ?: 0
    }

    override suspend fun noSpendDays(from: LocalDate, to: LocalDate): Int =
        if (to.isBefore(from)) 0 else db.habitLogDao().zeroSpendDaysBetween(from.toString(), to.toString())

    private companion object {
        const val NEEDS = "NEEDS"
        const val MOST_FIXED = 1
    }
}

/** `content_shown`: when each quote was last shown, for rotation and the 30-day no-repeat (LLD 18 §2). */
class ContentHistoryRepository @Inject constructor(private val db: PennyDatabase) : ContentHistory {
    override suspend fun lastShown(type: ContentType): Map<String, Instant> =
        db.ruleDao().contentShown(type.key).associate { it.contentId to Instant.parse(it.lastShownAt) }

    override suspend fun record(id: String, type: ContentType, at: Instant) = db.serializedTransaction {
        val times = db.ruleDao().contentShownRow(id)?.timesShown ?: 0
        db.ruleDao().upsertContentShown(ContentShownEntity(id, type.key, at.toDbTime(), times + 1))
    }
}
