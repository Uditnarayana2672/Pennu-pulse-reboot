package app.pennypulse.core.ai.prepare

import app.pennypulse.domain.ai.AccountOption
import app.pennypulse.domain.ai.AmountCandidate
import app.pennypulse.domain.ai.DateCandidate
import app.pennypulse.domain.ai.PreparedInput

/**
 * What code alone can say about one typed entry ("Noodles 125 HDFC"), whichever model reads it: where a line holds several entries,
 * which numbers are counts and not money, which account the words name, and what is left over as the entry's description.
 */
object LogLine {
    /** "noodles 125, auto 40" is two entries; "rice, dal 200" is one. Split only when every piece has a number of its own. */
    fun split(line: String): List<String> {
        val pieces = line.split(SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }
        return if (pieces.size > 1 && pieces.all { p -> p.any(Char::isDigit) }) pieces else listOf(line.trim())
    }

    /**
     * A line that runs several entries together without commas ("eggs 25rs maggie 150soup 2000"), split where name and price take
     * turns: always name then price, or always price then name, at least twice. Anything else stays one piece, so a count, a date or
     * "2 x 40" is never cut apart.
     */
    fun items(line: String): List<String> {
        val words = line.split(SPACES).filter { it.isNotEmpty() }.flatMap(::unglue)
        val tokens = mutableListOf<Pair<String, Boolean>>() // text to is-a-price
        for (w in words) {
            val bare = w.lowercase()
            val price = PRICE.matchEntire(bare)
            val last = tokens.lastOrNull()
            when {
                price != null -> {
                    if (price.groupValues[1].replace(",", "").toBigDecimal() < MIN_PRICE) return listOf(line)
                    tokens += w to true
                }
                // "rs 25" and "25 rs" are one price.
                bare in CURRENCY -> tokens += w to false
                bare in SIGNS || bare in MONTHS || (last?.second == true && bare in UNITS) -> return listOf(line)
                else -> tokens += w to false
            }
        }
        val runs = runs(tokens)
        val first = runs.firstOrNull()?.second ?: return listOf(line)
        val alternates = runs.size >= MIN_RUNS && runs.size % 2 == 0 && runs.indices.all { runs[it].second == (first == (it % 2 == 0)) }
        if (!alternates) return listOf(line)
        return runs.chunked(2).map { pair -> pair.flatMap { it.first }.joinToString(" ") }
    }

    /** Neighbouring words of one sort, name or price, as one run; a currency word goes with its price. */
    private fun runs(tokens: List<Pair<String, Boolean>>): List<Pair<List<String>, Boolean>> {
        val runs = mutableListOf<Pair<MutableList<String>, Boolean>>()
        tokens.forEachIndexed { i, (text, isPrice) ->
            val currency = text.lowercase() in CURRENCY
            val joinsPrice = currency && (tokens.getOrNull(i + 1)?.second == true || runs.lastOrNull()?.second == true)
            val last = runs.lastOrNull()
            when {
                joinsPrice && last?.second == true -> last.first += text
                joinsPrice -> Unit // taken with the price that follows
                !isPrice && last != null && !last.second -> last.first += text
                isPrice && tokens.getOrNull(i - 1)?.first?.lowercase() in CURRENCY && last?.second != true ->
                    runs += mutableListOf(tokens[i - 1].first, text) to true
                else -> runs += mutableListOf(text) to isPrice
            }
        }
        return runs
    }

    /** "150soup" is a price and a name typed together; "25rs", "2kg" and "5star" are not. */
    private fun unglue(word: String): List<String> {
        val m = GLUED.matchEntire(word) ?: return listOf(word)
        val (number, name) = m.destructured
        val lower = name.lowercase()
        return if (lower in UNITS || lower in CURRENCY || number.length < 2) listOf(word) else listOf(number, name)
    }

    /**
     * The candidates of one entry with the misleading ones gone: "15 Dec" is its date, not ₹15; the 2 of "2 coffee 80" and of
     * "milk 2 packets 60" is a count; "2 x 40" is worth its product. Nothing is invented: this only removes, or moves a day to the dates.
     */
    fun clean(input: PreparedInput): PreparedInput {
        val days = input.dateRanges.filter { it.from != null && it.from == it.to }
        val dayWords = days.flatMap { it.words }.toSet()
        var amounts = input.amounts.filter { a -> a.words.none { it in dayWords } }
        val products = amounts.filter { it.computed && it.words.none { w -> key(input, w) in REST } }
        if (products.isNotEmpty()) {
            amounts = amounts.filter { a -> a in products || products.none { p -> a.words.any { it in p.words } } }
        }
        val plain = amounts.filter { !it.computed }
        amounts = amounts.filterNot { a -> !a.computed && !a.strong && isCount(a, plain, input) }
        val dates = input.dates + days.mapIndexed { i, d -> DateCandidate("d${input.dates.size + i + 1}", checkNotNull(d.from), d.words) }
        return input.copy(amounts = amounts, dates = dates)
    }

    private fun isCount(
        a: AmountCandidate,
        plain: List<AmountCandidate>,
        input: PreparedInput,
    ): Boolean {
        if (plain.none { it.id != a.id && it.words.first > a.words.last } || a.value.minor > MAX_COUNT_MINOR) return false
        val after = a.words.last + 1
        if (key(input, after) in UNITS) return true
        // "2 coffee 80": a small number that opens the entry, with the money at its end. "20 auto 50 lunch" ends in a word: both are money.
        val endsWithMoney = plain.last().words.last == input.words.lastIndex || plain.last().strong
        return a.words.first == 0 && plain.none { after in it.words } && endsWithMoney
    }

    /** The one account the words of [range] name, and the words that name it; null when none or more than one fits. */
    fun account(
        input: PreparedInput,
        range: IntRange,
    ): Named? {
        val named = accounts(input, range)
        return named.singleOrNull() ?: named.maxByOrNull { it.words.size }?.takeIf { top -> named.count { it.words.size == top.words.size } == 1 }
    }

    /** Every account named in [range]; two of them make it a move between accounts. */
    fun accounts(
        input: PreparedInput,
        range: IntRange,
    ): List<Named> =
        input.accounts.mapNotNull { a ->
            val aliases = input.learned.filter { it.targetId == a.id }.map { it.word.lowercase() }
            val tokens = tokens(a)
            val strong = tokens.filter { it !in GENERIC }.ifEmpty { tokens }.toSet()
            val hits = range.filter { i -> key(input, i).let { it in strong || it in aliases } }
            if (hits.isEmpty()) return@mapNotNull null
            // "HDFC bank", "my HDFC card": the plain words around the name belong to it.
            val all = hits.toMutableSet()
            for (h in hits) {
                var i = h + 1
                while (i in range && key(input, i) in GENERIC) all += i++
                i = h - 1
                while (i in range && key(input, i) in GENERIC) all += i--
            }
            Named(a.id, all.sorted())
        }

    data class Named(val id: String, val words: List<Int>)

    /** What the entry is for, in the person's own words: [range] without its amount, currency, date, time, account and small words. */
    fun noteWords(
        input: PreparedInput,
        range: IntRange,
        amountId: String?,
        accountId: String?,
    ): List<Int> {
        val gone = mutableSetOf<Int>()
        input.amounts.firstOrNull { it.id == amountId }?.let { a ->
            gone += if (a.computed) a.words.filter { i -> key(input, i).let { k -> k.any(Char::isDigit) || k in SIGNS } } else a.words.toList()
        }
        range.filter { key(input, it).trimEnd('.') in CURRENCY }.forEach { gone += it }
        input.dates.forEach { gone += it.words }
        input.times.forEach { gone += it.words }
        input.justNow.forEach { gone += it }
        accounts(input, range).firstOrNull { it.id == accountId }?.let { gone += it.words }
        // "noodles for 125 from HDFC": the small word that led to something taken out goes with it.
        for (i in range.reversed()) if (i + 1 in gone && key(input, i) in SMALL) gone += i
        val left = range.filter { it !in gone }
        return left.dropWhile { key(input, it) in SMALL }.dropLastWhile { key(input, it) in SMALL }
    }

    private fun tokens(a: AccountOption) = WORD.findAll(a.name.lowercase()).map { it.value }.toList()

    private fun key(
        input: PreparedInput,
        i: Int,
    ): String = input.words.getOrNull(i)?.text?.lowercase().orEmpty()

    private val SEPARATOR = Regex(""",(?!\d)|;|\s\+\s|\s&\s""")
    private val SPACES = Regex("""\s+""")
    private val PRICE = Regex("""(?:₹|rs\.?)?(\d[\d,]*(?:\.\d{1,2})?)(?:rs|/-)?""")
    private val GLUED = Regex("""(\d{2,})(\p{L}{3,})""")
    private val MIN_PRICE = java.math.BigDecimal(5)
    private const val MIN_RUNS = 4
    private val MONTHS = setOf(
        "jan", "january", "feb", "february", "mar", "march", "apr", "april", "may", "jun", "june", "jul", "july", "aug", "august", "sep",
        "sept", "september", "oct", "october", "nov", "november", "dec", "december",
    )
    private val WORD = Regex("""[\p{L}\p{M}\p{N}]+""")
    private const val MAX_COUNT_MINOR = 5_000L
    private val REST = setOf("rest", "remaining", "baaki", "baki", "bacha", "baqi")
    private val SIGNS = setOf("x", "×", "*", "into", "each", "per", "wala", "wali", "wale", "har", "piece", "pc")
    private val UNITS = setOf(
        "pc", "pcs", "piece", "pieces", "kg", "kgs", "g", "gm", "gms", "gram", "grams", "l", "ltr", "litre", "litres", "liter", "liters", "ml",
        "packet", "packets", "pack", "packs", "plate", "plates", "cup", "cups", "glass", "bottle", "bottles", "dozen", "nos", "no", "box", "boxes",
        "km", "kms", "ticket", "tickets", "people", "persons",
    )
    private val CURRENCY = setOf("₹", "rs", "inr", "rupees", "rupee", "rupaye", "bucks", "/-")
    private val GENERIC = setOf(
        "bank", "account", "acc", "a/c", "ac", "card", "wallet", "savings", "saving", "current", "salary", "credit", "debit", "upi", "my", "main", "primary",
    )

    /** Words that join an entry together and never say what it was for; dropped at its ends and before what was taken out. */
    private val SMALL = setOf(
        "i", "a", "an", "the", "for", "on", "at", "in", "to", "of", "from", "via", "by", "using", "with", "through", "and", "was", "is", "it", "this",
        "spent", "spend", "paid", "pay", "bought", "buy", "gave", "got", "received", "receive", "had", "ate", "took", "cost", "costs", "add", "log", "=",
        "-", "–", ":", "ka", "ke", "ki", "ko", "me", "mein", "pe", "par", "se", "hai", "liye", "liya", "kharch", "kharcha", "kiye", "kiya", "diye", "diya",
        "lage", "laga", "gaye", "gaya", "hua", "hue", "maine",
    )
}
