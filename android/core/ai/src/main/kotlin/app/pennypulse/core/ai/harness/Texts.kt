package app.pennypulse.core.ai.harness

import app.pennypulse.domain.ai.AskTemplate
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.OutOfScopeKind
import app.pennypulse.domain.content.ContentSource
import app.pennypulse.domain.content.ContentType

/** Port: one template line from the content library by key and language, exactly as written; null when there is none (LLD 18). */
fun interface TemplateTexts {
    fun text(
        key: String,
        language: Language,
    ): String?

    companion object {
        val NONE = TemplateTexts { _, _ -> null }
    }
}

/** [TemplateTexts] over the content library (signed config, else the copy bundled in the app): `template` items keyed by situation. */
class ContentTemplates(private val content: ContentSource) : TemplateTexts {
    override fun text(
        key: String,
        language: Language,
    ): String? = content.items().firstOrNull { it.type == ContentType.TEMPLATE && it.lang == language.stored && key in it.situations }?.body
}

/**
 * Fills a line from the content library (content.md). `{name}` is replaced by the value; `{name|one|many}` by `one` when the value is
 * exactly 1 and by `many` otherwise ("{count} {count|account|accounts}": 1 account, 2 accounts); inside a form, `#` stands for the
 * value ("{n|the entry|the # entries}"). Null when a slot the line names has no value, so a line is never shown half-filled.
 */
object TemplateFill {
    private val SLOT = Regex("""\{([a-z][a-z0-9_.]*)\}""")
    private val PLURAL = Regex("""\{([a-z][a-z0-9_.]*)\|([^|\{\}]*)\|([^|\{\}]*)\}""")

    fun fill(
        text: String,
        values: Map<String, String>,
    ): String? {
        if (SLOT.findAll(text).any { it.groupValues[1] !in values } || PLURAL.findAll(text).any { it.groupValues[1] !in values }) return null
        val counted = PLURAL.replace(text) { m ->
            val value = values.getValue(m.groupValues[1]).trim()
            (if (value == "1") m.groupValues[2] else m.groupValues[3]).replace("#", value)
        }
        return SLOT.replace(counted) { values.getValue(it.groupValues[1]) }
    }
}

/**
 * Penny's fixed lines (P13 part F answer 3): the content library in the user's language, else in English, else the line built into
 * the app ([HarnessTexts]). Keys are listed in docs/formats/content.md.
 */
class Texts(private val library: TemplateTexts = TemplateTexts.NONE) {
    /** A library line for [key] filled with [values]: the user's language first, then English. Null when neither can be filled. */
    fun line(
        key: String,
        language: Language,
        values: Map<String, String> = emptyMap(),
    ): String? =
        listOf(language, Language.EN).distinct().firstNotNullOfOrNull { lang -> library.text(key, lang)?.let { TemplateFill.fill(it, values) } }

    fun ask(
        language: Language,
        template: AskTemplate,
        slots: Map<String, String>,
    ): String = line("ask.${template.name}", language, slots) ?: HarnessTexts.ask(language, template, slots)

    fun chip(
        language: Language,
        chip: HarnessTexts.Chip,
        slots: Map<String, String> = emptyMap(),
    ): String = line("chip.${chip.name.lowercase()}", language, slots) ?: HarnessTexts.chip(language, chip, slots)

    fun refuse(
        language: Language,
        kind: OutOfScopeKind,
    ): String = line("refuse.${kind.name.lowercase()}", language) ?: HarnessTexts.refuse(language, kind)

    fun refuseChips(
        language: Language,
        kind: OutOfScopeKind,
    ): List<String> = if (kind ==
        OutOfScopeKind.ADVICE
    ) {
        listOf(line("chip.savings", language) ?: HarnessTexts.refuseChips(language, kind).single())
    } else {
        emptyList()
    }

    fun template(
        language: Language,
        kind: TemplateKind,
    ): String = line("reply.${kind.name.lowercase()}", language) ?: HarnessTexts.template(language, kind)

    fun suggestions(language: Language): List<String> =
        HarnessTexts.suggestions(language).mapIndexed { i, fallback -> line("suggest.${i + 1}", language) ?: fallback }

    fun notPaid(
        language: Language,
        item: String,
    ): String = line("note.not_paid", language, mapOf("item" to item)) ?: HarnessTexts.notPaid(language, item)

    fun waiting(
        language: Language,
        n: Int,
    ): String = line("note.waiting", language, mapOf("n" to n.toString())) ?: HarnessTexts.waiting(language, n)

    /** "Theme set to Lilac." */
    fun settingApplied(
        language: Language,
        key: String,
        value: String,
    ): String {
        val slots = mapOf("label" to ChatTexts.label(language, key), "value" to ChatTexts.value(language, key, value))
        return line("setting.applied", language, slots) ?: requireNotNull(TemplateFill.fill(ChatTexts.applied(language), slots))
    }

    fun settingConfirm(language: Language): String = line("setting.confirm", language) ?: ChatTexts.confirm(language)

    fun settingCantChange(language: Language): String = line("setting.cant_change", language) ?: ChatTexts.cantChange(language)

    fun undoLabel(language: Language): String = line("chip.undo", language) ?: ChatTexts.undo(language)

    fun undone(language: Language): String = line("setting.undone", language) ?: ChatTexts.undone(language)

    /** "I've opened Settings → App lock for you." */
    fun opened(
        language: Language,
        screen: String,
    ): String {
        val slots = mapOf("screen" to ChatTexts.screen(language, screen))
        return line("screen.opened", language, slots) ?: requireNotNull(TemplateFill.fill(ChatTexts.opened(language), slots))
    }

    fun openLabel(
        language: Language,
        screen: String,
    ): String {
        val slots = mapOf("screen" to ChatTexts.screen(language, screen))
        return line("chip.open", language, slots) ?: requireNotNull(TemplateFill.fill(ChatTexts.open(language), slots))
    }

    /** The help card for [topic]; null for a topic the app has no help for. */
    fun help(
        language: Language,
        topic: String,
    ): String? = line("help.$topic", language) ?: ChatTexts.help(language, topic)

    fun entryNotFound(language: Language): String = line("entry.not_found", language) ?: ChatTexts.notFound(language)

    fun entryMany(language: Language): String = line("entry.many", language) ?: ChatTexts.many(language)

    fun entrySame(language: Language): String = line("entry.same", language) ?: ChatTexts.same(language)

    fun undoNothing(language: Language): String = line("undo.none", language) ?: ChatTexts.undoNone(language)

    fun entriesUndone(language: Language): String = line("undo.entries", language) ?: ChatTexts.entriesUndone(language)
}
