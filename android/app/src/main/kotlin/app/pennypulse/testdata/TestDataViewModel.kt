package app.pennypulse.testdata

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.BuildConfig
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.budget.DaysLeftInPeriodAction
import app.pennypulse.core.actions.budget.DaysLeftReport
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.SaveSummary
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.port.TransactionLookup
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.result.map
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a picked file would add, before anything is saved. */
data class ImportPreview(
    val planned: List<PlannedEntry>,
    val fresh: Int,
    val from: LocalDate?,
    val to: LocalDate?,
    val expenses: Int,
    val expenseTotal: Long,
    val incomes: Int,
    val incomeTotal: Long,
)

sealed interface TestDataNotice {
    data class Refused(val problems: List<String>) : TestDataNotice

    data class Imported(val outcome: ImportOutcome) : TestDataNotice

    data class Removed(val outcome: RemoveOutcome) : TestDataNotice
}

data class TestDataState(
    val imported: Int = 0,
    val preview: ImportPreview? = null,
    val confirmRemove: Boolean = false,
    val busy: Boolean = false,
    val notice: TestDataNotice? = null,
)

/** Settings → Internal testing → test entries. Debug and internal builds only; every write goes through the action executor. */
@HiltViewModel
class TestDataViewModel @Inject constructor(
    private val executor: ActionExecutor,
    private val categories: CategoryReader,
    private val accounts: AccountReader,
    lookup: TransactionLookup,
    private val clock: Clock,
    ids: IdGenerator,
    @ApplicationContext context: Context,
) : ViewModel() {
    private val allowed = BuildConfig.BUILD_TYPE != "release"

    private val gateway = object : EntryGateway {
        override suspend fun save(draft: TransactionDraft): PennyResult<Unit> =
            executor.run<SaveSummary>(LogTransactionAction.NAME, draft, ActionContext.MANUAL).map { }

        // The "Remove" button's second tap is the confirmation this destructive action asks for.
        override suspend fun delete(id: String): PennyResult<Unit> =
            executor.run<Unit>(DeleteTransactionAction.NAME, id, ActionContext.MANUAL.copy(confirmedBy = Confirmation.Dialog))

        override suspend fun exists(id: String): Boolean = lookup.prefill(id) != null
    }

    private val importer = TestEntryImporter(gateway, File(context.filesDir, "test-entries-imported.json"), ids::newId)

    private val _state = MutableStateFlow(TestDataState())
    val state: StateFlow<TestDataState> = _state.asStateFlow()

    fun refresh() = work { it.copy(imported = importer.count()) }

    /** Reads and checks the picked file. Saves nothing. */
    fun pick(open: () -> InputStream) = work { current ->
        val text = withContext(Dispatchers.IO) { open().use { it.reader().readLimited(TestEntryFile.MAX_CHARS + 1) } }
        val planned = TestEntryFile.plan(TestEntryFile.parse(text), targets())
        val fresh = importer.fresh(planned)
        val (income, expense) = fresh.partition { it.mode == AddMode.INCOME }
        val preview = ImportPreview(
            planned,
            fresh.size,
            fresh.firstOrNull()?.date,
            fresh.lastOrNull()?.date,
            expense.size,
            expense.sumOf { it.amount.minor },
            income.size,
            income.sumOf { it.amount.minor },
        )
        current.copy(preview = preview, notice = null, confirmRemove = false)
    }

    fun confirmImport() = work { current ->
        val preview = current.preview ?: return@work current
        val outcome = importer.apply(preview.planned)
        current.copy(preview = null, notice = TestDataNotice.Imported(outcome), imported = importer.count())
    }

    fun askRemove() {
        _state.value = _state.value.copy(confirmRemove = true, preview = null, notice = null)
    }

    fun confirmRemove() = work { current ->
        val outcome = importer.remove()
        current.copy(confirmRemove = false, notice = TestDataNotice.Removed(outcome), imported = importer.count())
    }

    fun cancel() {
        _state.value = _state.value.copy(preview = null, confirmRemove = false)
    }

    private suspend fun targets(): Targets {
        val period = when (val result = executor.run<DaysLeftReport>(DaysLeftInPeriodAction.NAME, null, ActionContext.MANUAL)) {
            is PennyResult.Ok -> result.value
            is PennyResult.Err -> throw TestFileProblem(listOf("Couldn't read the current budget month."))
        }
        suspend fun names(kind: CategoryKind) =
            categories.observe(kind).first().map { it.category }.filter { !it.archived }.map { it.id to it.name }
        return Targets(
            from = period.startsOn,
            to = minOf(period.endsOn, LocalDate.now(clock)),
            expenseCategories = names(CategoryKind.EXPENSE),
            incomeCategories = names(CategoryKind.INCOME),
            accounts = accounts.observeAccountsWithBalances().first().map { it.account }.filter { !it.isArchived }.map { it.id to it.name },
        )
    }

    /** One job at a time; a failure is shown, never thrown. */
    private fun work(block: suspend (TestDataState) -> TestDataState) {
        if (!allowed || _state.value.busy) return
        _state.value = _state.value.copy(busy = true)
        viewModelScope.launch {
            val before = _state.value
            val next = try {
                block(before)
            } catch (e: CancellationException) {
                throw e
            } catch (e: TestFileProblem) {
                before.copy(preview = null, notice = TestDataNotice.Refused(e.problems))
            } catch (e: IOException) {
                before.failed(e)
            } catch (e: SecurityException) {
                before.failed(e)
            } catch (e: IllegalArgumentException) {
                before.failed(e)
            } catch (e: IllegalStateException) {
                before.failed(e)
            }
            _state.value = next.copy(busy = false)
        }
    }

    private fun TestDataState.failed(e: Exception) =
        copy(preview = null, notice = TestDataNotice.Refused(listOf("Couldn't read or save: ${e.javaClass.simpleName}.")))

    private fun java.io.Reader.readLimited(limit: Int): String {
        val out = StringBuilder()
        val buffer = CharArray(DEFAULT_BUFFER_SIZE)
        while (out.length < limit) {
            val read = read(buffer)
            if (read < 0) break
            out.append(buffer, 0, read)
        }
        return out.toString()
    }
}
