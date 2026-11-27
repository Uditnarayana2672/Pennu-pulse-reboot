package app.pennypulse.domain.behaviour

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate

/** Small builders for the engine's golden fixtures (LLD 23 §14). Amounts are whole rupees. */
internal object BehaviourFixtures {
    val rules = BehaviourRules()

    fun d(s: String): LocalDate = LocalDate.parse(s)

    /** Calendar-month periods Aug..Nov 2026 unless a test needs salary-day periods (DS-06). */
    val periods = listOf(
        PeriodSpan("aug", d("2026-08-01"), d("2026-08-31")),
        PeriodSpan("sep", d("2026-09-01"), d("2026-09-30")),
        PeriodSpan("oct", d("2026-10-01"), d("2026-10-31")),
        PeriodSpan("nov", d("2026-11-01"), d("2026-11-30")),
    )

    private var seq = 0

    fun e(date: String, rupees: Long, category: String?, note: String? = null, review: Boolean = false, id: String? = null) =
        SpendEntry(id ?: "e${++seq}", d(date), Money.rupees(rupees), category, category?.replaceFirstChar(Char::uppercase), note, d(date), review)

    fun cat(id: String, limit: Long? = null, template: String? = null, flexibility: Int? = 3, name: String = id.replaceFirstChar(Char::uppercase)) =
        CategoryFacts(id, name, template ?: id, flexibility, limit?.let(Money::rupees))

    fun slice(entries: List<SpendEntry>, vararg categories: CategoryFacts, periods: List<PeriodSpan> = this.periods) =
        LedgerSlice(periods, entries, categories.associateBy { it.id })

    fun analyse(slice: LedgerSlice, frame: QuestionFrame, today: String) = checkNotNull(BehaviourEngine().analyse(slice, frame, d(today), rules))

    fun Analysis.en(): List<String> = facts(Language.EN, FindingSlots.Plain, 2026)

    fun Analysis.all(type: FindingType) = findings.filter { it.type == type }

    fun Analysis.one(type: FindingType) = all(type).single()

    /** One entry every day from [from] to [to] (inclusive). */
    fun daily(from: String, to: String, rupees: Long, category: String): List<SpendEntry> =
        Coverage.days(d(from), d(to)).map { e(it.toString(), rupees, category) }
}
