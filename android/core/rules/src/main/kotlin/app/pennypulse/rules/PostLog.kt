package app.pennypulse.rules

import app.pennypulse.domain.event.TransactionSaved
import java.time.LocalDate

/**
 * The one line a save can add (LLD 06 §2, S4-C2). A card is data, not text: the screen words the warning and the reason, and a quote
 * or an insight carries the wording that came from the content library, already filled in on the phone. [PostLogWhy] says which rule
 * chose it, for the "Why this?" sentence (C4).
 */
sealed interface PostLogCard {
    /** "[categoryName] now [percent]% used": a budget threshold was crossed by this save. */
    data class Warning(val categoryName: String, val percent: Int, val threshold: Int) : PostLogCard

    data class Quote(val contentId: String, val text: String, val source: String?, val why: PostLogWhy) : PostLogCard

    data class Insight(val contentId: String, val text: String, val why: PostLogWhy) : PostLogCard
}

/** The rule behind a quote or an insight, with the figures it used (LLD 18 §2: "Why this?" explains the rule). */
sealed interface PostLogWhy {
    /** An essential category (rent, bills, medicine): only an encouraging line is allowed. */
    data class EssentialSpend(val categoryName: String) : PostLogWhy

    /** The category is already at [percent]% of its limit. */
    data class BudgetState(val categoryName: String, val percent: Int) : PostLogWhy

    /** This entry is about [times] times what the category usually gets. */
    data class BigPurchase(val categoryName: String, val times: Int) : PostLogWhy

    /** [count] small entries in [categoryName] in the last [days] days. */
    data class RepeatedSmall(val categoryName: String, val count: Int, val days: Int) : PostLogWhy

    data object Income : PostLogWhy

    /** The streak reached [days] days. */
    data class StreakMilestone(val days: Int) : PostLogWhy

    /** An insight, by the rule that produced it. */
    data class Insight(val kind: InsightKind) : PostLogWhy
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
