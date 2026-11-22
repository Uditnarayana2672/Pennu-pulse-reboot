package app.pennypulse.core.ailocal

import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.SegmentFields
import java.time.Clock
import java.time.LocalDate

/** One self-test sentence: what it must come back as. Amounts in paise. */
data class SelfTestCase(val text: String, val language: Language, val amountMinor: Long)

/** What the self-test found (LLD 15 §1, I4): right amounts and intents out of [total], and the real time per sentence. */
data class SelfTestReport(val total: Int, val amountsRight: Int, val intentsRight: Int, val medianMs: Long, val slowestMs: Long) {
    /** The bar: every amount right (money is never guessed), at most one intent wrong, and a median well inside the 2 s limit. */
    val passed: Boolean get() = amountsRight == total && intentsRight >= total - 1 && medianMs <= MAX_MEDIAN_MS

    companion object {
        const val MAX_MEDIAN_MS = 1_000L
    }
}

/**
 * The 20-sentence self-test and speed check (LLD 15 §1 and §3, I4), run on a model right after it loads and before it is used. The
 * sentences ship with the app until the model manifest carries its own (step 11). Times come from the injected clock.
 */
class SelfTest(private val clock: Clock, private val cases: List<SelfTestCase> = CASES) {
    suspend fun run(
        model: LoadedModel,
        thresholds: LocalThresholds = LocalThresholds(),
    ): SelfTestReport {
        val understander = LocalUnderstander(model, thresholds)
        val today = LocalDate.now(clock)
        val times = mutableListOf<Long>()
        var amounts = 0
        var intents = 0
        for (case in cases) {
            val input = Preparer.prepare(PrepareRequest(case.text, case.language, today))
            val start = clock.millis()
            val u = understander.understand(input)
            times += clock.millis() - start
            val first = u.segments.firstOrNull()
            if (first?.intent == Intent.LOG) intents++
            val picked = ((first?.fields as? SegmentFields.Log)?.amount as? AmountChoice.Candidate)?.id
            if (input.amounts.firstOrNull { it.id == picked }?.value?.minor == case.amountMinor) amounts++
        }
        val sorted = times.sorted()
        return SelfTestReport(cases.size, amounts, intents, sorted.getOrElse(sorted.size / 2) { 0L }, sorted.lastOrNull() ?: 0L)
    }

    companion object {
        private const val PAISE = 100L

        /** Twenty everyday logs in English, Hinglish and Hindi (invented). */
        val CASES: List<SelfTestCase> =
            listOf(
                "lunch 250" to 250,
                "auto 80" to 80,
                "coffee 120" to 120,
                "petrol 500" to 500,
                "groceries 1,250" to 1_250,
                "movie tickets 600" to 600,
                "rent 15000" to 15_000,
                "dinner 340" to 340,
            ).map { (t, a) -> SelfTestCase(t, Language.EN, a * PAISE) } +
                listOf(
                    "chai 20 diye" to 20,
                    "khana 300" to 300,
                    "auto wale ko 90" to 90,
                    "doodh 56" to 56,
                    "sabzi 140" to 140,
                    "recharge 239" to 239,
                    "kapde 1200" to 1_200,
                    "gym fees 1000" to 1_000,
                ).map { (t, a) -> SelfTestCase(t, Language.HINGLISH, a * PAISE) } +
                listOf("चाय 20" to 20, "खाना 300" to 300, "ऑटो 90" to 90, "दूध 56" to 56).map { (t, a) -> SelfTestCase(t, Language.HI, a * PAISE) }
    }
}
