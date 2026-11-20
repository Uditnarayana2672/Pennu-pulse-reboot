package app.pennypulse.feature.plans

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.auth.signInMessage
import app.pennypulse.core.billing.PlayPrice
import app.pennypulse.core.billing.Product
import app.pennypulse.core.config.PackStatus
import app.pennypulse.core.config.PlanCell
import app.pennypulse.core.config.PlanRow
import app.pennypulse.core.config.PlansModel
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyTag
import app.pennypulse.core.ui.components.PennyTopBar
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.heading
import app.pennypulse.core.ui.theme.medium
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the screen can ask for. */
data class PlansActions(val onBack: () -> Unit = {}, val onBuy: (Product) -> Unit = {}, val onManage: () -> Unit = {}, val onDismiss: () -> Unit = {})

/**
 * The plans screen (S6-C12, PP-D94): a comparison table of Free, Pro and Max built from the signed config's plan matrix, with Play's
 * live prices on the buy rows. [focus] is the plan whose buy row to scroll to and mark, when the person arrives from a lock.
 */
@Composable
fun PlansRoute(onBack: () -> Unit, focus: String? = null, model: PlansViewModel = hiltViewModel()) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context.findActivity()
    PlansScreen(
        ui = ui,
        focus = focus,
        actions = PlansActions(
            onBack = onBack,
            onBuy = { product -> activity?.let { model.buy(it, product) { result -> signInMessage(context, result) } } },
            onManage = { openManageSubscription(context) },
            onDismiss = model::dismissMessage,
        ),
    )
}

@Composable
fun PlansScreen(ui: PlansUi, focus: String?, actions: PlansActions) {
    val c = PennyTheme.colors
    val model = ui.model
    Column(Modifier.fillMaxSize().background(c.bg)) {
        PennyTopBar(stringResource(R.string.plans_title), actions.onBack)
        val state = rememberLazyListState()
        val paid = model.paidColumns
        // Arriving from a lock: bring that plan's buy row into view.
        LaunchedEffect(focus, paid.size) {
            val index = paid.indexOf(focus)
            if (index >= 0) state.animateScrollToItem(BUY_ROWS_START + index)
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            state = state,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s12),
            verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
        ) {
            item { Notices(ui, actions) }
            if (!model.available) {
                item { Note(stringResource(R.string.plans_unavailable)) }
                return@LazyColumn
            }
            item { PennyCard(Modifier.fillMaxWidth()) { PlanTable(model) } }
            items(paid.size, key = { paid[it] }) { i -> BuyRow(paid[i], model, ui, actions, highlighted = paid[i] == focus) }
            if (model.pack != PackStatus.HIDDEN) item { PackRow(model, ui, actions) }
            if (model.hasPaidPlan) {
                item { QuietLink(stringResource(R.string.plans_manage), actions.onManage) }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------- messages
@Composable
private fun Notices(ui: PlansUi, actions: PlansActions) {
    val model = ui.model
    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
        (ui.signInMessage ?: ui.message?.let { stringResource(it) })?.let { text ->
            PennyCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(PennyTheme.spacing.s12),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
                ) {
                    BasicText(text, style = PennyTheme.type.s125.colored(PennyTheme.colors.ink), modifier = Modifier.weight(1f))
                    Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = actions.onDismiss), contentAlignment = Alignment.Center) {
                        BasicText(stringResource(R.string.plans_msg_dismiss), style = PennyTheme.type.s115.medium().colored(PennyTheme.colors.accent))
                    }
                }
            }
        }
        val renews = model.renewsOn
        if (model.available && model.keepsEarlierFeatures && renews != null) Note(stringResource(R.string.plans_keeps, date(renews)))
        model.changeAnnouncedFor?.let { if (model.available) Note(stringResource(R.string.plans_change, date(it))) }
    }
}

@Composable
private fun Note(text: String) {
    BasicText(text, style = PennyTheme.type.s115.colored(PennyTheme.colors.muted), modifier = Modifier.fillMaxWidth())
}

// ---------------------------------------------------------------------------------------------------------------- the table
@Composable
private fun PlanTable(model: PlansModel) {
    val rows = model.rows.mapNotNull { row -> featureLabel(row.key)?.let { LabelledRow(row, stringResource(it)) } }
    // At large font sizes the columns cannot fit beside the label: each row becomes the label with its three answers below it.
    val reflow = LocalDensity.current.fontScale >= REFLOW_FONT_SCALE
    Column(Modifier.fillMaxWidth().padding(vertical = PennyTheme.spacing.s6)) {
        if (!reflow) HeaderRow(model)
        rows.forEachIndexed { index, row ->
            if (index > 0 || !reflow) RowDivider()
            if (reflow) StackedRow(row, model) else TableRow(row, model)
        }
    }
}

private class LabelledRow(val row: PlanRow, val label: String)

@Composable
private fun HeaderRow(model: PlansModel) {
    Row(Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s8), verticalAlignment = Alignment.Bottom) {
        Spacer(Modifier.weight(1f))
        model.columns.forEach { id ->
            val yours = id == model.yourPlan
            val name = planName(id)?.let { stringResource(it) } ?: id
            val description = if (yours) stringResource(R.string.plans_column_description, name, stringResource(R.string.plans_your_plan)) else name
            Column(Modifier.width(COLUMN_WIDTH).semantics { contentDescription = description }, horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(name, style = PennyTheme.type.s125.medium().colored(if (yours) PennyTheme.colors.accent else PennyTheme.colors.ink))
                // The person's own column is marked by a bar under its name, so it never rests on colour alone: the screen reader also says "Your plan".
                Spacer(Modifier.height(PennyTheme.spacing.s3))
                Box(
                    Modifier.width(
                        PennyTheme.spacing.s16,
                    ).height(PennyTheme.spacing.s2).background(if (yours) PennyTheme.colors.accent else PennyTheme.colors.surface),
                )
            }
        }
    }
}

@Composable
private fun rowDescription(row: LabelledRow, model: PlansModel): String {
    val answers = model.columns.map { id ->
        val name = planName(id)?.let { stringResource(it) } ?: id
        "$name ${cellDescription(row, model.cellOf(row, id))}"
    }.joinToString(", ")
    return stringResource(R.string.plans_row_description, row.label, answers)
}

@Composable
private fun cellDescription(row: LabelledRow, cell: PlanCell): String = when {
    cell.enabled && cell.limit != null -> stringResource(R.string.plans_limit_month, requireNotNull(cell.limit))
    isIncluded(row.row.key, cell) -> stringResource(R.string.plans_included)
    else -> stringResource(R.string.plans_not_included)
}

private fun PlansModel.cellOf(row: LabelledRow, id: String): PlanCell = row.row.cells[id] ?: PlanCell(false, null)

private fun isIncluded(key: String, cell: PlanCell): Boolean = if (isInverted(key)) !cell.enabled else cell.enabled

@Composable
private fun TableRow(row: LabelledRow, model: PlansModel) {
    val description = rowDescription(row, model)
    Row(
        Modifier.fillMaxWidth().heightIn(
            min = 44.dp,
        ).padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s6).semantics(mergeDescendants = true) {
            contentDescription = description
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(row.label, style = PennyTheme.type.s125.colored(PennyTheme.colors.ink), modifier = Modifier.weight(1f).padding(end = PennyTheme.spacing.s8))
        model.columns.forEach { id ->
            Box(Modifier.width(COLUMN_WIDTH), contentAlignment = Alignment.Center) { CellMark(row.row.key, model.cellOf(row, id)) }
        }
    }
}

@Composable
private fun StackedRow(row: LabelledRow, model: PlansModel) {
    val description = rowDescription(row, model)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s10).semantics(mergeDescendants = true) {
            contentDescription =
                description
        },
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
    ) {
        BasicText(row.label, style = PennyTheme.type.s125.colored(PennyTheme.colors.ink))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            model.columns.forEach { id ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BasicText(planName(id)?.let { stringResource(it) } ?: id, style = PennyTheme.type.s105.colored(PennyTheme.colors.muted))
                    CellMark(row.row.key, model.cellOf(row, id))
                }
            }
        }
    }
}

/** A tick, a cross, or the monthly number when the feature has a limit. */
@Composable
private fun CellMark(key: String, cell: PlanCell) {
    val c = PennyTheme.colors
    when {
        cell.enabled && cell.limit != null -> BasicText(cell.limit.toString(), style = PennyTheme.type.s125.medium().colored(c.ink))
        isIncluded(key, cell) -> TablerIcon("check", size = 18.dp, tint = c.ok)
        else -> TablerIcon("x", size = 16.dp, tint = c.mutedDim)
    }
}

// ---------------------------------------------------------------------------------------------------------------- buying
@Composable
private fun BuyRow(plan: String, model: PlansModel, ui: PlansUi, actions: PlansActions, highlighted: Boolean) {
    val c = PennyTheme.colors
    val name = planName(plan)?.let { stringResource(it) } ?: plan
    val yours = plan == model.yourPlan
    val shape = RoundedCornerShape(PennyTheme.radii.r14)
    Box(Modifier.fillMaxWidth().then(if (highlighted) Modifier.border(PennyTheme.spacing.s2, c.accent, shape) else Modifier)) {
        PennyCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(PennyTheme.spacing.s14), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        if (yours) name else stringResource(R.string.plans_get_title, name),
                        style = PennyTheme.type.s135.medium().heading(PennyTheme.type.headingFamily).colored(c.ink),
                        modifier = Modifier.weight(1f),
                    )
                    if (yours) PennyTag(stringResource(R.string.plans_your_plan), selected = true)
                }
                if (yours) {
                    model.renewsOn?.let { Note(stringResource(R.string.plans_renews, date(it))) }
                } else {
                    val (month, year) = productsFor(plan) ?: return@Column
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
                        PriceButton(ui.prices[month], R.string.plans_price_month, { actions.onBuy(month) }, Modifier.weight(1f))
                        PriceButton(ui.prices[year], R.string.plans_price_year, { actions.onBuy(year) }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PriceButton(price: PlayPrice?, label: Int, onClick: () -> Unit, modifier: Modifier) {
    PennyButton(
        text = price?.let { stringResource(label, it.formatted) } ?: stringResource(R.string.plans_price_unavailable),
        onClick = onClick,
        modifier = modifier,
        enabled = price != null,
        size = ButtonSize.Compact,
        style = ButtonStyle.Primary,
    )
}

@Composable
private fun PackRow(model: PlansModel, ui: PlansUi, actions: PlansActions) {
    val c = PennyTheme.colors
    PennyCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(PennyTheme.spacing.s14), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
                BasicText(
                    stringResource(R.string.plans_pack_title),
                    style = PennyTheme.type.s135.medium().heading(PennyTheme.type.headingFamily).colored(c.ink),
                    modifier = Modifier.weight(1f),
                )
                PennyTag(stringResource(R.string.plans_pack_tag))
            }
            if (model.pack == PackStatus.OWNED) {
                Note(stringResource(R.string.plans_pack_owned))
            } else {
                Note(stringResource(R.string.plans_pack_blurb))
                val price = ui.prices[Product.SLM_PACK]
                PennyButton(
                    text = price?.let { stringResource(R.string.plans_pack_button, it.formatted) } ?: stringResource(R.string.plans_pack_button_unavailable),
                    onClick = { actions.onBuy(Product.SLM_PACK) },
                    enabled = price != null,
                    modifier = Modifier.fillMaxWidth(),
                    size = ButtonSize.Compact,
                )
            }
        }
    }
}

@Composable
private fun QuietLink(text: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        BasicText(text, style = PennyTheme.type.s125.medium().colored(PennyTheme.colors.accent))
    }
}

// ---------------------------------------------------------------------------------------------------------------- helpers
@Composable
private fun date(day: LocalDate): String = day.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Play's own page for the person's subscriptions: cancelling and changing payment happen there, never in the app. */
private fun openManageSubscription(context: Context) {
    val uri = Uri.parse("https://play.google.com/store/account/subscriptions?package=${context.packageName}")
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private val COLUMN_WIDTH = 56.dp
private const val REFLOW_FONT_SCALE = 1.3f

/** Items before the first buy row: notices and the table. */
private const val BUY_ROWS_START = 2
