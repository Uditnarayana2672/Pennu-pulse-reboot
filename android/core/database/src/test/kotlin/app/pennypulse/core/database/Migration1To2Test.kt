package app.pennypulse.core.database

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.database.entity.ProfileEntity
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** C-10 / S-NF-7: v1 -> v2 keeps every profile row and lets month_start_day hold 31 ("last day of the month"). */
@RunWith(RobolectricTestRunner::class)
class Migration1To2Test {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-1-2.db"

    @After fun delete() {
        context.deleteDatabase(name)
    }

    @Test fun migratingFromV1KeepsTheProfileAndAcceptsTheLastDayButStillRejects29() {
        // A v2 file, then rewound to the exact v1 profile table (the 1..28 CHECK) at user_version 1.
        PennyDatabase.build(context, name).apply {
            runBlocking { profileDao().insert(ProfileEntity(userId = UID, monthStartDay = 28, displayName = "kept", createdAt = NOW, updatedAt = NOW)) }
            close()
        }
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            raw.execSQL("PRAGMA foreign_keys = OFF")
            raw.execSQL("CREATE TABLE profile_v1 AS SELECT * FROM profile")
            raw.execSQL("DROP TABLE profile")
            raw.execSQL(V1_PROFILE)
            raw.execSQL("INSERT INTO profile SELECT * FROM profile_v1")
            raw.execSQL("DROP TABLE profile_v1")
            downgradeTxnToV4(raw)
            raw.version = 1
            assertFailsWith<SQLiteConstraintException> { raw.execSQL("UPDATE profile SET month_start_day = 31") }
        }

        val db = PennyDatabase.build(context, name)
        try {
            val sql = db.openHelper.writableDatabase
            assertEquals(PennyDatabase.VERSION, sql.version, "v1 runs the whole chain")
            val p = runBlocking { db.profileDao().get() }!!
            assertEquals(28, p.monthStartDay)
            assertEquals("kept", p.displayName)
            runBlocking { db.profileDao().update(p.copy(monthStartDay = 31)) }
            assertEquals(31, runBlocking { db.profileDao().get() }!!.monthStartDay)
            assertFailsWith<SQLiteConstraintException> { runBlocking { db.profileDao().update(p.copy(monthStartDay = 29)) } }
            sql.query("PRAGMA foreign_key_check").use { assertTrue(!it.moveToFirst()) }
            sql.query("SELECT sql FROM sqlite_master WHERE name = 'profile'").use {
                it.moveToFirst()
                assertTrue("CONSTRAINT profile_month_start_day_check CHECK" in it.getString(0))
            }
        } finally {
            db.close()
        }
    }

    private companion object {
        const val V1_PROFILE = """CREATE TABLE profile (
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
    CONSTRAINT profile_month_start_day_check CHECK (((month_start_day >= 1) AND (month_start_day <= 28))),
    CONSTRAINT profile_monthly_income_minor_check CHECK ((monthly_income_minor >= 0)),
    CONSTRAINT profile_role_check CHECK ((role IN ('user', 'admin'))),
    CONSTRAINT profile_theme_check CHECK ((theme IN ('system', 'light', 'dark'))),
    CONSTRAINT profile_preferred_currency_code_len CHECK (preferred_currency_code IS NULL OR length(preferred_currency_code) = 3)
)"""
    }
}
