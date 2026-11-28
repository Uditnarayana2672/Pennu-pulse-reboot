package app.pennypulse.core.ai.harness

import app.pennypulse.domain.ai.Language

/**
 * "Rename this chat to Dec plan" (LLD 22 §10.3, lane L1). Read by code on the phone before any model (P16b Phase 0 Q5-h): only a
 * whole message that is clearly this command matches, so nothing else is taken away from the usual path.
 */
object RenameCommand {
    private val PATTERNS = listOf(
        """(?:please\s+)?rename\s+(?:(?:this|the|current)\s+)?chat\s+(?:to|as)\s+(.+)""",
        """(?:please\s+)?(?:name|call)\s+(?:this|the\s+current)\s+chat\s+(?:as\s+)?(.+)""",
        """(?:is|iss|ye|yeh)\s+chat\s+ka\s+naam\s+(.+?)\s+(?:rakho|rakh\s+do|rakhdo|kar\s+do|kardo|karo|likho)""",
        """(?:इस|यह)\s+चैट\s+का\s+नाम\s+(.+?)\s+(?:रखो|रख\s+दो|कर\s+दो|करो)""",
    ).map { Regex(it, RegexOption.IGNORE_CASE) }

    private const val QUOTES = "\"'“”‘’"

    /** The new title, or null when [text] is not a rename command. */
    fun parse(text: String): String? {
        val message = text.trim().trimEnd('.', '!', '।').trim()
        val title = PATTERNS.firstNotNullOfOrNull { it.matchEntire(message)?.groupValues?.get(1) } ?: return null
        return title.trim().trim { it in QUOTES }.trim().takeIf { it.isNotEmpty() }
    }

    fun reply(title: String, language: Language): String = when (language) {
        Language.HI -> "इस चैट का नाम “$title” रख दिया।"
        Language.HINGLISH -> "Is chat ka naam “$title” rakh diya."
        else -> "Renamed this chat to “$title”."
    }
}
