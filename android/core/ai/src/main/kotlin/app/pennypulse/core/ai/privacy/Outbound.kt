package app.pennypulse.core.ai.privacy

import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter

// LLD 09 §2, outbound: identity is removed, the financial core becomes placeholders, and a final check makes sure no held value is
// left in what is about to be sent. Everything here runs on the phone before any cloud call (PP-D57, S7-C5).

/** Who the user is. Never leaves the phone, in any form (LLD 09 §1). */
data class Identity(
    val names: List<String> = emptyList(),
    val emails: List<String> = emptyList(),
    val phones: List<String> = emptyList(),
    val supportId: String? = null,
    /** People Penny remembers (P16b part I, HL28): their names leave the phone only as placeholders, in every cloud call. */
    val people: List<String> = emptyList(),
    /** Amounts of remembered goals: never sent as figures (S10b-C7). */
    val privateAmounts: List<app.pennypulse.domain.money.Money> = emptyList(),
)

/** One of the user's accounts: its name, aliases ("HDFC wala") and last four digits become `{ACCOUNT_n}`. */
data class AccountName(val id: String, val name: String, val aliases: List<String> = emptyList(), val last4: String? = null)

/** What the "Kept on this phone" chips name (THEME §5). [OTHER_TRANSACTIONS]: the entries a request did not need (added by part E). */
enum class KeptItem { YOUR_NAME, CONTACT_DETAILS, SALARY_AND_INCOME, BALANCES, ACCOUNT_NAMES, NOTES, HOLDINGS_AND_NET_WORTH, OTHER_TRANSACTIONS }

/** The value of one action output field. */
sealed interface FieldValue {
    data class Amount(val money: Money) : FieldValue

    data class Count(val count: Long) : FieldValue

    data class Percent(val percent: Int) : FieldValue

    data class Text(val text: String) : FieldValue
}

/** One field of an action's result with its sensitivity (LLD 04 §3). [type] names the placeholder a CORE value becomes. */
data class ResultField(val key: String, val value: FieldValue, val sensitivity: Sensitivity, val type: PlaceholderType = PlaceholderType.RESULT)

/** A field as sent: its plain value, or a placeholder token. */
data class ShapedField(val key: String, val value: String)

/** Removes identity from free text. Replacements carry no digits, so they can never be mistaken for a number. */
object IdentityScrubber {
    internal val EMAIL_OR_UPI = Regex("""[\w.+-]+@[\w-]+(?:\.[\w-]+)*""")
    internal val PHONE = Regex("""(?<!\d)(?:\+?91[\s-]?)?[6-9]\d{4}[\s-]?\d{5}(?!\d)""")
    internal val LONG_DIGITS = Regex("""\d[\d\s-]{7,}\d""")
    internal const val MIN_DIGITS = 9

    data class Result(val text: String, val kept: Set<KeptItem>)

    fun scrub(
        text: String,
        identity: Identity,
        nameToken: String = "[name]",
    ): Result {
        val kept = mutableSetOf<KeptItem>()
        var out = Numbers.asciiDigits(text)
        fun swap(regex: Regex, with: String, item: KeptItem) {
            if (regex.containsMatchIn(out)) {
                out = regex.replace(out, with)
                kept += item
            }
        }
        swap(EMAIL_OR_UPI, "[contact]", KeptItem.CONTACT_DETAILS)
        swap(PHONE, "[phone]", KeptItem.CONTACT_DETAILS)
        // FC-139: a run of 9 or more digits (account, card or phone numbers) never leaves, whatever it is.
        out = LONG_DIGITS.replace(out) { m ->
            if (m.value.count(Char::isDigit) >= MIN_DIGITS) "[number]".also { kept += KeptItem.CONTACT_DETAILS } else m.value
        }
        for (name in identity.names.filter { it.length >= 2 }.sortedByDescending { it.length }) {
            swap(wordRegex(name), nameToken, KeptItem.YOUR_NAME)
        }
        identity.supportId?.takeIf { it.isNotBlank() }?.let { swap(Regex(Regex.escape(it), RegexOption.IGNORE_CASE), "[id]", KeptItem.CONTACT_DETAILS) }
        return Result(out, kept)
    }
}

/** A whole word or phrase, case-insensitive, in any script. */
internal fun wordRegex(phrase: String): Regex = Regex("""(?<![\p{L}\p{M}\d])""" + Regex.escape(phrase) + """(?![\p{L}\p{M}\d])""", RegexOption.IGNORE_CASE)

/** The user's own account names and aliases become `{ACCOUNT_n}` (FC-62: "HDFC Life premium" with no HDFC account is a product). */
object AccountMasker {
    private const val MIN_NAME = 2

    /**
     * [keepWords]: a word taught for an account gets its own placeholder, so filling the text gives back what was written ("outside
     * food", never "hdfc hdfc"). Without it every match shares the account's placeholder, which the understanding call needs.
     */
    fun mask(
        text: String,
        accounts: List<AccountName>,
        table: TokenTable,
        keepWords: Boolean = false,
    ): String {
        var out = text
        accounts.forEach { tokenFor(it, table) } // numbered in list order, whatever is named first
        val phrases = accounts.flatMap { a -> (listOf(a.name) + a.aliases).filter { it.length >= MIN_NAME }.map { it to a } }
        for ((phrase, account) in phrases.sortedByDescending { it.first.length }) {
            val regex = wordRegex(phrase)
            if (!regex.containsMatchIn(out)) continue
            out = regex.replace(out) { match ->
                if (keepWords && !match.value.equals(account.name, ignoreCase = true)) {
                    table.put(PlaceholderType.ACCOUNT, Held.Text(match.value, standsFor = account.name)).token
                } else {
                    tokenFor(account, table)
                }
            }
        }
        for (account in accounts) {
            val regex = last4Regex(account) ?: continue
            if (regex.containsMatchIn(out)) out = regex.replace(out, Regex.escapeReplacement(tokenFor(account, table)))
        }
        return out
    }

    /** "xx1234", "ending 1234", "a/c 1234": the account's last four digits after a cue; null when it has none. */
    internal fun last4Regex(account: AccountName): Regex? {
        val last4 = account.last4?.takeIf { it.length == LAST4 && it.all(Char::isDigit) } ?: return null
        return Regex("""(?i)(?:x+|\*+|ending\s+|a/c\s*|ac\s+)$last4(?!\d)""")
    }

    fun tokenFor(
        account: AccountName,
        table: TokenTable,
    ): String = table.put(PlaceholderType.ACCOUNT, Held.Text(account.name)).token

    private const val LAST4 = 4
}

/** Financial-core values: amounts said after an income word, and CORE fields of action results (LLD 09 §2, FC-61). */
object CoreMasker {
    /** The words after which an amount is income (FC-61). The final list comes from config; these are the wave 1 defaults. */
    val DEFAULT_INCOME_WORDS: Set<String> = setOf("salary", "income", "ctc", "pagaar", "pagar", "tankhwah", "tankha", "तनख्वाह", "वेतन", "सैलरी")

    private const val WORDS_AFTER = 4
    private const val WORDS_BEFORE = 2

    fun maskIncome(
        text: String,
        incomeWords: Set<String>,
        table: TokenTable,
        type: PlaceholderType = PlaceholderType.INCOME,
    ): String {
        var out = text
        for (word in incomeWords) {
            for (m in wordRegex(word).findAll(out).toList().asReversed()) {
                val hit = incomeAmountNear(out, m.range) ?: continue
                val token = table.put(type, Held.Text(hit.text)).token
                out = out.replaceRange(hit.range, token)
            }
        }
        return out
    }

    /** The amount an income word at [wordRange] points to (FC-61): the nearest one within 4 words after, else 2 before. */
    internal fun incomeAmountNear(
        text: String,
        wordRange: IntRange,
    ): Numbers.Found? {
        val numbers = Numbers.find(text)
        val after = numbers.firstOrNull { it.range.first > wordRange.last && wordsBetween(text, wordRange.last, it.range.first) <= WORDS_AFTER }
        val before = numbers.lastOrNull { it.range.last < wordRange.first && wordsBetween(text, it.range.last, wordRange.first) <= WORDS_BEFORE }
        return after ?: before
    }

    /** CORE fields become placeholders; NOTE and IDENTITY fields are dropped (a question never sends notes, LLD 04 §3). */
    fun project(
        fields: List<ResultField>,
        table: TokenTable,
        accounts: List<AccountName>,
    ): Pair<List<ShapedField>, Set<KeptItem>> {
        val kept = mutableSetOf<KeptItem>()
        val shaped = fields.mapNotNull { f ->
            when (f.sensitivity) {
                Sensitivity.PUBLIC -> ShapedField(f.key, render(f.value))
                Sensitivity.NOTE -> null.also { kept += KeptItem.NOTES }
                Sensitivity.IDENTITY -> null.also { kept += KeptItem.YOUR_NAME }
                Sensitivity.CORE -> {
                    kept += keptFor(f.type)
                    ShapedField(f.key, coreToken(f, table, accounts))
                }
            }
        }
        return shaped to kept
    }

    private fun coreToken(
        f: ResultField,
        table: TokenTable,
        accounts: List<AccountName>,
    ): String =
        when (val v = f.value) {
            is FieldValue.Amount -> table.put(f.type, Held.Amount(v.money)).token
            is FieldValue.Text -> {
                val account = accounts.firstOrNull { it.name.equals(v.text, ignoreCase = true) }
                if (account != null) AccountMasker.tokenFor(account, table) else table.put(f.type, Held.Text(v.text)).token
            }
            is FieldValue.Count, is FieldValue.Percent -> table.put(f.type, Held.Text(render(v))).token
        }

    fun render(value: FieldValue): String =
        when (value) {
            is FieldValue.Amount -> MoneyFormatter.format(value.money)
            is FieldValue.Count -> value.count.toString()
            is FieldValue.Percent -> "${value.percent}%"
            is FieldValue.Text -> value.text
        }

    private fun keptFor(type: PlaceholderType): KeptItem =
        when (type) {
            PlaceholderType.ACCOUNT -> KeptItem.ACCOUNT_NAMES
            PlaceholderType.BALANCE, PlaceholderType.SPENDABLE -> KeptItem.BALANCES
            PlaceholderType.INCOME, PlaceholderType.RESULT -> KeptItem.SALARY_AND_INCOME
            PlaceholderType.NETWORTH, PlaceholderType.HOLDING -> KeptItem.HOLDINGS_AND_NET_WORTH
            // A person's name is a contact detail the cloud is not given.
            PlaceholderType.PERSON -> KeptItem.CONTACT_DETAILS
        }

    /** Words between two positions; a clause break (",", ".", ";", "and", "aur") ends the income phrase, so it counts as far. */
    private fun wordsBetween(
        text: String,
        from: Int,
        to: Int,
    ): Int {
        val between = text.substring(from + 1, to)
        if (CLAUSE_BREAK.containsMatchIn(between)) return Int.MAX_VALUE
        return between.split(Regex("""\s+""")).count { it.any(Char::isLetterOrDigit) }
    }

    private val CLAUSE_BREAK = Regex("""[,.;।]|(?<![\p{L}])(?:and|aur|or|then|phir|और)(?![\p{L}])""", RegexOption.IGNORE_CASE)
}
