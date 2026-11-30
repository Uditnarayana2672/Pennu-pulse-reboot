package app.pennypulse.core.ai.loop

import app.pennypulse.core.ai.context.ContextInput
import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ai.context.TurnToolCall
import app.pennypulse.core.ai.privacy.AgentPrivacy
import app.pennypulse.core.ai.privacy.GroundedNumbers
import app.pennypulse.core.ai.privacy.Held
import app.pennypulse.core.ai.privacy.NumberGuard
import app.pennypulse.core.ai.tools.Arguments
import app.pennypulse.core.ai.tools.BadArg
import app.pennypulse.core.ai.tools.ToolDescriptor
import app.pennypulse.core.ai.tools.ToolsetSelector
import app.pennypulse.core.ai.tools.ledgerQuery
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.money.Money
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The playbook declares each proposal argument and which of those fields carry money. */
data class ProposalFields(val keys: Set<String>, val money: Set<String>)

internal class TurnValidator(val input: ContextInput, val privacy: AgentPrivacy) {
    fun allowed(call: TurnToolCall, offered: List<ToolDescriptor>): Boolean {
        val descriptor = offered.find { it.id == call.id && ToolsetSelector.offerable(it) } ?: return false
        val args = privacy.localArgs(call.args)
        return try {
            val bound = Arguments(descriptor, args, privacy.toolInput(input.question))
            if (call.id == "query_ledger") bound.ledgerQuery()
            if (call.id == "get_balance") bound.accountId(bound.requireText("account"), "account")
            if (call.id == "safe_to_spend") bound.amount("amount")
            val categories = when (val category = args["category"]) {
                is JsonArray -> category.toList()
                null -> emptyList()
                else -> listOf(category)
            }
            categories.all { c -> input.question.categories.any { JsonPrimitive(it.id) == c } } &&
                (
                    call.id != "get_entry" ||
                        privacy.knowsId(call.args["id"]) ||
                        input.question.recentEntries.any { JsonPrimitive(it.id) == args["id"] } ||
                        input.snapshot?.recent.orEmpty().any { JsonPrimitive(it.id) == args["id"] }
                    )
        } catch (_: BadArg) {
            false
        }
    }

    private fun texts(action: TurnAction.Answer): List<String> = listOf(action.text) + action.followups + strings(action.visual) +
        action.sections.flatMap { listOf(it.text) + it.followups + strings(it.visual) }

    /** Words the cited behaviour findings don't allow (LLD 23 §5.10). Empty when the answer is fine. */
    fun claimViolations(action: TurnAction.Answer): List<String> =
        texts(action).flatMap { privacy.claimViolations(it, input.question.language) }.distinct()

    fun answer(action: TurnAction.Answer, ledger: TaskLedger, body: JsonObject): Boolean =
        action.covers.all { id -> ledger.goals.any { it.id == id } } &&
            action.sections.map { it.goal }.distinct().size == action.sections.size &&
            action.sections.all { it.goal in action.covers } &&
            (action.sections.isEmpty() || action.sections.map { it.goal }.toSet() == action.covers.toSet()) &&
            texts(action).all { text ->
                privacy.mask(text) == text &&
                    privacy.fill(text).unknown.isEmpty() &&
                    REF.findAll(text).all { privacy.resolve(it.value) != null } &&
                    !CASH.containsMatchIn(text) &&
                    !privacy.doublesCurrencySign(text) &&
                    NumberGuard.check(REF.replace(text, ""), GroundedNumbers.of(listOf(body.toString()))).passed
            }

    /**
     * A reworded engine answer may change the words around its facts, never the facts: the same amounts, notes and numbers, in the same
     * order. A real amount moved to another payment passes every other check.
     */
    fun keepsFacts(local: String, action: TurnAction.Answer): Boolean = privacy.stated(action.text) == privacy.stated(local)

    fun proposal(action: TurnAction.Propose, fields: ProposalFields?): Boolean =
        fields != null &&
            action.rows.all { row ->
                row.keys == fields.keys &&
                    fields.money.all { key ->
                        val ref = (row[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
                        ref != null && (privacy.resolve(ref) is Held.Amount || input.question.amounts.any { it.id == ref })
                    }
            }

    fun note(text: String): String? {
        val line = text.lineSequence().firstOrNull().orEmpty().take(160).trim()
        val plain = REF.replace(line, "")
        val hindi = plain.any { it in '\u0900'..'\u097f' }
        if (line.isEmpty() ||
            plain.any(Char::isDigit) ||
            privacy.mask(line) != line ||
            REF.findAll(line).any { privacy.resolve(it.value) !is Held.Amount }
        ) {
            return null
        }
        if (input.question.language == Language.HI && !hindi || input.question.language == Language.EN && hindi) return null
        return privacy.fill(line).text
    }

    fun lookup(kind: String, monthlyIncome: Money?): String? {
        val snapshot = input.snapshot
        return when (kind) {
            "which_period" -> if (UNRESOLVED_RANGE.containsMatchIn(input.question.text)) null else "Default period: this"
            "which_account" -> input.question.accounts.singleOrNull { it.isDefault }?.let { privacy.mask(it.name) }
            "which_entry" -> snapshot?.recent.orEmpty().map { "${privacy.wireId(it.id)} (${it.date}, ${it.category.orEmpty()})" }
                .ifEmpty { input.question.recentEntries.map { "${privacy.wireId(it.id)} (${it.date})" } }
                .take(5).takeIf { it.isNotEmpty() }?.joinToString(prefix = "Recent entries: ")
            "which_category" -> snapshot?.pace?.categories.orEmpty()
                .filter { it.overPace && !it.fixed }.map { it.name }
                .ifEmpty { snapshot?.top.orEmpty().map { it.name } }.take(3).takeIf { it.isNotEmpty() }?.joinToString()
            "income_amount" -> monthlyIncome?.let { privacy.ref("S.profile_income", it, core = true) }
            else -> null
        }
    }

    companion object {
        val ASK_KINDS = setOf(
            "which_category", "which_period", "which_account", "which_entry", "income_amount", "goal_or_intention",
            "future_plan", "unlogged_spend", "preference", "confirm_assumption",
        )
        private val UNRESOLVED_RANGE = Regex("""diwali|deepavali|दिवाली|दीवाली|दीपावली|long weekend|लंबी छुट्टी""", RegexOption.IGNORE_CASE)
        private val REF = Regex("""\{[^\{\}]*\}""")
        private val CASH = Regex("""(?:₹|\b(?:rs\.?|inr|rupees))\s*[\d०-९]|[\d०-९]\s*(?:rupees|रुपये|रुपए)""", RegexOption.IGNORE_CASE)
        private fun strings(value: JsonElement?): List<String> = when (value) {
            is JsonObject -> value.values.flatMap(::strings)
            is JsonArray -> value.flatMap(::strings)
            is JsonPrimitive -> listOf(value.content)
            null -> emptyList()
        }
    }
}
