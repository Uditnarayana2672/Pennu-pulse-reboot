package app.pennypulse.rules

import app.pennypulse.domain.content.ContentLanguage
import app.pennypulse.domain.content.ContentSource
import app.pennypulse.domain.content.ContentType
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.rules.AfterLogPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * The insights (Post-Log Insights.md, LLD 06 §6). Declaration order is the tie-break order, so budget pace wins a tie: it says whether
 * the user is on track, not just how much they spent. (Savings so far is left out of step 4, PP-D78.)
 */
enum class InsightKind { PACE, VS_LAST_MONTH, REPETITION, STREAK, FIRST, NO_SPEND }

/**
 * What one insight has to say about this save. [situation] picks its wording in the content library (`insight_text` items tagged with
 * it) and [values] fill the `{placeholders}`. [score] is its usefulness: the best score wins the slot.
 */
data class InsightCandidate(val kind: InsightKind, val situation: String, val score: Int, val values: Map<String, String>)

/** One insight: its own class, registered `@IntoSet` in :app, so a new one never edits the rule below (S4-C4). Null means nothing true to say. */
interface InsightSource {
    suspend fun candidate(ctx: PostLogContext): InsightCandidate?
}

/**
 * The slot's third rule: asks every [InsightSource], takes the most useful (ties go to the earlier [InsightKind]), and words it from
 * the content library on the phone. A winner with no usable wording gives way to the next one, so a thin library never costs the user
 * a true line, and nothing at all is shown when nothing applies. Settings → Insights turns it off; the `insights` key gates it.
 */
class InsightRule(
    private val prefs: AfterLogPreferences,
    private val sources: Set<InsightSource>,
    private val content: ContentSource,
    private val language: ContentLanguage,
) : PostLogRule {
    override val priority = PRIORITY
    override val featureKey = FeatureKeys.INSIGHTS

    @Suppress("TooGenericExceptionCaught")
    override suspend fun evaluate(ctx: PostLogContext): PostLogCard? {
        if (!prefs.prefs.first().insights) return null
        val candidates = sources.mapNotNull { source ->
            try {
                source.candidate(ctx)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }.sortedWith(compareByDescending<InsightCandidate> { it.score }.thenBy { it.kind.ordinal })
        if (candidates.isEmpty()) return null
        val wording = content.items().filter { it.type == ContentType.INSIGHT_TEXT }
        for (candidate in candidates) {
            val usable = wording.filter { candidate.situation in it.situations }
            val line = ContentRotation.inLanguage(language.code(), usable) { items ->
                items.mapNotNull { item -> ContentWording.fill(item.body, candidate.values)?.let { item to it } }
                    .minWithOrNull(compareBy({ ContentRotation.tieBreak(it.first.id, ctx.today) }, { it.first.id }))
            } ?: continue
            return PostLogCard.Insight(line.first.id, line.second, PostLogWhy.Insight(candidate.kind))
        }
        return null
    }

    companion object {
        const val PRIORITY = 30
    }
}
