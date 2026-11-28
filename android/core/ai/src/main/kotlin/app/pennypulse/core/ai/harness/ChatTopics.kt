package app.pennypulse.core.ai.harness

import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.SlotValue

/**
 * What a chat's first message was about, for its code title (LLD 22 §10.3: from the intent and playbook, no model). Null when code
 * has no better words than the message itself, which the title already uses.
 */
object ChatTopics {
    private data class Topic(val en: String, val hi: String)

    private val PLAYBOOKS = mapOf(
        "overspend_why" to Topic("overspend", "ज़्यादा खर्च"),
        "diagnose_spending" to Topic("spending check", "खर्च की जाँच"),
        "budget_health" to Topic("budget health", "बजट की हालत"),
        "budget_tight" to Topic("tight budgets", "तंग बजट"),
        "month_summary" to Topic("month summary", "महीने का सार"),
        "can_i_spend" to Topic("can I spend", "क्या खर्च करूँ"),
        "compare_last_month" to Topic("compared with last month", "पिछले महीने से तुलना"),
        "plan_budget" to Topic("budget plan", "बजट योजना"),
        "safe_to_spend_today" to Topic("safe to spend today", "आज कितना खर्च करें"),
        "where_money_went" to Topic("where money went", "पैसा कहाँ गया"),
    )

    fun logged(rows: Int, language: Language): String = when (language) {
        Language.HI -> "$rows एंट्री दर्ज"
        else -> if (rows == 1) "Logged 1 entry" else "Logged $rows entries"
    }

    fun setup(language: Language): String = if (language == Language.HI) "बजट सेटअप" else "Budget setup"

    /** The playbook's topic, with its category first when it has one: "Food overspend". */
    fun question(question: SegmentFields.Question, categories: List<CategoryOption>, language: Language): String? {
        val topic = PLAYBOOKS[question.workflowId] ?: return null
        val words = if (language == Language.HI) topic.hi else topic.en
        val category = question.slots.values.filterIsInstance<SlotValue.Id>().firstNotNullOfOrNull { slot -> categories.find { it.id == slot.id } }
        return if (category != null) "${category.name} $words" else words.replaceFirstChar { it.uppercase() }
    }

    fun of(plan: List<Task>, questions: List<SegmentFields.Question>, categories: List<CategoryOption>, language: Language): String? {
        plan.filterIsInstance<Task.Propose>().firstOrNull()?.let { return logged(it.rows.size, language) }
        if (plan.any { it is Task.Setup }) return setup(language)
        return questions.firstNotNullOfOrNull { question(it, categories, language) }
    }
}
