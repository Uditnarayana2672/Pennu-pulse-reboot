package app.pennypulse.domain.port

import app.pennypulse.domain.budget.HomeView
import app.pennypulse.domain.streak.StreakSnapshot
import kotlinx.coroutines.flow.Flow

/** Home's read side (S-HO-1..S-HO-14). */
interface HomeReader {
    fun observe(): Flow<HomeView>
}

/**
 * Housekeeping, not a user action (P8 Phase 0, point 3): rolls the streak over through every day since the last run (S-HO-9..11).
 * Idempotent; Home calls it on every resume and the daily worker once a day.
 */
interface StreakKeeper {
    suspend fun rollover(): StreakSnapshot?
}
