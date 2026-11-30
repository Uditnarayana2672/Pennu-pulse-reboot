package app.pennypulse.domain.behaviour

import app.pennypulse.domain.ai.Language

/**
 * Sentences of the pattern and change findings (part D), in each wave-1 language. They say only what the finding allows (§5.10):
 * no place, purpose, item or reason unless it is the user's own quoted words, and no order of events without usable times.
 */
internal object DetectorTemplates {
    fun text(key: String, language: Language): String? = TEMPLATES.getValue(language)[key]

    val KEYS: Set<String> get() = EN.keys

    fun comparable(dayType: DayType, language: Language): String = when (dayType) {
        DayType.WEEKDAYS -> mapOf(Language.EN to "weekdays", Language.HINGLISH to "weekdays", Language.HI to "कामकाजी दिन")
        DayType.WEEKENDS -> mapOf(Language.EN to "weekend days", Language.HINGLISH to "weekend days", Language.HI to "वीकेंड के दिन")
        DayType.ANY -> mapOf(Language.EN to "days", Language.HINGLISH to "din", Language.HI to "दिन")
    }.getValue(language)

    /** A routine's name (§5.3): the user's words, a part of the day, or similar amounts. */
    fun subject(key: RoutineKey, language: Language): String = when (key) {
        is RoutineKey.Words -> mapOf(
            Language.EN to "your \"{note}\" payments",
            Language.HINGLISH to "aapke \"{note}\" payments",
            Language.HI to "आपके \"{note}\" भुगतान",
        ).getValue(language)
        is RoutineKey.Part -> daypart(key.daypart, language)
        RoutineKey.Amounts -> mapOf(
            Language.EN to "similar-sized {category} payments",
            Language.HINGLISH to "ek jaisi rakam ke {category} payments",
            Language.HI to "एक जैसी रकम वाले {category} भुगतान",
        ).getValue(language)
    }

    private fun daypart(part: Daypart, language: Language): String {
        val (en, hinglish, hi) = when (part) {
            Daypart.MORNING -> Triple("in the morning", "subah ke", "सुबह के")
            Daypart.LUNCH -> Triple("around lunchtime", "dopahar ke khaane ke samay ke", "दोपहर के खाने के समय के")
            Daypart.AFTERNOON -> Triple("in the afternoon", "dopahar ke", "दोपहर के")
            Daypart.EVENING -> Triple("in the evening", "shaam ke", "शाम के")
            Daypart.DINNER -> Triple("around dinner", "raat ke khaane ke samay ke", "रात के खाने के समय के")
            Daypart.NIGHT -> Triple("at night", "raat ke", "रात के")
        }
        return when (language) {
            Language.EN -> "{category} payments $en"
            Language.HINGLISH -> "$hinglish {category} payments"
            Language.HI -> "$hi {category} भुगतान"
        }
    }

    private val EN = mapOf(
        "change_total.more" to "You spent {now}, against {before} in the comparable days before: {delta} more.",
        "change_total.less" to "You spent {now}, against {before} in the comparable days before: {delta} less.",
        "change_total.same" to "You spent {now}, the same as in the comparable days before ({before}, {delta} apart).",
        "change_total.usual_more" to "You spent {now}, against your usual {before}: {delta} more.",
        "change_total.usual_less" to "You spent {now}, against your usual {before}: {delta} less.",
        "change_total.usual_same" to "You spent {now}, the same as your usual {before} ({delta} apart).",
        "change_too_little" to "There's too little logged before this to compare.",
        "change_commitment" to "Fixed payments in {names} account for {change} of the change.",
        "change_occasion" to "One-off spending in {names} accounts for {change} of the change.",
        "change_routine" to "{subject} changed by {change}.",
        "change_routine.split" to "{subject} changed by {change}: {frequency} from how often and {price} from the amount each time.",
        "change_new" to "{subject} are new compared with before: {change}.",
        "change_residual.split" to
            "Other spending changed by {change}: a purchase on {days_now} against {days_before} before, {frequency} from how often " +
            "and {price} from the amount per day.",
        "change_residual.unclear" to "{change} of the change has no clear single cause.",
        "occasion" to "On {day}, {amount} in {names} stood out from your usual days, {share} of its spending here; the rest was {rest}.",
        "occasion.note" to
            "On {day}, {amount} in {names} (\"{note}\") stood out from your usual days, {share} of its spending here; the rest was {rest}.",
        "same_day" to "On the same day you also logged {amount} in {names}.",
        "same_day.note" to "On the same day you also logged {amount} in {names}, \"{note}\".",
        "sequence" to "After a {amount} payment in {names}, you logged {main} on {day}.",
        "sequence.note" to "After a {amount} \"{note}\" payment in {names}, you logged {main} on {day}.",
        "note_link" to "Your own notes link the {amount} payment in {names} with the {main} one on {day}.",
        "note_link.note" to "Your own notes link the {amount} \"{note}\" payment in {names} with the {main} one on {day}.",
        "similar_occasions" to "Your earlier stand-out days of this kind ({periods}) ranged from {low} to {high}.",
        "similar_occasions.above" to
            "Your earlier stand-out days of this kind ({periods}) ranged from {low} to {high}; this one was {above} above the highest.",
        "cluster" to "From {from} to {to}, {names} together ran {amount} above their usual days.",
        "routine" to "{subject}: usually {typical}, on {matched} of {observed} observed {daykind}, {sofar} in the last four weeks.",
        "routine.timed" to
            "{subject}: usually {typical} between {earliest} and {latest}, on {matched} of {observed} observed {daykind}, " +
            "{sofar} in the last four weeks.",
        "routine.partial" to
            "{subject}: usually {typical} between {earliest} and {latest} ({timed} of {payments} have a time), on {matched} of " +
            "{observed} observed {daykind}, {sofar} in the last four weeks.",
        "routine.every" to "{subject}: usually {typical}, on every observed one of {observed} {daykind} ({matched}), {sofar} in four weeks.",
        "routine.every_timed" to
            "{subject}: usually {typical} between {earliest} and {latest}, on every observed one of {observed} {daykind} ({matched}), " +
            "{sofar} in four weeks.",
        "routine.every_partial" to
            "{subject}: usually {typical} between {earliest} and {latest} ({timed} of {payments} have a time), on every observed one " +
            "of {observed} {daykind} ({matched}), {sofar} in four weeks.",
        "routine_dormant" to "{subject} haven't appeared in your last two observed weeks (on {days} earlier, last on {last}).",
        "burst" to "{subject}: {payments} on {days}, {amount}. Too few days to call it a habit.",
        "add_on" to
            "{subject}: {payments} over {days}, {total}. A smaller payment of about {small} came with the {anchor} one on {paired} of " +
            "{anchor_days}.",
        "add_on.after" to
            "{subject}: {payments} over {days}, {total}. A smaller payment of about {small} came after the {anchor} one on {paired} of " +
            "{anchor_days}.",
        "small_leak" to "{subject} are small but steady: {sofar} so far this period, usually {typical}, on {matched} of {observed} observed {daykind}.",
        "small_leaks_together" to "Together these {count} small habits come to {sofar} so far this period.",
        "small_leak.forecast" to
            "{subject} are small but steady: {sofar} so far, usually {typical}, on {matched} of {observed} " +
            "observed {daykind}. If it continues, {remaining} more, {monthend} by {end}.",
        "small_leaks_together.forecast" to "Together these {count} small habits come to " +
            "{sofar} so far, {remaining} more if they continue, {monthend} by {end}.",
        "small_leaks_together.budget" to
            "Together these {count} small habits come to {sofar} so far, {remaining} more if " +
            "they continue, {monthend} by {end}: {share} of your {names} budget.",
        "category_drift" to "{names} rose each of your last {periods}, from {first} to {last}.",
        "price_drift" to "{subject} usually cost {before} last period and {now} now.",
        "payday" to "In {periods}, you spent more per day in the {days} days from payday than on average.",
        "late_night" to "{subject} usually come late at night.",
        "period_start" to "In {periods}, a large part of your non-fixed spending came in the first {days} days.",
        "duplicate" to "Two entries of {amount} on {day} were saved within {minutes} minutes of each other. Check one isn't a duplicate.",
        "batch_logging" to "Most of these entries were saved in batches, so their times aren't used.",
        "thin_data" to "Only {logged} of the last {days} have entries: too little to say anything about habits.",
        "no_patterns" to "No repeating habit stands out in your last four weeks.",
        "repayment_candidate" to "{back} came in on {came}. Was it for the {main} payment on {day}?",
    )

    private val HINGLISH = mapOf(
        "change_total.more" to "{now} kharch hua, pichhle utne hi dinon ke {before} se {delta} zyada.",
        "change_total.less" to "{now} kharch hua, pichhle utne hi dinon ke {before} se {delta} kam.",
        "change_total.same" to "{now} kharch hua, pichhle utne hi dinon ({before}) jitna ({delta} ka fark).",
        "change_total.usual_more" to "{now} kharch hua, aapke aam {before} se {delta} zyada.",
        "change_total.usual_less" to "{now} kharch hua, aapke aam {before} se {delta} kam.",
        "change_total.usual_same" to "{now} kharch hua, aapke aam {before} jitna ({delta} ka fark).",
        "change_too_little" to "Compare karne ke liye isse pehle bahut kam log hua hai.",
        "change_commitment" to "Badlaav mein {change} {names} ke fixed payments se hai.",
        "change_occasion" to "Badlaav mein {change} {names} ke ek-baar wale kharch se hai.",
        "change_routine" to "{subject} mein {change} ka badlaav hua.",
        "change_routine.split" to "{subject} mein {change} ka badlaav: {frequency} kitni baar se aur {price} har baar ki rakam se.",
        "change_new" to "{subject} pehle ke mukable naye hain: {change}.",
        "change_residual.split" to
            "Baaki kharch mein {change} ka badlaav: {days_now} kharidari wale, pehle {days_before} the; {frequency} kitni baar se " +
            "aur {price} roz ki rakam se.",
        "change_residual.unclear" to "Badlaav ke {change} ki koi ek saaf wajah nahi hai.",
        "occasion" to "{day} ko {names} mein {amount} aapke aam dinon se alag tha, yahan uske kharch ka {share}; baaki {rest} tha.",
        "occasion.note" to
            "{day} ko {names} mein {amount} (\"{note}\") aapke aam dinon se alag tha, yahan uske kharch ka {share}; baaki {rest} tha.",
        "same_day" to "Usi din aapne {names} mein {amount} bhi log kiya.",
        "same_day.note" to "Usi din aapne {names} mein {amount} bhi log kiya, \"{note}\".",
        "sequence" to "{names} mein {amount} ke baad aapne {day} ko {main} log kiya.",
        "sequence.note" to "{names} mein {amount} \"{note}\" ke baad aapne {day} ko {main} log kiya.",
        "note_link" to "Aapke apne notes {names} ke {amount} ko {day} ke {main} se jodte hain.",
        "note_link.note" to "Aapke apne notes {names} ke {amount} \"{note}\" ko {day} ke {main} se jodte hain.",
        "similar_occasions" to "Is tarah ke aapke pehle ke alag dino ({periods}) mein kharch {low} se {high} tak tha.",
        "similar_occasions.above" to
            "Is tarah ke aapke pehle ke alag dino ({periods}) mein kharch {low} se {high} tak tha; yeh sabse oonche se {above} upar tha.",
        "cluster" to "{from} se {to} tak {names} milkar apne aam dinon se {amount} upar rahe.",
        "routine" to "{subject}: aam taur pe {typical}, {observed} dekhe gaye {daykind} mein se {matched} par, pichhle chaar hafton mein {sofar}.",
        "routine.timed" to
            "{subject}: aam taur pe {typical}, {earliest} se {latest} ke beech, {observed} dekhe gaye {daykind} mein se {matched} par, " +
            "pichhle chaar hafton mein {sofar}.",
        "routine.partial" to
            "{subject}: aam taur pe {typical}, {earliest} se {latest} ke beech ({payments} mein se {timed} ka time pata hai), " +
            "{observed} dekhe gaye {daykind} mein se {matched} par, pichhle chaar hafton mein {sofar}.",
        "routine.every" to "{subject}: aam taur pe {typical}, har dekhe gaye {daykind} par ({observed} mein se {matched}), chaar hafton mein {sofar}.",
        "routine.every_timed" to
            "{subject}: aam taur pe {typical}, {earliest} se {latest} ke beech, har dekhe gaye {daykind} par ({observed} mein se " +
            "{matched}), chaar hafton mein {sofar}.",
        "routine.every_partial" to
            "{subject}: aam taur pe {typical}, {earliest} se {latest} ke beech ({payments} mein se {timed} ka time pata hai), har dekhe " +
            "gaye {daykind} par ({observed} mein se {matched}), chaar hafton mein {sofar}.",
        "routine_dormant" to "{subject} pichhle do dekhe gaye hafton mein nahi dikhe (pehle {days} par the, aakhri baar {last}).",
        "burst" to "{subject}: {days} mein {payments}, {amount}. Ise aadat kehne ke liye din bahut kam hain.",
        "add_on" to
            "{subject}: {days} mein {payments}, {total}. {anchor_days} mein se {paired} par {anchor} wale ke saath lagbhag {small} " +
            "ka chhota payment bhi aaya.",
        "add_on.after" to
            "{subject}: {days} mein {payments}, {total}. {anchor_days} mein se {paired} par {anchor} wale ke baad lagbhag {small} " +
            "ka chhota payment aaya.",
        "small_leak" to
            "{subject} chhote par lagataar hain: is period mein abhi tak {sofar}, aam taur pe {typical}, {observed} dekhe gaye {daykind} " +
            "mein se {matched} par.",
        "small_leaks_together" to "Yeh {count} chhoti aadatein milkar is period mein abhi tak {sofar} hain.",
        "small_leak.forecast" to
            "{subject} chhote par lagataar hain: abhi tak {sofar}, aam taur par {typical}, {observed} dekhe gaye " +
            "{daykind} mein se {matched}. Aise hi chala to {remaining} aur, {end} tak {monthend}.",
        "small_leaks_together.forecast" to "Yeh {count} chhoti aadatein milkar abhi tak {sofar} hain; chalti rahin to {remaining} aur, {end} tak {monthend}.",
        "small_leaks_together.budget" to
            "Yeh {count} chhoti aadatein milkar abhi tak {sofar} hain; chalti rahin to {remaining} aur, {end} tak {monthend}: aapke {names} budget ka {share}.",
        "category_drift" to "{names} pichhle {periods} mein har baar badha, {first} se {last} tak.",
        "price_drift" to "{subject} pichhle period mein aam taur pe {before} ke the, ab {now} ke hain.",
        "payday" to "{periods} mein payday se {days} dinon mein roz ka kharch aam se zyada tha.",
        "late_night" to "{subject} aam taur pe der raat hote hain.",
        "period_start" to "{periods} mein bina-fixed kharch ka bada hissa pehle {days} dinon mein aaya.",
        "duplicate" to "{day} ko {amount} ki do entries {minutes} minute ke andar save hui. Dekh lein koi do baar to nahi.",
        "batch_logging" to "Zyadatar entries ek saath save hui thi, isliye unka time istemaal nahi hota.",
        "thin_data" to "Pichhle {days} din mein sirf {logged} par entries hain: aadaton ke baare mein kehne ke liye yeh bahut kam hai.",
        "no_patterns" to "Pichhle chaar hafton mein koi dohrane wali aadat nazar nahi aati.",
        "repayment_candidate" to "{came} ko {back} aaya. Kya yeh {day} wale {main} payment ke liye tha?",
    )

    private val HI = mapOf(
        "change_total.more" to "{now} खर्च हुआ, पिछले उतने ही दिनों के {before} से {delta} ज़्यादा।",
        "change_total.less" to "{now} खर्च हुआ, पिछले उतने ही दिनों के {before} से {delta} कम।",
        "change_total.same" to "{now} खर्च हुआ, पिछले उतने ही दिनों ({before}) जितना ({delta} का अंतर)।",
        "change_total.usual_more" to "{now} खर्च हुआ, आपके आम {before} से {delta} ज़्यादा।",
        "change_total.usual_less" to "{now} खर्च हुआ, आपके आम {before} से {delta} कम।",
        "change_total.usual_same" to "{now} खर्च हुआ, आपके आम {before} जितना ({delta} का अंतर)।",
        "change_too_little" to "तुलना करने के लिए इससे पहले बहुत कम दर्ज हुआ है।",
        "change_commitment" to "बदलाव में {change} {names} के तय भुगतानों से है।",
        "change_occasion" to "बदलाव में {change} {names} के एक-बार वाले खर्च से है।",
        "change_routine" to "{subject} में {change} का बदलाव हुआ।",
        "change_routine.split" to "{subject} में {change} का बदलाव: {frequency} कितनी बार से और {price} हर बार की रकम से।",
        "change_new" to "{subject} पहले के मुकाबले नए हैं: {change}।",
        "change_residual.split" to
            "बाकी खर्च में {change} का बदलाव: खरीदारी वाले {days_now}, पहले {days_before} थे; {frequency} कितनी बार से और {price} " +
            "रोज़ की रकम से।",
        "change_residual.unclear" to "बदलाव के {change} की कोई एक साफ़ वजह नहीं है।",
        "occasion" to "{day} को {names} में {amount} आपके आम दिनों से अलग था, यहाँ उसके खर्च का {share}; बाकी {rest} था।",
        "occasion.note" to "{day} को {names} में {amount} (\"{note}\") आपके आम दिनों से अलग था, यहाँ उसके खर्च का {share}; बाकी {rest} था।",
        "same_day" to "उसी दिन आपने {names} में {amount} भी दर्ज किया।",
        "same_day.note" to "उसी दिन आपने {names} में {amount} भी दर्ज किया, \"{note}\"।",
        "sequence" to "{names} में {amount} के बाद आपने {day} को {main} दर्ज किया।",
        "sequence.note" to "{names} में {amount} \"{note}\" के बाद आपने {day} को {main} दर्ज किया।",
        "note_link" to "आपके अपने नोट {names} के {amount} को {day} के {main} से जोड़ते हैं।",
        "note_link.note" to "आपके अपने नोट {names} के {amount} \"{note}\" को {day} के {main} से जोड़ते हैं।",
        "similar_occasions" to "इस तरह के आपके पहले के अलग दिनों ({periods}) में खर्च {low} से {high} तक था।",
        "similar_occasions.above" to
            "इस तरह के आपके पहले के अलग दिनों ({periods}) में खर्च {low} से {high} तक था; यह सबसे ऊँचे से {above} ऊपर था।",
        "cluster" to "{from} से {to} तक {names} मिलकर अपने आम दिनों से {amount} ऊपर रहे।",
        "routine" to "{subject}: आम तौर पर {typical}, {observed} देखे गए {daykind} में से {matched} पर, पिछले चार हफ़्तों में {sofar}।",
        "routine.timed" to
            "{subject}: आम तौर पर {typical}, {earliest} से {latest} के बीच, {observed} देखे गए {daykind} में से {matched} पर, पिछले " +
            "चार हफ़्तों में {sofar}।",
        "routine.partial" to
            "{subject}: आम तौर पर {typical}, {earliest} से {latest} के बीच ({payments} में से {timed} का समय पता है), {observed} देखे गए " +
            "{daykind} में से {matched} पर, पिछले चार हफ़्तों में {sofar}।",
        "routine.every" to "{subject}: आम तौर पर {typical}, हर देखे गए {daykind} पर ({observed} में से {matched}), चार हफ़्तों में {sofar}।",
        "routine.every_timed" to
            "{subject}: आम तौर पर {typical}, {earliest} से {latest} के बीच, हर देखे गए {daykind} पर ({observed} में से {matched}), " +
            "चार हफ़्तों में {sofar}।",
        "routine.every_partial" to
            "{subject}: आम तौर पर {typical}, {earliest} से {latest} के बीच ({payments} में से {timed} का समय पता है), हर देखे गए " +
            "{daykind} पर ({observed} में से {matched}), चार हफ़्तों में {sofar}।",
        "routine_dormant" to "{subject} पिछले दो देखे गए हफ़्तों में नहीं दिखे (पहले {days} पर थे, आख़िरी बार {last})।",
        "burst" to "{subject}: {days} में {payments}, {amount}। इसे आदत कहने के लिए दिन बहुत कम हैं।",
        "add_on" to
            "{subject}: {days} में {payments}, {total}। {anchor_days} में से {paired} पर {anchor} वाले के साथ लगभग {small} का छोटा " +
            "भुगतान भी आया।",
        "add_on.after" to
            "{subject}: {days} में {payments}, {total}। {anchor_days} में से {paired} पर {anchor} वाले के बाद लगभग {small} का छोटा " +
            "भुगतान आया।",
        "small_leak" to
            "{subject} छोटे पर लगातार हैं: इस अवधि में अब तक {sofar}, आम तौर पर {typical}, {observed} देखे गए {daykind} में से " +
            "{matched} पर।",
        "small_leaks_together" to "ये {count} छोटी आदतें मिलकर इस अवधि में अब तक {sofar} हैं।",
        "small_leak.forecast" to
            "{subject} छोटे पर लगातार हैं: अब तक {sofar}, आम तौर पर {typical}, {observed} देखे गए " +
            "{daykind} में से {matched}। ऐसे ही चला तो {remaining} और, {end} तक {monthend}।",
        "small_leaks_together.forecast" to "ये {count} छोटी आदतें मिलकर अब तक {sofar} हैं; चलती रहीं तो {remaining} और, {end} तक {monthend}।",
        "small_leaks_together.budget" to
            "ये {count} छोटी आदतें मिलकर अब तक {sofar} हैं; चलती रहीं तो {remaining} और, {end} तक {monthend}: आपके {names} बजट का {share}।",
        "category_drift" to "{names} पिछली {periods} में हर बार बढ़ा, {first} से {last} तक।",
        "price_drift" to "{subject} पिछली अवधि में आम तौर पर {before} के थे, अब {now} के हैं।",
        "payday" to "{periods} में वेतन वाले दिन से {days} दिनों में रोज़ का खर्च औसत से ज़्यादा था।",
        "late_night" to "{subject} आम तौर पर देर रात होते हैं।",
        "period_start" to "{periods} में बिना-तय खर्च का बड़ा हिस्सा पहले {days} दिनों में आया।",
        "duplicate" to "{day} को {amount} की दो एंट्री {minutes} मिनट के अंदर सेव हुईं। देख लें कहीं एक दोबारा तो नहीं।",
        "batch_logging" to "ज़्यादातर एंट्री एक साथ सेव हुई थीं, इसलिए उनका समय इस्तेमाल नहीं होता।",
        "thin_data" to "पिछले {days} दिनों में सिर्फ़ {logged} पर एंट्री हैं: आदतों के बारे में कहने के लिए यह बहुत कम है।",
        "no_patterns" to "पिछले चार हफ़्तों में कोई दोहराने वाली आदत नहीं दिखती।",
        "repayment_candidate" to "{came} को {back} आया। क्या यह {day} वाले {main} भुगतान के लिए था?",
    )

    private val TEMPLATES = mapOf(Language.EN to EN, Language.HINGLISH to HINGLISH, Language.HI to HI)
}
