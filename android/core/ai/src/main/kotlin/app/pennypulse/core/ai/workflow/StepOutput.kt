package app.pennypulse.core.ai.workflow

import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.core.ai.privacy.FieldValue
import app.pennypulse.core.ai.privacy.PlaceholderType
import app.pennypulse.core.ai.privacy.ResultField
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.formats.Point
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Why a step had nothing to show: no entries in the period (FC-177), or no budget to measure against. */
enum class EmptyReason { NO_DATA, NO_BUDGET }

/**
 * A workflow step's arguments after `$slot` substitution (LLD 21 §10.3). Periods are `this`, `last`, `last_2` or a period id;
 * categories arrive as ids and go to the action by name, so an action that finds no spending still says the user's word.
 */
class StepArgs(
    private val raw: Map<String, String>,
    private val periods: PeriodNavigator,
    private val categoryNames: Map<String, String>,
    private val currentPeriodId: String? = null,
) {
    fun text(key: String): String? = raw[key]?.trim()?.takeIf { it.isNotEmpty() }

    fun int(
        key: String,
        default: Int,
    ): Int = text(key)?.toIntOrNull() ?: default

    fun money(key: String): Money? = text(key)?.toLongOrNull()?.let(::Money)

    fun category(key: String = "category"): String? = text(key)?.let { categoryNames[it] ?: it }

    /** The period id, or null when it does not exist (no period before the first one). */
    suspend fun period(key: String = "period"): String? {
        val current = currentPeriodId ?: periods.prepareCurrent()
        return when (val p = text(key) ?: THIS) {
            THIS -> current
            LAST -> periods.previousPeriodId(current)
            LAST_2 -> periods.previousPeriodId(current)?.let { periods.previousPeriodId(it) }
            else -> p
        }
    }

    override fun toString(): String = raw.entries.joinToString(", ") { "${it.key}=${it.value}" }

    companion object {
        const val THIS = "this"
        const val LAST = "last"
        const val LAST_2 = "last_2"
    }
}

/**
 * What one step produced, in the three shapes the answer needs: [values] for templates (already formatted, under the plain key and
 * `s<n>.key`), [fields] for a cloud explanation (each with the action's own sensitivity, LLD 04 §2), [series] for the chart. [variant]
 * picks a template variant (`tmpl.x.over`); [empty] says there was nothing to show.
 */
data class StepOutput(
    val values: Map<String, String>,
    val fields: List<ResultField>,
    val series: Map<String, List<Point>>,
    val variant: String?,
    val empty: EmptyReason?,
    val summary: String,
)

/** Builds a [StepOutput]; sensitivities come from the action's spec, never from here, so the floor sees what the action declared. */
class OutputBuilder(private val spec: ActionSpec, private val step: Int) {
    private val values = linkedMapOf<String, String>()
    private val fields = mutableListOf<ResultField>()
    private val series = linkedMapOf<String, List<Point>>()
    var variant: String? = null
    var empty: EmptyReason? = null
    var summary: String = ""

    private fun sensitivity(field: String): Sensitivity = spec.outputFields.firstOrNull { it.key == field }?.sensitivity ?: Sensitivity.CORE

    /** [key] names the value in templates; [field] is the spec's output field it comes from. */
    fun value(
        key: String,
        field: String,
        v: FieldValue,
        type: PlaceholderType = PlaceholderType.RESULT,
    ) {
        val shown = Format.value(v)
        values[key] = shown
        values["s$step.$key"] = shown
        fields += ResultField("s$step.$key", v, sensitivity(field), type)
    }

    fun money(
        key: String,
        field: String,
        m: Money,
        type: PlaceholderType = PlaceholderType.RESULT,
    ) = value(key, field, FieldValue.Amount(m), type)

    fun count(
        key: String,
        field: String,
        n: Long,
    ) = value(key, field, FieldValue.Count(n))

    fun text(
        key: String,
        field: String,
        t: String,
    ) = value(key, field, FieldValue.Text(t))

    /** Chart points; a point from a CORE field is marked so, for the screen. */
    fun series(
        name: String,
        field: String,
        points: List<Pair<String, Long>>,
    ) {
        val mark = if (sensitivity(field) == Sensitivity.PUBLIC) NORMAL else sensitivity(field).name
        series[name] = points.map { Point(it.first, it.second, mark) }
    }

    fun build() = StepOutput(values, fields, series, variant, empty, summary)

    private companion object {
        const val NORMAL = "NORMAL"
    }
}

/** How values read in every language: rupees with Indian grouping, whole percentages, "3 Jul" dates. */
object Format {
    private val DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val MONTH = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
    private const val TENTHS = 10
    private const val HALF = 5

    fun value(v: FieldValue): String =
        when (v) {
            is FieldValue.Amount -> MoneyFormatter.format(v.money)
            is FieldValue.Count -> v.count.toString()
            is FieldValue.Percent -> "${v.percent}%"
            is FieldValue.Text -> v.text
        }

    fun day(d: LocalDate): String = DAY.format(d)

    fun month(d: LocalDate): String = MONTH.format(d)

    /** A [Percent] (tenths) as a whole number, half up, for non-negative values. */
    fun whole(p: Percent): Int = (p.tenths + HALF) / TENTHS

    fun money(m: Money): String = MoneyFormatter.format(m)
}
