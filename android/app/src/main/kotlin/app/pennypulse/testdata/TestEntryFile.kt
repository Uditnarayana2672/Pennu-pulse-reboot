package app.pennypulse.testdata

import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.money.Money
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/*
 * The test-entry file (test builds only, Settings → Internal testing). It adds expenses and income to the running budget month so a
 * tester doesn't type them one by one:
 *
 * {"format": "pennypulse-test-entries", "version": 1,
 *  "entries": [{"date": "2026-11-02", "type": "expense", "amount": 180, "category": "Food", "account": "Cash", "note": "lunch"}]}
 *
 * It names only categories and accounts that already exist, so it can't change a budget or a setting.
 */

/** One row as the file writes it. */
data class FileEntry(val date: LocalDate, val income: Boolean, val amount: Money, val category: String, val account: String?, val note: String?)

/** One row matched to the phone's own category and account. [key] is the same for the same row of the same file, however often read. */
data class PlannedEntry(
    val key: String,
    val date: LocalDate,
    val mode: AddMode,
    val amount: Money,
    val categoryId: String,
    val accountId: String?,
    val note: String?,
)

/** What the phone has that a file may name. */
data class Targets(
    val from: LocalDate,
    val to: LocalDate,
    val expenseCategories: List<Pair<String, String>>,
    val incomeCategories: List<Pair<String, String>>,
    val accounts: List<Pair<String, String>>,
)

/** A file that can't be imported whole: nothing of it is saved. [problems] name the rows, counted from 1. */
class TestFileProblem(val problems: List<String>) : Exception(problems.joinToString("\n"))

object TestEntryFile {
    const val FORMAT = "pennypulse-test-entries"
    const val MAX_ENTRIES = 1_000
    const val MAX_CHARS = 1_000_000
    private const val MAX_NOTE = 200
    private const val PAISE = 2
    private const val SHOWN_PROBLEMS = 5
    private val KEYS = setOf("date", "type", "amount", "category", "account", "note")

    fun parse(text: String): List<FileEntry> {
        if (text.length > MAX_CHARS) fail("The file is too large.")
        val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: fail("This isn't a JSON file.")
        if (root.string("format") != FORMAT || (root["version"] as? JsonPrimitive)?.content != "1") {
            fail("This isn't a Penny Pulse test-entry file (format \"$FORMAT\", version 1).")
        }
        val rows = root["entries"] as? JsonArray ?: fail("The file has no \"entries\" list.")
        if (rows.isEmpty()) fail("The file has no entries.")
        if (rows.size > MAX_ENTRIES) fail("At most $MAX_ENTRIES entries in one file.")
        val problems = mutableListOf<String>()
        val entries = rows.mapIndexedNotNull { index, element ->
            runCatching { row(element as? JsonObject ?: error("not an object")) }
                .onFailure { problems += "Row ${index + 1}: ${it.message}" }
                .getOrNull()
        }
        if (problems.isNotEmpty()) fail(problems)
        return entries
    }

    /** Matches every row to [targets], or refuses the whole file. */
    fun plan(entries: List<FileEntry>, targets: Targets): List<PlannedEntry> {
        val problems = mutableListOf<String>()
        val seen = mutableMapOf<String, Int>()
        val planned = entries.mapIndexedNotNull { index, entry ->
            fun refuse(why: String): PlannedEntry? {
                problems += "Row ${index + 1}: $why"
                return null
            }
            // Only the running month: an earlier date would create a budget month, and the tester asked for budgets to stay as they are.
            if (entry.date < targets.from || entry.date > targets.to) return@mapIndexedNotNull refuse("the date must be ${targets.from} to ${targets.to}")
            val categories = if (entry.income) targets.incomeCategories else targets.expenseCategories
            val category = categories.only(entry.category) ?: return@mapIndexedNotNull refuse("no single category called \"${entry.category}\"")
            val account = entry.account?.let { targets.accounts.only(it) ?: return@mapIndexedNotNull refuse("no single account called \"$it\"") }
            val mode = if (entry.income) AddMode.INCOME else AddMode.EXPENSE
            val content = listOf(entry.date, mode, entry.amount.minor, entry.category.lowercase(), entry.account?.lowercase(), entry.note).joinToString("|")
            // Two identical rows are two payments: the count tells them apart.
            val occurrence = seen.merge(content, 1, Int::plus)
            PlannedEntry("$content|$occurrence", entry.date, mode, entry.amount, category, account, entry.note)
        }
        if (problems.isNotEmpty()) fail(problems)
        return planned.sortedBy { it.date }
    }

    private fun row(o: JsonObject): FileEntry {
        val unknown = o.keys - KEYS
        require(unknown.isEmpty()) { "unknown field ${unknown.joinToString()}" }
        val date = runCatching { LocalDate.parse(o.string("date").orEmpty()) }.getOrNull() ?: error("\"date\" must look like 2026-11-02")
        val type = o.string("type")
        require(type == "expense" || type == "income") { "\"type\" must be expense or income" }
        // The written digits, never a binary number: 180 and 180.50 are exact (money is whole paise).
        val written = (o["amount"] as? JsonPrimitive)?.contentOrNull?.let { runCatching { BigDecimal(it) }.getOrNull() } ?: error("\"amount\" must be a number")
        val paise = runCatching { written.movePointRight(PAISE).longValueExact() }.getOrNull() ?: error("\"amount\" has too many decimals")
        require(paise in 1..Money.MAX_ENTRY.minor) { "\"amount\" is out of range" }
        val category = o.string("category")?.trim()?.takeIf { it.isNotEmpty() } ?: error("\"category\" is missing")
        val note = o.string("note")?.trim()?.takeIf { it.isNotEmpty() }
        require((note?.length ?: 0) <= MAX_NOTE) { "\"note\" is too long" }
        return FileEntry(date, type == "income", Money(paise), category, o.string("account")?.trim()?.takeIf { it.isNotEmpty() }, note)
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun List<Pair<String, String>>.only(name: String): String? = filter { it.second.equals(name, ignoreCase = true) }.singleOrNull()?.first

    private fun fail(problem: String): Nothing = throw TestFileProblem(listOf(problem))

    private fun fail(problems: List<String>): Nothing {
        val more = problems.size - SHOWN_PROBLEMS
        throw TestFileProblem(problems.take(SHOWN_PROBLEMS) + listOfNotNull("…and $more more.".takeIf { more > 0 }))
    }
}
