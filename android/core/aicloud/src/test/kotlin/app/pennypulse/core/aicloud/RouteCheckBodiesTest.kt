package app.pennypulse.core.aicloud

import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.core.ai.prepare.WorkflowCard
import app.pennypulse.core.ai.privacy.AccountName
import app.pennypulse.domain.ai.AccountOption
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Language
import java.io.File
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.junit.Test

/**
 * P13 part J2: turns the 100 handwritten messages of `server/scripts/route-check/messages.json` into the exact route bodies this
 * phone would send (the real preparer and privacy floor, an invented phone: categories, three accounts, the test config's
 * workflows), plus each amount id's value in paise so the script can score the model's pick. Written to
 * `build/route-check/bodies.json` for `server/scripts/route-check.mjs`; nothing is sent. Also checks the handwritten set itself:
 * every amount a message expects must be one the preparer offers.
 */
class RouteCheckBodiesTest {
    private val kit = CloudKit()
    private val repo = File("../../..")
    private val categories =
        listOf("Food", "Transport", "Groceries", "Shopping", "Bills", "Rent", "Health", "Entertainment", "Fuel", "Recharge")
            .map { CategoryOption("c-${it.lowercase()}", it, income = false) } +
            listOf("Salary", "Refunds").map { CategoryOption("c-${it.lowercase()}", it, income = true) }
    private val accounts =
        listOf(AccountOption("acc-hdfc", "HDFC", isDefault = true), AccountOption("acc-icici", "ICICI card", false), AccountOption("acc-cash", "Cash", false))

    /** The test config's workflows; each lists its examples in all three languages, as the phone's shortlist reads them. */
    private val cards: List<WorkflowCard> by lazy {
        val config = Json.parseToJsonElement(File(repo, "config/source/test.json").readText()).jsonObject
        config.getValue("workflows").jsonArray.map { w ->
            val o = w.jsonObject
            WorkflowCard(o.getValue("id").jsonPrimitive.content, o["examples"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content })
        }
    }

    @Test fun theHandwrittenMessagesBecomeRouteBodies() = runTest {
        val source = Json.parseToJsonElement(File(repo, "server/scripts/route-check/messages.json").readText()).jsonObject
        val today = LocalDate.parse(source.getValue("today").jsonPrimitive.content)
        val messages = source.getValue("messages").jsonArray.map { it.jsonObject }
        assertEquals(100, messages.size)

        val out = buildJsonArray {
            for (m in messages) {
                val language = requireNotNull(Language.parse(m.getValue("language").jsonPrimitive.content))
                val input = Preparer.prepare(
                    PrepareRequest(m.getValue("text").jsonPrimitive.content, language, today, categories = categories, accounts = accounts, workflows = cards),
                )
                val offered = input.amounts.map { it.value.minor }
                m["amounts"]?.jsonArray?.mapNotNull { it.jsonPrimitive.longOrNull }?.forEach { rupees ->
                    assertTrue(rupees * PAISE in offered, "${m["id"]}: $rupees is not a candidate of ${m["text"]}")
                }
                val http = Scripted(kit.answer("""{"calls":[]}"""))
                val names = accounts.map { AccountName(it.id, it.name) }
                CloudUnderstander(kit.converse(http), kit.call().copy(accounts = names), kit.clock, AppVersion("1.0.0")).understand(input)
                val sent = Json.parseToJsonElement(http.bodies.single()).jsonObject
                add(
                    buildJsonObject {
                        put("id", m.getValue("id"))
                        put("expect", JsonObject(m.filterKeys { it in EXPECT }))
                        put("text", m.getValue("text"))
                        put("body", sent["body"] ?: JsonNull)
                        put("amountPaise", JsonObject(input.amounts.associate { it.id to JsonPrimitive(it.value.minor) }))
                    },
                )
            }
        }
        val file = File("build/route-check/bodies.json").apply { parentFile.mkdirs() }
        file.writeText(Json.encodeToString(JsonArray.serializer(), out))
        assertEquals(100, out.size)
    }

    private fun JsonArray?.orEmpty(): List<kotlinx.serialization.json.JsonElement> = this ?: emptyList()

    private companion object {
        const val PAISE = 100L
        val EXPECT = setOf("intents", "amounts", "workflow", "language", "note")
    }
}
