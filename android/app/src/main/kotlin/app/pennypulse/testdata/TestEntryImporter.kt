package app.pennypulse.testdata

import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The app's own save, delete and "is it still there" paths, so an imported entry is an ordinary entry. */
interface EntryGateway {
    suspend fun save(draft: TransactionDraft): PennyResult<Unit>

    suspend fun delete(id: String): PennyResult<Unit>

    suspend fun exists(id: String): Boolean
}

/** [added] saved now, [skipped] already there from an earlier import. [failure] stopped the run; what was added stays and can be removed. */
data class ImportOutcome(val added: Int, val skipped: Int, val failure: PennyError? = null)

data class RemoveOutcome(val removed: Int, val failure: PennyError? = null)

/**
 * Imports test entries and remembers which ones it made, in [record] (row key → entry id), so the same file is never added twice and
 * "Remove" takes away exactly these and nothing the tester typed.
 */
class TestEntryImporter(private val gateway: EntryGateway, private val record: File, private val newId: () -> String) {
    /** The rows of [planned] that aren't on the phone yet. */
    suspend fun fresh(planned: List<PlannedEntry>): List<PlannedEntry> {
        val made = read()
        return planned.filter { entry -> made[entry.key]?.let { gateway.exists(it) } != true }
    }

    /** How many imported entries are still on the phone. */
    suspend fun count(): Int = read().values.count { gateway.exists(it) }

    suspend fun apply(planned: List<PlannedEntry>): ImportOutcome {
        val missing = fresh(planned)
        val made = read().toMutableMap()
        var added = 0
        for (entry in missing) {
            // A new id each time: a removed entry's id stays used (the save would call it a replay and write nothing).
            val id = newId()
            // Recorded before the save, so a run that dies in between can't leave an entry "Remove" doesn't know about.
            made[entry.key] = id
            write(made)
            val draft = TransactionDraft(
                id = id,
                mode = entry.mode,
                amount = entry.amount,
                categoryId = entry.categoryId,
                accountId = entry.accountId,
                date = entry.date,
                note = entry.note,
            )
            val result = gateway.save(draft)
            if (result is PennyResult.Err) {
                made.remove(entry.key)
                write(made)
                return ImportOutcome(added, planned.size - missing.size, result.error)
            }
            added++
        }
        return ImportOutcome(added, planned.size - missing.size)
    }

    suspend fun remove(): RemoveOutcome {
        val made = read().toMutableMap()
        var removed = 0
        for ((key, id) in made.toMap()) {
            if (gateway.exists(id)) {
                val result = gateway.delete(id)
                if (result is PennyResult.Err) return RemoveOutcome(removed, result.error)
                removed++
            }
            made.remove(key)
            write(made)
        }
        return RemoveOutcome(removed)
    }

    private fun read(): Map<String, String> {
        if (!record.exists()) return emptyMap()
        return Json.parseToJsonElement(record.readText()).jsonObject.mapValues { it.value.jsonPrimitive.content }
    }

    private fun write(made: Map<String, String>) {
        val next = File(record.path + ".tmp")
        next.writeText(JsonObject(made.mapValues { JsonPrimitive(it.value) }).toString())
        check(next.renameTo(record)) { "could not save the import record" }
    }
}
