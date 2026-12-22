package app.pennypulse.feature.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ChoiceChip
import app.pennypulse.core.ui.components.DebtFields
import app.pennypulse.core.ui.components.DialogHeader
import app.pennypulse.core.ui.components.DialogInput
import app.pennypulse.core.ui.components.DialogLabel
import app.pennypulse.core.ui.components.ErrorLine
import app.pennypulse.core.ui.components.FlexibilityRow
import app.pennypulse.core.ui.components.IconPicker
import app.pennypulse.core.ui.components.IconTile
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.OutlineAction
import app.pennypulse.core.ui.components.OutlineIconButton
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyConfirmDialog
import app.pennypulse.core.ui.components.PennyDialog
import app.pennypulse.core.ui.components.PennySheet
import app.pennypulse.core.ui.components.PennyTopBar
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.components.SegmentedTabs
import app.pennypulse.core.ui.components.TokenIcon
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.debt.DebtDetail
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.money.MoneyFormatter

class CategoriesActions(
    /** Null when Categories is a bottom-bar tab: no back arrow. */
    val onBack: (() -> Unit)? = null,
    val onSelectKind: (CategoryKind) -> Unit = {},
    val onNew: () -> Unit = {},
    val onOpen: (CategoryWithStats) -> Unit = {},
    val onCloseForm: () -> Unit = {},
    val onName: (String) -> Unit = {},
    val onIcon: (String) -> Unit = {},
    val onIconQuery: (String) -> Unit = {},
    val onBucket: (Bucket) -> Unit = {},
    val onTogglePin: () -> Unit = {},
    val onToggleApplyPast: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onSaveAnyway: () -> Unit = {},
    val onOpenMerge: () -> Unit = {},
    val onArchiveOrRestore: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onPickMergeTarget: (String) -> Unit = {},
    val onCloseMerge: () -> Unit = {},
    val onConfirmMerge: () -> Unit = {},
    /** The trash button: opens "Delete this category?". [onDelete] is its "Yes". */
    val onAskDelete: () -> Unit = {},
    /** "No" in the question. */
    val onKeep: () -> Unit = {},
    /** P18: the debt fields changed. */
    val onDebt: (DebtDraft) -> Unit = {},
    /** P18: the flexibility chosen on leaving Debt. */
    val onFlexibility: (Int) -> Unit = {},
    /** P18: "Add as account" under the card-bill hint. */
    val onAddAccount: () -> Unit = {},
)

/** Stateful entry. [onCreated] hands a newly created category back to a caller such as the + page (S-CA-4). */
@Composable
fun CategoriesRoute(
    onBack: (() -> Unit)?,
    onCreated: (String) -> Unit = {},
    startNew: CategoryKind? = null,
    onAddAccount: () -> Unit = {},
    viewModel: CategoriesViewModel = hiltViewModel(),
) {
    // "Add a new category" from the + page or Budgets opens the form straight away, once (not again after process death).
    var startHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(startNew) {
        if (startNew != null && !startHandled) {
            startHandled = true
            viewModel.selectKind(startNew)
            viewModel.openNew()
        }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    viewModel.texts = categoryTexts()
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { e ->
            when (e) {
                is CategoriesEffect.Toast -> toast.show(e.title, e.subtitle)
                is CategoriesEffect.Created -> onCreated(e.categoryId)
            }
        }
    }
    CategoriesContent(state, actionsFor(viewModel, onBack, onAddAccount = onAddAccount))
}

private fun actionsFor(
    viewModel: CategoriesViewModel,
    onBack: (() -> Unit)?,
    onClose: () -> Unit = viewModel::closeForm,
    onAddAccount: () -> Unit = {},
) = CategoriesActions(
    onBack, viewModel::selectKind, viewModel::openNew, viewModel::openEdit, onClose, viewModel::setName, viewModel::setIcon,
    { viewModel.searchIcons(it) }, viewModel::setBucket, viewModel::togglePin, viewModel::toggleApplyPast,
    { viewModel.save() }, { viewModel.save(confirmWarning = true) }, viewModel::openMerge, viewModel::archiveOrRestore, viewModel::hardDelete,
    viewModel::pickMergeTarget, viewModel::closeMerge, viewModel::confirmMerge, viewModel::askDelete, viewModel::keepCategory,
    viewModel::setDebt, viewModel::setFlexibility, onAddAccount,
)

/**
 * "New category" opened in place from another screen (P7 §0.4.1): the logger's category picker, or Budget's "+ New category". Only the
 * dialog shows; [onCreated] gets the new id (the logger selects it, Budget opens Set limit for it), [onDismiss] runs when it closes unsaved.
 */
@Composable
fun NewCategoryDialog(
    kind: CategoryKind,
    onCreated: (String) -> Unit,
    onDismiss: () -> Unit,
    viewModel: CategoriesViewModel = hiltViewModel(key = "new-category-dialog"),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    viewModel.texts = categoryTexts()
    LaunchedEffect(kind) {
        viewModel.selectKind(kind)
        viewModel.openNew()
    }
    val created by rememberUpdatedState(onCreated)
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { e ->
            when (e) {
                is CategoriesEffect.Toast -> toast.show(e.title, e.subtitle)
                is CategoriesEffect.Created -> created(e.categoryId)
            }
        }
    }
    state.form?.takeIf { it.kind == kind && !it.isEditing }?.let {
        CategoryDialog(
            it,
            state.iconChoices,
            state,
            actionsFor(viewModel, onBack = {}, onClose = {
                viewModel.closeForm()
                onDismiss()
            }),
        )
    }
}

@Composable
private fun categoryTexts(): CategoryTexts {
    val res = LocalContext.current.resources
    return CategoryTexts(
        created = stringResource(R.string.toast_created), updated = stringResource(R.string.toast_updated),
        archived = stringResource(R.string.toast_archived), restored = stringResource(R.string.toast_restored),
        deleted = stringResource(R.string.toast_deleted), deletedSub = stringResource(R.string.categories_toast_deleted_sub),
        archivedSub = { res.getString(R.string.toast_archived_sub, it) },
        merged = { n -> if (n == 1) res.getString(R.string.toast_merged_one) else res.getString(R.string.toast_merged, n) },
        mergedSub = { a, b -> res.getString(R.string.toast_merged_sub, a, b) },
        nearDuplicate = { res.getString(R.string.category_near_duplicate, it) },
        archivedCollision = { res.getString(R.string.category_archived_collision, it) },
        rebucketed = stringResource(R.string.toast_rebucketed),
    )
}

@Composable
fun CategoriesContent(state: CategoriesUiState, actions: CategoriesActions) {
    val c = PennyTheme.colors
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize()) {
            PennyTopBar(stringResource(R.string.categories_title), actions.onBack) {
                OutlineAction(stringResource(R.string.categories_new), "plus", actions.onNew)
            }
            SegmentedTabs(
                labels = listOf(stringResource(R.string.categories_tab_expense), stringResource(R.string.categories_tab_income)),
                selectedIndex = if (state.kind == CategoryKind.EXPENSE) 0 else 1,
                onSelect = { actions.onSelectKind(if (it == 0) CategoryKind.EXPENSE else CategoryKind.INCOME) },
                modifier = Modifier.padding(start = PennyTheme.spacing.s14, end = PennyTheme.spacing.s14, top = PennyTheme.spacing.s14),
            )
            val (active, archived) = state.counts
            BasicText(
                stringResource(R.string.categories_counts, active, archived),
                style = PennyTheme.type.s11.colored(c.mutedDim),
                modifier = Modifier.padding(
                    start = PennyTheme.spacing.s14,
                    end = PennyTheme.spacing.s14,
                    top = PennyTheme.spacing.s10,
                    bottom = PennyTheme.spacing.s2,
                ),
            )
            Column(
                Modifier.weight(
                    1f,
                ).verticalScroll(
                    rememberScrollState(),
                ).padding(
                    start = PennyTheme.spacing.s14,
                    end = PennyTheme.spacing.s14,
                    top = PennyTheme.spacing.s4,
                    bottom = PennyTheme.spacing.s20,
                ),
            ) {
                if (state.emptyOfActive) EmptyActive(state.kind, actions.onNew)
                if (state.items.isNotEmpty()) {
                    PennyCard(Modifier.fillMaxWidth(), radius = PennyTheme.radii.r13) {
                        Column {
                            state.items.forEachIndexed { i, item ->
                                RowDivider() // the comp gives every row, the first included, a top border
                                CategoryRow(item, state.debts, state.emisLeft) { actions.onOpen(item) }
                            }
                        }
                    }
                }
            }
        }
        state.form?.let { CategoryDialog(it, state.iconChoices, state, actions) }
        state.form?.takeIf { it.confirmDelete }?.let { DeleteCategoryDialog(it, actions) }
        state.merge?.let { MergeSheet(it, actions) }
    }
}

@Composable
private fun EmptyActive(kind: CategoryKind, onNew: () -> Unit) {
    val c = PennyTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(vertical = PennyTheme.spacing.s20),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
    ) {
        BasicText(stringResource(R.string.categories_empty_title, kind.name.lowercase()), style = PennyTheme.type.s15.medium())
        BasicText(stringResource(R.string.categories_empty_body), style = PennyTheme.type.s125.colored(c.mutedDim).leading(1.45f))
        PennyButton(stringResource(R.string.categories_empty_action), onNew, Modifier.padding(top = PennyTheme.spacing.s6))
    }
}

/**
 * The second line of a category row: "Need · flex 3", "Want · flex 5", "Debt · EMI · 14 left", "Debt · owed to Asha" (P18). A Debt
 * category has no flexibility to show, and one with no schedule yet says only "Debt".
 */
@Composable
private fun categoryMeta(cat: app.pennypulse.domain.model.Category, debt: DebtDetail?, emisLeft: Int?): String {
    val res = LocalContext.current.resources
    val head = when (cat.bucket) {
        Bucket.NEEDS -> res.getString(R.string.category_type_need)
        Bucket.WANTS -> res.getString(R.string.category_type_want)
        Bucket.FUTURE -> res.getString(R.string.category_type_future)
        Bucket.DEBT -> res.getString(R.string.category_type_debt)
        else -> cat.bucket?.name ?: res.getString(R.string.category_meta_income)
    }
    val detail = when {
        cat.bucket == Bucket.DEBT -> debt?.let { debtMeta(it, emisLeft, res) }
        else -> cat.flexibility?.let { res.getString(R.string.category_meta_flex, it) }
    }
    return listOfNotNull(head, detail, if (cat.system) res.getString(R.string.category_meta_system) else null).joinToString(" · ")
}

private fun debtMeta(d: DebtDetail, emisLeft: Int?, res: android.content.res.Resources): String =
    when (d.type) {
        DebtType.EMI -> res.getString(R.string.category_meta_emi) + (emisLeft?.let { " · " + res.getString(R.string.category_meta_left, it) }.orEmpty())
        else -> d.counterparty?.let { res.getString(R.string.category_meta_owed_to, it) } ?: res.getString(R.string.category_meta_owed)
    }

/** Row: tile, name (+ pin), `BUCKET · flex n · system`, stats on the right; archived rows at 45% (S-CA-2, S-CA-3). */
@Composable
private fun CategoryRow(item: CategoryWithStats, debts: Map<String, DebtDetail>, emisLeft: Map<String, Int>, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val cat = item.category
    Row(
        Modifier.fillMaxWidth().heightIn(
            min = 58.5.dp,
        ).alpha(if (cat.archived) 0.45f else 1f).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
    ) {
        IconTile(glyph = "", size = 34.dp, radius = PennyTheme.radii.r10, content = { TokenIcon(cat.icon, size = 17.dp) })
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                BasicText(cat.name, style = PennyTheme.type.s125)
                if (cat.pinned) TablerIcon("pinned", size = 12.dp, tint = c.mutedDim, contentDescription = stringResource(R.string.pinned))
            }
            val meta = categoryMeta(cat, debts[cat.id], emisLeft[cat.id])
            BasicText(meta, style = PennyTheme.type.s105.colored(c.muted), modifier = Modifier.padding(top = PennyTheme.spacing.s1))
        }
        BasicText(statsText(item), style = PennyTheme.type.s105.colored(c.muted))
    }
}

@Composable
private fun statsText(item: CategoryWithStats): String {
    val s = item.stats
    if (s.txnCount == 0) return stringResource(R.string.categories_never_used)
    val n = if (s.txnCount == 1) stringResource(R.string.categories_txn_one) else stringResource(R.string.categories_txns, s.txnCount)
    return stringResource(
        R.string.categories_stats,
        n,
        MoneyFormatter.formatRounded(s.total),
        s.lastDate?.let(DateLabels::dayMonth).orEmpty(),
    )
}

/**
 * New / Edit category (S-CA-4..6, S-CA-12, P7 §0.4.1): a dialog near the top with Name, Icon (search + two sideways rows) and the default
 * bucket (expense only), then Save. Flexibility is no longer here: it is set per period in Set limit. Editing keeps the pin, the
 * "apply to past" question when the bucket changed, and merge / archive / delete under Save. New autofocuses Name.
 */
@Composable
fun CategoryDialog(form: CategoryForm, choices: List<app.pennypulse.domain.repo.IconChoice>, ui: CategoriesUiState, actions: CategoriesActions) {
    val c = PennyTheme.colors
    val title = stringResource(
        when {
            form.isEditing -> R.string.category_form_edit
            !form.isExpense -> R.string.category_form_new_income
            else -> R.string.category_form_new
        },
    )
    val nameFocus = remember { FocusRequester() }
    if (!form.isEditing) LaunchedEffect(Unit) { runCatching { nameFocus.requestFocus() } }
    PennyDialog(title, actions.onCloseForm) {
        DialogHeader(title, actions.onCloseForm)
        DialogLabel(stringResource(R.string.category_name))
        DialogInput(
            form.name,
            actions.onName,
            contentDescription = stringResource(R.string.category_name),
            placeholder = stringResource(R.string.category_name_hint),
            focusRequester = nameFocus,
        )
        DialogLabel(stringResource(R.string.category_icon), Modifier.padding(top = PennyTheme.spacing.s14))
        IconPicker(form.iconQuery, actions.onIconQuery, choices, form.icon, actions.onIcon, placeholder = stringResource(R.string.category_icon_hint))
        if (form.isExpense) {
            // P18, DT-C1: Need, Want or Debt. Future is not offered for a new category; an existing Future one keeps its own tab.
            val types = buildList {
                add(Bucket.NEEDS)
                add(Bucket.WANTS)
                if (form.originalBucket == Bucket.FUTURE) add(Bucket.FUTURE)
                add(Bucket.DEBT)
            }
            DialogLabel(stringResource(R.string.category_type), Modifier.padding(top = PennyTheme.spacing.s12))
            SegmentedTabs(
                labels = types.map { stringResource(typeLabel(it)) },
                selectedIndex = types.indexOf(form.bucket).coerceAtLeast(0),
                onSelect = { actions.onBucket(types[it]) },
            )
            if (form.leavesDebt) {
                DialogLabel(stringResource(R.string.category_flexibility_pick), Modifier.padding(top = PennyTheme.spacing.s14))
                FlexibilityRow(form.flexibility ?: 0, actions.onFlexibility)
                if (form.tried && form.flexibility == null) ErrorLine(stringResource(R.string.category_flexibility_required))
            }
        }
        if (form.isDebt) {
            DebtFields(form.debt, ui.lastEmi, if (form.tried) ui.debtProblems else emptyList(), ui.today, actions.onDebt)
            if (ui.cardHint) CardHint(actions.onAddAccount)
        }
        if (form.isEditing) {
            Row(
                Modifier.padding(top = PennyTheme.spacing.s12),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
            ) {
                ChoiceChip(stringResource(R.string.category_pinned), form.pinned, actions.onTogglePin)
                BasicText(stringResource(R.string.category_pin_max), style = PennyTheme.type.s105.colored(c.mutedDim))
            }
        }
        if (form.showApplyPast) {
            val shape = RoundedCornerShape(PennyTheme.radii.r11)
            Column(Modifier.padding(top = PennyTheme.spacing.s12).fillMaxWidth().pennyBorder(c.hairlineStrong, shape).padding(PennyTheme.spacing.s12)) {
                BasicText(stringResource(R.string.category_apply_past_title), style = PennyTheme.type.s125.medium())
                BasicText(
                    stringResource(R.string.category_apply_past_body),
                    style = PennyTheme.type.s11.colored(c.mutedDim).leading(1.45f),
                    modifier = Modifier.padding(top = PennyTheme.spacing.s4),
                )
                ChoiceChip(stringResource(R.string.category_apply_past_chip), form.applyToPast, actions.onToggleApplyPast)
            }
        }
        form.error?.let {
            if (it.soft) ErrorBox(it, actions.onSaveAnyway) else ErrorLine(it.message)
        }
        PennyButton(
            stringResource(R.string.category_save),
            actions.onSave,
            Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s16),
            size = ButtonSize.Compact,
            radius = PennyTheme.radii.r11,
        )
        if (form.isEditing) {
            Row(Modifier.padding(top = PennyTheme.spacing.s9), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9)) {
                SecondaryAction(stringResource(R.string.category_merge), "arrow-merge", actions.onOpenMerge, Modifier.weight(1f))
                SecondaryAction(
                    stringResource(if (form.archived) R.string.category_restore else R.string.category_archive),
                    "archive",
                    actions.onArchiveOrRestore,
                    Modifier.weight(1f),
                )
                OutlineIconButton("trash", stringResource(R.string.category_delete), actions.onAskDelete)
            }
        }
    }
}

/** P18: a name that looks like a card bill gets one non-blocking line. Save still works. */
@Composable
private fun CardHint(onAddAccount: () -> Unit) {
    val c = PennyTheme.colors
    Column(Modifier.padding(top = PennyTheme.spacing.s12)) {
        BasicText(stringResource(R.string.debt_card_hint), style = PennyTheme.type.s11.colored(c.muted).leading(1.45f))
        BasicText(
            stringResource(R.string.debt_card_add),
            style = PennyTheme.type.s115.medium().colored(c.accent),
            modifier = Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onAddAccount).padding(top = PennyTheme.spacing.s6),
        )
    }
}

@androidx.annotation.StringRes
private fun typeLabel(bucket: Bucket): Int =
    when (bucket) {
        Bucket.NEEDS -> R.string.category_type_need
        Bucket.WANTS -> R.string.category_type_want
        Bucket.FUTURE -> R.string.category_type_future
        else -> R.string.category_type_debt
    }

@Composable
private fun SecondaryAction(text: String, glyph: String, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    Row(
        modifier.heightIn(min = 48.dp).pennyBorder(PennyTheme.colors.hairline, shape).clickable(role = Role.Button, onClick = onClick)
            .padding(PennyTheme.spacing.s12),
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TablerIcon(glyph, size = 15.dp, tint = PennyTheme.colors.mutedBright)
        BasicText(text, style = PennyTheme.type.s13.colored(PennyTheme.colors.mutedBright))
    }
}

@Composable
private fun ErrorBox(error: FormError, onAnyway: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r10)
    Column(
        Modifier.fillMaxWidth().pennyBorder(
            c.hairlineDashed,
            shape,
        ).padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s11),
    ) {
        BasicText(error.code, style = PennyTheme.type.s105.colored(c.muted).copy(letterSpacing = 0.06.em))
        BasicText(
            error.message,
            style = PennyTheme.type.s12.leading(1.45f),
            modifier = Modifier.padding(top = PennyTheme.spacing.s4),
        )
        if (error.soft) {
            Box(
                Modifier.padding(
                    top = PennyTheme.spacing.s10,
                ).background(c.ink, RoundedCornerShape(PennyTheme.radii.r9)).clickable(role = Role.Button, onClick = onAnyway)
                    .padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s8),
            ) { BasicText(stringResource(R.string.category_add_anyway), style = PennyTheme.type.s12.colored(c.inkOnFill)) }
        }
    }
}

/** Merge sheet (S-CA-9): pick a same-kind active target; the source is archived, not deleted. */
@Composable
fun MergeSheet(merge: MergeForm, actions: CategoriesActions) {
    val c = PennyTheme.colors
    PennySheet(onDismiss = actions.onCloseMerge) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = PennyTheme.spacing.s12)) {
            BasicText(stringResource(R.string.merge_title, merge.source.name), style = PennyTheme.type.s15.medium())
            BasicText(
                if (merge.transactionCount ==
                    1
                ) {
                    stringResource(R.string.merge_subtitle_one)
                } else {
                    stringResource(R.string.merge_subtitle, merge.transactionCount)
                },
                style = PennyTheme.type.s115.colored(c.mutedDim),
                modifier = Modifier.padding(top = PennyTheme.spacing.s3),
            )
        }
        RowDivider(color = c.dividerSoft)
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s26),
            verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
        ) {
            merge.targets.forEach { t ->
                val on = merge.targetId == t.id
                val shape = RoundedCornerShape(PennyTheme.radii.r11)
                Row(
                    Modifier.fillMaxWidth().background(
                        if (on) c.fillSelectedStrong else androidx.compose.ui.graphics.Color.Transparent,
                        shape,
                    )
                        .pennyBorder(if (on) c.ink else c.hairline, shape).clickable(role = Role.RadioButton) {
                            actions.onPickMergeTarget(t.id)
                        }
                        .padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s11),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
                ) {
                    TokenIcon(t.icon, size = 16.dp)
                    BasicText(t.name, style = PennyTheme.type.s13)
                }
            }
            PennyButton(
                stringResource(R.string.merge_action),
                actions.onConfirmMerge,
                Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s6),
                enabled =
                merge.targetId != null,
                size = ButtonSize.Compact,
            )
        }
    }
}

/** "Delete this category?" over the category's name; No closes only the question, Yes deletes a category nothing ever used (ADR-03). */
@Composable
private fun DeleteCategoryDialog(form: CategoryForm, actions: CategoriesActions) {
    PennyConfirmDialog(
        glyph = "trash",
        title = stringResource(R.string.category_confirm_delete_title),
        summary = form.name.trim(),
        no = stringResource(R.string.category_confirm_delete_no),
        yes = stringResource(R.string.category_confirm_delete_yes),
        onNo = actions.onKeep,
        onYes = actions.onDelete,
    )
}
