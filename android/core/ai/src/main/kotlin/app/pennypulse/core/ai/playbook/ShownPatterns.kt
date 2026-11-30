package app.pennypulse.core.ai.playbook

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.Analysis
import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.FindingSignatures
import app.pennypulse.domain.behaviour.FindingTemplates
import app.pennypulse.domain.behaviour.FindingType
import app.pennypulse.domain.behaviour.FindingValue
import app.pennypulse.domain.behaviour.LabelKind
import app.pennypulse.domain.behaviour.Routine
import app.pennypulse.domain.behaviour.RoutineKey
import app.pennypulse.domain.money.Money

/**
 * A habit or a one-off the last answer spoke of, so that "don't show this again", "keep it" or "call that lunch" has something to
 * point at (LLD 23 §8.6). [name] reads inside a sentence and [title] starts one. Kept on the phone, in memory only.
 */
data class ShownPattern(
    val signature: String,
    val kind: LabelKind,
    val name: String,
    val title: String,
    val categoryId: String?,
    val category: String,
    /** A habit's typical payment, or the one-off's amount. */
    val amount: Money?,
    /** What a habit is still expected to cost this period. */
    val ahead: Money? = null,
    val daypart: Daypart? = null,
    /** The words it can be called by: the note it is keyed by, and the user's confirmed name. */
    val words: List<String> = emptyList(),
    /** A name found in the user's own notes for a habit that has none (part G answer 4). */
    val suggestedName: String? = null,
    /** A habit with no words and no name that Penny hasn't asked about yet. */
    val mayAskName: Boolean = false,
    /** The finding type it came from: a fixed word, for counting dismissals per detector. */
    val detector: String = "",
)

object ShownPatterns {
    /**
     * Everything told that can be hidden or named: what the [latest] answer told comes first, because "this" means that, then what
     * was told before it; each group in the order of the answer.
     */
    fun told(analysis: Analysis, said: Set<String>, latest: Set<String>, language: Language, currentYear: Int): List<ShownPattern> =
        analysis.findings.filter { it.key in said }.sortedByDescending { it.key in latest }.mapNotNull { finding ->
            val signature = FindingSignatures.of(finding) ?: return@mapNotNull null
            if (finding.type == FindingType.OCCASION) {
                val day = (finding.metrics["day"] as? FindingValue.Day)?.date ?: return@mapNotNull null
                val name = (finding.metrics["names"] as? FindingValue.Names)?.names?.firstOrNull().orEmpty()
                val label = "$name · ${FindingTemplates.date(day, language, currentYear)}"
                val amount = (finding.metrics["amount"] as? FindingValue.Amount)?.money
                ShownPattern(signature, LabelKind.OCCASION, label, label, finding.categoryIds.firstOrNull(), name, amount, detector = finding.type.key)
            } else {
                routine(analysis, signature, language)?.copy(detector = finding.type.key)
            }
        }.distinctBy { it.signature }

    /** The habit with this signature, from the forecast or the patterns the analysis built. */
    fun routine(analysis: Analysis, signature: String, language: Language): ShownPattern? {
        val habit = analysis.forecast?.habits?.firstOrNull { it.routine.signature == signature }
        val routine = habit?.routine ?: analysis.patterns?.routines?.firstOrNull { it.signature == signature } ?: return null
        val category = habit?.categoryName ?: analysis.entries.firstOrNull { it.categoryId == routine.categoryId }?.categoryName.orEmpty()
        val worded = routine.key is RoutineKey.Words
        return ShownPattern(
            signature = signature,
            kind = LabelKind.PATTERN,
            name = FindingTemplates.routineInSentence(routine.shownAs, category, language),
            title = FindingTemplates.routineName(routine.shownAs, category, language),
            categoryId = routine.categoryId,
            category = category,
            amount = routine.typical,
            ahead = habit?.remaining,
            daypart = (routine.key as? RoutineKey.Part)?.daypart,
            words = listOfNotNull((routine.key as? RoutineKey.Words)?.note, routine.label),
            suggestedName = if (worded || routine.label != null) null else noteFor(analysis, routine),
            mayAskName = !worded && routine.label == null && !analysis.choices.labelAsked(signature),
        )
    }

    /** The commonest note the user wrote on a similar payment in the same category; nothing is ever made up. */
    private fun noteFor(analysis: Analysis, routine: Routine): String? = analysis.entries
        .filter { it.categoryId == routine.categoryId && it.amount.minor in routine.amounts }
        .mapNotNull { it.note?.trim()?.takeIf(String::isNotEmpty) }
        .groupingBy { it.lowercase() }.eachCount()
        .maxByOrNull { it.value }?.key
}
