package app.pennypulse.core.ai.tools

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.accounts.GetBalanceAction
import app.pennypulse.core.actions.accounts.ListAccountsAction
import app.pennypulse.core.actions.analysis.AccountSpend
import app.pennypulse.core.actions.analysis.CategoryTrend
import app.pennypulse.core.actions.analysis.CategoryTrendAction
import app.pennypulse.core.actions.analysis.CompareMonthsAction
import app.pennypulse.core.actions.analysis.Comparison
import app.pennypulse.core.actions.analysis.DaySpending
import app.pennypulse.core.actions.analysis.GetIncomeAction
import app.pennypulse.core.actions.analysis.GetSpendingAction
import app.pennypulse.core.actions.analysis.IncomeReport
import app.pennypulse.core.actions.analysis.RankedCategory
import app.pennypulse.core.actions.analysis.SavingsReport
import app.pennypulse.core.actions.analysis.SavingsThisMonthAction
import app.pennypulse.core.actions.analysis.SpendingByAccountAction
import app.pennypulse.core.actions.analysis.SpendingByDayAction
import app.pennypulse.core.actions.analysis.SpendingReport
import app.pennypulse.core.actions.analysis.TopCategoriesAction
import app.pennypulse.core.actions.analysis.Trend
import app.pennypulse.core.actions.behaviour.BehaviourLoader
import app.pennypulse.core.actions.behaviour.DiagnoseSpendingAction
import app.pennypulse.core.actions.behaviour.OverrunStatusAction
import app.pennypulse.core.actions.behaviour.ProfileCache
import app.pennypulse.core.actions.behaviour.SpendForecastAction
import app.pennypulse.core.actions.budget.BudgetBasisAction
import app.pennypulse.core.actions.budget.BudgetPaceAction
import app.pennypulse.core.actions.budget.BudgetPaceReport
import app.pennypulse.core.actions.budget.BudgetStatusReport
import app.pennypulse.core.actions.budget.CategoryBudgetStatus
import app.pennypulse.core.actions.budget.CategoryPace
import app.pennypulse.core.actions.budget.DaysLeftInPeriodAction
import app.pennypulse.core.actions.budget.DaysLeftReport
import app.pennypulse.core.actions.budget.GetBudgetStatusAction
import app.pennypulse.core.actions.budget.PlanningFacts
import app.pennypulse.core.actions.budget.RecurringDetectorAction
import app.pennypulse.core.actions.budget.RecurringReport
import app.pennypulse.core.actions.budget.SafeToSpendAction
import app.pennypulse.core.actions.budget.SafeToSpendReport
import app.pennypulse.core.actions.budget.SpendBand
import app.pennypulse.core.actions.budget.SuggestLimitsAction
import app.pennypulse.core.actions.budget.SuggestResult
import app.pennypulse.core.actions.categories.ListCategoriesAction
import app.pennypulse.core.actions.records.BiggestEntriesAction
import app.pennypulse.core.actions.records.GetEntryAction
import app.pennypulse.core.actions.records.LastEntriesAction
import app.pennypulse.core.actions.records.LedgerGroup
import app.pennypulse.core.actions.records.LedgerRange
import app.pennypulse.core.actions.records.LedgerReport
import app.pennypulse.core.actions.records.LedgerValue
import app.pennypulse.core.actions.records.LoggingGaps
import app.pennypulse.core.actions.records.LoggingGapsAction
import app.pennypulse.core.actions.records.QueryLedgerAction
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
import app.pennypulse.core.actions.settings.ExportDataAction
import app.pennypulse.core.ai.privacy.TokenTable
import app.pennypulse.domain.accounts.Account
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.behaviour.BehaviourEngine
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.CategoryFacts
import app.pennypulse.domain.behaviour.LedgerSlice
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.behaviour.SpendEntry
import app.pennypulse.domain.behaviour.WhatIf
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.budget.plan.BasisChoice
import app.pennypulse.domain.budget.plan.BudgetBasis
import app.pennypulse.domain.budget.plan.LimitSuggester
import app.pennypulse.domain.budget.plan.PlanCategory
import app.pennypulse.domain.budget.plan.PlanEntry
import app.pennypulse.domain.budget.plan.RecurringItem
import app.pennypulse.domain.budget.plan.Strategy
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryStats
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.PreferenceKind
import java.io.File
import java.lang.reflect.Proxy
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject

class ToolCardsTest {
    private val today = LocalDate.parse("2026-01-18")
    private val canaryAmount = Money(857_397_911)
    private val canaryName = "Sensitive Ledger Account"
    private val canaryTarget = "Sensitive Learned Target"
    private val clock = Clock.systemUTC()
    private val hit = TransactionHit("entry", today, "out", canaryAmount, "Food", "lunch", canaryName)
    private val entry = LedgerEntry(
        RecordTxn(
            "entry", "out", null, canaryAmount, today, Instant.EPOCH, today, Instant.EPOCH, "manual",
            false, "food", "Food", null, "flex", "lunch", "bank", canaryName, "Sensitive Peer Account", 1,
        ),
        "period",
        false,
    )

    private val period = PeriodSpan("p", today.minusDays(17), today.plusDays(13))
    private val category = PlanCategory("food", "Food", Bucket.NEEDS, RolloverMode.CARRY, canaryAmount, false, canaryAmount)
    private val facts = PlanningFacts(
        BudgetBasis.compute(
            BasisChoice.THIS_PERIOD,
            today,
            listOf(period),
            (1..4).map { PlanEntry("e$it", "food", today.minusDays(it.toLong()), canaryAmount, "lunch") },
            listOf(category),
            canaryAmount,
        ),
        listOf(category),
        period,
        emptyList(),
        true,
        mapOf("food" to "Food"),
    )

    /** An engine answer whose amounts are canaries: they may reach the model only as refs (HL5). */
    private val analysis = checkNotNull(
        BehaviourEngine().analyse(
            LedgerSlice(
                listOf(period),
                listOf(
                    SpendEntry("txn-canary-1", today, canaryAmount, "food", "Food", "lunch", today),
                    SpendEntry("txn-canary-2", today.minusDays(1), Money(1_000), "food", "Food", null, today),
                ),
                mapOf("food" to CategoryFacts("food", "Food", "food", 3, Money(canaryAmount.minor / 2))),
            ),
            QuestionFrame(asks = SpendAsk.entries.toSet()),
            today,
            BehaviourRules(),
        ),
    )

    /** A projected forecast with a habit, so the forecast rows carry canaries too. */
    private val forecast = checkNotNull(
        BehaviourEngine().analyse(
            LedgerSlice(
                listOf(period),
                (0L..17L).map { SpendEntry("txn-canary-f$it", today.minusDays(it), canaryAmount, "food", "Food", "lunch", today.minusDays(it)) },
                mapOf("food" to CategoryFacts("food", "Food", "food", 3, Money(canaryAmount.minor * 20))),
            ),
            QuestionFrame(asks = setOf(SpendAsk.FORECAST)),
            today,
            BehaviourRules(),
        ),
    )

    private fun loader() = BehaviourLoader(port(), port(), port(), port(), port(), ProfileCache { 0 }, clock)

    private val fixtures: Map<Action<*, *>, Any> = mapOf(
        DiagnoseSpendingAction(loader()) to analysis,
        OverrunStatusAction(loader()) to analysis,
        SpendForecastAction(loader()) to forecast,
        GetSpendingAction(port()) to SpendingReport("Food", canaryAmount),
        GetIncomeAction(port()) to IncomeReport(canaryAmount, listOf("Pay" to canaryAmount)),
        TopCategoriesAction(port()) to listOf(RankedCategory("Food", canaryAmount, 10_000)),
        CompareMonthsAction(port()) to Comparison("Food", canaryAmount, Money.ZERO, -canaryAmount, -1000, Trend.DOWN),
        SavingsThisMonthAction(port()) to SavingsReport(canaryAmount, Percent(10)),
        SpendingByAccountAction(port()) to listOf(AccountSpend(canaryName, canaryAmount)),
        SpendingByDayAction(port(), clock) to DaySpending(listOf(today to canaryAmount), canaryAmount, 1, canaryAmount, canaryAmount, Money.ZERO, today),
        CategoryTrendAction(port(), port()) to CategoryTrend("Food", listOf(today to canaryAmount), canaryAmount, Trend.UP, canaryAmount, canaryAmount),
        GetBudgetStatusAction(port()) to
            BudgetStatusReport(today, today, canaryAmount, listOf(CategoryBudgetStatus("Food", canaryAmount, canaryAmount, Money.ZERO))),
        BudgetPaceAction(port()) to BudgetPaceReport(Percent(10), listOf(CategoryPace("Food", BudgetStatus.OverPace, Percent(80)))),
        SafeToSpendAction(port()) to SafeToSpendReport(canaryAmount, canaryAmount, canaryAmount, canaryAmount, SpendBand.WITHIN_TODAY),
        DaysLeftInPeriodAction(port(), port(), clock) to DaysLeftReport(today, today, 1, 1, 1, canaryAmount, canaryAmount),
        SearchTransactionsAction(port(), port()) to listOf(hit),
        BiggestEntriesAction(port(), port()) to listOf(hit),
        LastEntriesAction(port(), port()) to listOf(hit),
        UnusualEntriesAction(port(), port(), port(), port()) to listOf(hit),
        LoggingGapsAction(port(), port(), clock) to LoggingGaps(listOf(today), today, today, 1),
        NoSpendDaysAction(port(), port(), port(), clock) to NoSpendDays(1, today, today),
        ListCategoriesAction(port()) to listOf(
            CategoryWithStats(
                Category("food", "Food", null, "tabler:dots", "grey", CategoryKind.EXPENSE, Bucket.NEEDS, 3, false, false, false),
                CategoryStats(1, canaryAmount, today),
            ),
        ),
        ListAccountsAction(port()) to listOf(AccountWithBalance(Account("bank", canaryName, "bank", null, false), canaryAmount.minor, 1)),
        GetBalanceAction(port()) to canaryAmount.minor,
        ListOpenProposalsAction(port()) to OpenProposals(1, 2, 1),
        ListLearnedAction(port(), port(), port()) to listOf(LearnedItem("reward", PreferenceKind.WORD_TO_CATEGORY, canaryTarget, 3)),
        StreakStatusAction(port()) to StreakStatus(1, 3, 2, true),
        ExportDataAction(port()) to File("/tmp/Sensitive Export File.csv"),
        GetEntryAction(port()) to entry,
        BudgetBasisAction(port(), port(), port(), port(), clock) to facts,
        SuggestLimitsAction(port(), port(), port(), port(), clock) to SuggestResult(
            facts,
            LimitSuggester.suggest(Strategy.SAME_AS_BASIS, emptyList(), facts.basis, facts.categories),
        ),
        RecurringDetectorAction(port(), port(), port(), port(), clock) to
            RecurringReport(listOf(RecurringItem("food", "rent", canaryAmount, 3)), mapOf("food" to "Food")),
        QueryLedgerAction(port()) to LedgerReport(
            LedgerValue(amount = canaryAmount), 1, emptyList(), null, LedgerRange(today, today), null, 0, 0, LedgerGroup.NONE, false,
        ),
    )
    private val policy = PolicyEngine { GateDecision.Allowed }
    private val actions = SetActionCatalog(fixtures.keys + setOf(nonRead(ActionKind.WRITE), nonRead(ActionKind.NAVIGATE), nonRead(ActionKind.DESTRUCTIVE)))
    private val executor = ActionExecutor(actions, policy) { _, _, _ -> error("No writes") }
    private val provider = AppActionProvider(actions, executor, port(), policy)
    private val catalog = ToolCatalog(provider)

    @Test fun everyReadHasACompleteCardAndRendersFactsWithCoreProjection() {
        assertEquals(fixtures.keys.map { it.spec.name.value }.toSet(), catalog.descriptors.map { it.id }.toSet())
        for ((action, raw) in fixtures) {
            val name = action.spec.name.value
            val tool = checkNotNull(catalog.find(name))
            assertEquals(action.spec.featureKey, tool.featureKey)
            assertEquals(action.spec.lockSafe, tool.lockSafe)
            assertEquals(ActionKind.READ, tool.kind)
            val represented = (tool.returns.fields + tool.returns.rows + tool.returns.meta + tool.returns.comparison).map { it.source }.toSet()
            assertTrue(action.spec.outputFields.all { it.key in represented }, name)
            val result = provider.project(name, "r1", input(), raw)
            assertTrue(result.facts.isNotEmpty() && result.facts.none { "unavailable" in it }, "$name ${result.facts}")
            val payload = result.modelPayload().toString()
            for (value in listOf(canaryName, canaryTarget, canaryAmount.minor.toString(), "Sensitive Export File", "Sensitive Peer Account")) {
                assertFalse(value in payload, "$name leaked $value")
            }
            val fields = tool.returns.fields + tool.returns.rows + tool.returns.meta + tool.returns.comparison
            for (field in action.spec.outputFields.filter { it.sensitivity == Sensitivity.CORE }) {
                assertTrue(fields.any { it.source == field.key && it.sensitivity == Sensitivity.CORE }, "$name ${field.key} lost its sensitivity")
            }
            assertTrue(tool.returns.empty.isNotEmpty(), name)
        }
    }

    @Test fun theEnginesFactsAreItsOwnSentencesWithAmountsAsRefs() {
        val result = provider.project("diagnose_spending", "r1", input(), analysis)
        val over = result.facts.single { it.contains("over its") }
        assertEquals("Food is {r1.F1.over} over its {r1.F1.limit} budget.", over)
        assertEquals(
            Money(canaryAmount.minor + 1_000 - canaryAmount.minor / 2),
            (result.refs["r1.F1.over"] as app.pennypulse.core.ai.privacy.Held.Amount).money,
        )
        assertFalse("txn-canary" in result.modelPayload().toString(), "entry ids never leave the phone")
    }

    @Test fun theForecastCardCarriesItsHabitsAsRefs() {
        val result = provider.project("spend_forecast", "r2", input(), forecast)
        assertTrue(forecast.forecast?.habits?.isNotEmpty() == true)
        assertTrue(result.facts.any { it.startsWith("At this pace") }, result.facts.toString())
        val payload = result.modelPayload().toString()
        assertTrue("H1" in payload, payload)
        assertFalse("txn-canary" in payload, "entry ids never leave the phone")
        assertFalse(canaryAmount.minor.toString() in payload)
    }

    @Test fun whatIfArgumentsBecomeTheFramesWhatIfs() {
        val descriptor = checkNotNull(catalog.find("spend_forecast"))
        fun frame(json: String) = Arguments(descriptor, app.pennypulse.formats.FormatJson.parseToJsonElement(json) as JsonObject, input()).forecastFrame()
        assertEquals(emptyList(), frame("{}").whatIfs)
        assertEquals(listOf(WhatIf.SkipHabit("H2", 3)), frame("""{"skip_habit":"H2","skip_times":3}""").whatIfs)
        assertEquals(listOf(WhatIf.SkipHabit("H1", null), WhatIf.MoreOccasion(null)), frame("""{"skip_habit":"H1","one_more":true}""").whatIfs)
        assertEquals(listOf(WhatIf.WithoutOccasion(today)), frame("""{"without_day":"today"}""").whatIfs)
        // An amount is only ever a candidate or a ref: the model can't write its own number (HL5).
        kotlin.test.assertFailsWith<BadArg> { frame("""{"one_more_amount":"3000"}""") }
    }

    @Test fun selectorOnlyOffersAllowedReadsAndCanExpandOneToolset() = runTest {
        val selector = ToolsetSelector(catalog, policy)
        val allIds = actions.all().map { it.name.value }.toSet()
        val initial = selector.select(false, allIds)
        assertEquals(fixtures.size - 1, initial.offered.size)
        assertFalse(initial.offered.any { it.id == "export_data" || it.kind != ActionKind.READ })
        assertTrue(selector.select(true, allIds).offered.isEmpty())
        val deniedPolicy = PolicyEngine { GateDecision.Hidden }
        assertTrue(ToolsetSelector(catalog, deniedPolicy).select(false, allIds).offered.isEmpty())
        assertEquals(setOf("list_accounts", "get_balance", "spending_by_account"), selector.select(false, intentTags = setOf("balance")).offered.ids())
        val one = selector.select(false, setOf("get_balance"))
        val added = selector.expand(one, Toolset.BUDGETS, false)
        assertTrue(added.offered.ids().containsAll(setOf("get_balance", "budget_pace")))
        assertTrue(added.expanded)
        assertEquals(added, selector.expand(added, Toolset.RECORDS, false))
        assertTrue(selector.capabilityMap().any { it.startsWith("Analysis") })
        assertIs<PennyResult.Err>(catalog.run("export_data", "r1", JsonObject(emptyMap()), input(), false))
        val deniedProvider = AppActionProvider(actions, executor, port(), deniedPolicy)
        assertIs<PennyResult.Err>(deniedProvider.run("get_spending", "r1", JsonObject(emptyMap()), input(), false))
    }

    @Test fun cardsAndCapabilityMapMatchSnapshot() {
        val snapshot = catalog.descriptors.joinToString("\n\n", transform = ToolCard::render) +
            "\n\n" + ToolsetSelector(catalog, policy).capabilityMap().joinToString("\n") + "\n"
        System.getenv("UPDATE_TOOL_CARDS")?.let { File(it).writeText(snapshot) }
        val expected = checkNotNull(javaClass.getResource("/tools/tool-cards.txt")).readText()
        assertEquals(expected, snapshot)
    }

    private fun List<ToolDescriptor>.ids() = map { it.id }.toSet()

    private fun input() = ToolInput(PreparedInput("Question", Language.EN, emptyList(), today), TokenTable())

    private fun nonRead(kind: ActionKind): Action<Unit, Unit> = object : Action<Unit, Unit> {
        override val spec = ActionSpec(ActionName(kind.name.lowercase()), kind, FeatureKey.READS_BASIC, false, emptyList())

        override suspend fun run(input: Unit, ctx: ActionContext): PennyResult<Unit> = error("Unexpected non-read tool")
    }

    private inline fun <reified T : Any> port(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> error("Unexpected read") } as T
}
