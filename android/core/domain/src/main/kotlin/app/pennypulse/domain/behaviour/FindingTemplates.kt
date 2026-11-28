package app.pennypulse.domain.behaviour

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import java.time.LocalDate
import java.time.LocalTime

/**
 * How a rendered sentence shows what only the phone may hold (HL5, S11-C16). The tool boundary returns references ("{r1.F2.over}") that
 * the phone fills; [Plain] writes the amounts and notes themselves, for the phone's own text and tests.
 */
interface FindingSlots {
    fun money(finding: String, key: String, money: Money): String

    fun note(finding: String, key: String, text: String): String

    object Plain : FindingSlots {
        override fun money(finding: String, key: String, money: Money) = MoneyFormatter.format(money)

        override fun note(finding: String, key: String, text: String) = text
    }
}

/**
 * The deterministic sentence of every finding (SB3), in each wave-1 language. With zero model turns these sentences are the complete
 * answer. Placeholders are the finding's metric names; amounts and notes go through [FindingSlots], dates and names are written here.
 */
object FindingTemplates {
    fun render(finding: Finding, language: Language, slots: FindingSlots, currentYear: Int): String {
        val template = text(finding.templateKey, language)
        val sentence = PLACEHOLDER.replace(template) { match ->
            val key = match.groupValues[1]
            when (val value = finding.metrics[key]) {
                is FindingValue.Amount -> slots.money(finding.id, key, value.money)
                is FindingValue.Count -> value.n.toString()
                is FindingValue.Counted -> counted(value, language)
                is FindingValue.Day -> date(value.date, language, currentYear)
                is FindingValue.Days -> join(value.dates.map { date(it, language, currentYear) }, language)
                is FindingValue.Pct -> "${value.percent.tenths / 10}%"
                is FindingValue.Names -> join(value.names, language)
                is FindingValue.Note -> slots.note(finding.id, key, value.text)
                is FindingValue.Change -> (if (value.money.isNegative) "−" else "+") + slots.money(finding.id, key, value.money.abs())
                is FindingValue.Time -> time(value.time)
                is FindingValue.Subject -> subject(finding, key, value, language, slots)
                is FindingValue.Comparable -> DetectorTemplates.comparable(value.dayType, language)
                null -> error("Template ${finding.templateKey} needs {$key}")
            }
        }
        return if (template.startsWith("{subject}")) sentence.replaceFirstChar { it.titlecase() } else sentence
    }

    fun text(key: String, language: Language): String =
        TEMPLATES.getValue(language)[key] ?: DetectorTemplates.text(key, language)
            ?: ForecastTemplates.text(key, language) ?: ChoiceTemplates.text(key, language) ?: error("No ${language.stored} template for $key")

    /** A routine's name as it reads inside a sentence ("your \"chai\" payments"). */
    fun routineInSentence(key: RoutineKey, category: String, language: Language): String = DetectorTemplates.subject(key, language)
        .replace("{category}", category)
        .replace("{note}", (key as? RoutineKey.Words)?.note.orEmpty())

    /** A routine's name on a card: the same words its sentences use (§5.3), with the user's note as typed. */
    fun routineName(key: RoutineKey, category: String, language: Language): String =
        DetectorTemplates.subject(key, language)
            .replace("{category}", category)
            .replace("{note}", (key as? RoutineKey.Words)?.note.orEmpty())
            .replaceFirstChar { it.titlecase() }

    fun dayKind(dayType: DayType, language: Language): String = DetectorTemplates.comparable(dayType, language)

    /** "3:05 pm". */
    fun time(time: LocalTime): String {
        val hour = (time.hour + 11) % 12 + 1
        return "$hour:${time.minute.toString().padStart(2, '0')} ${if (time.hour < 12) "am" else "pm"}"
    }

    private fun subject(finding: Finding, key: String, value: FindingValue.Subject, language: Language, slots: FindingSlots): String {
        val template = DetectorTemplates.subject(value.key, language)
        return template.replace("{category}", value.category)
            .replace("{note}", (value.key as? RoutineKey.Words)?.let { slots.note(finding.id, key, it.note) }.orEmpty())
    }

    /** "27 Nov", with the year only when it isn't the current one. */
    fun date(date: LocalDate, language: Language, currentYear: Int): String {
        val month = (if (language == Language.HI) HI_MONTHS else EN_MONTHS)[date.monthValue - 1]
        val base = "${date.dayOfMonth} $month"
        return if (date.year == currentYear) base else "$base ${date.year}"
    }

    fun join(items: List<String>, language: Language): String {
        val and = when (language) {
            Language.EN -> "and"
            Language.HINGLISH -> "aur"
            Language.HI -> "और"
        }
        return when (items.size) {
            0 -> ""
            1 -> items.single()
            else -> items.dropLast(1).joinToString(", ") + " $and " + items.last()
        }
    }

    private fun counted(value: FindingValue.Counted, language: Language): String {
        val (one, many) = NOUNS.getValue(language).getValue(value.noun)
        return "${value.n} ${if (value.n == 1) one else many}"
    }

    /** Singular and plural; Hinglish and Hindi use the form that follows "mein" / "में". */
    private val NOUNS: Map<Language, Map<Noun, Pair<String, String>>> = mapOf(
        Language.EN to mapOf(
            Noun.ENTRY to ("entry" to "entries"),
            Noun.DAY to ("day" to "days"),
            Noun.CATEGORY to ("category" to "categories"),
            Noun.PURCHASE to ("purchase" to "purchases"),
            Noun.PAYMENT to ("payment" to "payments"),
            Noun.PERIOD to ("period" to "periods"),
        ),
        Language.HINGLISH to mapOf(
            Noun.ENTRY to ("entry" to "entries"),
            Noun.DAY to ("din" to "dinon"),
            Noun.CATEGORY to ("category" to "categories"),
            Noun.PURCHASE to ("kharidari" to "kharidariyon"),
            Noun.PAYMENT to ("payment" to "payments"),
            Noun.PERIOD to ("period" to "periods"),
        ),
        Language.HI to mapOf(
            Noun.ENTRY to ("एंट्री" to "एंट्री"),
            Noun.DAY to ("दिन" to "दिनों"),
            Noun.CATEGORY to ("श्रेणी" to "श्रेणियों"),
            Noun.PURCHASE to ("खरीदारी" to "खरीदारियों"),
            Noun.PAYMENT to ("भुगतान" to "भुगतान"),
            Noun.PERIOD to ("अवधि" to "अवधियों"),
        ),
    )

    private val PLACEHOLDER = Regex("""\{([a-z_]+)\}""")
    private val EN_MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val HI_MONTHS = listOf("जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून", "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर", "दिसंबर")

    private val EN = mapOf(
        "total" to "You spent {total} from {from} to {to}, across {entries}.",
        "total.day" to "On {day} you spent {total} across {entries}.",
        "total.scoped" to "You spent {total} on {names} from {from} to {to}, across {entries}.",
        "total.scoped_day" to "On {day} you spent {total} on {names} across {entries}.",
        "nothing_spent" to "Apart from {names}, nothing was spent from {from} to {to}.",
        "nothing_spent.fixed" to "Apart from fixed payments, nothing was spent from {from} to {to}.",
        "nothing_spent.plain" to "Nothing was spent from {from} to {to}.",
        "nothing_spent.plain_day" to "Nothing was spent on {day}.",
        "rank.first" to "You spent the most on {names}: {amount}.",
        "rank.nth" to "Number {n} is {names}, at {amount}.",
        "rank.first_over" to "{names} is furthest over its limit, by {amount}.",
        "rank.nth_over" to "Number {n} by overrun is {names}, {amount} over.",
        "rank_tie" to "{names} are tied at number {n}, with {amount} each.",
        "rank_tie.over" to "{names} are tied at number {n} by overrun, {amount} over each.",
        "rank_short" to "Only {categories} have spending here, so there is no number {n}.",
        "rank_short.over" to "Only {categories} are over their limit, so there is no number {n}.",
        "peak_day" to "Your highest day was {day}: {amount} across {entries}.",
        "peak_day_tie" to "{days} tied as your highest days, at {amount} each.",
        "biggest_entry" to "Your biggest single entry was {amount} in {names} on {day}.",
        "biggest_entry.note" to "Your biggest single entry was {amount} in {names} on {day}, \"{note}\".",
        "over_limit" to "{names} is {over} over its {limit} budget.",
        "zero_limit" to "{names} has a limit of zero, so all {amount} spent is over.",
        "fixed_over_plan" to "{names} was paid {spent}, above its {limit} limit.",
        "over_pace" to "{names} has used {spent_pct} of its {limit} budget with {elapsed_pct} of the period gone.",
        "over_pace.cross" to
            "{names} has used {spent_pct} of its {limit} budget with {elapsed_pct} of the period gone. At this pace it crosses the " +
            "limit around {crossing}.",
        "ahead_of_pace" to
            "{names} has used {spent_pct} of its budget with {elapsed_pct} of the period gone, from {purchases}. Ahead of pace, " +
            "but a few purchases aren't a trend.",
        "ahead_of_pace.one" to
            "{names} has used {spent_pct} of its budget with {elapsed_pct} of the period gone, from one purchase. Ahead of pace, " +
            "but one purchase isn't a trend.",
        "closest_to_limit" to "Nothing crossed its limit; {names} is closest at {spent_pct}.",
        "all_within" to "Nothing crossed its limit.",
        "overall_plan" to "Overall you've spent {spent} of your {plan} plan, {left} left.",
        "overall_plan.over" to "Overall you've spent {spent}, {over} over your {plan} plan.",
        "fixed_paid" to "Paid this period: {names} ({amount}). Fixed payments are left out of pace.",
        "fixed_due" to "{names} ({amount}) isn't paid yet this period.",
        "fixed_due.dated" to "{names} ({amount}) is due around {day}.",
        "no_limit" to "{names} has no limit set. You've spent {amount} so far.",
        "no_limit.compare" to "{names} has no limit set. You've spent {amount}, against {before} by the same day last period.",
        "no_budgets" to "There are no limits for this period yet.",
        "daily_allowance" to
            "{names} is {net} ahead of its {rate} a day. On {over_days} you went over by {over} in total; the other {under_days} were {under} under.",
        "daily_allowance.split" to
            "{names} is {net} ahead of its allowance ({rate} on weekdays, {weekend_rate} at weekends). On {over_days} you went " +
            "over by {over} in total; the other {under_days} were {under} under.",
        "daily_allowance.run" to
            "{names} is {net} ahead of its {rate} a day. On {over_days} you went over by {over} in total, the longest run " +
            "{run_from} to {run_to}; the other {under_days} were {under} under.",
        "daily_allowance.split_run" to
            "{names} is {net} ahead of its allowance ({rate} on weekdays, {weekend_rate} at weekends). On {over_days} you went " +
            "over by {over} in total, the longest run {run_from} to {run_to}; the other {under_days} were {under} under.",
        "review_waiting" to "{count} entries waiting in To review aren't counted.",
        "review_waiting.one" to "1 entry waiting in To review isn't counted.",
        "year_choice" to "This is {day}. You also have entries on {other}; say the year to see that one.",
    )

    private val HINGLISH = mapOf(
        "total" to "{from} se {to} tak {entries} mein {total} kharch hua.",
        "total.day" to "{day} ko {entries} mein {total} kharch hua.",
        "total.scoped" to "{from} se {to} tak {names} pe {entries} mein {total} kharch hua.",
        "total.scoped_day" to "{day} ko {names} pe {entries} mein {total} kharch hua.",
        "nothing_spent" to "{names} ke alawa {from} se {to} tak kuch kharch nahi hua.",
        "nothing_spent.fixed" to "Fixed payments ke alawa {from} se {to} tak kuch kharch nahi hua.",
        "nothing_spent.plain" to "{from} se {to} tak kuch kharch nahi hua.",
        "nothing_spent.plain_day" to "{day} ko kuch kharch nahi hua.",
        "rank.first" to "Sabse zyada kharch {names} pe hua: {amount}.",
        "rank.nth" to "Number {n} pe {names} hai, {amount}.",
        "rank.first_over" to "{names} apni limit se sabse zyada upar hai, {amount}.",
        "rank.nth_over" to "Limit se upar hone mein number {n} pe {names} hai, {amount} upar.",
        "rank_tie" to "Number {n} pe {names} barabar hain, dono {amount}.",
        "rank_tie.over" to "Limit se upar hone mein number {n} pe {names} barabar hain, har ek {amount} upar.",
        "rank_short" to "Yahan sirf {categories} mein kharch hua hai, isliye number {n} nahi hai.",
        "rank_short.over" to "Sirf {categories} apni limit se upar hain, isliye number {n} nahi hai.",
        "peak_day" to "Sabse zyada kharch {day} ko hua: {entries} mein {amount}.",
        "peak_day_tie" to "{days} ko barabar sabse zyada kharch hua, har din {amount}.",
        "biggest_entry" to "Sabse badi ek entry {day} ko {names} mein {amount} ki thi.",
        "biggest_entry.note" to "Sabse badi ek entry {day} ko {names} mein {amount} ki thi, \"{note}\".",
        "over_limit" to "{names} apne {limit} budget se {over} upar hai.",
        "zero_limit" to "{names} ki limit zero hai, isliye kharch hua poora {amount} upar hai.",
        "fixed_over_plan" to "{names} mein {spent} diya gaya, jo {limit} limit se zyada hai.",
        "over_pace" to "{names} ne apne {limit} budget ka {spent_pct} use kar liya hai, jabki period ka {elapsed_pct} hi beeta hai.",
        "over_pace.cross" to
            "{names} ne apne {limit} budget ka {spent_pct} use kar liya hai, jabki period ka {elapsed_pct} hi beeta hai. Isi " +
            "raftaar se {crossing} ke aaspaas limit paar hogi.",
        "ahead_of_pace" to
            "{names} ne {purchases} se budget ka {spent_pct} use kiya, period ka {elapsed_pct} beeta hai. Pace se aage, par kuch " +
            "kharidari se trend nahi banta.",
        "ahead_of_pace.one" to
            "{names} ne ek kharidari se budget ka {spent_pct} use kiya, period ka {elapsed_pct} beeta hai. Pace se aage, par ek " +
            "kharidari se trend nahi banta.",
        "closest_to_limit" to "Koi limit paar nahi hui; {names} sabse kareeb hai, {spent_pct}.",
        "all_within" to "Koi limit paar nahi hui.",
        "overall_plan" to "Kul milakar {plan} plan mein se {spent} kharch hua, {left} baaki hai.",
        "overall_plan.over" to "Kul milakar {spent} kharch hua, {plan} plan se {over} upar.",
        "fixed_paid" to "Is period mein paid: {names} ({amount}). Fixed payments pace mein nahi gine jaate.",
        "fixed_due" to "{names} ({amount}) is period mein abhi paid nahi hai.",
        "fixed_due.dated" to "{names} ({amount}) {day} ke aaspaas due hai.",
        "no_limit" to "{names} ki koi limit set nahi hai. Abhi tak {amount} kharch hua.",
        "no_limit.compare" to "{names} ki koi limit set nahi hai. Abhi tak {amount} kharch hua, pichhle period mein isi din tak {before} tha.",
        "no_budgets" to "Is period ke liye abhi koi limit nahi hai.",
        "daily_allowance" to
            "{names} apne {rate} roz ke hisaab se {net} aage hai. {over_days} mein kul {over} zyada gaya; baaki {under_days} mein {under} kam rahe.",
        "daily_allowance.split" to
            "{names} apne hisaab ({rate} weekdays pe, {weekend_rate} weekends pe) se {net} aage hai. {over_days} mein kul {over} " +
            "zyada gaya; baaki {under_days} mein {under} kam rahe.",
        "daily_allowance.run" to
            "{names} apne {rate} roz ke hisaab se {net} aage hai. {over_days} mein kul {over} zyada gaya, sabse lamba silsila " +
            "{run_from} se {run_to} tak; baaki {under_days} mein {under} kam rahe.",
        "daily_allowance.split_run" to
            "{names} apne hisaab ({rate} weekdays pe, {weekend_rate} weekends pe) se {net} aage hai. {over_days} mein kul {over} " +
            "zyada gaya, sabse lamba silsila {run_from} se {run_to} tak; baaki {under_days} mein {under} kam rahe.",
        "review_waiting" to "To review mein {count} entries baaki hain, woh gini nahi gayi.",
        "review_waiting.one" to "To review mein 1 entry baaki hai, woh gini nahi gayi.",
        "year_choice" to "Yeh {day} hai. {other} ki entries bhi hain; woh dekhne ke liye saal batayein.",
    )

    private val HI = mapOf(
        "total" to "{from} से {to} तक {entries} में {total} खर्च हुआ।",
        "total.day" to "{day} को {entries} में {total} खर्च हुआ।",
        "total.scoped" to "{from} से {to} तक {names} पर {entries} में {total} खर्च हुआ।",
        "total.scoped_day" to "{day} को {names} पर {entries} में {total} खर्च हुआ।",
        "nothing_spent" to "{names} के अलावा {from} से {to} तक कुछ खर्च नहीं हुआ।",
        "nothing_spent.fixed" to "तय भुगतानों के अलावा {from} से {to} तक कुछ खर्च नहीं हुआ।",
        "nothing_spent.plain" to "{from} से {to} तक कुछ खर्च नहीं हुआ।",
        "nothing_spent.plain_day" to "{day} को कुछ खर्च नहीं हुआ।",
        "rank.first" to "सबसे ज़्यादा खर्च {names} पर हुआ: {amount}।",
        "rank.nth" to "नंबर {n} पर {names} है, {amount}।",
        "rank.first_over" to "{names} अपनी लिमिट से सबसे ज़्यादा ऊपर है, {amount}।",
        "rank.nth_over" to "लिमिट से ऊपर होने में नंबर {n} पर {names} है, {amount} ऊपर।",
        "rank_tie" to "नंबर {n} पर {names} बराबर हैं, हर एक {amount}।",
        "rank_tie.over" to "लिमिट से ऊपर होने में नंबर {n} पर {names} बराबर हैं, हर एक {amount} ऊपर।",
        "rank_short" to "यहाँ सिर्फ़ {categories} में खर्च हुआ है, इसलिए नंबर {n} नहीं है।",
        "rank_short.over" to "सिर्फ़ {categories} में खर्च लिमिट से ऊपर है, इसलिए नंबर {n} नहीं है।",
        "peak_day" to "सबसे ज़्यादा खर्च {day} को हुआ: {entries} में {amount}।",
        "peak_day_tie" to "{days} को बराबर सबसे ज़्यादा खर्च हुआ, हर दिन {amount}।",
        "biggest_entry" to "सबसे बड़ी एक एंट्री {day} को {names} में {amount} की थी।",
        "biggest_entry.note" to "सबसे बड़ी एक एंट्री {day} को {names} में {amount} की थी, \"{note}\"।",
        "over_limit" to "{names} अपने {limit} बजट से {over} ऊपर है।",
        "zero_limit" to "{names} की लिमिट शून्य है, इसलिए खर्च हुआ पूरा {amount} ऊपर है।",
        "fixed_over_plan" to "{names} में {spent} दिया गया, जो {limit} की लिमिट से ज़्यादा है।",
        "over_pace" to "{names} ने अपने {limit} बजट का {spent_pct} इस्तेमाल कर लिया है, जबकि अवधि का {elapsed_pct} ही बीता है।",
        "over_pace.cross" to
            "{names} ने अपने {limit} बजट का {spent_pct} इस्तेमाल कर लिया है, जबकि अवधि का {elapsed_pct} ही बीता है। इसी रफ़्तार से " +
            "{crossing} के आसपास लिमिट पार होगी।",
        "ahead_of_pace" to
            "{names} ने {purchases} से बजट का {spent_pct} इस्तेमाल किया, अवधि का {elapsed_pct} बीता है। रफ़्तार से आगे, पर कुछ " +
            "खरीदारी से रुझान नहीं बनता।",
        "ahead_of_pace.one" to
            "{names} ने एक खरीदारी से बजट का {spent_pct} इस्तेमाल किया, अवधि का {elapsed_pct} बीता है। रफ़्तार से आगे, पर एक " +
            "खरीदारी से रुझान नहीं बनता।",
        "closest_to_limit" to "कोई लिमिट पार नहीं हुई; {names} सबसे क़रीब है, {spent_pct}।",
        "all_within" to "कोई लिमिट पार नहीं हुई।",
        "overall_plan" to "कुल मिलाकर {plan} के प्लान में से {spent} खर्च हुआ, {left} बाकी है।",
        "overall_plan.over" to "कुल मिलाकर {spent} खर्च हुआ, {plan} के प्लान से {over} ऊपर।",
        "fixed_paid" to "इस अवधि में भुगतान हो चुका: {names} ({amount})। तय भुगतान रफ़्तार में नहीं गिने जाते।",
        "fixed_due" to "{names} ({amount}) का भुगतान इस अवधि में अभी नहीं हुआ है।",
        "fixed_due.dated" to "{names} ({amount}) {day} के आसपास देय है।",
        "no_limit" to "{names} की कोई लिमिट तय नहीं है। अब तक {amount} खर्च हुआ।",
        "no_limit.compare" to "{names} की कोई लिमिट तय नहीं है। अब तक {amount} खर्च हुआ, पिछली अवधि में इसी दिन तक {before} था।",
        "no_budgets" to "इस अवधि के लिए अभी कोई लिमिट नहीं है।",
        "daily_allowance" to "{names} अपने {rate} रोज़ के हिसाब से {net} आगे है। {over_days} में कुल {over} ज़्यादा गया; बाकी {under_days} " +
            "में {under} कम रहे।",
        "daily_allowance.split" to
            "{names} अपने हिसाब ({rate} कामकाजी दिनों में, {weekend_rate} सप्ताहांत में) से {net} आगे है। {over_days} में कुल " +
            "{over} ज़्यादा गया; बाकी {under_days} में {under} कम रहे।",
        "daily_allowance.run" to
            "{names} अपने {rate} रोज़ के हिसाब से {net} आगे है। {over_days} में कुल {over} ज़्यादा गया, सबसे लंबा सिलसिला " +
            "{run_from} से {run_to} तक; बाकी {under_days} में {under} कम रहे।",
        "daily_allowance.split_run" to
            "{names} अपने हिसाब ({rate} कामकाजी दिनों में, {weekend_rate} सप्ताहांत में) से {net} आगे है। {over_days} में कुल " +
            "{over} ज़्यादा गया, सबसे लंबा सिलसिला {run_from} से {run_to} तक; बाकी {under_days} में {under} कम रहे।",
        "review_waiting" to "To review में {count} एंट्री बाकी हैं, वे गिनी नहीं गईं।",
        "review_waiting.one" to "To review में 1 एंट्री बाकी है, वह गिनी नहीं गई।",
        "year_choice" to "यह {day} है। {other} की एंट्री भी हैं; वह देखने के लिए साल बताइए।",
    )

    private val TEMPLATES = mapOf(Language.EN to EN, Language.HINGLISH to HINGLISH, Language.HI to HI)

    /** Every template key, for the completeness test. */
    val KEYS: Set<String> get() = EN.keys + DetectorTemplates.KEYS + ForecastTemplates.KEYS + ChoiceTemplates.KEYS
}
