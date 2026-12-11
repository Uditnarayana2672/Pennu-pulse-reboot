package app.pennypulse.core.ai.response

import app.pennypulse.domain.memory.SensitiveWords

/**
 * The session thread (LLD 24 §21.6, AF28; context layer C12): a short, masked record of the current chat that code rebuilds after every
 * answer and hands to every compose call. FOUND comes from earlier findings and ledger results, SAID from the understanding step's
 * statements about the user, never from a model's memory. Sensitive statements are never kept. At most [MAX_TOKENS] tokens; the oldest
 * items fold away first. The thread ends with the session.
 */
class SessionThread(private val mask: (String) -> String = { it }) {
    private data class Item(val kind: Kind, val turn: Int, val text: String)

    private enum class Kind(val label: String) { ASKED("ASKED"), FOUND("FOUND"), SAID("SAID"), DECIDED("DECIDED"), OPEN("OPEN") }

    private val items = ArrayList<Item>()
    private var turns = 0

    /** A new question; returns its turn number (t1, t2, ...). */
    fun asked(text: String): Int {
        turns++
        add(Kind.ASKED, turns, text)
        return turns
    }

    fun found(
        turn: Int,
        text: String,
    ) = add(Kind.FOUND, turn, text)

    /** A statement about the user. Returns false when it was not kept because it touches a sensitive topic. */
    fun said(text: String): Boolean {
        if (SensitiveWords.topic(text) != null) return false
        add(Kind.SAID, 0, text)
        return true
    }

    fun decided(
        turn: Int,
        text: String,
    ) = add(Kind.DECIDED, turn, text)

    fun open(
        turn: Int,
        text: String,
    ) = add(Kind.OPEN, turn, text)

    /** What was waiting on [turn] is settled. */
    fun settled(turn: Int) {
        items.removeAll { it.kind == Kind.OPEN && it.turn == turn }
    }

    /** True when an earlier turn already looked at this topic (the `repeat_topic` mood). */
    fun covers(topic: String): Boolean = items.any { it.kind == Kind.FOUND && it.text.contains(topic, ignoreCase = true) }

    /** The FOUND lines, for the brief's `thread_links` ("t2: groceries over plan (found earlier in this chat)"). */
    fun links(): List<String> = items.filter { it.kind == Kind.FOUND }.map { "t${it.turn}: ${it.text} (found earlier in this chat)" }

    fun clear() {
        items.clear()
        turns = 0
    }

    val isEmpty: Boolean get() = items.isEmpty()

    /** The rendered thread, within the budget. */
    fun render(): String {
        val kept = ArrayList(items)
        while (kept.size > 1 && tokens(format(kept)) > MAX_TOKENS) {
            // The oldest item folds away first; an open item or a decision is only dropped after everything older and plainer.
            val victim = kept.indexOfFirst { it.kind == Kind.ASKED || it.kind == Kind.FOUND || it.kind == Kind.SAID }.takeIf { it >= 0 } ?: 0
            kept.removeAt(victim)
        }
        return format(kept)
    }

    fun tokenCount(): Int = tokens(render())

    private fun add(
        kind: Kind,
        turn: Int,
        text: String,
    ) {
        val clean = mask(text).replace('\n', ' ').trim().take(MAX_ITEM_CHARS)
        if (clean.isNotEmpty()) items += Item(kind, turn, clean)
    }

    private fun format(list: List<Item>): String = Kind.entries.mapNotNull { kind ->
        val line = list.filter { it.kind == kind }.joinToString(" · ") { if (it.turn > 0) "t${it.turn} ${it.text}" else it.text }
        line.takeIf { it.isNotEmpty() }?.let { "${kind.label} $it" }
    }.joinToString("\n")

    companion object {
        const val MAX_TOKENS = 400
        private const val MAX_ITEM_CHARS = 240

        /** A cheap, stable estimate: four characters a token. */
        fun tokens(text: String): Int = (text.length + 3) / 4
    }
}
