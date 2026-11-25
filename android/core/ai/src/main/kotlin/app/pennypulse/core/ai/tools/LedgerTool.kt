package app.pennypulse.core.ai.tools

import app.pennypulse.core.actions.records.LedgerCompare
import app.pennypulse.core.actions.records.LedgerDirection
import app.pennypulse.core.actions.records.LedgerGroup
import app.pennypulse.core.actions.records.LedgerMeasure
import app.pennypulse.core.actions.records.LedgerReport
import app.pennypulse.core.actions.records.LedgerValue
import app.pennypulse.domain.port.LedgerEntry
import kotlinx.serialization.json.JsonPrimitive

internal fun ledgerDefinitions(): Map<String, ToolDefinition> {
    val entryFields = hitFields + listOf(
        id("category_id", "Category id"),
        account("peer_account", "Transfer peer account placeholder"),
        id("period", "Budget period id"),
        flag("needs_review", "Whether the entry is marked To review"),
        text("source", "How the entry was recorded"),
        text("bucket", "Budget bucket assigned to the entry"),
        flag("excluded", "Excluded from budget totals"),
        text("transfer_role", "From or to leg when this is a transfer"),
    )
    val rangeFields = listOf(date("from", "First date used", "range"), date("to", "Last date used", "range"))
    val query = definition<LedgerReport>(
        Toolset.RECORDS,
        "Totals, counts or top entries for dates, weekdays, categories, accounts, words or amount bands",
        args = ledgerArgs(),
        fields = listOf(measure("total", "Measure across all matches"), count("count", "All matching entries before row cap")),
        rows = entryFields + listOf(
            text("key", "Entry id, date, period, category or weekday"),
            account("account_key", "Grouping account placeholder"),
            text("note_word", "Grouping word from the saved note, quoted data"),
            measure("value", "Measure for this row"),
            count("count", "Entries in this row"),
            ToolField("share", ToolType.SHARE, "Part of the matched amount"),
        ),
        meta = rangeFields + listOf(
            date("history_starts", "First recorded date when the requested range starts earlier"),
            count("excluded_transfers", "Matching transfers omitted unless requested"),
            count("excluded_review", "Matching To review entries omitted unless included"),
        ),
        comparison =
        rangeFields +
            listOf(
                measure("previous", "Same measure in baseline period"),
                percent("change", "Change relative to baseline when the windows have equal length"),
            ),
        fact = "Measured {total} across {count} entries",
        empty = "No entries match",
    ) { report ->
        field("total" to report.total.projected(), "count" to report.count)
        report.rows.forEach { row ->
            val key = when (report.groupBy) {
                LedgerGroup.ACCOUNT -> if (row.accountId == null) "key" to row.key else "account_key" to AccountValue(row.key, row.accountId)
                LedgerGroup.NOTE_WORD -> "note_word" to row.key
                else -> "key" to row.key
            }
            val fields = row.entry?.values() ?: listOf("category_id" to row.categoryId)
            row(
                key,
                "value" to row.value.projected(),
                "count" to row.count,
                "share" to row.share.asShare(),
                *fields.toTypedArray(),
            )
        }
        report.comparison?.let {
            compare(
                "from" to it.range.from,
                "to" to it.range.to,
                "previous" to it.previous.projected(),
                "change" to it.changeHundredths,
            )
        }
        meta(
            "from" to report.range?.from,
            "to" to report.range?.to,
            "history_starts" to report.historyStarts,
            "excluded_transfers" to report.excludedTransfers,
            "excluded_review" to report.excludedReview,
        )
        empty = report.count == 0
        matchedRows = report.rowCount
        fact(rangeFact(report))
        val exclusions = mutableListOf<String>()
        if (report.excludedTransfers > 0) exclusions += "Transfers excluded: ${report.excludedTransfers}"
        if (report.excludedReview > 0) exclusions += "To review excluded: ${report.excludedReview}"
        if (report.compareRequested && report.comparison == null) exclusions += "No matching comparison entries"
        if (exclusions.isNotEmpty()) fact(exclusions.joinToString(". "))
    }
    val entry = definition<LedgerEntry>(
        Toolset.RECORDS,
        "Read one saved entry by id",
        listOf(textArg("id", "Saved entry id", required = true)),
        fields = entryFields,
        fact = "Found one entry dated {date} for {amount}",
        empty = "No entry with that id",
    ) { field(*it.values().toTypedArray()) }
    return mapOf("query_ledger" to query, "get_entry" to entry)
}

private fun ledgerArgs() = listOf(
    textArg("date", "Date/range candidate id or today, yesterday, this, last, last_n_days:N, period:<id>"),
    textArg("from", "Inclusive start date candidate id or token. Use with to"),
    textArg("to", "Inclusive end date candidate id or token. Use with from"),
    textArg("period", "Budget period selector, an alias of date. Defaults to this when no dates are supplied"),
    textArg("weekday", "Restrict to this day or weekday pattern", choices = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun", "weekend", "weekday")),
    enumArg("direction", "Entry direction. Transfers count only with transfer or all", LedgerDirection.EXPENSE),
    ToolArgument("category", "ids", "Category ids"),
    ToolArgument("account", "ids", "Account placeholders"),
    textArg("words", "Search text, matched against note, category or account"),
    textArg("amount_min", "Inclusive amount floor, by candidate id or money ref"),
    textArg("amount_max", "Inclusive amount ceiling, by candidate id or money ref"),
    enumArg("group_by", "Group entries by this dimension. Week keys are Mondays; period keys are budget period ids", LedgerGroup.NONE),
    enumArg("measure", "Measure to aggregate: avg rounds down to a minor unit; share is the fraction of the matching total", LedgerMeasure.SUM),
    integerArg("top", "Maximum number of returned rows", 10, 1, 10),
    enumArg(
        "compare",
        "Budget periods run from salary day through the day before the next salary day. For custom dates, previous_period uses the prior equal-length range",
        LedgerCompare.NONE,
    ),
    ToolArgument("include_review", "boolean", "Include saved entries marked To review", JsonPrimitive(false)),
)

private inline fun <reified T : Enum<T>> enumArg(key: String, meaning: String, default: T) =
    textArg(key, meaning, default.name.lowercase(), choices = enumValues<T>().map { it.name.lowercase() })

private fun measure(key: String, meaning: String) = ToolField(key, ToolType.MEASURE, meaning)

private fun LedgerValue.projected(): Any? = amount ?: count?.let(::JsonPrimitive) ?: share.asShare()

/** JSON decimal with no floating-point money conversion. */
private fun Int?.asShare(): JsonPrimitive? =
    this?.let { kotlinx.serialization.json.Json.parseToJsonElement(java.math.BigDecimal.valueOf(it.toLong(), 4).toPlainString()) as JsonPrimitive }

private fun rangeFact(report: LedgerReport): String = buildString {
    val range = report.range
    if (range != null) append("Dates used: ${range.from} through ${range.to}.")
    report.comparison?.let {
        if (isNotEmpty()) append(' ')
        append("Comparison dates: ${it.range.from} through ${it.range.to}.")
        if (range?.durationDays != it.range.durationDays) append(" The windows have different lengths.")
    }
    report.historyStarts?.let {
        if (isNotEmpty()) append(' ')
        append("History starts $it.")
    }
    if (isEmpty()) append("No recorded dates in the requested range.")
}

private fun LedgerEntry.values(): List<Pair<String, Any?>> = listOf(
    "id" to txn.id, "date" to txn.occurredOn, "direction" to txn.direction, "amount" to txn.amount,
    "category" to txn.categoryName, "category_id" to txn.categoryId, "note" to txn.note,
    "account" to txn.accountName?.let { AccountValue(it, txn.accountId) },
    "peer_account" to txn.peerAccountName?.let { AccountValue(it, peerAccountId) },
    "period" to periodId, "needs_review" to needsReview,
    "source" to txn.source, "bucket" to txn.bucket, "excluded" to txn.isExcluded, "transfer_role" to txn.transferRole,
)
