package app.pennypulse.feature.settings

import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.LabelKind
import app.pennypulse.domain.behaviour.LinkRejection
import app.pennypulse.domain.behaviour.PatternSignature
import app.pennypulse.domain.behaviour.PreferenceTarget
import app.pennypulse.domain.behaviour.PreferenceValue
import app.pennypulse.domain.behaviour.SpendChoiceData
import app.pennypulse.domain.behaviour.SpendPreference
import java.time.LocalDate

/** What a stored signature is about, read back from the signature itself: nothing more is kept for it. */
sealed interface ChoiceSubject {
    /** The category's name; null when it is no longer there. */
    val category: String?

    data class Category(override val category: String?) : ChoiceSubject

    /** A habit: by the user's confirmed name, else its note, else its time of day, else similar amounts. */
    data class Habit(override val category: String?, val name: String?, val daypart: Daypart?) : ChoiceSubject

    data class OneOff(override val category: String?, val on: LocalDate) : ChoiceSubject

    /** A trend about a category, such as payday spending. */
    data class Trend(override val category: String?) : ChoiceSubject
}

/** One line of the three spending sections, with what removing it takes. */
sealed interface ChoiceLine {
    val id: String

    data class Choice(override val id: String, val subject: ChoiceSubject, val preference: SpendPreference) : ChoiceLine {
        val keeps: Boolean get() = preference.value == PreferenceValue.Protect || preference.value == PreferenceValue.Flexibility(1)
        val onePeriod: Boolean get() = preference.periodId != null
    }

    data class Name(override val id: String, val subject: ChoiceSubject, val signature: String, val kind: LabelKind, val label: String) : ChoiceLine

    data class Hidden(override val id: String, val subject: ChoiceSubject, val signature: String) : ChoiceLine
}

/** The three sections of the user's spending choices (part G answer 5). */
data class SpendChoiceLines(
    val choices: List<ChoiceLine.Choice> = emptyList(),
    val names: List<ChoiceLine.Name> = emptyList(),
    val hidden: List<ChoiceLine.Hidden> = emptyList(),
) {
    val count: Int get() = choices.size + names.size + hidden.size

    companion object {
        private const val OCCASION = "o"
        private const val TREND = "t"

        fun of(data: SpendChoiceData, categories: Map<String, String>): SpendChoiceLines {
            // [named] false describes the habit itself, for the line whose title already is its name.
            fun subject(signature: String, named: Boolean = true): ChoiceSubject {
                val pattern = PatternSignature.parse(signature)
                if (pattern != null) {
                    val name = data.label(signature).takeIf { named } ?: pattern.words
                    return ChoiceSubject.Habit(categories[pattern.categoryId], name, pattern.daypart)
                }
                val parts = signature.split('|')
                val on = parts.getOrNull(1)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                return when {
                    parts[0] == OCCASION && on != null -> ChoiceSubject.OneOff(categories[parts.getOrNull(2)], on)
                    parts[0] == TREND -> ChoiceSubject.Trend(categories[parts.getOrNull(2)?.substringBefore(',')])
                    else -> ChoiceSubject.Category(categories[signature])
                }
            }
            return SpendChoiceLines(
                data.preferences.mapIndexed { i, p ->
                    val about = if (p.target == PreferenceTarget.CATEGORY) ChoiceSubject.Category(categories[p.key]) else subject(p.key)
                    ChoiceLine.Choice("choice$i:${p.key}:${p.periodId}", about, p)
                },
                data.labels.map { ChoiceLine.Name("name:${it.kind}:${it.signature}", subject(it.signature, named = false), it.signature, it.kind, it.label) },
                // The record that a name was asked for is not something the user hid.
                // Nor is a "no" to "was this for that payment?".
                data.dismissals.filter { !it.signature.startsWith(SpendChoiceData.LABEL_ASKED) && !it.signature.startsWith(LinkRejection.PREFIX) }
                    .map { ChoiceLine.Hidden("hidden:${it.signature}", subject(it.signature), it.signature) },
            )
        }
    }
}
