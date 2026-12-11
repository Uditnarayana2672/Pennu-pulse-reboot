package app.pennypulse.core.ai.tools

import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.affordability.AffordCheckAction
import app.pennypulse.core.actions.affordability.AffordHabits
import app.pennypulse.core.actions.affordability.AffordRunner
import app.pennypulse.core.actions.affordability.AffordScenarioAction
import app.pennypulse.core.actions.affordability.CutPlanAction
import app.pennypulse.core.actions.affordability.EmiEnvelopeAction
import app.pennypulse.core.actions.affordability.OfferCheckAction
import app.pennypulse.core.ai.harness.ContentTemplates
import app.pennypulse.core.ai.harness.Texts
import app.pennypulse.core.ai.playbook.AffordReply
import app.pennypulse.core.ai.playbook.AffordTrace
import app.pennypulse.core.ai.privacy.Held
import app.pennypulse.core.ai.privacy.Identity
import app.pennypulse.core.ai.privacy.PrivacyFloor
import app.pennypulse.core.ai.privacy.TokenTable
import app.pennypulse.domain.affordability.AccountFact
import app.pennypulse.domain.affordability.AccountKind
import app.pennypulse.domain.affordability.AffordFacts
import app.pennypulse.domain.affordability.AffordRules
import app.pennypulse.domain.affordability.BudgetPeriodFact
import app.pennypulse.domain.affordability.CategoryFact
import app.pennypulse.domain.affordability.HistoryEntry
import app.pennypulse.domain.affordability.IncomeFacts
import app.pennypulse.domain.affordability.LimitLine
import app.pennypulse.domain.ai.AmountCandidate
import app.pennypulse.domain.ai.DateCandidate
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Tense
import app.pennypulse.domain.ai.Word
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.content.ContentSource
import app.pennypulse.domain.debt.DebtDetail
import app.pennypulse.domain.debt.DebtPosition
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.port.LedgerHistory
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.formats.ContentParser
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** LLD 24 part D: the affordability skills, their cards, the privacy canaries and the phone's template-only answers on the §12 examples. */
class AffordToolsTest {
    private val today = LocalDate.of(2026, 12, 3)
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock = Clock.fixed(today.atStartOfDay(zone).toInstant(), zone)
    private val december = PeriodSpan("p-dec", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
    private val past = listOf(
        PeriodSpan("p-nov", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)),
        PeriodSpan("p-oct", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)),
        PeriodSpan("p-sep", LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30)),
    )
    private var balance = 3_800_000L

    private fun facts() = AffordFacts(
        today = today,
        accounts = listOf(AccountFact("bank", "Bank", AccountKind.BANK, balance, today.minusDays(2))),
        pending = emptyList(),
        categories = listOf(
            CategoryFact("rent", "Rent", Bucket.NEEDS, 1, spentCurrent = 1_500_000L),
            CategoryFact("living", "Living", Bucket.NEEDS, 2),
            CategoryFact(
                "bike",
                "Bike loan",
                Bucket.DEBT,
                1,
                debt = DebtPosition(DebtDetail("bike", DebtType.EMI, LocalDate.of(2026, 1, 1), Money(420_000L), YearMonth.of(2028, 3), 5), Money.ZERO),
            ),
        ),
        periods = listOf(
            BudgetPeriodFact(december, 8_500_000L, listOf(LimitLine("rent", 1_500_000L), LimitLine("living", 1_400_000L), LimitLine("bike", 420_000L))),
        ),
        pastPeriods = past,
        history = past.flatMap { p -> (0 until 4).map { HistoryEntry("living", p.startsOn.plusDays(it * 6L), 550_000L) } },
        income = IncomeFacts(8_500_000L, 1, 8_500_000L, today.minusDays(2)),
        savedCushion = 1_500_000L,
        dataDepthDays = 120,
    )

    private val reader = object : LedgerReader {
        override suspend fun history() = LedgerHistory(listOf(december), today.minusDays(120))

        override suspend fun entries(from: LocalDate, to: LocalDate) = emptyList<LedgerEntry>()

        override suspend fun entry(id: String): LedgerEntry? = null
    }
    private val runner = AffordRunner({ PennyResult.Ok(facts()) }, { AffordRules() }, { BehaviourRules() }, AffordHabits.NONE, clock)
    private val policy = PolicyEngine { GateDecision.Allowed }
    private val actions = SetActionCatalog(
        setOf(AffordCheckAction(runner), AffordScenarioAction(runner), EmiEnvelopeAction(runner), OfferCheckAction(runner), CutPlanAction(runner)),
    )
    private val catalog = ToolCatalog(AppActionProvider(actions, ActionExecutor(actions, policy) { _, _, _ -> error("No writes") }, reader, policy))
    private val library = ContentParser.parseText(File("../../app/src/main/assets/content/bundled.json").readText())
    private val texts = Texts(ContentTemplates(ContentSource { library }))

    private fun input(text: String): ToolInput {
        val amounts = listOf(45_000L, 7_825L, 17_000L, 1_500L).mapIndexed { n, r -> AmountCandidate("a${n + 1}", Money(r * 100), n..n) }
        val dates = listOf(LocalDate.of(2026, 12, 25), LocalDate.of(2027, 1, 3), LocalDate.of(2027, 1, 1))
            .mapIndexed { n, d -> DateCandidate("d${n + 1}", d, n..n, Tense.FUTURE) }
        val words = text.split(' ').map { Word(it, 0, it.length) }
        return ToolInput(PreparedInput(text, Language.EN, words, today, amounts = amounts, dates = dates), TokenTable())
    }

    private fun JsonObject.str(key: String) = getValue(key).jsonPrimitive.content

    private suspend fun call(
        tool: String,
        args: String,
        input: ToolInput,
    ) = catalog.run(tool, "r1", Json.parseToJsonElement(args).jsonObject, input, false)

    private fun amountId(
        input: ToolInput,
        rupees: Long,
    ) = input.prepared.amounts.first { it.value == Money(rupees * 100) }.id

    private fun dateId(
        input: ToolInput,
        day: LocalDate,
    ) = input.prepared.dates.first { it.value == day }.id

    private val laptopText = "can I afford a laptop for 45000 by 25 Dec on 6 month EMI of 7825 from 3 Jan"

    private fun ok(result: PennyResult<ToolResult>): ToolResult = (result as? PennyResult.Ok)?.value ?: error("tool failed: $result")

    private suspend fun laptop(extra: String = ""): ToolResult {
        val i = input(laptopText)
        val args = """{"amount":"${amountId(i, 45_000)}","deadline":"${dateId(i, LocalDate.of(2026, 12, 25))}","emi":"considering",""" +
            """"emi_amount":"${amountId(i, 7_825)}","emi_months":6,"emi_first":"${dateId(i, LocalDate.of(2027, 1, 3))}","item_kind":"laptop"$extra}"""
        return assertIs<PennyResult.Ok<ToolResult>>(call("afford_check", args, i)).value
    }

    @Test fun `afford_check gives the s12 verdict as facts and refs`() = runTest {
        val r = laptop()
        assertEquals("AFFORDABLE_WITH_PLAN", r.data.str("status"))
        assertEquals("emi_offer", r.data.str("method"))
        assertEquals("T2", r.data.str("tier"))
        assertEquals("B", r.data.str("grade"))
        assertEquals("2027-01-01", r.data.str("full_date"))
        assertEquals("{r1.safe_today}", r.data.str("safe_today"))
        assertEquals(Held.Amount(Money(480_000L)), r.refs["r1.safe_today"])
        assertEquals(Held.Amount(Money(480_000L)), r.refs["r1.free"])
        assertEquals("2026-12-31", r.data.str("until"))
        assertTrue(r.data.getValue("rows").jsonArray.size >= 3)
    }

    @Test fun `AF-C9 balance, income, cushion and the safe amount never appear in what the model is sent`() = runTest {
        val r = laptop()
        val sent = r.modelPayload().toString()
        for (private in listOf("3800000", "8500000", "1500000", "480000", "4800", "38000", "85000", "15000", "14000", "1400000")) {
            assertFalse(Regex("""(?<![0-9])$private(?![0-9])""").containsMatchIn(sent), "$private is in $sent")
        }
        assertTrue(r.refs.values.all { it is Held.Amount }, "every amount stays on the phone as a reference")
        assertTrue(r.coreRefs.isNotEmpty() && r.coreRefs.containsAll(r.refs.keys.filter { it.startsWith("r1.rep.") }))
    }

    @Test fun `N30 template only answer for the laptop is complete in English with zero model calls`() = runTest {
        val r = laptop()
        val local = AffordReply(texts).answer(assertNotNull(r.afford), Language.EN)
        val privacy = PrivacyFloor.agentRequest(Identity(), emptyList()).also { it.include(r) }
        val text = privacy.fill(assertNotNull(local).text).text
        assertTrue(text.startsWith("Yes, on the 6-month EMI: 6 × ₹7,825"), text)
        assertTrue("you have ₹38,000".lowercase() in text.lowercase(), text)
        assertTrue("₹4,800 free until 31 Dec" in text, text)
        assertTrue("In full, it fits from 1 Jan, when about ₹48,600 is free." in text, text)
        assertTrue("if your salary comes 3 days late, you'd go ₹5,15" in text, text)
        assertTrue("Confidence B:" in text && "paid on salary day" in text, text)
        assertFalse('{' in text || '}' in text, text)
        assertEquals(listOf("What if I wait till 1 Jan?", "I took the EMI", "Add rent's date"), local.chips.map { it.label })
    }

    @Test fun `N30 the same answer is complete in Hinglish and Hindi`() = runTest {
        val r = laptop()
        val privacy = PrivacyFloor.agentRequest(Identity(), emptyList()).also { it.include(r) }
        for ((language, marker) in listOf(Language.HINGLISH to "Haan", Language.HI to "हाँ")) {
            val text = privacy.fill(assertNotNull(AffordReply(texts).answer(assertNotNull(r.afford), language)).text).text
            assertTrue(text.startsWith(marker), text)
            assertTrue("₹7,825" in text && "₹4,800" in text, text)
            assertFalse('{' in text || '}' in text, text)
            assertTrue(text.lines().size >= 5, text)
        }
    }

    @Test fun `N30 s12 example 2 the user has the money and wants the EMI`() = runTest {
        balance = 12_000_000L
        val r = laptop().let { _ ->
            val i = input(laptopText)
            val args = """{"amount":"${amountId(i, 45_000)}","emi":"only","emi_amount":"${amountId(i, 7_825)}","emi_months":6,""" +
                """"emi_first":"${dateId(i, LocalDate.of(2027, 1, 3))}","item_kind":"laptop"}"""
            assertIs<PennyResult.Ok<ToolResult>>(call("afford_check", args, i)).value
        }
        assertEquals("AFFORDABLE_WITH_PLAN", r.data.str("status"))
        assertEquals("2026-12-03", r.data.str("full_date"))
        val privacy = PrivacyFloor.agentRequest(Identity(), emptyList()).also { it.include(r) }
        val text = privacy.fill(assertNotNull(AffordReply(texts).answer(assertNotNull(r.afford), Language.EN)).text).text
        assertTrue(text.startsWith("Yes, on the 6-month EMI"), text)
        assertTrue("Paying in full is safe today too, and saves ₹" in text, text)
        assertFalse("One risk" in text, text)
        assertFalse("you have" in text.lowercase(), "no waterfall when the money is there: $text")
    }

    @Test fun `AF-E02 afford_scenario waiting for a date changes the verdict, with the same refs discipline`() = runTest {
        val i = input("can I afford 45000 if I wait till 1 Jan")
        val args = """{"amount":"${amountId(i, 45_000)}","wait_until":"${dateId(i, LocalDate.of(2027, 1, 1))}"}"""
        val r = assertIs<PennyResult.Ok<ToolResult>>(call("afford_scenario", args, i)).value
        assertEquals("AFFORDABLE_LATER", r.data.str("status"))
        assertEquals("2027-01-01", r.data.str("full_date"))
    }

    @Test fun `N17 emi_envelope with no offer lists the most a month is safe for`() = runTest {
        val i = input("how much EMI can I afford for a 45000 laptop")
        val r = ok(call("emi_envelope", """{"amount":"${amountId(i, 45_000)}"}""", i))
        val rows = r.data.getValue("rows").jsonArray
        assertTrue(rows.isNotEmpty())
        assertTrue(rows.all { it.jsonObject.str("monthly").startsWith("{r1.row") })
    }

    @Test fun `N27 cut_plan and offer_check run on the same engine`() = runTest {
        balance = 5_800_000L
        val i = input("can I afford 17000 on EMI of 1500 for 12 months")
        val cut = ok(call("cut_plan", """{"amount":"${amountId(i, 17_000)}"}""", i))
        assertTrue(cut.data.containsKey("freed") || cut.facts.isNotEmpty())
        val offer = assertIs<PennyResult.Ok<ToolResult>>(
            call("offer_check", """{"amount":"${amountId(i, 17_000)}","emi_amount":"${amountId(i, 1_500)}","emi_months":12}""", i),
        ).value
        assertEquals("T2", offer.data.str("tier"))
    }

    @Test fun `a missing or unknown argument is a validation error, never a guess`() = runTest {
        val i = input("can I afford 45000")
        assertIs<PennyError.Validation>(assertIs<PennyResult.Err>(call("afford_check", "{}", i)).error)
        assertIs<PennyError.Validation>(assertIs<PennyResult.Err>(call("afford_check", """{"amount":"a1","nope":1}""", i)).error)
        assertIs<PennyError.Validation>(assertIs<PennyResult.Err>(call("afford_check", """{"amount":"a99"}""", i)).error)
    }

    @Test fun `the five cards are read tools with refs only for money`() {
        val ids = listOf("afford_check", "afford_scenario", "emi_envelope", "offer_check", "cut_plan")
        for (id in ids) {
            val tool = assertNotNull(catalog.find(id), id)
            assertTrue(tool.args.any { it.name == "amount" && it.required }, id)
            val moneyFields = (tool.returns.fields + tool.returns.rows).filter { it.type == ToolType.MONEY }
            assertTrue(moneyFields.isNotEmpty() && moneyFields.all { it.sensitivity == app.pennypulse.core.actions.Sensitivity.CORE }, id)
        }
        assertNull(catalog.find("afford_nothing"))
    }

    @Test fun `section 15 trace lines say what was checked, asked and compared without an amount`() = runTest {
        val lines = AffordTrace.lines(assertNotNull(laptop().afford)).map { it.text }
        assertTrue(lines.first().startsWith("Checked balances, salary, "), lines.toString())
        assertTrue(lines.any { it.startsWith("Looked ") && "lowest point 31 Dec" in it }, lines.toString())
        assertTrue(lines.any { it.startsWith("Compared ") && it.endsWith("ways to pay") }, lines.toString())
        assertTrue(lines.any { it.startsWith("Late-salary check: tight on 3 Jan") }, lines.toString())
        assertTrue(lines.none { Regex("""\d{4,}""").containsMatchIn(it) || "₹" in it }, lines.toString())
    }
}
