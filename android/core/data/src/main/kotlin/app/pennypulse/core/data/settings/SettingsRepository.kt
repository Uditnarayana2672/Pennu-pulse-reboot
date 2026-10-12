package app.pennypulse.core.data.settings

import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.ProfileEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.DataCounts
import java.time.Clock
import java.time.Instant
import java.time.LocalTime
import javax.inject.Inject

class SettingsRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock) {
    val profile = db.profileDao().observe()

    suspend fun edit(transform: (ProfileEntity) -> ProfileEntity) = db.serializedTransaction {
        val old = requireNotNull(db.profileDao().get())
        val next = transform(old)
        require(next.theme in setOf("system", "dark", "light"))
        require(next.monthlyIncomeMinor == null || next.monthlyIncomeMinor in 1..Money.MAX_ENTRY.minor)
        listOf(next.notifyTimeLocal, next.quietHoursStartLocal, next.quietHoursEndLocal).filterNotNull().forEach { LocalTime.parse(it) }
        require((next.quietHoursStartLocal == null) == (next.quietHoursEndLocal == null)) { "Set both quiet-hour times or clear both" }
        db.profileDao().update(next.copy(updatedAt = Instant.now(clock).toDbTime(), version = old.version + 1))
    }

    suspend fun counts(): DataCounts = db.serializedTransaction {
        DataCounts(db.txnDao().count(), db.categoryDao().count(), db.budgetPeriodDao().count(), db.budgetLimitDao().rowCount())
    }

    suspend fun deleteAll(confirmation: String) = db.serializedTransaction {
        require(confirmation == "DELETE") { "Type DELETE to confirm" }
        db.maintenanceDao().clearAllUserData()
    }
}
