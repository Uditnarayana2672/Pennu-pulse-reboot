package app.pennypulse.core.data.settings

import app.pennypulse.core.data.adapterEdge
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.ProfileEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.domain.port.ProfileReader
import app.pennypulse.domain.port.ProfileWriter
import app.pennypulse.domain.reminder.ReminderPlanner
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.settings.Preference
import app.pennypulse.domain.settings.Profile
import app.pennypulse.domain.settings.ProfilePreference
import app.pennypulse.domain.settings.SettingsProblem
import java.time.Clock
import java.time.Instant
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SettingsRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock) :
    ProfileReader,
    ProfileWriter {
    override val profile: Flow<Profile?> = db.profileDao().observe().map { it?.toDomain() }

    /** `set_preference` for the profile row (P8 part F): the same [edit], its checks unchanged, as a result instead of a throw. */
    override suspend fun setPreference(preference: ProfilePreference): PennyResult<Unit> =
        adapterEdge {
            edit { p ->
                when (preference) {
                    is Preference.DisplayName -> p.copy(displayName = preference.value)
                    is Preference.MonthlyIncome -> p.copy(monthlyIncomeMinor = preference.minor)
                    is Preference.Intention -> p.copy(implementationIntention = preference.value)
                    is Preference.QuietHours -> p.copy(quietHoursStartLocal = preference.start, quietHoursEndLocal = preference.end)
                    is Preference.ReminderAt -> p.copy(notifyTimeLocal = preference.time?.let(ReminderPlanner::store))
                }
            }
        }

    suspend fun edit(transform: (ProfileEntity) -> ProfileEntity) = db.serializedTransaction {
        val old = requireNotNull(db.profileDao().get())
        val next = transform(old)
        require(next.theme in setOf("system", "dark", "light"))
        require(next.monthlyIncomeMinor == null || next.monthlyIncomeMinor in 1..Money.MAX_ENTRY.minor)
        listOf(next.notifyTimeLocal, next.quietHoursStartLocal, next.quietHoursEndLocal).filterNotNull().forEach { LocalTime.parse(it) }
        if ((next.quietHoursStartLocal == null) != (next.quietHoursEndLocal == null)) {
            throw SettingsProblem.QUIET_HOURS_PAIR.input("Set both quiet-hour times or clear both")
        }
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

/** The screen's view of the profile row (P8 part F). */
private fun ProfileEntity.toDomain() =
    Profile(
        displayName, monthlyIncomeMinor, monthStartDay, timezone, preferredCurrencyCode, notifyTimeLocal, quietHoursStartLocal,
        quietHoursEndLocal, implementationIntention, runCatching { java.time.Instant.parse(createdAt) }.getOrNull(),
    )
