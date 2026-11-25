package app.pennypulse.core.ai.tools

import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.records.GetEntryAction
import app.pennypulse.core.actions.records.QueryLedgerAction
import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.core.ai.privacy.Held
import app.pennypulse.core.ai.privacy.Identity
import app.pennypulse.core.ai.privacy.TokenTable
import app.pennypulse.domain.ai.AccountOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.port.LedgerHistory
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class LedgerToolsTest {
    private val today = day("2026-11-25")
    private val old = day("2026-09-03")
    private val data = mutableListOf(
        entry("first", old, 100),
        entry("coffee", day("2026-11-12"), 45_123, note = "coffee from Acct Canary by Name Canary 9123456789"),
        entry("groceries", day("2026-11-14"), 20_000, category = "Groceries"),
        entry("meal", day("2026-11-21"), 15_000),
        entry("transfer", day("2026-11-12"), 160_000, direction = "transfer"),
        entry("review", day("2026-11-12"), 110_000, review = true),
        entry("prior", day("2026-10-21"), 15_000),
        entry("beyond", day("2026-10-30"), 5_000),
        entry("year", day("2025-11-12"), 20_000),
    )
    private val reader = object : LedgerReader {
        override suspend fun history() = LedgerHistory(
            listOf(
                span("year", "2025-11-11", "2025-12-10"),
                span("last", "2026-10-11", "2026-11-10"),
                span("now", "2026-11-11", "2026-12-10"),
            ),
            data.minOfOrNull { it.txn.occurredOn },
        )

        override suspend fun entries(from: LocalDate, to: LocalDate) = data.filter { it.txn.occurredOn in from..to }

        override suspend fun entry(id: String) = data.firstOrNull { it.txn.id == id }
    }
    private val policy = PolicyEngine { GateDecision.Allowed }
    private val actions = SetActionCatalog(setOf(QueryLedgerAction(reader), GetEntryAction(reader)))
    private val executor = ActionExecutor(actions, policy) { _, _, _ -> error("No writes") }
    private val catalog = ToolCatalog(AppActionProvider(actions, executor, reader, policy))

    @Test fun specificDatesRequireCandidateIdsAndLeaveMoneyAndAccountNamesOnDevice() = runTest {
        val prepared = input("what did I spend on 12 Nov")
        val result = run("""{"date":"r1"}""", prepared)
        assertEquals("1", result.value("count"))
        assertEquals("{r9.total}", result.value("total"))
        assertEquals(Held.Amount(Money(45_123)), result.refs["r9.total"])
        val outbound = result.modelPayload().toString()
        assertTrue(outbound.contains("coffee from {ACCOUNT_1} by {USER_NAME} [phone]"))
        for (private in listOf("45123", "Acct Canary", "Name Canary", "9123456789", "\"refs\"")) {
            assertFalse(outbound.contains(private), private)
        }
        assertEquals("1", result.meta("excluded_transfers"))
        assertEquals("1", result.meta("excluded_review"))
        assertTrue(result.facts.any { it.contains("Transfers excluded: 1") && it.contains("To review excluded: 1") })
        val guessed = call("""{"date":"2026-11-12"}""", prepared)
        assertIs<PennyError.Validation>(assertIs<PennyResult.Err>(guessed).error)
    }

    @Test fun inclusiveRangeWeekdaysCategoryAccountsWordsAndAmountBandAreCombined() = runTest {
        val result = run(
            """{"date":"r1","category":["Groceries"],"account":["ACCOUNT_1"],"amount_min":"a1","amount_max":"{r8.limit}"}""",
            input("Saturdays in November over ₹150", mapOf("r8.limit" to Held.Amount(Money(20_000)))),
        )
        assertEquals("1", result.value("count"))
        assertEquals("groceries", result.rows().single().getValue("id").jsonPrimitive.content)
        val words = run("""{"from":"r1","to":"r2","words":"COFFEE","amount_min":"a3"}""", input("12 Nov plus 15 Nov and ₹100"))
        assertEquals("1", words.value("count"))
        assertEquals("2026-11-12", words.meta("from"))
        assertEquals("2026-11-15", words.meta("to"))
        assertIs<PennyResult.Err>(call("""{"amount_min":100}""", input("expenses")))
        assertIs<PennyResult.Err>(call("""{"amount_min":"a1"}""", input("expenses on 12 Nov")))
    }

    @Test fun budgetsUseSalaryPeriodsAndCompareAtEveryRequestedBaseline() = runTest {
        val thisPeriod = run("""{"compare":"same_point_last_period","group_by":"weekday"}""")
        assertEquals("2026-11-11", thisPeriod.meta("from"))
        assertEquals("2026-11-25", thisPeriod.meta("to"))
        assertEquals("2026-10-25", thisPeriod.data.getValue("compare").jsonObject.getValue("to").jsonPrimitive.content)
        assertEquals(Held.Amount(Money(15_000)), thisPeriod.refs["r9.compare.previous"])
        assertEquals(setOf("thursday", "saturday"), thisPeriod.rows().map { it.getValue("key").jsonPrimitive.content }.toSet())
        assertEquals(Held.Amount(Money(20_000)), run("""{"compare":"previous_period"}""").refs["r9.compare.previous"])
        assertEquals(Held.Amount(Money(20_000)), run("""{"compare":"same_period_last_year"}""").refs["r9.compare.previous"])
        val cross = run("""{"from":"last","to":"this","measure":"count"}""")
        assertEquals("5", cross.value("total"))
    }

    @Test fun excludedExpensesDoNotContributeToEitherPeriod() = runTest {
        for (id in listOf("coffee", "prior")) {
            val original = data.single { it.txn.id == id }
            data += original.copy(txn = original.txn.copy(id = "excluded-$id", isExcluded = true))
        }
        val report = run("""{"compare":"previous_period"}""")
        assertEquals("3", report.value("count"))
        assertEquals(Held.Amount(Money(80_123)), report.refs["r9.total"])
        assertEquals(Held.Amount(Money(20_000)), report.refs["r9.compare.previous"])
    }

    @Test fun previousPeriodUsesTheImmediatelyPrecedingWindowForCustomDates() = runTest {
        data += entry("one day before", day("2026-11-11"), 10_000)
        val oneDay = run("""{"date":"r1","compare":"previous_period","measure":"count"}""", input("12 Nov"))
        val firstCompare = oneDay.data.getValue("compare").jsonObject
        assertEquals("2026-11-11", firstCompare.getValue("from").jsonPrimitive.content)
        assertEquals("2026-11-11", firstCompare.getValue("to").jsonPrimitive.content)
        assertEquals("1", firstCompare.getValue("previous").jsonPrimitive.content)
        assertEquals("0", firstCompare.getValue("change").jsonPrimitive.content)

        val custom = run("""{"date":"r1","compare":"previous_period"}""", input("12 to 14 Nov"))
        val secondCompare = custom.data.getValue("compare").jsonObject
        assertEquals("2026-11-09", secondCompare.getValue("from").jsonPrimitive.content)
        assertEquals("2026-11-11", secondCompare.getValue("to").jsonPrimitive.content)
        assertEquals(Held.Amount(Money(10_000)), custom.refs["r9.compare.previous"])
        assertTrue(custom.facts.any { "Comparison dates: 2026-11-09 through 2026-11-11." in it })
    }

    @Test fun aBaselineClippedByAvailableHistoryOmitsPercentChange() = runTest {
        data.removeAll { it.txn.id == "year" }
        data += entry("recent", day("2026-09-07"), 150)
        val report = run("""{"date":"r1","compare":"previous_period"}""", input("5 to 7 Sep"))
        val compare = report.data.getValue("compare").jsonObject
        assertEquals("2026-09-03", compare.getValue("from").jsonPrimitive.content)
        assertEquals("2026-09-04", compare.getValue("to").jsonPrimitive.content)
        assertEquals(Held.Amount(Money(100)), report.refs["r9.compare.previous"])
        assertNull(compare["change"])
        assertTrue(report.facts.any { "The windows have different lengths." in it })
    }

    @Test fun emptyRangesAndHistoryClampTellTheTruth() = runTest {
        data.removeAll { it.txn.id == "year" }
        val empty = run("""{"date":"r1"}""", input("1 Sep"))
        assertEquals("No entries match", empty.facts.first())
        assertEquals("2026-09-03", empty.meta("history_starts"))
        assertNull(empty.data["from"])
        assertTrue(empty.rows().isEmpty())
        val clamped = run("""{"date":"r1"}""", input("1 to 5 Sep"))
        assertEquals("2026-09-03", clamped.meta("from"))
        assertEquals("2026-09-05", clamped.meta("to"))
        assertTrue(clamped.facts.any { "History starts 2026-09-03" in it })
    }

    @Test fun allMeasuresUseFullMatchesAndRowsNeverExceedTen() = runTest {
        repeat(14) { data += entry("many$it", today, 100) }
        val counted = run("""{"measure":"count","top":10}""")
        assertEquals("17", counted.value("total"))
        assertEquals(10, counted.rows().size)
        assertEquals("true", counted.meta("rows_truncated"))
        assertEquals(Held.Amount(Money(45_123)), run("""{"measure":"max"}""").refs["r9.total"])
        assertEquals(Held.Amount(Money(100)), run("""{"measure":"min"}""").refs["r9.total"])
        assertEquals(Held.Amount(Money(81_523 / 17)), run("""{"measure":"avg"}""").refs["r9.total"])
        assertEquals("1.0000", run("""{"measure":"share"}""").value("total"))
        assertIs<PennyResult.Err>(call("""{"top":11}""", input("expenses")))
    }

    @Test fun transferAndReviewRequireOptInAndGetEntryReadsOneReviewedRow() = runTest {
        val all = run("""{"direction":"all","include_review":true}""")
        assertEquals("5", all.value("count"))
        assertEquals("0", all.meta("excluded_transfers"))
        assertEquals("0", all.meta("excluded_review"))
        val transfer = run("""{"direction":"transfer"}""")
        assertEquals("transfer", transfer.rows().single().getValue("id").jsonPrimitive.content)
        val one = catalog.run("get_entry", "r10", json("""{"id":"review"}"""), input("which entry"), false)
        assertEquals("true", assertIs<PennyResult.Ok<ToolResult>>(one).value.value("needs_review"))
        val absent = catalog.run("get_entry", "r10", json("""{"id":"nope"}"""), input("which entry"), false)
        assertEquals(listOf("No entry with that id"), assertIs<PennyResult.Ok<ToolResult>>(absent).value.facts)
    }

    @Test fun uuidFromLedgerRowsRoundTripsThroughGetEntry() = runTest {
        val id = java.util.UUID.fromString("98765432-1234-4abc-8def-987654321234").toString()
        data += entry(id, today, 100, note = "unique merchant")
        val p = app.pennypulse.core.ai.privacy.PrivacyFloor.agentRequest(Identity(), emptyList())
        val toolInput = p.toolInput(input("unique merchant").prepared)
        val query = run("""{"words":"unique merchant"}""", toolInput)
        val outbound = p.maskData(query.modelPayload()).jsonObject
        assertIs<PennyResult.Ok<*>>(p.check(outbound))
        val alias = outbound.getValue("data").jsonObject.getValue("rows").jsonArray.single().jsonObject.getValue("id").jsonPrimitive.content
        val one = catalog.run("get_entry", "r10", p.localArgs(json("""{"id":"$alias"}""")), toolInput, false)
        val result = assertIs<PennyResult.Ok<ToolResult>>(one).value
        assertEquals(id, result.value("id"))
        assertFalse(id in p.maskData(result.modelPayload()).toString())
    }

    private fun input(text: String, refs: Map<String, Held> = emptyMap()) = ToolInput(
        Preparer.prepare(PrepareRequest(text, Language.EN, today, accounts = listOf(AccountOption("acct", "Acct Canary", true)))),
        TokenTable(),
        refs,
        Identity(listOf("Name Canary")),
    )

    private suspend fun run(args: String, input: ToolInput = input("expenses")) =
        assertIs<PennyResult.Ok<ToolResult>>(call(args, input)).value

    private suspend fun call(args: String, input: ToolInput) = catalog.run("query_ledger", "r9", json(args), input, false)

    private fun ToolResult.value(key: String) = data.getValue(key).jsonPrimitive.content

    private fun ToolResult.meta(key: String) = data.getValue("meta").jsonObject.getValue(key).jsonPrimitive.content

    private fun ToolResult.rows() = data.getValue("rows").jsonArray.map { it.jsonObject }

    private fun json(value: String) = Json.parseToJsonElement(value).jsonObject

    private fun day(value: String) = LocalDate.parse(value)

    private fun span(id: String, start: String, end: String) = PeriodSpan(id, day(start), day(end))

    private fun entry(
        id: String,
        date: LocalDate,
        minor: Long,
        category: String = "Food",
        note: String? = null,
        direction: String = "out",
        review: Boolean = false,
    ) = LedgerEntry(
        RecordTxn(
            id, direction, null, Money(minor), date, Instant.EPOCH, date, Instant.EPOCH, "manual",
            false, category, category, null, null, note, "acct", "Acct Canary", null, 1,
        ),
        "now",
        review,
    )
}
