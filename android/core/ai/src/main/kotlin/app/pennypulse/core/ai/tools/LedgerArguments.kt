package app.pennypulse.core.ai.tools

import app.pennypulse.core.actions.records.LedgerDate
import app.pennypulse.core.actions.records.LedgerQuery
import app.pennypulse.core.actions.records.LedgerRange
import app.pennypulse.domain.ai.BudgetDate
import java.time.DayOfWeek
import java.time.LocalDate

/** The `date` / `from` / `to` / `period` / `weekday` arguments, shared by query_ledger and diagnose_spending. */
internal fun Arguments.dateFilter(): Pair<LedgerDate, Set<DayOfWeek>> {
    val selection = dateSelection()
    val explicitWeekdays = text("weekday")?.let { day ->
        when (day) {
            "weekend" -> DayOfWeek.entries.drop(5)
            "weekday" -> DayOfWeek.entries.take(5)
            else -> DayOfWeek.entries.filter { it.name.lowercase().startsWith(day) }
        }.toSet()
    }.orEmpty()
    val days = when {
        explicitWeekdays.isEmpty() -> selection.days
        selection.days.isEmpty() -> explicitWeekdays
        else -> explicitWeekdays.intersect(selection.days).takeIf { it.isNotEmpty() } ?: throw BadArg("weekday")
    }
    return selection.date to days
}

/** An argument naming exactly one day: a date candidate or token. Null when it isn't given. */
internal fun Arguments.singleDay(key: String): LocalDate? {
    val value = text(key) ?: return null
    val date = token(value, key).date
    return (date as? LedgerDate.Range)?.range?.takeIf { it.from == it.to }?.from ?: throw BadArg(key)
}

internal fun Arguments.ledgerQuery(): LedgerQuery {
    val (date, days) = dateFilter()
    return LedgerQuery(
        today = input.prepared.today,
        date = date,
        weekdays = days,
        direction = enum("direction"),
        categories = ids("category"),
        accounts = ids("account").map { accountId(it, "account") }.toSet(),
        words = text("words"),
        amountMin = amount("amount_min"),
        amountMax = amount("amount_max"),
        groupBy = enum("group_by"),
        measure = enum("measure"),
        top = int("top"),
        compare = enum("compare"),
        includeReview = bool("include_review"),
    )
}

private data class DateSelection(val date: LedgerDate, val days: Set<DayOfWeek> = emptySet())

private fun Arguments.dateSelection(): DateSelection {
    val date = text("date")
    val period = text("period")
    val from = text("from")
    val to = text("to")
    val selected = listOfNotNull(date, period)
    if (from == null && to == null && selected.size <= 1) return token(selected.singleOrNull() ?: "this", if (period == null) "date" else "period")
    val invalid = when {
        selected.isNotEmpty() -> "date"
        from == null -> "from"
        to == null -> "to"
        else -> null
    }
    if (invalid != null) throw BadArg(invalid)
    val first = token(checkNotNull(from), "from")
    val last = token(checkNotNull(to), "to")
    if (first.days.isNotEmpty() && last.days.isNotEmpty() && first.days != last.days) throw BadArg("to")
    return DateSelection(LedgerDate.Between(first.date, last.date), first.days + last.days)
}

private fun Arguments.token(value: String, field: String): DateSelection {
    val prepared = input.prepared
    prepared.dates.firstOrNull { it.id == value }?.let { return day(it.value) }
    prepared.dateRanges.firstOrNull { it.id == value }?.let {
        val date = when {
            it.period == BudgetDate.LAST -> LedgerDate.LastPeriod
            it.from != null && it.to != null -> LedgerDate.Range(LedgerRange(checkNotNull(it.from), checkNotNull(it.to)))
            else -> LedgerDate.ThisPeriod
        }
        return DateSelection(date, it.weekdays)
    }
    return when {
        value == "today" -> day(prepared.today)
        value == "yesterday" -> day(prepared.today.minusDays(1))
        value == "this" -> DateSelection(LedgerDate.ThisPeriod)
        value == "last" -> DateSelection(LedgerDate.LastPeriod)
        value.startsWith("period:") && value.length > "period:".length -> DateSelection(LedgerDate.Period(value.substringAfter(':')))
        value.startsWith("last_n_days:") -> {
            val n = value.substringAfter(':').toLongOrNull()?.takeIf { it in 1..3660 } ?: throw BadArg(field)
            DateSelection(LedgerDate.Range(LedgerRange(prepared.today.minusDays(n - 1), prepared.today)))
        }
        else -> throw BadArg(field)
    }
}

private fun day(value: LocalDate) = DateSelection(LedgerDate.Range(LedgerRange(value, value)))
