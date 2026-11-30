package app.pennypulse.testdata

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.R
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.feature.settings.SettingsTestData
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The words and buttons of Settings → Internal testing → test entries. */
@Composable
internal fun settingsTestData(viewModel: TestDataViewModel = hiltViewModel()): SettingsTestData {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver
    // File managers report JSON under several types, so any file can be picked; the content is checked.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { u -> viewModel.pick { requireNotNull(resolver.openInputStream(u)) { "unreadable" } } }
    }
    LaunchedEffect(Unit) { viewModel.refresh() }
    val preview = state.preview
    val confirm = when {
        state.confirmRemove -> stringResource(R.string.test_data_remove_confirm)
        preview != null && preview.fresh > 0 -> stringResource(R.string.test_data_import_confirm, preview.fresh)
        else -> null
    }
    return SettingsTestData(
        onPick = { if (!state.busy) pick.launch(arrayOf("*/*")) },
        removeLabel = stringResource(R.string.test_data_remove, state.imported).takeIf { state.imported > 0 },
        onRemove = viewModel::askRemove,
        message = when {
            state.busy -> stringResource(R.string.test_data_working)
            state.confirmRemove -> stringResource(R.string.test_data_remove_question, state.imported)
            preview != null -> previewText(preview)
            else -> state.notice?.let { noticeText(it) }
        },
        confirmLabel = confirm.takeIf { !state.busy },
        onConfirm = { if (state.confirmRemove) viewModel.confirmRemove() else viewModel.confirmImport() },
        onCancel = viewModel::cancel,
    )
}

@Composable
private fun previewText(preview: ImportPreview): String {
    val skipped = preview.planned.size - preview.fresh
    if (preview.fresh == 0) return stringResource(R.string.test_data_nothing_new, skipped)
    val day = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    val lines = mutableListOf(
        stringResource(R.string.test_data_preview, preview.fresh, day.format(preview.from), day.format(preview.to)),
        stringResource(R.string.test_data_expenses, preview.expenses, MoneyFormatter.format(Money(preview.expenseTotal))),
    )
    if (preview.incomes > 0) {
        lines += stringResource(R.string.test_data_income, preview.incomes, MoneyFormatter.format(Money(preview.incomeTotal)))
    }
    if (skipped > 0) lines += stringResource(R.string.test_data_skipped, skipped)
    lines += stringResource(R.string.test_data_effect)
    return lines.joinToString("\n")
}

@Composable
private fun noticeText(notice: TestDataNotice): String = when (notice) {
    is TestDataNotice.Refused -> (listOf(stringResource(R.string.test_data_refused)) + notice.problems).joinToString("\n")
    is TestDataNotice.Imported -> with(notice.outcome) {
        if (failure == null) {
            stringResource(R.string.test_data_imported, added, skipped)
        } else {
            stringResource(R.string.test_data_import_stopped, added, failure.toString())
        }
    }
    is TestDataNotice.Removed -> with(notice.outcome) {
        if (failure == null) {
            stringResource(R.string.test_data_removed, removed)
        } else {
            stringResource(R.string.test_data_remove_stopped, removed, failure.toString())
        }
    }
}
