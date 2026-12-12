package app.pennypulse.domain.affordability

/** An option the composer wrote: the engine's id and the user-language label. */
data class ComposedOption(val id: String, val label: String)

/** A form field's label (and its option labels) as the composer wrote it. */
data class ComposedField(val key: String, val label: String, val options: List<ComposedOption> = emptyList())

/** The shared ask template (LLD 24 §7.4 output). Every number in it is the engine's; the model wrote only words. */
data class ComposedAsk(
    val kind: AskKind,
    val question: String,
    val reason: String,
    val options: List<ComposedOption> = emptyList(),
    val minSelect: Int = 1,
    val maxSelect: Int = 1,
    val otherAllowed: Boolean = false,
    val otherInput: InputKind? = null,
    val skippable: Boolean = true,
    val fields: List<ComposedField> = emptyList(),
)

enum class AskProblem {
    KIND_NOT_ALLOWED,
    UNKNOWN_OPTION,
    TOO_FEW_OPTIONS,
    TOO_MANY_OPTIONS,
    LABEL_TOO_LONG,
    INVENTED_NUMBER,
    MULTI_ON_EXCLUSIVE,
    REASON_TOO_LONG,
    EMPTY_TEXT,
    MANY_QUESTIONS,
    WRONG_INPUT,
    FIELD_MISMATCH,
    MISSING_CANDIDATE,
}

sealed interface AskVerdict {
    data object Valid : AskVerdict

    data class Invalid(val problems: List<AskProblem>) : AskVerdict
}

/** The phone validator of §7.4: the ask fits the engine's plan, or it is thrown away and a fixed template stands. Pure and deterministic. */
object AskValidator {
    const val MAX_LABEL = 40
    const val MAX_REASON = 80
    const val MAX_OPTIONS = 5
    const val MIN_OPTIONS = 2

    fun check(
        plan: AskPlan,
        ask: ComposedAsk,
    ): AskVerdict {
        val p = mutableListOf<AskProblem>()
        if (ask.kind !in plan.kindsAllowed) p += AskProblem.KIND_NOT_ALLOWED
        if (ask.question.isBlank() || ask.reason.isBlank()) p += AskProblem.EMPTY_TEXT
        if (hasNumber(ask.question) || hasNumber(ask.reason)) p += AskProblem.INVENTED_NUMBER
        if (ask.reason.length > MAX_REASON) p += AskProblem.REASON_TOO_LONG
        val card = ask.kind == AskKind.FORM || ask.kind == AskKind.CONFIRM_FACTS
        if (!card && ask.question.count { it == '?' } > 1) p += AskProblem.MANY_QUESTIONS
        if (ask.otherAllowed && ask.otherInput != plan.other) p += AskProblem.WRONG_INPUT
        if (ask.otherAllowed && plan.other == null && plan.candidates.isEmpty()) p += AskProblem.WRONG_INPUT
        options(plan, ask.options, p)
        if (ask.maxSelect > 1 && !plan.multiAllowed) p += AskProblem.MULTI_ON_EXCLUSIVE
        if (ask.kind == AskKind.FORM && ask.fields.map { it.key }.toSet() != plan.fields.map { it.key }.toSet()) p += AskProblem.FIELD_MISMATCH
        for (field in ask.fields) {
            val planned = plan.fields.firstOrNull { it.key == field.key } ?: continue
            if (field.label.isBlank() || hasNumber(field.label)) p += AskProblem.INVENTED_NUMBER
            labels(planned.options.associate { it.id to it.numbers }, field.options, p)
        }
        return if (p.isEmpty()) AskVerdict.Valid else AskVerdict.Invalid(p.distinct())
    }

    private fun options(
        plan: AskPlan,
        options: List<ComposedOption>,
        p: MutableList<AskProblem>,
    ) {
        if (plan.candidates.isEmpty()) {
            if (options.isNotEmpty()) p += AskProblem.UNKNOWN_OPTION
            return
        }
        if (options.size < MIN_OPTIONS) p += AskProblem.TOO_FEW_OPTIONS
        if (options.size > MAX_OPTIONS) p += AskProblem.TOO_MANY_OPTIONS
        val allowed = plan.candidates.associate { it.id to it.numbers } + plan.extras.associateWith { emptySet<String>() }
        if (plan.candidates.any { c -> options.none { it.id == c.id } }) p += AskProblem.MISSING_CANDIDATE
        labels(allowed, options, p)
    }

    private fun labels(
        allowed: Map<String, Set<String>>,
        options: List<ComposedOption>,
        p: MutableList<AskProblem>,
    ) {
        for (o in options) {
            val own = allowed[o.id]
            if (own == null) {
                p += AskProblem.UNKNOWN_OPTION
                continue
            }
            if (o.label.isBlank() || o.label.length > MAX_LABEL) p += AskProblem.LABEL_TOO_LONG
            if (numbers(o.label).any { it !in own }) p += AskProblem.INVENTED_NUMBER
        }
    }

    /** Digit runs in [text], any script, ignoring `{ref}` placeholders. */
    fun numbers(text: String): List<String> =
        NUMBER.findAll(text.replace(REF, " ")).map { m -> m.value.map { Character.digit(it, RADIX).toString() }.joinToString("") }.toList()

    private fun hasNumber(text: String) = numbers(text).isNotEmpty()

    private const val RADIX = 10
    private val NUMBER = Regex("""\p{Nd}+""")
    private val REF = Regex("""\{[^\}]*\}""")
}
