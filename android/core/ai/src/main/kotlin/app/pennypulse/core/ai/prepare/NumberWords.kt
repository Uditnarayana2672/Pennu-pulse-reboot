package app.pennypulse.core.ai.prepare

import java.math.BigDecimal

/**
 * Number words of wave 1 (PP-D96): English, Hindi written in Latin letters (Hinglish), Hindi in Devanagari. Hindi has a separate
 * word for every number from 1 to 100, so each is listed with its common spellings. Keys are normalised by [key].
 */
internal object NumberWords {
    /** What one word means inside a number. */
    sealed interface Part {
        /** 1 to 99, or a fraction that is a whole value by itself (dedh 1.5, dhai 2.5). */
        data class Unit(val value: BigDecimal) : Part

        /** sau, hundred, hazaar, thousand, lakh, crore. */
        data class Multiplier(val value: BigDecimal) : Part

        /** sawa (+¼), saade (+½), paune (−¼): they change the next number. */
        data class Fraction(val delta: BigDecimal) : Part
    }

    private val HUNDRED = BigDecimal(100)
    private val THOUSAND = BigDecimal(1_000)
    private val LAKH = BigDecimal(100_000)
    private val CRORE = BigDecimal(10_000_000)

    /** Devanagari spelled the same way whatever the keyboard: nukta dropped, chandrabindu as anusvara. Latin lower-cased. */
    fun key(word: String): String {
        val sb = StringBuilder(word.length)
        for (c in word.lowercase()) {
            when (c) {
                '़' -> Unit // nukta
                'ँ' -> sb.append('ं') // ँ -> ं
                in 'क़'..'य़' -> sb.append(NUKTA_BASE[c - 'क़'])
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    // क़ ख़ ग़ ज़ ड़ ढ़ फ़ य़ -> their letters without the dot
    private val NUKTA_BASE = charArrayOf('क', 'ख', 'ग', 'ज', 'ड', 'ढ', 'फ', 'य')

    private val ENGLISH_UNITS = listOf(
        "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen",
        "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    ).mapIndexed { i, w -> w to i + 1 }.toMap() +
        listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety").mapIndexed { i, w -> w to (i + 2) * 10 }.toMap()

    /** 1 to 99 in Latin letters, with the spellings people text. */
    private val HINGLISH_UNITS: Map<String, Int> = buildMap {
        val rows = listOf(
            "ek", "do", "teen|tin", "char|chaar", "paanch|panch|paach", "chhe|chhah|chah|che|chheh", "saat|sat", "aath|aat", "nau",
            "das|dus", "gyarah|gyara|gyaarah", "barah|bara|baarah", "terah|tera", "chaudah|chauda", "pandrah|pandra",
            "solah|sola", "satrah|satra", "atharah|athara", "unnis|unees|unnees", "bees|bis", "ikkis|ikkees", "bais|baees|baais",
            "teis|teyis", "chaubis|chaubees", "pachis|pachees|pachchis", "chhabbis|chabbis", "sattais|sattaees", "atthais|athais",
            "untees|unatis|untis", "tees|tis", "iktees|ikattis|iktis", "battis|battees", "tentees|taintis|tetis", "chauntis|chautis",
            "paintis|pentis|paintees", "chhattis|chattis", "saintis|santis", "adtis|artis|adtees", "untalis|unchaalis",
            "chalis|chaalis|chaalees", "iktalis|iktaalis", "bayalis|bayaalis", "taintalis|tetalis", "chauvalis|chawalis|chauwalis",
            "paintalis|pentalis", "chhiyalis|chiyalis", "saintalis|sentalis", "adtalis|artalis", "unchas|unchaas", "pachas|pachaas",
            "ikyavan|ikyawan|ekyavan", "bavan|baawan|bawan", "tirpan|tirepan", "chauvan|chauwan", "pachpan", "chhappan|chappan",
            "sattavan|sattawan", "atthavan|athawan", "unsath|unsaath", "saath|sath", "iksath|iksaath", "basath|baasath",
            "tirsath|tirsaath", "chaunsath|chausath", "painsath|pensath", "chhiyasath|chiyasath", "sadsath|sarsath", "adsath|arsath",
            "unhattar", "sattar", "ikhattar|ekhattar", "bahattar", "tihattar", "chauhattar", "pachhattar|pachattar",
            "chhihattar|chihattar", "sathattar|satattar", "athattar", "unasi|unyasi", "assi|asi", "ikyasi", "bayasi", "tirasi",
            "chaurasi", "pachasi", "chhiyasi|chiyasi", "sattasi", "atthasi|athasi", "navasi|nawasi", "nabbe|nabe", "ikyanve|ikyaanve",
            "banve|baanve", "tiranve", "chauranve", "pachanve", "chhiyanve|chiyanve", "sattanve", "atthanve|athanve",
            "ninyanve|ninnyanve",
        )
        rows.forEachIndexed { i, spellings -> spellings.split('|').forEach { put(it, i + 1) } }
    }

    /** 1 to 99 in Devanagari (keys already normalised). */
    private val HINDI_UNITS: Map<String, Int> = buildMap {
        val rows = listOf(
            "एक", "दो", "तीन", "चार", "पांच", "छह|छः|छ", "सात", "आठ", "नौ", "दस", "ग्यारह", "बारह", "तेरह", "चौदह", "पंद्रह|पन्द्रह",
            "सोलह", "सत्रह", "अठारह", "उन्नीस", "बीस", "इक्कीस", "बाईस", "तेईस", "चौबीस", "पच्चीस", "छब्बीस", "सत्ताईस", "अट्ठाईस",
            "उनतीस", "तीस", "इकतीस", "बत्तीस", "तैंतीस", "चौंतीस", "पैंतीस", "छत्तीस", "सैंतीस", "अडतीस", "उनतालीस", "चालीस", "इकतालीस",
            "बयालीस", "तैंतालीस", "चवालीस|चौवालीस", "पैंतालीस", "छियालीस", "सैंतालीस", "अडतालीस", "उनचास", "पचास", "इक्यावन", "बावन",
            "तिरपन", "चौवन", "पचपन", "छप्पन", "सत्तावन", "अट्ठावन", "उनसठ", "साठ", "इकसठ", "बासठ", "तिरसठ", "चौंसठ", "पैंसठ",
            "छियासठ", "सडसठ", "अडसठ", "उनहत्तर", "सत्तर", "इकहत्तर", "बहत्तर", "तिहत्तर", "चौहत्तर", "पचहत्तर", "छिहत्तर", "सतहत्तर",
            "अठहत्तर", "उनासी|उन्यासी", "अस्सी", "इक्यासी", "बयासी", "तिरासी", "चौरासी", "पचासी", "छियासी", "सत्तासी", "अट्ठासी",
            "नवासी", "नब्बे", "इक्यानवे", "बानवे", "तिरानवे", "चौरानवे", "पचानवे", "छियानवे", "सत्तानवे", "अट्ठानवे", "निन्यानवे",
        )
        rows.forEachIndexed { i, spellings -> spellings.split('|').forEach { put(key(it), i + 1) } }
    }

    private val MULTIPLIERS: Map<String, BigDecimal> = buildMap {
        listOf("hundred", "sau", "सौ").forEach { put(key(it), HUNDRED) }
        listOf("thousand", "hazaar", "hazar", "hajar", "hazzar", "हज़ार", "हजार").forEach { put(key(it), THOUSAND) }
        listOf("lakh", "lakhs", "lac", "lacs", "laakh", "लाख").forEach { put(key(it), LAKH) }
        listOf("crore", "crores", "cr", "karod", "karor", "करोड़", "करोड").forEach { put(key(it), CRORE) }
    }

    private val WHOLE_FRACTIONS: Map<String, BigDecimal> = buildMap {
        listOf("dedh", "derh", "डेढ़", "डेढ").forEach { put(key(it), BigDecimal("1.5")) }
        listOf("dhai", "dhaai", "adhai", "ढाई").forEach { put(key(it), BigDecimal("2.5")) }
    }

    private val FRACTIONS: Map<String, BigDecimal> = buildMap {
        listOf("sawa", "sava", "सवा").forEach { put(key(it), BigDecimal("0.25")) }
        listOf("saade", "sade", "saadhe", "साढ़े", "साढे").forEach { put(key(it), BigDecimal("0.5")) }
        listOf("paune", "pone", "पौने").forEach { put(key(it), BigDecimal("-0.25")) }
    }

    /**
     * Words that are also everyday words ("kar do", "ke saath", "teen" in English): read as a number only when a multiplier follows
     * ("do sau", "saath hazaar") or a fraction comes before.
     */
    val AMBIGUOUS: Set<String> = setOf("do", "saath", "sath", "sat", "tin", "teen", "char", "bees", "das", "nau", "tis", "asi", "bis", "che", "chah", "aat")

    /** The meaning of [word] in a message of this language, or null. English words are read in every language. */
    fun part(
        word: String,
        latinHindi: Boolean,
        devanagari: Boolean,
    ): Part? {
        val k = key(word)
        MULTIPLIERS[k]?.let { return Part.Multiplier(it) }
        ENGLISH_UNITS[k]?.let { return Part.Unit(BigDecimal(it)) }
        if (latinHindi || devanagari) {
            WHOLE_FRACTIONS[k]?.let { return Part.Unit(it) }
            FRACTIONS[k]?.let { return Part.Fraction(it) }
        }
        if (latinHindi) HINGLISH_UNITS[k]?.let { return Part.Unit(BigDecimal(it)) }
        if (devanagari) HINDI_UNITS[k]?.let { return Part.Unit(BigDecimal(it)) }
        return null
    }

    fun isWholeFraction(word: String): Boolean = key(word) in WHOLE_FRACTIONS
}
