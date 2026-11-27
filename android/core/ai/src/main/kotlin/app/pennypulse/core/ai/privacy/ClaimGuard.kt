package app.pennypulse.core.ai.privacy

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.Claim

/** The kinds of claim whose wording needs evidence (LLD 23 §5.10). [claim] is what a cited finding must allow; null is never allowed. */
enum class ClaimKind(val key: String, val claim: Claim?) {
    PLACE("place", Claim.PLACE),
    PURPOSE("purpose", Claim.PURPOSE),
    ITEM("item", Claim.ITEM),
    SEQUENCE("sequence", Claim.SEQUENCE),
    TIME("time", Claim.TIME),
    ALWAYS("always", Claim.ALWAYS),
    CAUSATION("causation", null),
    JUDGMENT("judgment", null),
}

/**
 * The claim guard (SB4), next to the number guard. A word that claims a place, purpose, item, order of events, time of day, "always",
 * a cause or a judgment passes only when a cited finding allows that claim, or the word is the user's own (a quoted note or a category
 * name the model was given). Causes and judgments pass only as the user's own words. A failing answer gets one rewrite, then the
 * engine's own sentences. The lists grow from signed config (`behaviour.claimGuard`); config can't remove a word.
 */
object ClaimGuard {
    fun violations(text: String, language: Language, granted: Set<Claim>, userWords: List<String>, extra: Map<String, Map<String, Set<String>>>): List<String> {
        // Hinglish and Hindi answers carry English words too.
        val languages = setOf(language, Language.EN)
        return ClaimKind.entries.flatMap { kind ->
            if (kind.claim != null && kind.claim in granted) return@flatMap emptyList()
            val words = languages.flatMap { BUILT_IN.getValue(it)[kind].orEmpty() + extra[it.stored]?.get(kind.key).orEmpty() }
            words.distinct().filter { word ->
                val pattern = wordRegex(word)
                pattern.containsMatchIn(text) && userWords.none { pattern.containsMatchIn(it) }
            }
        }.distinct()
    }

    private val EN = mapOf(
        ClaimKind.PLACE to listOf("at home", "restaurant", "mall", "hotel", "airport", "bar", "pub", "canteen", "street", "cinema"),
        ClaimKind.PURPOSE to listOf("office", "for work", "trip", "vacation", "holiday", "party", "celebration", "outing", "meeting", "travel"),
        ClaimKind.ITEM to listOf(
            "cigarette", "cigarettes", "smoking", "beer", "alcohol", "liquor", "drinks", "egg puff", "puff", "coffee", "tea", "snack", "snacks",
            "biryani", "pizza", "burger", "sweets",
        ),
        ClaimKind.SEQUENCE to listOf("after", "afterwards", "followed", "and then", "before that"),
        ClaimKind.TIME to listOf("pm", "o'clock", "morning", "afternoon", "evening", "night"),
        ClaimKind.ALWAYS to listOf("every day", "everyday", "always", "daily", "each day"),
        ClaimKind.CAUSATION to listOf("because", "due to", "caused", "causing", "thanks to", "led to"),
        ClaimKind.JUDGMENT to listOf(
            "unnecessary", "unnecessarily", "wasteful", "wasted", "waste", "splurge", "splurged", "partied", "extravagant", "careless",
            "too much", "you should",
        ),
    )

    private val HINGLISH = mapOf(
        ClaimKind.PLACE to listOf("ghar", "ghar pe", "dhaba"),
        ClaimKind.PURPOSE to listOf("daftar", "safar", "yatra", "chhutti", "shaadi"),
        ClaimKind.ITEM to listOf("sutta", "daru", "chai", "samosa", "mithai"),
        ClaimKind.SEQUENCE to listOf("ke baad", "ke bad", "uske baad", "ke pehle"),
        ClaimKind.TIME to listOf("baje", "subah", "shaam", "raat", "dopahar"),
        ClaimKind.ALWAYS to listOf("har din", "har roz", "hamesha", "rozana"),
        ClaimKind.CAUSATION to listOf("kyunki", "kyonki", "ki wajah se", "ke kaaran"),
        ClaimKind.JUDGMENT to listOf("fizool", "faltu", "bekaar", "barbaad"),
    )

    private val HI = mapOf(
        ClaimKind.PLACE to listOf("घर", "रेस्तरां", "होटल", "मॉल", "ढाबा"),
        ClaimKind.PURPOSE to listOf("ऑफ़िस", "ऑफिस", "दफ़्तर", "यात्रा", "पार्टी", "छुट्टी", "शादी"),
        ClaimKind.ITEM to listOf("सिगरेट", "शराब", "चाय", "कॉफ़ी", "कॉफी", "समोसा", "मिठाई"),
        ClaimKind.SEQUENCE to listOf("के बाद", "के पहले", "फिर"),
        ClaimKind.TIME to listOf("बजे", "सुबह", "शाम", "रात", "दोपहर"),
        ClaimKind.ALWAYS to listOf("हर दिन", "हर रोज़", "हमेशा", "रोज़ाना"),
        ClaimKind.CAUSATION to listOf("क्योंकि", "की वजह से", "के कारण"),
        ClaimKind.JUDGMENT to listOf("फ़िज़ूल", "फिजूल", "फालतू", "बेकार", "बर्बाद"),
    )

    private val BUILT_IN = mapOf(Language.EN to EN, Language.HINGLISH to HINGLISH, Language.HI to HI)
}
