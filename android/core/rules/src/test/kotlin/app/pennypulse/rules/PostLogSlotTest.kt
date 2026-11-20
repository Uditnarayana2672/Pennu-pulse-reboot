package app.pennypulse.rules

import app.pennypulse.domain.event.DomainEventBus
import app.pennypulse.domain.event.TxnDirection
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.GateDecision
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private val warning = PostLogCard.Warning("Food", 82, 80)
private val quote = PostLogCard.Quote("q1", "A small leak sinks a great ship.", "Penny Pulse", PostLogWhy.RepeatedSmall("Food", 3, 7))
private val insight = PostLogCard.Insight("i1", "Third coffee this week.", PostLogWhy.Insight(InsightKind.REPETITION))

private class FakeRule(
    override val priority: Int,
    override val featureKey: String = "k",
    private val card: PostLogCard? = null,
    private val fails: Boolean = false,
) : PostLogRule {
    var calls = 0

    override suspend fun evaluate(ctx: PostLogContext): PostLogCard? {
        calls++
        if (fails) error("boom")
        return card
    }
}

private class MutableClock(var now: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId?): Clock = this

    override fun instant(): Instant = now
}

/** B1 / S4-C2 / S4-C4 / S4-C9, from LLD 06 §1 and §5: the slot order, one line per save, and which saves get nothing. */
class PostLogSlotTest {
    private val clock = MutableClock(Instant.parse("2026-08-11T06:00:00Z"))
    private val sessions = SessionTracker(clock)
    private var allowed: Set<String> = setOf("k", "quotes", "insights")

    private fun slot(vararg rules: PostLogRule) = PostLogSlot(rules.toSet(), {
        if (it in
            allowed
        ) {
            GateDecision.Allowed
        } else {
            GateDecision.Locked
        }
    }, sessions, clock)

    @Test fun theFirstRuleThatFiresWinsAndTheRestNeverRun() = runTest {
        val budget = FakeRule(10, card = warning)
        val quotes = FakeRule(20, card = quote)
        val insights = FakeRule(30, card = insight)
        // Registered in a scrambled order: priority decides, never registration (S4-C4).
        assertEquals(warning, slot(insights, quotes, budget).onSaved(saved()))
        assertEquals(listOf(1, 0, 0), listOf(budget, quotes, insights).map { it.calls })
    }

    @Test fun whenNothingEarlierFiresTheNextRuleIsTried() = runTest {
        assertEquals(quote, slot(FakeRule(10), FakeRule(20, card = quote), FakeRule(30, card = insight)).onSaved(saved()))
        assertEquals(insight, slot(FakeRule(10), FakeRule(20), FakeRule(30, card = insight)).onSaved(saved()))
        assertNull(slot(FakeRule(10), FakeRule(20), FakeRule(30)).onSaved(saved()))
        assertNull(slot().onSaved(saved()))
    }

    @Test fun aRuleWhoseFeatureKeyIsRefusedIsSkipped() = runTest {
        allowed = setOf("k")
        val quotes = FakeRule(20, featureKey = "quotes", card = quote)
        assertEquals(insight, slot(quotes, FakeRule(30, featureKey = "k", card = insight)).onSaved(saved()))
        assertEquals(0, quotes.calls)
    }

    @Test fun aBrokenRuleNeverCostsTheUserTheNextOne() = runTest {
        assertEquals(insight, slot(FakeRule(10, fails = true), FakeRule(30, card = insight)).onSaved(saved()))
    }

    @Test fun editsBackfillsTransfersAndOtherChannelsGetNothing() = runTest {
        val rule = FakeRule(10, card = warning)
        val slot = slot(rule)
        listOf(
            saved(isEdit = true),
            saved(isBackfill = true),
            saved(direction = TxnDirection.TRANSFER, category = null),
            saved(channel = Channel.WIDGET),
            saved(channel = Channel.SMS),
        ).forEach {
            assertFalse(slot.eligible(it))
            assertNull(slot.onSaved(it))
        }
        assertEquals(0, rule.calls)
        assertTrue(slot.eligible(saved(direction = TxnDirection.IN)), "income is a new manual save: quotes may fit it")
        assertEquals(warning, slot.onSaved(saved()))
    }

    @Test fun theRulesSeeTheSessionAndToday() = runTest {
        var seen: PostLogContext? = null
        val spy = object : PostLogRule {
            override val priority = 1
            override val featureKey = "k"

            override suspend fun evaluate(ctx: PostLogContext): PostLogCard? {
                seen = ctx
                return null
            }
        }
        sessions.onForeground()
        slot(spy).onSaved(saved(id = "x"))
        assertEquals("x", seen?.saved?.id)
        assertEquals(TODAY, seen?.today)
        assertEquals(SessionState(1, false), seen?.session)
    }

    // The coordinator: bus in, one outcome per eligible save, idempotent (S4-C3).

    @Test fun theCoordinatorKeepsTheOutcomeAndHandlesAnEventOnlyOnce() = runTest {
        val rule = FakeRule(10, card = warning)
        val coordinator = PostLogCoordinator(slot(rule), DomainEventBus())
        coordinator.handle(saved(id = "a"))
        coordinator.handle(saved(id = "a"))
        assertEquals(1, rule.calls)
        assertEquals(warning, coordinator.cardFor("a"))
        coordinator.handle(saved(id = "b"))
        assertEquals(2, rule.calls)
        assertEquals(warning, coordinator.cardFor("b"))
    }

    @Test fun anOutcomeWithNoCardAnswersAtOnceWithNull() = runTest {
        val coordinator = PostLogCoordinator(slot(FakeRule(10)), DomainEventBus())
        coordinator.handle(saved(id = "a"))
        assertNull(coordinator.cardFor("a"))
        assertEquals("a", coordinator.outcome.value?.txnId)
    }

    @Test fun aSaveThatNeverGetsAnOutcomeAsksNobodyForLong() = runTest {
        val coordinator = PostLogCoordinator(slot(FakeRule(10, card = warning)), DomainEventBus())
        coordinator.handle(saved(id = "e", isEdit = true))
        assertNull(coordinator.cardFor("e"))
        assertNull(coordinator.outcome.value)
    }

    // The session tracker (LLD 06 §5): a session ends after 30 minutes in the background.

    @Test fun aQuickReturnKeepsTheSessionAndALongOneStartsANewOne() {
        sessions.onForeground()
        sessions.markQuoteShown()
        assertEquals(SessionState(1, true), sessions.current())
        sessions.onBackground()
        clock.now = clock.now.plus(Duration.ofMinutes(29))
        sessions.onForeground()
        assertEquals(SessionState(1, true), sessions.current(), "29 minutes away: same session, still no second quote")
        sessions.onBackground()
        clock.now = clock.now.plus(Duration.ofMinutes(30))
        sessions.onForeground()
        assertEquals(SessionState(2, false), sessions.current(), "30 minutes away ends the session")
    }

    @Test fun aSaveBeforeAnyLifecycleEventStillBelongsToASession() {
        assertEquals(SessionState(1, false), sessions.current())
        sessions.markQuoteShown()
        sessions.onForeground()
        assertEquals(SessionState(1, true), sessions.current(), "the first foreground event continues session 1")
    }
}
