package app.pennypulse.core.ai.privacy

import app.pennypulse.domain.chat.DataRow
import app.pennypulse.domain.money.MoneyFormatter

// LLD 09 §2, inbound: the reply arrives in chunks with placeholders in it. A placeholder split across two chunks is held back until
// it is whole; every placeholder is swapped for the value kept on the phone; one the table does not know makes the answer fail.

/** A reply with its placeholders filled. [unknown] lists placeholders this request never sent: the answer must not be shown. */
data class Filled(val text: String, val unknown: List<String>)

object Unmasker {
    private val TYPES = PlaceholderType.entries.joinToString("|") { it.name }

    /** `{ACCOUNT_1}`, or `ACCOUNT_1` when a model drops the braces. */
    internal val TOKEN = Regex("""\{($TYPES)_(\d+)\}|(?<![\p{L}\d_])($TYPES)_(\d+)(?![\p{L}\d_])""")

    fun fill(
        text: String,
        table: TokenTable,
    ): Filled {
        val unknown = mutableListOf<String>()
        val out = TOKEN.replace(text) { m ->
            val name = if (m.groupValues[1].isNotEmpty()) "${m.groupValues[1]}_${m.groupValues[2]}" else "${m.groupValues[3]}_${m.groupValues[4]}"
            when (val held = table.valueOf(name)) {
                is Held.Amount -> MoneyFormatter.format(held.money)
                is Held.Text -> held.text
                null -> m.value.also { unknown += name }
            }
        }
        return Filled(out, unknown.distinct())
    }

    /** Each placeholder in [text] that [table] holds, once, with the value the phone fills in (the trace's "Then, on this phone"). */
    fun swaps(
        text: String,
        table: TokenTable,
    ): List<DataRow> = placeholders(text).distinct().filter { table.valueOf(it) != null }.map { DataRow(it, fill("{$it}", table).text) }

    /** The placeholders in a text, in order. */
    fun placeholders(text: String): List<String> =
        TOKEN.findAll(text).map { m ->
            if (m.groupValues[1].isNotEmpty()) "${m.groupValues[1]}_${m.groupValues[2]}" else "${m.groupValues[3]}_${m.groupValues[4]}"
        }.toList()
}

/**
 * Fills a streamed reply chunk by chunk. [push] returns the text that is safe to show now; the tail that could still be the start
 * of a placeholder (`{ACC`, `ACCOUNT_`) waits for the next chunk. [finish] returns the rest. [unknown] gathers placeholders the
 * table does not know; [masked] is the whole reply as the model wrote it, for the number guard and the masked history.
 */
class StreamUnmasker(private val table: TokenTable) {
    private val pending = StringBuilder()
    private val all = StringBuilder()
    private val missing = linkedSetOf<String>()

    val unknown: List<String> get() = missing.toList()
    val masked: String get() = all.toString()

    fun push(chunk: String): String {
        all.append(chunk)
        pending.append(chunk)
        val cut = safeEnd(pending)
        val ready = pending.substring(0, cut)
        pending.delete(0, cut)
        return fillPart(ready)
    }

    fun finish(): String {
        val rest = pending.toString()
        pending.clear()
        return fillPart(rest)
    }

    private fun fillPart(text: String): String {
        val filled = Unmasker.fill(text, table)
        missing += filled.unknown
        return filled.text
    }

    /** Where the text stops being safe: at an open `{` with no `}` after it, or at a trailing run that may grow into a placeholder. */
    private fun safeEnd(buf: CharSequence): Int {
        val open = buf.lastIndexOf('{')
        if (open >= 0 && buf.indexOf('}', open) < 0) return open
        var i = buf.length
        while (i > 0 && (buf[i - 1].isUpperCase() || buf[i - 1].isDigit() || buf[i - 1] == '_')) i--
        val tail = buf.substring(i)
        return if (tail.isNotEmpty() && couldGrow(tail)) i else buf.length
    }

    private fun couldGrow(tail: String): Boolean {
        val letters = tail.takeWhile { it.isUpperCase() }
        if (letters.isEmpty()) return false
        return PlaceholderType.entries.any { it.name.startsWith(letters) }
    }
}
