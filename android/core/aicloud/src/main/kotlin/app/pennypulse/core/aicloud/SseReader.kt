package app.pennypulse.core.aicloud

/** One server-sent event of the ai-converse stream: `event: delta|done|error` and its `data:` line(s). */
data class SseEvent(val event: String, val data: String)

/**
 * Reads the ai-converse stream line by line as it arrives (LLD 14 §4): an event ends at a blank line, so an event split across
 * network chunks is only handed on once it is whole.
 */
class SseReader {
    private var event: String? = null
    private val data = StringBuilder()

    /** Returns the event this line completes, if any. */
    fun feed(line: String): SseEvent? {
        when {
            line.isEmpty() -> return flush()
            line.startsWith(":") -> Unit
            line.startsWith("event:") -> event = line.removePrefix("event:").trim()
            line.startsWith("data:") -> {
                if (data.isNotEmpty()) data.append('\n')
                data.append(line.removePrefix("data:").removePrefix(" "))
            }
        }
        return null
    }

    /** The last event, when the stream ended without a blank line. */
    fun finish(): SseEvent? = flush()

    private fun flush(): SseEvent? {
        val name = event
        val out = if (name == null && data.isEmpty()) null else SseEvent(name ?: "message", data.toString())
        event = null
        data.clear()
        return out
    }
}
