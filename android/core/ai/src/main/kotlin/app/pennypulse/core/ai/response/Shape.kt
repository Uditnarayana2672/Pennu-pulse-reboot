package app.pennypulse.core.ai.response

/*
 * Response shapes and mood signals (LLD 24 §21.5, §21.7, P19 part E). Code chooses the shape; the model only writes inside it.
 */

/** The eight shapes every answer takes. [min] and [max] are the word range of §21.7; the lint allows ±15% around them. */
enum class Shape(val key: String, val min: Int, val max: Int, val visual: Boolean) {
    QUICK_FACT("quick_fact", 15, 40, false),
    VERDICT("verdict", 80, 300, true),
    DIAGNOSIS("diagnosis", 80, 200, true),
    PLAN("plan", 60, 150, false),
    COMPARISON("comparison", 50, 150, true),
    HEADS_UP("heads_up", 40, 100, true),
    PROGRESS("progress", 30, 80, true),
    TOUGH_MOMENT("tough_moment", 60, 150, true),
    ;

    companion object {
        fun of(key: String?): Shape? = entries.firstOrNull { it.key.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
    }
}

/** Signals worked out by code from data and preflight flags, never by a model (§21.5). */
enum class Mood(val key: String) {
    NEAR_BROKE("near_broke"),
    OVER_BUDGET("over_budget"),
    DOING_WELL("doing_well"),
    DISTRESS("distress"),
    FIRST_TIME("first_time"),
    REPEAT_TOPIC("repeat_topic"),
}

/** What the mood rules read. Every field is a fact the phone already has. */
data class MoodInput(
    /** The lowest balance headroom over the next 30 days, in minor units, negative when below zero; null when unknown. */
    val lowestHeadroom: Long? = null,
    val belowCushion: Boolean = false,
    val categoryBreached: Boolean = false,
    /** Spending over the pace of the period, in whole percent (negative when under). */
    val overPacePercent: Int? = null,
    val daysLeft: Int? = null,
    val streakMilestone: Boolean = false,
    val distressWords: Boolean = false,
    val firstOfIntent: Boolean = false,
    val topicInThread: Boolean = false,
)

object MoodSignals {
    private const val BEHIND = 10
    private const val LATE_DAYS = 15

    private fun underPace(
        over: Int?,
        days: Int?,
    ): Boolean = over != null && days != null && over < -BEHIND && days < LATE_DAYS

    fun of(input: MoodInput): List<Mood> = buildList {
        if (input.distressWords) add(Mood.DISTRESS)
        if (input.belowCushion || (input.lowestHeadroom ?: 0L) < 0L) add(Mood.NEAR_BROKE)
        val over = input.overPacePercent
        if (input.categoryBreached || (over != null && over > BEHIND)) add(Mood.OVER_BUDGET)
        if (input.streakMilestone || underPace(over, input.daysLeft)) add(Mood.DOING_WELL)
        if (input.firstOfIntent) add(Mood.FIRST_TIME)
        if (input.topicInThread) add(Mood.REPEAT_TOPIC)
    }
}
