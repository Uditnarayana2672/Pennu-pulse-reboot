package app.pennypulse.core.ai.harness

/**
 * The fixed option lists a model may pick from for settings, screens, periods and help (LLD 21 §5.3, §7.1, §7.4; P13 part E answer 2).
 * Only what this app has today. Part G acts on them; a new entry is an app update, so the lists stay in code.
 */
object RouteCatalog {
    /** What a setting change does from chat (LLD 21 §7.4). */
    enum class How { APPLY_WITH_UNDO, CONFIRM_CARD, OPEN_SCREEN }

    /** What a setting's value is: one of [Setting.values], a time candidate id, or an amount candidate id. */
    enum class Takes { VALUES, TIME, AMOUNT }

    data class Setting(val key: String, val values: List<String>, val how: How, val takes: Takes = Takes.VALUES)

    val settings: List<Setting> = listOf(
        Setting("theme", listOf("midnight", "daylight", "parchment", "royal", "lilac"), How.APPLY_WITH_UNDO),
        Setting("quotes", listOf("on", "off", "encouraging"), How.APPLY_WITH_UNDO),
        Setting("insights", listOf("on", "off"), How.APPLY_WITH_UNDO),
        Setting("mistake_check", listOf("on", "off"), How.APPLY_WITH_UNDO),
        Setting("reminder", listOf("off"), How.APPLY_WITH_UNDO, Takes.TIME),
        Setting("quiet_hours", listOf("off"), How.APPLY_WITH_UNDO),
        Setting("chat_background", listOf("solid", "see_through"), How.APPLY_WITH_UNDO),
        Setting("monthly_income", emptyList(), How.CONFIRM_CARD, Takes.AMOUNT),
        Setting("salary_date", (1..28).map { it.toString() } + "last", How.CONFIRM_CARD),
        Setting("app_lock", listOf("on", "off"), How.OPEN_SCREEN),
        Setting("backup", listOf("on", "off", "now"), How.OPEN_SCREEN),
    )

    val screens: List<String> = listOf(
        "home", "records", "budget", "analysis", "add", "categories", "accounts", "settings", "app_lock", "backup", "export", "plans",
        "learned", "review",
        // H9: account-level and irreversible actions. Chat opens these screens and does nothing else.
        "account", "delete_data",
    )

    val periods: List<String> = listOf("this", "last")

    val helpTopics: List<String> = listOf(
        "add_entry", "set_budget", "categories", "accounts", "records", "export", "to_review", "app_lock", "backup", "plans", "font_size",
    )

    fun setting(key: String): Setting? = settings.firstOrNull { it.key == key }
}

/** A workflow as the validator needs it (LLD 21 §5.5): [runnable] is false when this app lacks an action or the `minAppVersion`. */
data class WorkflowInfo(val id: String, val featureKey: String, val runnable: Boolean)

/** Port: the workflows from signed config (part F fills it). Until then there are none, so every question is "none fits". */
fun interface WorkflowCatalog {
    fun find(id: String): WorkflowInfo?

    companion object {
        val NONE = WorkflowCatalog { null }
    }
}
