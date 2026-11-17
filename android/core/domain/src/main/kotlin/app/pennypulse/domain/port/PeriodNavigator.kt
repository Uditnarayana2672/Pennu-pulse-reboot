package app.pennypulse.domain.port

/**
 * Moving between budget periods, shared by Records, Budget, Analysis and Home (P8 step 1).
 * [prepareCurrent] is housekeeping, not a user action: it makes sure the period containing today exists and returns its id.
 */
interface PeriodNavigator {
    suspend fun prepareCurrent(): String

    suspend fun previousPeriodId(fromId: String): String?

    suspend fun nextPeriodId(fromId: String): String?
}
