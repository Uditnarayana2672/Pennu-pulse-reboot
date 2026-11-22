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
            "direction" -> byLabel(q, if (words.any { it in INCOME }) "income" else "expense", SURE)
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

    /** A new part starts after an amount when another amount still follows ("auto 250 dinner 300"). */
    private fun cut(
        s: ModelState,
        gap: Int,
    ): Choice {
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

    private fun category(
        q: Question,
        words: List<String>,
    ): Choice {
        val byName = q.options.indexOfFirst { o -> o.label.lowercase() in words }
        if (byName >= 0) return Choice(byName, Confidence(SURE))
        val group = words.firstNotNullOfOrNull { KEYWORDS[it] }
        val byGroup = group?.let { g -> q.options.indexOfFirst { it.label.lowercase() == g } } ?: -1
        return if (byGroup >= 0) Choice(byGroup, Confidence(LIKELY)) else byId(q, NONE, UNSURE)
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

    private companion object {
        const val SURE = 900
        const val LIKELY = 700
        const val UNSURE = 400
        const val NONE = "none"
        const val NOT_SAID = "not_said"
        const val NOT_PAID = "not_paid"
        val INCOME = setOf("salary", "received", "got", "mila", "mile", "aaya", "aaye", "मिला", "मिले", "सैलरी")
        val PAID = setOf("diye", "diya", "paid", "दिए", "दिया")
        val QUESTION_WORDS = setOf("how", "what", "where", "which", "kitna", "kitne", "kya", "kahan", "kaha", "कितना", "कितने", "क्या", "कहाँ")
        val KEYWORDS = mapOf(
            "auto" to "transport", "uber" to "transport", "ola" to "transport", "petrol" to "transport", "metro" to "transport", "bus" to "transport",
            "lunch" to "food", "dinner" to "food", "breakfast" to "food", "khana" to "food", "chai" to "food", "coffee" to "food", "nashta" to "food",
            "खाना" to "food", "चाय" to "food", "ऑटो" to "transport",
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
