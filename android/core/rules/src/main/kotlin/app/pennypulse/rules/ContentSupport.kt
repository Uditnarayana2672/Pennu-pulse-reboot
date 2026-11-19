package app.pennypulse.rules

import app.pennypulse.domain.content.ContentItem
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Fills `{placeholders}` in insight wording on the phone (LLD 18 §1). Wording that names a value the rule did not supply is unusable. */
object ContentWording {
    private val placeholder = Regex("""\{(\w+)\}""")

    /** The body with every `{name}` replaced, or null when any name has no value (so a wrong or half-filled line is never shown). */
    fun fill(body: String, values: Map<String, String>): String? {
        var complete = true
        val text = placeholder.replace(body) { match ->
            values[match.groupValues[1]] ?: run {
                complete = false
                match.value
            }
        }
        return text.takeIf { complete }
    }
}

/**
 * Rotation (LLD 18 §2, Quote Engine.md): from [candidates] drop what was shown within [noRepeatDays], then take the least recently shown
 * (never shown first). A tie is broken by a hash of the id and the date, so the answer is the same for the same day and data, which
 * is what makes it testable, and it changes from day to day so never-shown items take turns.
 */
internal object ContentRotation {
    fun pick(candidates: List<ContentItem>, lastShown: Map<String, Instant>, now: Instant, today: LocalDate, noRepeatDays: Int): ContentItem? {
        val cutoff = now.minus(Duration.ofDays(noRepeatDays.toLong()))
        return candidates
            .filter { item -> lastShown[item.id]?.let { it < cutoff } ?: true }
            .minWithOrNull(compareBy<ContentItem>({ lastShown[it.id] ?: Instant.MIN }, { tieBreak(it.id, today) }, { it.id }))
    }

    /**
     * A well-mixed number from the id and the date (FNV-1a, then murmur3's finalizer), so the same day always gives the same order and a
     * new day shuffles it. A plain `hashCode` or bare FNV would keep the same winner every day, because the date only moves every id's
     * value by about the same amount.
     */
    fun tieBreak(id: String, today: LocalDate): Long {
        var h = FNV_OFFSET
        for (c in "$id|$today") h = (h xor c.code.toLong()) * FNV_PRIME
        h = (h xor (h ushr SHIFT)) * MIX_1
        h = (h xor (h ushr SHIFT)) * MIX_2
        return h xor (h ushr SHIFT)
    }

    private const val FNV_OFFSET = -3750763034362895579L // 14695981039346656037 as a signed Long
    private const val FNV_PRIME = 1099511628211L
    private const val SHIFT = 33
    private val MIX_1 = 0xff51afd7ed558ccdUL.toLong()
    private val MIX_2 = 0xc4ceb9fe1a85ec53UL.toLong()

    /** Items in the user's language first; English when there is nothing usable in it (LLD 18 §2, FC-123). */
    fun <T : Any> inLanguage(language: String, items: List<ContentItem>, choose: (List<ContentItem>) -> T?): T? =
        listOf(language.lowercase(), FALLBACK_LANGUAGE).distinct().firstNotNullOfOrNull { lang -> choose(items.filter { it.lang == lang }) }

    const val FALLBACK_LANGUAGE = "en"
}
