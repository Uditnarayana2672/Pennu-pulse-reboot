package app.pennypulse.core.ai.harness

import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.behaviour.BehaviourLoader
import app.pennypulse.core.actions.behaviour.DiagnoseSpendingAction
import app.pennypulse.core.actions.behaviour.DismissFindingAction
import app.pennypulse.core.actions.behaviour.ProfileCache
import app.pennypulse.core.actions.behaviour.SetSpendPreferenceAction
import app.pennypulse.core.actions.behaviour.SpendForecastAction
import app.pennypulse.core.actions.records.QueryLedgerAction
import app.pennypulse.core.ai.context.ContextBudget
import app.pennypulse.core.ai.context.ContextBuilder
import app.pennypulse.core.ai.context.MoneySnapshot
import app.pennypulse.core.ai.loop.AgentLoop
import app.pennypulse.core.ai.loop.AgentModel
import app.pennypulse.core.ai.loop.LedgerStore
import app.pennypulse.core.ai.loop.LoopLimits
import app.pennypulse.core.ai.models.AgentMetrics
import app.pennypulse.core.ai.playbook.PlaybookLibrary
import app.pennypulse.core.ai.playbook.PlaybookRunner
import app.pennypulse.core.ai.playbook.SlotResolver
import app.pennypulse.core.ai.tools.AppActionProvider
import app.pennypulse.core.ai.tools.ToolCatalog
import app.pennypulse.core.ai.tools.ToolsetSelector
import app.pennypulse.core.ai.workflow.WorkflowLibrary
import app.pennypulse.core.ai.workflow.WorkflowRunner
import app.pennypulse.domain.ai.AccountOption
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.LinkKind
import app.pennypulse.domain.behaviour.LinkRequest
import app.pennypulse.domain.behaviour.LinkSide
import app.pennypulse.domain.behaviour.LinkedMoney
import app.pennypulse.domain.behaviour.PreferenceTarget
import app.pennypulse.domain.behaviour.PreferenceValue
import app.pennypulse.domain.budget.BoardLimit
import app.pennypulse.domain.budget.BoardView
import app.pennypulse.domain.budget.BudgetBoardBuilder
import app.pennypulse.domain.budget.LimitKey
import app.pennypulse.domain.budget.LimitSeed
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.chat.ChatMessage
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatStore
import app.pennypulse.domain.chat.ChatSummary
import app.pennypulse.domain.chat.Trace
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.lock.AppLockState
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryStats
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.BudgetBoardReader
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.port.LedgerHistory
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.ChoiceProposal
import app.pennypulse.domain.review.ReviewMarks
import app.pennypulse.domain.review.ReviewReason
import app.pennypulse.formats.ConfigPayloadParser
import app.pennypulse.formats.FormatJson
import app.pennypulse.formats.PlaybookFile
import app.pennypulse.formats.VisualCodec
import app.pennypulse.formats.VisualSpec
import app.pennypulse.formats.WorkflowFile
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/**
 * P17 part F through the real chat entry point: the shipped playbook, the real engine and skills over a fake ledger, the real
 * loop and privacy floor, and a scripted model. LLD 23 §14 "Follow-up chain", SB3 and DS-21.
 */
class DiagnoseSpendingFlowTest {
    @get:Rule val dir = TemporaryFolder()

    private val clock = MutableClock(Instant.parse("2026-11-24T10:00:00Z"))
    private fun d(s: String) = LocalDate.parse(s)
    private val periods = (8..11).map { m -> PeriodSpan("p$m", LocalDate.of(2026, m, 1), LocalDate.of(2026, m, 1).plusMonths(1).minusDays(1)) }

    private val txns = mutableListOf<LedgerEntry>()

    private fun spend(date: LocalDate, rupees: Long, category: String, note: String?, id: String = "txn-secret-${txns.size}") {
        val name = category.replaceFirstChar(Char::uppercase)
        txns += LedgerEntry(
            RecordTxn(
                id, "out", null,
                Money.rupees(
                    rupees,
                ),
                date, Instant.EPOCH, date, Instant.EPOCH, "manual", false, category, name, null, "WANTS", note, null, null, null, 1,
            ),
            null,
            false,
        )
    }

    private fun word(i: Int) = "${'a' + i / 26}${'a' + i % 26}"

    init {
        var day = d("2026-08-01")
        var i = 0
        while (day <= d("2026-11-24")) {
            spend(day, 250, "food", "meal ${word(i)}")
            i++
            day = day.plusDays(1)
        }
        (8..11).forEach { spend(LocalDate.of(2026, it, 1), 12_000, "emi", null) }
        spend(d("2026-11-21"), 3_000, "food", "dinner with friends", "txn-secret-dinner")
    }

    private val categories = listOf("food" to null, "emi" to "emi_loans")

    /** Categories the user made themselves: no template, so nobody has said whether they can be reduced. */
    private val ownCategories = mutableSetOf<String>()
    private val choices = FakeChoices()
    private val desk = FakeDesk()

    private fun side(id: String) = txns.first { it.txn.id == id }.txn.let {
        LinkSide(it.id, it.amount, it.occurredOn, it.categoryId, it.categoryName, null, it.note)
    }
    private val links = FakeLinks { LinkedMoney(LinkKind.REPAYMENT, it.amount, side(it.fromId), side(it.toId)) }
    private val limits = mapOf("food" to 8_000L, "emi" to 12_000L)

    private val ledger = object : LedgerReader {
        override suspend fun history() = LedgerHistory(periods, d("2026-08-01"))

        override suspend fun entries(from: LocalDate, to: LocalDate) = txns.filter { it.txn.occurredOn in from..to }

        override suspend fun entry(id: String) = null
    }

    private val board = object : BudgetBoardReader {
        override fun observeBoard(periodId: String): Flow<BoardView?> {
            val span = periods.firstOrNull { it.id == periodId } ?: return flowOf(null)
            val pct = BucketPercentages(50, 30, 15, 5)
            val rows = categories.map { (id, template) ->
                val spent = txns.filter { it.txn.categoryId == id && it.txn.occurredOn in span }.sumOf { it.txn.amount.minor }
                BoardLimit(
                    id, id.replaceFirstChar(Char::uppercase), "i", Bucket.NEEDS, if (template == null) 3 else 1,
                    Money.rupees(limits.getValue(id)), Money.ZERO, Money(spent), RolloverMode.NONE,
                    templateKey = (template ?: id).takeIf {
                        id !in ownCategories
                    },
                    fixed = template != null,
                )
            }
            val model = BudgetBoardBuilder.build(span, d("2026-11-24"), Money.rupees(50_000), pct, rows, emptyList(), false)
            return flowOf(BoardView(periodId, span, false, true, true, false, pct, model))
        }

        override suspend fun limitSeed(key: LimitKey): LimitSeed? = null
    }
    private val navigator = object : PeriodNavigator {
        override suspend fun prepareCurrent() = "p11"

        override suspend fun previousPeriodId(fromId: String) = null

        override suspend fun nextPeriodId(fromId: String) = null
    }
    private val categoryReader = object : CategoryReader {
        override fun observe(kind: CategoryKind): Flow<List<CategoryWithStats>> = flowOf(
            categories.map { (id, template) ->
                CategoryWithStats(
                    Category(
                        id, id.replaceFirstChar(Char::uppercase), null, "i", "c", CategoryKind.EXPENSE, null, 3, false, false, false,
                        templateKey = (template ?: id).takeIf { id !in ownCategories },
                    ),
                    CategoryStats(0, Money.ZERO, null),
                )
            },
        )

        override suspend fun get(id: String) = null

        override suspend fun transactionCount(id: String) = 0
    }

    private val policy = PolicyEngine { GateDecision.Allowed }
    private lateinit var executor: ActionExecutor
    private var revision = 0L
    private val loader =
        BehaviourLoader(ledger, board, navigator, categoryReader, { BehaviourRules() }, ProfileCache { revision++ }, clock, choices = choices, links = links)
    private val actions =
        SetActionCatalog(
            setOf(
                DiagnoseSpendingAction(loader),
                SpendForecastAction(loader),
                QueryLedgerAction(ledger),
                SetSpendPreferenceAction(choices),
                DismissFindingAction(choices),
            ),
        )

    private val payload = (ConfigPayloadParser.parse(File("../../../config/source/test.json").readBytes()) as PennyResult.Ok).value
    private val playbooks = (payload.playbooks as JsonArray).map { FormatJson.decodeFromJsonElement(PlaybookFile.serializer(), it) }
    private val workflows = (payload.workflows as JsonArray).map { FormatJson.decodeFromJsonElement(WorkflowFile.serializer(), it) }

    private val sent = mutableListOf<String>()
    private var reply: String? = null

    /** A recorded turn that rewords what this request really held: it is given the engine's lines, amounts as references. */
    private var rewrite: ((String) -> String)? = null

    /** Words the user taught Penny for their "hdfc" account. */
    private var accountWords = emptyList<String>()
    private val model = ScriptedModel()
    private val messages = mutableListOf<ChatMessage>()
    private var storedSummary: ChatSummary? = null

    private val chats = object : ChatStore {
        override fun observeCurrent(): Flow<List<ChatMessage>> = flowOf(messages.toList())

        override suspend fun append(role: ChatRole, text: String, trace: Trace?, visuals: List<String>, proposalBatchId: String?) = error(
            "The harness doesn't write chat",
        )

        override suspend fun startNew() = Unit

        override suspend fun deleteBefore(cutoff: Instant) = 0

        override suspend fun deleteAll() = Unit
    }
    private val noMarks = object : ReviewMarks {
        override fun observe(): Flow<Map<String, ReviewReason>> = flowOf(emptyMap())

        override suspend fun mark(txnId: String, reason: ReviewReason) = Unit

        override suspend fun clear(txnId: String) = Unit
    }

    private var requests = 0
    private val harness: Harness by lazy { build() }

    private fun build(): Harness {
        executor = ActionExecutor(actions, policy) { _, _, _ -> error("No writes") }
        val provider = AppActionProvider(actions, executor, ledger, policy)
        val tools = ToolCatalog(provider)
        val selector = ToolsetSelector(tools, policy)
        val lock = AppLockState { false }
        val loop = AgentLoop(
            tools, selector,
            // The budgets the app ships with (Free): an answer that doesn't fit them never reaches the model.
            ContextBuilder({ ContextBudget.from(payload, it) }),
            AgentModel { _, body ->
                sent += body.toString()
                rewrite?.let { written(it(engineLines(body))) } ?: reply
            },
            LedgerStore(dir.root, kotlinx.coroutines.Dispatchers.Unconfined), lock, clock, { LoopLimits.from(it) }, { false }, { null },
        )
        val books = PlaybookLibrary({ playbooks }, tools, "0.3.0")
        val library = WorkflowLibrary({ workflows }, actions, "0.3.0", books)
        val texts = Texts()
        val gate = Fixture.allowAll
        val runner = WorkflowRunner(library, executor, actions, navigator, gate, texts)
        val snapshot = MoneySnapshot(executor, ledger, navigator, noMarks, clock, lock)
        var rows = 0
        val choiceDesk = SpendChoiceDesk(executor, choices, desk) { "choice-${++rows}" }
        val play = PlaybookRunner(tools, selector, loop, desk, IdGenerator { "row" }, SlotResolver.NONE, navigator, texts, lock)
        val grouped = GroupedQuestions(
            loop, library, runner, selector, snapshot, chats, { "free" }, clock, lock, books, play, gate, { false }, { "sid" }, tools,
            choices = choiceDesk, summaryOf = { storedSummary },
        )
        val context = HarnessContext {
            ContextSnapshot(
                language = Language.EN,
                today = d("2026-11-24"),
                categories = listOf(CategoryOption("food", "Food", false), CategoryOption("emi", "EMI", false)),
                accounts = listOf(AccountOption("bank", "hdfc", true)),
                accountAliases = mapOf("bank" to accountWords),
            )
        }
        return Harness(
            context, model, UnderstandingValidator(library, gate), Router(Fixture.ids()), desk, gate, clock, { "req-${++requests}" },
            texts = texts, grouped = grouped, choices = choiceDesk,
        )
    }

    /** The model understands the message as these questions: (the words of the segment, the workflow it picks). */
    private fun understands(vararg parts: Pair<String, String?>) {
        model.onCall = {}
        model.next = { input ->
            PennyResult.Ok(Understanding(parts.map { (words, workflow) -> segment(input, words, workflow) }, "fake"))
        }
    }

    private fun segment(input: PreparedInput, words: String, workflow: String?): Segment {
        val start = input.text.indexOf(words).also { require(it >= 0) }
        val range = input.words.indices.filter { input.words[it].start >= start && input.words[it].end <= start + words.length }
        return Segment(range.first()..range.last(), Intent.QUESTION, SegmentFields.Question(workflow))
    }

    private suspend fun say(text: String): List<HarnessEvent> = harness.handle(UserMessage(text)).toList()

    private fun List<HarnessEvent>.reply() = filterIsInstance<HarnessEvent.Replied>().last()

    private fun List<HarnessEvent>.never(words: String) = assertTrue(filterIsInstance<HarnessEvent.Replied>().none { words in it.text }, words)

    private val question = "Where and when did I overspend, excluding EMI?"

    @Test fun theFollowUpChainKeepsItsScopeAndNeedsNoUnderstandingCall() = runTest {
        understands(question to "overspend_why")
        val first = say(question)
        val answer = first.reply()
        assertTrue(answer.text.startsWith("Food is "), answer.text)
        assertFalse("{" in answer.text, answer.text)
        assertFalse("Emi" in answer.text, "excluded before ranking: ${answer.text}")
        assertTrue(sent.isEmpty(), "an old overspending pick goes to the new playbook, and a lookup needs no model")
        assertEquals(1, model.calls.size)
        assertTrue(answer.chips.any { it.action == ChipAction.Say("Tell me more") }, answer.chips.toString())

        reply = null // the cloud fails on every turn from here on
        val more = say("Tell me more")
        val moreAnswer = more.reply()
        assertEquals(1, model.calls.size, "a follow-up is read on the phone")
        val draft = more.filterIsInstance<HarnessEvent.Draft>().single()
        assertEquals(draft.text, moreAnswer.text, "provider failure after local reads keeps the local answer")
        assertTrue("dinner with friends" in moreAnswer.text, moreAnswer.text)
        assertFalse(moreAnswer.text.lines().any { it in answer.text.lines() && "To review" !in it }, "only what wasn't said yet")
        assertTrue(sent.isNotEmpty())
        sent.forEach { body ->
            assertFalse("txn-secret" in body, "entry ids never leave the phone")
        }
        more.never("couldn’t finish")
        more.never("unavailable")

        val weekends = say("What about weekends?").reply()
        assertFalse("Emi" in weekends.text, "the exclusion survives the follow-up: ${weekends.text}")
        assertTrue("per weekend day" in weekends.text, weekends.text)

        val without = say("Without that dinner?").reply()
        assertEquals(1, model.calls.size)
        assertFalse("dinner with friends" in without.text, without.text)
        sent.forEach { assertFalse("txn-secret" in it, "an excluded entry's id stays on the phone") }

        val third = say("And the third highest?").reply()
        assertTrue("number 3" in third.text || "Number 3" in third.text, third.text)
    }

    @Test fun rightAfterAListOfOverrunsTheThirdIsAPlaceByOverrun() = runTest {
        understands(question to "overspend_why")
        say(question)
        val third = say("And the third highest?").reply()
        assertTrue("are over their limit" in third.text || "is over their limit" in third.text || "by overrun" in third.text, third.text)
    }

    @Test fun theModelsPolishedTextStandsOnlyWhenItPassesTheGuards() = runTest {
        understands("why is food so high" to null)
        reply = """{"action":"answer","note":"","answer":{"text":"You partied too much at Church Street.","covers":["g1"]}}"""
        val events = say("why is food so high")
        val draft = events.filterIsInstance<HarnessEvent.Draft>().single()
        assertEquals(draft.text, events.reply().text, "made-up claims are never shown")
        assertEquals(2, sent.size, "one rewrite, then the phone's answer")
    }

    @Test fun aForecastQuestionCarriesTheMonthEndChartAndCards() = runTest {
        understands("will I stay within budget" to "diagnose_spending")
        val answer = say("will I stay within budget").reply()
        val specs = answer.visuals.map { checkNotNull(VisualCodec.decode(it)) }
        assertEquals(VisualSpec.VARIANT_FORECAST, specs.first().variant)
        assertTrue(specs.size > 1, "something is heading over, so the cards come too: ${specs.map { it.variant }}")
        assertTrue(answer.text.contains("At this pace"), answer.text)
    }

    @Test fun offlineASpendingQuestionIsStillAnswered() = runTest {
        model.fail(Stop.Offline)
        val events = say("Where did I overspend this month apart from EMI?")
        assertTrue(events.none { it is HarnessEvent.Stopped }, events.toString())
        assertTrue(events.reply().text.startsWith("Food is "), events.reply().text)
        assertTrue(sent.isEmpty())
    }

    @Test fun offlineAnythingElseStillSaysItIsOffline() = runTest {
        model.fail(Stop.Offline)
        assertTrue(say("Can I afford a 10000 phone?").any { it == HarnessEvent.Stopped(Stop.Offline) })
    }

    @Test fun anEvidenceChipNamesTheDayAndHoldsItsEntries() = runTest {
        understands("which day did I spend most on food" to null)
        val chip = say("which day did I spend most on food").reply().chips.first { it.action is ChipAction.Evidence }
        assertEquals("21 Nov · ₹3,250", chip.label)
        val evidence = chip.action as ChipAction.Evidence
        assertEquals("p11", evidence.periodId)
        assertTrue("txn-secret-dinner" in evidence.entryIds)
    }

    @Test fun threeQuestionsKeepTheirOwnSectionsWhenTheCloudFails() = runTest {
        val message = "Where did I overspend apart from EMI? Can I afford a phone? Plan my budget for next month"
        understands(
            "Where did I overspend apart from EMI?" to "overspend_why",
            "Can I afford a phone?" to "can_i_spend",
            "Plan my budget for next month" to "plan_budget",
        )
        reply = null
        val answer = say(message).reply()
        assertEquals(3, answer.sections.size, answer.text)
        val spending = answer.sections.first()
        assertTrue(spending.text.startsWith("Food is "), spending.text)
        assertFalse("{" in spending.text, spending.text)
        assertTrue(answer.sections.drop(1).all { "Food is " !in it.text }, "another goal's failure never takes this answer, or copies it")
        sent.forEach { assertFalse("txn-secret" in it) }
    }

    @Test fun theFrameLapsesAfterFiveMessages() = runTest {
        understands(question to "overspend_why")
        say(question)
        understands("hello there" to null)
        repeat(6) { say("hello there") }
        val before = model.calls.size
        say("What about weekends?".also { understands(it to null) })
        assertEquals(before + 1, model.calls.size, "with no frame left, the message goes to understanding as usual")
    }

    // ------------------------------------------------------------------ P17 part G: flexibility, names and hiding (LLD 23 §7)

    /** ₹35 with nothing written, every weekday since October: a habit with no name, in a category the user made. */
    private fun smallDaily(note: String? = null) {
        ownCategories += "food"
        var day = d("2026-10-01")
        while (day <= d("2026-11-24")) {
            if (day.dayOfWeek.value <= 5) spend(day, 35, "food", note)
            day = day.plusDays(1)
        }
    }

    private fun List<HarnessEvent>.asked() = filterIsInstance<HarnessEvent.AgentAsked>().singleOrNull()?.ask

    private fun rows() = desk.proposed.flatMap { it.second }.filterIsInstance<ChoiceProposal>()

    @Test fun nothingIsAskedDuringADiagnosisAndOneQuestionFollowsWhatCanIDo() = runTest {
        smallDaily("chai")
        understands(question to "overspend_why")
        assertNull(say(question).asked(), "a diagnosis never asks")

        val cut = say("What can I do?")
        val ask = checkNotNull(cut.asked())
        assertEquals(SpendChoiceTexts.CHOICE_KIND, ask.kind)
        assertEquals(listOf("Usually flexible", "Only this month", "Keep them"), ask.options.map { it.label })
        assertTrue("chai" in ask.text && "₹" in ask.text, ask.text)
        assertTrue(choices.data.value.preferences.isEmpty(), "asking saves nothing")

        val answered = say("Only this month")
        val saved = choices.data.value.preferences.single()
        assertEquals(PreferenceValue.Flexibility(4), saved.value)
        assertEquals("p11", saved.periodId)
        assertNull(answered.asked())
        assertTrue("half as often" in answered.reply().text, answered.reply().text)
        assertEquals(1, model.calls.size, "the answer reruns on the phone under the same request")

        assertNull(say("What can I do?").asked(), "once answered it isn't asked again")
    }

    @Test fun keepThemIsAUsualChoiceAndTheHabitIsNeverSuggestedAgain() = runTest {
        smallDaily("chai")
        understands(question to "overspend_why")
        say(question)
        say("What can I do?")
        say("Keep them")
        val saved = choices.data.value.preferences.single()
        assertEquals(PreferenceValue.Protect, saved.value)
        assertNull(saved.periodId)
        val again = say("What can I do?")
        assertNull(again.asked())
        assertFalse("half as often" in again.reply().text, again.reply().text)
    }

    @Test fun aQuestionLeftUnansweredDoesNotBlockTheNextFollowUp() = runTest {
        smallDaily("chai")
        understands(question to "overspend_why")
        say(question)
        checkNotNull(say("What can I do?").asked())
        val weekends = say("What about weekends?")
        assertTrue("weekend" in weekends.reply().text, weekends.reply().text)
        assertEquals(1, model.calls.size)
        assertTrue(choices.data.value.preferences.isEmpty())
    }

    @Test fun typedCommandsBecomeReviewRowsAndSaveNothingBySelf() = runTest {
        smallDaily("chai")
        understands(question to "overspend_why")
        say(question)
        say("Tell me more")
        say("What can I do?")
        val keep = say("keep it this month")
        // While Penny's question is open, those words answer it: protect, this period only.
        val saved = choices.data.value.preferences.single()
        assertEquals(PreferenceValue.Protect, saved.value)
        assertEquals("p11", saved.periodId)
        assertTrue(keep.filterIsInstance<HarnessEvent.Proposed>().isEmpty())

        say("keep food this month")
        val row = rows().single() as ChoiceProposal.Preference
        assertEquals(PreferenceTarget.CATEGORY, row.preference.target)
        assertEquals("p11", row.preference.periodId)
        assertEquals(1, choices.data.value.preferences.size, "the row isn't saved until the user saves it")

        say("don't show this again")
        assertTrue(rows().last() is ChoiceProposal.Dismiss, rows().toString())
        assertTrue(choices.data.value.dismissals.isEmpty())
        assertEquals(1, model.calls.size, "commands are read on the phone")
    }

    @Test fun thisMeansWhatTheLatestAnswerToldNotTheOldestThingInTheThread() = runTest {
        smallDaily("chai")
        spend(d("2026-11-14"), 3_000, "food", "party order")
        understands(question to "overspend_why")
        say(question)
        val told = mutableListOf<String>()
        // Ask for more until an answer tells of the habit; by then the one-off has long been told.
        repeat(4) { if (told.none { "chai" in it }) told += say("Tell me more").reply().text }
        assertTrue("chai" in told.last() && "party order" !in told.last(), told.toString())

        say("don't show this again")
        val row = rows().last() as ChoiceProposal.Dismiss
        assertTrue("chai" in row.title, "${row.title} after: ${told.last()}")
    }

    @Test fun anUnnamedHabitIsAskedAboutByNameOnceAndOnlyWhenTheUserAsksAboutIt() = runTest {
        smallDaily()
        val about = "what are my 35 payments, my habits"
        understands(about to "diagnose_spending")
        val first = say(about)
        val ask = checkNotNull(first.asked()) { first.reply().text }
        assertEquals(SpendChoiceTexts.NAME_KIND, ask.kind)
        assertEquals("What do you call these ₹35 payments?", ask.text)

        say("office tea")
        val row = rows().single() as ChoiceProposal.Label
        assertEquals("office tea", row.label.label)
        assertTrue(choices.data.value.labels.isEmpty(), "the name waits in the review form")

        assertNull(say(about).asked(), "asked once per habit")
    }

    // ------------------------------------------------------------------ P17 part H: money that came back (LLD 23 §4.4)

    private fun cameIn(rupees: Long, note: String) {
        val day = d("2026-11-23")
        val txn = RecordTxn(
            "txn-secret-back", "in", null, Money.rupees(rupees), day, Instant.EPOCH, day, Instant.EPOCH, "manual", false, "other",
            "Other income", null, null, note, null, null, null, 1,
        )
        txns += LedgerEntry(txn, null, false)
    }

    private val cost = "what did that dinner cost me"

    private suspend fun askTheCost(): List<HarnessEvent> {
        cameIn(2_000, "dinner share")
        understands(cost to "diagnose_spending")
        reply = null
        return say(cost)
    }

    private fun List<HarnessEvent>.chip(label: String) = reply().chips.single { it.label == label }

    @Test fun aCostQuestionAsksOnceAndYesWaitsInTheReviewForm() = runTest {
        val answer = askTheCost()
        assertTrue("Was it for the" in answer.reply().text, answer.reply().text)
        val yes = answer.chip("Yes, it was")
        answer.chip("No")

        harness.chip(yes.action, yes.label).toList()
        val row = rows().single() as ChoiceProposal.Link
        assertEquals(LinkRequest("txn-secret-back", "txn-secret-dinner", Money.rupees(2_000)), row.link)
        assertEquals("₹2,000 on 23 Nov came back for the ₹3,000 payment on 21 Nov", row.title)
        assertTrue(links.data.value.isEmpty(), "nothing counts until the row is saved")
        sent.forEach { assertFalse("txn-secret" in it, "entry ids never leave the phone") }
    }

    @Test fun noIsRememberedAtOnceAndTheSamePairIsNeverAskedAbout() = runTest {
        val no = askTheCost().chip("No")
        val answered = harness.chip(no.action, no.label).toList()
        assertEquals("Okay, I won't ask about that again.", answered.reply().text)
        assertTrue(rows().isEmpty() && links.data.value.isEmpty())
        assertFalse("Was it for the" in say(cost).reply().text)
    }

    @Test fun onceConfirmedChatSaysWhatWasPaidWhatCameBackAndTheCost() = runTest {
        cameIn(2_000, "dinner share")
        links.confirm(LinkRequest("txn-secret-back", "txn-secret-dinner", Money.rupees(2_000)))
        understands(cost to "diagnose_spending")
        reply = null
        val answer = say(cost).reply()
        assertTrue("You paid ₹3,000 in Food on 21 Nov and ₹2,000 came back, so it cost you ₹1,000." in answer.text, answer.text)
        assertFalse("Was it for the" in answer.text)
        assertTrue(answer.chips.none { it.action is ChipAction.ConfirmLink })
    }

    // ------------------------------------------------------------------ P17 part I: recorded model turns, counts, DS-20

    private fun written(text: String) = """{"action":"answer","note":"","answer":{"text":${JsonPrimitive(text)},"covers":["g1"]}}"""

    private fun strings(element: JsonElement): List<String> = when (element) {
        is JsonObject -> element.values.flatMap(::strings)
        is JsonArray -> element.flatMap(::strings)
        is JsonPrimitive -> listOf(element.content)
    }

    private fun engineLines(body: JsonObject) = strings(body).first { it.startsWith("Checked ") && "{r1." in it }
        .replace(Regex("""^Checked \S+ through \S+ """), "")

    private val amountRef = Regex("""\{r1\.[^}]+\}""")

    private suspend fun whyReworded(change: (String) -> String): Pair<HarnessEvent.Draft, HarnessEvent.Replied> {
        rewrite = change
        return why(null)
    }

    private suspend fun why(recorded: String?): Pair<HarnessEvent.Draft, HarnessEvent.Replied> {
        understands("why is food so high" to null)
        reply = recorded
        val events = say("why is food so high")
        return events.filterIsInstance<HarnessEvent.Draft>().single() to events.reply()
    }

    @Test fun replayACleanPolishedAnswerTakesTheLocalOnesPlaceAndKeepsItsChart() = runTest {
        val (draft, answer) = whyReworded { "In short. $it" }
        assertTrue(answer.text.startsWith("In short. Food is "), answer.text)
        assertEquals(1, sent.size)
        assertEquals(draft.visuals, answer.visuals, "the chart is the phone's either way")
    }

    @Test fun replayAnInventedAmountIsNeverShown() = runTest {
        val (draft, answer) = why(written("Food is ₹9,999 over its budget."))
        assertEquals(draft.text, answer.text)
        assertFalse("9,999" in answer.text)
    }

    @Test fun replayACurrencySignBeforeAnAmountIsNeverShown() = runTest {
        val (draft, answer) = whyReworded { lines -> lines.replaceFirst(amountRef.find(lines)!!.value, "₹" + amountRef.find(lines)!!.value) }
        assertEquals(draft.text, answer.text)
        assertFalse("₹₹" in answer.text, answer.text)
    }

    /** Every amount is real and supplied, but they sit in each other's places: on 29 Nov a ₹4,000 dinner was called ₹2,700. */
    @Test fun replayRealAmountsInEachOthersPlacesAreNeverShown() = runTest {
        val (draft, answer) = whyReworded { lines ->
            val refs = amountRef.findAll(lines).map { it.value }.toList()
            val other = refs.first { it != refs.first() }
            lines.replace(refs.first(), "{swap}").replace(other, refs.first()).replace("{swap}", other)
        }
        assertEquals(draft.text, answer.text)
    }

    @Test fun replayADroppedAmountOrAnExtraOneIsNeverShown() = runTest {
        val (draft, dropped) = whyReworded { "Food has gone over its budget." }
        assertEquals(draft.text, dropped.text)
        val (second, added) = whyReworded { lines -> "$lines Again, ${amountRef.find(lines)!!.value}." }
        assertEquals(second.text, added.text)
    }

    @Test fun wordsLearnedForAnAccountStayAsTheUserWroteThem() = runTest {
        accountWords = listOf("dinner", "friends", "spent", "food")
        model.fail(Stop.Offline)
        val answer = say("why is food so high").reply()
        assertTrue("dinner with friends" in answer.text, answer.text)
        assertFalse("hdfc" in answer.text, answer.text)
    }

    /** The model can't read a hidden word, so it isn't asked to reword a sentence that holds one. */
    @Test fun anAnswerQuotingAHiddenWordIsNotSentToBeReworded() = runTest {
        accountWords = listOf("dinner")
        rewrite = { "In short. $it" }
        understands("why is food so high" to null)
        val events = say("why is food so high")
        assertTrue("dinner with friends" in events.reply().text, events.reply().text)
        assertTrue(events.none { it is HarnessEvent.Draft })
        assertTrue(sent.isEmpty(), sent.toString())
    }

    /** A reply repeating a taught word is refused, so an answer that must say one ("budget") costs no cloud turn. */
    @Test fun anAnswerSayingATaughtWordIsNotSentToBeReworded() = runTest {
        accountWords = listOf("budget")
        rewrite = { "In short. $it" }
        understands("why is food so high" to null)
        val answer = say("why is food so high").reply()
        assertTrue("budget" in answer.text && "hdfc" !in answer.text, answer.text)
        assertTrue(sent.isEmpty(), sent.toString())
    }

    @Test fun replayABrokenReplyAndASilentCloudKeepTheLocalAnswer() = runTest {
        val (draft, answer) = why("not json at all")
        assertEquals(draft.text, answer.text)
        val (second, silent) = why(null)
        assertEquals(second.text, silent.text)
    }

    @Test fun theInternalBuildsCountsNameNothingTheUserSaid() = runTest {
        val counted = mutableListOf<String>()
        AgentMetrics.sink = { event, _ -> counted += event }
        try {
            smallDaily("chai")
            understands(question to "overspend_why")
            say(question)
            say("What can I do?")
            say("Keep them")
            say("What can I do?")
        } finally {
            AgentMetrics.sink = null
        }
        listOf("findings.shown", "answer.local_only", "ask.spend_choice", "ask_avoided.spend_choice").forEach { assertTrue(it in counted, "$it: $counted") }
        assertTrue(counted.none { "chai" in it || "food" in it.lowercase() || "₹" in it }, counted.toString())
    }

    /** DS-20 is not built (PP-D21: money needs unlock): a locked chat is refused whole, with no model and no local answer. */
    @Test fun ds20WhileLockedNothingIsDiagnosedLocallyOrInTheCloud() = runTest {
        understands(question to "overspend_why")
        val events = harness.handle(UserMessage(question, locked = true)).toList()
        assertTrue(events.any { it == HarnessEvent.Stopped(Stop.AppLocked) }, events.toString())
        assertTrue(events.none { it is HarnessEvent.Replied || it is HarnessEvent.Draft })
        assertTrue(model.calls.isEmpty() && sent.isEmpty())
    }

    // ------------------------------------------------------------------ P16b part G: sessions (LLD 22 §10)

    private fun said(id: String, role: ChatRole, text: String) = ChatMessage(id, "c1", role, text, Instant.parse("2026-11-20T10:00:00Z"))

    private val asks = """{"action":"ask","note":"","ask":{"kind":"future_plan","text":"Going ahead?",
        "options":[{"label":"Yes","value":"yes"},{"label":"No","value":"no"}],"why_user_only":"future choice","looked_at":["S"]}}"""

    /** P16b Phase 0 Q5-e: older days of the chat reach the model, with every name typed anywhere in it still masked. */
    @Test fun theWholeChatIsHistoryAndNamesTypedEarlierInItStayMasked() = runTest {
        messages += said("u1", ChatRole.USER, "I met Ravina yesterday")
        messages += said("a1", ChatRole.ASSISTANT, "Noted that you saw Ravina.")
        messages += said("u2", ChatRole.USER, "why is food so high")
        understands("why is food so high" to null)
        reply = null
        say("why is food so high")
        val body = sent.first()
        assertTrue("Noted that you saw {P1}." in body, body)
        assertFalse("Ravina" in body, body)
    }

    /** LLD 22 §10.5: a reopened chat carries its last 10 old messages, then grows. */
    @Test fun aReopenedChatSendsItsLastTenOldMessages() = runTest {
        (1..14).forEach { messages += said("m$it", if (it % 2 == 1) ChatRole.USER else ChatRole.ASSISTANT, "line number$it end") }
        harness.restoreSession(messages.toList())
        messages += said("now", ChatRole.USER, "why is food so high")
        understands("why is food so high" to null)
        reply = null
        say("why is food so high")
        val body = sent.first()
        (5..14).forEach { assertTrue("number$it end" in body, "number$it: $body") }
        (1..4).forEach { assertFalse("number$it end" in body, "number$it") }
    }

    private fun lines(count: Int) =
        (1..count).forEach { messages += said("m$it", if (it % 2 == 1) ChatRole.USER else ChatRole.ASSISTANT, "line number$it end") }

    private suspend fun askedOnce(): String {
        messages += said("now", ChatRole.USER, "why is food so high")
        understands("why is food so high" to null)
        reply = null
        say("why is food so high")
        return sent.first()
    }

    /** P16b part H: a folded chat goes as its summary, then every message the summary doesn't cover. */
    @Test fun aLongChatSendsItsSummaryAndTheMessagesAfterIt() = runTest {
        lines(34)
        storedSummary = ChatSummary("TOPICS older things", emptyMap(), uptoMessageId = "m20")
        val body = askedOnce()
        assertTrue("TOPICS older things" in body, body)
        (21..34).forEach { assertTrue("number$it end" in body, "number$it: $body") }
        (1..20).forEach { assertFalse("number$it end" in body, "number$it") }
        assertTrue(body.indexOf("TOPICS older things") < body.indexOf("number21 end"))
    }

    /** LLD 22 §10.5: a reopened chat whose summary covers all of it still carries its last 10 messages. */
    @Test fun aReopenedSummarisedChatSendsTheSummaryAndItsLastTen() = runTest {
        lines(14)
        storedSummary = ChatSummary("TOPICS the whole chat", emptyMap(), uptoMessageId = "m14")
        harness.restoreSession(messages.toList())
        val body = askedOnce()
        assertTrue("TOPICS the whole chat" in body, body)
        (5..14).forEach { assertTrue("number$it end" in body, "number$it: $body") }
        (1..4).forEach { assertFalse("number$it end" in body, "number$it") }
    }

    /** A summary that stops short of a reopened chat's end leaves no gap: everything after it is sent. */
    @Test fun aReopenedChatWithAnOlderSummaryLeavesNoGap() = runTest {
        lines(26)
        storedSummary = ChatSummary("TOPICS the start", emptyMap(), uptoMessageId = "m6")
        harness.restoreSession(messages.toList())
        val body = askedOnce()
        (7..26).forEach { assertTrue("number$it end" in body, "number$it: $body") }
        (1..6).forEach { assertFalse("number$it end" in body, "number$it") }
    }

    /** §10.5 and Phase 0 Q5-b: a question Penny is waiting on expires with the session; after a restart it is only reported. */
    @Test fun anOpenQuestionIsReportedForTheEndingChatAndAfterAProcessDeath() = runTest {
        messages += said("u1", ChatRole.USER, "should I buy a phone later")
        understands("should I buy a phone later" to null)
        reply = asks
        say("should I buy a phone later")
        assertEquals("Going ahead?", harness.pendingQuestion)
        assertEquals(LeftOver.Asked("Going ahead?"), build().leftOver(messages.toList()))
        harness.newSession()
        assertNull(harness.pendingQuestion)
    }

    /** Phase 0 Q5-b: only a question that was still running, with time left, brings its chat back. */
    @Test fun onlyAnUnfinishedQuestionWithTimeLeftIsStillRunning() = runTest {
        messages += said("u1", ChatRole.USER, "why is food so high")
        understands("why is food so high" to null)
        reply = null
        say("why is food so high")
        assertEquals(LeftOver.Nothing, harness.leftOver(messages.toList()), "it finished")

        val store = LedgerStore(dir.root, kotlinx.coroutines.Dispatchers.Unconfined)
        val file = dir.root.listFiles()!!.single()
        val done = checkNotNull(store.load(file.name))
        store.save(file.name, done.copy(finished = null, deadline = clock.millis() + 1_000))
        assertEquals(LeftOver.Running, harness.leftOver(messages.toList()))
        assertEquals(LeftOver.Nothing, harness.leftOver(messages + said("a1", ChatRole.ASSISTANT, "answered")), "its answer is there")
        store.save(file.name, done.copy(finished = null, deadline = clock.millis() - 1))
        assertEquals(LeftOver.Nothing, harness.leftOver(messages.toList()), "its time is up")
        assertEquals(LeftOver.Nothing, harness.leftOver(listOf(said("other", ChatRole.USER, "x"))))
        assertTrue(file.exists(), "looking at one chat never clears another's checkpoint")
    }

    @Test fun renameByChatEmitsTheTitleWithoutCallingAnyModel() = runTest {
        val events = say("rename this chat to Dec plan")
        assertEquals("Dec plan", events.filterIsInstance<HarnessEvent.RenameChat>().single().title)
        assertTrue(model.calls.isEmpty() && sent.isEmpty())
    }
}
