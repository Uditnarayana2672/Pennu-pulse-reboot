package app.pennypulse.core.ai.response

import app.pennypulse.domain.behaviour.Finding
import app.pennypulse.domain.behaviour.FindingType
import app.pennypulse.domain.behaviour.FindingValue

/**
 * The plain meanings of a finding (LLD 24 §21.4, §21.1): proportions, dates, counts and ranks that reveal no amount, so the composer can
 * judge size without seeing money. Read straight from the finding's own metrics and type: no new maths here. Money values are left out
 * on purpose; they only travel as references.
 */
object FindingMeanings {
    fun of(finding: Finding): Map<String, String> = buildMap {
        finding.metrics.forEach { (name, value) ->
            when (value) {
                is FindingValue.Pct -> put(name.ifEmpty { "pct" } + "_pct", (value.percent.tenths / TENTHS).toString())
                is FindingValue.Count -> put(name, value.n.toString())
                is FindingValue.Counted -> put(name, value.n.toString())
                is FindingValue.Day -> put(name, value.date.toString())
                is FindingValue.Days -> put(name, value.dates.joinToString(",") { it.toString() })
                is FindingValue.Names -> put(name, value.names.joinToString(", "))
                is FindingValue.Time -> put(name, value.time.toString())
                else -> Unit
            }
        }
        when (finding.type) {
            FindingType.RANK, FindingType.RANK_TIE, FindingType.RANK_SHORT -> put("rank_in_month", "1")
            FindingType.OVER_PACE, FindingType.OVER_LIMIT -> put("vs_plan", "above")
            FindingType.AHEAD_OF_PACE -> put("vs_plan", "below")
            else -> Unit
        }
        finding.window?.let { (from, to) -> put("window", "$from..$to") }
    }

    private const val TENTHS = 10
}
