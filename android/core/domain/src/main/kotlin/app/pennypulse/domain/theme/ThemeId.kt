package app.pennypulse.domain.theme

/** The four user-selectable themes. Chosen manually; never follows the system dark mode. */
enum class ThemeId(val key: String) {
    MIDNIGHT("midnight"),
    DAYLIGHT("daylight"),
    PARCHMENT("parchment"),
    ROYAL("royal"),
    ;

    companion object {
        /** An absent or unknown key is Midnight: existing installs keep the look they had. */
        fun parse(key: String?): ThemeId = entries.firstOrNull { it.key == key } ?: MIDNIGHT
    }
}
