package app.pennypulse.core.ai.privacy

import app.pennypulse.domain.money.Money

/** The kinds of financial-core value that leave the phone only as a placeholder (LLD 09 §3). */
enum class PlaceholderType { ACCOUNT, BALANCE, INCOME, SPENDABLE, NETWORTH, HOLDING, RESULT, PERSON }

/** `{ACCOUNT_1}`: [name] is `ACCOUNT_1`, [token] is the form written into the request. */
data class Placeholder(val type: PlaceholderType, val n: Int) {
    val name: String get() = "${type.name}_$n"
    val token: String get() = "{$name}"
}

/** What a placeholder stands for. Swapped back on the phone only, never sent. */
sealed interface Held {
    data class Amount(val money: Money) : Held

    /**
     * An account name, or the user's own words for an amount ("60k" after "salary"). [standsFor] is set when [text] is a word the user
     * taught Penny for an account: the phone writes [text] back as it was written, and a lookup uses the account named here.
     */
    data class Text(val text: String, val standsFor: String? = null) : Held
}

/**
 * One table per cloud request (LLD 09: numbering restarts each request; the table is dropped once the answer is filled). The same
 * value of the same type always gets the same placeholder, so the model sees one `{ACCOUNT_1}` however often HDFC is named.
 */
class TokenTable {
    private val byName = linkedMapOf<String, Pair<Placeholder, Held>>()
    private val counters = mutableMapOf<PlaceholderType, Int>()

    @Synchronized
    fun put(
        type: PlaceholderType,
        value: Held,
    ): Placeholder {
        byName.values.firstOrNull { (p, held) -> p.type == type && held == value }?.let { return it.first }
        val n = (counters[type] ?: 0) + 1
        counters[type] = n
        val placeholder = Placeholder(type, n)
        byName[placeholder.name] = placeholder to value
        return placeholder
    }

    /** By name, with or without braces: `ACCOUNT_1` or `{ACCOUNT_1}`. */
    @Synchronized
    fun valueOf(name: String): Held? = byName[name.removePrefix("{").removeSuffix("}")]?.second

    fun knows(name: String): Boolean = valueOf(name) != null

    @Synchronized
    internal fun restore(values: List<Pair<PlaceholderType, Held>>) {
        byName.clear()
        counters.clear()
        values.forEach { (type, value) -> put(type, value) }
    }

    @get:Synchronized
    val entries: List<Pair<Placeholder, Held>> get() = byName.values.toList()

    @get:Synchronized
    val isEmpty: Boolean get() = byName.isEmpty()
}
