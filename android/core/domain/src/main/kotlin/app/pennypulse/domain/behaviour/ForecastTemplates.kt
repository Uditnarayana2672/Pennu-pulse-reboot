package app.pennypulse.domain.behaviour

import app.pennypulse.domain.ai.Language

/**
 * Sentences of the forecast findings (part E), in each wave-1 language. A what-if or scenario sentence is a head followed by
 * where it leaves the user (still over, back within the plan, or no plan to compare). Nothing tells the user what to do.
 */
object ForecastTemplates {
    fun text(key: String, language: Language): String? = TEMPLATES.getValue(language)[key]

    val KEYS: Set<String> get() = TEMPLATES.getValue(Language.EN).keys

    /** Chart words (LLD 23 §6.4): the line names, the today mark and the note when there is nothing to project. */
    data class ChartWords(
        val title: String,
        val titleScoped: String,
        val spent: String,
        val usual: String,
        val whatIf: String,
        val withChanges: String,
        val plan: String,
        val range: String,
        val today: String,
        val due: String,
        val thin: String,
        val altSpent: String,
        val altUsual: String,
        val altLine: String,
    )

    fun chart(language: Language): ChartWords = when (language) {
        Language.EN -> ChartWords(
            "Where this period is heading", "Where {names} is heading", "Spent", "usual", "what-if", "with changes", "Plan",
            "range", "today", "{names} {amount} due {day}", "Not enough logged days to project the rest", "{amount} spent by {day}",
            "{amount} expected by {day}", "{name}: {amount}",
        )
        Language.HINGLISH -> ChartWords(
            "Yeh period kahan ja raha hai", "{names} kahan ja raha hai", "Kharch", "usual", "what-if", "badlaav ke saath", "Plan",
            "range", "aaj", "{names} {amount}, {day} ko due", "Baaki ka andaza lagane ke liye logged din kam hain",
            "{day} tak {amount} kharch", "{day} tak {amount} ka andaza", "{name}: {amount}",
        )
        Language.HI -> ChartWords(
            "यह अवधि कहाँ जा रही है", "{names} कहाँ जा रहा है", "खर्च", "सामान्य", "अगर ऐसा हो", "बदलाव के साथ", "प्लान",
            "सीमा", "आज", "{names} {amount}, {day} को देय", "बाकी का अंदाज़ा लगाने के लिए दर्ज दिन कम हैं",
            "{day} तक {amount} खर्च", "{day} तक {amount} का अंदाज़ा", "{name}: {amount}",
        )
    }

    private data class Tails(val over: String, val within: String, val open: String)

    private fun standings(key: String, head: String, tails: Tails) =
        mapOf("${key}over" to head + tails.over, "${key}within" to head + tails.within, "${key}open" to head + tails.open)

    private val EN_TAILS = Tails(", still {gap} over.", ", back within {plan}.", ".")
    private val HINGLISH_TAILS = Tails(", tab bhi {gap} upar.", ", {plan} ke andar.", ".")
    private val HI_TAILS = Tails(", तब भी {gap} ऊपर।", ", {plan} के अंदर।", "।")

    private val EN = mapOf(
        "forecast" to "At this pace spending will reach about {total} by {end}.",
        "forecast.over" to "At this pace you'll finish at about {total} by {end}, {over} over your {plan} plan.",
        "forecast.under" to "At this pace you'll finish at about {total} by {end}, {left} under your {plan} plan.",
        "forecast.scoped" to "At this pace {names} will reach about {total} by {end}.",
        "forecast.scoped_over" to "At this pace {names} will reach about {total} by {end}, {over} over its {plan} budget.",
        "forecast.scoped_under" to "At this pace {names} will reach about {total} by {end}, {left} under its {plan} budget.",
        "forecast_thin" to "There aren't enough logged days to project the rest of the period. So far: {actual}.",
        "forecast_thin.bills" to
            "There aren't enough logged days to project the rest of the period. So far: {actual}, with {bills} in payments still due.",
        "forecast_thin.closed" to "That period is over, so there is nothing left to forecast.",
        "forecast_thin.scope" to "A forecast covers the running budget period to date, so there is none for this selection.",
        "habit_exceeds_left" to "{subject} alone are expected to add {remaining}, more than the {left} left.",
        "forecast_category.cross" to "{names} is heading for about {total}, {over} over its {limit} budget, crossing it around {crossing}.",
        "forecast_category" to "{names} is heading for about {total} by {end}, {over} over its {limit} budget.",
        "forecast_overall.over" to "Overall the period is heading for about {total}, {over} over the {plan} plan.",
        "forecast_overall.under" to "Overall the period is still heading under the {plan} plan: about {total}, {left} left.",
        "habit_ahead" to "{subject}: {sofar} so far; if this continues, {remaining} more, {monthend} by {end}.",
        "forecast_due" to "{names} ({amount}) isn't paid yet; it's included.",
        "forecast_due.dated" to "{names} ({amount}) is due around {day}; it's included.",
        "forecast_due.unseen" to "{names} ({amount}), expected around {day}, hasn't shown up yet; it's counted once.",
        "forecast_makeup" to "That is {actual} so far and about {more} more.",
        "forecast_makeup.bills" to "That is {actual} so far, {bills} in payments still due and about {more} more.",
        "forecast_range" to "It could land between {low} and {high}.",
        "excess_rest.habits" to "Habits outside the over-budget categories make up {amount} of the {over} excess.",
        "excess_rest.other" to "Everything else makes up {amount} of the {over} excess.",
        "excess_rest.offset" to "Spending under other limits takes back {amount}, leaving the {over} excess.",
        "per_day" to "That is about {avg} a day over {days} of these.",
        "per_day.weekend" to "That is about {avg} per weekend day, over {days} observed.",
        "per_day.weekday" to "That is about {avg} per weekday, over {days} observed.",
        "weekly.thin" to "There aren't enough logged weeks to compare week by week.",
        "weekly.none_budget" to "None of the last {weeks} weeks was above a week's share of the budget, {typical}.",
        "weekly.none_usual" to "None of the last {weeks} weeks was above your usual week of {typical}.",
        "weekly.one_budget" to
            "Only one of the last {weeks} weeks was above a week's share of the budget ({typical}): {from} to {to}, with {amount}.",
        "weekly.one_usual" to "Only one of the last {weeks} weeks was above your usual week ({typical}): {from} to {to}, with {amount}.",
        "weekly.many_budget" to "{above} of the last {weeks} weeks were above a week's share of the budget, {typical}.",
        "weekly.many_usual" to "{above} of the last {weeks} weeks were above your usual week of {typical}.",
    ) + standings("what_if.less_", "With that change, you'd finish at about {total} instead of {was}, {change} less", EN_TAILS) +
        standings("what_if.extra_", "With that added, you'd finish at about {total} instead of {was}, {change} more", EN_TAILS) +
        standings(
            "scenario_habit.",
            "If {subject} came half as often, you'd save about {half} and finish at {half_total}; without them, {all} and {all_total}",
            EN_TAILS,
        ) +
        standings(
            "scenario_allowance.",
            "If {names} stayed at {rate} a day for the rest of the period, you'd save about {saving} and finish at {total}",
            EN_TAILS,
        ) +
        standings("scenario_combined.habits_", "If those habits all came half as often, you'd save about {saving} and finish at {total}", EN_TAILS) +
        standings(
            "scenario_combined.limits_",
            "If the over-budget categories all kept to their per-day rate, you'd save about {saving} and finish at {total}",
            EN_TAILS,
        ) +
        standings(
            "scenario_combined.both_",
            "If you did both (habits half as often, over-budget categories at their per-day rate), you'd save about {saving} and finish at {total}",
            EN_TAILS,
        )

    private val HINGLISH = mapOf(
        "forecast" to "Isi raftaar se {end} tak kharch lagbhag {total} hoga.",
        "forecast.over" to "Isi raftaar se {end} tak lagbhag {total} hoga, {plan} plan se {over} upar.",
        "forecast.under" to "Isi raftaar se {end} tak lagbhag {total} hoga, {plan} plan se {left} neeche.",
        "forecast.scoped" to "Isi raftaar se {end} tak {names} lagbhag {total} hoga.",
        "forecast.scoped_over" to "Isi raftaar se {end} tak {names} lagbhag {total} hoga, {plan} budget se {over} upar.",
        "forecast.scoped_under" to "Isi raftaar se {end} tak {names} lagbhag {total} hoga, {plan} budget se {left} neeche.",
        "forecast_thin" to "Baaki period ka andaza lagane ke liye logged din kam hain. Abhi tak: {actual}.",
        "forecast_thin.bills" to "Baaki period ka andaza lagane ke liye logged din kam hain. Abhi tak: {actual}, aur {bills} ke payments due hain.",
        "forecast_thin.closed" to "Woh period khatam ho chuka hai, isliye aage ka andaza nahi hai.",
        "forecast_thin.scope" to "Andaza sirf chal rahe budget period ka aaj tak se banta hai, is selection ka nahi.",
        "habit_exceeds_left" to "Sirf {subject} se {remaining} aur jud sakte hain, jo bache hue {left} se zyada hai.",
        "forecast_category.cross" to "{names} lagbhag {total} ki taraf hai, {limit} budget se {over} upar; {crossing} ke aaspaas limit paar hogi.",
        "forecast_category" to "{end} tak {names} lagbhag {total} ki taraf hai, {limit} budget se {over} upar.",
        "forecast_overall.over" to "Kul milakar period lagbhag {total} ki taraf hai, {plan} plan se {over} upar.",
        "forecast_overall.under" to "Kul milakar period abhi bhi {plan} plan ke andar hai: lagbhag {total}, {left} baaki.",
        "habit_ahead" to "{subject}: abhi tak {sofar}, aur aise hi chala to {remaining} aur, {end} tak {monthend}.",
        "forecast_due" to "{names} ({amount}) abhi paid nahi hai; ise joda gaya hai.",
        "forecast_due.dated" to "{names} ({amount}) {day} ke aaspaas due hai; ise joda gaya hai.",
        "forecast_due.unseen" to "{names} ({amount}) {day} ke aaspaas aana tha, abhi nahi dikha; ise ek baar gina hai.",
        "forecast_makeup" to "Isme abhi tak ke {actual} aur lagbhag {more} aur hain.",
        "forecast_makeup.bills" to "Isme abhi tak ke {actual}, {bills} ke due payments aur lagbhag {more} aur hain.",
        "forecast_range" to "Yeh {low} se {high} ke beech reh sakta hai.",
        "excess_rest.habits" to "{over} extra mein se {amount} un aadaton ka hai jo limit se upar wali categories ke bahar hain.",
        "excess_rest.other" to "{over} extra mein se {amount} baaki sab ka hai.",
        "excess_rest.offset" to "Doosri limits ke andar raha kharch {amount} wapas kaat deta hai, to extra {over} bachta hai.",
        "per_day" to "Yeh {days} par lagbhag {avg} roz hai.",
        "per_day.weekend" to "Yeh weekend ke ek din par lagbhag {avg} hai, {days} dekhe gaye.",
        "per_day.weekday" to "Yeh har weekday lagbhag {avg} hai, {days} dekhe gaye.",
        "weekly.thin" to "Hafte-dar-hafte compare karne ke liye logged hafte kam hain.",
        "weekly.none_budget" to "Pichhle {weeks} hafton mein koi bhi budget ke hafte wale hisse {typical} se upar nahi tha.",
        "weekly.none_usual" to "Pichhle {weeks} hafton mein koi bhi aapke aam hafte {typical} se upar nahi tha.",
        "weekly.one_budget" to
            "Pichhle {weeks} hafton mein sirf ek budget ke hafte wale hisse ({typical}) se upar tha: {from} se {to}, {amount}.",
        "weekly.one_usual" to "Pichhle {weeks} hafton mein sirf ek aapke aam hafte ({typical}) se upar tha: {from} se {to}, {amount}.",
        "weekly.many_budget" to "Pichhle {weeks} hafton mein se {above} budget ke hafte wale hisse {typical} se upar the.",
        "weekly.many_usual" to "Pichhle {weeks} hafton mein se {above} aapke aam hafte {typical} se upar the.",
    ) + standings("what_if.less_", "Is badlaav ke saath {was} ki jagah lagbhag {total} hoga, {change} kam", HINGLISH_TAILS) +
        standings("what_if.extra_", "Yeh jodne par {was} ki jagah lagbhag {total} hoga, {change} zyada", HINGLISH_TAILS) +
        standings(
            "scenario_habit.",
            "Agar {subject} aadhi baar hon to lagbhag {half} bachenge aur total {half_total} hoga; bilkul na hon to {all} aur {all_total}",
            HINGLISH_TAILS,
        ) +
        standings(
            "scenario_allowance.",
            "Agar baaki period {names} {rate} roz par rahe to lagbhag {saving} bachenge aur total {total} hoga",
            HINGLISH_TAILS,
        ) +
        standings("scenario_combined.habits_", "Agar woh sab aadatein aadhi baar hon to lagbhag {saving} bachenge aur total {total} hoga", HINGLISH_TAILS) +
        standings(
            "scenario_combined.limits_",
            "Agar limit se upar wali sab categories apne roz ke hisaab par rahein to lagbhag {saving} bachenge aur total {total} hoga",
            HINGLISH_TAILS,
        ) +
        standings(
            "scenario_combined.both_",
            "Dono ke saath (aadatein aadhi baar, upar wali categories roz ke hisaab par) lagbhag {saving} bachenge aur total {total} hoga",
            HINGLISH_TAILS,
        )

    private val HI = mapOf(
        "forecast" to "इसी रफ़्तार से {end} तक खर्च लगभग {total} होगा।",
        "forecast.over" to "इसी रफ़्तार से {end} तक लगभग {total} होगा, {plan} के प्लान से {over} ऊपर।",
        "forecast.under" to "इसी रफ़्तार से {end} तक लगभग {total} होगा, {plan} के प्लान से {left} नीचे।",
        "forecast.scoped" to "इसी रफ़्तार से {end} तक {names} लगभग {total} होगा।",
        "forecast.scoped_over" to "इसी रफ़्तार से {end} तक {names} लगभग {total} होगा, {plan} के बजट से {over} ऊपर।",
        "forecast.scoped_under" to "इसी रफ़्तार से {end} तक {names} लगभग {total} होगा, {plan} के बजट से {left} नीचे।",
        "forecast_thin" to "बाकी अवधि का अंदाज़ा लगाने के लिए दर्ज दिन कम हैं। अब तक: {actual}।",
        "forecast_thin.bills" to "बाकी अवधि का अंदाज़ा लगाने के लिए दर्ज दिन कम हैं। अब तक: {actual}, और {bills} के भुगतान बाकी हैं।",
        "forecast_thin.closed" to "वह अवधि ख़त्म हो चुकी है, इसलिए आगे का अंदाज़ा नहीं है।",
        "forecast_thin.scope" to "अंदाज़ा सिर्फ़ चालू बजट अवधि का आज तक से बनता है, इस चयन का नहीं।",
        "habit_exceeds_left" to "सिर्फ़ {subject} से {remaining} और जुड़ सकते हैं, जो बचे हुए {left} से ज़्यादा है।",
        "forecast_category.cross" to "{names} लगभग {total} की ओर है, {limit} के बजट से {over} ऊपर; {crossing} के आसपास लिमिट पार होगी।",
        "forecast_category" to "{end} तक {names} लगभग {total} की ओर है, {limit} के बजट से {over} ऊपर।",
        "forecast_overall.over" to "कुल मिलाकर अवधि लगभग {total} की ओर है, {plan} के प्लान से {over} ऊपर।",
        "forecast_overall.under" to "कुल मिलाकर अवधि अब भी {plan} के प्लान के अंदर है: लगभग {total}, {left} बाकी।",
        "habit_ahead" to "{subject}: अब तक {sofar}, और ऐसे ही चला तो {remaining} और, {end} तक {monthend}।",
        "forecast_due" to "{names} ({amount}) का भुगतान अभी नहीं हुआ; इसे जोड़ा गया है।",
        "forecast_due.dated" to "{names} ({amount}) {day} के आसपास देय है; इसे जोड़ा गया है।",
        "forecast_due.unseen" to "{names} ({amount}) {day} के आसपास आना था, अभी नहीं दिखा; इसे एक बार गिना है।",
        "forecast_makeup" to "इसमें अब तक के {actual} और लगभग {more} और हैं।",
        "forecast_makeup.bills" to "इसमें अब तक के {actual}, {bills} के बाकी भुगतान और लगभग {more} और हैं।",
        "forecast_range" to "यह {low} से {high} के बीच रह सकता है।",
        "excess_rest.habits" to "{over} की अधिकता में से {amount} उन आदतों का है जो लिमिट से ऊपर वाली श्रेणियों के बाहर हैं।",
        "excess_rest.other" to "{over} की अधिकता में से {amount} बाकी सब का है।",
        "excess_rest.offset" to "दूसरी लिमिटों के अंदर रहा खर्च {amount} वापस घटाता है, तो अधिकता {over} बचती है।",
        "per_day" to "यह {days} पर लगभग {avg} रोज़ है।",
        "per_day.weekend" to "यह सप्ताहांत के एक दिन पर लगभग {avg} है, {days} देखे गए।",
        "per_day.weekday" to "यह हर कामकाजी दिन लगभग {avg} है, {days} देखे गए।",
        "weekly.thin" to "हफ़्ते-दर-हफ़्ते तुलना के लिए दर्ज हफ़्ते कम हैं।",
        "weekly.none_budget" to "पिछले {weeks} हफ़्तों में कोई भी बजट के साप्ताहिक हिस्से {typical} से ऊपर नहीं था।",
        "weekly.none_usual" to "पिछले {weeks} हफ़्तों में कोई भी आपके आम हफ़्ते {typical} से ऊपर नहीं था।",
        "weekly.one_budget" to "पिछले {weeks} हफ़्तों में सिर्फ़ एक बजट के साप्ताहिक हिस्से ({typical}) से ऊपर था: {from} से {to}, {amount}।",
        "weekly.one_usual" to "पिछले {weeks} हफ़्तों में सिर्फ़ एक आपके आम हफ़्ते ({typical}) से ऊपर था: {from} से {to}, {amount}।",
        "weekly.many_budget" to "पिछले {weeks} हफ़्तों में से {above} बजट के साप्ताहिक हिस्से {typical} से ऊपर थे।",
        "weekly.many_usual" to "पिछले {weeks} हफ़्तों में से {above} आपके आम हफ़्ते {typical} से ऊपर थे।",
    ) + standings("what_if.less_", "इस बदलाव के साथ {was} की जगह लगभग {total} होगा, {change} कम", HI_TAILS) +
        standings("what_if.extra_", "यह जोड़ने पर {was} की जगह लगभग {total} होगा, {change} ज़्यादा", HI_TAILS) +
        standings(
            "scenario_habit.",
            "अगर {subject} आधी बार हों तो लगभग {half} बचेंगे और कुल {half_total} होगा; बिल्कुल न हों तो {all} और {all_total}",
            HI_TAILS,
        ) +
        standings("scenario_allowance.", "अगर बाकी अवधि {names} {rate} रोज़ पर रहे तो लगभग {saving} बचेंगे और कुल {total} होगा", HI_TAILS) +
        standings("scenario_combined.habits_", "अगर वे सब आदतें आधी बार हों तो लगभग {saving} बचेंगे और कुल {total} होगा", HI_TAILS) +
        standings(
            "scenario_combined.limits_",
            "अगर लिमिट से ऊपर वाली सब श्रेणियाँ अपने रोज़ के हिसाब पर रहें तो लगभग {saving} बचेंगे और कुल {total} होगा",
            HI_TAILS,
        ) +
        standings(
            "scenario_combined.both_",
            "दोनों के साथ (आदतें आधी बार, ऊपर वाली श्रेणियाँ रोज़ के हिसाब पर) लगभग {saving} बचेंगे और कुल {total} होगा",
            HI_TAILS,
        )

    private val TEMPLATES = mapOf(Language.EN to EN, Language.HINGLISH to HINGLISH, Language.HI to HI)
}
