package app.pennypulse.core.ai.afford

import app.pennypulse.core.ai.workflow.Format
import app.pennypulse.domain.affordability.AffordEngine
import app.pennypulse.domain.affordability.AffordRequest
import app.pennypulse.domain.affordability.AskPlan
import app.pennypulse.domain.affordability.AskTemplates
import app.pennypulse.domain.affordability.ComposedAsk
import app.pennypulse.domain.affordability.CutOutcome
import app.pennypulse.domain.affordability.FinancialState
import app.pennypulse.domain.affordability.SpendingChange
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.money.Money

/** Builds what the chat draws from the engine's plan and the (composed or fixed) wording (LLD 24 §7.4, N13, N25, N27). */
object AskSheets {
    private const val PAISE = 100L
    private const val FLEXIBLE = 4
    private const val EXTRA_ROWS = 3

    fun of(
        plan: AskPlan,
        ask: ComposedAsk,
        language: Language,
    ): AskSheet {
        val card = plan.rows.isNotEmpty()
        val form = plan.fields.isNotEmpty()
        return AskSheet(
            id = plan.id,
            kind = plan.spec.kind,
            reason = ask.reason.takeIf { it.isNotBlank() },
            options = ask.options.map { SheetOption(it.id, it.label) },
            multi = ask.maxSelect > 1,
            other = ask.otherInput.takeIf { ask.otherAllowed },
            skippable = ask.skippable,
            rows = plan.rows.map { SheetRow(it.fact.name.lowercase(), AskTemplates.rowLabel(it.fact, language), it.input, shown(it.minor, it.day, language)) },
            fields = plan.fields.map { f ->
                val words = ask.fields.firstOrNull { it.key == f.key }
                SheetField(
                    f.key,
                    words?.label ?: AskTemplates.fieldLabel(f.key, language),
                    f.input,
                    f.optional,
                    f.options.map { o ->
                        SheetOption(o.id, words?.options?.firstOrNull { it.id == o.id }?.label ?: AskTemplates.label(o.id, language, o.hint))
                    },
                    f.prefillMinor?.let { (it / PAISE).toString() } ?: f.prefillNumber?.toString(),
                )
            },
            confirm = if (card) {
                CONFIRM_FACTS.of(language)
            } else if (form) {
                CONFIRM_FORM.of(language)
            } else if (ask.maxSelect > 1) {
                DONE.of(language)
            } else {
                null
            },
            skip = SKIP.of(language).takeIf { ask.skippable && (card || form) },
        )
    }

    /** The cut picker with its live line (N27). */
    fun cuts(
        suggestion: CutOutcome,
        request: AffordRequest,
        state: FinancialState,
        engine: AffordEngine,
        language: Language,
    ): AskSheet {
        val suggested = suggestion.changes.associate { it.categoryId to it.reduceBy }
        val flexible = state.categories.filter { it.id !in suggested && it.flexibility >= FLEXIBLE }.take(EXTRA_ROWS)
        val rows =
            suggestion.changes.mapNotNull { c ->
                state.categories.firstOrNull { it.id == c.categoryId }?.let { CutRow(it.id, it.name, rupees(c.reduceBy), "") }
            } +
                flexible.map { CutRow(it.id, it.name, "0", "") }
        fun line(o: CutOutcome): String =
            if (o.closes) {
                LIVE_SAFE.of(language).replace("{date}", o.safeBy?.let(Format::day).orEmpty())
            } else {
                LIVE_SHORT.of(language).replace("{gap}", Format.money(Money(o.gap)))
            }
        val preview = { edited: Map<String, String> ->
            val changes = edited.mapNotNull { (id, v) -> AffordReplies.rupees(v)?.takeIf { it > 0L }?.let { SpendingChange(id, it) } }
            line(engine.cutOutcome(request, state, changes))
        }
        return AskSheet(
            id = app.pennypulse.domain.affordability.AskId.A14,
            kind = app.pennypulse.domain.affordability.AskKind.FORM,
            reason = null,
            options = emptyList(),
            multi = false,
            other = null,
            skippable = true,
            cut = CutSheet(rows, line(suggestion), preview),
            confirm = CONFIRM_CUTS.of(language),
            skip = SKIP.of(language),
        )
    }

    private fun rupees(minor: Long) = (minor / PAISE).toString()

    private fun shown(
        minor: Long?,
        day: Int?,
        language: Language,
    ): String? =
        minor?.let { Format.money(Money(it)) } ?: day?.let { if (it > LAST_DAY_FROM) LAST_DAY.of(language) else "$it" }

    private const val LAST_DAY_FROM = 28
    private val LAST_DAY = L("last day", "aakhri din", "आख़िरी दिन")
    private val CONFIRM_FACTS = L("All correct", "Sab sahi hai", "सब सही है")
    private val CONFIRM_FORM = L("Check this offer", "Is offer ko check karo", "इस ऑफ़र को जाँचें")
    private val CONFIRM_CUTS = L("Use these cuts", "Ye kaat use karo", "ये कटौती इस्तेमाल करें")
    private val DONE = L("Done", "Ho gaya", "हो गया")
    private val SKIP = L("Skip", "Chhodo", "छोड़ें")
    private val LIVE_SAFE = L("✓ Safe by {date}", "✓ {date} tak safe", "✓ {date} तक सुरक्षित")
    private val LIVE_SHORT = L("Still {gap} short", "Abhi bhi {gap} kam", "अभी भी {gap} कम")

    private class L(val en: String, val hinglish: String, val hi: String) {
        fun of(language: Language) =
            when (language) {
                Language.EN -> en
                Language.HINGLISH -> hinglish
                Language.HI -> hi
            }
    }
}
