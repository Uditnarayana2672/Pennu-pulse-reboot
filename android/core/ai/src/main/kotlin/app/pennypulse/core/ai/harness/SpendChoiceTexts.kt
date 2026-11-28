package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ai.context.TurnAskOption
import app.pennypulse.core.ai.playbook.ShownPattern
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.PreferenceValue
import app.pennypulse.domain.money.MoneyFormatter

/** Penny's two questions about spending (LLD 23 §7.2, part G answers) and the sentences of the review rows, in each wave-1 language. */
object SpendChoiceTexts {
    /** How flexible a habit is: asked once the diagnosis is on screen, and only after "what can I do?". */
    const val CHOICE_KIND = "spend_choice"

    /** What the user calls a habit. */
    const val NAME_KIND = "spend_label"

    const val USUALLY = "usually_flexible"
    const val THIS_MONTH = "this_month"
    const val KEEP = "keep"
    const val KEEP_THIS_MONTH = "keep_period"
    const val YES = "yes"
    const val NO = "no"

    private data class Words(
        val choiceQuestion: String,
        val usually: String,
        val thisMonth: String,
        val keep: String,
        val nameSuggested: String,
        val nameOpen: String,
        val yes: String,
        val no: String,
        val unchanged: String,
        val flexibleRow: String,
        val flexiblePeriodRow: String,
        val keepRow: String,
        val keepPeriodRow: String,
        val nameRow: String,
        val hideRow: String,
    )

    private val WORDS = mapOf(
        Language.EN to Words(
            "{title} come to about {amount} of the rest of this period. Should I treat them as something you could reduce?",
            "Usually flexible", "Only this month", "Keep them",
            "Call {name} “{label}”?", "What do you call these {amount} payments?", "Yes", "No",
            "Okay, I haven't changed anything.",
            "{name}: something you can reduce", "{name}: something you can reduce, this period only",
            "{name}: keep, never suggest reducing", "{name}: keep this period", "Call {name} “{label}”", "Don't show {name} again",
        ),
        Language.HINGLISH to Words(
            "{title} baaki period mein lagbhag {amount} ke honge. Kya main inhe kam ho sakne wala kharch maanu?",
            "Aam taur par flexible", "Sirf is mahine", "Inhe rehne do",
            "Kya {name} ko “{label}” bolu?", "Aap in {amount} wale payments ko kya kehte hain?", "Haan", "Nahi",
            "Theek hai, maine kuch nahi badla.",
            "{name}: kam ho sakta hai", "{name}: kam ho sakta hai, sirf is period",
            "{name}: rehne do, kam karne ko mat bolo", "{name}: is period rehne do", "{name} ka naam “{label}”", "{name} dobara mat dikhao",
        ),
        Language.HI to Words(
            "{title} बाकी अवधि में लगभग {amount} के होंगे। क्या मैं इन्हें ऐसा खर्च मानूँ जिसे आप घटा सकते हैं?",
            "आम तौर पर घटा सकते हैं", "सिर्फ़ इस महीने", "इन्हें रहने दें",
            "क्या {name} को “{label}” कहूँ?", "आप इन {amount} वाले भुगतानों को क्या कहते हैं?", "हाँ", "नहीं",
            "ठीक है, मैंने कुछ नहीं बदला।",
            "{name}: घटा सकते हैं", "{name}: घटा सकते हैं, सिर्फ़ इस अवधि",
            "{name}: रहने दें, घटाने का सुझाव नहीं", "{name}: इस अवधि रहने दें", "{name} का नाम “{label}”", "{name} दोबारा न दिखाएँ",
        ),
    )

    private fun words(language: Language) = WORDS.getValue(language)

    /** The two chips under a repayment candidate (part H), the review row and what "No" is answered with. */
    data class LinkWords(val yes: String, val no: String, val row: String, val refused: String)

    private val LINKS = mapOf(
        Language.EN to LinkWords(
            "Yes, it was",
            "No",
            "{back} on {came} came back for the {main} payment on {day}",
            "Okay, I won't ask about that again.",
        ),
        Language.HINGLISH to LinkWords(
            "Haan, usi ka tha",
            "Nahi",
            "{came} ko aaye {back}, {day} wale {main} payment ke wapas",
            "Theek hai, iske baare mein dobara nahi poochunga.",
        ),
        Language.HI to LinkWords(
            "हाँ, उसी का था",
            "नहीं",
            "{came} को आए {back}, {day} वाले {main} भुगतान के वापस",
            "ठीक है, इसके बारे में दोबारा नहीं पूछूँगा।",
        ),
    )

    fun link(language: Language): LinkWords = LINKS.getValue(language)

    /** §7.2: one question, three answers; the composer is "something else". */
    fun choiceQuestion(pattern: ShownPattern, language: Language): TurnAction.Ask {
        val w = words(language)
        val amount = MoneyFormatter.format(checkNotNull(pattern.ahead))
        return TurnAction.Ask(
            CHOICE_KIND,
            w.choiceQuestion.replace("{title}", pattern.title).replace("{amount}", amount),
            listOf(TurnAskOption(w.usually, USUALLY, null), TurnAskOption(w.thisMonth, THIS_MONTH, null), TurnAskOption(w.keep, KEEP, null)),
            "",
            emptyList(),
        )
    }

    /** Yes or no with the user's own word when their notes hold one; else an open question naming the real amount. */
    fun nameQuestion(pattern: ShownPattern, language: Language): TurnAction.Ask {
        val w = words(language)
        val suggested = pattern.suggestedName
        val text = if (suggested != null) {
            w.nameSuggested.replace("{name}", pattern.name).replace("{label}", suggested)
        } else {
            w.nameOpen.replace("{amount}", pattern.amount?.let(MoneyFormatter::format).orEmpty())
        }
        val options = if (suggested != null) listOf(TurnAskOption(w.yes, YES, null), TurnAskOption(w.no, NO, null)) else emptyList()
        return TurnAction.Ask(NAME_KIND, text, options, "", emptyList())
    }

    fun unchanged(language: Language): String = words(language).unchanged

    fun preferenceRow(name: String, value: PreferenceValue, thisPeriod: Boolean, language: Language): String {
        val w = words(language)
        val template = when (value) {
            PreferenceValue.Protect -> if (thisPeriod) w.keepPeriodRow else w.keepRow
            is PreferenceValue.Flexibility -> if (thisPeriod) w.flexiblePeriodRow else w.flexibleRow
        }
        return template.replace("{name}", name.replaceFirstChar { it.titlecase() })
    }

    fun nameRow(name: String, label: String, language: Language): String = words(language).nameRow.replace("{name}", name).replace("{label}", label)

    fun hideRow(name: String, language: Language): String = words(language).hideRow.replace("{name}", name)
}
