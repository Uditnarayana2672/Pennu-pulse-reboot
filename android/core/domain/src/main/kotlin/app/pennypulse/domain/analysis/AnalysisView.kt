package app.pennypulse.domain.analysis

import app.pennypulse.domain.period.PeriodSpan

/** One screenful for the Analysis page (was `AnalysisData` in :core:data, P8 part F). */
data class AnalysisView(val span: PeriodSpan, val hasPrevious: Boolean, val hasNext: Boolean, val snapshot: AnalysisSnapshot)
