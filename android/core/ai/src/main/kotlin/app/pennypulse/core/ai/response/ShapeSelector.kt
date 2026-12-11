package app.pennypulse.core.ai.response

/**
 * Chooses the shape of an answer (LLD 24 §21.7). The playbook's own `answer.shape` wins; otherwise the table below by playbook or route id.
 * Mood can replace the shape with TOUGH_MOMENT (distress) or put a HEADS_UP prefix in front of it (near broke), and a simple read is
 * always a QUICK_FACT. Several questions in one message take one section each, with a shape of their own.
 */
object ShapeSelector {
    private val TABLE = mapOf(
        "safe_to_spend" to Shape.QUICK_FACT,
        "total_spent" to Shape.QUICK_FACT,
        "balance" to Shape.QUICK_FACT,
        "how_much_left" to Shape.QUICK_FACT,
        "diagnose_spending" to Shape.DIAGNOSIS,
        "overspend_why" to Shape.DIAGNOSIS,
        "budget_tight" to Shape.DIAGNOSIS,
        "plan_budget" to Shape.PLAN,
        "cut_plan" to Shape.PLAN,
        "compare_months" to Shape.COMPARISON,
        "compare_categories" to Shape.COMPARISON,
        "afford_purchase" to Shape.VERDICT,
        "can_i_spend" to Shape.VERDICT,
        "streak" to Shape.PROGRESS,
        "savings" to Shape.PROGRESS,
        "goal_progress" to Shape.PROGRESS,
        "forecast_warning" to Shape.HEADS_UP,
        "due_date_clash" to Shape.HEADS_UP,
    )

    /** What was chosen: the shape of the body, and whether a one-line HEADS_UP opens the answer. */
    data class Choice(val shape: Shape, val headsUpPrefix: Boolean = false)

    fun select(
        playbookId: String?,
        declared: String? = null,
        simpleRead: Boolean = false,
        moods: List<Mood> = emptyList(),
        overrides: Map<String, Shape> = emptyMap(),
    ): Choice {
        if (Mood.DISTRESS in moods) return Choice(Shape.TOUGH_MOMENT)
        val base = when {
            simpleRead -> Shape.QUICK_FACT
            else -> Shape.of(declared) ?: overrides[playbookId] ?: TABLE[playbookId] ?: Shape.DIAGNOSIS
        }
        val prefix = Mood.NEAR_BROKE in moods && base != Shape.HEADS_UP && base != Shape.QUICK_FACT
        return Choice(base, headsUpPrefix = prefix)
    }

    /** One choice per question of a multi-question message (LLD 22 §7.7); a single question gets the plain [select]. */
    fun sections(
        questions: List<Question>,
        moods: List<Mood> = emptyList(),
    ): List<Choice> = questions.map { select(it.playbookId, it.declared, it.simpleRead, moods) }

    data class Question(val playbookId: String?, val declared: String? = null, val simpleRead: Boolean = false)
}
