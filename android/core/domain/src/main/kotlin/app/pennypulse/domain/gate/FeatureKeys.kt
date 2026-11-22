package app.pennypulse.domain.gate

/**
 * Every feature key from LLD 05 §3, as constants. Keys are a frozen format (docs/formats/feature-keys.txt):
 * adding is fine, removing or renaming fails FeatureKeysTest.
 */
object FeatureKeys {
    const val SCREENS_ALL = "screens_all"
    const val READS_BASIC = "reads_basic"
    const val MISTAKE_CHECK = "mistake_check"
    const val INSIGHTS = "insights"
    const val QUOTES = "quotes"
    const val TIPS = "tips"
    const val SMS_READER = "sms_reader"
    const val CLOUD_ALLOWANCE = "cloud_allowance"
    const val SLM_LOGGING = "slm_logging"
    const val VOICE_CLOUD = "voice_cloud"
    const val WORKFLOWS = "workflows"
    const val OPEN_LOOP = "open_loop"
    const val LEARN = "learn"
    const val ADS = "ads"

    // Step 7 (P13): each new AI feature has its own key from day one, so moving it between plans is a config change (S7-C14).

    /** Typed logging understood by the cloud (the review form in chat). */
    const val CHAT_LOGGING = "chat_logging"

    /** Setup, edit and delete by chat (categories, limits, accounts, entries), always through the review form or a confirm. */
    const val CHAT_SETUP = "chat_setup"

    /** Settings, navigation and help by chat (LLD 21 §7.4). */
    const val CHAT_SETTINGS = "chat_settings"

    /** Tapping a trace step to open its data, calculation, and what was sent and kept (THEME §5). */
    const val AI_TRACE_DETAIL = "ai_trace_detail"

    /** Step 8: download and use of the on-device voice model (Whisper). The Android on-device recognizer is not gated (S8-C4). */
    const val VOICE_LOCAL = "voice_local"

    /** Keys no config can switch off (Never Lock Users Out of Their Data). */
    val ALWAYS_ON: Set<String> = setOf(SCREENS_ALL, READS_BASIC)

    val ALL: List<String> = listOf(
        SCREENS_ALL, READS_BASIC, MISTAKE_CHECK, INSIGHTS, QUOTES, TIPS, SMS_READER,
        CLOUD_ALLOWANCE, SLM_LOGGING, VOICE_CLOUD, WORKFLOWS, OPEN_LOOP, LEARN, ADS,
        CHAT_LOGGING, CHAT_SETUP, CHAT_SETTINGS, AI_TRACE_DETAIL, VOICE_LOCAL,
    )
}
