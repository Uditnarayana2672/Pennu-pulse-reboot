package app.pennypulse.core.ai.privacy

import app.pennypulse.core.ai.tools.ToolInput
import app.pennypulse.core.ai.tools.ToolResult
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.behaviour.Claim
import app.pennypulse.domain.memory.MemoryValue
import app.pennypulse.domain.memory.PLACEHOLDER
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.math.BigDecimal
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal val UUID_PATTERN = Regex("[a-fA-F0-9]{8}(?:-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")

/** Stored only beside the local ledger. Never a context layer. */
@Serializable
internal data class PrivateBindings(
    val refs: Map<String, BoundValue>,
    val tokens: List<Pair<PlaceholderType, BoundValue>>,
    val people: List<String>,
    val ids: Map<String, String>,
    val relations: Map<String, String> = emptyMap(),
    val core: Set<String>,
    val claims: Map<String, Set<String>> = emptyMap(),
    val userWords: List<String> = emptyList(),
    val extraWords: Map<String, Map<String, Set<String>>> = emptyMap(),
)

@Serializable
internal data class BoundValue(val minor: Long? = null, val text: String? = null, val standsFor: String? = null) {
    fun held(): Held = minor?.let { Held.Amount(Money(it)) } ?: Held.Text(checkNotNull(text), standsFor)
}

private fun Held.saved(): BoundValue = when (this) {
    is Held.Amount -> BoundValue(minor = money.minor)
    is Held.Text -> BoundValue(text = text, standsFor = standsFor)
}

/** One instance per question. Private bindings are local and are never part of a JSON request. */
class AgentPrivacy internal constructor(private val identity: Identity, private val accounts: List<AccountName>, people: List<String>) {
    val tokens = TokenTable()
    private val refs = linkedMapOf<String, Held>()
    private val protected = mutableSetOf<String>()
    private val people = linkedMapOf<String, String>()
    private val relations = linkedMapOf<String, String>()

    init {
        accounts.forEach { AccountMasker.tokenFor(it, tokens) }
        people.forEach(::addPerson)
        identity.names.firstOrNull { it.isNotBlank() }?.let { bind("USER_NAME", Held.Text(it), core = true) }
    }

    fun ref(key: String, amount: Money, core: Boolean): String = bind(key, Held.Amount(amount), core)

    fun include(result: ToolResult) {
        result.refs.forEach { (key, value) -> bind(key, value, key in result.coreRefs) }
        result.claims?.let {
            claims.putAll(it.findings)
            userWords.addAll(it.userWords)
            extraWords.putAll(it.extraWords)
        }
    }

    // Claim permissions of the behaviour findings the model was given (LLD 23 §5.10). Empty: nothing to guard.
    private val claims = linkedMapOf<String, Set<Claim>>()
    private val userWords = linkedSetOf<String>()
    private val extraWords = linkedMapOf<String, Map<String, Set<String>>>()

    /** The claim guard on one answer text, before refs are filled: allowed is what the findings it cites allow. */
    internal fun claimViolations(text: String, language: Language): List<String> {
        if (claims.isEmpty()) return emptyList()
        val cited = CITED.findAll(text).mapNotNull { claims[it.groupValues[1]] }.flatten().toSet()
        return ClaimGuard.violations(text, language, cited, userWords.toList(), extraWords)
    }

    // Opaque database ids have no meaning off-device. Only an exact structured id is aliased.
    private val ids = linkedMapOf<String, String>()

    fun wireId(value: String): String = if (UUID_PATTERN.matches(value)) ids.getOrPut(value) { "e${ids.size + 1}" } else value

    fun knowsId(value: JsonElement?) = value is JsonPrimitive && value.content in ids.values

    fun localArgs(args: JsonObject): JsonObject = JsonObject(
        args.mapValues { (key, value) ->
            if (key in setOf("id", "category", "period", "period_a", "period_b", "keep", "cut_category")) localId(value) else value
        },
    )

    private fun localId(value: JsonElement): JsonElement = when (value) {
        is JsonArray -> JsonArray(value.map(::localId))
        is JsonPrimitive -> if (value.isString) JsonPrimitive(ids.entries.firstOrNull { it.value == value.content }?.key ?: value.content) else value
        is JsonObject -> value
    }

    internal fun save() = PrivateBindings(
        refs.mapValues {
            it.value.saved()
        },
        tokens.entries.map { it.first.type to it.second.saved() },
        people.keys.toList(),
        ids = ids.toMap(),
        relations = relations.toMap(),
        core = protected.toSet(),
        claims = claims.mapValues { (_, v) -> v.map { it.name }.toSet() },
        userWords = userWords.toList(),
        extraWords = extraWords.toMap(),
    )

    internal fun restore(state: PrivateBindings) {
        tokens.restore(state.tokens.map { it.first to it.second.held() })
        people.clear()
        state.people.forEach { name ->
            val key = state.refs.entries.firstOrNull { PERSON_ID.matches(it.key) && it.value.text == name }?.key
            if (key != null) people[name] = "{$key}"
        }
        relations.putAll(state.relations)
        refs.putAll(state.refs.mapValues { it.value.held() })
        protected.addAll(state.core)
        ids.putAll(state.ids)
        claims.putAll(state.claims.mapValues { (_, v) -> v.map(Claim::valueOf).toSet() })
        userWords.addAll(state.userWords)
        extraWords.putAll(state.extraWords)
    }

    /**
     * Whether a model could reword [text]. Not when it hides a word taught for an account, which the model can't read, nor when it
     * says a word that would be hidden: a reply repeating that word is refused.
     */
    internal fun canBeReworded(text: String): Boolean =
        Unmasker.placeholders(text).none { (tokens.valueOf(it) as? Held.Text)?.standsFor != null } && mask(text) == text

    /** What an answer states, in the order it states it: each reference or placeholder, and each number written beside them. */
    internal fun stated(text: String): List<String> {
        val held = FILL_TOKEN.findAll(text).toList()
        val rest = FILL_TOKEN.replace(text) { " ".repeat(it.value.length) }
        return (
            held.map { it.range.first to it.value.removeSurrounding("{", "}") } +
                Numbers.find(rest).map { it.range.first to it.value.stripTrailingZeros().toPlainString() }
            ).sortedBy { it.first }.map { it.second }
    }

    /** "₹{r1.F2.amount}": the phone writes the currency sign with the amount, so a sign typed before it shows twice. */
    internal fun doublesCurrencySign(text: String): Boolean = FILL_TOKEN.findAll(text).any {
        resolve(it.value) is Held.Amount && CURRENCY_SUFFIX.containsMatchIn(text.substring(0, it.range.first))
    }

    fun resolve(token: String): Held? = refs[token.removeSurrounding("{", "}")] ?: tokens.valueOf(token)

    /** The tool argument adapter uses this copy to resolve amount references on the phone. */
    fun localRefs(): Map<String, Held> = refs.toMap()

    fun toolInput(prepared: PreparedInput): ToolInput = ToolInput(prepared, tokens, localRefs(), identity)

    /** Written-out amounts already resolved by the preparer need the same protection as digit amounts. */
    fun maskQuestion(input: PreparedInput): String {
        var text = input.text
        val spans = input.amounts.filterNot { it.computed }.mapNotNull { amount ->
            val first = input.words.getOrNull(amount.words.first) ?: return@mapNotNull null
            val last = input.words.getOrNull(amount.words.last) ?: return@mapNotNull null
            val span = first.start until last.end
            val written = input.text.substring(span)
            val cue = WRITTEN_AMOUNT_CUE.find(input.text.substring(0, span.first)) ?: return@mapNotNull null
            if (Numbers.find(written).isNotEmpty()) return@mapNotNull null
            val type = if (cue.groupValues[1].isNotEmpty()) PlaceholderType.INCOME else PlaceholderType.BALANCE
            span to tokens.put(type, Held.Amount(amount.value)).token
        }.distinctBy { (span, _) -> span }
        spans.sortedByDescending { (span, _) -> span.first }.forEach { (span, token) -> text = text.replaceRange(span, token) }
        return mask(text)
    }

    fun fill(text: String): Filled {
        val unknown = mutableListOf<String>()
        val filled = FILL_TOKEN.replace(text) { match ->
            val key = match.value.removeSurrounding("{", "}")
            when (val held = resolve(key)) {
                is Held.Amount -> MoneyFormatter.format(held.money)
                is Held.Text -> held.text
                null -> match.value.also { unknown += key }
            }
        }
        return Filled(filled, unknown.distinct())
    }

    /** Recognise explicit person mentions in the current message. Callers may also supply grounded names above. */
    fun findPeople(question: String, labels: List<String>) {
        (PERSON_CUES.findAll(question) + REPLY_CUES.findAll(question))
            .map { it.groupValues[1] }
            .filterNot { candidate ->
                candidate.lowercase() in PAYMENT_NAMES || isDateWord(candidate) || labels.any { it.equals(candidate, ignoreCase = true) }
            }
            .forEach(::addPerson)
        for (match in RELATION.findAll(question)) {
            val name = match.groupValues[2]
            val base = people.entries.find { it.key.equals(name, ignoreCase = true) }?.value ?: continue
            val key = match.value.lowercase()
            relations.getOrPut(key) {
                if (base in relations.values) bind("P${nextPerson()}", Held.Text(name), core = true) else base
            }
        }
    }

    private fun nextPerson() = refs.keys.count { PERSON_ID.matches(it) } + 1

    private fun isDateWord(text: String): Boolean {
        val word = text.lowercase()
        return word in HINDI_DAYS ||
            java.time.Month.entries.any { word == it.name.lowercase() || word == it.name.take(3).lowercase() } ||
            java.time.DayOfWeek.entries.any { word == it.name.lowercase() || word == it.name.take(3).lowercase() }
    }

    /**
     * Only the names: the person's own, the people met in this chat, the relations and the account words. Income and balance cues are left
     * alone, so a sentence the engine wrote itself ("if your salary comes 3 days late") is not mistaken for an amount.
     */
    fun maskNames(text: String): String {
        val scrubbed = IdentityScrubber.scrub(text, identity.copy(names = emptyList()))
        val clean = if (scrubbed.kept.isEmpty()) text else scrubbed.text
        // A remembered person gets a placeholder the first time their name turns up, so an absent one protects nothing.
        identity.people.filter { wordRegex(it).containsMatchIn(clean) }.forEach(::addPerson)
        val names = identity.names.filter(String::isNotBlank).associateWith { "{USER_NAME}" } + people
        // One pass preserves tokens and handles longer names before their component names.
        val qualified = RELATION.replace(clean) { match ->
            relations[match.value.lowercase()]?.let { "${match.groupValues[1]} $it" } ?: match.value
        }
        val projected = if (names.isEmpty()) {
            qualified
        } else {
            val patterns = names.keys.sortedByDescending(String::length).joinToString("|", transform = Regex::escape)
            val namesPattern = """(?<![\p{L}\p{M}\d_])(?:$patterns)(?![\p{L}\p{M}\d_])"""
            val matcher = Regex(FILL_TOKEN.pattern + "|" + namesPattern, RegexOption.IGNORE_CASE)
            matcher.replace(qualified) { hit -> names.entries.firstOrNull { it.key.equals(hit.value, ignoreCase = true) }?.value ?: hit.value }
        }
        return AccountMasker.mask(projected, accounts, tokens, keepWords = true)
    }

    fun mask(text: String): String {
        val withAccounts = maskNames(text)
        val withoutIncome = CoreMasker.maskIncome(withAccounts, CoreMasker.DEFAULT_INCOME_WORDS, tokens)
        val withoutBalances = CoreMasker.maskIncome(withoutIncome, BALANCE_CUES, tokens, PlaceholderType.BALANCE)
        val withoutHoldings = CoreMasker.maskIncome(withoutBalances, HOLDING_CUES, tokens, PlaceholderType.HOLDING)
        val withoutWealth = CoreMasker.maskIncome(withoutHoldings, WEALTH_CUES, tokens, PlaceholderType.NETWORTH)
        return maskPrivateAmounts(withoutWealth)
    }

    private fun maskPrivateAmounts(text: String): String {
        var safe = text
        for (span in PeopleMasker.privateSpans(text, identity.privateAmounts).asReversed()) {
            val amount = Numbers.find(safe.substring(span)).first().value.movePointRight(2).toLong()
            safe = safe.replaceRange(span, goalRef(Money(amount)))
        }
        return safe
    }

    /** `{G.1}`: a goal's amount, as one protected reference for each figure. */
    private fun goalRef(amount: Money): String {
        val known = refs.entries.firstOrNull { it.key.startsWith(GOAL) && it.value == Held.Amount(amount) }?.key
        return bind(known ?: "$GOAL${refs.keys.count { it.startsWith(GOAL) } + 1}", Held.Amount(amount), core = true)
    }

    /**
     * One of the user's own statements for the reflection call. When it talks about a goal, every amount in it becomes a goal
     * reference before anything else is masked (S10b-C7).
     */
    fun maskStatement(input: PreparedInput): String {
        if (!GOAL_CUE.containsMatchIn(input.text)) return maskQuestion(input)
        val spans = input.amounts.filterNot { it.computed }.mapNotNull { amount ->
            val first = input.words.getOrNull(amount.words.first) ?: return@mapNotNull null
            val last = input.words.getOrNull(amount.words.last) ?: return@mapNotNull null
            (first.start until last.end) to amount.value
        }.distinctBy { it.first }.sortedByDescending { it.first.first }
        var text = input.text
        for ((span, amount) in spans) text = text.replaceRange(span, goalRef(amount))
        return mask(text)
    }

    /**
     * A stored summary or memory text brought into this request: each placeholder it holds is bound again here, so its numbering
     * can't clash with this request's own. [values] never leave the phone.
     */
    fun remember(textMasked: String, values: Map<String, MemoryValue>): String {
        val rebound = PLACEHOLDER.replace(textMasked) { hit ->
            val name = hit.value.removeSurrounding("{", "}")
            val value = values[name]
            val words = value?.text
            val minor = value?.minor
            val hidden = hiddenType(name)
            when {
                minor != null -> bind("$REMEMBERED${refs.keys.count { it.startsWith(REMEMBERED) } + 1}", Held.Amount(Money(minor)), core = true)
                // What was hidden as money stays hidden: the word beside it that first gave it away may not be in this text.
                words != null && hidden != null -> tokens.put(hidden, Held.Text(words)).token
                words != null && name.startsWith("P") -> {
                    addPerson(words)
                    people[words.trim()] ?: mask(words)
                }
                words != null -> mask(words)
                // A placeholder with nothing behind it is dropped rather than sent as this request's.
                else -> ""
            }
        }
        return mask(rebound)
    }

    /** The kind of a `{BALANCE_1}`-style placeholder whose words must not be sent. Accounts and people are masked by name. */
    private fun hiddenType(name: String): PlaceholderType? = Unmasker.TOKEN.matchEntire("{$name}")
        ?.let { PlaceholderType.valueOf(it.groupValues[1]) }
        ?.takeUnless { it == PlaceholderType.ACCOUNT || it == PlaceholderType.PERSON }

    /** Legacy final answers were stored with amounts filled. Preserve prose while moving their currency values back to refs. */
    fun maskAnswer(text: String): String {
        var safe = mask(text)
        for (amount in Numbers.find(safe).asReversed()) {
            val prefix = safe.substring(0, amount.range.first)
            if (CURRENCY_SUFFIX.containsMatchIn(prefix)) {
                val token = tokens.put(PlaceholderType.RESULT, Held.Text(amount.text)).token
                safe = safe.replaceRange(amount.range, token)
            }
        }
        return safe
    }

    /**
     * Hides a figure wherever else it stands in the open, once it has been hidden anywhere in this request: "chai 21" beside Penny's
     * "₹{RESULT_1}". Otherwise [check] refuses the whole request. For a chat's history, after all of it has been masked.
     */
    fun hideRepeats(text: String): String {
        val hidden = hiddenFigures()
        if (hidden.isEmpty()) return text
        // Placeholders and dates aren't amounts; blanking them keeps every other position as it is.
        val readable = FILL_TOKEN.replace(DATE.replace(text) { " ".repeat(it.value.length) }) { " ".repeat(it.value.length) }
        var safe = text
        for (found in Numbers.find(readable).asReversed()) {
            val token = hidden.firstOrNull { it.first.compareTo(found.value) == 0 }?.second ?: continue
            safe = safe.replaceRange(found.range, token)
        }
        return safe
    }

    /** The figures this request holds back as words, each with the placeholder that stands for it. */
    private fun hiddenFigures(): List<Pair<BigDecimal, String>> = tokens.entries.mapNotNull { (token, held) ->
        (held as? Held.Text)?.takeIf { token.type != PlaceholderType.ACCOUNT }?.text
            ?.let { Numbers.find(it).singleOrNull()?.value }?.let { it to token.token }
    }

    fun maskData(value: JsonElement): JsonElement = when (value) {
        is JsonObject -> JsonObject(
            value.mapValues { (key, v) ->
                if (key in ID_FIELDS && v is JsonPrimitive && v.isString && UUID_PATTERN.matches(v.content)) JsonPrimitive(wireId(v.content)) else maskData(v)
            },
        )
        is JsonArray -> JsonArray(value.map(::maskData))
        is JsonPrimitive -> if (value.isString) JsonPrimitive(mask(value.content)) else value
    }

    /** Lint the final body after trimming. Match decoded JSON strings so escaping cannot hide a canary. */
    fun check(body: JsonObject): PennyResult<JsonObject> {
        val leaves = stringsIn(body)
        val payload = leaves.joinToString("\n")
        val leaks = OutboundLint.leaks(payload, tokens, identity).toMutableList()
        val maskedAmounts = hiddenFigures().map { it.first }
        if (maskedAmounts.isNotEmpty() &&
            leaves.any { leaf ->
                Numbers.find(DATE.replace(leaf, " ")).any { written -> maskedAmounts.any { it.compareTo(written.value) == 0 } }
            }
        ) {
            leaks += "core_amount"
        }
        for (key in protected) {
            val held = refs.getValue(key)
            val leaked = when (held) {
                is Held.Amount -> leaves.any { hasCoreAmount(it, held.money) }
                is Held.Text -> wordRegex(held.text).containsMatchIn(payload)
            }
            if (leaked) leaks += key
        }
        if (leaves.any { value ->
                val digits = Numbers.asciiDigits(value)
                val withoutDates = DATE.replace(digits, " ")
                IdentityScrubber.EMAIL_OR_UPI.containsMatchIn(digits) ||
                    IdentityScrubber.LONG_DIGITS.findAll(withoutDates).any { match ->
                        match.value.count(Char::isDigit) >= IdentityScrubber.MIN_DIGITS
                    }
            }
        ) {
            leaks += "contact"
        }
        return if (leaks.isEmpty()) PennyResult.Ok(body) else PennyResult.Err(PennyError.NotAllowed("agent_privacy_blocked"))
    }

    private fun addPerson(name: String) {
        val clean = name.trim()
        if (clean.isEmpty() || (identity.names + accounts.map { it.name } + people.keys).any { it.equals(clean, ignoreCase = true) }) return
        people[clean] = bind("P${nextPerson()}", Held.Text(clean), core = true)
    }

    private fun bind(key: String, value: Held, core: Boolean): String {
        refs[key] = value
        if (core) protected += key
        return "{$key}"
    }

    private fun hasCoreAmount(text: String, amount: Money): Boolean {
        val magnitude = BigDecimal.valueOf(amount.minor).abs()
        if (magnitude.signum() == 0) return false
        val numeric = GROUP_SPACE.replace(DATE.replace(text, " "), "")
        return Numbers.find(numeric).any {
            it.value.compareTo(magnitude.movePointLeft(2)) == 0 || it.value.compareTo(magnitude) == 0
        }
    }

    private fun stringsIn(element: JsonElement): List<String> = when (element) {
        is JsonObject -> element.keys.toList() + element.values.flatMap(::stringsIn)
        is JsonArray -> element.flatMap(::stringsIn)
        is JsonPrimitive -> listOf(element.content)
    }

    private companion object {
        val ID_FIELDS = setOf("id", "key", "category_id", "period")
        val PAYMENT_NAMES = setOf("google pay", "amazon", "amazon pay", "phonepe", "paytm", "upi", "swiggy", "zomato", "अमेज़न", "पेटीएम", "पे", "भुगतान")
        val REF = Regex("""\{(USER_NAME|P[1-9][0-9]*|[GM]\.[1-9][0-9]*|(?:S|r[1-9][0-9]*)\.[a-zA-Z0-9_.]+)\}""")
        val FILL_TOKEN = Regex(REF.pattern + "|" + Unmasker.TOKEN.pattern)
        val DATE = Regex("""\b\d{4}-\d{2}-\d{2}\b""")
        val GROUP_SPACE = Regex("""(?<=\d)[ \u00a0\u202f](?=\d{2,3}(?!\d))""")
        val HINDI_DAYS = setOf("आज", "कल", "परसों", "सोमवार", "मंगलवार", "बुधवार", "गुरुवार", "शुक्रवार", "शनिवार", "रविवार")
        val BALANCE_CUES = setOf("balance", "balances", "bakaya", "बैलेंस", "शेष")
        val HOLDING_CUES = setOf("holdings", "portfolio value", "होल्डिंग")
        val WEALTH_CUES = setOf("net worth", "कुल संपत्ति")
        val WRITTEN_AMOUNT_CUE = Regex(
            """(?<![\p{L}\p{M}])(?:(salary|income|ctc|pagaar|pagar|वेतन|सैलरी)|balance|बैलेंस)(?:[ :]+(?:is|was|hai|है))?[ :]+$""",
            RegexOption.IGNORE_CASE,
        )
        val CURRENCY_SUFFIX = Regex("""(?:₹|\brs\.?|\bINR)\s*$""", RegexOption.IGNORE_CASE)
        val PERSON_ID = Regex("""P[1-9][0-9]*""")
        const val GOAL = "G."
        const val REMEMBERED = "M."
        val GOAL_CUE = Regex(
            """(?i)\bgoal\b|\bsav(?:e|ing)(?: up)? for\b|\bsaving up\b|\btarget\b|\bby (?:january|february|march|april|may|june|july|""" +
                """august|september|october|november|december|next year)\b|\bbachan[ae]\b|\bjodn[ae]\b|\blakshya\b|\btak chahiye\b|""" +
                """लक्ष्य|बचाना|जोड़ना""",
        )
        val CITED = Regex("""\{(r[1-9][0-9]*\.F[1-9][0-9]*)\.[a-zA-Z0-9_.]+\}""")
        val RELATION = Regex("""(?i:\b(friend|colleague)) ([\p{Lu}][\p{L}\p{M}'’-]+(?: [\p{Lu}][\p{L}\p{M}'’-]+){0,2})""")
        val PERSON_CUES = Regex(
            """(?i:\b(?:my friend|my colleague|friend|colleague|with|met) )([\p{Lu}][\p{L}\p{M}'’-]+(?: [\p{Lu}][\p{L}\p{M}'’-]+){0,2})""",
        )
        val REPLY_CUES = Regex("""(?<![\p{L}])([\p{Lu}][\p{L}\p{M}]+|[\u0900-\u097f]+) (?:said\b|paid\b|owes\b|shared\b|ko\b|को)""")
    }
}
