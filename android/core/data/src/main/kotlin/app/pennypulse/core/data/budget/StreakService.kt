package app.pennypulse.core.data.budget

import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.HabitLogEntity
import app.pennypulse.core.database.entity.StreakEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.port.StreakKeeper
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.streak.StreakCalculator
import app.pennypulse.domain.streak.StreakEvaluation
import app.pennypulse.domain.streak.StreakSnapshot
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/**
 * S-HO-9..S-HO-13, C-13, C-14, ADR-06. The streak is a pure replay of `created_on_local` dates ([StreakCalculator]); this class is only
 * the persistence around it: the `streak` row is a cache and `habit_log.freeze_used` records which days a freeze covered.
 *
 * Idempotent by construction: it recomputes from history every time, so running it on launch, from the daily job, and twice in a row
 * writes the same rows. After a long absence the replay walks every missed day in order. A backwards clock writes nothing.
 */
class StreakService @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) : StreakKeeper {
    private val calculator = StreakCalculator(clock)

    /** Evaluate through yesterday, persist, and return the snapshot (null when the clock went backwards: nothing was written). */
    override suspend fun rollover(): StreakSnapshot? = db.serializedTransaction {
        // Nothing to roll before onboarding: the row is created with the profile (S-ON-5).
        if (db.profileDao().count() == 0) return@serializedTransaction null
        val dates = db.txnDao().manualCreatedDates().map(LocalDate::parse).toSet()
        val existing = db.streakDao().get()
        val evaluatedThrough = existing?.updatedAt?.let { Instant.parse(it).atZone(clock.zone).toLocalDate().minusDays(1) }
        when (val result = calculator.evaluate(dates, evaluatedThrough)) {
            is StreakEvaluation.ClockWentBackwards -> null
            is StreakEvaluation.Evaluated -> {
                val snap = result.snapshot
                val stamp = Instant.now(clock).toDbTime()
                val row = StreakEntity(
                    userId = LocalUser.ID,
                    current = snap.current,
                    longest = snap.longest,
                    freezesLeft = snap.freezesLeft,
                    freezesResetOn = snap.freezesResetOn?.toString(),
                    lastActiveDate = snap.lastActiveDate?.toString(),
                    updatedAt = stamp,
                )
                if (existing == null) db.streakDao().insert(row) else db.streakDao().update(row)
                snap.freezeDays.forEach { recordFreeze(it, stamp) }
                snap
            }
        }
    }

    /** A pure read for the Home page: the same evaluation without writing. */
    suspend fun snapshot(): StreakSnapshot? {
        val dates = db.txnDao().manualCreatedDates().map(LocalDate::parse).toSet()
        return (calculator.evaluate(dates) as? StreakEvaluation.Evaluated)?.snapshot
    }

    private suspend fun recordFreeze(day: LocalDate, stamp: String) {
        val date = day.toString()
        val log = db.habitLogDao().get(LocalUser.ID, date)
        when {
            log == null -> db.habitLogDao().insert(
                HabitLogEntity(id = ids.newId(), userId = LocalUser.ID, localDate = date, freezeUsed = true, createdAt = stamp, updatedAt = stamp),
            )
            // A freeze only ever covers an empty day (CHECK habit_freeze_only_on_empty_day); a day that has since gained a row keeps it.
            !log.freezeUsed && log.txnCount == 0 && !log.zeroSpendConfirmed -> db.habitLogDao().update(log.copy(freezeUsed = true, updatedAt = stamp))
        }
    }
}
