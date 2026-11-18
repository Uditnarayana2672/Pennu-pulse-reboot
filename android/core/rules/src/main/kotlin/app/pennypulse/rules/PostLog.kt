package app.pennypulse.rules

import app.pennypulse.domain.event.TransactionSaved
import java.time.LocalDate

/**
 * The one line a save can add (LLD 06 §2, S4-C2). A card is data, not text: the screen words the warning, and quotes and insights
 * carry the wording that came from the content library, already filled in on the phone.
 */
sealed interface PostLogCard {
    /** "[categoryName] now [percent]% used": a budget threshold was crossed by this save. */
    data class Warning(val categoryName: String, val percent: Int, val threshold: Int) : PostLogCard

    data class Quote(val contentId: String, val text: String, val situation: String) : PostLogCard

    data class Insight(val contentId: String, val text: String, val rule: String) : PostLogCard
}

/** What one app session knows (LLD 06 §5). [quoteShown]: at most one quote per session. */
data class SessionState(val id: Int, val quoteShown: Boolean)

/**
 * What a rule is given for one new, manual, non-backfilled save. Anything else a rule needs it reads through its own ports, so a
 * new rule never changes this class or the slot (S4-C4). [today] comes from the injected clock.
 */
data class PostLogContext(val saved: TransactionSaved, val today: LocalDate, val session: SessionState)

/**
 * One rule of the post-log slot. Lower [priority] runs first and the first rule that returns a card wins. [featureKey] is checked
 * by the slot before the rule runs. A rule is its own class, registered `@IntoSet` in :app (S4-C4).
 */
interface PostLogRule {
    val priority: Int
    val featureKey: String

    suspend fun evaluate(ctx: PostLogContext): PostLogCard?
}
