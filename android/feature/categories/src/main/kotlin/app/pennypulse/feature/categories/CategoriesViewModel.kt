package app.pennypulse.feature.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.categories.ArchiveCategoryAction
import app.pennypulse.core.actions.categories.CreateCategoryAction
import app.pennypulse.core.actions.categories.CreateCategoryInput
import app.pennypulse.core.actions.categories.DeleteCategoryAction
import app.pennypulse.core.actions.categories.MergeCategoriesAction
import app.pennypulse.core.actions.categories.MergeCategoriesInput
import app.pennypulse.core.actions.categories.RenameCategoryAction
import app.pennypulse.core.actions.categories.RestoreCategoryAction
import app.pennypulse.core.actions.categories.UpdateCategoryInput
import app.pennypulse.domain.category.CategoryOrdering
import app.pennypulse.domain.category.CategoryValidation
import app.pennypulse.domain.category.CategoryWarningCode
import app.pennypulse.domain.debt.CardBillHint
import app.pennypulse.domain.debt.DebtDetail
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtProblem
import app.pennypulse.domain.debt.DebtSchedule
import app.pennypulse.domain.debt.DebtStore
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.debt.DebtTypeRules
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.repo.CategoryEdit
import app.pennypulse.domain.repo.CategoryOutcome
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.IconChoice
import app.pennypulse.domain.repo.MergeOutcome
import app.pennypulse.domain.repo.NewCategory
import app.pennypulse.domain.result.getOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A validation message in the sheet. [soft] ones offer "Add anyway" (S-CA-6). */
data class FormError(val code: String, val message: String, val soft: Boolean)

data class CategoryForm(
    val id: String?,
    val kind: CategoryKind,
    val name: String = "",
    val icon: String = "tabler:dots",
    val bucket: Bucket = Bucket.NEEDS,
    val pinned: Boolean = false,
    val applyToPast: Boolean = false,
    val originalBucket: Bucket? = null,
    /** P18: the debt fields, used while [bucket] is Debt. */
    val debt: DebtDraft = DebtDraft(),
    /** The user has tried to save, so debt fields show what is missing. */
    val tried: Boolean = false,
    /** Leaving Debt: the flexibility the user must choose (DT-C9). Null until they do. */
    val flexibility: Int? = null,
    val system: Boolean = false,
    val archived: Boolean = false,
    val iconQuery: String = "",
    val error: FormError? = null,
    /** "Delete this category?" is showing; [CategoriesViewModel.hardDelete] only runs while it is. */
    val confirmDelete: Boolean = false,
) {
    val isEditing: Boolean get() = id != null
    val isExpense: Boolean get() = kind == CategoryKind.EXPENSE

    val isDebt: Boolean get() = isExpense && bucket == Bucket.DEBT

    /** DT-C9: a category that was Debt and no longer is must be given a flexibility. */
    val leavesDebt: Boolean get() = isEditing && originalBucket == Bucket.DEBT && bucket != Bucket.DEBT

    /** The "rewrite past?" card appears only when an existing category's bucket changed (S-CA-5). */
    val showApplyPast: Boolean get() = isEditing && isExpense && originalBucket != null && bucket != originalBucket
}

data class MergeForm(val source: Category, val transactionCount: Int, val targets: List<Category>, val targetId: String? = null)

data class CategoriesUiState(
    val kind: CategoryKind = CategoryKind.EXPENSE,
    val items: List<CategoryWithStats> = emptyList(),
    val loaded: Boolean = false,
    val form: CategoryForm? = null,
    val merge: MergeForm? = null,
    val iconChoices: List<IconChoice> = emptyList(),
    /** Each Debt category's schedule, for the list's second line ("Debt · EMI · 14 left"). */
    val debts: Map<String, DebtDetail> = emptyMap(),
    /** P18: what the form's debt fields show: the live "Last EMI" month, what is missing, today for the date picker, the card-bill hint. */
    val lastEmi: YearMonth? = null,
    val debtProblems: List<DebtProblem> = emptyList(),
    val today: LocalDate = LocalDate.EPOCH,
    val cardHint: Boolean = false,
    /** Months left per EMI, counted from today, for the list. */
    val emisLeft: Map<String, Int> = emptyMap(),
) {
    val counts: Pair<Int, Int> get() = CategoryOrdering.counts(items)

    /** C-23: nothing active of this kind. */
    val emptyOfActive: Boolean get() = loaded && CategoryOrdering.isEmptyOfActive(items)
}

sealed interface CategoriesEffect {
    data class Toast(val title: String, val subtitle: String?) : CategoriesEffect

    /** A category was created from the + page's picker or the Budgets page: hand its id back (S-CA-4). */
    data class Created(val categoryId: String) : CategoriesEffect
}

/** Strings the ViewModel needs; supplied by the screen from resources so the ViewModel stays Android-free. */
data class CategoryTexts(
    val created: String,
    val updated: String,
    val archived: String,
    val restored: String,
    val deleted: String,
    val deletedSub: String,
    val archivedSub: (String) -> String,
    val merged: (Int) -> String,
    val mergedSub: (String, String) -> String,
    val nearDuplicate: (String) -> String,
    val archivedCollision: (String) -> String,
    val rebucketed: String,
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class CategoriesViewModel @Inject constructor(
    private val repo: CategoryReader,
    private val actions: ActionExecutor,
    private val icons: IconCatalogRepository,
    private val debtStore: DebtStore,
    private val clock: Clock,
) : ViewModel() {
    private val schedule = DebtSchedule(clock)
    private val kind = MutableStateFlow(CategoryKind.EXPENSE)
    private val form = MutableStateFlow<CategoryForm?>(null)
    private val merge = MutableStateFlow<MergeForm?>(null)
    private val iconChoices = MutableStateFlow<List<IconChoice>>(emptyList())
    private val effects = Channel<CategoriesEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()
    var texts: CategoryTexts? = null

    val state: StateFlow<CategoriesUiState> = combine(
        kind,
        kind.flatMapLatest { repo.observe(it) },
        form,
        merge,
        combine(iconChoices, debtStore.observe()) { ic, d -> ic to d },
    ) { k, items, f, m, (ic, d) ->
        val today = LocalDate.now(clock)
        val details = d.associate { it.detail.categoryId to it.detail }
        CategoriesUiState(
            k, items, loaded = true, form = f, merge = m, iconChoices = ic, debts = details,
            lastEmi = f?.debt?.lastEmi(schedule), debtProblems = f?.takeIf { it.isDebt }?.debt?.problems(schedule).orEmpty(), today = today,
            cardHint = f != null && f.isDebt && CardBillHint.looksLikeCardBill(f.name),
            emisLeft = details.mapValues { schedule.emisLeft(it.value, today) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoriesUiState())

    fun selectKind(k: CategoryKind) {
        kind.value = k
    }

    fun openNew() = openForm(CategoryForm(id = null, kind = kind.value))

    fun openEdit(item: CategoryWithStats) {
        val c = item.category
        viewModelScope.launch {
            val draft = debtStore.find(c.id)?.let { DebtDraft.from(it.detail, schedule) } ?: DebtDraft()
            openForm(
                CategoryForm(
                    id = c.id, kind = c.kind, name = c.name, icon = c.icon, bucket = c.bucket ?: Bucket.NEEDS,
                    pinned = c.pinned, originalBucket = c.bucket, system = c.system, archived = c.archived, debt = draft,
                ),
            )
        }
    }

    private fun openForm(f: CategoryForm) {
        form.value = f
        searchIcons("", f.kind)
    }

    fun closeForm() {
        form.value = null
    }

    private fun edit(block: (CategoryForm) -> CategoryForm) = form.update { it?.let(block)?.copy(error = null) }

    fun setName(v: String) = edit { it.copy(name = v) }

    fun setIcon(token: String) = edit { it.copy(icon = token) }

    fun setBucket(b: Bucket) = edit {
        val next = it.copy(bucket = b, flexibility = DebtTypeRules.flexibilityFor(b, it.flexibility))
        if (b == Bucket.DEBT) next.withDebtIcon() else next
    }

    fun setDebt(draft: DebtDraft) = edit { it.copy(debt = draft).withDebtIcon() }

    /** The icon follows the debt type until the user picks one of their own (default icon per debt type). */
    private fun CategoryForm.withDebtIcon() = if (icon in DebtType.defaultIcons) copy(icon = debt.type.defaultIcon) else this

    fun setFlexibility(n: Int) = edit { it.copy(flexibility = n) }

    fun togglePin() = edit { it.copy(pinned = !it.pinned) }

    fun toggleApplyPast() = edit { it.copy(applyToPast = !it.applyToPast) }

    fun searchIcons(query: String, forKind: CategoryKind? = null) {
        form.update { it?.copy(iconQuery = query) }
        viewModelScope.launch { iconChoices.value = icons.search(query, forKind ?: form.value?.kind) }
    }

    fun save(confirmWarning: Boolean = false) {
        val f = form.value ?: return
        // P18: a Debt category needs its required fields before it can be saved (DT-C9); the form shows which are missing.
        if (f.isDebt && f.debt.problems(schedule).isNotEmpty()) {
            form.value = f.copy(tried = true)
            return
        }
        if (f.leavesDebt && f.flexibility == null) {
            form.value = f.copy(tried = true)
            return
        }
        val debt = f.debt.toInput(schedule).takeIf { f.isDebt }
        viewModelScope.launch {
            val result = if (f.id == null) {
                write(
                    CreateCategoryAction.NAME,
                    CreateCategoryInput(
                        NewCategory(
                            f.name,
                            f.icon,
                            f.kind,
                            f.bucket.takeIf {
                                f.isExpense
                            },
                            null, // P7: flexibility is set per period in Set limit; the repository picks the category's starting default
                            f.pinned,
                            debt,
                        ),
                        confirmWarning,
                    ),
                )
            } else {
                write(
                    RenameCategoryAction.NAME,
                    UpdateCategoryInput(
                        f.id,
                        CategoryEdit(
                            f.name,
                            f.icon,
                            f.bucket.takeIf {
                                f.isExpense
                            },
                            f.flexibility.takeIf { f.leavesDebt }, // P7: an edit leaves the default flexibility alone, except when leaving Debt (DT-C9)
                            f.pinned,
                            f.applyToPast,
                            debt,
                        ),
                        confirmWarning,
                    ),
                )
            }
            val outcome = result ?: return@launch
            when (outcome) {
                is CategoryOutcome.Saved -> {
                    form.value = null
                    val t = texts
                    val sub = if (f.applyToPast && f.showApplyPast) t?.rebucketed else null
                    effects.send(
                        CategoriesEffect.Toast(
                            (
                                if (f.id ==
                                    null
                                ) {
                                    t?.created
                                } else {
                                    t?.updated
                                }
                                ).orEmpty(),
                            listOfNotNull(f.name.trim(), sub).joinToString(" · "),
                        ),
                    )
                    if (f.id == null) effects.send(CategoriesEffect.Created(outcome.category.id))
                }
                is CategoryOutcome.NeedsConfirmation -> showError(outcome.warning)
                is CategoryOutcome.Rejected -> form.update {
                    it?.copy(error = FormError(outcome.error.code.name, outcome.error.message, soft = false))
                }
            }
        }
    }

    private fun showError(w: CategoryValidation.Warning) {
        val t = texts
        val msg = when (w.code) {
            CategoryWarningCode.NEAR_DUPLICATE_CATEGORY -> t?.nearDuplicate?.invoke(w.otherName)
            CategoryWarningCode.ARCHIVED_NAME_COLLISION -> t?.archivedCollision?.invoke(w.otherName)
        }.orEmpty()
        form.update { it?.copy(error = FormError(w.code.name, msg, soft = true)) }
    }

    fun archiveOrRestore() {
        val f = form.value ?: return
        val id = f.id ?: return
        viewModelScope.launch {
            val outcome = write(if (f.archived) RestoreCategoryAction.NAME else ArchiveCategoryAction.NAME, id) ?: return@launch
            when (outcome) {
                is CategoryOutcome.Saved -> {
                    form.value = null
                    val t = texts
                    effects.send(
                        CategoriesEffect.Toast(
                            (if (f.archived) t?.restored else t?.archived).orEmpty(),
                            t?.archivedSub?.invoke(f.name.trim()),
                        ),
                    )
                }
                is CategoryOutcome.Rejected -> form.update {
                    it?.copy(error = FormError(outcome.error.code.name, outcome.error.message, soft = false))
                }
                is CategoryOutcome.NeedsConfirmation -> showError(outcome.warning)
            }
        }
    }

    /** The trash button asks first: it only opens "Delete this category?" (the same question entries get). */
    fun askDelete() {
        form.value?.takeIf { it.isEditing }?.let { f -> form.value = f.copy(confirmDelete = true) }
    }

    /** "No": back to the form, nothing deleted. */
    fun keepCategory() {
        form.update { it?.copy(confirmDelete = false) }
    }

    /** "Yes". Runs only while the question is showing. */
    fun hardDelete() {
        val id = form.value?.takeIf { it.confirmDelete }?.id ?: return
        viewModelScope.launch {
            // The edit dialog's own delete button is the confirmation, as before P8; only an unused category can go (ADR-03).
            when (val outcome = write(DeleteCategoryAction.NAME, id, confirmed) ?: return@launch) {
                is CategoryOutcome.Saved -> {
                    form.value = null
                    effects.send(CategoriesEffect.Toast(texts?.deleted.orEmpty(), texts?.deletedSub))
                }
                is CategoryOutcome.Rejected -> form.update {
                    it?.copy(error = FormError(outcome.error.code.name, outcome.error.message, soft = false), confirmDelete = false)
                }
                is CategoryOutcome.NeedsConfirmation -> {
                    form.update { it?.copy(confirmDelete = false) }
                    showError(outcome.warning)
                }
            }
        }
    }

    fun openMerge() {
        val id = form.value?.id ?: return
        viewModelScope.launch {
            val source = repo.get(id) ?: return@launch
            val targets = state.value.items.map { it.category }.filter { it.id != id && it.kind == source.kind && !it.archived }
            merge.value = MergeForm(source, repo.transactionCount(id), targets)
        }
    }

    fun pickMergeTarget(id: String) = merge.update { it?.copy(targetId = id) }

    fun closeMerge() {
        merge.value = null
    }

    fun confirmMerge() {
        val m = merge.value ?: return
        val target = m.targetId ?: return
        viewModelScope.launch {
            val r = actions.run<MergeOutcome>(MergeCategoriesAction.NAME, MergeCategoriesInput(m.source.id, target), confirmed).getOrNull() ?: return@launch
            when (r) {
                is MergeOutcome.Merged -> {
                    merge.value = null
                    form.value = null
                    val t = texts
                    effects.send(
                        CategoriesEffect.Toast(
                            t?.merged?.invoke(r.summary.movedTransactions).orEmpty(),
                            t?.mergedSub?.invoke(m.source.name, m.targets.first { it.id == target }.name),
                        ),
                    )
                }
                is MergeOutcome.Rejected -> {
                    merge.value = null
                    form.update { it?.copy(error = FormError(r.code.name, r.message, soft = false)) }
                }
            }
        }
    }

    /**
     * Every write goes through the executor (S1-C2). The repository's own outcome (saved, warning, rejected) comes back as Ok and is
     * shown exactly as before. A MANUAL tap is never denied while the gate allows everything; when gating arrives (step 3) a denial
     * leaves the dialog open and unchanged.
     */
    private suspend fun write(
        name: ActionName,
        input: Any,
        ctx: ActionContext = ActionContext.MANUAL,
    ): CategoryOutcome? = actions.run<CategoryOutcome>(name, input, ctx).getOrNull()

    private val confirmed = ActionContext.MANUAL.copy(confirmedBy = Confirmation.Dialog)
}
