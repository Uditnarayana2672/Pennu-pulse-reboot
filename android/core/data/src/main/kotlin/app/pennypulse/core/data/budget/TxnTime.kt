package app.pennypulse.core.data.budget

import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.StoredTime
import app.pennypulse.domain.behaviour.TimeBasis
import app.pennypulse.domain.behaviour.TimeEvidence
import app.pennypulse.domain.budget.EntryOrigin
import app.pennypulse.domain.gate.Channel
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONException
import org.json.JSONObject

/**
 * The row's own zone (`metadata.tz`, written at capture), so a later time-zone change never moves its time of day (DS-16). Rows from
 * before P17 have none and use [fallback].
 */
internal fun TxnEntity.zone(fallback: ZoneId): ZoneId = try {
    JSONObject(metadata).optString(TZ).takeIf { it.isNotEmpty() }?.let(ZoneId::of) ?: fallback
} catch (_: JSONException) {
    fallback
} catch (_: DateTimeException) {
    fallback
}

/** [metadata] with the capture zone recorded; other keys are kept. */
internal fun withZone(metadata: String, zone: ZoneId): String {
    val json = try {
        JSONObject(metadata)
    } catch (_: JSONException) {
        JSONObject()
    }
    return json.put(TZ, zone.id).toString()
}

/** How the entry got here, kept beside the zone; absent for one typed into a form. */
internal fun withOrigin(metadata: String, origin: EntryOrigin?): String =
    if (origin == null) metadata else JSONObject(metadata).put(ORIGIN, origin.stored).toString()

internal fun originIn(metadata: String): EntryOrigin? =
    try {
        EntryOrigin.parse(JSONObject(metadata).optString(ORIGIN))
    } catch (_: JSONException) {
        null
    }

private const val ORIGIN = "origin"

internal fun TxnEntity.timeEvidence(): TimeEvidence = TimeEvidence(
    occurredOn = LocalDate.parse(occurredOnLocal),
    occurredAt = Instant.parse(occurredAt),
    basis = TimeBasis.parse(timeBasis),
    windowMin = timeWindowMin,
    daypart = Daypart.parse(daypart),
    sourceAt = sourceAt?.let(Instant::parse),
)

internal fun TxnEntity.withTime(e: TimeEvidence): TxnEntity = copy(
    occurredOnLocal = e.occurredOn.toString(),
    occurredAt = e.occurredAt.toDbTime(),
    timeBasis = e.basis.wire,
    timeWindowMin = e.windowMin,
    daypart = e.daypart?.wire,
    sourceAt = e.sourceAt?.toDbTime(),
)

/** What the edit screen's time line shows: the clock in the row's own zone, only when the basis has one. */
internal fun TxnEntity.storedTime(fallback: ZoneId): StoredTime {
    val basis = TimeBasis.parse(timeBasis)
    val clock = Instant.parse(occurredAt).atZone(zone(fallback)).toLocalTime().takeIf { basis.hasClock }
    return StoredTime(basis, clock, Daypart.parse(daypart))
}

/** `txn.entry_method` from where the save came from (P17 Phase 0 Q1: no more "keypad" for every row). */
internal fun entryMethodOf(channel: Channel): String = when (channel) {
    Channel.MANUAL -> "keypad"
    Channel.WIDGET -> "quick_add"
    Channel.VOICE -> "voice"
    Channel.CHAT, Channel.AGENT -> "nl_text"
    Channel.SMS -> "inbox_accept"
    Channel.IMPORT -> "import"
}

/** Only entries a person logs by hand form logging sessions; bank alerts and imports have their own times. */
internal fun Channel.logsByHand(): Boolean = this != Channel.SMS && this != Channel.IMPORT

private const val TZ = "tz"
