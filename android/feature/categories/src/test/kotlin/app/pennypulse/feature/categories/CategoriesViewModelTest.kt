package app.pennypulse.feature.categories

import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.categories.ArchiveCategoryAction
import app.pennypulse.core.actions.categories.CreateCategoryAction
import app.pennypulse.core.actions.categories.DeleteCategoryAction
import app.pennypulse.core.actions.categories.MergeCategoriesAction
import app.pennypulse.core.actions.categories.RenameCategoryAction
import app.pennypulse.core.actions.categories.RestoreCategoryAction
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.DevIcons
import app.pennypulse.domain.category.CategoryDraft
import app.pennypulse.domain.category.CategoryErrorCode
import app.pennypulse.domain.category.CategoryOrdering
import app.pennypulse.domain.category.CategoryPeer
import app.pennypulse.domain.category.CategoryValidation
import app.pennypulse.domain.category.CategoryValidator
import app.pennypulse.domain.category.NameNormalizer
import app.pennypulse.domain.debt.DebtDetail
import app.pennypulse.domain.debt.DebtPosition
import app.pennypulse.domain.debt.DebtStore
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryStats
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.repo.CategoryEdit
import app.pennypulse.domain.repo.CategoryOutcome
import app.pennypulse.domain.repo.CategoryRepository
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.IconChoice
import app.pennypulse.domain.repo.MergeOutcome
import app.pennypulse.domain.repo.MergeSummary
import app.pennypulse.domain.repo.NewCategory
import app.pennypulse.domain.result.PennyResult
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** No Debt schedules: these tests are about the category rules, not the schedule. */
private object NoDebts : DebtStore {
    override fun observe(): Flow<List<DebtPosition>> = MutableStateFlow(emptyList())

    override suspend fun load(): List<DebtPosition> = emptyList()

    override suspend fun find(categoryId: String): DebtPosition? = null

    override suspend fun save(detail: DebtDetail): PennyResult<Unit> = PennyResult.Ok(Unit)

    override suspend fun remove(categoryId: String) = Unit
}

/** An in-memory repository that runs the real domain validators, so the ViewModel is tested against true rules. */
private class FakeCategoryRepo(initial: List<CategoryWithStats>) : CategoryRepository {
    val all = MutableStateFlow(initial)
    var txnCount = 12
    private var next = 0

    private fun peers() = all.value.map {
        CategoryPeer(it.category.id, it.category.name, it.category.kind, it.category.archived, it.category.pinned)
    }

    override fun observe(kind: CategoryKind): Flow<List<CategoryWithStats>> = all.map { l ->
        CategoryOrdering.sorted(
            l.filter {
                it.category.kind ==
                    kind
            },
        )
    }

    override suspend fun get(id: String) = all.value.firstOrNull { it.category.id == id }?.category

    override suspend fun create(new: NewCategory, confirmWarning: Boolean): CategoryOutcome {
        when (val v = CategoryValidator.validate(CategoryDraft(null, new.name, new.kind, new.pinned), peers(), confirmWarning)) {
            is CategoryValidation.Error -> return CategoryOutcome.Rejected(v)
            is CategoryValidation.Warning -> if (!confirmWarning) return CategoryOutcome.NeedsConfirmation(v)
            CategoryValidation.Ok -> Unit
        }
        val c =
            Category("new-${++next}", new.name.trim(), null, new.icon, "#889096", new.kind, new.bucket, new.flexibility, new.pinned, false, false)
        all.value = all.value + CategoryWithStats(c, CategoryStats.NONE)
        return CategoryOutcome.Saved(c)
    }

    override suspend fun update(id: String, edit: CategoryEdit, confirmWarning: Boolean): CategoryOutcome {
        val cur = get(id) ?: error("missing")
        when (val v = CategoryValidator.validate(CategoryDraft(id, edit.name, cur.kind, edit.pinned), peers(), confirmWarning)) {
            is CategoryValidation.Error -> return CategoryOutcome.Rejected(v)
            is CategoryValidation.Warning -> if (!confirmWarning) return CategoryOutcome.NeedsConfirmation(v)
            CategoryValidation.Ok -> Unit
        }
        val c = cur.copy(
            name = edit.name.trim(),
            icon = edit.icon,
            bucket = edit.bucket,
            flexibility = edit.flexibility,
            pinned = edit.pinned,
        )
        all.value = all.value.map { if (it.category.id == id) it.copy(category = c) else it }
        lastEdit = edit
        return CategoryOutcome.Saved(c)
    }

    var lastEdit: CategoryEdit? = null

    override suspend fun archive(id: String): CategoryOutcome = toggleArchive(id, true)

    override suspend fun restore(id: String): CategoryOutcome = toggleArchive(id, false)

    private fun toggleArchive(id: String, archived: Boolean): CategoryOutcome {
        val cur = all.value.first { it.category.id == id }.category
        val c = cur.copy(archived = archived, pinned = if (archived) false else cur.pinned)
        all.value = all.value.map { if (it.category.id == id) it.copy(category = c) else it }
        return CategoryOutcome.Saved(c)
    }

    override suspend fun transactionCount(id: String) = txnCount

    override suspend fun merge(sourceId: String, targetId: String): MergeOutcome {
        all.value =
            all.value.map {
                if (it.category.id ==
                    sourceId
                ) {
                    it.copy(category = it.category.copy(archived = true, mergedIntoCategoryId = targetId))
                } else {
                    it
                }
            }
        return MergeOutcome.Merged(MergeSummary(txnCount, 0, 0))
    }

    override suspend fun hardDelete(id: String): CategoryOutcome {
        val c = get(id) ?: error("missing")
        val check = CategoryValidator.canHardDelete(txnCount, 0, c.system)
        if (check is CategoryValidation.Error) return CategoryOutcome.Rejected(check)
        all.value = all.value.filter { it.category.id != id }
        return CategoryOutcome.Saved(c)
    }
}

private class FakeIcons : IconCatalogRepository {
    var lastQuery: String? = null
    override suspend fun search(query: String, kind: CategoryKind?): List<IconChoice> {
        lastQuery = query
        return DevIcons.choices.filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
    }

    override suspend fun all() = DevIcons.choices
}

private val texts = CategoryTexts(
    created = "Category created", updated = "Category updated", archived = "Archived", restored = "Restored",
    deleted = "Category deleted", deletedSub = "It held no transactions",
    archivedSub = { "$it · history and past periods keep it" }, merged = { "$it transactions moved" }, mergedSub = { a, b -> "$a → $b" },
    nearDuplicate = {
        "Very close to “$it”."
    }, archivedCollision = { "An archived category is also called “$it”." }, rebucketed = "past transactions re-bucketed",
)

@OptIn(ExperimentalCoroutinesApi::class)
class CategoriesViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var repo: FakeCategoryRepo
    private lateinit var icons: FakeIcons

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        repo = FakeCategoryRepo(DevData.expenseCategories + DevData.incomeCategories)
        icons = FakeIcons()
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private val clock: java.time.Clock = java.time.Clock.fixed(java.time.Instant.parse("2026-08-11T06:30:00Z"), java.time.ZoneId.of("Asia/Kolkata"))

    private fun vm(): CategoriesViewModel {
        val writes = setOf(
            CreateCategoryAction(repo),
            RenameCategoryAction(repo),
            ArchiveCategoryAction(repo),
            RestoreCategoryAction(repo),
            DeleteCategoryAction(repo),
            MergeCategoriesAction(repo),
        )
        return CategoriesViewModel(
            repo,
            ActionExecutor(
                SetActionCatalog(writes),
                PolicyEngine {
                    GateDecision.Allowed
                },
                NoReviewSink,
            ),
            icons,
            NoDebts,
            clock,
        ).also {
            it.texts =
                texts
        }
    }

    private suspend fun CategoriesViewModel.collectState(block: suspend (CategoriesViewModel) -> Unit) {
        val scope = kotlinx.coroutines.CoroutineScope(dispatcher)
        val job = scope.launch { state.collect { } }
        try {
            block(this)
        } finally {
            job.cancel()
        }
    }

    private fun CategoriesViewModel.item(key: String) = state.value.items.first { it.category.templateKey == key }

    @Test fun listsTwelveActiveExpenseCategoriesAndTheCountsHeader() = runTest(dispatcher) {
        vm().collectState { v ->
            assertEquals(12, v.state.value.items.size)
            assertEquals(12 to 0, v.state.value.counts)
        }
    }

    @Test fun switchingToIncomeShowsOnlyIncomeCategories() = runTest(dispatcher) {
        vm().collectState { v ->
            v.selectKind(CategoryKind.INCOME)
            assertTrue(v.state.value.items.all { it.category.kind == CategoryKind.INCOME })
            assertEquals(4, v.state.value.items.size)
        }
    }

    @Test fun newCategoryFormStartsOnTheCurrentTab() = runTest(dispatcher) {
        vm().collectState { v ->
            v.selectKind(CategoryKind.INCOME)
            v.openNew()
            val f = assertNotNull(v.state.value.form)
            assertEquals(CategoryKind.INCOME, f.kind)
            assertFalse(f.isEditing)
            assertFalse(f.isExpense)
        }
    }

    @Test fun openingTheFormLoadsTheIconPicker() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openNew()
            assertTrue(v.state.value.iconChoices.isNotEmpty())
            v.searchIcons("food")
            assertEquals("food", icons.lastQuery)
            assertTrue(v.state.value.iconChoices.all { it.label.contains("food", ignoreCase = true) })
        }
    }

    @Test fun savingANewCategoryClosesTheSheetToastsAndHandsBackItsId() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openNew()
            v.setName("Weekend trips")
            v.setBucket(Bucket.WANTS)
            v.save()
            assertEquals(null, v.state.value.form)
            val t = v.effectFlow.first()
            assertIs<CategoriesEffect.Toast>(t)
            assertEquals("Category created", t.title)
            assertTrue(v.state.value.items.any { it.category.name == "Weekend trips" })
        }
    }

    @Test fun createdEffectCarriesTheNewCategoryIdForThePlusPage() = runTest(dispatcher) {
        vm().collectState { v ->
            val effects = mutableListOf<CategoriesEffect>()
            val job = kotlinx.coroutines.CoroutineScope(dispatcher).launch { v.effectFlow.collect { effects += it } }
            v.openNew()
            v.setName("Pets")
            v.save()
            job.cancel()
            assertTrue(effects.any { it is CategoriesEffect.Created })
        }
    }

    // S-CA-6: validation states
    @Test fun emptyNameShowsValidationErrorAndKeepsTheSheetOpen() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openNew()
            v.save()
            val e = assertNotNull(v.state.value.form?.error)
            assertEquals("VALIDATION_ERROR", e.code)
            assertFalse(e.soft)
        }
    }

    @Test fun exactDuplicateIsAHardErrorWithoutAddAnyway() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openNew()
            v.setName("  FOOD ")
            v.save()
            val e = assertNotNull(v.state.value.form?.error)
            assertEquals("DUPLICATE_CATEGORY_NAME", e.code)
            assertFalse(e.soft)
        }
    }

    @Test fun nearDuplicateIsASoftWarningAndAddAnywaySavesIt() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openNew()
            v.setName("Grocery")
            v.save()
            val e = assertNotNull(v.state.value.form?.error)
            assertEquals("NEAR_DUPLICATE_CATEGORY", e.code)
            assertTrue(e.soft)
            assertTrue(e.message.contains("Groceries"))
            v.save(confirmWarning = true)
            assertEquals(null, v.state.value.form)
            assertTrue(v.state.value.items.any { it.category.name == "Grocery" })
        }
    }

    @Test fun editingTheFormClearsThePreviousError() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openNew()
            v.save()
            assertNotNull(v.state.value.form?.error)
            v.setName("Fresh")
            assertEquals(null, v.state.value.form?.error)
        }
    }

    @Test fun fifthPinIsRejectedWithPinLimitReached() = runTest(dispatcher) {
        vm().collectState { v ->
            listOf("Alpha", "Bravo").forEach { n ->
                v.openNew()
                v.setName(n)
                v.togglePin()
                v.save()
            }
            v.openNew()
            v.setName("Charlie")
            v.togglePin()
            v.save()
            assertEquals("PIN_LIMIT_REACHED", v.state.value.form?.error?.code)
        }
    }

    // S-CA-5: the rewrite-history card
    @Test fun applyPastCardAppearsOnlyWhenAnExistingCategorysBucketChanged() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openEdit(v.item("food"))
            assertFalse(v.state.value.form!!.showApplyPast)
            v.setBucket(Bucket.NEEDS)
            assertTrue(v.state.value.form!!.showApplyPast)
            assertFalse(v.state.value.form!!.applyToPast) // off by default
            v.setBucket(Bucket.WANTS)
            assertFalse(v.state.value.form!!.showApplyPast)
        }
    }

    @Test fun applyPastIsNeverOfferedForANewCategory() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openNew()
            v.setBucket(Bucket.WANTS)
            assertFalse(v.state.value.form!!.showApplyPast)
        }
    }

    @Test fun rewritePastIsSentOnlyWhenTheUserTurnedItOn() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openEdit(v.item("food"))
            v.setBucket(Bucket.NEEDS)
            v.save()
            assertEquals(false, repo.lastEdit?.applyBucketToPast)
            v.openEdit(v.item("shopping"))
            v.setBucket(Bucket.NEEDS)
            v.toggleApplyPast()
            v.save()
            assertEquals(true, repo.lastEdit?.applyBucketToPast)
        }
    }

    @Test fun incomeFormsHaveNoBucketOrFlexibilitySections() = runTest(dispatcher) {
        vm().collectState { v ->
            v.selectKind(CategoryKind.INCOME)
            v.openEdit(v.item("salary"))
            assertFalse(v.state.value.form!!.isExpense)
        }
    }

    // archive / restore (S-CA-8) and C-23
    @Test fun archiveToastsAndMovesTheRowBelowTheActiveOnes() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openEdit(v.item("food"))
            v.archiveOrRestore()
            assertEquals("Archived", (v.effectFlow.first() as CategoriesEffect.Toast).title)
            assertTrue(v.state.value.items.last().category.archived)
            assertEquals(11 to 1, v.state.value.counts)
        }
    }

    @Test fun restoreIsOfferedForAnArchivedCategory() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openEdit(v.item("food"))
            v.archiveOrRestore()
            v.openEdit(v.item("food"))
            assertTrue(v.state.value.form!!.archived)
            v.archiveOrRestore()
            assertEquals(12 to 0, v.state.value.counts)
        }
    }

    @Test fun archivingTheLastActiveCategoryOfAKindProducesTheEmptyState() = runTest(dispatcher) {
        vm().collectState { v ->
            v.selectKind(CategoryKind.INCOME)
            v.state.value.items.toList().forEach {
                v.openEdit(it)
                v.archiveOrRestore()
            }
            assertTrue(v.state.value.emptyOfActive)
            assertEquals(4, v.state.value.items.size)
        }
    }

    // merge (S-CA-9)
    @Test fun mergeSheetListsSameKindActiveTargetsAndCountsTheTransactions() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openEdit(v.item("food"))
            v.openMerge()
            val m = assertNotNull(v.state.value.merge)
            assertEquals(12, m.transactionCount)
            assertEquals(11, m.targets.size)
            assertTrue(m.targets.none { it.id == m.source.id } && m.targets.all { it.kind == CategoryKind.EXPENSE && !it.archived })
            assertEquals(null, m.targetId)
        }
    }

    @Test fun mergeNeedsATargetThenMovesAndToasts() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openEdit(v.item("food"))
            v.openMerge()
            v.confirmMerge() // no target chosen: nothing happens
            assertNotNull(v.state.value.merge)
            v.pickMergeTarget("c-groceries")
            v.confirmMerge()
            assertEquals(null, v.state.value.merge)
            val t = v.effectFlow.first() as CategoriesEffect.Toast
            assertEquals("12 transactions moved", t.title)
            assertEquals("Food → Groceries", t.subtitle)
            assertTrue(v.item("food").category.archived) // tombstone, not deleted
        }
    }

    @Test fun mergeSheetCanBeDismissedWithoutChangingAnything() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openEdit(v.item("food"))
            v.openMerge()
            v.closeMerge()
            assertEquals(null, v.state.value.merge)
            assertFalse(v.item("food").category.archived)
        }
    }

    // hard delete (S-CA-10)
    @Test fun hardDeleteOfACategoryWithTransactionsShowsCategoryNotEmpty() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openEdit(v.item("food"))
            v.askDelete()
            v.hardDelete()
            val e = assertNotNull(v.state.value.form?.error)
            assertFalse(v.state.value.form!!.confirmDelete, "a refused delete closes the question so its words show on the form")
            assertEquals("CATEGORY_NOT_EMPTY", e.code)
            assertTrue(e.message.startsWith("12 transactions"))
        }
    }

    @Test fun hardDeleteOfAnUnusedCategoryWorks() = runTest(dispatcher) {
        vm().collectState { v ->
            repo.txnCount = 0
            v.openEdit(v.item("education"))
            v.askDelete()
            v.hardDelete()
            assertEquals(null, v.state.value.form)
            assertTrue(v.state.value.items.none { it.category.templateKey == "education" })
        }
    }

    @Test fun hardDeleteOfASystemCategoryIsRefusedEvenWhenUnused() = runTest(dispatcher) {
        vm().collectState { v ->
            repo.txnCount = 0
            v.openEdit(v.item("other"))
            v.askDelete()
            v.hardDelete()
            assertEquals(CategoryErrorCode.SYSTEM_CATEGORY.name, v.state.value.form?.error?.code)
        }
    }

    /** Udit, 17 Nov 2026: deleting asks first, like an entry does. The trash button only asks; "No" changes nothing. */
    @Test fun theTrashButtonOnlyAsksAndNoDeletesNothing() = runTest(dispatcher) {
        vm().collectState { v ->
            repo.txnCount = 0
            v.openEdit(v.item("education"))
            assertFalse(v.state.value.form!!.confirmDelete)
            v.askDelete()
            assertTrue(v.state.value.form!!.confirmDelete)
            assertTrue(v.state.value.items.any { it.category.templateKey == "education" }, "asking deletes nothing")
            v.keepCategory()
            assertFalse(v.state.value.form!!.confirmDelete)
            assertTrue(v.state.value.items.any { it.category.templateKey == "education" }, "No deletes nothing")
        }
    }

    @Test fun deletingWithoutAskingDoesNothing() = runTest(dispatcher) {
        vm().collectState { v ->
            repo.txnCount = 0
            v.openEdit(v.item("education"))
            v.hardDelete()
            assertTrue(v.state.value.items.any { it.category.templateKey == "education" })
            assertNull(v.state.value.form!!.error)
        }
    }

    @Test fun anAddCategoryFormHasNothingToDelete() = runTest(dispatcher) {
        vm().collectState { v ->
            v.openNew()
            v.askDelete()
            assertFalse(v.state.value.form!!.confirmDelete)
        }
    }

    @Test fun nameNormalisationUsedByTheFakeMatchesTheDomainOne() {
        assertEquals("food", NameNormalizer.normalize(" Food "))
    }
}
