package app.pennypulse.core.ai.prepare

import app.pennypulse.domain.ai.BudgetDate
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.behaviour.Comparison
import app.pennypulse.domain.behaviour.Exclusions
import app.pennypulse.domain.behaviour.FramePeriod
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.behaviour.RankBy
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.behaviour.SpendNature
import java.text.Normalizer
import java.time.DayOfWeek

/** A spending question read by code. [confident]: sure enough to answer with no model at all (offline, SB3). */
data class ParsedSpend(val frame: QuestionFrame, val confident: Boolean)

/** An entry or one-off of the last answer that "without that dinner" can point at: the user's own words and its entries. */
data class SeenSpend(val words: String, val entryIds: Set<String>)

/** What a follow-up changes (LLD 23 §8.6): only the parts it mentions. [more] asks for what hasn't been said yet. */
data class FollowUp(val frame: QuestionFrame, val more: Boolean = false)

/**
 * The question frame (LLD 23 §8.1, SB12) from the user's own words, in English, Hinglish and Hindi (DS-26). Code, not the model,
 * fills it: dates and amounts come from the normaliser, categories from the user's own list. What it can't express is left to the
 * open loop (§8.2).
 */
object FrameParser {
    /** The frame of a spending question, or null when the message asks nothing the frame can express. */
    fun parse(input: PreparedInput): ParsedSpend? {
        val text = clean(input.text)
        val mentions = mentions(text, input.categories)
        val excluded = mentions.filter { excludedAt(text, it) }
        val asks = asks(text)
        if (asks.isEmpty()) return null
        val excludeFixed = FIXED_WORDS.findAll(text).any { excludedAt(text, Mention("", it.range.first, it.range.last + 1)) }
        val scoped = meant(mentions - excluded.toSet()) - excluded.map { it.categoryId }.toSet()
        val comparison = when {
            WEEKLY.containsMatchIn(text) -> Comparison.WEEKLY
            USUAL.containsMatchIn(text) -> Comparison.USUAL
            VERSUS_LAST.containsMatchIn(text) -> Comparison.LAST_PERIOD_SAME_ELAPSED
            else -> null
        }
        var period = period(input, text)
        // "than last month" compares with it; it doesn't ask about it.
        if (comparison == Comparison.LAST_PERIOD_SAME_ELAPSED && period == FramePeriod.LastPeriod) period = FramePeriod.ThisPeriod
        val rank = rank(text)
        val frame = QuestionFrame(
            asks = if (comparison == Comparison.WEEKLY) setOf(SpendAsk.TOTAL) else asks,
            period = period,
            weekdays = weekdays(input, text),
            categoryIds = scoped,
            exclusions = Exclusions(
                categoryIds = excluded.map { it.categoryId }.toSet(),
                natures = if (excludeFixed) setOf(SpendNature.COMMITTED) else emptySet(),
            ),
            rank = rank ?: 1,
            rankBy = if (SpendAsk.RANK in asks && BY_OVERRUN.containsMatchIn(text)) RankBy.OVERRUN else RankBy.SPEND,
            comparison = comparison,
            about = about(text),
        )
        // Some asks are about spending by themselves ("will I make it to month end?").
        val cue = CUE.containsMatchIn(text) || mentions.isNotEmpty() || asks.any { it in SPENDING_ASKS }
        // "One bad week" is not one rupee.
        val amounts = SpendAsk.WHAT_IF !in asks && comparison != Comparison.WEEKLY && foreignAmounts(input)
        return ParsedSpend(frame, cue && !OTHER_SUBJECT.containsMatchIn(text) && !amounts)
    }

    /**
     * A short message that changes the last frame (§8.6), or null when it is a new message. [seen] is what the last answer showed,
     * biggest first.
     */
    fun followUp(input: PreparedInput, previous: QuestionFrame, seen: List<SeenSpend>): FollowUp? {
        val text = clean(input.text)
        // "One bad week" and "woh ek baar wala" have a number word in them that isn't money.
        val worded = WEEKLY.containsMatchIn(text) || WITHOUT_THAT.any { it.containsMatchIn(text) }
        if (input.words.size > FOLLOW_UP_WORDS || OTHER_SUBJECT.containsMatchIn(text) || !worded && foreignAmounts(input)) return null
        // A follow-up keeps the scope, period and exclusions; a one-time comparison and what-ifs don't carry over.
        val base = previous.copy(comparison = previous.comparison.takeIf { it != Comparison.WEEKLY }, whatIfs = emptyList())
        if (TELL_MORE.matches(text)) {
            return FollowUp(base.copy(asks = base.asks + setOf(SpendAsk.WHY, SpendAsk.PATTERNS, SpendAsk.OCCASION_COST)), more = true)
        }
        if (WEEKLY.containsMatchIn(text)) return FollowUp(base.copy(asks = setOf(SpendAsk.TOTAL), comparison = Comparison.WEEKLY))
        if (CUT.containsMatchIn(text)) return FollowUp(base.copy(asks = CUT_ASKS, weekdays = emptySet()))
        // "What did that dinner cost me?" looks at that payment and any money that may have come back for it.
        if (COST.containsMatchIn(text)) {
            return FollowUp(base.copy(asks = setOf(SpendAsk.TOTAL, SpendAsk.OCCASION_COST), weekdays = emptySet(), about = about(text)))
        }
        without(text, seen)?.let { ids ->
            val asks = base.asks.ifEmpty { setOf(SpendAsk.OVERRUN) } + SpendAsk.TOTAL
            return FollowUp(base.copy(asks = asks, exclusions = base.exclusions.copy(entryIds = base.exclusions.entryIds + ids)))
        }
        val days = weekdays(input, text)
        if (days.isNotEmpty() && FOLLOW_CUE.containsMatchIn(text)) {
            val asks = base.asks - setOf(SpendAsk.FORECAST, SpendAsk.WHAT_IF) + SpendAsk.TOTAL
            // Limits are for the whole period, so chosen days are only ever ranked by what was spent on them.
            return FollowUp(base.copy(asks = asks, weekdays = days, rankBy = RankBy.SPEND))
        }
        val rank = rank(text)
        if (rank != null && (FOLLOW_CUE.containsMatchIn(text) || RANK_ONLY.containsMatchIn(text))) {
            return FollowUp(base.copy(asks = setOf(SpendAsk.RANK), rank = rank, categoryIds = emptySet(), rankBy = rankBasis(text, base)))
        }
        // "and last month?", "aur transport?", "27 December 2024": only for a message that is nothing but that change.
        if (asks(text).isNotEmpty() || !(FOLLOW_CUE.containsMatchIn(text) || input.words.size <= BARE_WORDS)) return null
        val mentions = mentions(text, input.categories)
        val period = period(input, text)
        return when {
            period != FramePeriod.ThisPeriod || THIS_PERIOD.containsMatchIn(text) -> FollowUp(base.copy(period = period))
            mentions.isNotEmpty() && FOLLOW_CUE.containsMatchIn(text) ->
                FollowUp(base.copy(categoryIds = meant(mentions)))
            else -> null
        }
    }

    // Asks

    private fun asks(text: String): Set<SpendAsk> {
        val found = linkedSetOf<SpendAsk>()
        if (PEAK_DAY.containsMatchIn(text)) found += SpendAsk.PEAK_DAY
        if (BIGGEST.containsMatchIn(text)) found += SpendAsk.BIGGEST_ENTRY
        if (SpendAsk.PEAK_DAY !in found && SpendAsk.BIGGEST_ENTRY !in found && (RANK.containsMatchIn(text) || RANK_ONLY.containsMatchIn(text))) {
            found += SpendAsk.RANK
        }
        val overrun = OVERRUN.containsMatchIn(text) && !(SpendAsk.RANK in found && BY_OVERRUN.containsMatchIn(text))
        if (overrun) found += setOf(SpendAsk.OVERRUN, SpendAsk.WHEN)
        if (WHY.containsMatchIn(text)) {
            found += SpendAsk.WHY
            // "Why is food so high" is about the limit too; "why more than last month" compares with last month only.
            if (HIGH.containsMatchIn(text) && !VERSUS_LAST.containsMatchIn(text)) found += SpendAsk.OVERRUN
        }
        if (PATTERNS.containsMatchIn(text) || WEEKLY.containsMatchIn(text)) found += SpendAsk.PATTERNS
        if (OCCASION.containsMatchIn(text) || COST.containsMatchIn(text)) found += SpendAsk.OCCASION_COST
        if (FORECAST.containsMatchIn(text)) found += SpendAsk.FORECAST
        if (CUT.containsMatchIn(text)) found += CUT_ASKS
        if (WHEN.containsMatchIn(text) && SpendAsk.PEAK_DAY !in found && SpendAsk.FORECAST !in found) found += SpendAsk.WHEN
        // "how much" alone is a total; beside a sharper ask it only phrases it ("how much over budget").
        if (found.none { it != SpendAsk.WHEN } && TOTAL.containsMatchIn(text)) found += SpendAsk.TOTAL
        return found
    }

    /** The thing a cost question named ("that dinner"), to find it in the payments' notes. */
    private fun about(text: String): String? = if (!COST.containsMatchIn(text)) {
        null
    } else {
        NAMED.find(text)?.groupValues?.get(1)?.takeIf { it !in NOT_A_THING }
    }

    private fun rank(text: String): Int? = ORDINALS.firstOrNull { it.first.containsMatchIn(text) }?.second

    /**
     * What "the third highest" is a place in: the words' own basis, else that of the list just shown. An overspending answer across
     * categories lists them by how far they are over.
     */
    private fun rankBasis(text: String, previous: QuestionFrame): RankBy = when {
        previous.weekdays.isNotEmpty() || previous.words != null -> RankBy.SPEND
        BY_SPEND.containsMatchIn(text) -> RankBy.SPEND
        BY_OVERRUN.containsMatchIn(text) -> RankBy.OVERRUN
        SpendAsk.RANK in previous.asks -> previous.rankBy
        SpendAsk.OVERRUN in previous.asks && previous.categoryIds.isEmpty() -> RankBy.OVERRUN
        else -> RankBy.SPEND
    }

    // Scope

    /** [fullName]: the words are the category's whole name, not one word of it. */
    private data class Mention(val categoryId: String, val start: Int, val end: Int, val fullName: Boolean = false)

    private fun mentions(text: String, categories: List<CategoryOption>): List<Mention> {
        val open = categories.filter { !it.income && !it.archived }
        val found = open.flatMap { category ->
            val whole = clean(category.name)
            aliases(category.name).flatMap { alias ->
                word(Regex.escape(alias)).findAll(text).map { Mention(category.id, it.range.first, it.range.last + 1, alias == whole) }.toList()
            }
        }
        // The longest words win where two overlap ("food delivery" over "food"). The same words may name several categories
        // ("EMI"), and each of them is mentioned.
        val spans = found.map { it.start until it.end }.distinct().sortedWith(compareBy<IntRange> { it.first }.thenByDescending { it.last })
            .fold(mutableListOf<IntRange>()) { kept, span -> kept.apply { if (none { span.first <= it.last && it.first <= span.last }) add(span) } }
        return spans.flatMap { span -> found.filter { it.start until it.end == span }.distinctBy { it.categoryId } }
    }

    /**
     * The categories asked about. Words that are one category's whole name mean that one ("food", beside "Pet Food"); otherwise they
     * mean every category holding them. Leaving out is different: "excluding EMI" leaves out all of them.
     */
    private fun meant(mentions: List<Mention>): Set<String> = mentions.groupBy { it.start }.values
        .flatMap { same -> same.filter { it.fullName }.ifEmpty { same } }
        .map { it.categoryId }
        .toSet()

    /** The category's name, each of its own words, and the everyday words for it in the three languages. */
    private fun aliases(name: String): Set<String> {
        val whole = clean(name)
        val words = whole.split(' ')
        val parts = words.filter { it.length >= MIN_ALIAS && it !in GENERIC }
        // A word of the name must begin with it: "premium" holds no EMI.
        val spoken = SYNONYMS.filter { (key, _) -> words.any { it.startsWith(key) } }.flatMap { it.value }
        return (listOf(whole) + parts + spoken.map(::clean)).filter { it.isNotBlank() }.toSet()
    }

    /** "apart from X", "X chhod ke", "X के अलावा", and any "and Y" chained to an excluded one. */
    private fun excludedAt(text: String, mention: Mention): Boolean {
        val before = text.substring(0, mention.start)
        val after = text.substring(mention.end)
        return EXCLUDE_BEFORE.containsMatchIn(before) || EXCLUDE_AFTER.containsMatchIn(after)
    }

    private fun without(text: String, seen: List<SeenSpend>): Set<String>? {
        val match = WITHOUT_THAT.firstNotNullOfOrNull { it.find(text) } ?: return null
        val word = match.groupValues[1]
        val named = seen.firstOrNull { word !in ANY_ONE_OFF && it.words.lowercase().contains(word) }
        val chosen = named ?: seen.firstOrNull { word in ANY_ONE_OFF }
        return chosen?.entryIds
    }

    // Dates

    private fun period(input: PreparedInput, text: String): FramePeriod {
        FIRST_DAYS.find(text)?.let { m -> return FramePeriod.FirstDays(m.groupValues.drop(1).first { it.isNotEmpty() }.toInt()) }
        input.dateRanges.firstOrNull { it.from != null || it.period != null }?.let { range ->
            return when (range.period) {
                BudgetDate.THIS -> FramePeriod.ThisPeriod
                BudgetDate.LAST -> FramePeriod.LastPeriod
                null -> FramePeriod.Dates(checkNotNull(range.from), checkNotNull(range.to))
            }
        }
        val day = input.dates.firstOrNull()?.value
        return when {
            day != null && day <= input.today -> FramePeriod.Dates(day, day)
            LAST_PERIOD.containsMatchIn(text) -> FramePeriod.LastPeriod
            else -> FramePeriod.ThisPeriod
        }
    }

    private fun weekdays(input: PreparedInput, text: String): Set<DayOfWeek> = when {
        WEEKEND.containsMatchIn(text) -> setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        WEEKDAY.containsMatchIn(text) -> DayOfWeek.entries.take(5).toSet()
        else -> input.dateRanges.firstOrNull { it.weekdays.isNotEmpty() }?.weekdays.orEmpty()
    }

    /** A number that is neither part of a date nor of "first 20 days": money, so the message is a log or another question. */
    private fun foreignAmounts(input: PreparedInput): Boolean {
        val dated = (input.dateRanges.map { it.words } + input.dates.map { it.words }).flatMap { it }.toSet()
        return input.amounts.any { amount ->
            if (amount.computed || amount.words.any { it in dated }) return@any false
            val around = (amount.words.first - 1..amount.words.last + 1).mapNotNull { input.words.getOrNull(it)?.text }.joinToString(" ")
            val rupees = amount.value.minor / PAISE
            amount.strong || !(FIRST_DAYS.containsMatchIn(clean(around)) || ORDINALS.any { it.first.containsMatchIn(clean(around)) } || rupees in YEARS)
        }
    }

    /** Lower case, digits as ASCII, nukta removed (ज़ and ज read alike), punctuation as spaces. */
    private fun clean(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace("़", "")
        .let { Normalizer.normalize(it, Normalizer.Form.NFC) }
        .lowercase()
        .map { c -> c.digitToIntOrNull()?.digitToChar() ?: c }
        .joinToString("")
        .replace(PUNCTUATION, " ")
        .replace(SPACES, " ")
        .trim()

    /** [pattern] as whole words, letters and Devanagari marks included. Patterns are written without nukta. */
    private fun word(pattern: String) = Regex("""(?<![\p{L}\p{M}\p{N}])(?:$pattern)(?![\p{L}\p{M}\p{N}])""")

    /** "What can I do?": the outlook, its what-ifs and what could change (§7.3). */
    private val CUT_ASKS = setOf(SpendAsk.FORECAST, SpendAsk.WHAT_IF, SpendAsk.CUT)
    private const val FOLLOW_UP_WORDS = 10
    private const val BARE_WORDS = 4
    private const val MIN_ALIAS = 3
    private const val PAISE = 100L
    private val YEARS = 2000L..2100L
    private val PUNCTUATION = Regex("""[?!.,;:'"“”‘’()।\-]""")
    private val SPACES = Regex("""\s+""")

    private val GENERIC = setOf("and", "other", "bills", "care", "the", "support", "loans", "money")
    private val SPENDING_ASKS = setOf(SpendAsk.FORECAST, SpendAsk.BIGGEST_ENTRY, SpendAsk.PATTERNS)
    private val SYNONYMS = mapOf(
        "food" to listOf("khana", "khaana", "khane", "khaane", "खाना", "खाने"),
        "rent" to listOf("kiraya", "kiraye", "किराया", "किराये"),
        "emi" to listOf("kist", "kisht", "किस्त", "ईएमआई", "इएमआई"),
        "transport" to listOf("travel", "yatra", "सफर", "यात्रा"),
        "grocer" to listOf("ration", "kirana", "राशन", "किराना", "किराने"),
        "shopping" to listOf("शॉपिंग"),
        "bill" to listOf("bills", "bijli", "बिजली", "बिल"),
        "health" to listOf("dawai", "दवाई", "सेहत"),
    )

    private val TOTAL = word("how much|what did i spend|what have i spent|total|kitna|kitne|kitni|kul|कितना|कितने|कितनी|कुल")
    private val PEAK_DAY = word(
        "which day|what day|highest day|costliest day|kis din|kaunse din|kaun se din|किस दिन|कौन से दिन",
    )
    private val BIGGEST = word(
        "(?:biggest|largest|costliest)(?: single)? (?:expense|entry|purchase|payment|spend|transaction)|" +
            "sabse bad[aie] (?:kharch|kharcha|kharche|payment|entry|kharidari)|सबसे बड[ाीे] (?:खर्च|खर्चा|भुगतान|एंट्री|खरीदारी)",
    )
    private val RANK = word(
        "top categor(?:y|ies)|highest categor(?:y|ies)|(?:spend|spent|spending) (?:the )?most|most on|most of my money|" +
            "which categor(?:y|ies) (?:is|are|took|has) (?:the )?(?:most|highest|biggest|furthest)|" +
            "sabse (?:zyada|jyada) (?:kharch |paisa )?(?:kis|kisme|kismein)|kis(?: cheez)? (?:pe|par|mein|me) sabse (?:zyada|jyada)|" +
            "किस(?: चीज)? (?:पर|में|पे) सबसे (?:ज्यादा|अधिक)|सबसे (?:ज्यादा|अधिक) (?:खर्च |पैसा )?(?:किस|किसमें)",
    )
    private val ORDINALS = listOf(
        word("second|2nd|doosr[aie]|dusr[aie]|दूसर[ाीे]") to 2,
        word("third|3rd|teesr[aie]|tisr[aie]|तीसर[ाीे]") to 3,
        word("fourth|4th|chauth[aie]|चौथ[ाीे]") to 4,
        word("fifth|5th|paanchv[aie]n?|panchv[aie]n?|पांचव[ाीे]ं?|पाँचव[ाीे]ं?") to 5,
    )
    private val RANK_ONLY = word(
        "(?:second|2nd|third|3rd|fourth|4th|fifth|5th) (?:highest|biggest|most|largest|one)|(?:doosr|dusr|teesr|tisr|chauth)[aie] sabse|" +
            "(?:दूसर|तीसर|चौथ)[ाीे] सबसे",
    )
    private val BY_OVERRUN = word("over(?: the)?(?: budget| limit)?|overrun|limit se (?:upar|zyada)|बजट से (?:ऊपर|ज्यादा)|लिमिट से (?:ऊपर|ज्यादा)")
    private val BY_SPEND = word("spend|spends|spending|spent|expenses?|kharch|kharcha|kharche|खर्च|खर्चा|खर्चे")
    private val OVERRUN = word(
        "overspen[dt]|overspending|over spend|over spent|overspent|over ?budget|over (?:my |the )?(?:limit|budget)|" +
            "above (?:my |the )?(?:limit|budget)|cross(?:ed|ing)? (?:my |the |any )?(?:limit|budget)s?|budgets? (?:is |are )?(?:tight|over)|" +
            "(?:kahan|kaha|kidhar) (?:zyada|jyada) kharch|(?<!sabse )(?:zyada|jyada) kharch (?:kahan|kaha|kidhar|hua|ho gaya|ho raha)|" +
            "budget (?:se )?(?:zyada|jyada|upar|bahar|cross|tight)|budget (?:kyu|kyun|kyon) tight|limit (?:cross|paar|par ho)|" +
            "(?:zyada|jyada) kharch (?:kyu|kyun|kyon)|(?:ज्यादा|अधिक) खर्च क्यों|" +
            "(?:कहां|कहाँ|कहा) (?:ज्यादा|अधिक) खर्च|(?<!सबसे )(?:ज्यादा|अधिक) खर्च (?:कहां|कहाँ|हुआ|हो गया|हो रहा)|" +
            "बजट से (?:ज्यादा|ऊपर|बाहर)|बजट (?:पार|तंग)|लिमिट (?:पार|से ऊपर)",
    )
    private val HIGH = word("(?:so |this )?(?:high|much)|itna|itni|zyada|jyada|इतना|इतनी|ज्यादा|अधिक")
    private val WHY = word("why|reason|reasons|kyu|kyun|kyon|kyo|wajah|क्यों|क्यूं|क्यूँ|वजह")
    private val PATTERNS = word(
        "habits?|patterns?|recurring spend(?:ing)?|small leaks?|small spends?|aadat(?:ein|en|e)?|chhote kharch[ae]?|आदत(?:ें|े)?|पैटर्न|छोटे खर्च[े]?",
    )
    private val OCCASION = word(
        "that (?:evening|outing|night out|trip|party)|(?:woh|wo|us) (?:shaam|outing|trip|party)|(?:उस|वह|वो) (?:शाम|आउटिंग|ट्रिप|पार्टी)",
    )

    /** "What did it cost me?" (§4.4): the personal cost of one payment. */
    private val COST = word(
        "cost me|did i (?:really |actually )?pay for|my share|came back|paid me back|mera hissa|mera kharcha kitna|mujhe kitn[ae] (?:ka )?pad[ae]|" +
            "wapas (?:aaya|aaye|mila|mile)|मेरा हिस्सा|मुझे कितन[ाे] (?:का )?पड[ाे]|वापस (?:आया|आए|मिला|मिले)",
    )
    private val NAMED = Regex("""(?:^| )(?:that|the|woh|wo|us|उस|वह|वो) ([\p{L}\p{M}]+)""")
    private val NOT_A_THING = setOf("one", "money", "payment", "cost", "wala", "wali", "वाला", "वाली")

    private val FORECAST = word(
        "will i (?:make|stay|cross|exceed|go over|run out|finish|end)(?: it)?|make it to|month end|monthend|" +
            "end of (?:the |this )?(?:month|period)|stay within|at this (?:rate|pace)|forecast|on track|where will i (?:end|finish)|" +
            "mahine ke (?:end|aakhir|akhir|ant)|mahina kaise (?:nikle|niklega|khatam)|isi (?:raftaar|raftar|speed)|" +
            "budget (?:ke andar|mein|me) rah(?:unga|ungi|enge|ega|egi)|महीने के (?:अंत|आखिर)|इसी रफ्तार|" +
            "बजट (?:में|के अंदर|के भीतर) रह(?:ूंगा|ूँगा|ूंगी|ूँगी|ेंगे|ेगा|ेगी)",
    )
    private val CUT = word(
        "what can i do|what should i do|(?:where|what) (?:can|should|do) i (?:cut|save|reduce|trim)|how (?:do|can|should) i " +
            "(?:stay within|cut|save|reduce)|kya (?:karu|karoon|karun|kare|karein|kar sakta|kar sakti)(?: hoon| hu| hun)?|" +
            "(?:kahan|kaha) (?:kam|bacha|kaat)(?: karu| karoon| kar sakta| sakta| sakti)?|kaise (?:bachau|bachaun|bachaye|kam karu)|" +
            "क्या (?:करूं|करूँ|करू|करें|कर सकता|कर सकती)|(?:कहां|कहाँ) (?:कम|कमी|बचत|कटौती|बचा)|कैसे (?:बचाऊं|बचाऊँ|बचाएं|कम करूं|कम करूँ)",
    )
    private val WHEN = word("when|kab|कब")
    private val CUE = word(
        "spend|spends|spent|spending|expenses?|budgets?|limits?|overspend|overspent|overspending|cost|money|kharch|kharcha|kharche|" +
            "paisa|paise|habits?|aadat(?:ein)?|category|categories|purchases?|payments?|खर्च|खर्चा|खर्चे|बजट|पैसा|पैसे|लिमिट|आदत(?:ें)?|भुगतान|श्रेणी",
    )

    /** Subjects other playbooks own: affordability, balances, income, savings, planning a budget, saved entries. */
    private val OTHER_SUBJECT = word(
        "afford|can i (?:buy|spend|get)|balance|salary|income|earn(?:ed)?|savings?|saved|net worth|(?:set|plan|suggest|make|create) " +
            "(?:\\w+ ){0,3}budget|delete|undo|remind|export|khareed sakt[ai]|le sakt[ai]|bana do|banao|balance kitna|" +
            "खरीद सकत[ाी]|ले सकत[ाी]|बैलेंस|आय|बचत हुई|बजट बना(?:ओ| दो)",
    )
    private val FIXED_WORDS = word("fixed(?: payments?| costs?| spends?| kharche?)?|committed|bandhe kharche|तय (?:भुगतान|खर्च)|फिक्स(?:्ड)?")

    private val EXCLUDE_BEFORE = Regex(
        """(?:apart from|excluding|exclude|except(?: for)?|other than|without|leaving out|leave out|ignoring|ignore|not counting|besides)""" +
            """(?: the| my)?(?: [\p{L}\p{M}]+ (?:and|aur|और|&))* ?$""",
    )
    private val EXCLUDE_AFTER = Regex(
        """^(?: [\p{L}\p{M}]+)??(?: (?:and|aur|और) [\p{L}\p{M}]+)?(?: ko| को)? ?(?:chhod ?ke|chhod ?kar|chod ?ke|chod ?kar|chhodke|""" +
            """chhodkar|chodkar|ke alawa|ke alaawa|ke bina|ke siwa|hata ?ke|hata ?kar|nikal ?ke|""" +
            """छोडकर|छोड कर|छोड के|के अलावा|के बिना|के सिवा|हटाकर|हटा कर)(?![\p{L}\p{M}])""",
    )

    private val FIRST_DAYS = Regex(
        """(?:first|pehle|pahle|shuru ke|पहले|शुरू के) (\d{1,2}) (?:days?|din|दिन)|(\d{1,2}) (?:days?|din|दिन) (?:of the (?:month|period))""",
    )
    private val LAST_PERIOD = word("last month|last period|pichle mahine|pichhle mahine|pichle month|पिछले महीने")
    private val THIS_PERIOD = word("this month|this period|is mahine|इस महीने")
    private val WEEKEND = word("weekends?|वीकेंड|सप्ताहांत|शनिवार रविवार")
    private val WEEKDAY = word("weekdays?|working days|वीकडे|कामकाजी दिन(?:ों)?")
    private val USUAL = word("than usual|usually|normally|my usual|usual se|aam taur|आम तौर|हमेशा से|सामान्य से")
    private val VERSUS_LAST = word(
        "(?:than|vs|versus|compared (?:to|with)) (?:the )?last (?:month|period)|pichle mahine se|pichhle mahine se|पिछले महीने से|पिछले महीने के मुकाबले",
    )
    private val WEEKLY = word(
        "(?:one|a|single) bad week|pattern or|just one week|week by week|(?:ek|sirf ek) (?:kharab|bura) (?:hafta|week)|" +
            "(?:pattern|aadat) hai ya|हर हफ्ते या|(?:एक|सिर्फ एक) (?:खराब|बुरा) हफ्ता|आदत है या",
    )

    private val TELL_MORE = Regex(
        """(?:please )?(?:tell me more|more details?|more|go on|aur batao|aur bataiye|thoda aur batao|और बताओ|और बताइए|और जानकारी(?: दो)?)(?: please)?""",
    )
    private val FOLLOW_CUE =
        Regex("""^(?:and|what about|how about|aur|और|only|just|sirf|सिर्फ)(?![\p{L}\p{M}])|(?<![\p{L}\p{M}])(?:ka kya|ke baare|का क्या)$""")
    private val ANY_ONE_OFF = setOf("one", "purchase", "spend", "expense", "payment", "wala", "wali", "kharch", "kharcha", "खर्च", "वाला", "वाले")
    private val WITHOUT_THAT = listOf(
        Regex("""(?:without|excluding|except|apart from|ignore|leave out) (?:that|the) (?:one off ?)?([\p{L}\p{M}]+)"""),
        Regex("""(?:woh|wo|us) (?:ek baar )?([\p{L}\p{M}]+)(?: ko)? (?:hata|chhod|chod|ke bina|ke alawa|nikal)"""),
        Regex("""(?:उस|वह|वो) (?:एक बार )?([\p{L}\p{M}]+)(?: को)? (?:के बिना|के अलावा|छोडकर|हटाकर|हटा)"""),
    )
}
