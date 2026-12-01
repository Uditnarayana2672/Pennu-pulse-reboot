package app.pennypulse.core.actions.review

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.behaviour.ConfirmLabelAction
import app.pennypulse.core.actions.behaviour.DismissFindingAction
import app.pennypulse.core.actions.behaviour.SetSpendPreferenceAction
import app.pennypulse.core.actions.categories.CreateCategoryAction
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.domain.behaviour.BehaviourLabel
import app.pennypulse.domain.behaviour.LabelKind
import app.pennypulse.domain.behaviour.PreferenceTarget
import app.pennypulse.domain.behaviour.PreferenceValue
import app.pennypulse.domain.behaviour.SpendChoiceData
import app.pennypulse.domain.behaviour.SpendChoiceStore
import app.pennypulse.domain.behaviour.SpendPreference
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.SaveSummary
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtField
import app.pennypulse.domain.debt.DebtSchedule
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.TransactionDeleter
import app.pennypulse.domain.port.TransactionWriter
import app.pennypulse.domain.repo.CategoryEdit
import app.pennypulse.domain.repo.CategoryOutcome
import app.pennypulse.domain.repo.CategoryWriter
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.IconChoice
import app.pennypulse.domain.repo.MergeOutcome
import app.pennypulse.domain.repo.NewCategory
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.AtomicWrites
import app.pennypulse.domain.review.BatchStatus
import app.pennypulse.domain.review.ChoiceProposal
import app.pennypulse.domain.review.EntryField
import app.pennypulse.domain.review.FieldFlag
import app.pennypulse.domain.review.LearnedPreference
import app.pennypulse.domain.review.LearnedPreferences
import app.pennypulse.domain.review.LimitUse
import app.pennypulse.domain.review.PreferenceKind
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.domain.review.ProposalOrigin
import app.pennypulse.domain.review.ProposalStore
import app.pennypulse.domain.review.ProposalValidator
import app.pennypulse.domain.review.ReviewAccount
import app.pennypulse.domain.review.ReviewCategory
import app.pennypulse.domain.review.ReviewFacts
import app.pennypulse.domain.review.ReviewMarks
import app.pennypulse.domain.review.ReviewReason
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest

class ProposalServiceTest {
    private val clock = Clock.fixed(Instant.parse("2026-08-11T10:00:00Z"), ZoneOffset.UTC)

    private class Store : ProposalStore {
        val batches = MutableStateFlow<Map<String, ProposalBatch>>(emptyMap())

        override fun observeOpen(): Flow<List<ProposalBatch>> = batches.map { it.values.filter { b -> b.status == BatchStatus.OPEN } }

        override fun observe(batchId: String): Flow<ProposalBatch?> = batches.map { it[batchId] }

        override suspend fun get(batchId: String) = batches.value[batchId]

        override suspend fun insert(batch: ProposalBatch) {
            batches.value += batch.id to batch
        }

        override suspend fun replaceProposals(batchId: String, proposals: List<Proposal>) {
            batches.value += batchId to batches.value.getValue(batchId).copy(proposals = proposals)
        }

        override suspend fun close(batchId: String, status: BatchStatus) {
            batches.value += batchId to batches.value.getValue(batchId).copy(status = status, transcript = null)
        }

        override suspend fun delete(batchId: String) {
            batches.value -= batchId
        }
    }

    /** Writes land in [saved]; a draft whose amount is 13 is refused, like a rule the data layer enforces. */
    private class Ledger :
        TransactionWriter,
        TransactionDeleter {
        val saved = linkedMapOf<String, Pair<TransactionDraft, Channel>>()

        override suspend fun saveTransaction(draft: TransactionDraft): PennyResult<SaveSummary> {
            if (draft.amount.minor == 13L) return PennyResult.Err(PennyError.Validation(mapOf("transaction" to "txn_amount_range")))
            val dup = draft.id in saved
            saved[draft.id] = draft to draft.channel
            return PennyResult.Ok(SaveSummary(draft.mode, draft.amount, null, null, null, null, 0, dup))
        }

        override suspend fun editTransaction(id: String, edit: TxnEdit): PennyResult<Unit> = PennyResult.Ok(Unit)

        override suspend fun deleteTransaction(id: String): PennyResult<Unit> =
            if (saved.remove(id) != null) PennyResult.Ok(Unit) else PennyResult.Err(PennyError.NotFound)
    }

    private class Categories : CategoryWriter {
        val created = mutableListOf<NewCategory>()

        override suspend fun create(new: NewCategory, confirmWarning: Boolean): CategoryOutcome {
            created += new
            return CategoryOutcome.Saved(Category("new-${created.size}", new.name, null, new.icon, "#000", new.kind, null, null, false, false, false))
        }

        override suspend fun update(id: String, edit: CategoryEdit, confirmWarning: Boolean) = error("unused")

        override suspend fun archive(id: String) = error("unused")

        override suspend fun restore(id: String) = error("unused")

        override suspend fun merge(sourceId: String, targetId: String): MergeOutcome = error("unused")

        override suspend fun hardDelete(id: String) = error("unused")
    }

    /** Rolls the ledger and categories back when the block fails, like one Room transaction. */
    private inner class Atomic : AtomicWrites {
        override suspend fun <T> run(block: suspend () -> PennyResult<T>): PennyResult<T> {
            val before = LinkedHashMap(ledger.saved)
            val createdBefore = categories.created.toList()
            val marksBefore = marks.byTxn.toMap()
            val r = block()
            if (r is PennyResult.Err) {
                ledger.saved.clear()
                ledger.saved.putAll(before)
                categories.created.retainAll(createdBefore)
                marks.byTxn.clear()
                marks.byTxn.putAll(marksBefore)
            }
            return r
        }
    }

    private class Marks : ReviewMarks {
        val byTxn = mutableMapOf<String, ReviewReason>()

        override fun observe(): Flow<Map<String, ReviewReason>> = MutableStateFlow(byTxn.toMap())

        override suspend fun mark(txnId: String, reason: ReviewReason) {
            byTxn[txnId] = reason
        }

        override suspend fun clear(txnId: String) {
            byTxn.remove(txnId)
        }
    }

    private class Learned : LearnedPreferences {
        val recorded = mutableListOf<Triple<PreferenceKind, String, String>>()

        override fun observeAll(): Flow<List<LearnedPreference>> = MutableStateFlow(emptyList())

        override suspend fun relevant(words: Set<String>, limit: Int) = emptyList<LearnedPreference>()

        override suspend fun record(kind: PreferenceKind, word: String, valueId: String) {
            recorded += Triple(kind, word, valueId)
        }

        override suspend fun remove(id: String) = Unit

        override suspend fun clear() = Unit
    }

    private class Facts : ReviewFacts {
        var categories = listOf(
            ReviewCategory("food", "Food", isIncome = false, archived = false),
            ReviewCategory("transport", "Transport", isIncome = false, archived = false),
        )

        override suspend fun categories() = categories

        override suspend fun accounts() = listOf(ReviewAccount("hdfc", archived = false))

        override suspend fun similarSince(amount: Money, categoryId: String?, since: LocalDate) = false

        override suspend fun categoryUse(categoryId: String, on: LocalDate): LimitUse? = null
    }

    private val store = Store()
    private val ledger = Ledger()
    private val categories = Categories()
    private val marks = Marks()
    private val learned = Learned()
    private val facts = Facts()
    private val validator = ProposalValidator(facts, { _, _, _ -> false }, clock)
    private var nextId = 0
    private val intake = ProposalIntake(store, validator, { "batch-${nextId++}" }, clock)
    private val icons = object : IconCatalogRepository {
        override suspend fun search(
            query: String,
            kind: CategoryKind?,
        ) = listOf(IconChoice("tabler:pets", "tabler", app.pennypulse.domain.repo.IconRenderer.GlyphFont, "", "Pets"))

        override suspend fun all() = emptyList<IconChoice>()
    }
    private val executor = ActionExecutor(
        SetActionCatalog(setOf(LogTransactionAction(ledger), DeleteTransactionAction(ledger), CreateCategoryAction(categories))),
        PolicyEngine { GateDecision.Allowed },
        intake,
    )
    private val service = ProposalService(store, validator, executor, Atomic(), marks, learned, icons)

    private fun row(id: String, amount: Long?, category: String? = "food", newCategory: String? = null, words: String? = null) =
        Proposal.Log(id, AddMode.EXPENSE, amount?.let(::Money), category, null, null, null, newCategoryName = newCategory, words = words)

    private suspend fun batch(vararg rows: Proposal.Log) = intake.propose(ProposalOrigin.VOICE, "lunch 450 and rapido 120", rows.toList()).single()

    @Test fun aVoiceWriteThroughTheExecutorWaitsInReviewAndReachesNothing() = runTest {
        val draft = TransactionDraft("t1", AddMode.EXPENSE, Money(45_000), categoryId = "food")
        val result = executor.execute(LogTransactionAction.NAME, draft, ActionContext(Channel.VOICE, locked = false))
        assertTrue(result is PennyResult.Ok)
        assertTrue(ledger.saved.isEmpty(), "nothing reaches Records before the user confirms (PP-D15)")
        assertEquals(listOf("t1"), store.batches.value.values.single().proposals.map { it.id })
    }

    @Test fun confirmingSavesEveryRowWithTheProposalAsConfirmationAndClosesTheBatch() = runTest {
        val id = batch(row("a", 45_000), row("b", 12_000))
        val saved = service.confirm(id)
        assertEquals(SavedBatch(id, 2, Money(57_000)), (saved as PennyResult.Ok).value)
        assertEquals(listOf("a", "b"), ledger.saved.keys.toList())
        assertTrue(ledger.saved.values.all { it.second == Channel.VOICE })
        assertEquals(BatchStatus.CONFIRMED, store.get(id)?.status)
        assertNull(store.get(id)?.transcript, "the transcript goes when the batch closes (FC-50)")
    }

    @Test fun aBatchWithAReadyRowOfAnotherKindIsRefusedWholeUntilWritesByChatExist() = runTest {
        val id = intake.propose(ProposalOrigin.NL_TEXT, null, listOf(row("a", 45_000), Proposal.CopyBudgets("c"))).single()
        val result = service.confirm(id)
        assertEquals(PennyResult.Err(PennyError.NotAllowed(ProposalService.KIND_NOT_SAVABLE)), result)
        assertTrue(ledger.saved.isEmpty())
        assertEquals(BatchStatus.OPEN, store.get(id)?.status)
    }

    @Test fun anEditCannotChangeARowsKind() = runTest {
        val id = batch(row("a", 45_000))
        val result = service.edit(id, Proposal.CopyBudgets("a"))
        assertEquals(PennyResult.Err(PennyError.Conflict(ProposalService.KIND_CHANGED)), result)
        assertTrue(store.get(id)!!.proposals.single() is Proposal.Log)
    }

    @Test fun confirmingTwiceSavesOnce() = runTest {
        val id = batch(row("a", 45_000))
        service.confirm(id)
        assertEquals(0, (service.confirm(id) as PennyResult.Ok).value.count)
        assertEquals(1, ledger.saved.size)
    }

    @Test fun aRefusedRowRollsTheWholeBatchBackAndKeepsItOpen() = runTest {
        val id = batch(row("a", 45_000), row("b", 13), row("c", 9_000, category = null, newCategory = "Pet care"))
        val result = service.confirm(id)
        assertIs<PennyResult.Err>(result)
        assertTrue(ledger.saved.isEmpty())
        assertTrue(categories.created.isEmpty())
        assertEquals(BatchStatus.OPEN, store.get(id)?.status)
    }

    @Test fun aNewCategoryIsCreatedOnceOnConfirmWithAPickedIconAndUsedByEveryRowThatNamedIt() = runTest {
        val id = batch(row("a", 9_000, category = null, newCategory = "Pet care"), row("b", 3_000, category = null, newCategory = "pet care"))
        service.confirm(id)
        assertEquals(1, categories.created.size)
        assertEquals("tabler:pets", categories.created.single().icon)
        assertEquals(setOf("new-1"), ledger.saved.values.map { it.first.categoryId }.toSet())
    }

    @Test fun incompleteRowsAreLeftOutAndAnEmptyBatchCannotBeSaved() = runTest {
        val id = batch(row("a", 45_000), row("b", null))
        assertEquals(1, (service.confirm(id) as PennyResult.Ok).value.count)
        val none = batch(row("c", null))
        assertIs<PennyResult.Err>(service.confirm(none))
    }

    @Test fun aRowThatStoppedBeingValidSinceItWasShownBlocksTheSaveAndIsMarked() = runTest {
        val id = batch(row("a", 45_000, category = "transport"))
        facts.categories = facts.categories.filterNot { it.id == "transport" }
        assertIs<PennyResult.Err>(service.confirm(id))
        assertTrue(ledger.saved.isEmpty())
        assertEquals(FieldFlag.EMPTY, store.get(id)!!.logs.single().flags[EntryField.CATEGORY])
    }

    @Test fun onlyAFieldTheUserChangedByHandIsLearned() = runTest {
        val id = batch(row("a", 12_000, category = "food", words = "Rapido 120"), row("b", 45_000, words = "lunch 450"))
        val first = store.get(id)!!.logs.first()
        service.edit(id, first.copy(categoryId = "transport"))
        service.confirm(id)
        assertEquals(listOf(Triple(PreferenceKind.WORD_TO_CATEGORY, "rapido", "transport")), learned.recorded)
        assertTrue(ledger.saved.getValue("a").first.editedBeforeSave)
    }

    @Test fun aGuessedCategoryLeftAsItWasStillShowsUnderToReview() = runTest {
        val guessed = row("a", 45_000).copy(flags = mapOf(EntryField.CATEGORY to FieldFlag.GUESSED))
        val id = batch(guessed)
        service.confirm(id)
        assertEquals(mapOf("a" to ReviewReason.CATEGORY_GUESSED), marks.byTxn)
    }

    @Test fun undoRemovesTheWholeBatch() = runTest {
        val id = batch(row("a", 45_000), row("b", 12_000))
        service.confirm(id)
        assertIs<PennyResult.Ok<Unit>>(service.undo(id))
        assertTrue(ledger.saved.isEmpty())
        assertEquals(BatchStatus.UNDONE, store.get(id)?.status)
    }

    @Test fun removingTheLastRowOrDiscardingDeletesTheBatchAndItsTranscript() = runTest {
        val id = batch(row("a", 45_000))
        service.remove(id, "a")
        assertNull(store.get(id))
        val other = batch(row("b", 1_000))
        service.discard(other)
        assertNull(store.get(other))
        assertTrue(ledger.saved.isEmpty())
    }

    @Test fun fc161_aBigBatchIsSplitIntoBatchesOfFifteen() = runTest {
        val ids = intake.propose(ProposalOrigin.VOICE, null, (1..20).map { row("r$it", 1_000L * it) })
        assertEquals(listOf(15, 5), ids.map { store.get(it)!!.proposals.size })
    }

    @Test fun newChatRowsJoinTheOpenBatchUpToFifteenAndTheRestStartANewOne() = runTest {
        val first = intake.propose(ProposalOrigin.NL_TEXT, null, (1..12).map { row("r$it", 1_000L * it) }).single()
        val ids = intake.append(first, ProposalOrigin.NL_TEXT, null, (13..17).map { row("r$it", 1_000L * it) })
        assertEquals(first, ids.first())
        assertEquals(listOf(15, 2), ids.map { store.get(it)!!.proposals.size })
    }

    @Test fun rowsForABatchThatIsNoLongerOpenStartANewOne() = runTest {
        val ids = intake.append("gone", ProposalOrigin.NL_TEXT, null, listOf(row("a", 45_000)))
        assertEquals(1, ids.size)
        assertTrue(ids.single() != "gone")
    }

    @Test fun aManualSaveStillSkipsReview() = runTest {
        val draft = TransactionDraft("m", AddMode.EXPENSE, Money(100), categoryId = "food")
        executor.execute(LogTransactionAction.NAME, draft, ActionContext.MANUAL)
        assertTrue("m" in ledger.saved)
        assertTrue(store.batches.value.isEmpty())
    }

    @Test fun theProposalIdIsTheConfirmation() = runTest {
        val confirmations = mutableListOf<Confirmation?>()
        val probe = object : app.pennypulse.core.actions.Action<TransactionDraft, SaveSummary> {
            override val spec = LogTransactionAction(ledger).spec

            override suspend fun run(input: TransactionDraft, ctx: ActionContext): PennyResult<SaveSummary> {
                confirmations += ctx.confirmedBy
                return ledger.saveTransaction(input)
            }
        }
        val probing = ProposalService(
            store,
            validator,
            ActionExecutor(SetActionCatalog(setOf(probe)), PolicyEngine { GateDecision.Allowed }, intake),
            Atomic(),
            marks,
            learned,
            icons,
        )
        probing.confirm(batch(row("a", 45_000)))
        assertEquals(listOf<Confirmation?>(Confirmation.Proposal("a")), confirmations)
    }

    /** P13 part G: a confirm card of settings by chat is saved by Save, through the action, with the card as the confirmation. */
    @Test fun aSavedConfirmCardRunsItsSettingActionWithTheCardAsConfirmation() = runTest {
        val seen = mutableListOf<Triple<String, Any?, Confirmation?>>()
        fun probe(name: String) = object : app.pennypulse.core.actions.Action<Any, Unit> {
            override val spec = app.pennypulse.core.actions.ActionSpec(
                app.pennypulse.core.actions.ActionName(name),
                app.pennypulse.core.actions.ActionKind.WRITE,
                app.pennypulse.core.actions.FeatureKey.SCREENS_ALL,
                lockSafe = false,
                outputFields = emptyList(),
            )

            override suspend fun run(input: Any, ctx: ActionContext): PennyResult<Unit> {
                seen += Triple(name, input, ctx.confirmedBy)
                return PennyResult.Ok(Unit)
            }
        }
        val settingsExecutor =
            ActionExecutor(SetActionCatalog(setOf(probe("set_preference"), probe("change_salary_date"))), PolicyEngine { GateDecision.Allowed }, intake)
        val unused = object : app.pennypulse.domain.port.ThemePreference {
            override val theme = MutableStateFlow(app.pennypulse.domain.theme.ThemeId.MIDNIGHT)

            override suspend fun set(theme: app.pennypulse.domain.theme.ThemeId) = Unit
        }
        val afterLog = object : app.pennypulse.domain.rules.AfterLogPreferences {
            override val prefs = MutableStateFlow(app.pennypulse.domain.rules.AfterLogPrefs())

            override suspend fun set(prefs: app.pennypulse.domain.rules.AfterLogPrefs) = Unit
        }
        val look = object : app.pennypulse.domain.chat.ChatPreferences {
            override val background = MutableStateFlow(app.pennypulse.domain.chat.ChatBackground.TRANSLUCENT)

            override suspend fun set(background: app.pennypulse.domain.chat.ChatBackground) = Unit
        }
        val profile = object : app.pennypulse.domain.port.ProfileReader {
            override val profile = MutableStateFlow<app.pennypulse.domain.settings.Profile?>(null)
        }
        val chatSettings = app.pennypulse.core.actions.settings.ChatSettings(settingsExecutor, unused, afterLog, look, profile) { "x" }
        val withSettings = ProposalService(store, validator, executor, Atomic(), marks, learned, icons, chatSettings)

        val id = intake.propose(
            ProposalOrigin.NL_TEXT,
            null,
            listOf(Proposal.SettingChange("card-1", "monthly_income", "6000000"), Proposal.SettingChange("card-2", "salary_date", "5")),
        ).single()
        val saved = assertIs<PennyResult.Ok<SavedBatch>>(withSettings.confirm(id)).value
        assertEquals(2, saved.count)
        assertEquals(
            listOf("set_preference" to Confirmation.Proposal("card-1"), "change_salary_date" to Confirmation.Proposal("card-2")),
            seen.map { it.first to it.third },
        )
        assertEquals(BatchStatus.CONFIRMED, store.get(id)?.status)

        // Without the settings engine a card cannot be saved at all, and nothing else in the batch is saved either.
        val id2 = intake.propose(ProposalOrigin.NL_TEXT, null, listOf(row("b", 1_000), Proposal.SettingChange("card-3", "monthly_income", "5000000"))).single()
        assertEquals(PennyResult.Err(PennyError.NotAllowed(ProposalService.KIND_NOT_SAVABLE)), service.confirm(id2))
        assertTrue(ledger.saved.isEmpty())
    }

    /** P13 part G, AI-U06: a confirmed setup batch runs categories, accounts, the copy and then the limits, each through its action with the row as confirmation. */
    @Test fun aSavedSetupBatchRunsItsActionsInTheOrderThatGivesTheRightResult() = runTest {
        val seen = mutableListOf<Pair<String, Any?>>()
        val confirmedBy = mutableListOf<Confirmation?>()
        fun probe(name: String, result: Any? = Unit) = object : app.pennypulse.core.actions.Action<Any, Any?> {
            override val spec = app.pennypulse.core.actions.ActionSpec(
                app.pennypulse.core.actions.ActionName(name),
                app.pennypulse.core.actions.ActionKind.WRITE,
                app.pennypulse.core.actions.FeatureKey.SCREENS_ALL,
                lockSafe = false,
                outputFields = emptyList(),
            )

            override suspend fun run(input: Any, ctx: ActionContext): PennyResult<Any?> {
                seen += name to input
                confirmedBy += ctx.confirmedBy
                return PennyResult.Ok(result)
            }
        }
        val setupExecutor = ActionExecutor(
            SetActionCatalog(
                setOf(
                    CreateCategoryAction(categories),
                    probe("create_account", "acc-new"),
                    probe("copy_budgets_from_last_month", 3),
                    probe("set_budget"),
                    LogTransactionAction(ledger),
                ),
            ),
            PolicyEngine { GateDecision.Allowed },
            intake,
        )
        val chatSetup = ChatSetup(
            setupExecutor,
            object : app.pennypulse.domain.port.PeriodNavigator {
                override suspend fun prepareCurrent() = "2026-11"

                override suspend fun previousPeriodId(fromId: String): String? = null

                override suspend fun nextPeriodId(fromId: String): String? = null
            },
            CategoryMaker(setupExecutor, icons),
            clock,
        )
        val withSetup = ProposalService(store, validator, setupExecutor, Atomic(), marks, learned, icons, setup = chatSetup)

        // Said in the "wrong" order on purpose: the limit first, the category last.
        val id = intake.propose(
            ProposalOrigin.NL_TEXT,
            null,
            listOf(
                Proposal.SetLimit("limit-food", "food", Money(800_000)),
                Proposal.SetLimit("limit-gym", null, Money(300_000), newCategoryName = "Gym"),
                Proposal.CopyBudgets("copy"),
                Proposal.CreateAccount("acc", "SBI", "bank", Money(5_000_000)),
                Proposal.CreateCategory("cat", "Pet care", income = false),
            ),
        ).single()
        val result = assertIs<PennyResult.Ok<SavedBatch>>(withSetup.confirm(id)).value
        assertEquals(5, result.count)
        assertEquals(listOf("Pet care", "Gym"), categories.created.map { it.name }, "the categories said are made before the one a limit names")
        assertEquals(
            listOf("create_account", "copy_budgets_from_last_month", "set_budget", "set_budget"),
            seen.map { it.first },
            "new categories and accounts, then the copy, then the limits",
        )
        val limits = seen.filter { it.first == "set_budget" }.map { it.second as app.pennypulse.domain.budget.LimitChange }
        assertEquals(listOf("food" to 800_000L, "new-2" to 300_000L), limits.map { it.key.categoryId to it.limit.minor })
        assertEquals("2026-11", limits.first().key.periodId)
        assertEquals("2026-11", seen.first { it.first == "copy_budgets_from_last_month" }.second)
        assertTrue(confirmedBy.all { it is Confirmation.Proposal }, "every write carries a row as its confirmation")
        assertEquals(BatchStatus.CONFIRMED, store.get(id)?.status)
    }

    private fun debtService(): ProposalService {
        val setupExecutor = ActionExecutor(SetActionCatalog(setOf(CreateCategoryAction(categories))), PolicyEngine { GateDecision.Allowed }, intake)
        val navigator = object : app.pennypulse.domain.port.PeriodNavigator {
            override suspend fun prepareCurrent() = "2026-11"

            override suspend fun previousPeriodId(fromId: String): String? = null

            override suspend fun nextPeriodId(fromId: String): String? = null
        }
        val chatSetup = ChatSetup(setupExecutor, navigator, CategoryMaker(setupExecutor, icons), clock)
        return ProposalService(store, validator, setupExecutor, Atomic(), marks, learned, icons, setup = chatSetup)
    }

    /** P18 Phase 4: the reviewed debt row saves through the existing `create_category` with the Debt bucket and the schedule the draft means today. */
    @Test fun aSavedDebtRowCreatesTheCategoryThroughCreateCategoryWithItsScheduleAndTheDebtBucket() = runTest {
        val draft = DebtDraft(DebtType.EMI, amount = "4200", emisLeft = "14", dueDay = "5")
        val id = intake.propose(
            ProposalOrigin.NL_TEXT,
            null,
            listOf(Proposal.CreateCategory("debt", "Bike loan", income = false, bucket = Bucket.DEBT, debt = draft)),
        ).single()
        assertIs<PennyResult.Ok<SavedBatch>>(debtService().confirm(id))
        val made = categories.created.single()
        assertEquals("Bike loan", made.name)
        assertEquals(Bucket.DEBT, made.bucket)
        assertEquals(DebtType.EMI.defaultIcon, made.icon)
        assertEquals(draft.toInput(DebtSchedule(clock)), made.debt)
        assertEquals(Money.rupees(4_200), made.debt!!.emiAmount)
        assertEquals(YearMonth.from(LocalDate.now(clock)).plusMonths(13), made.debt!!.lastDueMonth)
    }

    @Test fun aDebtRowThatFailsTheDebtValidatorIsNotSavedAndTheFormShowsTheFlaggedField() = runTest {
        val flagged = Proposal.CreateCategory("fees", "Fees", income = false, bucket = Bucket.DEBT, debt = DebtDraft(DebtType.ONE_TIME, amount = "9000"))
        val id = intake.propose(ProposalOrigin.NL_TEXT, null, listOf(flagged)).single()
        assertEquals(
            listOf(DebtField.DUE_ON),
            (store.get(id)!!.proposals.single() as Proposal.CreateCategory).debtProblems.map { it.field },
            "the form is shown with the field flagged",
        )
        assertIs<PennyResult.Err>(debtService().confirm(id))
        assertTrue(categories.created.isEmpty())
        assertEquals(BatchStatus.OPEN, store.get(id)?.status)
    }

    @Test fun anAlreadyThereCategoryIsSkippedAndAnIncompleteLimitKeepsTheBatchFromSavingAnythingStale() = runTest {
        val id = intake.propose(
            ProposalOrigin.NL_TEXT,
            null,
            listOf(Proposal.CreateCategory("there", "Food", income = false), Proposal.CopyBudgets("copy")),
        ).single()
        // Food exists, so that row is not ready; the copy is. Setup rows cannot be saved without the setup engine: refused whole.
        assertEquals(PennyResult.Err(PennyError.NotAllowed(ProposalService.KIND_NOT_SAVABLE)), service.confirm(id))
        assertEquals(BatchStatus.OPEN, store.get(id)?.status)
    }

    /** P13 part G, AI-U07: a saved edit row runs `edit_transaction` with the row as confirmation; a batch with an edit cannot be "undone" as if it were entries. */
    @Test fun aSavedEditRowChangesItsEntryThroughTheActionAndIsNotUndoable() = runTest {
        val edited = mutableListOf<Pair<String, TxnEdit>>()
        val confirmedBy = mutableListOf<Confirmation?>()
        val editor = object : TransactionWriter {
            override suspend fun saveTransaction(draft: TransactionDraft): PennyResult<SaveSummary> = error("unused")

            override suspend fun editTransaction(id: String, edit: TxnEdit): PennyResult<Unit> = PennyResult.Ok(Unit).also { edited += id to edit }
        }
        val spy = object : app.pennypulse.core.actions.Action<app.pennypulse.core.actions.records.EditTransactionInput, Unit> {
            private val real = app.pennypulse.core.actions.records.EditTransactionAction(editor)
            override val spec = real.spec

            override suspend fun run(input: app.pennypulse.core.actions.records.EditTransactionInput, ctx: ActionContext): PennyResult<Unit> {
                confirmedBy += ctx.confirmedBy
                return real.run(input, ctx)
            }
        }
        val editExecutor =
            ActionExecutor(
                SetActionCatalog(setOf(spy, LogTransactionAction(ledger), DeleteTransactionAction(ledger))),
                PolicyEngine {
                    GateDecision.Allowed
                },
                intake,
            )
        val editing = ProposalService(store, validator, editExecutor, Atomic(), marks, learned, icons)
        val before = app.pennypulse.domain.review.EntryValues(Money(45_000), "food", "hdfc", LocalDate.parse("2026-11-20"), "dinner")
        val id = intake.propose(ProposalOrigin.NL_TEXT, null, listOf(Proposal.EditEntry("edit-1", "t9", before, before.copy(amount = Money(30_000))))).single()

        val saved = assertIs<PennyResult.Ok<SavedBatch>>(editing.confirm(id)).value
        assertEquals(1, saved.count)
        assertEquals(false, saved.undoable, "undo would only soft-delete logged entries, so an edit batch offers none")
        assertEquals(listOf("t9"), edited.map { it.first })
        assertEquals(Money(30_000), edited.single().second.amount)
        assertEquals(listOf<Confirmation?>(Confirmation.Proposal("edit-1")), confirmedBy)
        assertEquals(PennyResult.Err(PennyError.Conflict(ProposalService.NOT_UNDOABLE)), editing.undo(id))
        assertEquals(BatchStatus.CONFIRMED, store.get(id)?.status, "the batch stays as saved")
    }

    @Test fun anEditThatChangesNothingIsNotReadyToSave() = runTest {
        val same = app.pennypulse.domain.review.EntryValues(Money(45_000), "food", "hdfc", LocalDate.parse("2026-11-20"), "dinner")
        assertEquals(false, Proposal.EditEntry("e", "t", same, same).isComplete)
    }

    /** P17 part G: choice rows save through their actions with the row as the confirmation, and only on Save. */
    @Test fun savedChoiceRowsReachTheStoreOnlyOnSaveAndAreNotUndoable() = runTest {
        val written = mutableListOf<String>()
        val choices = object : SpendChoiceStore {
            override fun observe() = flowOf(SpendChoiceData())

            override suspend fun load() = SpendChoiceData()

            override suspend fun savePreference(preference: SpendPreference) = Unit.also { written += "preference ${preference.key}" }

            override suspend fun saveLabel(label: BehaviourLabel) = Unit.also { written += "label ${label.label}" }

            override suspend fun dismiss(signature: String, until: LocalDate?) = Unit.also { written += "hide $signature" }

            override suspend fun removePreference(target: PreferenceTarget, key: String, periodId: String?) = error("unused")

            override suspend fun removeLabel(signature: String, kind: LabelKind) = error("unused")

            override suspend fun restore(signature: String) = error("unused")

            override suspend fun clear() = error("unused")
        }
        val choiceExecutor = ActionExecutor(
            SetActionCatalog(setOf(SetSpendPreferenceAction(choices), ConfirmLabelAction(choices), DismissFindingAction(choices))),
            PolicyEngine { GateDecision.Allowed },
            intake,
        )
        val saving = ProposalService(store, validator, choiceExecutor, Atomic(), marks, learned, icons)
        val rows = listOf(
            ChoiceProposal.Preference("p", SpendPreference(PreferenceTarget.CATEGORY, "food", PreferenceValue.Protect, null), "Food: keep"),
            ChoiceProposal.Label("l", BehaviourLabel("sig", LabelKind.PATTERN, "office tea"), "Call it office tea"),
            ChoiceProposal.Dismiss("d", "sig", "Don't show it again"),
        )
        val id = intake.propose(ProposalOrigin.NL_TEXT, null, rows).single()
        assertTrue(written.isEmpty(), "a row in the form has saved nothing")

        val saved = assertIs<PennyResult.Ok<SavedBatch>>(saving.confirm(id)).value
        assertEquals(3, saved.count)
        assertEquals(false, saved.undoable)
        assertEquals(false, saved.inRecords, "choices add nothing to Records, so the note mustn't say they did")
        assertEquals(listOf("preference food", "label office tea", "hide sig"), written)
    }
}
