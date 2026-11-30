package app.pennypulse.core.ai.privacy

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import java.util.Locale

/** What a cloud request is built from, before shaping. [history] is the stored MASKED form of earlier turns, sent as it is (LLD 09). */
data class OutboundParts(
    val text: String,
    val identity: Identity,
    val accounts: List<AccountName> = emptyList(),
    val results: List<ResultField> = emptyList(),
    val history: List<String> = emptyList(),
    val incomeWords: Set<String> = CoreMasker.DEFAULT_INCOME_WORDS,
    /** Set when the reply is shown as prose ([AccountMasker.mask]). The understanding call needs one placeholder for each account. */
    val keepWords: Boolean = false,
)

/**
 * The request after the privacy floor. [accountTokens] maps each account id to the placeholder name the cloud sees for it.
 * [table] is this request's token table, kept on the phone to fill the reply. [kept] names what stayed on the phone, for the trace.
 * [grounded] holds every number the model was given, for the number guard.
 */
data class ShapedRequest(
    val text: String,
    val results: List<ShapedField>,
    val accountTokens: Map<String, String>,
    val history: List<String>,
    val table: TokenTable,
    val kept: Set<KeptItem>,
    val grounded: GroundedNumbers,
)

/**
 * The privacy floor (LLD 09, PP-D57, S7-C5): identity out, financial core to placeholders, a fresh token table per request.
 * The caller builds the final payload (JSON) from a [ShapedRequest] and MUST pass it through [OutboundLint] before sending.
 */
object PrivacyFloor {
    fun agentRequest(identity: Identity, accounts: List<AccountName>, people: List<String> = emptyList()): AgentPrivacy =
        AgentPrivacy(identity, accounts, people)
    fun shapeOutbound(parts: OutboundParts): ShapedRequest {
        val table = TokenTable()
        // Every account gets its placeholder in list order, so the same accounts always number the same way.
        val accountTokens = parts.accounts.associate { it.id to table.put(PlaceholderType.ACCOUNT, Held.Text(it.name)).name }
        val scrubbed = IdentityScrubber.scrub(parts.text, parts.identity)
        val withAccounts = AccountMasker.mask(scrubbed.text, parts.accounts, table, parts.keepWords)
        val withoutIncome = CoreMasker.maskIncome(withAccounts, parts.incomeWords, table)
        val masked = PeopleMasker.mask(withoutIncome, PeopleMasker.names(scrubbed.text, parts.identity), parts.identity, table)
        val (results, resultKept) = CoreMasker.project(parts.results, table, parts.accounts)
        val kept = buildSet {
            addAll(scrubbed.kept)
            addAll(resultKept)
            if (parts.identity.names.isNotEmpty()) add(KeptItem.YOUR_NAME)
            if (parts.accounts.isNotEmpty()) add(KeptItem.ACCOUNT_NAMES)
            if (table.entries.any { it.first.type == PlaceholderType.INCOME }) add(KeptItem.SALARY_AND_INCOME)
        }
        val grounded = GroundedNumbers.of(texts = listOf(masked) + results.map { it.value })
        return ShapedRequest(masked, results, accountTokens, parts.history, table, kept, grounded)
    }

    /** "₹7,31,337" and the other ways an amount could be written, for [OutboundLint]. */
    internal fun spellings(money: Money): List<String> {
        val rupees = money.abs().minor / 100
        val paise = money.abs().minor % 100
        val plain = rupees.toString()
        return listOfNotNull(
            MoneyFormatter.group(rupees),
            plain,
            "%,d".format(Locale.ROOT, rupees),
            if (paise !=
                0L
            ) {
                "$plain.${paise.toString().padStart(2, '0')}"
            } else {
                null
            },
        )
            .distinct()
    }
}

/**
 * The canary check (LLD 09 §2 step 4): nothing the token table holds, and no identity, may appear in the payload about to be sent.
 * Amounts under ₹1,000 are not checked, because a small balance can equal an expense the user typed, which is allowed to leave.
 * A non-empty result means do not send.
 */
object OutboundLint {
    private const val MIN_RUPEES = 1_000L
    private const val MIN_TEXT = 3

    fun leaks(
        payload: String,
        table: TokenTable,
        identity: Identity,
    ): List<String> {
        val text = Numbers.asciiDigits(payload)
        val found = mutableListOf<String>()
        for ((placeholder, held) in table.entries) {
            val hit = when (held) {
                is Held.Amount ->
                    held.money.abs().minor / 100 >= MIN_RUPEES && PrivacyFloor.spellings(held.money).any { containsNumber(text, it) }
                // A taught word is often an ordinary one ("food"), which the request may rightly hold elsewhere; the account's name
                // has its own placeholder and is checked.
                is Held.Text -> held.standsFor == null && held.text.length >= MIN_TEXT && wordRegex(held.text).containsMatchIn(text)
            }
            if (hit) found += placeholder.name
        }
        identity.names.filter { it.length >= MIN_TEXT }.forEach { if (wordRegex(it).containsMatchIn(text)) found += "name" }
        identity.emails.filter { it.isNotBlank() }.forEach { if (text.contains(it, ignoreCase = true)) found += "email" }
        identity.phones.map { p -> p.filter(Char::isDigit).takeLast(PHONE_DIGITS) }.filter { it.length == PHONE_DIGITS }.forEach {
            if (text.filter(Char::isDigit).contains(it)) found += "phone"
        }
        identity.supportId?.takeIf { it.isNotBlank() }?.let { if (text.contains(it, ignoreCase = true)) found += "support id" }
        return found.distinct()
    }

    private fun containsNumber(
        text: String,
        number: String,
    ): Boolean = Regex("""(?<![\d,.])""" + Regex.escape(number) + """(?![\d,])""").containsMatchIn(text)

    private const val PHONE_DIGITS = 10
}
