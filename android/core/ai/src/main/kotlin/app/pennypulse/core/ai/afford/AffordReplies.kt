package app.pennypulse.core.ai.afford

import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.domain.affordability.AskAnswer
import app.pennypulse.domain.affordability.AskPlan
import app.pennypulse.domain.affordability.AskPlans
import app.pennypulse.domain.affordability.DialoguePlanner
import app.pennypulse.domain.affordability.FactId
import app.pennypulse.domain.affordability.FormField
import app.pennypulse.domain.affordability.InputKind
import app.pennypulse.domain.affordability.SpendingChange
import app.pennypulse.domain.affordability.Typed
import app.pennypulse.domain.ai.Language
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Turns what the user did into an [AskAnswer] (LLD 24 §7.5 "Parse"): a tapped option, a card or form sent by its button, or typed or
 * spoken words. A card or form arrives as one string:
 *
 *   choice:wait,emi            facts:ok            facts:balance=9100;salary_day=15        form:months=m6;monthly=7825;first=2027-01-05
 *   cuts:food=2300;shopping=1000   (whole rupees)
 *
 * Words go through the same preparer as any message, so "65k", "₹65,000", "5th Jan" and Hinglish number words read the same here.
 */
object AffordReplies {
    private const val PAISE = 100L
    private const val BPS = 100
    private val ALL_WORDS = setOf("both", "all", "all of them", "any", "any of them", "sab", "sabhi", "dono", "teeno", "सब", "दोनों", "सभी", "तीनों")
    private val SPLIT = Regex("""\s*(?:,|&|\band\b|\baur\b|\bor\b|\bya\b|और|या)\s*""", RegexOption.IGNORE_CASE)

    fun parse(
        plan: AskPlan,
        reply: String,
        today: LocalDate,
        language: Language,
    ): AskAnswer? {
        val text = reply.trim()
        return when {
            text.startsWith("choice:") -> AskAnswer.Choice(text.removePrefix("choice:").split(',').map(String::trim).filter(String::isNotEmpty))
            text == "skip:" -> AskAnswer.Skipped
            text.startsWith("facts:") -> facts(text.removePrefix("facts:"))
            text.startsWith("form:") -> form(plan, text.removePrefix("form:"), today)
            plan.rows.isNotEmpty() || plan.fields.isNotEmpty() -> null
            plan.candidates.isNotEmpty() -> choice(plan, text) ?: typed(plan, text, today, language)
            else -> typed(plan, text, today, language)
        }
    }

    /** "wait, emi", "both", "1 and 3", a label, or an id. */
    fun choice(
        plan: AskPlan,
        text: String,
    ): AskAnswer.Choice? {
        val options = plan.candidates.map { it.id } + plan.extras
        val lower = text.trim().lowercase()
        if (lower in ALL_WORDS && plan.multiAllowed) return AskAnswer.Choice(plan.candidates.map { it.id }.filter { it != DialoguePlanner.ANY })
        val picked = lower.split(SPLIT).filter { it.isNotBlank() }.mapNotNull { token ->
            options.firstOrNull { it == token } ?: token.toIntOrNull()?.let { plan.candidates.getOrNull(it - 1)?.id }
        }.distinct()
        if (picked.isEmpty()) return null
        return AskAnswer.Choice(if (plan.multiAllowed) picked else picked.take(1))
    }

    private fun facts(body: String): AskAnswer {
        if (body.trim() == "ok") return AskAnswer.Facts(emptyMap(), correct = true)
        val edited = pairs(body).mapNotNull { (k, v) -> factId(k)?.let { it to value(it, v) } }.mapNotNull { (f, t) -> t?.let { f to it } }.toMap()
        return AskAnswer.Facts(edited, correct = edited.isEmpty())
    }

    private fun factId(key: String) = FactId.entries.firstOrNull { it.name.equals(key, true) }

    private fun value(
        fact: FactId,
        v: String,
    ): Typed? =
        when (fact) {
            FactId.SALARY_DAY -> if (v.equals("last", true)) Typed.Day(LAST) else v.trim().toIntOrNull()?.let(Typed::Day)
            else -> rupees(v)?.let(Typed::Amount)
        }

    private fun form(
        plan: AskPlan,
        body: String,
        today: LocalDate,
    ): AskAnswer {
        val byKey = plan.fields.associateBy { it.key }
        val values = pairs(body).mapNotNull { (k, v) -> byKey[k]?.let { f -> typedField(f, v, today)?.let { k to it } } }.toMap()
        return AskAnswer.Form(values)
    }

    private fun typedField(
        field: FormField,
        v: String,
        today: LocalDate,
    ): Typed? {
        val raw = v.trim()
        if (raw.isEmpty()) return null
        val option = field.options.firstOrNull { it.id == raw }
        return when (field.input) {
            InputKind.AMOUNT -> rupees(raw)?.let(Typed::Amount)
            InputKind.PERCENT -> percent(raw)?.let(Typed::Percent)
            InputKind.NUMBER -> (option?.id ?: raw).removePrefix("m").toIntOrNull()?.let(Typed::Number)
            InputKind.DATE -> if (option?.id == AskPlans.NEXT_MONTH || raw == AskPlans.NEXT_MONTH) Typed.Date(nextMonth(today)) else date(raw)?.let(Typed::Date)
            InputKind.DAY -> raw.toIntOrNull()?.let(Typed::Day)
            InputKind.TEXT -> option?.let { Typed.Pick(it.id) }
        }
    }

    fun nextMonth(today: LocalDate): LocalDate = today.plusMonths(1)

    /** The cut picker's reply: category id to whole rupees (minor units here), zero amounts dropped. */
    fun cuts(reply: String): List<SpendingChange>? {
        if (!reply.startsWith("cuts:")) return null
        return pairs(reply.removePrefix("cuts:")).mapNotNull { (id, v) ->
            rupees(v)?.takeIf { it > 0L }?.let { SpendingChange(id, it) }
        }
    }

    private fun typed(
        plan: AskPlan,
        text: String,
        today: LocalDate,
        language: Language,
    ): AskAnswer? {
        val input = Preparer.prepare(PrepareRequest(text, language, today))
        return when (plan.other) {
            InputKind.AMOUNT -> input.amounts.firstOrNull { !it.computed }?.let { AskAnswer.Value(Typed.Amount(it.value.minor)) }
            InputKind.DATE -> (input.dates.firstOrNull()?.value ?: input.dateRanges.firstOrNull()?.from)?.let { AskAnswer.Value(Typed.Date(it)) }
            InputKind.DAY -> text.filter(Char::isDigit).toIntOrNull()?.takeIf { it in 1..MAX_DAY }?.let { AskAnswer.Value(Typed.Day(it)) }
            InputKind.PERCENT -> percent(text)?.let { AskAnswer.Value(Typed.Percent(it)) }
            InputKind.NUMBER -> text.filter(Char::isDigit).toIntOrNull()?.let { AskAnswer.Value(Typed.Number(it)) }
            InputKind.TEXT, null -> null
        }
    }

    private fun pairs(body: String): List<Pair<String, String>> =
        body.split(';').mapNotNull { part -> part.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].trim() to it[1].trim() } }

    /** Whole or decimal rupees typed on the keypad ("65000", "65,000.50", "₹65000") as minor units; null when it is not a plain amount. */
    fun rupees(v: String): Long? {
        val clean = v.replace(",", "").replace("₹", "").trim()
        if (!clean.matches(Regex("""\d+(\.\d{1,2})?"""))) return null
        val parts = clean.split('.')
        val paise = parts.getOrNull(1)?.padEnd(2, '0')?.toLong() ?: 0L
        return parts[0].toLong() * PAISE + paise
    }

    private fun percent(v: String): Int? {
        val clean = v.replace("%", "").trim()
        if (!clean.matches(Regex("""\d+(\.\d{1,2})?"""))) return null
        val parts = clean.split('.')
        val frac = parts.getOrNull(1)?.padEnd(2, '0')?.toInt() ?: 0
        return parts[0].toInt() * BPS + frac
    }

    /** A date typed in a form: 2027-01-05, 5/1/2027 or 5-1-2027 (day first, as people write it in India). */
    private fun date(v: String): LocalDate? {
        val text = v.trim()
        for (format in FORMATS) {
            try {
                return LocalDate.parse(text, format)
            } catch (_: DateTimeParseException) {
                continue
            }
        }
        return null
    }

    private val FORMATS = listOf("uuuu-M-d", "d/M/uuuu", "d-M-uuuu").map {
        java.time.format.DateTimeFormatter.ofPattern(it).withResolverStyle(java.time.format.ResolverStyle.STRICT)
    }

    const val LAST = 31
    private const val MAX_DAY = 31
}
