package app.pennypulse.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import app.pennypulse.core.database.entity.AccountEntity
import app.pennypulse.core.database.entity.BalanceAnchorEntity
import app.pennypulse.core.database.entity.BudgetLimitEntity
import app.pennypulse.core.database.entity.BudgetPeriodEntity
import app.pennypulse.core.database.entity.CategoryEntity
import app.pennypulse.core.database.entity.HabitLogEntity
import app.pennypulse.core.database.entity.IconAssetEntity
import app.pennypulse.core.database.entity.MerchantRuleEntity
import app.pennypulse.core.database.entity.NotificationLedgerEntity
import app.pennypulse.core.database.entity.ProfileEntity
import app.pennypulse.core.database.entity.RecurringEntity
import app.pennypulse.core.database.entity.StreakEntity
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.domain.category.BudgetLimitValidator
import app.pennypulse.domain.category.LimitErrorCode
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryKind

/** Thrown when a write would break a rule SQLite cannot express as a constraint (architecture A5, F'3). */
class RuleViolationException(val code: LimitErrorCode) : IllegalStateException(code.name)

@Dao
interface ProfileDao {
    @Insert suspend fun insert(profile: ProfileEntity)

    @Query("SELECT * FROM profile LIMIT 1")
    suspend fun get(): ProfileEntity?

    @Query("SELECT COUNT(*) FROM profile")
    suspend fun count(): Int
}

@Dao
interface CategoryDao {
    @Insert suspend fun insert(category: CategoryEntity)

    @Query("SELECT * FROM category WHERE id = :id")
    suspend fun get(id: String): CategoryEntity?

    @Query("SELECT * FROM category WHERE kind = :kind AND deleted_at IS NULL AND is_archived = 0 ORDER BY is_pinned DESC, sort_order")
    suspend fun active(kind: String): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM category")
    suspend fun count(): Int
}

@Dao
interface AccountDao {
    @Insert suspend fun insert(account: AccountEntity)

    @Query("SELECT COUNT(*) FROM account")
    suspend fun count(): Int
}

@Dao
interface BalanceAnchorDao {
    @Insert suspend fun insert(anchor: BalanceAnchorEntity)

    @Query("SELECT COUNT(*) FROM balance_anchor")
    suspend fun count(): Int
}

@Dao
interface BudgetPeriodDao {
    @Insert suspend fun insert(period: BudgetPeriodEntity)

    @Query("SELECT * FROM budget_period WHERE deleted_at IS NULL AND starts_on <= :date AND ends_on >= :date LIMIT 1")
    suspend fun covering(date: String): BudgetPeriodEntity?

    @Query("SELECT * FROM budget_period WHERE deleted_at IS NULL ORDER BY starts_on")
    suspend fun all(): List<BudgetPeriodEntity>
}

data class CategoryKindAndBucket(val kind: String, val defaultBucket: String?)

/**
 * Every limit write goes through [insert]: the deployed `budget_limit_category_is_budgetable` trigger spans two
 * tables, which Room cannot express, so the same rule runs here in the same transaction (S-BU-13, ADR-05).
 */
@Dao
abstract class BudgetLimitDao {
    @Insert protected abstract suspend fun rawInsert(limit: BudgetLimitEntity)

    @Query("SELECT kind, default_bucket AS defaultBucket FROM category WHERE id = :categoryId")
    protected abstract suspend fun categoryKindAndBucket(categoryId: String): CategoryKindAndBucket?

    @Transaction
    open suspend fun insert(limit: BudgetLimitEntity) {
        val c = categoryKindAndBucket(limit.categoryId)
        if (c != null) {
            val kind = CategoryKind.valueOf(c.kind.uppercase())
            val bucket = c.defaultBucket?.let(Bucket::parse)
            BudgetLimitValidator.validate(kind, bucket)?.let { throw RuleViolationException(it) }
        }
        rawInsert(limit)
    }

    @Query("SELECT COUNT(*) FROM budget_limit WHERE deleted_at IS NULL")
    abstract suspend fun count(): Int

    @Query("SELECT * FROM budget_limit WHERE budget_period_id = :periodId AND deleted_at IS NULL")
    abstract suspend fun forPeriod(periodId: String): List<BudgetLimitEntity>
}

data class CategorySpend(val categoryId: String, val spentMinor: Long)

@Dao
interface TxnDao {
    @Insert suspend fun insert(txn: TxnEntity)

    @Insert suspend fun insertAll(txns: List<TxnEntity>)

    @Query("SELECT * FROM txn WHERE id = :id")
    suspend fun get(id: String): TxnEntity?

    /** Spend per category in one period: transfers and excluded rows never count (S-G-6). Uses txn_period_category. */
    @Query(
        """
        SELECT category_id AS categoryId, SUM(amount_minor) AS spentMinor
        FROM txn
        WHERE budget_period_id = :periodId AND deleted_at IS NULL AND direction = 'out' AND is_excluded = 0
        GROUP BY category_id
        """,
    )
    suspend fun spentByCategory(periodId: String): List<CategorySpend>

    /** Creation dates of manual transactions, deleted ones included: they drive the streak (S-HO-9, S-HO-13). */
    @Query("SELECT DISTINCT created_on_local FROM txn WHERE source = 'manual' AND direction <> 'transfer' ORDER BY created_on_local")
    suspend fun manualCreatedDates(): List<String>

    @Query("SELECT COUNT(*) FROM txn")
    suspend fun count(): Int
}

@Dao
interface HabitLogDao {
    @Insert suspend fun insert(row: HabitLogEntity)

    @Query("SELECT COUNT(*) FROM habit_log")
    suspend fun count(): Int
}

@Dao
interface StreakDao {
    @Insert suspend fun insert(row: StreakEntity)

    @Query("SELECT COUNT(*) FROM streak")
    suspend fun count(): Int
}

@Dao
interface SeedDao {
    @Query("SELECT COUNT(*) FROM category_template")
    suspend fun categoryTemplates(): Int

    @Query("SELECT COUNT(*) FROM icon_pack")
    suspend fun iconPacks(): Int

    @Query("SELECT COUNT(*) FROM icon_asset")
    suspend fun iconAssets(): Int

    @Query("SELECT COUNT(*) FROM colour_swatch")
    suspend fun colourSwatches(): Int

    @Query("SELECT COUNT(*) FROM currency")
    suspend fun currencies(): Int

    @Query("SELECT COUNT(*) FROM analysis_block")
    suspend fun analysisBlocks(): Int

    /** Picker search over label and keywords, filtered by kind (S-CA-12). */
    @Query(
        """
        SELECT a.* FROM icon_asset a
        JOIN icon_pack p ON p.pack_key = a.pack_key
        WHERE a.is_enabled = 1 AND p.is_enabled = 1 AND (a.kind_hint IS NULL OR a.kind_hint = :kind)
          AND (a.label LIKE '%' || :q || '%' OR EXISTS (
                SELECT 1 FROM icon_asset_keyword k WHERE k.token = a.token AND k.keyword LIKE :q || '%'))
        ORDER BY a.sort_order
        """,
    )
    suspend fun searchIcons(
        q: String,
        kind: String,
    ): List<IconAssetEntity>
}

/** Phase 2 tables exist from day one, empty (architecture Part G). */
@Dao
interface Phase2Daos {
    @Insert suspend fun insertRecurring(row: RecurringEntity)

    @Insert suspend fun insertMerchantRule(row: MerchantRuleEntity)

    @Insert suspend fun insertNotification(row: NotificationLedgerEntity)

    @Query("SELECT COUNT(*) FROM recurring")
    suspend fun recurringCount(): Int

    @Query("SELECT COUNT(*) FROM merchant_rule")
    suspend fun merchantRuleCount(): Int

    @Query("SELECT COUNT(*) FROM notification_ledger")
    suspend fun notificationCount(): Int
}
