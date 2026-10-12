package app.pennypulse.core.data.streak

import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.HabitLogEntity
import app.pennypulse.core.database.entity.StreakEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.streak.StreakCalculator
import app.pennypulse.domain.streak.StreakEvaluation
import app.pennypulse.domain.streak.StreakSnapshot
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/**
 * S-HO-11 / C-13 / C-14 / ADR-06. The on-device stand-in for the server's `streak_rollover` job. Runs on every app launch and from
 * the daily worker. The calculator replays history, so a re-run is a no-op and a long absence walks every missed day in order.
 *
 * `streak` has no "evaluated through" column; the day before `streak.updated_at` (local) is that marker, which needs no schema
 * change. A clock earlier than that marker writes nothing.
 */
class StreakService @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) {
    /** Evaluates and persists. Returns the snapshot, or null when the clock moved backwards (nothing written). */
    suspend fun rollover(): StreakSnapshot? = db.serializedTransaction {
        val existing = db.streakDao().get()
        val previous = existing?.let { Instant.parse(it.updatedAt).atZone(clock.zone).toLocalDate().minusDays(1) }
        val dates = db.txnDao().manualCreatedDates().map(LocalDate::parse).toSet()
        when (val result = StreakCalculator(clock).evaluate(dates, previous)) {
            is StreakEvaluation.ClockWentBackwards -> null
            is StreakEvaluation.Evaluated -> {
                persist(existing, result.snapshot)
                result.snapshot
            }
        }
    }

    /** Read-only evaluation for display; never writes, so Home can call it on every refresh. */
    suspend fun snapshot(): StreakSnapshot {
        val dates = db.txnDao().manualCreatedDates().map(LocalDate::parse).toSet()
        return (StreakCalculator(clock).evaluate(dates) as StreakEvaluation.Evaluated).snapshot
    }

    private suspend fun persist(existing: StreakEntity?, s: StreakSnapshot) {
        val now = Instant.now(clock).toDbTime()
        val row = StreakEntity(
            userId = LocalUser.ID,
            current = s.current,
            longest = maxOf(s.longest, existing?.longest ?: 0),
            freezesLeft = s.freezesLeft,
            freezesResetOn = s.freezesResetOn?.toString(),
            lastActiveDate = s.lastActiveDate?.toString(),
            updatedAt = now,
        )
        if (existing == null) db.streakDao().insert(row) else db.streakDao().update(row)
        // Record the consumed freezes. A frozen day had no manual entry, so its habit_log row is created here if missing.
        for (day in s.freezeDays) {
            val log = db.habitLogDao().get(LocalUser.ID, day.toString())
            when {
                log == null -> db.habitLogDao().insert(
                    HabitLogEntity(
                        id = ids.newId(),
                        userId = LocalUser.ID,
                        localDate = day.toString(),
                        freezeUsed = true,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                !log.freezeUsed && !log.logged -> db.habitLogDao().update(log.copy(freezeUsed = true, updatedAt = now))
            }
        }
    }
}
