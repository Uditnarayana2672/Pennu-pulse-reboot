package app.pennypulse.domain.theme

/** The five user-selectable themes (Lilac added in P8 part H). Chosen manually; never follows the system dark mode. */
enum class ThemeId(val key: String) {
    MIDNIGHT("midnight"),
    DAYLIGHT("daylight"),
    PARCHMENT("parchment"),
    ROYAL("royal"),
    LILAC("lilac"),
    ;

    companion object {
        /** An absent or unknown key is Midnight: existing installs keep the look they had. */
        fun parse(key: String?): ThemeId = entries.firstOrNull { it.key == key } ?: MIDNIGHT
    }
}
