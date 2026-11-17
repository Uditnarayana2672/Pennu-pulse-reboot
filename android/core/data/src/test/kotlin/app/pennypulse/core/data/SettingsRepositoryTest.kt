package app.pennypulse.core.data

import app.pennypulse.core.data.settings.SalaryDateService
import app.pennypulse.core.data.settings.SettingsRepository
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.settings.Preference
import app.pennypulse.domain.settings.SettingsProblem
import java.time.Instant
import java.time.LocalTime
import kotlin.test.*
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsRepositoryTest {
    private lateinit var db: PennyDatabase
    private lateinit var repository: SettingsRepository
    private val clock = clockOn("2026-08-12")

    @Before fun open() {
        db = newDb()
        onboard(db)
        repository = SettingsRepository(db, clock)
    }

    @After fun close() {
        db.close()
    }

    @Test fun savingProfileAndQuietHours_preservesExactPaiseAndUsesInjectedClock() = runUnit {
        val old = db.profileDao().get()!!
        repository.edit {
            it.copy(
                displayName = "नमस्ते",
                monthlyIncomeMinor = 2_625_001L,
                notifyTimeLocal = "20:15",
                quietHoursStartLocal = "22:00",
                quietHoursEndLocal = "07:00",
                theme = "light",
            )
        }
        val saved = db.profileDao().get()!!
        assertEquals(2_625_001L, saved.monthlyIncomeMinor)
        assertEquals("नमस्ते", saved.displayName)
        assertEquals("22:00", saved.quietHoursStartLocal)
        assertEquals("07:00", saved.quietHoursEndLocal)
        assertEquals("light", saved.theme)
        assertEquals(Instant.now(clock), Instant.parse(saved.updatedAt))
        assertEquals(old.version + 1, saved.version)
    }

    @Test fun invalidIncomeThemeAndPartialOrInvalidQuietHours_leaveProfileUnchanged() = runUnit {
        val old = db.profileDao().get()!!
        val invalid: List<(app.pennypulse.core.database.entity.ProfileEntity) -> app.pennypulse.core.database.entity.ProfileEntity> = listOf(
            { it.copy(monthlyIncomeMinor = 0) },
            { it.copy(monthlyIncomeMinor = -1) },
            { it.copy(monthlyIncomeMinor = app.pennypulse.domain.money.Money.MAX_ENTRY.minor + 1) },
            { it.copy(theme = "sepia") },
            { it.copy(quietHoursStartLocal = "22:00") },
            { it.copy(quietHoursEndLocal = "07:00") },
            { it.copy(notifyTimeLocal = "25:00") },
        )
        for (change in invalid) {
            assertFailsWith<RuntimeException> { repository.edit { change(it).copy(displayName = "must roll back") } }
            assertEquals(old, db.profileDao().get())
        }
    }

    @Test fun incorrectDeleteConfirmation_keepsEveryUserRow() = runUnit {
        val before = repository.counts()
        for (confirmation in listOf("", "delete", " DELETE")) {
            assertFailsWith<IllegalArgumentException> { repository.deleteAll(confirmation) }
            assertEquals(before, repository.counts())
            assertNotNull(db.profileDao().get())
        }
    }

    @Test fun confirmedDeletion_clearsUserRowsAndKeepsSeedCatalogues() = runUnit {
        repository.deleteAll("DELETE")
        val counts = repository.counts()
        assertEquals(0, counts.transactions + counts.categories + counts.periods + counts.limits)
        assertNull(db.profileDao().get())
        assertEquals(30, db.seedDao().categoryTemplates())
        assertEquals(63, db.seedDao().iconAssets())
    }

    /** S1-C5: through the ports, a broken rule comes back as its key and nothing is written; a good write shows on the profile flow. */
    @Test fun thePortsReturnRefusalsAsKeysAndSavesShowOnTheProfile() = runUnit {
        val before = db.profileDao().get()
        assertEquals(
            PennyResult.Err(PennyError.Validation(mapOf(SettingsProblem.FIELD to SettingsProblem.QUIET_HOURS_PAIR.key))),
            repository.setPreference(Preference.QuietHours("22:00", null)),
        )
        assertEquals(before, db.profileDao().get())
        assertEquals(
            PennyResult.Err(PennyError.Validation(mapOf(SettingsProblem.FIELD to SettingsProblem.SALARY_DAY_INVALID.key))),
            SalaryDateService(db, clock, SeqIds("s")).changeSalaryDate(0),
        )
        assertEquals(PennyResult.Ok(Unit), repository.setPreference(Preference.ReminderAt(LocalTime.of(21, 30))))
        assertEquals("21:30", repository.profile.first()!!.notifyTimeLocal)
    }
}
