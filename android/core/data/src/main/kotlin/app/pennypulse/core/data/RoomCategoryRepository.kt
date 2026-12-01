package app.pennypulse.core.data

import android.database.sqlite.SQLiteConstraintException
import app.pennypulse.core.data.debt.DebtLimitSync
import app.pennypulse.core.data.debt.RoomDebtStore
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.CategoryEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.category.CategoryDraft
import app.pennypulse.domain.category.CategoryErrorCode
import app.pennypulse.domain.category.CategoryMergePlanner
import app.pennypulse.domain.category.CategoryOrdering
import app.pennypulse.domain.category.CategoryPeer
import app.pennypulse.domain.category.CategoryValidation
import app.pennypulse.domain.category.CategoryValidator
import app.pennypulse.domain.category.LimitMergeOp
import app.pennypulse.domain.category.LimitRef
import app.pennypulse.domain.category.NameNormalizer
import app.pennypulse.domain.debt.DebtChange
import app.pennypulse.domain.debt.DebtInput
import app.pennypulse.domain.debt.DebtSchedule
import app.pennypulse.domain.debt.DebtTypeRules
import app.pennypulse.domain.debt.DebtValidator
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryStats
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.repo.CategoryEdit
import app.pennypulse.domain.repo.CategoryOutcome
import app.pennypulse.domain.repo.CategoryRepository
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.repo.MergeOutcome
import app.pennypulse.domain.repo.MergeSummary
import app.pennypulse.domain.repo.NewCategory
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class RoomCategoryRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) :
    CategoryRepository {
    private val dao get() = db.categoryDao()
    private val debtSync = DebtLimitSync(db, clock, ids)
    private val debts = RoomDebtStore(db, clock, debtSync)
    private val debtSchedule = DebtSchedule(clock)
    private val now: String get() = Instant.now(clock).toDbTime()
    private val today: String get() = LocalDate.now(clock).toString()

    override fun observe(kind: CategoryKind): Flow<List<CategoryWithStats>> =
        combine(dao.observeVisible(kind.dbValue), dao.observeStats(kind.dbValue)) { cats, stats ->
            val byId = stats.associateBy { it.categoryId }
            CategoryOrdering.sorted(
                cats.map { e ->
                    val s = byId[e.id]
                    CategoryWithStats(
                        e.toDomain(),
                        if (s == null || s.txnCount == 0) {
                            CategoryStats.NONE
                        } else {
                            CategoryStats(s.txnCount, Money(s.totalMinor), s.lastOn?.let(LocalDate::parse))
                        },
                    )
                },
            )
        }

    override suspend fun get(id: String): Category? = dao.get(id)?.toDomain()

    override suspend fun create(new: NewCategory, confirmWarning: Boolean): CategoryOutcome = db.serializedTransaction {
        val peers = peers()
        when (val v = CategoryValidator.validate(CategoryDraft(null, new.name, new.kind, new.pinned), peers, confirmWarning)) {
            is CategoryValidation.Error -> return@serializedTransaction CategoryOutcome.Rejected(v)
            is CategoryValidation.Warning -> if (!confirmWarning) return@serializedTransaction CategoryOutcome.NeedsConfirmation(v)
            CategoryValidation.Ok -> Unit
        }
        val isExpense = new.kind == CategoryKind.EXPENSE
        val bucket = if (isExpense) (new.bucket ?: Bucket.NEEDS) else null
        require(bucket != Bucket.EXCLUDED) { "EXCLUDED is never selectable in Phase 1 (S-G-3)" }
        val debt = new.debt.takeIf { bucket == Bucket.DEBT }
        debtProblem(debt)?.let { return@serializedTransaction CategoryOutcome.Rejected(it) }
        val swatches = db.iconDao().swatches()
        val liveCount = dao.allLive().size
        val entity = CategoryEntity(
            id = ids.newId(),
            userId = LocalUser.ID,
            name = new.name.trim(),
            nameNormalized = NameNormalizer.normalize(new.name),
            shortLabel = new.name.trim().substringBefore(' '),
            icon = new.icon,
            // D-15: the colour is stored (NOT NULL) but rendered monochrome in v1.
            colour = swatches.takeIf { it.isNotEmpty() }?.get(liveCount % swatches.size) ?: DEFAULT_COLOUR,
            kind = new.kind.dbValue,
            defaultBucket = bucket?.name,
            // P7 Q12: the dialog no longer asks; a DEBT category starts committed (1), anything else at 3, like the seeds.
            flexibility = if (isExpense) DebtTypeRules.flexibilityFor(bucket!!, new.flexibility ?: DEFAULT_FLEX) else null,
            isPinned = new.pinned,
            sortOrder = dao.maxSortOrder(new.kind.dbValue) + 1,
            createdAt = now,
            updatedAt = now,
        )
        try {
            dao.insert(entity)
        } catch (@Suppress("SwallowedException") e: SQLiteConstraintException) { // lost a race with an identical name: the partial unique index is the backstop
            return@serializedTransaction CategoryOutcome.Rejected(duplicate(new.name, new.kind))
        }
        debt?.let { debts.write(it.toDetail(entity.id, LocalDate.now(clock))) }
        CategoryOutcome.Saved(entity.toDomain())
    }

    override suspend fun update(id: String, edit: CategoryEdit, confirmWarning: Boolean): CategoryOutcome = db.serializedTransaction {
        val current = dao.get(id) ?: return@serializedTransaction notFound()
        val kind = CategoryKind.valueOf(current.kind.uppercase())
        when (val v = CategoryValidator.validate(CategoryDraft(id, edit.name, kind, edit.pinned), peers(), confirmWarning)) {
            is CategoryValidation.Error -> return@serializedTransaction CategoryOutcome.Rejected(v)
            is CategoryValidation.Warning -> if (!confirmWarning) return@serializedTransaction CategoryOutcome.NeedsConfirmation(v)
            CategoryValidation.Ok -> Unit
        }
        val isExpense = kind == CategoryKind.EXPENSE
        val newBucket = if (isExpense) (edit.bucket ?: Bucket.parse(current.defaultBucket!!)) else null
        if (newBucket != null && newBucket.name != current.defaultBucket) {
            val live = dao.liveLimitCount(id, today) > 0
            (CategoryValidator.validateBucketChange(newBucket, live) as? CategoryValidation.Error)?.let {
                return@serializedTransaction CategoryOutcome.Rejected(it)
            }
        }
        // P18, DT-C9: becoming Debt needs its details; leaving Debt needs a flexibility and drops the schedule.
        val change = if (newBucket != null) DebtTypeRules.change(current.defaultBucket?.let(Bucket::parse), newBucket) else DebtChange.NONE
        val debt = edit.debt.takeIf { newBucket == Bucket.DEBT }
        debtGate(change, debt, edit.flexibility)?.let { return@serializedTransaction CategoryOutcome.Rejected(it) }
        // ADR-02: a limit's flexibility and bucket come from its category unless frozen. Freeze every closed period first,
        // so this edit changes the current and future periods only.
        val newFlexibility = if (isExpense) DebtTypeRules.flexibilityFor(newBucket!!, edit.flexibility ?: current.flexibility) else null
        if (isExpense && (newFlexibility != current.flexibility || newBucket?.name != current.defaultBucket)) {
            ClosedPeriodFreezer.freeze(db, current, today, now)
        }
        val renamed = NameNormalizer.normalize(edit.name) != current.nameNormalized
        val updated = current.copy(
            name = edit.name.trim(),
            nameNormalized = NameNormalizer.normalize(edit.name),
            shortLabel = if (renamed) edit.name.trim().substringBefore(' ') else current.shortLabel,
            icon = edit.icon,
            defaultBucket = newBucket?.name,
            flexibility = newFlexibility,
            isPinned = edit.pinned,
            updatedAt = now,
            version = current.version + 1,
        )
        try {
            dao.update(updated)
        } catch (@Suppress("SwallowedException") e: SQLiteConstraintException) {
            return@serializedTransaction CategoryOutcome.Rejected(duplicate(edit.name, kind))
        }
        if (change == DebtChange.DROPS_DETAILS) {
            debts.delete(id)
            clearOpenOverrides(id)
        }
        debt?.let { debts.write(it.toDetail(id, LocalDate.now(clock))) }
        // C-21: history is rewritten only when the user opted in; otherwise every transaction keeps the bucket it was saved with.
        if (edit.applyBucketToPast && newBucket != null && newBucket.name != current.defaultBucket) {
            dao.rebucketTransactions(id, newBucket.name, now)
        }
        CategoryOutcome.Saved(updated.toDomain())
    }

    private suspend fun hasSchedule(id: String) = db.debtDao().find(id)?.let { it.deletedAt == null } == true

    /** DT-C9: what a type change still needs, as a rejection; null when it may go ahead. */
    private fun debtGate(
        change: DebtChange,
        debt: DebtInput?,
        flexibility: Int?,
    ): CategoryValidation.Error? =
        when {
            change == DebtChange.NEEDS_DETAILS && debt == null -> CategoryValidation.Error(CategoryErrorCode.DEBT_DETAILS_INVALID, "debt_details_required")
            DebtTypeRules.needsFlexibilityChoice(
                change,
                flexibility,
            ) -> CategoryValidation.Error(CategoryErrorCode.FLEXIBILITY_REQUIRED, "flexibility_required")
            else -> debtProblem(debt)
        }

    /** The first problem with a Debt category's details, as a rejection; null when they are fine or absent. */
    private fun debtProblem(debt: DebtInput?): CategoryValidation.Error? {
        debt ?: return null
        val problems = DebtValidator.validate(debt.toDetail("new", LocalDate.now(clock)), debtSchedule)
        return problems.takeIf { it.isNotEmpty() }
            ?.let { CategoryValidation.Error(CategoryErrorCode.DEBT_DETAILS_INVALID, it.joinToString(",") { p -> "${p.field.name.lowercase()}:${p.code}" }) }
    }

    /** DT-C9: limits of a category that left Debt no longer carry the committed 1, from the current period on. Closed ones were frozen. */
    private suspend fun clearOpenOverrides(id: String) {
        val open = db.budgetPeriodDao().all().filter { !LocalDate.parse(it.endsOn).isBefore(LocalDate.now(clock)) }.map { it.id }
        if (open.isEmpty()) return
        db.budgetLimitDao().ofCategoryInPeriods(id, open).forEach {
            db.budgetLimitDao().update(it.copy(flexibilityOverride = null, updatedAt = now, version = it.version + 1))
        }
    }

    override suspend fun archive(id: String): CategoryOutcome = db.serializedTransaction {
        val c = dao.get(id) ?: return@serializedTransaction notFound()
        // C-20: a live limit stays; the Budget page renders it read-only and removable.
        // An archived category leaves the entry grid, so it also gives up its pin slot (max 4 per kind).
        val updated = c.copy(isArchived = true, archivedAt = now, isPinned = false, updatedAt = now, version = c.version + 1)
        dao.update(updated)
        // P18: archiving a debt stops its derived limits from the current period on (a loan paid off early); past periods are untouched.
        if (hasSchedule(id)) debtSync.stop(id)
        CategoryOutcome.Saved(updated.toDomain())
    }

    override suspend fun restore(id: String): CategoryOutcome = db.serializedTransaction {
        val c = dao.get(id) ?: return@serializedTransaction notFound()
        val kind = CategoryKind.valueOf(c.kind.uppercase())
        // C-17: a name created while this one was archived would now collide with it.
        val clash = peers().any { it.id != id && it.kind == kind && !it.archived && NameNormalizer.normalize(it.name) == c.nameNormalized }
        if (clash) return@serializedTransaction CategoryOutcome.Rejected(duplicate(c.name, kind))
        val updated = c.copy(isArchived = false, archivedAt = null, updatedAt = now, version = c.version + 1)
        dao.update(updated)
        if (hasSchedule(id)) debtSync.syncAll()
        CategoryOutcome.Saved(updated.toDomain())
    }

    override suspend fun transactionCount(id: String): Int = dao.liveTxnCount(id)

    override suspend fun merge(sourceId: String, targetId: String): MergeOutcome = db.serializedTransaction {
        val source = dao.get(sourceId)
        val target = dao.get(targetId)
        when {
            source == null || target == null -> return@serializedTransaction MergeOutcome.Rejected(
                CategoryErrorCode.VALIDATION_ERROR,
                "Category not found.",
            )
            hasSchedule(sourceId) || hasSchedule(targetId) -> return@serializedTransaction MergeOutcome.Rejected(
                CategoryErrorCode.DEBT_CANNOT_MERGE,
                "archive_instead",
            )
            sourceId == targetId -> return@serializedTransaction MergeOutcome.Rejected(
                CategoryErrorCode.VALIDATION_ERROR,
                "A category cannot merge into itself.",
            )
            source.kind != target.kind -> return@serializedTransaction MergeOutcome.Rejected(
                CategoryErrorCode.VALIDATION_ERROR,
                "Merge within the same kind only.",
            )
            target.isArchived -> return@serializedTransaction MergeOutcome.Rejected(
                CategoryErrorCode.VALIDATION_ERROR,
                "Pick an active category to merge into.",
            )
        }
        val stamp = now
        val limits = db.budgetLimitDao().ofCategories(listOf(sourceId, targetId))
        val ops = CategoryMergePlanner.plan(
            sourceId,
            targetId,
            limits.map {
                LimitRef(it.id, it.budgetPeriodId, it.categoryId, it.limitMinor, it.carriedInMinor)
            },
        )
        var summed = 0
        var moved = 0
        // Limits first: summing retires the source row (soft delete) before the partial unique index would see two.
        for (op in ops) {
            when (op) {
                is LimitMergeOp.SumInto -> {
                    db.budgetLimitDao().setAmounts(op.targetLimitId, op.newLimitMinor, op.newCarriedInMinor, stamp)
                    db.budgetLimitDao().softDelete(op.sourceLimitId, stamp)
                    summed++
                }
                is LimitMergeOp.MoveToTarget -> {
                    db.budgetLimitDao().repoint(op.limitId, targetId, stamp)
                    moved++
                }
            }
        }
        val txns = dao.moveTransactions(sourceId, targetId, stamp)
        dao.moveMerchantRules(sourceId, targetId)
        dao.moveRecurring(sourceId, targetId, stamp)
        // ADR-11: a tombstone, never a deletion, so every historic foreign key survives and the merge is auditable.
        dao.update(
            source.copy(
                mergedIntoCategoryId = targetId,
                isArchived = true,
                archivedAt = stamp,
                isPinned = false,
                updatedAt = stamp,
                version =
                source.version + 1,
            ),
        )
        MergeOutcome.Merged(MergeSummary(txns, summed, moved))
    }

    override suspend fun hardDelete(id: String): CategoryOutcome = db.serializedTransaction {
        val c = dao.get(id) ?: return@serializedTransaction notFound()
        val check = CategoryValidator.canHardDelete(dao.txnRowCount(id), dao.limitRowCount(id), c.isSystem)
        if (check is CategoryValidation.Error) return@serializedTransaction CategoryOutcome.Rejected(check)
        db.debtDao().hardDelete(id)
        dao.delete(id)
        CategoryOutcome.Saved(c.toDomain())
    }

    private suspend fun peers(): List<CategoryPeer> = dao.allLive().map {
        CategoryPeer(it.id, it.name, CategoryKind.valueOf(it.kind.uppercase()), it.isArchived, it.isPinned)
    }

    private fun duplicate(name: String, kind: CategoryKind) = CategoryValidation.Error(
        CategoryErrorCode.DUPLICATE_CATEGORY_NAME,
        "A ${kind.name.lowercase()} category called “${name.trim()}” already exists. This one cannot be overridden.",
    )

    private fun notFound() = CategoryOutcome.Rejected(CategoryValidation.Error(CategoryErrorCode.VALIDATION_ERROR, "Category not found."))

    private companion object {
        const val DEFAULT_COLOUR = "#889096"
        const val DEFAULT_FLEX = 3
    }
}

internal val CategoryKind.dbValue: String get() = name.lowercase()
