package app.pennypulse.domain.behaviour

import app.pennypulse.domain.behaviour.detectors.AddOnDetector
import app.pennypulse.domain.behaviour.detectors.DataQualityDetector
import app.pennypulse.domain.behaviour.detectors.DriftDetector
import app.pennypulse.domain.behaviour.detectors.OccasionDetector
import app.pennypulse.domain.behaviour.detectors.RepaymentDetector
import app.pennypulse.domain.behaviour.detectors.RoutineDetector
import app.pennypulse.domain.behaviour.detectors.SmallLeakDetector

/** The registered detectors, in answer order (SB13): a new idea is one entry here, its templates and its golden cases. */
object Detectors {
    val ALL: List<PatternDetector> =
        listOf(OccasionDetector, AddOnDetector, RoutineDetector, SmallLeakDetector, DriftDetector, RepaymentDetector, DataQualityDetector)
}
