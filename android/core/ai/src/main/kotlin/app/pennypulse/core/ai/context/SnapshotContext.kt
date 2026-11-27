package app.pennypulse.core.ai.context

import app.pennypulse.core.ai.privacy.AgentPrivacy
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.rules.BudgetWarningLimits
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal fun SnapshotFacts.project(privacy: AgentPrivacy, detail: Boolean, nearPercent: Int): JsonObject = buildJsonObject {
    put("as_of", asOf.toString())
    put(
        "period",
        buildJsonObject {
            put("from", period.startsOn.toString())
            put("to", period.endsOn.toString())
            days?.let {
                put("day", it.elapsed)
                put("total_days", it.total)
                put("days_left", it.left)
            }
        },
    )
    spending?.let { put("spent", privacy.ref("S.spent", it.spent, core = false)) }
    changeHundredths?.let { put("change_vs_same_point_bp", it) }
    income?.let {
        put("income_received", it.total.minor > 0)
        put("income", privacy.ref("S.income", it.total, core = true))
    }
    safe?.let {
        put("safe_today", privacy.ref("S.safe_today", it.today, core = true))
        put("safe_left_today", privacy.ref("S.safe_left_today", it.leftToday, core = true))
    }
    pace?.let { put("budgets", budgets(privacy, nearPercent)) }
    put(
        "top",
        JsonArray(
            top.mapIndexed { index, row ->
                buildJsonObject {
                    put("category", privacy.mask(row.name))
                    put("spent", privacy.ref("S.c${index + 1}", row.spent, core = false))
                    put("share_bp", row.shareHundredths)
                }
            },
        ),
    )
    put("complete_periods", completePeriods)
    if (detail) {
        put(
            "recent",
            JsonArray(
                recent.mapIndexed { index, entry ->
                    buildJsonObject {
                        put("id", privacy.wireId(entry.id))
                        put("date", entry.date.toString())
                        entry.category?.let { put("category", privacy.mask(it)) }
                        entry.note?.let { put("note", privacy.mask(it)) }
                        put("direction", entry.direction)
                        put("amount", privacy.ref("S.e${index + 1}", entry.amount, core = entry.direction == "in"))
                    }
                },
            ),
        )
        put(
            "habits",
            buildJsonObject {
                streak?.let {
                    put("streak", it.current)
                    put("logged_today", it.loggedToday)
                }
                put("to_review", toReview)
            },
        )
    }
}

private fun SnapshotFacts.budgets(privacy: AgentPrivacy, nearPercent: Int): JsonObject {
    val categories = pace?.categories.orEmpty().filter { it.status != BudgetStatus.NoLimit }
    val over = categories.filter { it.status == BudgetStatus.Breached }
    // A paid commitment sits at 100% by design: it is "fine", not near its limit (SB6).
    val near = categories.filter { it.status != BudgetStatus.Breached && !it.fixed && (it.spentPct?.tenths ?: 0) >= nearPercent * 10 }
    return buildJsonObject {
        put("over", JsonArray(over.map { row -> budgetRow(privacy.mask(row.name), row.spentPct?.tenths) }))
        put("near", JsonArray(near.map { row -> budgetRow(privacy.mask(row.name), row.spentPct?.tenths) }))
        put("fine", categories.size - over.size - near.size)
        withoutLimit?.let { put("without_limit", it) }
    }
}

private fun budgetRow(name: String, tenths: Int?) = buildJsonObject {
    put("category", name)
    tenths?.let { put("used_bp", it.toLong() * 10) }
}

internal val DEFAULT_NEAR_PERCENT = BudgetWarningLimits.DEFAULT.first()
