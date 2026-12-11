package app.pennypulse.domain.affordability

import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** LLD 24 §12 worked examples and the N17 maths (part A). */
class AffordEngineTest {
    private fun solverFor(facts: AffordFacts): Pair<HeadroomSolver, Projection> {
        val projection = projectionOf(stateOf(facts))
        return HeadroomSolver(projection) to projection
    }

    @Test fun `s12 example 1 laptop M0 is 4,800 and the earliest full date is 1 Jan`() {
        val (solver, projection) = solverFor(laptopFacts())
        assertEquals(r(4_800), solver.m()[0])
        assertEquals(r(4_800), solver.safeToday(r(45_000)))
        assertEquals(LocalDate.of(2027, 1, 1), solver.earliestFullDate(r(45_000), cycleDays = 31))
        // 31 Dec: 38,000 - 4,200 - 14,000 = 19,800 (headroom 4,800).
        assertEquals(r(19_800), projection.balance[projection.dayOf(LocalDate.of(2026, 12, 31))])
        assertEquals(r(48_600), solver.m()[projection.dayOf(LocalDate.of(2027, 1, 1))])
        assertEquals(r(63_600), projection.balance[projection.dayOf(LocalDate.of(2027, 1, 31))])
    }

    @Test fun `s12 example 1 the 6 month EMI is safe and the lowest point is 19,800 on 31 Dec`() {
        val (solver, projection) = solverFor(laptopFacts())
        val first = LocalDate.of(2027, 1, 3)
        val schedule = (0 until 6).map { projection.dayOf(first.plusMonths(it.toLong())) to r(7_825) }
        assertTrue(solver.isScheduleSafe(schedule))
        val low = solver.lowestPoint(schedule)
        assertEquals(LocalDate.of(2026, 12, 31), low.date)
        assertEquals(r(19_800), low.headroom + projection.cushion)
        // Full payment now and on 1 Dec... are not safe: only 4,800 is free until salary.
        assertTrue(!solver.isPaymentSafe(0, r(45_000)))
    }

    @Test fun `s12 example 2 with 1,20,000 in the bank M0 is 86,800 and full payment is safe today`() {
        val (solver, _) = solverFor(laptopFacts(balance = r(120_000)))
        assertEquals(r(86_800), solver.m()[0])
        assertEquals(r(45_000), solver.safeToday(r(45_000)))
        assertEquals(0, solver.earliestFullDay(r(45_000), cycleDays = 31))
    }

    @Test fun `N17 safe today is clamped to between zero and the amount`() {
        val (solver, _) = solverFor(laptopFacts())
        assertEquals(r(1_000), solver.safeToday(r(1_000)))
        assertEquals(r(4_800), solver.safeToday(r(100_000)))
    }

    @Test fun `N17 schedule test equals a brute-force day by day check on 200 random schedules`() {
        val (solver, projection) = solverFor(laptopFacts())
        val random = Random(20261211)
        val horizon = projection.lastDay
        repeat(200) {
            val payments = (0 until random.nextInt(1, 6)).map { random.nextInt(0, horizon) to random.nextLong(r(500), r(60_000)) }
            val sorted = payments.sortedBy { it.first }
            val firstDay = sorted.first().first
            var brute = true
            for (d in firstDay..horizon) {
                val paid = sorted.filter { it.first <= d }.sumOf { it.second }
                if (projection.headroom[d] - paid < 0) brute = false
            }
            assertEquals(brute, solver.isScheduleSafe(payments), "schedule $payments")
        }
    }

    @Test fun `N17 a partial payment's second date equals the earliest full date`() {
        val (solver, _) = solverFor(laptopFacts())
        val amount = r(45_000)
        val today = solver.safeToday(amount)
        val tStar = solver.earliestFullDay(amount, cycleDays = 31)
        val secondDay = (0..solver.m().lastIndex).first { solver.isScheduleSafe(listOf(0 to today, it to amount - today)) }
        assertEquals(tStar, secondDay)
    }

    @Test fun `N17 EMI envelope is the smallest of M(tj) over j floored to 100 rupees`() {
        val (solver, projection) = solverFor(laptopFacts())
        val first = LocalDate.of(2027, 1, 3)
        val envelope = solver.emiEnvelope(6, first)
        val expected = (1..6).minOf { j -> solver.m()[projection.dayOf(first.plusMonths(j - 1L))] / j }
        assertEquals((expected / r(100)) * r(100), envelope)
        assertEquals(setOf(3, 6, 9, 12, 18, 24), solver.emiEnvelopes(first).keys)
    }

    @Test fun `N15 horizon is at least 90 days, covers the last payment plus a cycle, and stops at 365`() {
        val rules = AffordRules()
        assertEquals(90, Horizon.endDay(rules, cycleDays = 30))
        assertEquals(190 + 30, Horizon.endDay(rules, cycleDays = 30, lastPaymentDay = 190))
        assertEquals(365, Horizon.endDay(rules, cycleDays = 30, lastPaymentDay = 400))
        assertEquals(125 + 30, Horizon.endDay(rules, cycleDays = 30, deadlineDay = 125))
    }

    @Test fun `determinism same input gives identical state and projection`() {
        val a = stateOf(laptopFacts())
        val b = stateOf(laptopFacts())
        assertEquals(a, b)
        assertTrue(projectionOf(a).balance.contentEquals(projectionOf(b).balance))
    }

    // ----- properties (fixed seed) -----

    @Test fun `properties safe is within range, more opening and income never lower it, a commitment never raises it`() {
        val base = stateOf(laptopFacts())
        val random = Random(7)
        val amount = r(45_000)
        fun safe(state: FinancialState) = HeadroomSolver(projectionOf(state)).safeToday(amount)
        val baseSafe = safe(base)
        assertTrue(baseSafe in 0..amount)
        repeat(50) {
            val extra = random.nextLong(0, r(80_000))
            val day = random.nextInt(0, 300)
            val more = base.copy(opening = base.opening + extra)
            val income = base.copy(income = base.income + IncomeEvent(base.today.plusDays(day.toLong()), extra, "x"))
            val commit = base.copy(
                commitments =
                base.commitments + Commitment.Dated(null, CommitmentSource.USER_CONFIRMED_RECURRING, extra, "c", base.today.plusDays(day.toLong())),
            )
            assertTrue(safe(more) >= baseSafe, "opening")
            assertTrue(safe(income) >= baseSafe, "income")
            assertTrue(safe(commit) <= baseSafe, "commitment")
            assertTrue(safe(more) in 0..amount)
        }
    }

    @Test fun `performance state and projection for 2,000 transactions is under 30 ms`() {
        val base = laptopFacts()
        val history = (0 until 2_000).map { HistoryEntry("living", base.pastPeriods[it % 3].startsOn.plusDays((it % 28).toLong()), r(100) + it) }
        val facts = base.copy(history = history)
        val builder = StateBuilder(clockOn(facts.today))
        val projector = CashProjector(AffordRules())
        repeat(30) { HeadroomSolver(projector.project(builder.build(facts))).m() }
        val best = (0 until 10).minOf {
            val start = System.nanoTime()
            val state = builder.build(facts)
            HeadroomSolver(projector.project(state)).m()
            (System.nanoTime() - start) / 1_000_000
        }
        assertTrue(best < 30, "best of 10 took $best ms")
    }
}
