package app.pennypulse.core.ai.harness

import app.pennypulse.domain.ai.Language

/**
 * Penny's fixed lines for settings, screens and help by chat (P13 part G, LLD 21 §7.4, §8.8, §8.9), in each wave 1 language. They are
 * built in like [HarnessTexts]; [Texts] looks for the same line in the content library first, so a wording change needs no app update.
 * Slots: {label}, {value}, {screen}.
 */
object ChatTexts {
    private val SETTING_LABEL: Map<Language, Map<String, String>> = mapOf(
        Language.EN to mapOf(
            "theme" to "Theme", "quotes" to "Quotes", "insights" to "Insights", "mistake_check" to "Mistake check", "reminder" to "Daily reminder",
            "quiet_hours" to "Quiet hours", "chat_background" to "Chat background", "monthly_income" to "Monthly income", "salary_date" to "Salary date",
            "app_lock" to "App lock", "backup" to "Backup",
        ),
        Language.HINGLISH to mapOf(
            "theme" to "Theme", "quotes" to "Quotes", "insights" to "Insights", "mistake_check" to "Mistake check", "reminder" to "Daily reminder",
            "quiet_hours" to "Quiet hours", "chat_background" to "Chat background", "monthly_income" to "Monthly income", "salary_date" to "Salary date",
            "app_lock" to "App lock", "backup" to "Backup",
        ),
        Language.HI to mapOf(
            "theme" to "थीम", "quotes" to "कोट्स", "insights" to "इनसाइट्स", "mistake_check" to "गलती की जाँच", "reminder" to "रोज़ का रिमाइंडर",
            "quiet_hours" to "शांत घंटे", "chat_background" to "चैट बैकग्राउंड", "monthly_income" to "मासिक आय", "salary_date" to "सैलरी की तारीख",
            "app_lock" to "ऐप लॉक", "backup" to "बैकअप",
        ),
    )

    private val VALUE_WORD: Map<Language, Map<String, String>> = mapOf(
        Language.EN to
            mapOf("on" to "on", "off" to "off", "encouraging" to "encouraging only", "solid" to "solid", "see_through" to "see-through", "last" to "last day"),
        Language.HINGLISH to
            mapOf(
                "on" to "chalu",
                "off" to "band",
                "encouraging" to "sirf hausla badhane wale",
                "solid" to "solid",
                "see_through" to "see-through",
                "last" to "mahine ka aakhri din",
            ),
        Language.HI to
            mapOf(
                "on" to "चालू",
                "off" to "बंद",
                "encouraging" to "सिर्फ़ हौसला बढ़ाने वाले",
                "solid" to "ठोस",
                "see_through" to "पारदर्शी",
                "last" to "महीने का आख़िरी दिन",
            ),
    )

    private val SCREEN_NAME: Map<Language, Map<String, String>> = mapOf(
        Language.EN to mapOf(
            "home" to "Home", "records" to "Records", "budget" to "Budget", "analysis" to "Analysis", "add" to "Add entry", "categories" to "Categories",
            "accounts" to "Accounts", "settings" to "Settings", "app_lock" to "Settings → App lock", "backup" to "Settings → Backup", "export" to "Export",
            "plans" to "Plans", "learned" to "What Penny has learned", "review" to "To review", "account" to "Settings → Account",
            "delete_data" to "Settings → Delete all data",
        ),
        Language.HINGLISH to mapOf(
            "home" to "Home", "records" to "Records", "budget" to "Budget", "analysis" to "Analysis", "add" to "Add entry", "categories" to "Categories",
            "accounts" to "Accounts", "settings" to "Settings", "app_lock" to "Settings → App lock", "backup" to "Settings → Backup", "export" to "Export",
            "plans" to "Plans", "learned" to "Penny ne kya seekha", "review" to "To review", "account" to "Settings → Account",
            "delete_data" to "Settings → Delete all data",
        ),
        Language.HI to mapOf(
            "home" to "होम", "records" to "रिकॉर्ड्स", "budget" to "बजट", "analysis" to "एनालिसिस", "add" to "एंट्री जोड़ें", "categories" to "कैटेगरी",
            "accounts" to "अकाउंट", "settings" to "सेटिंग्स", "app_lock" to "सेटिंग्स → ऐप लॉक", "backup" to "सेटिंग्स → बैकअप", "export" to "एक्सपोर्ट",
            "plans" to "प्लान", "learned" to "Penny ने क्या सीखा", "review" to "रिव्यू के लिए", "account" to "सेटिंग्स → अकाउंट",
            "delete_data" to "सेटिंग्स → सारा डेटा मिटाएँ",
        ),
    )

    private val APPLIED = mapOf(
        Language.EN to "{label} set to {value}.",
        Language.HINGLISH to "{label} {value} kar diya.",
        Language.HI to "{label} {value} कर दिया।",
    )

    private val OPENED = mapOf(
        Language.EN to "I've opened {screen} for you.",
        Language.HINGLISH to "Maine {screen} khol diya.",
        Language.HI to "मैंने {screen} खोल दिया।",
    )

    private val CONFIRM = mapOf(
        Language.EN to "That changes something important, so check it and tap Save.",
        Language.HINGLISH to "Yeh zaroori cheez badalta hai, isliye dekh kar Save dabayein.",
        Language.HI to "यह ज़रूरी चीज़ बदलता है, इसलिए देखकर Save दबाएँ।",
    )

    private val CANT_CHANGE = mapOf(
        Language.EN to "I can't change that from chat. You can do it in Settings.",
        Language.HINGLISH to "Yeh chat se nahi badal sakta. Settings mein ja kar badal lein.",
        Language.HI to "यह चैट से नहीं बदल सकता। सेटिंग्स में जाकर बदल लें।",
    )

    private val NOT_FOUND = mapOf(
        Language.EN to "I couldn't find that entry. Try 'change the last one to 300', or open Records.",
        Language.HINGLISH to "Woh entry nahi mili. 'last wala 300 kar do' bolein, ya Records kholein.",
        Language.HI to "वह एंट्री नहीं मिली। 'last वाला 300 कर दो' बोलें, या रिकॉर्ड्स खोलें।",
    )
    private val MANY = mapOf(
        Language.EN to "I found more than one. Say which one, or open Records.",
        Language.HINGLISH to "Ek se zyada mile. Bataiye kaunsa, ya Records kholein.",
        Language.HI to "एक से ज़्यादा मिले। बताइए कौन सा, या रिकॉर्ड्स खोलें।",
    )
    private val SAME = mapOf(
        Language.EN to "It's already like that.",
        Language.HINGLISH to "Woh pehle se waisa hi hai.",
        Language.HI to "वह पहले से वैसा ही है।",
    )
    private val UNDO_NONE = mapOf(
        Language.EN to "There's nothing recent to undo.",
        Language.HINGLISH to "Undo karne ke liye abhi kuch nahi hai.",
        Language.HI to "वापस करने के लिए अभी कुछ नहीं है।",
    )
    private val ENTRIES_UNDONE = mapOf(
        Language.EN to "Done. I took those entries back out.",
        Language.HINGLISH to "Ho gaya. Woh entries hata di.",
        Language.HI to "हो गया। वे एंट्री हटा दीं।",
    )

    private val UNDO = mapOf(Language.EN to "Undo", Language.HINGLISH to "Undo", Language.HI to "वापस करें")
    private val UNDONE = mapOf(Language.EN to "Put back as it was.", Language.HINGLISH to "Pehle jaisa kar diya.", Language.HI to "पहले जैसा कर दिया।")
    private val OPEN = mapOf(Language.EN to "Open {screen}", Language.HINGLISH to "{screen} kholein", Language.HI to "{screen} खोलें")

    private val HELP: Map<Language, Map<String, String>> = mapOf(
        Language.EN to mapOf(
            "add_entry" to "Tap + on Home, type the amount, pick a category and Save. Or just tell me, like 'lunch 300'.",
            "set_budget" to "Open Budget, tap a category and set its limit. Or tell me, like 'food 8k'.",
            "categories" to "Open Categories to add, rename or hide a category.",
            "accounts" to "Open Accounts to add an account or change its opening balance.",
            "records" to "Open Records to see, edit or delete what you've logged.",
            "export" to "Open Export to share your data as a file.",
            "to_review" to "Entries Penny wasn't sure about wait in Records under To review.",
            "app_lock" to "Turn app lock on or off in Settings → App lock. I can't change it from chat.",
            "backup" to "Settings → Backup keeps a copy of your data in your Google Drive.",
            "plans" to "Open Plans to see what each plan includes.",
            "font_size" to "Use Android's font size. Penny follows it.",
        ),
        Language.HINGLISH to mapOf(
            "add_entry" to "Home par + dabayein, amount likhein, category chunein aur Save karein. Ya bas bolein, jaise 'lunch 300'.",
            "set_budget" to "Budget kholein, category dabayein aur limit lagayein. Ya bolein, jaise 'food 8k'.",
            "categories" to "Categories kholein: nayi category jodein, naam badlein ya chhupayein.",
            "accounts" to "Accounts kholein: naya account jodein ya opening balance badlein.",
            "records" to "Records kholein: jo likha hai woh dekhein, badlein ya hatayein.",
            "export" to "Export kholein: apna data file ki tarah share karein.",
            "to_review" to "Jin entries mein Penny ko shak tha woh Records ke To review mein hain.",
            "app_lock" to "App lock Settings → App lock mein chalu ya band karein. Chat se nahi badal sakta.",
            "backup" to "Settings → Backup aapke Google Drive mein data ki copy rakhta hai.",
            "plans" to "Plans kholein: har plan mein kya milta hai dekhein.",
            "font_size" to "Android ka font size use karein. Penny usi ko follow karta hai.",
        ),
        Language.HI to mapOf(
            "add_entry" to "होम पर + दबाएँ, रकम लिखें, कैटेगरी चुनें और Save करें। या बस बोलें, जैसे 'lunch 300'।",
            "set_budget" to "बजट खोलें, कैटेगरी दबाएँ और लिमिट लगाएँ। या बोलें, जैसे 'food 8k'।",
            "categories" to "कैटेगरी खोलकर नई कैटेगरी जोड़ें, नाम बदलें या छिपाएँ।",
            "accounts" to "अकाउंट खोलकर नया अकाउंट जोड़ें या शुरुआती बैलेंस बदलें।",
            "records" to "रिकॉर्ड्स खोलकर जो लिखा है उसे देखें, बदलें या हटाएँ।",
            "export" to "एक्सपोर्ट खोलकर अपना डेटा फ़ाइल की तरह शेयर करें।",
            "to_review" to "जिन एंट्री पर Penny को शक था वे रिकॉर्ड्स के रिव्यू वाले हिस्से में हैं।",
            "app_lock" to "ऐप लॉक सेटिंग्स → ऐप लॉक में चालू या बंद करें। चैट से नहीं बदल सकता।",
            "backup" to "सेटिंग्स → बैकअप आपके Google Drive में डेटा की कॉपी रखता है।",
            "plans" to "प्लान खोलकर देखें कि हर प्लान में क्या मिलता है।",
            "font_size" to "Android का फ़ॉन्ट साइज़ इस्तेमाल करें। Penny उसी को मानता है।",
        ),
    )

    /** The screen a help topic points at, or none ("font_size": the answer is the whole help). */
    val HELP_SCREEN: Map<String, String?> = mapOf(
        "add_entry" to "add", "set_budget" to "budget", "categories" to "categories", "accounts" to "accounts", "records" to "records",
        "export" to "export", "to_review" to "review", "app_lock" to "app_lock", "backup" to "backup", "plans" to "plans", "font_size" to null,
    )

    fun label(l: Language, key: String): String = SETTING_LABEL.getValue(l)[key] ?: key

    /** The value as the person reads it: a theme name, on or off, a time, a day. */
    fun value(l: Language, key: String, value: String): String =
        VALUE_WORD.getValue(l)[value] ?: if (key == "theme") value.replaceFirstChar { it.uppercase() } else value

    fun screen(l: Language, id: String): String = SCREEN_NAME.getValue(l)[id] ?: id

    fun applied(l: Language) = APPLIED.getValue(l)

    fun opened(l: Language) = OPENED.getValue(l)

    fun confirm(l: Language) = CONFIRM.getValue(l)

    fun cantChange(l: Language) = CANT_CHANGE.getValue(l)

    fun notFound(l: Language) = NOT_FOUND.getValue(l)

    fun many(l: Language) = MANY.getValue(l)

    fun same(l: Language) = SAME.getValue(l)

    fun undoNone(l: Language) = UNDO_NONE.getValue(l)

    fun entriesUndone(l: Language) = ENTRIES_UNDONE.getValue(l)

    fun undo(l: Language) = UNDO.getValue(l)

    fun undone(l: Language) = UNDONE.getValue(l)

    fun open(l: Language) = OPEN.getValue(l)

    fun help(l: Language, topic: String): String? = HELP.getValue(l)[topic]
}
