package app.pennypulse.core.actions.affordability

import app.pennypulse.domain.affordability.AffordRequest
import app.pennypulse.domain.affordability.Method
import app.pennypulse.domain.affordability.PastOutcome
import app.pennypulse.domain.affordability.Status
import app.pennypulse.domain.memory.AdviceEntry
import app.pennypulse.domain.memory.AdviceSource
import app.pennypulse.domain.memory.MemoryStore
import app.pennypulse.domain.memory.MemoryValue
import app.pennypulse.domain.port.LedgerReader
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the insight pack asks for: how the last similar question turned out (N29, N35). Null when there is nothing to say. */
fun interface AffordPast {
    suspend fun latest(request: AffordRequest): PastOutcome?

    companion object {
        val NONE = AffordPast { null }
    }
}

/**
 * The advice log of affordability (LLD 24 N35, LLD 22 §11.4): each answer is logged with its verdict and the date the plan says the money is
 * safe to pay; when an expense of about the same size turns up in the next 45 days (the same category when one was known, within 5%), the
 * entry gets its outcome: bought as advised, bought earlier than advised, or not bought. Code decides, never a model. The next answer can
 * then say "last time you waited, you bought it 6 days later as planned". It lives in the existing `penny_advice` table (no schema change);
 * the entry is masked like every advice line, so its amount only leaves the phone as a reference. [record] sees fixed event names only.
 */
class AffordAdviceLog(private val store: MemoryStore, private val ledger: LedgerReader, private val clock: Clock, private val record: (String) -> Unit = {}) :
    AffordPast {
    /** Logs the verdict of one answer once per question (a what-if follow-up keeps the first). */
    suspend fun logged(
        requestId: String,
        answer: AffordAnswer,
    ) {
        val id = ID + requestId
        if (store.advice().any { it.id == id }) return
        val d = answer.decision
        val planned = planned(answer)
        store.addAdvice(
            AdviceEntry(
                id = id,
                textMasked = "Checked {A}: {S}",
                values = mapOf(
                    "A" to MemoryValue(minor = answer.request.amount),
                    "S" to MemoryValue(text = d.status.name),
                    "M" to MemoryValue(text = (d.chosen?.method ?: Method.NOT_RECOMMENDED).name),
                    "D" to MemoryValue(text = planned.toString()),
                ),
                playbookId = PLAYBOOK,
                source = AdviceSource.CHIP,
                advisedOn = LocalDate.now(clock),
                periodId = null,
                categoryId = answer.request.categoryId,
            ),
        )
    }

    private fun planned(answer: AffordAnswer): LocalDate {
        val today = answer.state.today
        val chosen = answer.decision.chosen
        return when (chosen?.method) {
            Method.WAIT_FULL -> chosen.payments.firstOrNull()?.date ?: today
            null -> answer.decision.earliestFullDate ?: today
            else -> today
        }
    }

    /** Gives an outcome to every logged check whose purchase turned up, or whose 45 days are over. */
    suspend fun link() {
        val today = LocalDate.now(clock)
        for (entry in store.advice().filter { it.playbookId == PLAYBOOK && it.outcome == null && it.id.startsWith(ID) }) {
            val amount = entry.values["A"]?.minor ?: continue
            val until = minOf(today, entry.advisedOn.plusDays(WINDOW_DAYS))
            val bought = ledger.entries(entry.advisedOn, until)
                .map { it.txn }
                .filter { it.direction == "out" && !it.isExcluded && it.transferRole == null }
                .filter { entry.categoryId == null || it.categoryId == entry.categoryId }
                .filter { Math.abs(it.amount.minor - amount) * PERCENT_BASE <= amount * TOLERANCE_PERCENT }
                .minByOrNull { it.occurredOn }
            if (bought != null) {
                val planned = entry.values["D"]?.text?.let(LocalDate::parse) ?: entry.advisedOn
                val days = java.time.temporal.ChronoUnit.DAYS.between(entry.advisedOn, bought.occurredOn)
                val how = if (bought.occurredOn < planned) EARLIER else AS_ADVISED
                store.setOutcome(entry.id, "Bought on ${SHORT.format(bought.occurredOn)}, $days days after the check, $how")
                record(if (how == EARLIER) "afford.outcome.earlier" else "afford.outcome.as_advised")
            } else if (today > entry.advisedOn.plusDays(WINDOW_DAYS)) {
                store.setOutcome(entry.id, NOT_BOUGHT)
                record("afford.outcome.never")
            }
        }
    }

    override suspend fun latest(request: AffordRequest): PastOutcome? {
        link()
        return store.advice()
            .filter { it.playbookId == PLAYBOOK && it.outcome != null && it.id.startsWith(ID) }
            .filter { request.categoryId == null || it.categoryId == null || it.categoryId == request.categoryId }
            .firstNotNullOfOrNull { decode(it) }
    }

    private fun decode(entry: AdviceEntry): PastOutcome? {
        val outcome = entry.outcome ?: return null
        val waited = entry.values["M"]?.text == Method.WAIT_FULL.name || entry.values["S"]?.text == Status.AFFORDABLE_LATER.name
        return when {
            outcome == NOT_BOUGHT -> PastOutcome.WaitedAndSkipped.takeIf { waited }
            outcome.endsWith(AS_ADVISED) && waited -> DAYS.find(outcome)?.groupValues?.get(1)?.toIntOrNull()?.let(PastOutcome::WaitedThenBought)
            outcome.startsWith("Bought") -> PastOutcome.BoughtAtOnce
            else -> null
        }
    }

    companion object {
        const val PLAYBOOK = "afford_purchase"
        const val WINDOW_DAYS = 45L
        private const val ID = "afford:"
        private const val TOLERANCE_PERCENT = 5L
        private const val PERCENT_BASE = 100L
        private const val AS_ADVISED = "as advised"
        private const val EARLIER = "earlier than advised"
        private const val NOT_BOUGHT = "Not bought within 45 days"
        private val DAYS = Regex("""(\d+) days after""")
        private val SHORT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    }
}
