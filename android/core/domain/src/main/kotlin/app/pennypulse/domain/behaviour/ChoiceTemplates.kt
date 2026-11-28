package app.pennypulse.domain.behaviour

import app.pennypulse.domain.ai.Language

/** Sentences of the "what can I do?" findings (part G), in each wave-1 language. "If…", never "you should" (§6.5, §7.3). */
internal object ChoiceTemplates {
    fun text(key: String, language: Language): String? = TEMPLATES.getValue(language)[key]

    val KEYS: Set<String> get() = EN.keys

    private val EN = mapOf(
        "cut_option" to "If {subject} came half as often for the rest of the period, you'd save about {half}; with none, about {all}.",
        "cut_closes" to "With none of those for the rest of the period, the {gap} you're heading over would be covered.",
        "cut_gap" to "Even with none of those, about {left} of the {gap} you're heading over would remain.",
        "cut_none" to "I don't see a habit to suggest changing: what repeats is fixed or something you keep.",
        "cut_none.over" to "I don't see a habit to suggest changing for the {gap} you're heading over: what repeats is fixed or something you keep.",
    )

    private val HINGLISH = mapOf(
        "cut_option" to "Agar baaki period mein {subject} aadhi baar hon to lagbhag {half} bachenge; bilkul na hon to lagbhag {all}.",
        "cut_closes" to "Baaki period mein inmein se kuch na ho to {gap} ka over cover ho jayega.",
        "cut_gap" to "Inmein se kuch na ho tab bhi {gap} ke over mein se lagbhag {left} bachega.",
        "cut_none" to "Badalne ke liye koi aadat nahi dikhti: jo baar baar hota hai woh fixed hai ya aap rakhte hain.",
        "cut_none.over" to "{gap} ke over ke liye badalne layak koi aadat nahi dikhti: jo baar baar hota hai woh fixed hai ya aap rakhte hain.",
    )

    private val HI = mapOf(
        "cut_option" to "अगर बाकी अवधि में {subject} आधी बार हों तो लगभग {half} बचेंगे; बिल्कुल न हों तो लगभग {all}।",
        "cut_closes" to "बाकी अवधि में इनमें से कुछ न हो तो {gap} का अतिरिक्त खर्च पूरा हो जाएगा।",
        "cut_gap" to "इनमें से कुछ न हो तब भी {gap} के अतिरिक्त खर्च में से लगभग {left} बचेगा।",
        "cut_none" to "बदलने के लिए कोई आदत नहीं दिखती: जो बार-बार होता है वह तय है या आप उसे रखते हैं।",
        "cut_none.over" to "{gap} के अतिरिक्त खर्च के लिए बदलने लायक कोई आदत नहीं दिखती: जो बार-बार होता है वह तय है या आप उसे रखते हैं।",
    )

    private val TEMPLATES = mapOf(Language.EN to EN, Language.HINGLISH to HINGLISH, Language.HI to HI)
}
