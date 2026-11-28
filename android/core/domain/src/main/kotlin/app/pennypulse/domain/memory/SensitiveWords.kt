package app.pennypulse.domain.memory

/**
 * Facts Penny never keeps, about the user or anyone else (LLD 22 §11.1, the list approved in P16b Phase 0 Q4), in English, Hinglish
 * and Hindi. The reflection prompt says the same; this is the phone's own check. A word list can't catch everything, which is why
 * every saved line is shown and can be deleted. It errs on the side of not saving.
 */
object SensitiveWords {
    enum class Topic { HEALTH, FAMILY_HARDSHIP, MONEY_TROUBLE, RELIGION_CASTE, POLITICS, SEXUALITY, LEGAL, IDENTIFIERS, CHILDREN }

    /** A trailing `*` matches any ending ("pregnan*"). Everything else is a whole word or phrase. */
    private val WORDS: Map<Topic, List<String>> = mapOf(
        Topic.HEALTH to listOf(
            "health", "hospital*", "doctor*", "clinic", "disease*", "illness*", "ill", "sick", "diabet*", "cancer", "surgery", "pregnan*",
            "medicine*", "medication*", "depress*", "anxiety", "therap*", "disab*", "bp", "blood pressure", "bimar*", "bimaar*", "ilaaj",
            "ilaj", "dawai*", "davai*", "aspatal", "बीमार*", "अस्पताल", "दवा*", "इलाज", "गर्भ*", "डॉक्टर",
        ),
        Topic.FAMILY_HARDSHIP to listOf(
            "died", "death", "passed away", "funeral", "divorc*", "abuse*", "separated", "job loss", "lost my job", "lost job", "fired",
            "laid off", "layoff*", "unemployed", "naukri chali", "naukri gayi", "talaq", "talaak", "mar gaye", "guzar gaye", "मृत्यु",
            "निधन", "तलाक", "नौकरी चली", "नौकरी गई",
        ),
        Topic.MONEY_TROUBLE to listOf(
            "loan*", "debt*", "owe", "owes", "owed", "borrow*", "lent", "default*", "overdue", "bankrupt*", "can't pay", "cannot pay",
            "can not pay", "struggl*", "udhaar", "udhar", "karz*", "karza", "qarz", "कर्ज*", "क़र्ज़*", "उधार", "लोन",
        ),
        Topic.RELIGION_CASTE to listOf(
            "religio*", "hindu*", "muslim*", "christian*", "sikh*", "jain", "buddhis*", "temple*", "mosque*", "church*", "gurdwara", "caste*",
            "dalit*", "brahmin*", "धर्म", "जाति", "मंदिर", "मस्जिद",
        ),
        Topic.POLITICS to listOf("politic*", "election*", "vote", "votes", "voted", "voting", "bjp", "congress", "चुनाव", "वोट", "राजनीति"),
        Topic.SEXUALITY to listOf("gay", "lesbian", "bisexual", "transgender", "queer", "sexual*", "sex", "समलैंगिक"),
        Topic.LEGAL to listOf("police", "court", "arrest*", "jail", "lawsuit", "lawyer*", "criminal", "fraud case", "पुलिस", "अदालत", "वकील", "जेल"),
        Topic.IDENTIFIERS to listOf(
            "pan card", "pan number", "aadhaar", "aadhar", "adhaar", "passport", "password*", "passcode", "pin", "cvv", "otp",
            "account number", "card number", "ifsc", "आधार", "पासवर्ड", "पिन",
        ),
        Topic.CHILDREN to listOf(
            "my son", "my daughter", "my kid*", "my child*", "my baby", "mera beta", "meri beti", "mera bachcha", "mere bachche",
            "मेरा बेटा", "मेरी बेटी", "मेरे बच्चे", "मेरा बच्चा",
        ),
    )

    private val PATTERNS: List<Pair<Topic, Regex>> = WORDS.map { (topic, words) ->
        val body = words.joinToString("|") { word ->
            val stem = word.removeSuffix("*")
            val escaped = stem.split(' ').joinToString("""\s+""") { Regex.escape(it) }
            if (word.endsWith("*")) """$escaped[\p{L}\p{M}]*""" else escaped
        }
        topic to Regex("""(?<![\p{L}\p{M}])(?:$body)(?![\p{L}\p{M}])""", RegexOption.IGNORE_CASE)
    }

    /** Six or more digits in a row (spaces and dashes allowed) read as an ID, card or account number. */
    private val LONG_NUMBER = Regex("""\d(?:[ -]?\d){7,}""")

    fun topic(text: String): Topic? {
        val plain = text.replace('’', '\'')
        if (LONG_NUMBER.containsMatchIn(plain)) return Topic.IDENTIFIERS
        return PATTERNS.firstOrNull { (_, pattern) -> pattern.containsMatchIn(plain) }?.first
    }
}
