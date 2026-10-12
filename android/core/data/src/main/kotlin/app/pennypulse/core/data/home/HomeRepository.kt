package app.pennypulse.core.data.home

import androidx.room.withTransaction
import app.pennypulse.core.data.ClosedPeriodFreezer
import app.pennypulse.core.data.streak.StreakService
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.home.HomeBuilder
import app.pennypulse.domain.home.HomeLimit
import app.pennypulse.domain.home.HomeModel
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The daily-nudge sheet's settings (S-HO-14): reminder time ("18:30") and the implementation intention, both optional. */
data class Reminder(val time: String?, val intention: String?)

/**
 * Home reads only the current period (S-NF-2): its limits, its per-category spend and the manual creation dates for the streak.
 * The period itself is materialised by `BudgetRepository.prepareCurrent` before this is observed.
 */
class HomeRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val streaks: StreakService) {
    fun observe(): Flow<HomeModel> =
        db.invalidationTracker.createFlow("budget_period", "budget_limit", "txn", "category", "streak").map { db.withTransaction { load() } }

    fun observeReminder(): Flow<Reminder> = db.profileDao().observe().map { Reminder(it?.notifyTimeLocal, it?.implementationIntention) }

    private suspend fun load(): HomeModel {
        val today = LocalDate.now(clock)
        val period = db.budgetPeriodDao().covering(today.toString())
        val streak = streaks.snapshot()
        if (period == null) return HomeBuilder.build(null, today, emptyList(), Money.ZERO, streak)
        val span = PeriodSpan(period.id, LocalDate.parse(period.startsOn), LocalDate.parse(period.endsOn))
        val categories = db.categoryDao().allLive().associateBy { it.id }
        val spent = db.txnDao().spentByCategory(period.id).associate { it.categoryId to it.spentMinor }
        val limits = db.budgetLimitDao().forPeriod(period.id).mapNotNull { l ->
            val c = categories[l.categoryId] ?: return@mapNotNull null
            HomeLimit(
                categoryId = c.id,
                name = c.name,
                icon = c.icon,
                bucket = ClosedPeriodFreezer.bucketOf(l, c.defaultBucket?.let(Bucket::parse) ?: Bucket.NEEDS),
                flexibility = l.flexibilityOverride ?: c.flexibility ?: DEFAULT_FLEX,
                effective = Money(l.limitMinor + l.carriedInMinor),
                spent = Money(spent[c.id] ?: 0L),
            )
        }
        return HomeBuilder.build(span, today, limits, Money(db.txnDao().spentInPeriod(period.id)), streak)
    }

    private companion object {
        const val DEFAULT_FLEX = 3
    }
}
