package app.pennypulse.domain.note

import app.pennypulse.domain.money.Money

/** Something a freshly read line says: [amount] is null when the line names a thing without its price. */
data class NoteItem(val item: String, val amount: Money?)

/** What the new reading means for the entries the old lines had made. Indexes point into the lists given to [NoteMatcher.match]. */
data class NoteMatches(
    /** New item index to old record: the same entry, possibly with a new amount or wording. */
    val matched: Map<Int, NoteRecord>,
    /** New items with no old entry: to be logged. */
    val added: List<Int>,
    /** Old entries no line says any more: to be removed. */
    val removed: List<NoteRecord>,
)

/**
 * Which new item is which old entry, by the words and the amount only, so an edit changes the original record (and keeps its time)
 * instead of logging a second one. No model: a note has a handful of lines.
 *
 * The passes, strongest first: same words and amount; same words (the amount was corrected); similar words and same amount (a
 * spelling fix); same amount (the thing was renamed); similar words (both changed a little). What is left over is new or removed.
 */
object NoteMatcher {
    fun match(
        old: List<NoteRecord>,
        new: List<NoteItem>,
    ): NoteMatches {
        val matched = mutableMapOf<Int, NoteRecord>()
        val free = old.toMutableList()
        val passes: List<(NoteRecord, NoteItem) -> Boolean> = listOf(
            { o, n -> same(o.item, n.item) && o.amount == n.amount },
            { o, n -> same(o.item, n.item) },
            { o, n -> similar(o.item, n.item) && (n.amount == null || o.amount == n.amount) },
            { o, n -> o.amount == n.amount },
            { o, n -> similar(o.item, n.item) },
        )
        for (pass in passes) {
            new.forEachIndexed { i, item ->
                if (i in matched) return@forEachIndexed
                val hit = free.firstOrNull { pass(it, item) } ?: return@forEachIndexed
                matched[i] = hit
                free.remove(hit)
            }
        }
        return NoteMatches(matched, new.indices.filter { it !in matched }, free)
    }

    private fun words(s: String) = s.lowercase().split(Regex("""[^\p{L}\p{M}\p{N}]+""")).filter { it.isNotEmpty() }

    private fun same(
        a: String,
        b: String,
    ) = words(a) == words(b)

    /** A spelling apart ("magi" and "maggie"), or one says more of the same thing ("biryani" and "chicken biryani"). */
    private fun similar(
        a: String,
        b: String,
    ): Boolean {
        val x = words(a)
        val y = words(b)
        if (x.isEmpty() || y.isEmpty()) return false
        if (x.any { it in y }) return true
        val p = x.joinToString(" ")
        val q = y.joinToString(" ")
        return minOf(p.length, q.length) >= MIN_FUZZY && distance(p, q) <= MAX_EDITS
    }

    private fun distance(
        a: String,
        b: String,
    ): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1)
            next[0] = i
            for (j in 1..b.length) {
                next[j] = minOf(next[j - 1] + 1, row[j] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            row = next
        }
        return row[b.length]
    }

    private const val MIN_FUZZY = 4
    private const val MAX_EDITS = 2
}

/** Which lines of the note changed since they were last read. Unchanged lines are never read again. */
data class NoteLineDiff(
    /** The note's lines in order: the stored line where the words are unchanged, else null. */
    val current: List<Pair<String, NoteLine?>>,
    /** Stored lines whose words are no longer in the note (edited or erased). */
    val gone: List<NoteLine>,
) {
    val changed: List<String> get() = current.filter { it.second == null }.map { it.first }

    companion object {
        fun of(
            stored: List<NoteLine>,
            text: String,
        ): NoteLineDiff {
            val free = stored.toMutableList()
            val current = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
                val hit = free.firstOrNull { it.text == line && !it.retry }
                if (hit != null) free.remove(hit)
                line to hit
            }
            return NoteLineDiff(current, free)
        }
    }
}
