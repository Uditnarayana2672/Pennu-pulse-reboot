package app.pennypulse.domain.port

import app.pennypulse.domain.analysis.AnalysisView
import kotlinx.coroutines.flow.Flow

/** The Analysis page's read side (S-AN-*): null when the period is unknown. */
interface AnalysisReader {
    fun observe(periodId: String): Flow<AnalysisView?>
}
