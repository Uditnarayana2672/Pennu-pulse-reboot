package app.pennypulse.core.ai.privacy

import app.pennypulse.domain.ai.Word

/**
 * The route request also sends the message word by word ("words", numbered from 0) so a model can point at spans (LLD 21 §5.4). This
 * applies the floor of [PrivacyFloor.shapeOutbound] to that list: a word inside an identity, account-name or income-amount span becomes
 * the same replacement the shaped text has, and no index moves. Pass the [ShapedRequest.table] of the same request so the placeholders
 * agree. The final-JSON [OutboundLint] stays the backstop.
 */
object WordMasker {
    private const val MIN_NAME = 2

    fun mask(
        words: List<Word>,
        parts: OutboundParts,
        table: TokenTable,
    ): List<String> {
        val text = Numbers.asciiDigits(parts.text)
        val spans = mutableListOf<Pair<IntRange, String>>()
        fun add(
            regex: Regex,
            with: String,
        ) = regex.findAll(text).forEach { spans += it.range to with }

        // Identity first: when spans overlap, the first one listed wins.
        add(IdentityScrubber.EMAIL_OR_UPI, "[contact]")
        add(IdentityScrubber.PHONE, "[phone]")
        IdentityScrubber.LONG_DIGITS.findAll(text)
            .filter { m -> m.value.count(Char::isDigit) >= IdentityScrubber.MIN_DIGITS }
            .forEach { spans += it.range to "[number]" }
        parts.identity.names.filter { it.length >= MIN_NAME }.forEach { add(wordRegex(it), "[name]") }
        parts.identity.supportId?.takeIf { it.isNotBlank() }?.let { add(Regex(Regex.escape(it), RegexOption.IGNORE_CASE), "[id]") }

        val accountPhrases = parts.accounts.flatMap { a -> (listOf(a.name) + a.aliases).filter { it.length >= MIN_NAME }.map { it to a } }
        for ((phrase, account) in accountPhrases.sortedByDescending { it.first.length }) add(wordRegex(phrase), AccountMasker.tokenFor(account, table))
        for (account in parts.accounts) AccountMasker.last4Regex(account)?.let { add(it, AccountMasker.tokenFor(account, table)) }

        for (word in parts.incomeWords) {
            for (m in wordRegex(word).findAll(text)) {
                val hit = CoreMasker.incomeAmountNear(text, m.range) ?: continue
                spans += hit.range to table.put(PlaceholderType.INCOME, Held.Text(hit.text)).token
            }
        }
        for (name in PeopleMasker.names(parts.text, parts.identity)) {
            val regex = wordRegex(name)
            if (regex.containsMatchIn(text)) add(regex, table.put(PlaceholderType.PERSON, Held.Text(name)).token)
        }
        for (hit in PeopleMasker.privateSpans(text, parts.identity.privateAmounts)) {
            spans += hit to table.put(PlaceholderType.RESULT, Held.Text(text.substring(hit))).token
        }
        return words.map { w -> spans.firstOrNull { (r, _) -> r.first < w.end && r.last >= w.start }?.second ?: w.text }
    }
}
