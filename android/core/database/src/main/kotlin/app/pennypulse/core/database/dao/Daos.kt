package app.pennypulse.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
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
import kotlinx.coroutines.flow.Flow

/** Thrown when a write would break a rule SQLite cannot express as a constraint (architecture A5, F'3). */
class RuleViolationException(val code: LimitErrorCode) : IllegalStateException(code.name)

@Dao
interface ProfileDao {
    @Insert suspend fun insert(profile: ProfileEntity)

    @Query("SELECT * FROM profile LIMIT 1")
    suspend fun get(): ProfileEntity?

    @Query("SELECT COUNT(*) FROM profile")
    suspend fun count(): Int

    @Query("SELECT * FROM profile WHERE deleted_at IS NULL LIMIT 1")
    fun observe(): Flow<ProfileEntity?>

    @Update suspend fun update(profile: ProfileEntity)
}

data class CategoryStatRow(val categoryId: String, val txnCount: Int, val totalMinor: Long, val lastOn: String?)

@Dao
interface CategoryDao {
    @Insert suspend fun insert(category: CategoryEntity)

    @Insert suspend fun insertAll(categories: List<CategoryEntity>)

    @Update suspend fun update(category: CategoryEntity)

    /** The categories the screens show: the silent `unaccounted_*` system pair is never listed (S-ON-3). */
    @Query(
        "SELECT * FROM category WHERE kind = :kind AND deleted_at IS NULL AND COALESCE(template_key, '') NOT LIKE 'unaccounted\\_%' ESCAPE '\\'",
    )
    fun observeVisible(kind: String): Flow<List<CategoryEntity>>

    @Query(
        """
        SELECT c.id AS categoryId, COUNT(t.id) AS txnCount, COALESCE(SUM(t.amount_minor), 0) AS totalMinor, MAX(t.occurred_on_local) AS lastOn
        FROM category c LEFT JOIN txn t ON t.category_id = c.id AND t.deleted_at IS NULL
        WHERE c.kind = :kind AND c.deleted_at IS NULL
        GROUP BY c.id
        """,
    )
    fun observeStats(kind: String): Flow<List<CategoryStatRow>>

    /** Every non-deleted category, for the duplicate and pin checks. */
    @Query("SELECT * FROM category WHERE deleted_at IS NULL")
    suspend fun allLive(): List<CategoryEntity>

    /** Every category including deleted ones: history keeps the name it was logged under. */
    @Query("SELECT * FROM category")
    suspend fun everything(): List<CategoryEntity>

    @Query(
        "SELECT COALESCE(MAX(sort_order), 0) FROM category WHERE kind = :kind AND deleted_at IS NULL " +
            "AND COALESCE(template_key, '') NOT LIKE 'unaccounted\\_%' ESCAPE '\\'",
    )
    suspend fun maxSortOrder(kind: String): Int

    /** A limit in a period that has not ended yet: what blocks a switch to EXCLUDED (C-22). */
    @Query(
        """
        SELECT COUNT(*) FROM budget_limit bl JOIN budget_period bp ON bp.id = bl.budget_period_id
        WHERE bl.category_id = :id AND bl.deleted_at IS NULL AND bp.deleted_at IS NULL AND bp.ends_on >= :today
        """,
    )
    suspend fun liveLimitCount(id: String, today: String): Int

    /** Every row, deleted ones too: the foreign keys are RESTRICT, so a soft-deleted row still blocks a hard delete. */
    @Query("SELECT COUNT(*) FROM txn WHERE category_id = :id")
    suspend fun txnRowCount(id: String): Int

    @Query("SELECT COUNT(*) FROM budget_limit WHERE category_id = :id")
    suspend fun limitRowCount(id: String): Int

    @Query("SELECT COUNT(*) FROM txn WHERE category_id = :id AND deleted_at IS NULL")
    suspend fun liveTxnCount(id: String): Int

    @Query("UPDATE txn SET category_id = :target, updated_at = :now, version = version + 1 WHERE category_id = :source")
    suspend fun moveTransactions(source: String, target: String, now: String): Int

    @Query("UPDATE merchant_rule SET category_id = :target WHERE category_id = :source")
    suspend fun moveMerchantRules(source: String, target: String)

    @Query("UPDATE recurring SET category_id = :target, updated_at = :now, version = version + 1 WHERE category_id = :source")
    suspend fun moveRecurring(source: String, target: String, now: String)

    /** S-CA-5, opt-in only: re-bucket past spend of this category. */
    @Query(
        "UPDATE txn SET bucket = :bucket, updated_at = :now, version = version + 1 " +
            "WHERE category_id = :id AND direction = 'out' AND deleted_at IS NULL",
    )
    suspend fun rebucketTransactions(id: String, bucket: String, now: String): Int

    @Query("DELETE FROM category WHERE id = :id")
    suspend fun delete(id: String)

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

    @Update suspend fun update(account: AccountEntity)

    @Query("SELECT * FROM account WHERE deleted_at IS NULL AND is_archived = 0 ORDER BY sort_order")
    fun observeActive(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM account WHERE id = :id")
    suspend fun get(id: String): AccountEntity?

    @Query("SELECT * FROM account WHERE deleted_at IS NULL ORDER BY is_archived, sort_order, rowid")
    suspend fun allLive(): List<AccountEntity>

    /** Every account including deleted ones: history keeps the name it was logged under. */
    @Query("SELECT * FROM account")
    suspend fun everything(): List<AccountEntity>

    @Query("SELECT COUNT(*) FROM account")
    suspend fun count(): Int
}

@Dao
interface BalanceAnchorDao {
    @Insert suspend fun insert(anchor: BalanceAnchorEntity)

    @Query("SELECT * FROM balance_anchor WHERE account_id = :accountId ORDER BY observed_at DESC, rowid DESC LIMIT 1")
    suspend fun getLatest(accountId: String): BalanceAnchorEntity?

    /** Insertion order supplies the final tie-break for equal observation instants. */
    @Query("SELECT * FROM balance_anchor WHERE account_id = :accountId ORDER BY rowid")
    suspend fun forAccount(accountId: String): List<BalanceAnchorEntity>

    @Query("SELECT COUNT(*) FROM balance_anchor")
    suspend fun count(): Int
}

@Dao
interface BudgetPeriodDao {
    @Insert suspend fun insert(period: BudgetPeriodEntity)

    @Update suspend fun update(period: BudgetPeriodEntity)

    @Query("SELECT * FROM budget_period WHERE deleted_at IS NULL AND starts_on <= :date AND ends_on >= :date LIMIT 1")
    suspend fun covering(date: String): BudgetPeriodEntity?

    @Query("SELECT * FROM budget_period WHERE deleted_at IS NULL ORDER BY starts_on")
    suspend fun all(): List<BudgetPeriodEntity>

    @Query("SELECT * FROM budget_period WHERE id = :id")
    suspend fun get(id: String): BudgetPeriodEntity?

    @Query("SELECT * FROM budget_period WHERE deleted_at IS NULL ORDER BY starts_on")
    fun observeAll(): Flow<List<BudgetPeriodEntity>>

    @Query("SELECT COUNT(*) FROM budget_period")
    suspend fun count(): Int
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

    @Query("SELECT * FROM budget_limit WHERE category_id IN (:categoryIds) AND deleted_at IS NULL")
    abstract suspend fun ofCategories(categoryIds: List<String>): List<BudgetLimitEntity>

    @Query("SELECT COUNT(*) FROM budget_limit")
    abstract suspend fun rowCount(): Int

    @Query(
        "UPDATE budget_limit SET limit_minor = :limit, carried_in_minor = :carried, updated_at = :now, version = version + 1 WHERE id = :id",
    )
    abstract suspend fun setAmounts(id: String, limit: Long, carried: Long, now: String)

    @Query("UPDATE budget_limit SET deleted_at = :now, updated_at = :now, version = version + 1 WHERE id = :id")
    abstract suspend fun softDelete(id: String, now: String)

    @Query("SELECT * FROM budget_limit WHERE budget_period_id = :periodId AND category_id = :categoryId AND deleted_at IS NULL")
    abstract suspend fun find(periodId: String, categoryId: String): BudgetLimitEntity?

    @Update abstract suspend fun update(limit: BudgetLimitEntity)

    /** Limits of this category in periods that ended before [today]: what a category edit must freeze first (ADR-02). */
    @Query(
        """
        SELECT bl.* FROM budget_limit bl JOIN budget_period bp ON bp.id = bl.budget_period_id
        WHERE bl.category_id = :categoryId AND bl.deleted_at IS NULL AND bp.deleted_at IS NULL AND bp.ends_on < :today
        """,
    )
    abstract suspend fun closedForCategory(categoryId: String, today: String): List<BudgetLimitEntity>

    @Query("SELECT * FROM budget_limit WHERE deleted_at IS NULL")
    abstract suspend fun allLive(): List<BudgetLimitEntity>

    @Query("SELECT * FROM budget_limit WHERE budget_period_id IN (:periodIds) AND category_id = :categoryId AND deleted_at IS NULL")
    abstract suspend fun ofCategoryInPeriods(categoryId: String, periodIds: List<String>): List<BudgetLimitEntity>

    /** Merge: re-point a limit at the target category. Same-kind and budgetable by construction, so no validator pass. */
    @Query("UPDATE budget_limit SET category_id = :categoryId, updated_at = :now, version = version + 1 WHERE id = :id")
    abstract suspend fun repoint(id: String, categoryId: String, now: String)
}

data class CategorySpend(val categoryId: String, val spentMinor: Long)

/** Analysis aggregates. [categoryId] is already resolved through `merged_into_category_id`; null means no category. */
data class CategoryAmount(val categoryId: String?, val totalMinor: Long)

data class AccountAmount(val accountId: String?, val expenseMinor: Long, val incomeMinor: Long)

data class DayAmount(val day: String, val totalMinor: Long)

@Dao
interface TxnDao {
    @Insert suspend fun insert(txn: TxnEntity)

    @Insert suspend fun insertAll(txns: List<TxnEntity>)

    @Update suspend fun update(txn: TxnEntity)

    @Query("SELECT * FROM txn WHERE id = :id")
    suspend fun get(id: String): TxnEntity?

    /** The row saved last (by save time): a new entry within minutes of it joins its logging session (LLD 23 §4.1). */
    @Query("SELECT * FROM txn ORDER BY created_at DESC LIMIT 1")
    suspend fun lastCreated(): TxnEntity?

    @Query("SELECT MIN(occurred_on_local) FROM txn WHERE deleted_at IS NULL")
    suspend fun firstLiveDate(): String?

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

    /** [spentByCategory] restricted to one local day: what safe-to-spend shows as spent today. */
    @Query(
        """
        SELECT category_id AS categoryId, SUM(amount_minor) AS spentMinor
        FROM txn
        WHERE budget_period_id = :periodId AND occurred_on_local = :day AND deleted_at IS NULL AND direction = 'out' AND is_excluded = 0
        GROUP BY category_id
        """,
    )
    suspend fun spentOnDayByCategory(periodId: String, day: String): List<CategorySpend>

    /**
     * Analysis: per-category totals of one direction (`out` or `in`) in one period. Transfers have their own direction and never
     * match; excluded-bucket spending is real spending and counts. A merged category rolls into its target (ADR-11).
     */
    @Query(
        """
        SELECT COALESCE(c.merged_into_category_id, t.category_id) AS categoryId, SUM(t.amount_minor) AS totalMinor
        FROM txn t LEFT JOIN category c ON c.id = t.category_id
        WHERE t.budget_period_id = :periodId AND t.deleted_at IS NULL AND t.direction = :direction
        GROUP BY COALESCE(c.merged_into_category_id, t.category_id)
        """,
    )
    suspend fun analysisByCategory(periodId: String, direction: String): List<CategoryAmount>

    /** Analysis: expense and income per account in one period; a null account is its own row (C-28). */
    @Query(
        """
        SELECT account_id AS accountId,
               COALESCE(SUM(CASE WHEN direction = 'out' THEN amount_minor END), 0) AS expenseMinor,
               COALESCE(SUM(CASE WHEN direction = 'in' THEN amount_minor END), 0) AS incomeMinor
        FROM txn
        WHERE budget_period_id = :periodId AND deleted_at IS NULL AND direction IN ('out', 'in')
        GROUP BY account_id
        """,
    )
    suspend fun analysisByAccount(periodId: String): List<AccountAmount>

    /** Analysis: one total per local day that has activity of [direction]. */
    @Query(
        """
        SELECT occurred_on_local AS day, SUM(amount_minor) AS totalMinor
        FROM txn
        WHERE budget_period_id = :periodId AND deleted_at IS NULL AND direction = :direction
        GROUP BY occurred_on_local
        """,
    )
    suspend fun analysisByDay(periodId: String, direction: String): List<DayAmount>

    /** Creation dates of manual transactions, deleted ones included: they drive the streak (S-HO-9, S-HO-13). */
    @Query("SELECT DISTINCT created_on_local FROM txn WHERE source = 'manual' AND direction <> 'transfer' ORDER BY created_on_local")
    suspend fun manualCreatedDates(): List<String>

    @Query("SELECT * FROM txn WHERE account_id = :accountId AND occurred_at > :since AND deleted_at IS NULL")
    suspend fun getSince(accountId: String, since: String): List<TxnEntity>

    @Query("SELECT * FROM txn WHERE account_id = :accountId AND deleted_at IS NULL")
    suspend fun forAccount(accountId: String): List<TxnEntity>

    @Query("SELECT COUNT(*) FROM txn WHERE account_id = :accountId")
    suspend fun accountRowCount(accountId: String): Int

    @Query("SELECT COUNT(*) FROM txn WHERE account_id = :accountId AND deleted_at IS NULL")
    suspend fun liveAccountRowCount(accountId: String): Int

    @Query("SELECT COUNT(*) FROM txn")
    suspend fun count(): Int

    /** The ids of the rows that were created by a save, so a replay of the same UUID can be recognised (C-30). */
    @Query("SELECT COUNT(*) FROM txn WHERE id IN (:ids)")
    suspend fun countIds(ids: List<String>): Int

    @Query(
        """
        SELECT * FROM txn WHERE deleted_at IS NULL AND occurred_on_local BETWEEN :from AND :to
        ORDER BY occurred_on_local DESC, created_at DESC
        """,
    )
    suspend fun between(from: String, to: String): List<TxnEntity>

    /** Spend per category for one period, as a Flow for the budget board. */
    @Query(
        """
        SELECT category_id AS categoryId, SUM(amount_minor) AS spentMinor
        FROM txn
        WHERE budget_period_id = :periodId AND deleted_at IS NULL AND direction = 'out' AND is_excluded = 0
        GROUP BY category_id
        """,
    )
    fun observeSpentByCategory(periodId: String): Flow<List<CategorySpend>>

    /** Every live row of one period, newest first: the Records page (period membership is authoritative, ADR-07). */
    @Query(
        """
        SELECT * FROM txn WHERE budget_period_id = :periodId AND deleted_at IS NULL
        ORDER BY occurred_on_local DESC, created_at DESC, id
        """,
    )
    suspend fun livePeriod(periodId: String): List<TxnEntity>

    /** The distinct local days a manual, non-transfer row was created in this window (the streak's own definition). */
    @Query(
        """
        SELECT DISTINCT created_on_local FROM txn
        WHERE source = 'manual' AND direction <> 'transfer' AND created_on_local BETWEEN :from AND :to
        """,
    )
    suspend fun createdDaysBetween(from: String, to: String): List<String>

    @Query("SELECT COUNT(*) FROM txn WHERE budget_period_id = :periodId")
    suspend fun periodRowCount(periodId: String): Int

    /** Per-category use counts (carried in `spentMinor`), for the + page grid ordering (S-AD-4). */
    @Query("SELECT category_id AS categoryId, COUNT(*) AS spentMinor FROM txn WHERE deleted_at IS NULL AND category_id IS NOT NULL GROUP BY category_id")
    suspend fun usageCounts(): List<CategorySpend>
}

@Dao
interface HabitLogDao {
    @Insert suspend fun insert(row: HabitLogEntity)

    @Query("SELECT * FROM habit_log WHERE user_id = :userId AND local_date = :date")
    suspend fun get(userId: String, date: String): HabitLogEntity?

    @Query("SELECT * FROM habit_log WHERE user_id = :userId AND freeze_used = 1 ORDER BY local_date")
    suspend fun freezeDays(userId: String): List<HabitLogEntity>

    @Update suspend fun update(row: HabitLogEntity)

    @Query("SELECT COUNT(*) FROM habit_log")
    suspend fun count(): Int

    /** Days in a window the user confirmed as "no spend". Logging anything later that day clears the confirmation, so it is a true count. */
    @Query("SELECT COUNT(*) FROM habit_log WHERE local_date BETWEEN :from AND :to AND zero_spend_confirmed = 1")
    suspend fun zeroSpendDaysBetween(from: String, to: String): Int
}

@Dao
interface StreakDao {
    @Insert suspend fun insert(row: StreakEntity)

    @Update suspend fun update(row: StreakEntity)

    @Query("SELECT * FROM streak LIMIT 1")
    suspend fun get(): StreakEntity?

    @Query("SELECT * FROM streak LIMIT 1")
    fun observe(): Flow<StreakEntity?>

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
        ORDER by a.sort_order
        """,
    )
    suspend fun searchIcons(
        q: String,
        kind: String,
    ): List<IconAssetEntity>
}

data class IconRow(val token: String, val packKey: String, val renderer: String, val renderValue: String, val label: String)

@Dao
interface IconDao {
    @Query(
        """
        SELECT a.token AS token, a.pack_key AS packKey, p.renderer AS renderer, a.render_value AS renderValue, a.label AS label
        FROM icon_asset a JOIN icon_pack p ON p.pack_key = a.pack_key
        WHERE a.is_enabled = 1 AND p.is_enabled = 1 AND (p.min_app_build IS NULL OR p.min_app_build <= :appBuild)
          AND (:kind IS NULL OR a.kind_hint IS NULL OR a.kind_hint = :kind)
          AND (:q = '' OR a.label LIKE '%' || :q || '%' OR substr(a.token, instr(a.token, ':') + 1) LIKE '%' || :q || '%' OR EXISTS (
                SELECT 1 FROM icon_asset_keyword k WHERE k.token = a.token AND k.keyword LIKE :q || '%'))
        ORDER by p.sort_order, a.sort_order
        """,
    )
    suspend fun search(
        q: String,
        kind: String?,
        appBuild: Int,
    ): List<IconRow>

    @Query("SELECT hex FROM colour_swatch WHERE is_enabled = 1 ORDER by sort_order")
    suspend fun swatches(): List<String>
}

@Dao
interface TemplateDao {
    @Query("SELECT * FROM category_template WHERE is_active = 1 ORDER by kind, sort_order")
    suspend fun active(): List<app.pennypulse.core.database.entity.CategoryTemplateEntity>
}

/** Wipes user rows only: seed and catalogue tables survive. The explicit exception to soft delete (S-G-10). */
@Dao
interface MaintenanceDao {
    @Query("DELETE FROM habit_log")
    suspend fun clearHabitLog()

    @Query("DELETE FROM streak")
    suspend fun clearStreak()

    @Query("DELETE FROM balance_anchor")
    suspend fun clearBalanceAnchors()

    @Query("DELETE FROM merchant_rule")
    suspend fun clearMerchantRules()

    @Query("DELETE FROM recurring")
    suspend fun clearRecurring()

    @Query("DELETE FROM notification_ledger")
    suspend fun clearNotifications()

    @Query("DELETE FROM txn")
    suspend fun clearTxns()

    @Query("DELETE FROM budget_limit")
    suspend fun clearLimits()

    @Query("DELETE FROM budget_period")
    suspend fun clearPeriods()

    @Query("DELETE FROM category")
    suspend fun clearCategories()

    @Query("DELETE FROM account")
    suspend fun clearAccounts()

    @Query("DELETE FROM profile")
    suspend fun clearProfile()

    // The rule engines' tables (Room v3) hold note keywords and history too, so they go as well.
    @Query("DELETE FROM keyword_category_stat")
    suspend fun clearKeywordCategoryStats()

    @Query("DELETE FROM keyword_amount_stat")
    suspend fun clearKeywordAmountStats()

    @Query("DELETE FROM category_amount_stat")
    suspend fun clearCategoryAmountStats()

    @Query("DELETE FROM mistake_suppression")
    suspend fun clearMistakeSuppressions()

    @Query("DELETE FROM content_shown")
    suspend fun clearContentShown()

    @Query("DELETE FROM threshold_crossing")
    suspend fun clearThresholdCrossings()

    // The review tables (Room v4) hold transcripts, notes and learned words.
    @Query("DELETE FROM proposal")
    suspend fun clearProposals()

    @Query("DELETE FROM proposal_batch")
    suspend fun clearProposalBatches()

    @Query("DELETE FROM learned_preference")
    suspend fun clearLearnedPreferences()

    @Query("DELETE FROM txn_review")
    suspend fun clearTxnReviews()

    // Money that came back for a payment (Room v8).
    @Query("DELETE FROM txn_link")
    suspend fun clearTxnLinks()

    // The schedules of Debt categories (Room v9).
    @Query("DELETE FROM debt_detail")
    suspend fun clearDebtDetails()

    // The user's spending choices (Room v7).
    @Query("DELETE FROM spend_preference")
    suspend fun clearSpendPreferences()

    @Query("DELETE FROM behaviour_label")
    suspend fun clearBehaviourLabels()

    @Query("DELETE FROM behaviour_dismissal")
    suspend fun clearBehaviourDismissals()

    // What Penny has learned (Room v6).
    @Query("DELETE FROM penny_memory")
    suspend fun clearPennyMemory()

    @Query("DELETE FROM penny_advice")
    suspend fun clearPennyAdvice()

    @Transaction
    suspend fun clearAllUserData() {
        clearTxnLinks()
        clearDebtDetails()
        clearSpendPreferences()
        clearBehaviourLabels()
        clearBehaviourDismissals()
        clearPennyMemory()
        clearPennyAdvice()
        clearKeywordCategoryStats()
        clearKeywordAmountStats()
        clearCategoryAmountStats()
        clearMistakeSuppressions()
        clearContentShown()
        clearThresholdCrossings()
        clearProposals()
        clearProposalBatches()
        clearLearnedPreferences()
        clearTxnReviews()
        clearHabitLog()
        clearStreak()
        clearBalanceAnchors()
        clearMerchantRules()
        clearRecurring()
        clearNotifications()
        clearTxns()
        clearLimits()
        clearPeriods()
        clearCategories()
        clearAccounts()
        clearProfile()
    }
}

@Dao
interface Phase2Daos {
    @Insert suspend fun insertRecurring(row: RecurringEntity)

    @Insert suspend fun insertMerchantRule(row: MerchantRuleEntity)

    @Insert suspend fun insertNotification(row: NotificationLedgerEntity)

    @Query("SELECT COUNT(*) FROM recurring")
    suspend fun recurringCount(): Int

    /** Categories with an active recurring payment: their spending is a commitment (LLD 23 §4.3 rule 1). */
    @Query("SELECT DISTINCT category_id FROM recurring WHERE is_active = 1 AND deleted_at IS NULL")
    suspend fun recurringCategoryIds(): List<String>

    @Query("SELECT COUNT(*) FROM merchant_rule")
    suspend fun merchantRuleCount(): Int

    @Query("SELECT COUNT(*) FROM notification_ledger")
    suspend fun notificationCount(): Int
}
