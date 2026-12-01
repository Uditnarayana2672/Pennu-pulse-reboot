package app.pennypulse.core.aicloud

import app.pennypulse.core.ai.harness.CloudCall
import app.pennypulse.core.ai.harness.RouteCatalog
import app.pennypulse.core.ai.privacy.AccountMasker
import app.pennypulse.core.ai.privacy.IdentityScrubber
import app.pennypulse.core.ai.privacy.KeptItem
import app.pennypulse.core.ai.privacy.OutboundLint
import app.pennypulse.core.ai.privacy.OutboundParts
import app.pennypulse.core.ai.privacy.PeopleMasker
import app.pennypulse.core.ai.privacy.PrivacyFloor
import app.pennypulse.core.ai.privacy.ShapedRequest
import app.pennypulse.core.ai.privacy.WordMasker
import app.pennypulse.domain.ai.PreparedInput
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * The `route` request body (LLD 21 §5.4; the route prompt's data list, server/supabase/functions/_shared/prompts/route.v1.ts), built
 * from a [PreparedInput] through the privacy floor (LLD 09, S7-C5). Amounts and dates go as ids and word spans, never values; account
 * names as `ACCOUNT_n`; recent entries without amount or note (P13 part E answer 6). [payload] is exactly what is sent; [leaks] is the
 * canary check on it, and anything non-empty means it must not be sent.
 */
object RouteRequest {
    data class Built(
        val body: JsonObject,
        val context: JsonObject,
        val shaped: ShapedRequest,
        val payload: String,
        val kept: Set<KeptItem>,
        val leaks: List<String>,
    )

    private fun kotlinx.serialization.json.JsonObjectBuilder.pending(input: PreparedInput, call: CloudCall) {
        val pending = input.pendingAsk
        if (pending == null) {
            put("pending_ask", JsonNull)
        } else {
            putJsonObject("pending_ask") {
                put("template", pending.agentKind ?: pending.template.name)
                put("asked", pending.asked)
                if (pending.agentKind != null) {
                    val privacy = PrivacyFloor.agentRequest(call.identity, call.accounts)
                    pending.question?.let { put("question", privacy.maskAnswer(it)) }
                    putJsonArray("options") { pending.candidateIds.forEach { add(privacy.maskAnswer(it)) } }
                }
            }
        }
    }

    fun build(
        input: PreparedInput,
        call: CloudCall,
        appVersion: String,
    ): Built {
        val parts = OutboundParts(text = input.text, identity = call.identity, accounts = call.accounts, history = call.turns)
        val shaped = PrivacyFloor.shapeOutbound(parts)
        val table = shaped.table
        fun mask(text: String): String {
            val accounts = AccountMasker.mask(IdentityScrubber.scrub(text, call.identity).text, call.accounts, table)
            return PeopleMasker.mask(accounts, PeopleMasker.names(text, call.identity), call.identity, table)
        }
        val categoryIds = input.categories.map { it.id }.toSet()
        fun span(r: IntRange) = buildJsonArray {
            add(r.first)
            add(r.last)
        }

        val body = buildJsonObject {
            put("question", shaped.text)
            putJsonArray("words") { WordMasker.mask(input.words, parts, table).forEach { add(it) } }
            putJsonArray("amounts") {
                input.amounts.forEach { a ->
                    addJsonObject {
                        put("id", a.id)
                        put("words", span(a.words))
                        if (a.strong) put("strong", true)
                        if (a.computed) put("computed", true)
                    }
                }
            }
            putJsonArray("dates") {
                input.dates.forEach { d ->
                    addJsonObject {
                        put("id", d.id)
                        put("words", span(d.words))
                        put("tense", d.tense.name.lowercase())
                    }
                }
            }
            // A written calendar day ("15 Jan") is found as a one-day range; sent only when there is one (a debt's due date points at it).
            if (input.dateRanges.isNotEmpty()) {
                putJsonArray("date_ranges") {
                    input.dateRanges.filter { it.from != null && it.from == it.to }.forEach { r ->
                        addJsonObject {
                            put("id", r.id)
                            put("words", span(r.words))
                        }
                    }
                }
            }
            putJsonArray("times") {
                input.times.forEach { t ->
                    addJsonObject {
                        put("id", t.id)
                        put("words", span(t.words))
                    }
                }
            }
            putJsonArray("categories") {
                input.categories.filter { !it.archived }.forEach { c ->
                    addJsonObject {
                        put("id", c.id)
                        put("name", mask(c.name))
                        put("income", c.income)
                    }
                }
            }
            putJsonArray("accounts") {
                input.accounts.forEach { a ->
                    addJsonObject {
                        put("id", shaped.accountTokens[a.id])
                        put("default", a.isDefault)
                    }
                }
            }
            putJsonArray("recent") {
                input.recentEntries.forEach { e ->
                    addJsonObject {
                        put("id", e.id)
                        put("category", e.categoryId)
                        put("date", e.date.toString())
                    }
                }
            }
            putJsonArray("workflows") {
                input.workflows.forEach { w ->
                    addJsonObject {
                        put("id", w.id)
                        putJsonArray("examples") { w.examples.forEach { add(it) } }
                    }
                }
            }
            putJsonArray("settings") {
                RouteCatalog.settings.forEach { s ->
                    addJsonObject {
                        put("key", s.key)
                        putJsonArray("values") { s.values.forEach { add(it) } }
                        if (s.takes != RouteCatalog.Takes.VALUES) put("takes", s.takes.name.lowercase())
                    }
                }
            }
            put("screens", JsonArray(RouteCatalog.screens.map(::JsonPrimitive)))
            put("periods", JsonArray(RouteCatalog.periods.map(::JsonPrimitive)))
            put("help", JsonArray(RouteCatalog.helpTopics.map(::JsonPrimitive)))
            putJsonArray("learned") {
                // What the user told Penny a word means goes along with the words learned from edits (LLD 22 §9.2).
                (input.learned + call.meanings).distinctBy { it.word.lowercase() }.forEachIndexed { i, l ->
                    val target = if (l.targetId in categoryIds) l.targetId else shaped.accountTokens[l.targetId] ?: return@forEachIndexed
                    addJsonObject {
                        put("id", "l${i + 1}")
                        put("word", mask(l.word))
                        put("target", target)
                    }
                }
            }
            pending(input, call)
            putJsonArray("turns") { shaped.history.forEach { add(it) } }
            put("language", input.language.stored)
        }
        val context = buildJsonObject {
            put("language", input.language.stored)
            put("appVersion", appVersion)
            putJsonArray("actions") {}
            put("rephrased", false)
        }
        val payload = buildJsonObject {
            put("body", body)
            put("context", context)
        }.toString()
        // The route request never carries balances, notes or the entries it did not need: they are always kept.
        val kept = shaped.kept + KeptItem.BALANCES + KeptItem.NOTES + KeptItem.OTHER_TRANSACTIONS
        return Built(body, context, shaped, payload, kept, OutboundLint.leaks(payload, table, call.identity))
    }
}
