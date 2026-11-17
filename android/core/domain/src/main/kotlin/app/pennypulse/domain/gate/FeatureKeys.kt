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

    /** Keys no config can switch off (Never Lock Users Out of Their Data). */
    val ALWAYS_ON: Set<String> = setOf(SCREENS_ALL, READS_BASIC)

    val ALL: List<String> = listOf(
        SCREENS_ALL, READS_BASIC, MISTAKE_CHECK, INSIGHTS, QUOTES, TIPS, SMS_READER,
        CLOUD_ALLOWANCE, SLM_LOGGING, VOICE_CLOUD, WORKFLOWS, OPEN_LOOP, LEARN, ADS,
    )
}
