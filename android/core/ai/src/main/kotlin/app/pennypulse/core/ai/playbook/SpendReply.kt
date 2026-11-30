package app.pennypulse.core.ai.playbook

import app.pennypulse.core.ai.harness.Chip
import app.pennypulse.core.ai.harness.ChipAction
import app.pennypulse.core.ai.harness.SpendChoiceTexts
import app.pennypulse.core.ai.prepare.SeenSpend
import app.pennypulse.core.ai.tools.BehaviourAnswer
import app.pennypulse.core.ai.workflow.ForecastCards
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.Finding
import app.pennypulse.domain.behaviour.FindingTemplates
import app.pennypulse.domain.behaviour.FindingType
import app.pennypulse.domain.behaviour.FindingValue
import app.pennypulse.domain.behaviour.LinkRequest
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.behaviour.SpendNature
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.formats.VisualCodec
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** What a follow-up needs from the last spending answer (LLD 23 §8.6). In memory only, for [TURNS] messages. */
data class SpendSession(
    val frame: QuestionFrame,
    val said: Set<String>,
    val seen: List<SeenSpend>,
    val turns: Int = 0,
    /** The budget period the answer was about, for "keep it this month". */
    val periodId: String? = null,
    /** The habits and one-offs told, the latest answer's first. */
    val shown: List<ShownPattern> = emptyList(),
    /** The one habit Penny should ask about after this answer (§7.2): only after "what can I do?". */
    val question: ShownPattern? = null,
) {
    companion object {
        const val TURNS = 5
    }
}

/**
 * The parts of a `diagnose_spending` reply that are made on the phone (LLD 23 §8.5): the chart and cards, the evidence and
 * follow-up chips, and what the next follow-up may refer to. None of it comes from the model.
 */
object SpendReply {
    const val PLAYBOOK = "diagnose_spending"
    private const val MAX_EVIDENCE = 3
    private const val MAX_FOLLOW_UPS = 3
    private const val SEEN_ENTRIES = 8

    /** Lookups answered by code alone (§8.2 lane L1); anything else gets one model turn to merge and polish. */
    private val LOOKUPS = setOf(SpendAsk.TOTAL, SpendAsk.RANK, SpendAsk.PEAK_DAY, SpendAsk.BIGGEST_ENTRY, SpendAsk.OVERRUN, SpendAsk.WHEN)

    fun isLookup(frame: QuestionFrame): Boolean = LOOKUPS.containsAll(frame.asks)

    private val FORECAST_TYPES = setOf(FindingType.FORECAST, FindingType.FORECAST_THIN, FindingType.WHAT_IF)

    /** Findings about one day, whose entries a chip can show ("21 Nov · ₹3,000"). */
    private val ONE_DAY = setOf(
        FindingType.OCCASION,
        FindingType.PEAK_DAY,
        FindingType.BIGGEST_ENTRY,
        FindingType.SAME_DAY,
        FindingType.SEQUENCE,
        FindingType.NOTE_LINK,
    )

    /** The arguments the opening step shows in the ledger: what was asked, with nothing that names an entry. */
    fun wireArgs(frame: QuestionFrame): JsonObject = buildJsonObject {
        put("asks", JsonArray(frame.asks.filter { it != SpendAsk.CUT }.map { JsonPrimitive(it.name.lowercase()) }))
        if (frame.categoryIds.isNotEmpty()) put("category", JsonArray(frame.categoryIds.map(::JsonPrimitive)))
        if (frame.exclusions.categoryIds.isNotEmpty()) put("exclude_category", JsonArray(frame.exclusions.categoryIds.map(::JsonPrimitive)))
        if (SpendNature.COMMITTED in frame.exclusions.natures) put("exclude_fixed", true)
        if (frame.rank > 1) put("rank", frame.rank.coerceAtMost(MAX_RANK))
    }

    private const val MAX_RANK = 10

    /** The month-end chart and cards when the answer speaks of where the period is heading (§6.4, §6.5). */
    fun visuals(answer: BehaviourAnswer, language: Language, currentYear: Int): List<String> {
        val analysis = answer.analysis
        val heading = analysis.findings.any { it.type in FORECAST_TYPES && it.key in answer.said }
        if (!heading) return emptyList()
        return ForecastCards.all(analysis, analysis.forecastRules, language, currentYear).map(VisualCodec::encode)
    }

    fun chips(answer: BehaviourAnswer, language: Language, currentYear: Int): List<Chip> = repayment(answer, language, currentYear) +
        evidence(answer, language, currentYear) + followUps(answer, language).map { Chip(it, ChipAction.Say(it)) }

    /** "Was it for this payment?" gets its yes and no only in the answer that asked (§4.4). */
    private fun repayment(answer: BehaviourAnswer, language: Language, currentYear: Int): List<Chip> {
        val finding = answer.analysis.findings.firstOrNull { it.type == FindingType.REPAYMENT_CANDIDATE && it.key in answer.said }
            ?: return emptyList()
        val (paymentId, incomeId) = finding.evidence.takeIf { it.size == 2 } ?: return emptyList()
        fun money(key: String) = (finding.metrics.getValue(key) as FindingValue.Amount).money
        fun date(key: String) = FindingTemplates.date((finding.metrics.getValue(key) as FindingValue.Day).date, language, currentYear)
        val words = SpendChoiceTexts.link(language)
        val title = words.row
            .replace("{back}", MoneyFormatter.format(money("back")))
            .replace("{came}", date("came"))
            .replace("{main}", MoneyFormatter.format(money("main")))
            .replace("{day}", date("day"))
        return listOf(
            Chip(words.yes, ChipAction.ConfirmLink(LinkRequest(incomeId, paymentId, money("back")), title)),
            Chip(words.no, ChipAction.RejectLink(incomeId, paymentId, words.refused)),
        )
    }

    /** Each one-day finding told becomes a chip that opens Records on exactly its entries (§8.5). Entry ids stay on the phone. */
    private fun evidence(answer: BehaviourAnswer, language: Language, currentYear: Int): List<Chip> =
        answer.analysis.findings.filter { it.type in ONE_DAY && it.key in answer.said && it.evidence.isNotEmpty() }
            .mapNotNull { finding ->
                val day = (finding.metrics["day"] as? FindingValue.Day)?.date ?: return@mapNotNull null
                val amount = (finding.metrics["amount"] as? FindingValue.Amount)?.money ?: return@mapNotNull null
                val label = "${FindingTemplates.date(day, language, currentYear)} · ${MoneyFormatter.format(amount)}"
                val period = answer.analysis.window.budget?.takeIf { day in it }?.id
                Chip(label, ChipAction.Evidence(period, finding.evidence))
            }
            .distinctBy { it.label }
            .take(MAX_EVIDENCE)

    private fun followUps(answer: BehaviourAnswer, language: Language): List<String> {
        val analysis = answer.analysis
        val words = FOLLOW_UP_WORDS.getValue(language)
        val frame = analysis.frame
        return buildList {
            if (!answer.more || analysis.more(answer.said).isNotEmpty()) add(words.tellMore)
            if (shownOccasions(answer).isNotEmpty() && frame.exclusions.entryIds.isEmpty()) add(words.withoutOneOff)
            if (analysis.forecast?.anyOver == true && SpendAsk.WHAT_IF !in frame.asks) add(words.whatCanIDo)
            if (frame.weekdays.isEmpty()) add(words.weekends)
        }.take(MAX_FOLLOW_UPS)
    }

    private fun shownOccasions(answer: BehaviourAnswer): List<Finding> =
        answer.analysis.findings.filter { it.type == FindingType.OCCASION && it.key in answer.said }

    /** The one-offs told, biggest first, then the biggest entries: what "that dinner" or "that one-off" can mean next. */
    fun session(answer: BehaviourAnswer, language: Language, currentYear: Int): SpendSession {
        val entries = answer.analysis.entries.sortedByDescending { it.amount }
        val occasions = shownOccasions(answer).map { finding ->
            val notes = entries.filter { it.id in finding.evidence }.mapNotNull { it.note }
            SeenSpend((notes + finding.categoryIds).joinToString(" "), finding.evidence.toSet())
        }
        val biggest = entries.take(SEEN_ENTRIES).map { SeenSpend(it.note.orEmpty(), setOf(it.id)) }
        val analysis = answer.analysis
        return SpendSession(
            analysis.frame,
            answer.said,
            occasions + biggest,
            periodId = analysis.window.budget?.id,
            shown = ShownPatterns.told(analysis, answer.said, answer.told, language, currentYear),
            question = analysis.cutQuestion?.let { ShownPatterns.routine(analysis, it.routine.signature, language) },
        )
    }

    data class FollowUpWords(val tellMore: String, val weekends: String, val withoutOneOff: String, val whatCanIDo: String, val nothingMore: String)

    /** Each label is also what [app.pennypulse.core.ai.prepare.FrameParser.followUp] reads when the chip sends it. */
    val FOLLOW_UP_WORDS: Map<Language, FollowUpWords> = mapOf(
        Language.EN to FollowUpWords(
            "Tell me more",
            "What about weekends?",
            "Without that one-off?",
            "What can I do?",
            "Nothing more stands out in what's logged.",
        ),
        Language.HINGLISH to FollowUpWords(
            "Aur batao",
            "Aur weekends?",
            "Woh ek baar wala hata ke?",
            "Main kya karu?",
            "Logged cheezon mein aur kuch khaas nahi dikhta.",
        ),
        Language.HI to FollowUpWords(
            "और बताओ",
            "और वीकेंड?",
            "उस एक बार वाले को हटाकर?",
            "मैं क्या करूँ?",
            "दर्ज खर्च में और कुछ ख़ास नहीं दिखता।",
        ),
    )
}
