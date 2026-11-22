package app.pennypulse.domain.settings

import app.pennypulse.domain.result.InvalidInputException
import app.pennypulse.domain.rules.AfterLogPrefs
import app.pennypulse.domain.theme.ThemeId
import java.time.LocalTime

/** What Settings shows of the profile row (P8 part F: replaces `ProfileEntity` in the screen). */
data class Profile(
    val displayName: String? = null,
    val monthlyIncomeMinor: Long? = null,
    val monthStartDay: Int = 1,
    val timezone: String = "Asia/Kolkata",
    val preferredCurrencyCode: String = "INR",
    val notifyTimeLocal: String? = null,
    val quietHoursStartLocal: String? = null,
    val quietHoursEndLocal: String? = null,
    val implementationIntention: String? = null,
    /** When the profile row was made (onboarding): "how long they have used Penny" for the explanation's profile card. Null if unknown. */
    val createdAt: java.time.Instant? = null,
)

/** One setting the user changes (`set_preference`). The theme lives on the phone; the rest on the profile row. */
sealed interface Preference {
    data class Theme(val id: ThemeId) : Preference

    /** Settings → After you log (S4-C8). Stored on the phone with the theme, not in the database and not in the backup. */
    data class AfterLog(val prefs: AfterLogPrefs) : Preference

    /** Settings → Penny AI → Chat background (step 5). Stored on the phone with the theme, not in the backup. */
    data class ChatLook(val background: app.pennypulse.domain.chat.ChatBackground) : Preference

    /** Settings → Penny AI → question log (PP-D60, P13 part H). On this phone, not in the backup; sent as `qlog` with each cloud call. */
    data class QuestionLog(val on: Boolean) : Preference

    data class DisplayName(val value: String?) : ProfilePreference

    data class MonthlyIncome(val minor: Long?) : ProfilePreference

    data class Intention(val value: String?) : ProfilePreference

    data class QuietHours(val start: String?, val end: String?) : ProfilePreference

    /** The daily reminder's time; null turns it off. Saving it also arms or cancels the notification. */
    data class ReminderAt(val time: LocalTime?) : ProfilePreference
}

/** A [Preference] stored on the profile row. */
sealed interface ProfilePreference : Preference

/** Settings rules the user can break, as message keys (P8 part F). */
enum class SettingsProblem(val key: String) {
    QUIET_HOURS_PAIR("settings_quiet_hours_pair"),
    SALARY_DAY_INVALID("settings_salary_day_invalid"),
    NO_BUDGET("settings_no_budget"),
    NO_CURRENT_PERIOD("settings_no_current_period"),

    /** The delete-all sheet's own guard: the word was not typed. */
    TYPE_DELETE("settings_type_delete"),
    ;

    fun input(message: String) = InvalidInputException(FIELD, key, message)

    companion object {
        const val FIELD = "settings"

        fun fromKey(key: String?): SettingsProblem? = entries.firstOrNull { it.key == key }
    }
}

/** What `export_data` writes. */
enum class ExportFormat { JSON, CSV }
