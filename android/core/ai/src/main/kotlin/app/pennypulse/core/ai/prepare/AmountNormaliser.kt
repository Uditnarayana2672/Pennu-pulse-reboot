package app.pennypulse.core.ai.prepare

import app.pennypulse.core.ai.privacy.Numbers
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.Word
import app.pennypulse.domain.money.Money
import java.math.BigDecimal

/**
 * Every amount a message could mean, found once by code for every model (LLD 21 §4, D2, PP-D100). A model only ever picks one of
 * these by id; it never writes a number. Reads digits ("250", "1,23,456", "1.5k", "₹250", "250/-"), number words in English,
 * Hinglish and Hindi ("two fifty", "dedh sau", "saade teen hazaar", "ढाई लाख"), Devanagari digits, and words and digits mixed
 * ("2 hazaar"). Adds computed candidates: a product ("2x150", "3 chai 15 wala") and a remainder ("1000 ... rest shopping").
 * Which candidate is right is never decided here (LLD 21 §3).
 */
object AmountNormaliser {
    data class Found(val value: Money, val words: IntRange, val strong: Boolean = false, val computed: Boolean = false)

    private val CURRENCY = setOf("₹", "rs", "inr", "rupees", "rupee", "rupaye", "rupaiye", "rupay", "rupya", "rupiya", "bucks", "रुपये", "रुपए", "रुपया", "रु")
    private val PRODUCT_SIGN = setOf("x", "×", "*", "into")
    private val EACH = setOf("each", "per", "wala", "wali", "wale", "har", "ek", "piece", "pc", "वाला", "वाली", "हर", "प्रति")
    private val REST = setOf("rest", "remaining", "baaki", "baki", "bacha", "baqi", "बाकी", "बाक़ी")
    private val AND = setOf("and")
    private val DIGITS = Regex("""(\d{1,3}(?:,\d{2,3})+|\d+)(\.\d+)?(k|l|lakh|lac|cr)?""")
    private val PRODUCT = Regex("""(\d+)[x×*](\d+(?:\.\d+)?)""")
    private val ONE = BigDecimal.ONE
    private val HUNDRED = BigDecimal(100)
    private const val MAX_COUNT = 20
    private const val EACH_GAP = 2

    private sealed interface Token {
        /** A written number; [multiplier] from a suffix ("1.5k"). [marked]: ₹, rs or /- written on the word itself. */
        data class Digits(val value: BigDecimal, val marked: Boolean) : Token

        data class Words(val part: NumberWords.Part, val ambiguous: Boolean) : Token

        data class Product(val a: BigDecimal, val b: BigDecimal, val marked: Boolean) : Token

        data object None : Token
    }

    fun find(
        words: List<Word>,
        language: Language,
    ): List<Found> {
        val latinHindi = language != Language.EN
        val devanagari = language == Language.HI
        val keys = words.map { NumberWords.key(Numbers.asciiDigits(it.text)) }
        val tokens = keys.map { token(it, latinHindi, devanagari) }
        val plain = mutableListOf<Found>()
        val computed = mutableListOf<Found>()
        var i = 0
        while (i < tokens.size) {
            val t = tokens[i]
            val end = if (t is Token.Product) i else runEnd(tokens, keys, i)
            if (t is Token.Product) {
                val strong = t.marked || isCurrency(keys, i - 1) || isCurrency(keys, i + 1)
                money(t.a)?.let { plain += Found(it, i..i, strong) }
                money(t.b)?.let { plain += Found(it, i..i, strong) }
                money(t.a * t.b)?.let { computed += Found(it, i..i, computed = true) }
            } else if (end >= i) {
                val marked = (i..end).any { (tokens[it] as? Token.Digits)?.marked == true }
                val strong = marked || isCurrency(keys, i - 1) || isCurrency(keys, end + 1)
                valueOf(tokens, keys, i, end)?.let(::money)?.let { plain += Found(it, i..end, strong) }
            }
            i = maxOf(end, i) + 1
        }
        computed += products(keys, plain)
        computed += remainder(keys, plain)
        return (plain + computed).sortedWith(compareBy({ it.computed }, { it.words.first }))
    }

    private fun token(
        key: String,
        latinHindi: Boolean,
        devanagari: Boolean,
    ): Token {
        var k = key
        var marked = false
        for (prefix in listOf("₹", "rs.", "rs", "inr")) {
            if (k.startsWith(prefix) && k.length > prefix.length && k[prefix.length].isDigit()) {
                k = k.removePrefix(prefix)
                marked = true
            }
        }
        for (suffix in listOf("/-", "₹", "rs", "rupees")) {
            if (k.endsWith(suffix) && k.length > suffix.length && k[k.length - suffix.length - 1].isDigit()) {
                k = k.removeSuffix(suffix)
                marked = true
            }
        }
        PRODUCT.matchEntire(k)?.let { return Token.Product(BigDecimal(it.groupValues[1]), BigDecimal(it.groupValues[2]), marked) }
        DIGITS.matchEntire(k)?.let { m ->
            val base = BigDecimal(m.groupValues[1].replace(",", "") + m.groupValues[2])
            val value = when (m.groupValues[3]) {
                "k" -> base * BigDecimal(1_000)
                "l", "lakh", "lac" -> base * BigDecimal(100_000)
                "cr" -> base * BigDecimal(10_000_000)
                else -> base
            }
            return Token.Digits(value, marked)
        }
        val part = NumberWords.part(k, latinHindi, devanagari) ?: return Token.None
        return Token.Words(part, k in NumberWords.AMBIGUOUS)
    }

    /** The last token of the number that starts at [start], or start - 1 when none starts there. */
    private fun runEnd(
        tokens: List<Token>,
        keys: List<String>,
        start: Int,
    ): Int {
        if (!canStart(tokens, start)) return start - 1
        var end = start
        while (end + 1 < tokens.size && continues(tokens, keys, end, end + 1)) end++
        // A trailing "and" or fraction never ends a number.
        while (end > start && (keys[end] in AND || (tokens[end] as? Token.Words)?.part is NumberWords.Part.Fraction)) end--
        return end
    }

    private fun canStart(
        tokens: List<Token>,
        i: Int,
    ): Boolean =
        when (val t = tokens[i]) {
            is Token.Digits -> true
            is Token.Words ->
                when (t.part) {
                    is NumberWords.Part.Unit -> !t.ambiguous || nextIsMultiplier(tokens, i)
                    is NumberWords.Part.Fraction -> i + 1 < tokens.size && tokens[i + 1].let { it is Token.Digits || it is Token.Words }
                    is NumberWords.Part.Multiplier -> false
                }
            else -> false
        }

    private fun nextIsMultiplier(
        tokens: List<Token>,
        i: Int,
    ) = (tokens.getOrNull(i + 1) as? Token.Words)?.part is NumberWords.Part.Multiplier

    /** Can [next] belong to the same number as [prev]? */
    private fun continues(
        tokens: List<Token>,
        keys: List<String>,
        prev: Int,
        next: Int,
    ): Boolean {
        val p = tokens[prev]
        val n = tokens[next]
        if (keys[next] in AND) return p.isPart<NumberWords.Part.Multiplier>() && tokens.getOrNull(next + 1).isPart<NumberWords.Part.Unit>()
        if (n !is Token.Words) return n is Token.Digits && p.isPart<NumberWords.Part.Fraction>()
        return when (n.part) {
            // "do hazaar", "1.5 lakh", "sawa sau"
            is NumberWords.Part.Multiplier -> p is Token.Digits || p is Token.Words
            // "do sau pachas", "two hundred and fifty", "two fifty", "twenty five", "saade teen"
            is NumberWords.Part.Unit -> keys[prev] in AND || (p is Token.Words && (p.part !is NumberWords.Part.Unit || twoFifty(p, n) || tensThenUnit(p, n)))
            // "do lakh saade teen hazaar"
            is NumberWords.Part.Fraction -> p.isPart<NumberWords.Part.Multiplier>()
        }
    }

    private inline fun <reified T : NumberWords.Part> Token?.isPart(): Boolean = (this as? Token.Words)?.part is T

    /** "twenty five" = 25: a tens word followed by a single digit word. */
    private fun tensThenUnit(
        p: Token.Words,
        n: Token.Words,
    ): Boolean {
        val a = (p.part as? NumberWords.Part.Unit)?.value ?: return false
        val b = (n.part as NumberWords.Part.Unit).value
        return a.scale() <= 0 && a.toInt() in 20..90 && a.toInt() % 10 == 0 && b.scale() <= 0 && b.toInt() in 1..9
    }

    /** "two fifty" = 250: a single digit word followed by a tens word (FC-129). */
    private fun twoFifty(
        p: Token.Words,
        n: Token.Words,
    ): Boolean {
        val a = (p.part as? NumberWords.Part.Unit)?.value ?: return false
        val b = (n.part as NumberWords.Part.Unit).value
        return a.scale() <= 0 && a.toInt() in 1..9 && b.scale() <= 0 && b.toInt() in 20..90 && b.toInt() % 10 == 0
    }

    private fun valueOf(
        tokens: List<Token>,
        keys: List<String>,
        start: Int,
        end: Int,
    ): BigDecimal? {
        val acc = Accumulator()
        for (i in start..end) {
            if (keys[i] in AND) continue
            when (val t = tokens[i]) {
                is Token.Digits -> acc.unit(t.value, digits = true)
                is Token.Words ->
                    when (val part = t.part) {
                        is NumberWords.Part.Fraction -> acc.fraction = part.delta
                        is NumberWords.Part.Unit -> acc.unit(part.value, digits = false)
                        is NumberWords.Part.Multiplier -> acc.multiply(part.value)
                    }
                else -> return null
            }
        }
        return acc.value().takeIf { it.signum() > 0 }
    }

    /** Builds one number from its parts, left to right: 'do lakh saade teen hazaar paanch sau' = 2,03,500. */
    private class Accumulator {
        private var total = BigDecimal.ZERO
        private var current: BigDecimal? = null
        var fraction: BigDecimal? = null

        fun unit(
            value: BigDecimal,
            digits: Boolean,
        ) {
            val c = current
            val f = fraction
            fraction = null
            current = when {
                f != null -> value + f
                c == null || digits -> value
                // "two fifty" = 250 (a single digit, then tens, nothing before)
                c.scale() <= 0 && c.toInt() in 1..9 && value.toInt() >= 20 && total.signum() == 0 -> c * HUNDRED + value
                else -> c + value
            }
        }

        fun multiply(m: BigDecimal) {
            // "sawa sau" = 1.25 x 100: a fraction straight before a multiplier applies to one.
            val base = current ?: (ONE + (fraction ?: BigDecimal.ZERO))
            fraction = null
            if (m == HUNDRED) {
                current = base * HUNDRED
            } else {
                total += base * m
                current = null
            }
        }

        fun value(): BigDecimal = total + (current ?: BigDecimal.ZERO)
    }

    private fun money(rupees: BigDecimal): Money? {
        val minor = rupees.multiply(HUNDRED)
        if (minor.stripTrailingZeros().scale() > 0) return null
        val m = Money(minor.toLong())
        return m.takeIf { it.minor > 0 && it <= Money.MAX_ENTRY }
    }

    private fun isCurrency(
        keys: List<String>,
        i: Int,
    ) = i in keys.indices && keys[i].trimEnd('.') in CURRENCY

    /** "2 x 150", "2 coffee 150 each", "3 chai 15 wala": count times price, added as a computed candidate (FC-128). */
    private fun products(
        keys: List<String>,
        plain: List<Found>,
    ): List<Found> {
        val out = mutableListOf<Found>()
        for ((a, b) in plain.zipWithNext()) {
            val count = a.value.minor / 100
            if (a.value.minor % 100 != 0L || count !in 2..MAX_COUNT) continue
            val gap = (a.words.last + 1 until b.words.first).map { keys[it] }
            val sign = gap.size == 1 && gap[0] in PRODUCT_SIGN
            val each = gap.size <= EACH_GAP && keys.getOrNull(b.words.last + 1) in EACH && gap.none { it in PRODUCT_SIGN }
            if (sign || each) out += Found(Money(b.value.minor * count), a.words.first..(if (each) b.words.last + 1 else b.words.last), computed = true)
        }
        return out
    }

    /** "spent 1000 today: auto 200, lunch 300, rest shopping": the first amount minus the others, for "rest" (FC-136). */
    private fun remainder(
        keys: List<String>,
        plain: List<Found>,
    ): List<Found> {
        val rest = keys.indexOfFirst { it in REST }
        if (rest < 0 || plain.size < 3) return emptyList()
        val total = plain.first()
        val parts = plain.drop(1).filter { it.words.first < rest }
        val left = total.value.minor - parts.sumOf { it.value.minor }
        if (parts.size < 2 || left <= 0) return emptyList()
        return listOf(Found(Money(left), rest..rest, computed = true))
    }
}
