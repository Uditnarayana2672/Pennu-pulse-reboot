package app.pennypulse.domain.affordability

import app.pennypulse.domain.debt.DebtDetail
import app.pennypulse.domain.debt.DebtPosition
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Rupees to minor units. */
internal fun r(rupees: Long): Long = rupees * 100L

internal fun clockOn(date: LocalDate): Clock = Clock.fixed(date.atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant(), ZoneId.of("Asia/Kolkata"))

internal val DEC3: LocalDate = LocalDate.of(2026, 12, 3)

internal fun span(
    id: String,
    start: String,
    end: String,
) = PeriodSpan(id, LocalDate.parse(start), LocalDate.parse(end))

internal fun bikeLoan(
    dueDay: Int? = 5,
    last: YearMonth = YearMonth.of(2028, 3),
    emi: Long = r(4_200),
) = DebtPosition(DebtDetail("bike", DebtType.EMI, LocalDate.of(2026, 1, 1), Money(emi), last, dueDay), Money.ZERO)

/**
 * LLD 24 §12: today 3 Dec, periods 1st to month end, spendable ₹38,000, cushion ₹15,000, salary ₹85,000 on the 1st (already received),
 * bike EMI ₹4,200 on the 5th, rent ₹15,000 (flexibility 1, no date, December's already paid), essentials ₹22,000 a period with ₹14,000
 * still to come in December.
 */
internal fun laptopFacts(
    balance: Long = r(38_000),
    bikeDueDay: Int? = 5,
    lastEmi: YearMonth = YearMonth.of(2028, 3),
): AffordFacts {
    val dec = span("p-dec", "2026-12-01", "2026-12-31")
    val past = listOf(span("p-nov", "2026-11-01", "2026-11-30"), span("p-oct", "2026-10-01", "2026-10-31"), span("p-sep", "2026-09-01", "2026-09-30"))
    val history = past.flatMap { p -> (0 until 4).map { HistoryEntry("living", p.startsOn.plusDays(it * 6L), r(5_500)) } }
    return AffordFacts(
        today = DEC3,
        accounts = listOf(AccountFact("bank", "Bank", AccountKind.BANK, balance, DEC3.minusDays(2))),
        pending = emptyList(),
        categories = listOf(
            CategoryFact("rent", "Rent", Bucket.NEEDS, 1, spentCurrent = r(15_000)),
            CategoryFact("living", "Living", Bucket.NEEDS, 2),
            CategoryFact("bike", "Bike loan", Bucket.DEBT, 1, debt = bikeLoan(bikeDueDay, lastEmi)),
        ),
        periods = listOf(
            BudgetPeriodFact(dec, r(85_000), listOf(LimitLine("rent", r(15_000)), LimitLine("living", r(14_000)), LimitLine("bike", r(4_200)))),
        ),
        pastPeriods = past,
        history = history,
        income = IncomeFacts(r(85_000), 1, r(85_000), DEC3.minusDays(2)),
        savedCushion = r(15_000),
        dataDepthDays = 120,
    )
}

internal fun stateOf(
    facts: AffordFacts,
    request: AffordRequest? = null,
    rules: AffordRules = AffordRules(),
): FinancialState = StateBuilder(clockOn(facts.today), rules).build(facts, request)

internal fun projectionOf(
    state: FinancialState,
    rules: AffordRules = AffordRules(),
): Projection = CashProjector(rules).project(state)

/** The §12 user plus two flexible wants: dining out (flexibility 5, ₹6,000 a period) and shopping (flexibility 4, ₹4,000). The wants take ₹10,000 of the headroom, so the balance is ₹20,000 higher and the safe amount today is ₹14,800. */
internal fun factsWithWants(balance: Long = r(58_000)): AffordFacts {
    val base = laptopFacts(balance = balance)
    val first = base.periods.first()
    return base.copy(
        categories = base.categories + listOf(
            CategoryFact("dining", "Dining out", Bucket.WANTS, 5),
            CategoryFact("shopping", "Shopping", Bucket.WANTS, 4),
        ),
        periods = listOf(first.copy(lines = first.lines + listOf(LimitLine("dining", r(6_000)), LimitLine("shopping", r(4_000))))) + base.periods.drop(1),
    )
}
