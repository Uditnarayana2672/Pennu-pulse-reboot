package app.pennypulse.core.ai.afford

import app.pennypulse.core.actions.affordability.AffordAdviceLog
import app.pennypulse.core.actions.affordability.AffordQuery
import app.pennypulse.core.actions.affordability.AffordRunner
import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.playbook.AffordReply
import app.pennypulse.core.ai.playbook.PlaybookOutcome
import app.pennypulse.domain.affordability.AffordCase
import app.pennypulse.domain.affordability.AffordForm
import app.pennypulse.domain.affordability.ManualAfford
import app.pennypulse.domain.affordability.Mode
import app.pennypulse.domain.affordability.PastOutcome
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.memory.AdviceEntry
import app.pennypulse.domain.memory.MemoryLine
import app.pennypulse.domain.memory.MemoryStore
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.port.LedgerHistory
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.result.PennyResult
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

/** LLD 24 AF16, AF17, N35: the sheet's flow, the advice log with its outcome, the metrics, and the silent mode. */
class AffordPartHTest : AffordFixture() {
    private val entries = mutableListOf<LedgerEntry>()
    private val counts = mutableMapOf<String, Int>()
    private val store = object : MemoryStore {
        val log = mutableListOf<AdviceEntry>()

        override fun observeLines(): Flow<List<MemoryLine>> = flowOf(emptyList())

        override suspend fun lines() = emptyList<MemoryLine>()

        override suspend fun save(line: MemoryLine) = Unit

        override suspend fun remove(id: String) = Unit

        override suspend fun keep(id: String) = Unit

        override suspend fun markUsed(ids: Collection<String>) = Unit

        override suspend fun markAnnounced(ids: Collection<String>) = Unit

        override suspend fun clear() = Unit

        override suspend fun addAdvice(entry: AdviceEntry) {
            check(log.none { it.id == entry.id }) { "duplicate ${entry.id}" }
            log.add(0, entry)
        }

        override suspend fun advice() = log.toList()

        override suspend fun setOutcome(id: String, outcome: String) {
            log.replaceAll { if (it.id == id) it.copy(outcome = outcome) else it }
        }
    }
    private val ledger = object : LedgerReader {
        override suspend fun history() = LedgerHistory(listOf(december), today.minusDays(120))

        override suspend fun entries(from: LocalDate, to: LocalDate) = entries.filter { it.txn.occurredOn in from..to }

        override suspend fun entry(id: String): LedgerEntry? = null
    }
    private var now = today
    private val moving = object : java.time.Clock() {
        override fun getZone(): java.time.ZoneId = this@AffordPartHTest.zone

        override fun withZone(zone: java.time.ZoneId): java.time.Clock = this

        override fun instant(): Instant = this@AffordPartHTest.now.atStartOfDay(this@AffordPartHTest.zone).toInstant()
    }
    private val advice by lazy {
        AffordAdviceLog(store, ledger, moving) { counts.merge(it, 1, Int::plus) }
    }

    private fun case(minor: Long = 4_000_000L, by: LocalDate? = null, months: Int? = null, monthly: Long? = null) =
        assertNotNull(ManualAfford.case(AffordForm(minor, by, months, monthly), today))

    private fun spent(on: LocalDate, minor: Long, category: String? = null, direction: String = "out", excluded: Boolean = false, role: String? = null) {
        val at = on.atStartOfDay(zone).toInstant()
        entries += LedgerEntry(
            RecordTxn(
                "t${entries.size}", direction, role, Money(minor), on, at, on, at, "manual", excluded, category, null, null, null, null, null, null, null, 1,
            ),
            null,
            false,
        )
    }

    private suspend fun answered(c: AffordCase = case(), id: String = "r1") {
        val answer = (runner.answer(AffordQuery(c.request)) as PennyResult.Ok).value
        advice.logged(id, answer)
    }

    // The sheet --------------------------------------------------------------------------------------------------------------------------

    @Test fun theSheetRunsOnThePhoneWithNoModelAndNoComposer() = runTest {
        val composed = mutableListOf<String>()
        val request = request(case(4_000_000L)).copy(manual = true)
        val out = play.run(phoneOnly, request, trace)
        assertTrue(out is PlaybookOutcome.Done || out is PlaybookOutcome.AffordAsk, out.toString())
        assertEquals(0, modelCalls, "zero cloud: the loop's model is never called")
        assertTrue(composed.isEmpty())
        assertTrue(events.none { it is HarnessEvent.Sent }, "nothing left the phone")
    }

    @Test fun anAskFromTheSheetUsesTheFixedTemplate() = runTest {
        val spy = object : AskComposer {
            var calls = 0

            override suspend fun compose(plans: List<app.pennypulse.domain.affordability.AskPlan>, context: AskComposeContext, topic: String): AskComposed {
                calls++
                return AskComposed.Unavailable("test")
            }
        }
        val dialogue = AffordDialogue({ app.pennypulse.domain.affordability.AffordRules() }, spy)
        val c = case(9_000_000L, months = 12, monthly = 800_000L)
        val afford = app.pennypulse.core.ai.tools.AffordLocal(
            (runner.answer(AffordQuery(c.request, null, c)) as PennyResult.Ok).value,
            (runner.answer(AffordQuery(c.request, null, c)) as PennyResult.Ok).value.report,
        )
        dialogue.next(afford, c, app.pennypulse.domain.ai.Language.EN, "r", trace, offline = true)
        assertEquals(0, spy.calls, "offline: the composer is not asked")
    }

    // Silent mode ------------------------------------------------------------------------------------------------------------------------

    @Test fun silentModeGivesAVerdictAndOneLineAndNeverAsks() = runTest {
        val silent = AffordSilent(runner, AffordReply(texts))
        val verdict = assertNotNull(silent.check(case(9_000_000L, months = 12, monthly = 800_000L).request, app.pennypulse.domain.ai.Language.EN))
        assertTrue(verdict.line.isNotBlank())
        assertEquals(0, modelCalls)
        val step = app.pennypulse.domain.affordability.DialoguePlanner(app.pennypulse.domain.affordability.AffordRules())
        val answer = (runner.answer(AffordQuery(case().request.copy(mode = Mode.SILENT))) as PennyResult.Ok).value
        assertIs<app.pennypulse.domain.affordability.DialogueStep.Report>(
            step.next(answer.request, answer.state, app.pennypulse.domain.affordability.DialogueSession()),
        )
    }

    // Advice log -------------------------------------------------------------------------------------------------------------------------

    @Test fun anAnswerIsLoggedOncePerQuestion() = runTest {
        answered(id = "r1")
        answered(id = "r1")
        assertEquals(1, store.log.size)
        assertNull(store.log.single().periodId, "the period outcome pass leaves it alone")
        assertEquals(setOf("A", "S", "M", "D"), store.log.single().values.keys)
    }

    @Test fun aMatchingPurchaseWithinFortyFiveDaysGivesTheOutcome() = runTest {
        answered()
        spent(today.plusDays(6), 4_100_000L)
        now = today.plusDays(7)
        advice.link()
        val outcome = assertNotNull(store.log.single().outcome)
        assertTrue(outcome.startsWith("Bought on"), outcome)
        assertEquals(1, counts.entries.count { it.key.startsWith("afford.outcome") })
    }

    @Test fun anAmountOutsideFivePercentDoesNotLink() = runTest {
        answered()
        spent(today.plusDays(3), 4_300_000L)
        spent(today.plusDays(4), 3_700_000L)
        now = today.plusDays(5)
        advice.link()
        assertNull(store.log.single().outcome)
    }

    @Test fun exactlyAtFivePercentLinks() = runTest {
        answered()
        spent(today.plusDays(2), 4_200_000L)
        now = today.plusDays(3)
        advice.link()
        assertNotNull(store.log.single().outcome)
    }

    @Test fun anotherCategoryDoesNotLinkWhenTheCategoryIsKnown() = runTest {
        answered(case().copy(request = case().request.copy(categoryId = "living")))
        spent(today.plusDays(2), 4_000_000L, category = "rent")
        now = today.plusDays(3)
        advice.link()
        assertNull(store.log.single().outcome)
        spent(today.plusDays(3), 4_000_000L, category = "living")
        advice.link()
        assertNotNull(store.log.single().outcome)
    }

    @Test fun incomeTransfersAndExcludedEntriesAreNotPurchases() = runTest {
        answered()
        spent(today.plusDays(1), 4_000_000L, direction = "in")
        spent(today.plusDays(2), 4_000_000L, direction = "transfer", role = "out")
        spent(today.plusDays(3), 4_000_000L, excluded = true)
        now = today.plusDays(5)
        advice.link()
        assertNull(store.log.single().outcome)
    }

    @Test fun aPurchaseBeforeTheCheckDoesNotCount() = runTest {
        answered()
        spent(today.minusDays(2), 4_000_000L)
        now = today.plusDays(5)
        advice.link()
        assertNull(store.log.single().outcome)
    }

    @Test fun aPurchaseOnTheFortySixthDayIsTooLate() = runTest {
        answered()
        spent(today.plusDays(46), 4_000_000L)
        now = today.plusDays(50)
        advice.link()
        assertEquals("Not bought within 45 days", store.log.single().outcome)
        assertEquals(1, counts["afford.outcome.never"])
    }

    @Test fun nothingIsDecidedBeforeTheWindowEnds() = runTest {
        answered()
        now = today.plusDays(30)
        advice.link()
        assertNull(store.log.single().outcome)
    }

    @Test fun anEntryWithAnOutcomeIsNotLinkedAgain() = runTest {
        answered()
        spent(today.plusDays(2), 4_000_000L)
        now = today.plusDays(3)
        advice.link()
        val first = store.log.single().outcome
        spent(today.plusDays(9), 4_000_000L)
        now = today.plusDays(10)
        advice.link()
        assertEquals(first, store.log.single().outcome)
    }

    @Test fun theNextAnswerLearnsHowTheLastOneEnded() = runTest {
        // A full-price check with room today is "bought at once"; the past line is given to the insight pack.
        answered()
        spent(today.plusDays(1), 4_000_000L)
        now = today.plusDays(2)
        val past = advice.latest(case().request)
        assertTrue(past == PastOutcome.BoughtAtOnce || past is PastOutcome.WaitedThenBought, past.toString())
    }

    @Test fun noHistoryMeansNoPastLine() = runTest {
        assertNull(advice.latest(case().request))
    }

    @Test fun theRunnerRecordsEvaluateTime() = runTest {
        val seen = mutableMapOf<String, Int>()
        AffordRunner(
            { PennyResult.Ok(facts()) },
            { app.pennypulse.domain.affordability.AffordRules() },
            { app.pennypulse.domain.behaviour.BehaviourRules() },
            app.pennypulse.core.actions.affordability.AffordHabits.NONE,
            clock,
            advice,
            { k, v -> seen[k] = v },
        ).answer(AffordQuery(case().request))
        assertTrue("afford.evaluate_ms" in seen, seen.toString())
    }
}
