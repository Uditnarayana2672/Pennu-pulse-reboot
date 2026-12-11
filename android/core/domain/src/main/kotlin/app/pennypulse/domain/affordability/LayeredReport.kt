package app.pennypulse.domain.affordability

import java.time.LocalDate

/*
 * The layered report (LLD 24 N30, AF19): the full answer as sections with a template key and typed values, before any model call
 * (AF-C5). Core:ai fills the `tmpl.afford.*` content lines in en, hi-Latn and hi; a section with nothing true to say is not built.
 */

enum class SectionKind { VERDICT, WHY, WHEN_IN_FULL, OPTIONS, CHART, RISKS, WHAT_CHANGES, NEXT_STEPS, CONFIDENCE }

/** A value a template line may name. Money is minor units; the renderer formats it, and the model only ever sees a ref. */
sealed interface ReportValue {
    data class Money(val minor: Long) : ReportValue

    data class Day(val date: LocalDate) : ReportValue

    data class Count(val n: Int) : ReportValue

    /** Basis points, shown as a whole percent. */
    data class Percent(val bps: Int) : ReportValue

    data class Text(val text: String) : ReportValue
}

/**
 * One section or row. [key] is the template key without the `tmpl.afford.` prefix; [values] fill its `{placeholders}`; [parts] are lines
 * that fill a placeholder of their own (an option row's `{reason}`, `{terms}`); [rows] are the section's repeated lines.
 */
data class ReportSection(
    val kind: SectionKind,
    val key: String,
    val values: Map<String, ReportValue> = emptyMap(),
    val parts: Map<String, ReportSection> = emptyMap(),
    val rows: List<ReportSection> = emptyList(),
)

data class LayeredReport(val sections: List<ReportSection>) {
    fun of(kind: SectionKind): List<ReportSection> = sections.filter { it.kind == kind }

    /** Every template key the report uses, parts and rows included; the containers `options` and `chips` have no line of their own. */
    fun keys(): Set<String> = buildSet {
        fun walk(s: ReportSection) {
            if (s.key !in CONTAINERS) add(s.key)
            s.parts.values.forEach(::walk)
            s.rows.forEach(::walk)
        }
        sections.forEach(::walk)
    }
}

private const val MAX_ROWS = 5
private val CONTAINERS = setOf("options", "chips")

/** N30: the report from a decision and its insight pack. Pure; the same input gives the same report. */
class ReportBuilder(private val rules: AffordRules = AffordRules()) {
    fun build(
        request: AffordRequest,
        state: FinancialState,
        decision: Decision,
        pack: InsightPack,
    ): LayeredReport {
        val sections = buildList {
            add(verdict(request, state, decision))
            addAll(why(request, decision, pack))
            addAll(whenInFull(state, decision, pack))
            addAll(options(decision, pack, request, state))
            addAll(risks(state, decision))
            addAll(changes(pack))
            nextSteps(decision, pack, state)?.let(::add)
            add(confidence(pack))
        }
        return LayeredReport(sections)
    }

    private fun verdict(
        request: AffordRequest,
        state: FinancialState,
        d: Decision,
    ): ReportSection {
        val o = d.chosen
        val lowestBalance = o?.let { it.lowestPoint.headroom + state.cushion.amount }
        fun v(
            key: String,
            vararg values: Pair<String, ReportValue>,
        ) = ReportSection(SectionKind.VERDICT, "verdict.$key", values.toMap())
        val amount = ReportValue.Money(request.amount)
        return when (d.status) {
            Status.AFFORDABLE_NOW -> v("now", "amount" to amount, "lowest" to ReportValue.Money(lowestBalance ?: 0L))
            Status.AFFORDABLE_LATER -> v("later", "amount" to amount, "date" to day(o?.firstPaymentDate ?: d.earliestFullDate))
            Status.AFFORDABLE_WITH_PLAN -> withPlan(o, amount, state, ::v)
            Status.NOT_AFFORDABLE -> notAffordable(request, d, amount, ::v)
        }
    }

    private fun withPlan(
        o: PlanOption?,
        amount: ReportValue,
        state: FinancialState,
        v: (String, Array<out Pair<String, ReportValue>>) -> ReportSection,
    ): ReportSection {
        val first = o?.payments?.firstOrNull()
        return when (o?.method) {
            Method.EMI_OFFER -> v(
                "plan_emi",
                arrayOf(
                    "months" to ReportValue.Count(o.payments.size),
                    "monthly" to ReportValue.Money(o.payments.maxOf { it.amount }),
                    "total" to ReportValue.Money(o.totalShown),
                ),
            )
            Method.PARTIAL -> v(
                "plan_partial",
                arrayOf(
                    "first" to ReportValue.Money(first?.amount ?: 0L),
                    "rest" to ReportValue.Money(o.payments.drop(1).sumOf { it.amount }),
                    "date" to day(o.payments.getOrNull(1)?.date),
                ),
            )
            Method.CUTS -> v("plan_cuts", arrayOf("amount" to amount, "saving" to ReportValue.Money(o.cuts.sumOf { it.reduceBy })))
            Method.USE_CUSHION -> v("plan_cushion", arrayOf("amount" to amount, "kept" to ReportValue.Money(state.cushionKept.amount)))
            else -> v("plan", arrayOf("amount" to amount))
        }
    }

    private fun notAffordable(
        request: AffordRequest,
        d: Decision,
        amount: ReportValue,
        v: (String, Array<out Pair<String, ReportValue>>) -> ReportSection,
    ): ReportSection {
        val alt = d.alternative
        val missed = d.missedDeadline
        return when {
            alt != null -> v("not_with_alternative", arrayOf("amount" to amount, "date" to day(d.earliestFullDate ?: alt.firstPaymentDate)))
            missed != null && request.deadline != null -> v(
                "not_by_deadline",
                arrayOf("amount" to amount, "deadline" to day(request.deadline), "date" to day(missed.firstPaymentDate)),
            )
            else -> v("not", arrayOf("amount" to amount))
        }
    }

    private fun why(
        request: AffordRequest,
        d: Decision,
        pack: InsightPack,
    ): List<ReportSection> = buildList {
        val w = pack.waterfall
        val notFullNow = d.status != Status.AFFORDABLE_NOW && d.chosen?.method != Method.FULL_NOW
        if (w != null && notFullNow && w.free < request.amount) {
            val key = if (w.income > 0) "why.waterfall_income" else "why.waterfall"
            add(
                ReportSection(
                    SectionKind.WHY,
                    key,
                    buildMap {
                        put("open", ReportValue.Money(w.open))
                        put("commitments", ReportValue.Money(w.commitmentsTotal))
                        put("count", ReportValue.Count(w.commitments.size))
                        put("spending", ReportValue.Money(w.spending))
                        put("cushion", ReportValue.Money(w.cushion))
                        put("free", ReportValue.Money(w.free))
                        put("until", ReportValue.Day(w.upTo))
                        put("amount", ReportValue.Money(request.amount))
                        if (w.income > 0) put("income", ReportValue.Money(w.income))
                    },
                ),
            )
        }
        pack.cushionImpact?.let { add(ReportSection(SectionKind.WHY, "why.cushion_used", mapOf("used" to ReportValue.Money(it.used)))) }
        if (pack.overPace.isNotEmpty()) {
            val names = pack.overPace.joinToString(", ") { it.name }
            add(ReportSection(SectionKind.WHY, "why.over_pace", mapOf("names" to ReportValue.Text(names), "count" to ReportValue.Count(pack.overPace.size))))
        }
        if (pack.budgetCarriedAsPlan) add(ReportSection(SectionKind.WHY, "why.plan_carried"))
        when (val p = pack.pastOutcome) {
            is PastOutcome.WaitedThenBought -> add(ReportSection(SectionKind.WHY, "past.waited_then_bought", mapOf("days" to ReportValue.Count(p.days))))
            PastOutcome.WaitedAndSkipped -> add(ReportSection(SectionKind.WHY, "past.waited_and_skipped"))
            PastOutcome.BoughtAtOnce -> add(ReportSection(SectionKind.WHY, "past.bought_at_once"))
            null -> Unit
        }
    }

    private fun whenInFull(
        state: FinancialState,
        d: Decision,
        pack: InsightPack,
    ): List<ReportSection> = buildList {
        val date = d.earliestFullDate
        if (date != null && date > state.today && d.chosen?.method != Method.WAIT_FULL) {
            val free = pack.freeOnFullDate
            add(
                ReportSection(
                    SectionKind.WHEN_IN_FULL,
                    if (free != null) "when.later_free" else "when.later",
                    buildMap {
                        put("date", ReportValue.Day(date))
                        if (free != null) put("free", ReportValue.Money(free))
                    },
                ),
            )
        }
        d.notes.filterIsInstance<DecisionNote.FullPaymentAlsoSafe>().forEach { n ->
            add(
                if (n.saving > 0) {
                    ReportSection(SectionKind.WHEN_IN_FULL, "when.full_also_safe_saves", mapOf("saving" to ReportValue.Money(n.saving)))
                } else {
                    ReportSection(SectionKind.WHEN_IN_FULL, "when.full_also_safe_free")
                },
            )
        }
    }

    private fun options(
        d: Decision,
        pack: InsightPack,
        request: AffordRequest,
        state: FinancialState,
    ): List<ReportSection> {
        val rows = pack.rows.filter { it.method != Method.EMI_ENVELOPE }
        val shown = (rows.filter { it.chosen } + rows.filter { !it.chosen }).take(MAX_ROWS).sortedBy { it.index }
        val out = mutableListOf<ReportSection>()
        if (shown.isNotEmpty()) {
            out += ReportSection(SectionKind.OPTIONS, "options", rows = shown.map { optionRow(it, pack, request, state) })
        }
        d.emiEnvelope?.let { env ->
            out += ReportSection(
                SectionKind.OPTIONS,
                "envelope",
                mapOf("date" to ReportValue.Day(env.firstEmiOn)),
                rows = env.rows.filter { it.monthlyMax > 0 }.map {
                    ReportSection(
                        SectionKind.OPTIONS,
                        "envelope.row",
                        mapOf("months" to ReportValue.Count(it.months), "max" to ReportValue.Money(it.monthlyMax)),
                    )
                },
            ).takeIf { it.rows.isNotEmpty() } ?: ReportSection(SectionKind.OPTIONS, "envelope.none")
        }
        return out
    }

    private fun optionRow(
        r: OptionRow,
        pack: InsightPack,
        request: AffordRequest,
        state: FinancialState,
    ): ReportSection {
        val t = pack.terms.first { it.index == r.index }
        val misses = r.failReasons.any { it is FailReason.MissesDeadline }
        val suffix = when {
            r.failReasons.any { it !is FailReason.MissesDeadline } -> "no"
            misses -> "late"
            r.risk == Risk.UNSAFE -> "no"
            r.risk == Risk.TIGHT -> "tight"
            else -> "ok"
        }
        val values = buildMap<String, ReportValue> {
            put("total", ReportValue.Money(r.totalShown))
            put("extra", ReportValue.Money(r.extraCost))
            put("lowest", ReportValue.Money(r.lowestPoint + state.cushion.amount))
            put("amount", ReportValue.Money(request.amount))
            request.deadline?.let { put("deadline", ReportValue.Day(it)) }
            t.months?.let { put("months", ReportValue.Count(it)) }
            t.monthly?.let { put("monthly", ReportValue.Money(it)) }
            t.lastPayment?.let {
                put("last", ReportValue.Day(it))
                put("date", ReportValue.Day(it))
            }
            put("low_date", ReportValue.Day(r.lowestDate))
        }
        val parts = buildMap {
            if (suffix == "no") r.failReasons.firstOrNull { it !is FailReason.MissesDeadline }?.let { put("reason", reason(it)) }
            terms(t, r)?.let { put("terms", it) }
        }
        return ReportSection(SectionKind.OPTIONS, "option.${methodKey(r.method)}.$suffix", values, parts)
    }

    private fun methodKey(m: Method): String = when (m) {
        Method.FULL_NOW -> "full"
        Method.WAIT_FULL -> "wait"
        Method.PARTIAL -> "partial"
        Method.EMI_OFFER, Method.EMI_ENVELOPE -> "emi"
        Method.CUTS -> "cuts"
        Method.USE_CUSHION -> "cushion"
        Method.CARD_FLOAT -> "card"
        Method.NOT_RECOMMENDED -> "other"
    }

    /** "₹1,950 extra, about 3 days of your usual spending. Your EMIs go from … to …" (N29): only when the pack has the figures. */
    private fun terms(
        t: OptionTerms,
        r: OptionRow,
    ): ReportSection? {
        if (t.method != Method.EMI_OFFER || t.monthlyDebtBefore == null || t.monthlyDebtAfter == null) return null
        val values = buildMap<String, ReportValue> {
            put("extra", ReportValue.Money(t.extraCost))
            t.extraInDays?.let { put("days", ReportValue.Count(it)) }
            put("before", ReportValue.Money(t.monthlyDebtBefore))
            put("after", ReportValue.Money(t.monthlyDebtAfter))
            t.debtShareAfterBps?.let { put("share", ReportValue.Percent(it)) }
            t.freeBefore?.let { put("free_before", ReportValue.Money(it)) }
            t.freeAfter?.let { put("free_after", ReportValue.Money(it)) }
            t.lastPayment?.let { put("last", ReportValue.Day(it)) }
        }
        val key = when {
            t.extraCost <= 0 -> "terms.no_extra"
            t.extraInDays != null && t.freeAfter != null && t.debtShareAfterBps != null -> "terms.full"
            else -> "terms.short"
        }
        return ReportSection(SectionKind.OPTIONS, key, values).takeIf { r.eligible || r.risk != Risk.UNSAFE }
    }

    private fun reason(f: FailReason): ReportSection {
        val (key, values) = when (f) {
            is FailReason.DropsBelowCushion -> "cushion" to mapOf("date" to ReportValue.Day(f.date), "by" to ReportValue.Money(f.by))
            FailReason.MissesDeadline -> "deadline" to emptyMap()
            FailReason.MethodNotAccepted -> "method_not_accepted" to emptyMap()
            FailReason.PartialNotAllowed -> "partial_not_allowed" to emptyMap()
            is FailReason.DebtLoadHigh -> "debt_load" to mapOf("load" to ReportValue.Percent(f.loadBps), "limit" to ReportValue.Percent(f.limitBps))
            is FailReason.EmiTooCostly -> "costly" to mapOf("extra" to ReportValue.Money(f.extra), "ceiling" to ReportValue.Money(f.ceilingMinor))
            is FailReason.RateTooHigh -> "rate" to mapOf("rate" to ReportValue.Percent(f.rateBps), "limit" to ReportValue.Percent(f.limitBps))
            is FailReason.TenureTooLong -> "tenure" to mapOf("months" to ReportValue.Count(f.months), "max" to ReportValue.Count(f.maxMonths))
            is FailReason.WaitingIsCheaper -> "waiting_cheaper" to mapOf("saves" to ReportValue.Money(f.saves), "date" to ReportValue.Day(f.on))
            FailReason.CutNotAllowed -> "cut_not_allowed" to emptyMap()
            FailReason.CardRevolving -> "card_revolving" to emptyMap()
        }
        return ReportSection(SectionKind.OPTIONS, "reason.$key", values)
    }

    private fun risks(
        state: FinancialState,
        d: Decision,
    ): List<ReportSection> = buildList {
        val o = d.chosen
        val stress = o?.stress?.takeIf { !it.passed }
        if (stress != null) {
            val key = when (stress.scenario) {
                StressScenario.SALARY_LATE -> "risk.late_salary"
                StressScenario.ESSENTIALS_UP -> "risk.essentials_up"
                StressScenario.RATE_UP -> "risk.rate_up"
                null -> "risk.late_salary"
            }
            add(
                ReportSection(
                    SectionKind.RISKS,
                    key,
                    buildMap {
                        put("days", ReportValue.Count(rules.stressSalaryDelayDays))
                        put("short", ReportValue.Money(stress.shortfall))
                        stress.worstDate?.let { put("date", ReportValue.Day(it)) }
                    },
                ),
            )
        }
        o?.warnings.orEmpty().forEach { w ->
            when (w) {
                is Warning.NotTrulyNoCost -> add(ReportSection(SectionKind.RISKS, "risk.not_no_cost", mapOf("extra" to ReportValue.Money(w.extra))))
                is Warning.RateHigh -> add(ReportSection(SectionKind.RISKS, "risk.rate_high", mapOf("rate" to ReportValue.Percent(w.rateBps))))
                Warning.RateMonthlyMismatch -> add(ReportSection(SectionKind.RISKS, "risk.mismatch"))
                // Waiting until today is paying in full today: the "also safe" line already says it (AF25).
                is Warning.WaitingWouldSave -> if (w.on > state.today) {
                    add(ReportSection(SectionKind.RISKS, "risk.waiting_saves", mapOf("saves" to ReportValue.Money(w.saves), "date" to ReportValue.Day(w.on))))
                }
            }
        }
        d.notes.filterIsInstance<DecisionNote.OfferRejected>().forEach { n ->
            val first = n.reasons.firstOrNull { it !is FailReason.MissesDeadline } ?: return@forEach
            add(
                ReportSection(
                    SectionKind.RISKS,
                    "risk.offer_rejected",
                    buildMap { n.ceilingMinor?.let { put("ceiling", ReportValue.Money(it)) } },
                    parts = mapOf("reason" to reason(first)),
                ),
            )
        }
    }

    private fun changes(pack: InsightPack): List<ReportSection> = buildList {
        pack.changes.forEach { c ->
            add(
                when (c) {
                    is Change.MoreToday -> ReportSection(SectionKind.WHAT_CHANGES, "change.more_today", mapOf("gap" to ReportValue.Money(c.gap)))
                    is Change.WaitUntil -> ReportSection(SectionKind.WHAT_CHANGES, "change.wait", mapOf("date" to ReportValue.Day(c.date)))
                    is Change.FirstEmiOnOrAfter -> ReportSection(SectionKind.WHAT_CHANGES, "change.first_emi", mapOf("date" to ReportValue.Day(c.date)))
                    is Change.KeepAside -> ReportSection(SectionKind.WHAT_CHANGES, "change.keep_aside", mapOf("amount" to ReportValue.Money(c.amount)))
                },
            )
        }
        pack.habits.forEach {
            add(
                ReportSection(
                    SectionKind.WHAT_CHANGES,
                    "change.habit",
                    mapOf(
                        "name" to ReportValue.Text(it.name),
                        "average" to ReportValue.Money(it.monthlyAverage),
                        "cut" to ReportValue.Money(it.cutPerMonth),
                        "months" to ReportValue.Count(it.months),
                    ),
                ),
            )
        }
    }

    private fun nextSteps(
        d: Decision,
        pack: InsightPack,
        state: FinancialState,
    ): ReportSection? {
        val chips = buildList {
            d.earliestFullDate?.takeIf {
                it > state.today
            }?.let { add(ReportSection(SectionKind.NEXT_STEPS, "chip.wait", mapOf("date" to ReportValue.Day(it)))) }
            if (d.chosen?.method == Method.EMI_OFFER) add(ReportSection(SectionKind.NEXT_STEPS, "chip.took_emi"))
            if (pack.assumptions.any { it.code == AssumptionCode.UNDATED_COMMITMENT }) add(ReportSection(SectionKind.NEXT_STEPS, "chip.add_date"))
        }
        return chips.takeIf { it.isNotEmpty() }?.let { ReportSection(SectionKind.NEXT_STEPS, "chips", rows = it) }
    }

    private fun confidence(pack: InsightPack): ReportSection {
        val lines = pack.assumptions.filter { it.code != AssumptionCode.VOI_SKIPPED }
            .distinctBy { it.code }
            .map { ReportSection(SectionKind.CONFIDENCE, "assumption.${it.code.name.lowercase()}") }
        return ReportSection(SectionKind.CONFIDENCE, "confidence.${pack.grade.name.lowercase()}", rows = lines)
    }

    private fun day(date: LocalDate?): ReportValue = if (date == null) ReportValue.Text("") else ReportValue.Day(date)
}

/** Every template key the report may use, as the content file spells them (`tmpl.afford.<key>`). Used by the content tests. */
object ReportKeys {
    val OPTION_METHODS = listOf("full", "wait", "partial", "emi", "cuts", "cushion", "card", "other")
    val OPTION_STATES = listOf("ok", "tight", "no", "late")
    val REASONS = listOf(
        "cushion", "deadline", "method_not_accepted", "partial_not_allowed", "debt_load", "costly", "rate", "tenure", "waiting_cheaper",
        "cut_not_allowed", "card_revolving",
    )

    val ALL: List<String> = buildList {
        addAll(
            listOf(
                "verdict.now", "verdict.later", "verdict.plan_emi", "verdict.plan_partial", "verdict.plan_cuts", "verdict.plan_cushion", "verdict.plan",
                "verdict.not", "verdict.not_with_alternative", "verdict.not_by_deadline",
                "why.waterfall", "why.waterfall_income", "why.cushion_used", "why.over_pace", "why.plan_carried",
                "past.waited_then_bought", "past.waited_and_skipped", "past.bought_at_once",
                "when.later", "when.later_free", "when.full_also_safe_saves", "when.full_also_safe_free",
                "envelope", "envelope.row", "envelope.none",
                "terms.no_extra", "terms.full", "terms.short",
                "risk.late_salary", "risk.essentials_up", "risk.rate_up", "risk.not_no_cost", "risk.rate_high", "risk.mismatch",
                "risk.waiting_saves", "risk.offer_rejected",
                "change.more_today", "change.wait", "change.first_emi", "change.keep_aside", "change.habit",
                "chip.wait", "chip.took_emi", "chip.add_date",
                "confidence.a", "confidence.b", "confidence.c", "confidence.d",
            ),
        )
        for (m in OPTION_METHODS) for (s in OPTION_STATES) add("option.$m.$s")
        for (r in REASONS) add("reason.$r")
        for (a in AssumptionCode.entries) if (a != AssumptionCode.VOI_SKIPPED) add("assumption.${a.name.lowercase()}")
    }
}
