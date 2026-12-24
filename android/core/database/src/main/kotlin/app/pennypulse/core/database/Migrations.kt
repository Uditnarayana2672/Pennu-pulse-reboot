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

/**
 * v2 -> v3 (P10 S4-C7, approved in PP-D78): the six rule-engine tables, empty. Nothing existing changes. The DDL is Room's own
 * (schemas/3.json), frozen here. The stats fill themselves from txn on the next save, edit, delete or rebuild.
 */
internal val MIGRATION_2_3 =
    object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            V3_TABLES.forEach(db::execSQL)
        }
    }

private val V3_TABLES = listOf(
    "CREATE TABLE IF NOT EXISTS `keyword_category_stat` (`keyword` TEXT NOT NULL, `category_id` TEXT NOT NULL, `count` INTEGER NOT NULL, " +
        "`last_seen_at` TEXT NOT NULL, PRIMARY KEY(`keyword`, `category_id`))",
    "CREATE INDEX IF NOT EXISTS `keyword_category_stat_category` ON `keyword_category_stat` (`category_id`)",
    "CREATE TABLE IF NOT EXISTS `keyword_amount_stat` (`keyword` TEXT NOT NULL, `median_minor` INTEGER NOT NULL, `spread_minor` INTEGER NOT NULL, " +
        "`count` INTEGER NOT NULL, PRIMARY KEY(`keyword`))",
    "CREATE TABLE IF NOT EXISTS `category_amount_stat` (`category_id` TEXT NOT NULL, `median_minor` INTEGER NOT NULL, " +
        "`spread_minor` INTEGER NOT NULL, `count` INTEGER NOT NULL, PRIMARY KEY(`category_id`))",
    "CREATE TABLE IF NOT EXISTS `mistake_suppression` (`id` TEXT NOT NULL, `pattern_key` TEXT NOT NULL, `created_at` TEXT NOT NULL, PRIMARY KEY(`id`))",
    "CREATE UNIQUE INDEX IF NOT EXISTS `mistake_suppression_pattern` ON `mistake_suppression` (`pattern_key`)",
    "CREATE TABLE IF NOT EXISTS `content_shown` (`content_id` TEXT NOT NULL, `content_type` TEXT NOT NULL, `last_shown_at` TEXT NOT NULL, " +
        "`times_shown` INTEGER NOT NULL, PRIMARY KEY(`content_id`))",
    "CREATE INDEX IF NOT EXISTS `content_shown_last` ON `content_shown` (`last_shown_at`)",
    "CREATE TABLE IF NOT EXISTS `threshold_crossing` (`category_id` TEXT NOT NULL, `period_id` TEXT NOT NULL, `threshold` INTEGER NOT NULL, " +
        "`crossed_at` TEXT NOT NULL, PRIMARY KEY(`category_id`, `period_id`, `threshold`))",
)

/**
 * v3 -> v4 (step 5, LLD 07, approved by Udit on 18 Nov 2026): the four review tables, empty. Nothing existing changes, so backup v1
 * restores as before. The DDL is Room's own (schemas/4.json), frozen here.
 */
internal val MIGRATION_3_4 =
    object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            V4_TABLES.forEach(db::execSQL)
        }
    }

private val V4_TABLES = listOf(
    "CREATE TABLE IF NOT EXISTS `proposal_batch` (`id` TEXT NOT NULL, `origin` TEXT NOT NULL, `status` TEXT NOT NULL, `transcript` TEXT, " +
        "`created_at` TEXT NOT NULL, `updated_at` TEXT NOT NULL, PRIMARY KEY(`id`))",
    "CREATE INDEX IF NOT EXISTS `proposal_batch_status` ON `proposal_batch` (`status`, `created_at`)",
    "CREATE TABLE IF NOT EXISTS `proposal` (`id` TEXT NOT NULL, `batch_id` TEXT NOT NULL, `position` INTEGER NOT NULL, " +
        "`action_name` TEXT NOT NULL, `input_json` TEXT NOT NULL, PRIMARY KEY(`id`))",
    "CREATE INDEX IF NOT EXISTS `proposal_by_batch` ON `proposal` (`batch_id`)",
    "CREATE TABLE IF NOT EXISTS `learned_preference` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `key_normalized` TEXT NOT NULL, " +
        "`value_id` TEXT NOT NULL, `confirmations` INTEGER NOT NULL, `updated_at` TEXT NOT NULL, PRIMARY KEY(`id`))",
    "CREATE UNIQUE INDEX IF NOT EXISTS `learned_preference_key` ON `learned_preference` (`kind`, `key_normalized`)",
    "CREATE TABLE IF NOT EXISTS `txn_review` (`txn_id` TEXT NOT NULL, `reason` TEXT NOT NULL, `created_at` TEXT NOT NULL, PRIMARY KEY(`txn_id`))",
)

/**
 * v4 -> v5 (P17 part B, LLD 23 §4.1, approved by Udit in P17 Phase 0 Q1): the payment-time evidence on `txn`. Columns are appended,
 * so the column order equals a fresh v5 table (restore copies with SELECT *). Backfill: a row whose `occurred_at` is its save time
 * on the same day was logged then (`logging`); everything else, the old made-up 12:00 included, is `unknown`. `occurred_at` itself
 * is never rewritten: it stays the row's sort key and balance position (ADR-01).
 */
internal val MIGRATION_4_5 =
    object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            V5_STATEMENTS.forEach(db::execSQL)
        }
    }

private val V5_STATEMENTS = listOf(
    "ALTER TABLE txn ADD COLUMN time_basis TEXT NOT NULL DEFAULT 'unknown' CONSTRAINT txn_time_basis_check CHECK ((time_basis IN " +
        "('source_exact', 'user_exact', 'user_approx', 'daypart', 'logging', 'alert_arrival', 'unknown')))",
    "ALTER TABLE txn ADD COLUMN time_window_min INTEGER CONSTRAINT txn_time_window_check CHECK ((time_window_min IS NULL OR time_window_min > 0))",
    "ALTER TABLE txn ADD COLUMN daypart TEXT CONSTRAINT txn_daypart_check CHECK ((daypart IS NULL OR daypart IN " +
        "('morning', 'lunch', 'afternoon', 'evening', 'dinner', 'night')))",
    "ALTER TABLE txn ADD COLUMN source_at TEXT",
    "ALTER TABLE txn ADD COLUMN logging_session_id TEXT",
    "UPDATE txn SET time_basis = 'logging' WHERE occurred_at = created_at AND occurred_on_local = created_on_local",
)

/** v5 -> v6 (P16b Phase 0 Q1): Penny's two memory tables, empty. Nothing existing changes. The DDL is Room's own (schemas/6.json). */
internal val MIGRATION_5_6 =
    object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            V6_TABLES.forEach(db::execSQL)
        }
    }

private val V6_TABLES = listOf(
    "CREATE TABLE IF NOT EXISTS `penny_memory` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `key_normalized` TEXT NOT NULL, " +
        "`text_masked` TEXT NOT NULL, `values_json` TEXT NOT NULL, `status` TEXT NOT NULL, `source_message_id` TEXT NOT NULL, " +
        "`source_start` INTEGER NOT NULL, `source_end` INTEGER NOT NULL, `created_at` TEXT NOT NULL, `last_used_at` TEXT, " +
        "`announced_at` TEXT, PRIMARY KEY(`id`))",
    "CREATE UNIQUE INDEX IF NOT EXISTS `penny_memory_key` ON `penny_memory` (`kind`, `key_normalized`)",
    "CREATE TABLE IF NOT EXISTS `penny_advice` (`id` TEXT NOT NULL, `advice_masked` TEXT NOT NULL, `values_json` TEXT NOT NULL, " +
        "`playbook_id` TEXT, `source` TEXT NOT NULL, `advised_on` TEXT NOT NULL, `period_id` TEXT, `category_id` TEXT, " +
        "`outcome_masked` TEXT, `outcome_at` TEXT, `created_at` TEXT NOT NULL, PRIMARY KEY(`id`))",
)

/** v6 -> v7 (P17 part G, LLD 23 §10): the three tables for the user's spending choices, empty. Nothing existing changes. */
internal val MIGRATION_6_7 =
    object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            V7_TABLES.forEach(db::execSQL)
        }
    }

private val V7_TABLES = listOf(
    "CREATE TABLE IF NOT EXISTS `spend_preference` (`id` TEXT NOT NULL, `target_kind` TEXT NOT NULL, `target` TEXT NOT NULL, " +
        "`value` TEXT NOT NULL, `scope` TEXT NOT NULL, `source` TEXT NOT NULL, `created_at` TEXT NOT NULL, `updated_at` TEXT NOT NULL, " +
        "`deleted_at` TEXT, PRIMARY KEY(`id`))",
    "CREATE UNIQUE INDEX IF NOT EXISTS `spend_preference_key` ON `spend_preference` (`target_kind`, `target`, `scope`)",
    "CREATE TABLE IF NOT EXISTS `behaviour_label` (`id` TEXT NOT NULL, `signature` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
        "`label` TEXT NOT NULL, `scope` TEXT NOT NULL, `source_message_id` TEXT, `created_at` TEXT NOT NULL, `updated_at` TEXT NOT NULL, " +
        "`deleted_at` TEXT, PRIMARY KEY(`id`))",
    "CREATE UNIQUE INDEX IF NOT EXISTS `behaviour_label_key` ON `behaviour_label` (`signature`, `kind`, `scope`)",
    "CREATE TABLE IF NOT EXISTS `behaviour_dismissal` (`id` TEXT NOT NULL, `signature` TEXT NOT NULL, `until` TEXT, " +
        "`created_at` TEXT NOT NULL, `deleted_at` TEXT, PRIMARY KEY(`id`))",
    "CREATE UNIQUE INDEX IF NOT EXISTS `behaviour_dismissal_key` ON `behaviour_dismissal` (`signature`)",
)

/** v7 -> v8 (P17 part H): money that came back for a payment, empty. Nothing existing changes. Frozen once released. */
internal val MIGRATION_7_8 =
    object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            V8_TABLES.forEach(db::execSQL)
        }
    }

private val V8_TABLES = listOf(
    "CREATE TABLE IF NOT EXISTS `txn_link` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `from_txn_id` TEXT NOT NULL, " +
        "`to_txn_id` TEXT NOT NULL, `amount_minor` INTEGER NOT NULL, `person_token` TEXT, `confirmed` INTEGER NOT NULL, " +
        "`created_at` TEXT NOT NULL, `deleted_at` TEXT, PRIMARY KEY(`id`))",
    "CREATE UNIQUE INDEX IF NOT EXISTS `txn_link_pair` ON `txn_link` (`from_txn_id`, `to_txn_id`)",
    "CREATE INDEX IF NOT EXISTS `txn_link_to` ON `txn_link` (`to_txn_id`)",
)

/**
 * v8 -> v9 (P18, DT-C2, DT-C3): the Debt schedule table, empty, and Debt always has flexibility 1. Every Debt category, and every limit on
 * one (closed periods included), gets 1. No amount changes: Debt is committed by definition, so nothing that reads it changes meaning.
 * Frozen once released.
 */
internal val MIGRATION_8_9 =
    object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            V9_TABLES.forEach(db::execSQL)
            val now = "strftime('%Y-%m-%dT%H:%M:%SZ', 'now')"
            db.execSQL(
                "UPDATE category SET flexibility = 1, updated_at = $now, version = version + 1 " +
                    "WHERE default_bucket = 'DEBT' AND (flexibility IS NULL OR flexibility <> 1)",
            )
            db.execSQL(
                "UPDATE budget_limit SET flexibility_override = 1, updated_at = $now, version = version + 1 " +
                    "WHERE category_id IN (SELECT id FROM category WHERE default_bucket = 'DEBT') " +
                    "AND (flexibility_override IS NULL OR flexibility_override <> 1)",
            )
        }
    }

/** v9 -> v10: the daily notes. A new table only; nothing existing changes. */
internal val MIGRATION_9_10 =
    object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `day_note` (`day` TEXT NOT NULL, `body` TEXT NOT NULL, `lines` TEXT NOT NULL, " +
                    "`reviewed` INTEGER NOT NULL, `updated_at` TEXT NOT NULL, PRIMARY KEY(`day`))",
            )
        }
    }

private val V9_TABLES = listOf(
    "CREATE TABLE IF NOT EXISTS `debt_detail` (`category_id` TEXT NOT NULL, `debt_type` TEXT NOT NULL, `emi_amount_minor` INTEGER, " +
        "`last_due_month` TEXT, `due_day` INTEGER, `total_owed_minor` INTEGER, `counterparty_name` TEXT, `due_on` TEXT, " +
        "`created_at` TEXT NOT NULL, `updated_at` TEXT NOT NULL, `deleted_at` TEXT, `version` INTEGER NOT NULL, PRIMARY KEY(`category_id`))",
)
