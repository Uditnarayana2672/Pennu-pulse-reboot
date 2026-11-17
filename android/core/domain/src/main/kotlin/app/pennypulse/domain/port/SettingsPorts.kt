package app.pennypulse.domain.port

import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.settings.ExportFormat
import app.pennypulse.domain.settings.Profile
import app.pennypulse.domain.settings.ProfilePreference
import app.pennypulse.domain.theme.ThemeId
import java.io.File
import kotlinx.coroutines.flow.Flow

/** The profile row as Settings shows it; null before onboarding. */
interface ProfileReader {
    val profile: Flow<Profile?>
}

/** Profile writes, called only by `set_preference`. */
interface ProfileWriter {
    suspend fun setPreference(preference: ProfilePreference): PennyResult<Unit>
}

/** The theme, stored on the phone (not in the database, so it survives delete-all). */
interface ThemePreference {
    val theme: Flow<ThemeId>

    suspend fun set(theme: ThemeId)
}

/** Moves the salary date; the current period is re-cut from today (S-SE-*). Called only by `change_salary_date`. */
interface SalaryDateChanger {
    suspend fun changeSalaryDate(day: Int): PennyResult<Unit>
}

/** Writes an export file to the app's share folder and returns it. Called only by `export_data`. */
interface DataExporter {
    suspend fun export(format: ExportFormat): PennyResult<File>
}

/**
 * Delete all data (S-G-10, the one hard delete). One sequence, in today's order: Drive backups (if asked), then the database, then the
 * app lock and backup preferences. Implemented in :app, which sees every part (Phase 0 point 4).
 */
interface DataEraser {
    suspend fun counts(): DataCounts

    suspend fun eraseAll(deleteDrive: Boolean): PennyResult<Unit>
}
