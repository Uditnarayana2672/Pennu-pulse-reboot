package app.pennypulse.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 -> v2: `profile.month_start_day` also accepts 31, meaning "the last day of every month" (C-10, PORT_NOTES #12).
 * SQLite cannot alter a CHECK, so the table is rebuilt. The DDL is frozen here on purpose: this migration has shipped
 * once released and must not follow later edits to [app.pennypulse.core.database.schema.PortedSchema].
 */
internal val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE profile_v2 (
    user_id TEXT NOT NULL,
    display_name TEXT,
    timezone TEXT NOT NULL DEFAULT 'Asia/Kolkata',
    locale TEXT NOT NULL DEFAULT 'en-IN',
    preferred_currency_code TEXT NOT NULL DEFAULT 'INR',
    monthly_income_minor INTEGER,
    month_start_day INTEGER NOT NULL DEFAULT 1,
    month_start_day_effective_from TEXT,
    notify_time_local TEXT,
    quiet_hours_start_local TEXT,
    quiet_hours_end_local TEXT,
    implementation_intention TEXT,
    theme TEXT NOT NULL DEFAULT 'system',
    role TEXT NOT NULL DEFAULT 'user',
    household_id TEXT,
    onboarding_completed_at TEXT,
    onboarding_first_completed_at TEXT,
    metadata TEXT NOT NULL DEFAULT '{}',
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    deleted_at TEXT,
    version INTEGER NOT NULL DEFAULT 1,
    PRIMARY KEY (user_id),
    FOREIGN KEY (preferred_currency_code) REFERENCES currency(code),
    CONSTRAINT profile_month_start_day_check CHECK (((month_start_day >= 1) AND (month_start_day <= 28)) OR (month_start_day = 31)),
    CONSTRAINT profile_monthly_income_minor_check CHECK ((monthly_income_minor >= 0)),
    CONSTRAINT profile_role_check CHECK ((role IN ('user', 'admin'))),
    CONSTRAINT profile_theme_check CHECK ((theme IN ('system', 'light', 'dark'))),
    CONSTRAINT profile_preferred_currency_code_len CHECK (preferred_currency_code IS NULL OR length(preferred_currency_code) = 3)
)
                """.trimIndent(),
            )
            db.execSQL("INSERT INTO profile_v2 SELECT * FROM profile")
            db.execSQL("DROP TABLE profile")
            db.execSQL("ALTER TABLE profile_v2 RENAME TO profile")
        }
    }
