package app.pennypulse.domain.affordability

import app.pennypulse.domain.behaviour.SpendKind
import app.pennypulse.domain.debt.DebtDetail
import app.pennypulse.domain.debt.DebtPosition
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** AF-C12 (the budget is the spending plan), the N7–N11 rules and the §11.2 data edge cases. */
class AffordStateTest {
    private val dec = span("p-dec", "2026-12-01", "2026-12-31")
    private val past = listOf(span("p-nov", "2026-11-01", "2026-11-30"), span("p-oct", "2026-10-01", "2026-10-31"), span("p-sep", "2026-09-01", "2026-09-30"))

    private fun food(
        limit: Long? = r(10_000),
        carried: Long = 0,
        spent: Long = 0,
        kind: SpendKind? = null,
    ) = CategoryFact("food", "Food", Bucket.WANTS, 4, kind = kind, spentCurrent = spent) to limit?.let { LimitLine("food", it, carried) }

    private fun facts(
        category: CategoryFact,
        line: LimitLine?,
        history: List<HistoryEntry> = emptyList(),
        later: List<BudgetPeriodFact> = emptyList(),
        today: LocalDate = DEC3,
        capture: List<CaptureSample> = emptyList(),
    ) = AffordFacts(
        today = today,
        accounts = listOf(AccountFact("bank", "Bank", AccountKind.BANK, r(100_000), today)),
        pending = emptyList(),
        categories = listOf(category),
        periods = listOf(BudgetPeriodFact(dec, r(60_000), listOfNotNull(line))) + later,
        pastPeriods = past,
        history = history,
        income = IncomeFacts(r(60_000), 1, r(60_000)),
        capture = capture,
        savedCushion = 0,
        dataDepthDays = 200,
    )

    private fun spendIn(
        state: FinancialState,
        index: Int,
    ) = state.spending.periods[index].total

    @Test fun `AF-C12 rollover uses the effective limit`() {
        val (c, l) = food(limit = r(10_000), carried = r(2_000))
        assertEquals(r(12_000), spendIn(stateOf(facts(c, l)), 0))
    }

    @Test fun `AF-C12 a category with nothing spent yet uses its effective limit`() {
        val (c, l) = food(limit = r(10_000), spent = 0)
        assertEquals(r(10_000), spendIn(stateOf(facts(c, l)), 0))
    }

    @Test fun `AF-C12 the pace rule is spent over completed days times days in period, minus spent`() {
        // 3 Dec: 2 completed days of 31. Spent 1,000 -> projection ceil(1,000 * 31 / 2) = 15,500 > limit 10,000.
        val (c, l) = food(limit = r(10_000), spent = r(1_000))
        val state = stateOf(facts(c, l))
        assertEquals(r(15_500) - r(1_000), spendIn(state, 0))
        assertEquals(listOf(OverPace("food", r(15_500), r(10_000))), state.spending.overPace)
    }

    @Test fun `AF-C12 under pace keeps the limit as the plan, the remainder is limit minus spent`() {
        val (c, l) = food(limit = r(10_000), spent = r(100))
        val state = stateOf(facts(c, l))
        assertEquals(r(9_900), spendIn(state, 0))
        assertTrue(state.spending.overPace.isEmpty())
    }

    @Test fun `AF-C12 an empty January uses December's limits as the plan`() {
        val (c, l) = food(limit = r(10_000))
        val state = stateOf(facts(c, l))
        assertEquals(r(10_000), spendIn(state, 1))
        assertEquals(LocalDate.of(2027, 1, 1), state.spending.planFallbackPeriods.first())
    }

    @Test fun `AF-C12 a later period uses the larger of the plan and the 3 period average`() {
        val (c, l) = food(limit = r(10_000))
        val history = past.map { HistoryEntry("food", it.startsOn.plusDays(3), r(14_000)) } // 3 entries: median 14,000, none a spike
        assertEquals(r(14_000), spendIn(stateOf(facts(c, l, history)), 1))
    }

    @Test fun `AF-C12 unallocated money is never spending`() {
        val (c, l) = food(limit = r(10_000))
        val state = stateOf(facts(c, l))
        // Income is 60,000 and only 10,000 is allocated: the other 50,000 stays in the balance.
        assertEquals(r(10_000), spendIn(state, 0))
        assertEquals(listOf("food"), state.spending.periods[0].byCategory.keys.toList())
    }

    @Test fun `AF-C12 no budget at all uses history only`() {
        val (c, _) = food(limit = null)
        val history = past.map { HistoryEntry("food", it.startsOn.plusDays(3), r(9_000)) }
        val state = stateOf(facts(c, null, history))
        assertEquals(r(9_000), spendIn(state, 0)) // average, nothing spent yet
        assertEquals(r(9_000), spendIn(state, 1))
        assertTrue(state.spending.planFallbackPeriods.isEmpty())
    }

    @Test fun `AF-C12 a category without a limit spends its average less what is spent already`() {
        val c = CategoryFact("food", "Food", Bucket.WANTS, 4, spentCurrent = r(2_000))
        val history = past.map { HistoryEntry("food", it.startsOn.plusDays(3), r(9_000)) }
        assertEquals(r(7_000), spendIn(stateOf(facts(c, null, history)), 0))
    }

    @Test fun `N8 a one-off spike over 3 times the median is left out of the average`() {
        val (c, l) = food(limit = null)
        val history = listOf(
            HistoryEntry("food", LocalDate.of(2026, 11, 2), r(1_000)),
            HistoryEntry("food", LocalDate.of(2026, 11, 9), r(1_000)),
            HistoryEntry("food", LocalDate.of(2026, 10, 9), r(1_000)),
            HistoryEntry("food", LocalDate.of(2026, 9, 9), r(1_000)),
            HistoryEntry("food", LocalDate.of(2026, 10, 20), r(50_000)),
        )
        // Four ordinary entries of 1,000 over three periods: ceil(4,000 / 3).
        assertEquals((r(4_000) + 2) / 3, spendIn(stateOf(facts(c.copy(bucket = Bucket.WANTS), l, history)), 1))
    }

    @Test fun `N8 low capture rate adds an unlogged residual and an assumption`() {
        val (c, l) = food(limit = r(10_000))
        val capture = listOf(CaptureSample(days = 30, logged = r(7_000), unlogged = r(3_000)))
        val state = stateOf(facts(c, l, capture = capture))
        assertEquals(r(100), state.spending.residualPerDay)
        assertTrue(state.assumptions.any { it.code == AssumptionCode.CAPTURE_RESIDUAL })
        // At or above the floor there is no residual.
        val ok = stateOf(facts(c, l, capture = listOf(CaptureSample(30, r(9_500), r(500)))))
        assertEquals(0, ok.spending.residualPerDay)
    }

    @Test fun `N8 spending is spread evenly per day and the remainder lands on the first days`() {
        val (c, l) = food(limit = r(10_000))
        val days = stateOf(facts(c, l)).spending.dailyOutflows(DEC3, 40)
        assertEquals(r(10_000), days.take(29).sum()) // 3 Dec to 31 Dec
        // January's own 10,000 (the plan carried forward) over 31 days: 1,000,000 = 31 x 32,258 + 2, so the first two days get one more.
        assertEquals(listOf(32_259L, 32_259L, 32_258L), days.slice(29..31))
    }

    // ----- N9 income -----

    @Test fun `AF-E26 salary not yet received this period is an event on the salary day with this period's income`() {
        val today = LocalDate.of(2026, 12, 1)
        val (c, l) = food()
        val f = facts(c, l, today = today).copy(income = IncomeFacts(r(60_000), 1, 0))
        val events = stateOf(f).income
        assertEquals(today, events.first().date)
        assertEquals(r(60_000), events.first().amount)
    }

    @Test fun `AF-E27 salary already received means no event this period`() {
        val (c, l) = food()
        val state = stateOf(facts(c, l))
        assertTrue(state.income.none { it.date < LocalDate.of(2027, 1, 1) })
        assertEquals(LocalDate.of(2027, 1, 1), state.income.first().date)
    }

    @Test fun `AF-E27 a salary entry of 80 percent or more of the expected amount counts as received`() {
        val (c, l) = food()
        val today = LocalDate.of(2026, 12, 1)
        val received = facts(c, l, today = today).copy(income = IncomeFacts(r(60_000), 1, r(48_000)))
        val partial = facts(c, l, today = today).copy(income = IncomeFacts(r(60_000), 1, r(47_000)))
        assertTrue(stateOf(received).income.none { it.date == today })
        assertTrue(stateOf(partial).income.any { it.date == today })
    }

    @Test fun `AF-E26 a salary day that passed with nothing logged is not counted and is an assumption`() {
        val (c, l) = food()
        val f = facts(c, l).copy(income = IncomeFacts(r(60_000), 1, 0))
        val state = stateOf(f)
        assertTrue(state.income.none { it.date < LocalDate.of(2027, 1, 1) })
        assertTrue(state.assumptions.any { it.code == AssumptionCode.SALARY_NOT_RECEIVED })
    }

    @Test fun `AF-E28 salary on the 30th or 31st is clamped to the month's end`() {
        val period = span("p", "2026-12-31", "2027-01-30")
        val f = facts(food().first, null).copy(
            today = LocalDate.of(2027, 1, 15),
            periods = listOf(BudgetPeriodFact(period, r(60_000), emptyList())),
            income = IncomeFacts(r(60_000), 31, r(60_000)),
        )
        val dates = stateOf(f).income.map { it.date }.take(3)
        assertEquals(listOf(LocalDate.of(2027, 1, 31), LocalDate.of(2027, 2, 28), LocalDate.of(2027, 3, 31)), dates)
    }

    @Test fun `AF-E30 no confirmed income at all gives no income events and an assumption`() {
        val f = facts(food().first, null).copy(income = IncomeFacts(null, 1, 0), periods = listOf(BudgetPeriodFact(dec, null, emptyList())))
        val state = stateOf(f)
        assertTrue(state.income.isEmpty())
        assertTrue(state.assumptions.any { it.code == AssumptionCode.NO_INCOME })
    }

    // ----- N7 commitments -----

    @Test fun `AF-E32 an EMI stops after its last month`() {
        val state = stateOf(laptopFacts(lastEmi = YearMonth.of(2027, 3)))
        val dates = state.commitments.filterIsInstance<Commitment.Dated>().filter { it.categoryId == "bike" }.map { it.date }
        assertEquals(listOf(LocalDate.of(2026, 12, 5), LocalDate.of(2027, 1, 5), LocalDate.of(2027, 2, 5), LocalDate.of(2027, 3, 5)), dates)
    }

    @Test fun `AF-E38 a stretched period holds two EMI dates and both are events`() {
        val stretched = span("p-dec", "2026-12-01", "2027-01-10")
        val base = laptopFacts()
        val f = base.copy(periods = listOf(base.periods.first().copy(span = stretched)))
        val dates = stateOf(f).commitments.filterIsInstance<Commitment.Dated>().filter { it.categoryId == "bike" }.map { it.date }
        assertTrue(LocalDate.of(2026, 12, 5) in dates && LocalDate.of(2027, 1, 5) in dates)
        assertEquals(dates.distinct().size, dates.size)
    }

    @Test fun `AF-E39 a one-time debt due tomorrow is a dated event tomorrow`() {
        val loan = DebtPosition(DebtDetail("friend", DebtType.ONE_TIME, DEC3.minusDays(10), totalOwed = Money(r(20_000)), dueOn = DEC3.plusDays(1)), Money.ZERO)
        val base = laptopFacts()
        val f = base.copy(categories = base.categories + CategoryFact("friend", "Friend", Bucket.DEBT, 1, debt = loan))
        val state = stateOf(f)
        val due = state.commitments.filterIsInstance<Commitment.Dated>().single { it.categoryId == "friend" }
        assertEquals(DEC3.plusDays(1), due.date)
        assertEquals(CommitmentSource.ONE_TIME_DEBT, due.source)
        val p = projectionOf(state)
        assertEquals(p.balance[0] - r(20_000) - p.spending[1] + 0, p.balance[1] + 0)
    }

    @Test fun `AF-E33 a debt with no due date is not deducted and is noted`() {
        val loan = DebtPosition(DebtDetail("friend", DebtType.BORROWED, DEC3.minusDays(10), totalOwed = Money(r(20_000))), Money.ZERO)
        val base = laptopFacts()
        val state = stateOf(base.copy(categories = base.categories + CategoryFact("friend", "Friend", Bucket.DEBT, 1, debt = loan)))
        assertTrue(state.commitments.none { it.categoryId == "friend" })
        assertTrue(state.assumptions.any { it.code == AssumptionCode.DEBT_NO_DATE })
    }

    @Test fun `N7 an EMI with no due day is undated and front-loaded to its period start`() {
        val state = stateOf(laptopFacts(bikeDueDay = null))
        val first = state.commitments.filterIsInstance<Commitment.Undated>().first { it.categoryId == "bike" }
        assertEquals(LocalDate.of(2026, 12, 1), first.periodStart)
        val day0 = projectionOf(state).events.filter { it.kind == EventKind.COMMITMENT && it.ref == first.ref }
        assertEquals(DEC3, day0.single().date) // the current period's undated commitment leaves today
    }

    @Test fun `N7 an EMI already paid this period is not counted again`() {
        val base = laptopFacts()
        val f = base.copy(categories = base.categories.map { if (it.id == "bike") it.copy(spentCurrent = r(4_200)) else it })
        val dates = stateOf(f).commitments.filterIsInstance<Commitment.Dated>().filter { it.categoryId == "bike" }.map { it.date }
        assertEquals(LocalDate.of(2027, 1, 5), dates.first())
    }

    @Test fun `N7 a fixed budget line of a category without a debt is undated and front-loaded`() {
        val state = stateOf(laptopFacts())
        val rent = state.commitments.filter { it.categoryId == "rent" }
        assertTrue(rent.all { it is Commitment.Undated })
        assertEquals(LocalDate.of(2027, 1, 1), (rent.first() as Commitment.Undated).periodStart) // December's is already paid
        assertTrue(state.assumptions.any { it.code == AssumptionCode.UNDATED_COMMITMENT })
        assertEquals(Grade.B, state.grade) // the §12 grade: rent has no fixed date
    }

    @Test fun `N7 dedup a confirmed item that matches a debt schedule within 2 percent is dropped`() {
        val base = laptopFacts()
        val dup = ConfirmedItem("Bike loan", "bike", r(4_200) + r(50), 5)
        val other = ConfirmedItem("Gym", "gym", r(1_500), 5)
        val state = stateOf(base.copy(confirmed = listOf(dup, other)))
        assertTrue(state.commitments.none { it.ref.startsWith("confirmed:Bike loan") })
        assertTrue(state.commitments.any { it.ref.startsWith("confirmed:Gym") })
    }

    @Test fun `N7 dedup a pending To-review entry that matches a due commitment counts it as paid`() {
        val base = laptopFacts()
        val f = base.copy(pending = listOf(PendingExpense("bike", r(4_200), DEC3)))
        val dates = stateOf(f).commitments.filterIsInstance<Commitment.Dated>().filter { it.categoryId == "bike" }.map { it.date }
        assertTrue(LocalDate.of(2026, 12, 5) !in dates)
        // and the pending amount is already out of the opening position
        assertEquals(stateOf(base).opening - r(4_200), stateOf(f).opening)
    }

    @Test fun `N7 a card with an outstanding balance is due on its payment day, or today's period without one`() {
        val base = laptopFacts()
        val dated = base.copy(accounts = base.accounts + AccountFact("card", "Card", AccountKind.CARD, -r(8_000), null, dueDay = 20))
        val due = stateOf(dated).commitments.filterIsInstance<Commitment.Dated>().single { it.source == CommitmentSource.CARD_DUE }
        assertEquals(LocalDate.of(2026, 12, 20), due.date)
        val undated = base.copy(accounts = base.accounts + AccountFact("card", "Card", AccountKind.CARD, -r(8_000), null))
        val state = stateOf(undated)
        assertTrue(state.commitments.any { it.source == CommitmentSource.CARD_DUE && it is Commitment.Undated })
        assertTrue(state.assumptions.any { it.code == AssumptionCode.CARD_NO_DUE_DAY })
    }

    // ----- N10 opening, N11 cushion -----

    @Test fun `AF-E21 an overdrawn account counts negative`() {
        val base = laptopFacts()
        val f = base.copy(accounts = base.accounts + AccountFact("wallet", "Wallet", AccountKind.WALLET, -r(1_000), DEC3))
        assertEquals(stateOf(base).opening - r(1_000), stateOf(f).opening)
    }

    @Test fun `N10 liability and asset accounts are not in the opening position`() {
        val base = laptopFacts()
        val f = base.copy(
            accounts =
            base.accounts + AccountFact("card", "Card", AccountKind.CARD, -r(5_000), null) + AccountFact("mf", "Fund", AccountKind.ASSET, r(90_000), null),
        )
        assertEquals(stateOf(base).opening, stateOf(f).opening)
    }

    @Test fun `N10 goal money is reserved except the emergency fund and a goal linked to the purchase`() {
        val base = laptopFacts()
        val f = base.copy(
            reservations = listOf(
                Reservation("trip", "Trip", r(5_000)),
                Reservation("ef", "Emergency fund", r(30_000), isEmergencyFund = true),
                Reservation("mac", "MacBook fund", r(10_000), linkedToPurchase = true),
            ),
        )
        assertEquals(stateOf(base).opening - r(5_000), stateOf(f).opening)
    }

    @Test fun `AF-E34 a goal linked to the purchase leaves its money usable`() {
        val base = laptopFacts()
        val linked = base.copy(reservations = listOf(Reservation("mac", "MacBook fund", r(10_000), linkedToPurchase = true)))
        assertEquals(stateOf(base).opening, stateOf(linked).opening)
    }

    @Test fun `AF-E35 an emergency fund goal is the cushion when no cushion is saved`() {
        val f = laptopFacts().copy(savedCushion = null, emergencyFundSaved = r(30_000))
        val state = stateOf(f)
        assertEquals(Cushion(r(30_000), CushionSource.EMERGENCY_FUND), state.cushion)
    }

    @Test fun `N11 the saved cushion wins over the emergency fund`() {
        val f = laptopFacts().copy(emergencyFundSaved = r(30_000))
        assertEquals(Cushion(r(15_000), CushionSource.SAVED), stateOf(f).cushion)
    }

    @Test fun `N11 the default cushion is one month of committed plus essential spending and lowers the grade`() {
        val f = laptopFacts().copy(savedCushion = null)
        val state = stateOf(f)
        // January: rent 15,000 + bike EMI 4,200 + essential (living, NEEDS flexibility 2) 22,000.
        assertEquals(Cushion(r(41_200), CushionSource.DEFAULT), state.cushion)
        assertTrue(state.assumptions.any { it.code == AssumptionCode.DEFAULT_CUSHION })
        assertTrue(state.grade > Grade.B)
    }

    @Test fun `N11 an emergency request is evaluated with no cushion and keeps the cushion it would use`() {
        val state = stateOf(laptopFacts(), AffordRequest(amount = r(30_000), type = RequestType.EMERGENCY))
        assertEquals(Cushion(0, CushionSource.EMERGENCY_ZERO), state.cushion)
        assertEquals(Cushion(r(15_000), CushionSource.SAVED), state.cushionKept)
        val kept = HeadroomSolver(CashProjector(AffordRules()).project(state, cushion = state.cushionKept.amount)).m()[0]
        val none = HeadroomSolver(projectionOf(state)).m()[0]
        assertEquals(kept + r(15_000), none)
    }

    @Test fun `AF-E22 already below the cushion today means nothing is safe and the headroom recovers later`() {
        val state = stateOf(laptopFacts(balance = r(10_000)))
        val solver = HeadroomSolver(projectionOf(state))
        assertTrue(solver.m()[0] < 0)
        assertEquals(0, solver.safeToday(r(5_000)))
        val recovers = solver.earliestFullDay(r(5_000), cycleDays = 31)
        assertNotNull(recovers)
        assertTrue(recovers > 0)
    }

    @Test fun `AF-E24 no budget and no history grades D and AF-E20 thin history caps the grade at C`() {
        val empty = facts(CategoryFact("x", "X", Bucket.WANTS, 4), null).copy(
            periods = listOf(BudgetPeriodFact(dec, null, emptyList())),
            income = IncomeFacts(null, 1, 0),
            savedCushion = null,
        )
        assertEquals(Grade.D, stateOf(empty).grade)
        val thin = laptopFacts().copy(dataDepthDays = 4)
        assertEquals(Grade.C, stateOf(thin).grade)
    }

    @Test fun `N6 balance freshness is stale after 7 days`() {
        val old = laptopFacts().let { it.copy(accounts = it.accounts.map { a -> a.copy(latestAnchorOn = DEC3.minusDays(9)) }) }
        val state = stateOf(old)
        assertTrue(state.freshness.first { it.fact == FactKind.BALANCE }.stale)
        assertTrue(state.assumptions.any { it.code == AssumptionCode.STALE_BALANCE })
        assertEquals(2, stateOf(laptopFacts()).freshness.first { it.fact == FactKind.BALANCE }.ageDays)
        assertNull(null)
    }

    @Test fun `AF-E36 a hand-edited limit changes the data version`() {
        val base = laptopFacts()
        val edited = base.copy(
            periods = listOf(
                base.periods.first().copy(
                    lines = base.periods.first().lines.map {
                        if (it.categoryId ==
                            "living"
                        ) {
                            it.copy(limit = r(15_000))
                        } else {
                            it
                        }
                    },
                ),
            ),
        )
        assertTrue(stateOf(base).dataVersion != stateOf(edited).dataVersion)
        assertEquals(stateOf(base).dataVersion, stateOf(laptopFacts()).dataVersion)
    }
}
