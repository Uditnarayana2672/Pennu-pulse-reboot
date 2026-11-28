package app.pennypulse.domain.behaviour.detectors

import app.pennypulse.domain.behaviour.Claim
import app.pennypulse.domain.behaviour.DetectorContext
import app.pennypulse.domain.behaviour.EvidenceLevel
import app.pennypulse.domain.behaviour.Finding
import app.pennypulse.domain.behaviour.FindingType
import app.pennypulse.domain.behaviour.FindingValue
import app.pennypulse.domain.behaviour.NoteKey
import app.pennypulse.domain.behaviour.Routine
import app.pennypulse.domain.behaviour.RoutineKey
import app.pennypulse.domain.behaviour.SpendEntry
import app.pennypulse.domain.behaviour.SpendNature
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.money.Money

/** The claims every finding allows: totals, counts, rankings, dates and "same day" (§5.10). */
internal val LEDGER_CLAIMS = setOf(Claim.LEDGER, Claim.SAME_DAY)

internal fun amount(minor: Long) = FindingValue.Amount(Money(minor))

/** A whole percent, half up ("35% of Food"). */
internal fun wholePercent(part: Long, whole: Long) = FindingValue.Pct(Percent(((part * 200 + whole) / (2 * whole)).toInt() * 10))

internal fun List<SpendEntry>.total() = sumOf { it.amount.minor }

internal fun List<SpendEntry>.days() = map { it.date }.distinct().size

/** A routine's name in sentences, and the claim a name built on the time of day needs. */
internal fun DetectorContext.subject(routine: Routine): FindingValue.Subject = FindingValue.Subject(routine.shownAs, name(routine.categoryId))

internal fun subjectClaims(key: RoutineKey): Set<Claim> = if (key is RoutineKey.Part) LEDGER_CLAIMS + Claim.TIME else LEDGER_CLAIMS

/** Whether the question's scope and exclusions leave this routine in. */
internal fun DetectorContext.asks(routine: Routine): Boolean =
    routine.members.any(inScope) && routine.categoryId !in frame.exclusions.categoryIds && SpendNature.ROUTINE !in frame.exclusions.natures

internal fun finding(
    nextId: () -> String,
    context: DetectorContext,
    type: FindingType,
    variant: String = "",
    metrics: Map<String, FindingValue> = emptyMap(),
    entries: List<SpendEntry> = emptyList(),
    categories: List<String> = emptyList(),
    level: EvidenceLevel = EvidenceLevel.OBSERVED,
    contribution: Money? = null,
    overlapGroup: String? = null,
    nature: SpendNature? = null,
    claims: Set<Claim> = LEDGER_CLAIMS,
    pattern: String? = null,
) = Finding(
    id = nextId(),
    type = type,
    metrics = metrics,
    variant = variant,
    categoryIds = categories,
    window = context.window.from to context.lastDay,
    evidence = entries.map { it.id },
    level = level,
    contribution = contribution,
    overlapGroup = overlapGroup,
    nature = nature,
    allowedClaims = claims,
    pattern = pattern,
)

/** Words of at least four letters shared by two notes ("church", "street"). */
internal fun sharedWords(a: String?, b: String?): Set<String> {
    val words = NoteKey.of(a).split(' ').filter { it.length >= 4 }.toSet()
    return words.intersect(NoteKey.of(b).split(' ').toSet())
}
