package app.pennypulse.core.ailocal

import app.pennypulse.domain.ai.Confidence
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.io.File
import kotlinx.coroutines.delay

/**
 * The rule model (P13 part I): a stand-in model file, `pp-rule-model 1`, that answers the same decision questions as Laya with fixed
 * rules. It exists so the whole local path (load, self-test, understand, fall back) can be tried on a phone before a trained model and
 * its runtime library exist (Phase 0 answer b). It is not a product feature and is not meant to be good. File format, one key per line:
 *
 * ```
 * pp-rule-model 1
 * id rules-0.1
 * delay_ms 0
 * ```
 * `delay_ms` slows every pass down, to try the 2 s limit and the speed check.
 */
object RuleModelRuntime : ModelRuntime {
    const val HEADER = "pp-rule-model 1"

    fun reads(file: File): Boolean = file.isFile && file.bufferedReader().use { it.readLine()?.trim() == HEADER }

    override suspend fun load(file: File): PennyResult<LoadedModel> {
        val lines = runCatching { file.readLines() }.getOrElse { return PennyResult.Err(PennyError.Unexpected("model_unreadable")) }
        if (lines.firstOrNull()?.trim() != HEADER) return PennyResult.Err(PennyError.Unexpected("model_format"))
        val keys = lines.drop(1).mapNotNull { l -> l.trim().split(' ', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1].trim() } }.toMap()
        val id = keys["id"] ?: return PennyResult.Err(PennyError.Unexpected("model_format"))
        return PennyResult.Ok(RuleModel(id, keys["delay_ms"]?.toLongOrNull() ?: 0L))
    }
}

/** The rules themselves, also used directly by tests. */
class RuleModel(override val id: String, private val delayMs: Long = 0) : LoadedModel {
    override suspend fun answer(
        state: String,
        questions: List<Question>,
    ): List<Choice> {
        if (delayMs > 0) delay(delayMs)
        val s = ModelState.parse(state)
        return questions.map { q -> pick(s, q) }
    }

    override fun close() = Unit

    private fun pick(
        s: ModelState,
        q: Question,
    ): Choice {
        val name = q.id.substringBefore('[')
        val words = q.context.lowercase().split(' ').filter { it.isNotBlank() }
        return when (name) {
            "cut_before" -> cut(s, q.id.index())
            "intent" -> intent(s, q, words)
            "direction" -> byLabel(q, if (isIncome(words)) "income" else "expense", SURE)
            "amount" -> amount(q, words)
            "category" -> category(q, words)
            "account" -> q.options.indexOfFirst { it.label.lowercase() in words }.takeIf { it >= 0 }?.let { Choice(it, Confidence(SURE)) }
                ?: byId(q, NOT_SAID, SURE)
            "date" -> q.options.indexOfFirst { it.id != NOT_SAID }.takeIf { it >= 0 }?.let { Choice(it, Confidence(SURE)) } ?: byId(q, NOT_SAID, SURE)
            "workflow" -> q.options.indexOfFirst { it.id != NONE }.takeIf { it >= 0 }?.let { Choice(it, Confidence(LIKELY)) } ?: byId(q, NONE, SURE)
            "simple_read" -> byId(q, "no", SURE)
            else -> Choice(0, Confidence(0))
        }
    }

    /** "got 500 from mum" is money in; "got noodles 125" is not. */
    private fun isIncome(words: List<String>): Boolean =
        words.any { it in INCOME } || words.withIndex().any { (i, w) -> w == "got" && words.getOrNull(i + 1)?.any(Char::isDigit) == true }

    /**
     * A new part starts after an amount when another amount still follows ("auto 250 dinner 300"); when the amounts come first
     * ("250 auto 300 dinner") it starts at each amount instead.
     */
    private fun cut(
        s: ModelState,
        gap: Int,
    ): Choice {
        val amountFirst = s.amounts.any { it.first == 0 } && s.amounts.none { it.last == s.words.lastIndex }
        if (amountFirst) return Choice(if (s.amounts.any { it.first == gap }) 1 else 0, Confidence(SURE))
        val endsAmount = s.amounts.any { it.last == gap - 1 }
        val moreLater = s.amounts.any { it.first >= gap }
        return Choice(if (endsAmount && moreLater) 1 else 0, Confidence(SURE))
    }

    private fun intent(
        s: ModelState,
        q: Question,
        words: List<String>,
    ): Choice {
        val range = q.id.range()
        val hasAmount = range != null && s.amounts.any { it.first in range }
        val asks = words.any { it in QUESTION_WORDS } || q.context.contains('?')
        val pick = when {
            asks -> "question"
            hasAmount -> "log"
            else -> "unclear"
        }
        return byId(q, pick, if (pick == "unclear") UNSURE else SURE)
    }

    /** The amount the words say was paid ("220 diye"); one amount is sure, several without a paid word are not. */
    private fun amount(
        q: Question,
        words: List<String>,
    ): Choice {
        val candidates = q.options.withIndex().filter { it.value.id != NONE && it.value.id != NOT_PAID }
        if (candidates.isEmpty()) return byId(q, NONE, SURE)
        if (candidates.size == 1) return Choice(candidates[0].index, Confidence(SURE))
        val paid = candidates.firstOrNull { c -> words.indexOf(c.value.label.lowercase()).let { it >= 0 && words.getOrNull(it + 1) in PAID } }
        return paid?.let { Choice(it.index, Confidence(SURE)) } ?: Choice(candidates[0].index, Confidence(UNSURE))
    }

    /**
     * The category the words name ("snacks" for "Lunch + Snacks"), else the one their kind of thing usually goes in ("noodles" is
     * food). Two that fit equally well are not sure: a wrong category is worse than being asked.
     */
    private fun category(
        q: Question,
        words: List<String>,
    ): Choice {
        val said = words.map(::stem).toSet()
        val text = q.context.lowercase()
        // The longest name said: "outside food" before "food".
        val full = q.options.withIndex().filter { (_, o) ->
            val label = o.label.lowercase()
            o.id != NONE && (label in words || (' ' in label && label in text))
        }.maxByOrNull { it.value.label.length }
        if (full != null) return Choice(full.index, Confidence(SURE))
        val hits = q.options.map { o -> if (o.id == NONE) 0 else labelWords(o.label).count { it in said } }
        val most = hits.max()
        if (most > 0) return if (hits.count { it == most } == 1) Choice(hits.indexOf(most), Confidence(SURE)) else byId(q, NONE, UNSURE)
        val group = GROUPS.firstOrNull { g -> g.things.any { it in said } } ?: return byId(q, NONE, UNSURE)
        for (name in group.names) {
            val fits = q.options.indices.filter { i -> q.options[i].id != NONE && name in labelWords(q.options[i].label) }
            // "Food" itself before "Food for the dog".
            fits.minByOrNull { labelWords(q.options[it].label).size }?.let { return Choice(it, Confidence(LIKELY)) }
        }
        return byId(q, NONE, UNSURE)
    }

    private fun byId(
        q: Question,
        id: String,
        permille: Int,
    ): Choice = Choice(q.options.indexOfFirst { it.id == id }.coerceAtLeast(0), Confidence(permille))

    private fun byLabel(
        q: Question,
        label: String,
        permille: Int,
    ): Choice = Choice(q.options.indexOfFirst { it.label == label }.coerceAtLeast(0), Confidence(permille))

    private fun String.index(): Int = substringAfter('[').substringBefore(']').toIntOrNull() ?: 0

    /** `intent[0:2-4]`: the segment's word range after the colon. */
    private fun String.range(): IntRange? =
        substringAfter(':', "").substringBefore(']').split('-').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 }?.let { it[0]..it[1] }

    internal companion object {
        const val SURE = 900
        const val LIKELY = 700
        const val UNSURE = 400
        const val NONE = "none"
        const val NOT_SAID = "not_said"
        const val NOT_PAID = "not_paid"
        val INCOME = setOf(
            "salary", "received", "credited", "refund", "refunded", "cashback", "bonus", "stipend", "mila", "mile", "aaya", "aaye", "मिला", "मिले", "सैलरी",
        )
        val PAID = setOf("diye", "diya", "paid", "दिए", "दिया")
        val QUESTION_WORDS = setOf("how", "what", "where", "which", "kitna", "kitne", "kya", "kahan", "kaha", "कितना", "कितने", "क्या", "कहाँ")
        const val MIN_PLURAL = 3
        val WORD = Regex("""[\p{L}\p{M}\p{N}]+""")

        /** What a category's name says goes in it. */
        fun labelWords(label: String): Set<String> =
            WORD.findAll(label.lowercase()).map { it.value }.filter { it !in VAGUE }.map(::stem).toSet()

        /** "eggs" and "egg" are one word here. */
        fun stem(word: String): String =
            word.trim('.', ',').let { if (it.length > MIN_PLURAL && it.endsWith('s') && !it.endsWith("ss")) it.dropLast(1) else it }

        /** Words of a category's name that say nothing about what goes in it. */
        val VAGUE =
            setOf("and", "the", "my", "for", "of", "other", "others", "misc", "expense", "expenses", "money", "view", "unexpected", "general", "personal")

        /** Things that nearly always go in one kind of category, and the names that category may have, best first. */
        class Group(val names: List<String>, things: String) {
            val things = things.split(' ').map(::stem).toSet()
        }

        val GROUPS = listOf(
            Group(
                listOf("transport", "travel", "commute", "fuel", "vehicle"),
                "auto uber ola rapido petrol diesel fuel metro bu bus taxi cab train rickshaw parking toll fastag flight ऑटो",
            ),
            Group(
                listOf("food", "dining", "eating", "restaurant", "meal", "snack", "lunch"),
                "lunch dinner breakfast brunch khana chai tea coffee nashta noodle maggi pizza burger biryani biriyani roll momo sandwich pasta dosa idli " +
                    "vada samosa pakoda puri panipuri pani-puri chaat paratha roti thali meal snack cake juice shake lassi icecream chips biscuit " +
                    "chocolate swiggy zomato restaurant cafe canteen mess tiffin hotel shawarma chowmein manchurian paneer chicken fish mutton खाना चाय",
            ),
            Group(
                listOf("grocery", "groceries", "grocerie", "kirana", "ration", "food"),
                "milk doodh vegetable veggie sabzi sabji fruit egg rice dal atta oil sugar bread curd dahi onion potato tomato banana apple grocery " +
                    "grocerie kirana ration blinkit zepto bigbasket instamart dmart",
            ),
            Group(
                listOf("bill", "utilitie", "utility", "recharge", "phone", "internet"),
                "electricity recharge wifi broadband internet gas cylinder water jio airtel postpaid prepaid dth bijli",
            ),
            Group(
                listOf("health", "medical", "medicine"),
                "medicine medicines doctor hospital pharmacy chemist tablet dawai dawa clinic dentist apollo pharmeasy",
            ),
            Group(listOf("entertainment", "fun", "leisure", "subscription"), "movie cinema netflix hotstar spotify prime bookmyshow concert game"),
            Group(
                listOf("clothing", "clothe", "shopping", "apparel"),
                "shirt tshirt t-shirt jean kurta saree dres dress shoe slipper chappal sock jacket kapda kapde myntra",
            ),
            Group(listOf("shopping"), "amazon flipkart meesho ajio"),
            Group(listOf("care", "grooming", "beauty", "salon"), "haircut salon parlour parlor barber shampoo soap facewash trimming"),
            Group(listOf("rent", "housing", "accomodation", "accommodation", "home"), "rent hostel pg kiraya"),
            Group(listOf("education", "study", "school", "college"), "book course tuition exam college school fee stationery pen notebook"),
        )
    }
}

/** The message as the local understander writes it for a model: words, and where each amount and date candidate sits. */
data class ModelState(val words: List<String>, val amounts: List<IntRange>, val dates: List<IntRange>) {
    companion object {
        fun parse(text: String): ModelState {
            val words = mutableListOf<String>()
            val amounts = mutableListOf<IntRange>()
            val dates = mutableListOf<IntRange>()
            text.lineSequence().forEach { line ->
                val p = line.split(' ')
                when (p.firstOrNull()) {
                    "w" -> words += p.drop(2).joinToString(" ")
                    "a" -> p.getOrNull(2)?.toIntOrNull()?.let { from -> p.getOrNull(3)?.toIntOrNull()?.let { to -> amounts += from..to } }
                    "d" -> p.getOrNull(2)?.toIntOrNull()?.let { from -> p.getOrNull(3)?.toIntOrNull()?.let { to -> dates += from..to } }
                }
            }
            return ModelState(words, amounts, dates)
        }
    }
}
