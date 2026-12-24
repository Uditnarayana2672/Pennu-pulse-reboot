package app.pennypulse.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.pennypulse.core.database.dao.AccountDao
import app.pennypulse.core.database.dao.BalanceAnchorDao
import app.pennypulse.core.database.dao.BudgetLimitDao
import app.pennypulse.core.database.dao.BudgetPeriodDao
import app.pennypulse.core.database.dao.CategoryDao
import app.pennypulse.core.database.dao.ChoiceDao
import app.pennypulse.core.database.dao.DebtDao
import app.pennypulse.core.database.dao.HabitLogDao
import app.pennypulse.core.database.dao.IconDao
import app.pennypulse.core.database.dao.LinkDao
import app.pennypulse.core.database.dao.MaintenanceDao
import app.pennypulse.core.database.dao.MemoryDao
import app.pennypulse.core.database.dao.Phase2Daos
import app.pennypulse.core.database.dao.ProfileDao
import app.pennypulse.core.database.dao.ReviewDao
import app.pennypulse.core.database.dao.RuleDao
import app.pennypulse.core.database.dao.SeedDao
import app.pennypulse.core.database.dao.StreakDao
import app.pennypulse.core.database.dao.TemplateDao
import app.pennypulse.core.database.dao.TxnDao
import app.pennypulse.core.database.entity.AccountEntity
import app.pennypulse.core.database.entity.AnalysisBlockEntity
import app.pennypulse.core.database.entity.BalanceAnchorEntity
import app.pennypulse.core.database.entity.BehaviourDismissalEntity
import app.pennypulse.core.database.entity.BehaviourLabelEntity
import app.pennypulse.core.database.entity.BudgetLimitEntity
import app.pennypulse.core.database.entity.BudgetPeriodEntity
import app.pennypulse.core.database.entity.CategoryAmountStatEntity
import app.pennypulse.core.database.entity.CategoryEntity
import app.pennypulse.core.database.entity.CategoryTemplateEntity
import app.pennypulse.core.database.entity.ColourSwatchEntity
import app.pennypulse.core.database.entity.ContentShownEntity
import app.pennypulse.core.database.entity.CurrencyEntity
import app.pennypulse.core.database.dao.NoteDao
import app.pennypulse.core.database.entity.DayNoteEntity
import app.pennypulse.core.database.entity.DebtDetailEntity
import app.pennypulse.core.database.entity.HabitLogEntity
import app.pennypulse.core.database.entity.IconAssetEntity
import app.pennypulse.core.database.entity.IconAssetKeywordEntity
import app.pennypulse.core.database.entity.IconPackEntity
import app.pennypulse.core.database.entity.KeywordAmountStatEntity
import app.pennypulse.core.database.entity.KeywordCategoryStatEntity
import app.pennypulse.core.database.entity.LearnedPreferenceEntity
import app.pennypulse.core.database.entity.MerchantRuleEntity
import app.pennypulse.core.database.entity.MistakeSuppressionEntity
import app.pennypulse.core.database.entity.NotificationLedgerEntity
import app.pennypulse.core.database.entity.PennyAdviceEntity
import app.pennypulse.core.database.entity.PennyMemoryEntity
import app.pennypulse.core.database.entity.ProfileEntity
import app.pennypulse.core.database.entity.ProposalBatchEntity
import app.pennypulse.core.database.entity.ProposalEntity
import app.pennypulse.core.database.entity.RecurringEntity
import app.pennypulse.core.database.entity.SpendPreferenceEntity
import app.pennypulse.core.database.entity.StreakEntity
import app.pennypulse.core.database.entity.ThresholdCrossingEntity
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.core.database.entity.TxnLinkEntity
import app.pennypulse.core.database.entity.TxnReviewEntity
import app.pennypulse.core.database.schema.PortedSchema

/**
 * The Room port of the deployed Postgres schema (architecture Part F').
 *
 * Room needs entities to build its identity hash and to validate the opened database, but it cannot emit
 * CHECK constraints or partial indexes. So [PortedSchemaCallback] replaces the tables Room just created with
 * the raw DDL from [PortedSchema], and Room's own post-open validation then proves, on every open, that
 * the raw DDL and the entities still agree on columns, types, nullability, keys and indices.
 */
@Database(
    version = PennyDatabase.VERSION,
    exportSchema = true,
    entities = [
        ProfileEntity::class, CategoryTemplateEntity::class, CategoryEntity::class, AccountEntity::class,
        BalanceAnchorEntity::class, BudgetPeriodEntity::class, BudgetLimitEntity::class, TxnEntity::class,
        HabitLogEntity::class, StreakEntity::class, IconPackEntity::class, IconAssetEntity::class,
        IconAssetKeywordEntity::class, ColourSwatchEntity::class, CurrencyEntity::class, AnalysisBlockEntity::class,
        NotificationLedgerEntity::class, RecurringEntity::class, MerchantRuleEntity::class,
        KeywordCategoryStatEntity::class, KeywordAmountStatEntity::class, CategoryAmountStatEntity::class,
        MistakeSuppressionEntity::class, ContentShownEntity::class, ThresholdCrossingEntity::class,
        ProposalBatchEntity::class, ProposalEntity::class, LearnedPreferenceEntity::class, TxnReviewEntity::class,
        PennyMemoryEntity::class, PennyAdviceEntity::class,
        SpendPreferenceEntity::class, BehaviourLabelEntity::class, BehaviourDismissalEntity::class,
        TxnLinkEntity::class, DebtDetailEntity::class, DayNoteEntity::class,
    ],
)
abstract class PennyDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao

    abstract fun categoryDao(): CategoryDao

    abstract fun accountDao(): AccountDao

    abstract fun balanceAnchorDao(): BalanceAnchorDao

    abstract fun budgetPeriodDao(): BudgetPeriodDao

    abstract fun budgetLimitDao(): BudgetLimitDao

    abstract fun txnDao(): TxnDao

    abstract fun habitLogDao(): HabitLogDao

    abstract fun streakDao(): StreakDao

    abstract fun seedDao(): SeedDao
    abstract fun iconDao(): IconDao
    abstract fun templateDao(): TemplateDao
    abstract fun maintenanceDao(): MaintenanceDao

    abstract fun phase2(): Phase2Daos

    abstract fun ruleDao(): RuleDao

    abstract fun reviewDao(): ReviewDao

    abstract fun memoryDao(): MemoryDao

    abstract fun choiceDao(): ChoiceDao

    abstract fun linkDao(): LinkDao

    abstract fun debtDao(): DebtDao

    abstract fun noteDao(): NoteDao

    companion object {
        const val VERSION = 10
        const val FILE_NAME = "penny_pulse.db"
        const val SEED_ASSET = "penny_seed.sql"

        /**
         * One entry per version bump, appended and NEVER edited once shipped (CLAUDE.md rule 8). Each needs a
         * migration test and a committed schemas/<version>.json.
         */
        val MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
        )

        /** The rule engines' tables (v3). Not in [PortedSchema], so backup, restore and export leave them out; restore empties them. */
        val RULE_TABLES: List<String> = listOf(
            "keyword_category_stat",
            "keyword_amount_stat",
            "category_amount_stat",
            "mistake_suppression",
            "content_shown",
            "threshold_crossing",
        )

        /** The review tables (v4, step 5). Not in [PortedSchema]: never backed up or exported; restore and delete-all empty them. */
        val REVIEW_TABLES: List<String> = listOf("proposal_batch", "proposal", "learned_preference", "txn_review")

        /** Penny's memory (v6, P16b). In the backup and restore since part I; in the export; delete-all empties them. */
        val MEMORY_TABLES: List<String> = listOf("penny_memory", "penny_advice")

        /** The user's choices about their spending (v7, P17 part G): backed up, exported, and emptied by delete-all. */
        val CHOICE_TABLES: List<String> = listOf("spend_preference", "behaviour_label", "behaviour_dismissal")

        /** Money that came back for a payment (v8, P17 part H): backed up, exported, and emptied by delete-all. */
        val LINK_TABLES: List<String> = listOf("txn_link")

        /** The schedules of Debt categories (v9, P18): backed up, exported, and emptied by delete-all. */
        val DEBT_TABLES: List<String> = listOf("debt_detail")

        /** The daily notes (v10): backed up, exported, and emptied by delete-all. */
        val NOTE_TABLES: List<String> = listOf("day_note")

        fun build(
            context: Context,
            name: String = FILE_NAME,
        ): PennyDatabase =
            Room
                .databaseBuilder(context.applicationContext, PennyDatabase::class.java, name)
                .addMigrations(*MIGRATIONS)
                .addCallback(PortedSchemaCallback(context.applicationContext))
                .build()

        fun inMemory(context: Context): PennyDatabase =
            Room
                .inMemoryDatabaseBuilder(context.applicationContext, PennyDatabase::class.java)
                .allowMainThreadQueries()
                .addCallback(PortedSchemaCallback(context.applicationContext))
                .build()
    }
}

/** Swaps Room's plain tables for the ported DDL and loads the seed rows, once, at creation. */
class PortedSchemaCallback(private val context: Context) : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        db.execSQL("PRAGMA defer_foreign_keys = ON")
        PortedSchema.tableNames.reversed().forEach { db.execSQL("DROP TABLE IF EXISTS $it") }
        PortedSchema.createTables.forEach(db::execSQL)
        PortedSchema.createIndexes.forEach(db::execSQL)
        context.assets.open(PennyDatabase.SEED_ASSET).bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.filter { it.startsWith("INSERT") }.forEach(db::execSQL)
        }
    }
}
