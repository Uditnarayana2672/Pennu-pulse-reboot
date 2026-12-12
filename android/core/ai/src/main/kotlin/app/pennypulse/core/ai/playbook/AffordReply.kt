package app.pennypulse.core.ai.playbook

import app.pennypulse.core.ai.harness.Chip
import app.pennypulse.core.ai.harness.ChipAction
import app.pennypulse.core.ai.harness.Texts
import app.pennypulse.core.ai.loop.LocalAnswer
import app.pennypulse.core.ai.tools.AffordLocal
import app.pennypulse.core.ai.workflow.Format
import app.pennypulse.domain.affordability.ReportSection
import app.pennypulse.domain.affordability.ReportValue
import app.pennypulse.domain.affordability.SectionKind
import app.pennypulse.domain.ai.Language

/** The sentences of the layered report, one block per section; amounts are references until the text is filled. */
data class AffordParts(
    val verdict: String,
    val why: String?,
    val whenInFull: String?,
    val options: String?,
    val risks: String?,
    val changes: String?,
    val confidence: String?,
    val chips: List<Chip>,
)

/**
 * The phone's own complete answer for an affordability question (LLD 24 N30, AF-C5): the layered report filled into the `tmpl.afford.*`
 * content lines, in the user's language, with no model call. Amounts are already references, so the text goes through the same fill
 * and guards as any other answer (AF-C9). A section whose line the library lacks is left out, never shown half-filled.
 */
class AffordReply(private val texts: Texts) {
    fun answer(
        local: AffordLocal,
        language: Language,
    ): LocalAnswer? {
        val parts = parts(local, language) ?: return null
        val blocks = listOfNotNull(parts.verdict, parts.why, parts.whenInFull, parts.options, parts.risks, parts.changes, parts.confidence)
        return LocalAnswer(blocks.joinToString("\n\n"), chips = parts.chips)
    }

    /** The report's sections as sentences, in the order they are shown; the writer's brief is built from the same pieces (LLD 24 N31). */
    fun parts(
        local: AffordLocal,
        language: Language,
    ): AffordParts? {
        val report = local.report
        val verdict = report.of(SectionKind.VERDICT).firstNotNullOfOrNull { line(it, language) } ?: return null
        val chips = report.of(SectionKind.NEXT_STEPS).flatMap { it.rows }.mapNotNull { row ->
            line(row, language)?.let { Chip(it, ChipAction.Say(it)) }
        }
        return AffordParts(
            verdict = verdict,
            why = joined(report.of(SectionKind.WHY), language),
            whenInFull = joined(report.of(SectionKind.WHEN_IN_FULL), language),
            options = options(report.of(SectionKind.OPTIONS), language),
            risks = joined(report.of(SectionKind.RISKS), language),
            changes = joined(report.of(SectionKind.WHAT_CHANGES), language),
            confidence = confidence(report.of(SectionKind.CONFIDENCE), language),
            chips = chips,
        )
    }

    private fun joined(
        sections: List<ReportSection>,
        language: Language,
    ): String? = sections.mapNotNull { line(it, language) }.takeIf { it.isNotEmpty() }?.joinToString(" ")

    private fun options(
        sections: List<ReportSection>,
        language: Language,
    ): String? {
        val lines = sections.flatMap { s ->
            if (s.key == "envelope") listOfNotNull(line(s, language)) + s.rows.mapNotNull { line(it, language) } else s.rows.mapNotNull { row(it, language) }
        }
        return lines.takeIf { it.isNotEmpty() }?.joinToString("\n") { "• $it" }
    }

    /** An option row, with its everyday-terms sentence after it. */
    private fun row(
        row: ReportSection,
        language: Language,
    ): String? {
        val main = line(row, language) ?: return null
        val terms = row.parts["terms"]?.let { line(it, language) }
        return listOfNotNull(main, terms).joinToString(" ")
    }

    private fun confidence(
        sections: List<ReportSection>,
        language: Language,
    ): String? {
        val section = sections.firstOrNull() ?: return null
        val head = line(section, language) ?: return null
        return (listOf(head) + section.rows.mapNotNull { line(it, language) }).joinToString(" ")
    }

    private fun line(
        section: ReportSection,
        language: Language,
    ): String? {
        val values = section.values.mapValues { (_, v) -> show(v) } +
            section.parts.filterKeys { it != "terms" }.mapNotNull { (name, part) -> line(part, language)?.let { name to it } }
        return texts.line("tmpl.afford.${section.key}", language, values)
    }

    private fun show(value: ReportValue): String = when (value) {
        is ReportValue.Money -> Format.money(app.pennypulse.domain.money.Money(value.minor))
        is ReportValue.Day -> Format.day(value.date)
        is ReportValue.Count -> value.n.toString()
        is ReportValue.Percent -> ((value.bps + HALF_PERCENT) / BPS_PER_PERCENT).toString()
        is ReportValue.Text -> value.text
    }

    private companion object {
        const val BPS_PER_PERCENT = 100
        const val HALF_PERCENT = 50
    }
}
