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
        /** What a brand-new install starts with (PP-Q40, approved 17 Nov 2026). Installs that already have data keep [MIDNIGHT]. */
        val NEW_INSTALL_DEFAULT: ThemeId = LILAC

        /** An unknown key is Midnight, the look every install had before themes were chosen. */
        fun parse(key: String?): ThemeId = entries.firstOrNull { it.key == key } ?: MIDNIGHT
    }
}
