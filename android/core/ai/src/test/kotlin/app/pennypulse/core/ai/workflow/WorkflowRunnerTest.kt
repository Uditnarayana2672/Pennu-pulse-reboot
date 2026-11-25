package app.pennypulse.core.ai.workflow

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.ReviewSink
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.accounts.ListAccountsAction
import app.pennypulse.core.actions.analysis.AccountSpend
import app.pennypulse.core.actions.analysis.CategoryTrend
import app.pennypulse.core.actions.analysis.CategoryTrendAction
import app.pennypulse.core.actions.analysis.CompareMonthsAction
import app.pennypulse.core.actions.analysis.Comparison
import app.pennypulse.core.actions.analysis.DaySpending
import app.pennypulse.core.actions.analysis.GetSpendingAction
import app.pennypulse.core.actions.analysis.RankedCategory
import app.pennypulse.core.actions.analysis.SavingsReport
import app.pennypulse.core.actions.analysis.SavingsThisMonthAction
import app.pennypulse.core.actions.analysis.SpendingByAccountAction
import app.pennypulse.core.actions.analysis.SpendingByDayAction
import app.pennypulse.core.actions.analysis.SpendingQuery
import app.pennypulse.core.actions.analysis.SpendingReport
import app.pennypulse.core.actions.analysis.TopCategoriesAction
import app.pennypulse.core.actions.analysis.Trend
import app.pennypulse.core.actions.budget.BudgetPaceAction
import app.pennypulse.core.actions.budget.BudgetPaceReport
import app.pennypulse.core.actions.budget.BudgetStatusReport
import app.pennypulse.core.actions.budget.CategoryBudgetStatus
import app.pennypulse.core.actions.budget.CategoryPace
import app.pennypulse.core.actions.budget.DaysLeftInPeriodAction
import app.pennypulse.core.actions.budget.DaysLeftReport
import app.pennypulse.core.actions.budget.GetBudgetStatusAction
import app.pennypulse.core.actions.budget.SafeToSpendAction
import app.pennypulse.core.actions.budget.SafeToSpendQuery
import app.pennypulse.core.actions.budget.SafeToSpendReport
import app.pennypulse.core.actions.budget.SpendBand
import app.pennypulse.core.actions.records.BiggestEntriesAction
import app.pennypulse.core.actions.records.LoggingGaps
import app.pennypulse.core.actions.records.LoggingGapsAction
import app.pennypulse.core.actions.records.SearchTransactionsAction
import app.pennypulse.core.actions.records.TransactionHit
import app.pennypulse.core.actions.records.UnusualEntriesAction
import app.pennypulse.core.actions.review.LearnedItem
import app.pennypulse.core.actions.review.ListLearnedAction
import app.pennypulse.core.actions.review.ListOpenProposalsAction
import app.pennypulse.core.actions.review.NoSpendDays
import app.pennypulse.core.actions.review.NoSpendDaysAction
import app.pennypulse.core.actions.review.OpenProposals
import app.pennypulse.core.actions.review.StreakStatus
import app.pennypulse.core.actions.review.StreakStatusAction
import app.pennypulse.core.ai.context.MoneySnapshot
import app.pennypulse.core.ai.harness.ConversationState
import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.harness.HarnessTexts
import app.pennypulse.core.ai.harness.QuestionTask
import app.pennypulse.core.ai.harness.RunStep
import app.pennypulse.core.ai.harness.RunTrace
import app.pennypulse.core.ai.harness.StepName
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.harness.TemplateKind
import app.pennypulse.core.ai.harness.TemplateTexts
import app.pennypulse.core.ai.harness.Texts
import app.pennypulse.core.ai.harness.Where
import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.core.ai.privacy.GroundedNumbers
import app.pennypulse.core.ai.privacy.NumberGuard
import app.pennypulse.domain.accounts.Account
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.SlotValue
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.content.ContentType
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.port.LedgerHistory
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.PreferenceKind
import app.pennypulse.domain.review.ReviewMarks
import app.pennypulse.domain.review.ReviewReason
import app.pennypulse.formats.ContentParser
import app.pennypulse.formats.FormatJson
import app.pennypulse.formats.VisualCodec
import app.pennypulse.formats.VisualKind
import app.pennypulse.formats.WorkflowFile
import java.io.File
import java.lang.reflect.Proxy
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Test

/**
 * P13 part F: the 26 starting workflows of config/source/test.json, run with the content library bundled in the app, in every wave 1
 * language. Each action returns invented figures (test-only); the tests prove the runner, bindings, templates and charts: every number
 * in an answer is one the actions produced (F tests: "each workflow's answer numbers equal its actions' outputs").
 */
class WorkflowRunnerTest {
    private val today = LocalDate.parse("2026-07-16")

    private inline fun <reified T : Any> port(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, m, _ -> fail("canned actions never reach a port (${m.name})") } as T

    /** Every input each action received, by action name. */
    private val inputs = mutableMapOf<String, MutableList<Any?>>()
    private val results = mutableMapOf<String, (Any?) -> PennyResult<Any?>>()

    private fun canned(
        real: Action<*, *>,
        result: (Any?) -> PennyResult<Any?>,
    ): Action<Any?, Any?> {
        results[real.spec.name.value] = result
        return object : Action<Any?, Any?> {
            override val spec = real.spec

            override suspend fun run(
                input: Any?,
                ctx: ActionContext,
            ): PennyResult<Any?> {
                inputs.getOrPut(spec.name.value) { mutableListOf() } += input
                return results.getValue(spec.name.value)(input)
            }
        }
    }

    private fun ok(v: Any?): (Any?) -> PennyResult<Any?> = { PennyResult.Ok(v) }

    private fun hit(
        id: String,
        amount: Long,
        category: String,
        day: Int,
    ) = TransactionHit(id, LocalDate.of(2026, 7, day), "out", Money(amount), category, "note $id", "Wallet")

    private val actions =
        setOf(
            canned(GetSpendingAction(port())) { q -> PennyResult.Ok(SpendingReport((q as SpendingQuery).category, Money(270_000))) },
            canned(
                GetBudgetStatusAction(port()),
                ok(
                    BudgetStatusReport(
                        today.withDayOfMonth(1),
                        today.withDayOfMonth(31),
                        Money(5_000_000),
                        listOf(
                            CategoryBudgetStatus("Food", Money(800_000), Money(530_000), Money(270_000)),
                            CategoryBudgetStatus("Travel", Money(300_000), Money(330_000), Money(-30_000)),
                        ),
                    ),
                ),
            ),
            canned(
                BudgetPaceAction(port()),
                ok(
                    BudgetPaceReport(
                        Percent(516),
                        listOf(
                            CategoryPace("Food", BudgetStatus.OverPace, Percent(662)),
                            CategoryPace("Travel", BudgetStatus.Breached, Percent(1100)),
                            CategoryPace("Rent", BudgetStatus.OnPace, Percent(500)),
                        ),
                    ),
                ),
            ),
            canned(
                TopCategoriesAction(port()),
                ok(
                    listOf(
                        RankedCategory("Food", Money(530_000), 4100),
                        RankedCategory("Travel", Money(330_000), 2500),
                        RankedCategory("Bills", Money(200_000), 1500),
                        RankedCategory("Fun", Money(100_000), 800),
                        RankedCategory("Gifts", Money(90_000), 700),
                        RankedCategory("Health", Money(60_000), 500),
                        RankedCategory("Books", Money(30_000), 200),
                        RankedCategory("Pets", Money(20_000), 200),
                    ),
                ),
            ),
            canned(CompareMonthsAction(port()), ok(Comparison(null, Money(1_200_000), Money(900_000), Money(-300_000), -250, Trend.DOWN))),
            canned(SavingsThisMonthAction(port()), ok(SavingsReport(Money(1_100_000), Percent(220)))),
            canned(
                ListAccountsAction(port()),
                ok(
                    listOf(
                        AccountWithBalance(Account("a1", "Wallet", "cash", null, false), 345_600, 3),
                        AccountWithBalance(Account("a2", "Card", "card", null, false), 1_234_500, 9),
                    ),
                ),
            ),
            canned(SafeToSpendAction(port())) { q ->
                val amount = (q as SafeToSpendQuery).amount
                PennyResult.Ok(
                    SafeToSpendReport(
                        Money(80_000),
                        Money(50_000),
                        Money(30_000),
                        Money(20_000),
                        amount?.let {
                            if (it.minor <=
                                50_000
                            ) {
                                SpendBand.WITHIN_TODAY
                            } else {
                                SpendBand.OVER_TODAY
                            }
                        },
                    ),
                )
            },
            canned(
                DaysLeftInPeriodAction(port(), port(), java.time.Clock.systemUTC()),
                ok(DaysLeftReport(today.withDayOfMonth(1), today.withDayOfMonth(31), 31, 16, 16, Money(480_000), Money(30_000))),
            ),
            canned(SpendingByAccountAction(port()), ok(listOf(AccountSpend("Card", Money(600_000)), AccountSpend("Wallet", Money(300_000))))),
            canned(
                SpendingByDayAction(port(), java.time.Clock.systemUTC()),
                ok(
                    DaySpending(
                        listOf(today.minusDays(1) to Money(20_000), today to Money(40_000)),
                        Money(60_000),
                        16,
                        Money(3_750),
                        Money(1_666),
                        Money(10_000),
                        today,
                    ),
                ),
            ),
            canned(
                CategoryTrendAction(port(), port()),
                ok(
                    CategoryTrend(
                        "Food",
                        listOf(
                            today.minusMonths(2) to Money(500_000),
                            today.minusMonths(1) to Money(600_000),
                            today to Money(900_000),
                        ),
                        Money(500_000),
                        Trend.UP,
                        lastComplete = Money(600_000),
                        thisSoFar = Money(900_000),
                    ),
                ),
            ),
            canned(BiggestEntriesAction(port(), port()), ok(listOf(hit("t1", 500_000, "Rent", 3), hit("t2", 30_000, "Food", 7)))),
            canned(UnusualEntriesAction(port(), port(), port(), port()), ok(listOf(hit("t1", 500_000, "Rent", 3)))),
            canned(
                LoggingGapsAction(port(), port(), java.time.Clock.systemUTC()),
                ok(LoggingGaps(listOf(today.withDayOfMonth(4), today.withDayOfMonth(5)), today.withDayOfMonth(2), today.minusDays(1), 12)),
            ),
            canned(NoSpendDaysAction(port(), port(), port(), java.time.Clock.systemUTC()), ok(NoSpendDays(3, today.withDayOfMonth(1), today))),
            canned(StreakStatusAction(port()), ok(StreakStatus(5, 9, 1, true))),
            canned(ListOpenProposalsAction(port()), ok(OpenProposals(1, 3, 2))),
            canned(ListLearnedAction(port(), port(), port()), ok(listOf(LearnedItem("rapido", PreferenceKind.WORD_TO_CATEGORY, "Travel", 2)))),
            canned(SearchTransactionsAction(port(), port()), ok(listOf(hit("t3", 45_000, "Fuel", 9), hit("t4", 50_000, "Fuel", 12)))),
        )
    private val catalog = SetActionCatalog(actions)
    private val executor = ActionExecutor(catalog, PolicyEngine { GateDecision.Allowed }, ReviewSink { _, _, _ -> fail("reads never go to review") })
    private val periods =
        object : PeriodNavigator {
            override suspend fun prepareCurrent() = "jul"

            override suspend fun previousPeriodId(fromId: String) = mapOf("jul" to "jun", "jun" to "may")[fromId]

            override suspend fun nextPeriodId(fromId: String): String? = null
        }

    // The real files: the workflows of the test channel and the content library bundled in the app.
    private val files: List<WorkflowFile> =
        (FormatJson.parseToJsonElement(File("../../../config/source/test.json").readText()).jsonObject["workflows"] as JsonArray)
            .map { FormatJson.decodeFromJsonElement(WorkflowFile.serializer(), it) }
    private val content = ContentParser.parseText(File("../../app/src/main/assets/content/bundled.json").readText())
    private val library =
        TemplateTexts { key, lang -> content.firstOrNull { it.type == ContentType.TEMPLATE && it.lang == lang.stored && key in it.situations }?.body }
    private val texts = Texts(library)
    private var gate = FeatureGate { GateDecision.Allowed }
    private var explainer = Explainer { _, _ -> Explained.NotShown("offline", Stop.Offline) }
    private var source = WorkflowSource { files }
    private val workflows get() = WorkflowLibrary(source, catalog, "0.3.0")
    private fun runner() = WorkflowRunner(workflows, executor, catalog, periods, gate, texts, explainer)

    private val food = CategoryOption("c-food", "Food", income = false)
    private val travel = CategoryOption("c-travel", "Travel", income = false)
    private val archived = CategoryOption("c-old", "Petrol", income = false, archived = true)

    private fun task(
        workflow: String,
        language: Language = Language.EN,
        slots: Map<String, SlotValue> = emptyMap(),
        text: String = "how much did I spend",
        last: ConversationState.LastWorkflow? = null,
    ) = QuestionTask(
        SegmentFields.Question(workflow, slots),
        Preparer.prepare(PrepareRequest(text, language, today, categories = listOf(food, travel, archived))),
        "req-1",
        0,
        last,
    )

    /** Records what the runner wrote into the trace. */
    private class Recorder : RunTrace {
        val events = mutableListOf<HarnessEvent>()
        val steps = mutableListOf<Triple<StepName, Where, String>>()
        val ends = mutableListOf<String>()

        override suspend fun emit(e: HarnessEvent) {
            events += e
        }

        override suspend fun begin(
            name: StepName,
            where: Where,
            tool: String,
        ): RunStep {
            steps += Triple(name, where, tool)
            return object : RunStep {
                override suspend fun finish(result: String) {
                    ends += "ok $result"
                }

                override suspend fun fail(reason: String) {
                    ends += "failed $reason"
                }
            }
        }

        val replies get() = events.filterIsInstance<HarnessEvent.Replied>()
    }

    private suspend fun run(t: QuestionTask): Recorder = Recorder().also { runner().answer(t, it) }

    suspend fun replaySimple(id: String, lang: Language, text: String): Pair<HarnessEvent.Replied, List<String>> {
        val trace = run(task(id, lang, text = text))
        return trace.replies.single() to inputs.keys.toList()
    }

    // ------------------------------------------------------------------ the shipped files
    @Test fun all26StartingWorkflowsCanRunInThisApp() {
        assertEquals(26, files.size)
        val lib = workflows
        assertEquals(files.map { it.id }, lib.runnable().map { it.id }, "not runnable: ${files.filterNot(lib::canRun).map { it.id }}")
        assertEquals(26, lib.cards().size)
    }

    @Test fun everyWorkflowAnswersInEveryLanguageWithOnlyNumbersItsActionsGave() = runTest {
        for (file in files) {
            for (lang in Language.entries) {
                val slots = mapOf("category" to SlotValue.Id(food.id), "amount" to SlotValue.Id("a1"), "words" to SlotValue.Words(5..5))
                val r = run(task(file.id, lang, slots = slots, text = "can I spend 400 on food"))
                val reply = r.replies.singleOrNull() ?: fail("${file.id}/$lang: no single reply, got ${r.events}")
                assertTrue(reply.text.isNotBlank() && '{' !in reply.text, "${file.id}/$lang: ${reply.text}")
                // Every number in the answer is one the actions produced or the user typed (the number guard, applied to templates too).
                val guard = NumberGuard.check(reply.text, GroundedNumbers.of(texts = figures + "can I spend 400 on food"))
                assertTrue(guard.passed, "${file.id}/$lang invented ${guard.invented} in: ${reply.text}")
                reply.visuals.forEach { v ->
                    assertNotNull(VisualCodec.decode(v)?.takeIf { it.validate().isEmpty() }, "${file.id}: chart must decode and validate")
                }
                if (file.visual != null) assertEquals(1, reply.visuals.size, "${file.id}/$lang has its chart")
                assertEquals(file.steps.size, r.steps.count { it.first == StepName.RUN }, "${file.id}: one trace step per action")
                assertTrue(r.steps.all { it.second == Where.PHONE }, "${file.id}: every step ran on this phone")
            }
        }
    }

    /**
     * Review fix: the test above only proves an answer's numbers are in one flat list of figures (and numbers up to 31 and years always
     * pass), so a template showing a figure from the wrong step would still pass. These are the exact English answers, each checked by
     * hand against the canned action results: wallet ₹3,456 + card ₹12,345 = ₹15,801; Food 530 of 800 = 66%; 51.6% of the month rounds
     * to 52%; two entries 450 + 500 = ₹950; the last complete month ₹6,000 against ₹5,000 before it; and so on.
     */
    private val goldenEnglish: Map<String, String> =
        mapOf(
            "balance_all" to "You have ₹15,801 across 2 accounts.",
            "safe_to_spend_today" to "You can still spend ₹500 today.",
            "spend_in_period" to "You spent ₹2,700 on Food.",
            "budget_status_category" to "Food: ₹2,700 left of ₹8,000 (66% used).",
            "budget_tight" to "2 budgets are moving too fast: Food, Travel.",
            "budget_health" to "52% of the month has gone and your logging streak is 5 days. Here are the numbers. Penny's explanation needs Penny cloud.",
            "where_money_went" to "Most went to Food: ₹5,300 (41% of spending).",
            "compare_last_month" to
                "So far this month you've spent ₹9,000; last month it was ₹12,000. Here are the numbers. Penny's explanation needs Penny cloud.",
            "category_trend" to
                "Food is going up: ₹6,000 last month against ₹5,000 a month before that. Here are the numbers. Penny's explanation needs Penny cloud.",
            "overspend_why" to "Food is at 66% of its limit with 52% of the month gone. Here are the numbers. Penny's explanation needs Penny cloud.",
            "biggest_spends" to "Your biggest expense was ₹5,000 on Rent (3 Jul).",
            "unusual_spends" to "1 entry looks unusual; the biggest is ₹5,000 on Rent. Here are the numbers. Penny's explanation needs Penny cloud.",
            "savings_month" to "You've saved ₹11,000 so far this month, 22% of your income.",
            "savings_trend" to "Saved this month: ₹11,000; last month: ₹11,000. Here are the numbers. Penny's explanation needs Penny cloud.",
            "daily_average" to "You've spent ₹37.50 a day on average over 16 days.",
            "days_left_plan" to "16 days left. Your budgets allow ₹300 a day (₹4,800 in all).",
            "weekday_weekend" to
                "You spend more at weekends: ₹100 a day against ₹16.66 on weekdays. Here are the numbers. Penny's explanation needs Penny cloud.",
            "by_account" to "Most spending went through Card: ₹6,000.",
            "spent_on_words" to "₹950 across 2 entries matching “food”.",
            "logging_gaps" to "2 days with nothing logged: 4 Jul, 5 Jul.",
            "no_spend_days" to "3 no-spend days this month so far.",
            "streak" to "5 days logged in a row. Your best is 9.",
            "review_waiting" to "3 entries are waiting for review, 2 ready to save.",
            "what_learned" to "Penny has learned 1 word from your edits.",
            "month_summary" to "Most went to Food (₹5,300); 52% of the month has gone. Here are the numbers. Penny's explanation needs Penny cloud.",
            "can_i_spend" to "That fits: you can still spend ₹500 today. Here are the numbers. Penny's explanation needs Penny cloud.",
        )

    @Test fun everyWorkflowGivesExactlyTheAnswerItsActionsDictate() = runTest {
        assertEquals(files.map { it.id }.toSet(), goldenEnglish.keys, "one golden answer per shipped workflow")
        val slots = mapOf("category" to SlotValue.Id(food.id), "amount" to SlotValue.Id("a1"), "words" to SlotValue.Words(5..5))
        for (file in files) {
            assertEquals(
                goldenEnglish.getValue(file.id),
                run(task(file.id, Language.EN, slots = slots, text = "can I spend 400 on food")).replies.single().text,
                file.id,
            )
        }
    }

    /** Hinglish and Hindi must show the same figures as English: a swapped or missing placeholder in one language fails here. */
    @Test fun everyLanguageShowsTheSameFiguresAsEnglish() = runTest {
        val slots = mapOf("category" to SlotValue.Id(food.id), "amount" to SlotValue.Id("a1"), "words" to SlotValue.Words(5..5))
        fun figures(text: String) = app.pennypulse.core.ai.privacy.Numbers.find(text).map { it.value.toPlainString() }.sorted()
        for (file in files) {
            val english = figures(run(task(file.id, Language.EN, slots = slots, text = "can I spend 400 on food")).replies.single().text)
            for (lang in listOf(Language.HINGLISH, Language.HI)) {
                val other = figures(run(task(file.id, lang, slots = slots, text = "can I spend 400 on food")).replies.single().text)
                assertEquals(english, other, "${file.id}/$lang shows other figures than English")
            }
        }
    }

    /**
     * Every figure the canned actions above return or a binding sums from them (balances 3,456 + 12,345; limits left 2,700 + 0; search
     * 450 + 500), formatted as answers show them, and the whole percentages they round to.
     */
    private val figures: List<String> =
        listOf(
            270_000, 800_000, 530_000, 300_000, 330_000, 30_000, 900_000, 1_200_000, 1_100_000, 345_600, 1_234_500, 1_580_100, 80_000, 50_000, 20_000,
            480_000, 600_000, 60_000, 3_750, 1_666, 10_000, 550_000, 500_000, 45_000, 95_000, 200_000, 100_000, 90_000,
        ).map { Format.money(Money(it.toLong())) } + listOf("66%", "41%", "22%", "52%", "25%")

    @Test fun everyTemplateKeyTheWorkflowsUseIsWrittenInAllThreeLanguages() {
        val templates = content.filter { it.type == ContentType.TEMPLATE }
        val keys = templates.flatMap { it.situations }.toSet()
        for (key in keys.filter { it.startsWith("tmpl.") || it.startsWith("title.") }) {
            assertEquals(Language.entries.map { it.stored }.toSet(), templates.filter { key in it.situations }.map { it.lang }.toSet(), key)
        }
        files.forEach { f -> f.explain.template?.let { t -> assertTrue(keys.any { it == t || it.startsWith("$t.") }, "${f.id}: $t") } }
    }

    @Test fun partEsLinesInTheLibraryMatchTheBuiltInOnes() {
        for (lang in Language.entries) {
            for (kind in TemplateKind.entries) assertEquals(HarnessTexts.template(lang, kind), texts.template(lang, kind), "$lang $kind")
            assertEquals(HarnessTexts.suggestions(lang), texts.suggestions(lang))
        }
    }

    // ------------------------------------------------------------------ slots, periods and follow-ups
    @Test fun slotsFillTheStepsAndCategoriesGoToTheActionByName() = runTest {
        run(task("spend_in_period", slots = mapOf("period" to SlotValue.Id("last"), "category" to SlotValue.Id(food.id))))
        assertEquals(SpendingQuery("jun", "Food"), inputs.getValue("get_spending").single())
    }

    @Test fun aMissingSlotKeepsTheLastAnswersValueForTheSameWorkflowElseItsDefault() = runTest {
        val last = ConversationState.LastWorkflow("spend_in_period", mapOf("period" to "this", "category" to food.id))
        run(task("spend_in_period", slots = mapOf("period" to SlotValue.Id("last")), last = last))
        assertEquals(SpendingQuery("jun", "Food"), inputs.getValue("get_spending").last(), "and last month? keeps Food")
        run(task("spend_in_period", slots = emptyMap(), last = ConversationState.LastWorkflow("by_account", mapOf("category" to food.id))))
        assertEquals(SpendingQuery("jul", null), inputs.getValue("get_spending").last(), "another workflow's slots are not carried over")
        run(task("spend_in_period", slots = mapOf("category" to SlotValue.SameAsLast), last = last))
        assertEquals(SpendingQuery("jul", "Food"), inputs.getValue("get_spending").last())
    }

    @Test fun anUnknownOrArchivedCategoryIdFallsBackToTheDefault() = runTest {
        run(task("spend_in_period", slots = mapOf("category" to SlotValue.Id("c-made-up"))))
        run(task("spend_in_period", slots = mapOf("category" to SlotValue.Id(archived.id))))
        assertEquals(listOf<Any?>(SpendingQuery("jul", null), SpendingQuery("jul", null)), inputs.getValue("get_spending"))
    }

    @Test fun fc177_aMonthWithNothingInItAnswersWithATemplateAndNoCloud() = runTest {
        val r = run(task("savings_trend"))
        assertEquals(listOf("this", "last", "last_2"), r.steps.map { it.third.substringAfter("period=").substringBefore(")") })
        assertTrue(r.replies.single().text.isNotBlank())
        var asked = false
        explainer = Explainer { _, _ -> Explained.Text("x").also { asked = true } }
        results["savings_this_month"] = { PennyResult.Err(PennyError.NotFound) }
        assertEquals(texts.template(Language.EN, TemplateKind.NO_DATA), run(task("savings_trend")).replies.single().text, "FC-177: no cloud, a template")
        assertEquals(false, asked)
    }

    @Test fun noBudgetSaysSoWithoutTheCloud() = runTest {
        var asked = false
        explainer = Explainer { _, _ -> Explained.Text("x").also { asked = true } }
        results["budget_pace"] = ok(BudgetPaceReport(Percent(516), emptyList()))
        assertEquals(texts.template(Language.EN, TemplateKind.NO_BUDGET), run(task("budget_tight")).replies.single().text)
        assertEquals(false, asked)
    }

    // ------------------------------------------------------------------ answers
    @Test fun aTemplateAnswerUsesItsVariantAndNeverCallsTheCloud() = runTest {
        var asked = false
        explainer = Explainer { _, _ -> Explained.Text("x").also { asked = true } }
        val travel = run(task("budget_status_category", slots = mapOf("category" to SlotValue.Id(travel.id))))
        assertEquals("Travel is ₹300 over its ₹3,000 limit.", travel.replies.single().text)
        assertEquals("₹2,700 left across 2 budgets; 1 over the limit.", run(task("budget_status_category")).replies.single().text)
        assertEquals("You spent ₹2,700 on Food.", run(task("spend_in_period", slots = mapOf("category" to SlotValue.Id(food.id)))).replies.single().text)
        assertEquals("Aaj aap abhi ₹500 aur kharch kar sakte hain.", run(task("safe_to_spend_today", Language.HINGLISH)).replies.single().text)
        assertEquals(false, asked)
    }

    @Test fun al09_aWarmSnapshotAnswersSimpleReadsWithoutAnActionCall() = runTest {
        val clock = java.time.Clock.fixed(today.atStartOfDay(java.time.ZoneOffset.UTC).toInstant(), java.time.ZoneOffset.UTC)
        val ledger = object : LedgerReader {
            override suspend fun history() = LedgerHistory(
                listOf(PeriodSpan("jul", today.withDayOfMonth(1), today.withDayOfMonth(31))),
                today,
            )

            override suspend fun entries(from: LocalDate, to: LocalDate) = emptyList<LedgerEntry>()

            override suspend fun entry(id: String): LedgerEntry? = null
        }
        val marks = object : ReviewMarks {
            override fun observe() = flowOf(emptyMap<String, ReviewReason>())

            override suspend fun mark(txnId: String, reason: ReviewReason) = error("Unexpected write")

            override suspend fun clear(txnId: String) = error("Unexpected write")
        }
        val cached = MoneySnapshot(executor, ledger, periods, marks, clock) { false }
        assertIs<PennyResult.Ok<*>>(cached.current())
        inputs.clear()
        val trace = Recorder()
        WorkflowRunner(workflows, executor, catalog, periods, gate, texts, explainer, cached).answer(task("streak"), trace)
        assertTrue(inputs.isEmpty())
        assertEquals("Money snapshot", trace.steps.single().third)
        assertTrue(trace.replies.single().text.contains("5"))
    }

    @Test fun anExplanationIsShownWithTheChartAndCoreResultsAreMarkedCore() = runTest {
        var call: ExplainCall? = null
        explainer = Explainer { c, _ -> Explained.Text("Saving is healthy.").also { call = c } }
        val reply = run(task("month_summary")).replies.single()
        assertEquals("Saving is healthy.", reply.text)
        assertEquals(1, reply.visuals.size)
        val c = assertNotNull(call)
        assertEquals("req-1", c.task.requestId, "the explanation reuses the question's request id (PP-D48)")
        assertEquals(app.pennypulse.core.actions.Sensitivity.CORE, c.results.single { it.key == "s2.saved" }.sensitivity)
        assertEquals(app.pennypulse.core.actions.Sensitivity.PUBLIC, c.results.single { it.key == "s2.saved_pct" }.sensitivity)
    }

    /**
     * Review fix: the verdict of can_i_spend was only used to pick a local line. Today's safe-to-spend goes to the cloud as placeholders, so
     * without the (public) band in the results the model could not say whether the amount fits.
     */
    @Test fun canISpendSendsTheVerdictToTheExplanationAsAPublicResult() = runTest {
        var call: ExplainCall? = null
        explainer = Explainer { c, _ -> Explained.Text("ok").also { call = c } }
        for ((text, verdict) in listOf("can I spend 400 on food" to "within", "can I spend 900 on food" to "over")) {
            run(task("can_i_spend", slots = mapOf("category" to SlotValue.Id(food.id), "amount" to SlotValue.Id("a1")), text = text))
            val band = assertNotNull(call).results.single { it.key == "s1.band" }
            assertEquals(app.pennypulse.core.actions.Sensitivity.PUBLIC, band.sensitivity)
            assertEquals(app.pennypulse.core.ai.privacy.FieldValue.Text(verdict), band.value, text)
            // The figures it is measured against stay private.
            assertTrue(
                call!!.results.filter { it.key in setOf("s1.today", "s1.left_today", "s1.ahead") }.all {
                    it.sensitivity ==
                        app.pennypulse.core.actions.Sensitivity.CORE
                },
            )
        }
    }

    /** Review fix: the trend must not compare an unfinished month with finished ones (see CategoryTrend). */
    @Test fun theTrendExplanationGetsLastMonthAndThisMonthSoFarAndNeverTheUnfinishedMonthAsAComparison() = runTest {
        var call: ExplainCall? = null
        explainer = Explainer { c, _ -> Explained.Text("ok").also { call = c } }
        run(task("category_trend", slots = mapOf("category" to SlotValue.Id(food.id))))
        val keys = assertNotNull(call).results.associate { it.key to it.value }
        assertEquals(app.pennypulse.core.ai.privacy.FieldValue.Amount(Money(600_000)), keys["s1.last_month"])
        assertEquals(app.pennypulse.core.ai.privacy.FieldValue.Amount(Money(900_000)), keys["s1.this_so_far"])
        assertTrue("s1.latest" !in keys, "the old 'latest' (an unfinished month) is gone")
        val instruction = files.single { it.id == "category_trend" }.explain.instruction.orEmpty()
        assertTrue("so far" in instruction && "not complete" in instruction, "the instruction tells the model the last point is unfinished")
        assertTrue("not over yet" in files.single { it.id == "savings_trend" }.explain.instruction.orEmpty())
    }

    @Test fun fc179_withoutTheCloudAnExplanationWorkflowShowsTheNumbersAndOneLine() = runTest {
        val reply = run(task("compare_last_month")).replies.single()
        assertEquals(
            "So far this month you've spent ₹9,000; last month it was ₹12,000. ${texts.template(Language.EN, TemplateKind.EXPLAIN_UNAVAILABLE)}",
            reply.text,
        )
        assertEquals(VisualKind.VBAR, VisualCodec.decode(reply.visuals.single())?.kind)
    }

    @Test fun aStepThatFailsSaysSoAndStops() = runTest {
        results["streak_status"] = { PennyResult.Err(PennyError.Unexpected("db")) }
        val r = run(task("budget_health"))
        assertEquals(texts.template(Language.EN, TemplateKind.STEP_FAILED), r.replies.single().text)
        assertTrue(r.ends.last().startsWith("failed"))
    }

    // ------------------------------------------------------------------ gates and files this app can't run
    @Test fun aLockedWorkflowStopsAndRunsNothing() = runTest {
        gate = FeatureGate { if (it == "workflows") GateDecision.Locked else GateDecision.Allowed }
        val r = run(task("streak"))
        assertEquals(listOf<HarnessEvent>(HarnessEvent.Stopped(Stop.Locked("workflows"))), r.events)
        assertTrue(inputs.isEmpty())
    }

    @Test fun aFileThisAppCannotRunIsSkipped() = runTest {
        val streak = files.first { it.id == "streak" }
        source = WorkflowSource {
            listOf(
                streak.copy(id = "newer", minAppVersion = "9.0"),
                streak.copy(id = "unknown_action", steps = listOf(app.pennypulse.formats.Step("teleport"))),
                streak.copy(id = "no_answer", explain = app.pennypulse.formats.Explain()),
                streak,
            )
        }
        assertEquals(listOf("streak"), workflows.runnable().map { it.id })
        assertEquals(false, workflows.find("newer")?.runnable)
        assertNull(workflows.find("gone"))
        val r = run(task("newer"))
        assertEquals(texts.template(Language.EN, TemplateKind.CANT_ANSWER_YET), r.replies.single().text)
    }

    @Test fun appVersionsCompareNumberByNumber() {
        assertTrue(AppVersion.atLeast("0.3.0", ""))
        assertTrue(AppVersion.atLeast("0.3.0", "0.3"))
        assertTrue(AppVersion.atLeast("0.10.0", "0.9.5"))
        assertTrue(!AppVersion.atLeast("0.3.0", "0.3.1"))
        assertTrue(AppVersion.atLeast("1.0.0-internal", "1.0.0"))
    }
}
