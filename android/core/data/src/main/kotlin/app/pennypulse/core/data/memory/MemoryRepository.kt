package app.pennypulse.core.data.memory

import androidx.room.withTransaction
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.PennyAdviceEntity
import app.pennypulse.core.database.entity.PennyMemoryEntity
import app.pennypulse.domain.memory.AdviceEntry
import app.pennypulse.domain.memory.AdviceSource
import app.pennypulse.domain.memory.MemoryKind
import app.pennypulse.domain.memory.MemoryLine
import app.pennypulse.domain.memory.MemoryRules
import app.pennypulse.domain.memory.MemoryStatus
import app.pennypulse.domain.memory.MemoryStore
import app.pennypulse.domain.memory.MemoryValue
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

/** `values_json` and `summary_values`: `{"P1":{"text":"…"},"G.1":{"minor":9000000}}`. Money is Long minor units. */
internal object MemoryValuesJson {
    fun encode(values: Map<String, MemoryValue>): String = JSONObject().apply {
        values.forEach { (name, value) ->
            put(name, JSONObject().apply { value.minor?.let { put("minor", it) } ?: put("text", value.text.orEmpty()) })
        }
    }.toString()

    fun decode(json: String?): Map<String, MemoryValue> {
        if (json.isNullOrBlank()) return emptyMap()
        val root = JSONObject(json)
        return root.keys().asSequence().associateWith { name ->
            val value = root.getJSONObject(name)
            if (value.has("minor")) MemoryValue(minor = value.getLong("minor")) else MemoryValue(text = value.getString("text"))
        }
    }
}

/** [MemoryStore] on the main database, so the Drive backup carries it (P16b Phase 0 Q6). */
class RoomMemoryStore @Inject constructor(private val db: PennyDatabase, private val clock: Clock) : MemoryStore {
    private val dao get() = db.memoryDao()

    override fun observeLines(): Flow<List<MemoryLine>> = dao.observe().map { rows -> rows.mapNotNull(::line) }

    override suspend fun lines(): List<MemoryLine> = dao.all().mapNotNull(::line)

    override suspend fun save(line: MemoryLine) {
        db.withTransaction {
            dao.deleteByKey(line.kind.stored, line.key)
            dao.insert(
                PennyMemoryEntity(
                    line.id, line.kind.stored, line.key, line.textMasked, MemoryValuesJson.encode(line.values), line.status.stored,
                    line.sourceMessageId, line.sourceStart, line.sourceEnd, line.createdAt.toDbTime(), line.lastUsedAt?.toDbTime(),
                    line.announcedAt?.toDbTime(),
                ),
            )
            val over = dao.count() - MemoryRules.MAX_LINES
            if (over > 0) dao.leastUsed(line.id, over).forEach { dao.delete(it) }
        }
    }

    override suspend fun remove(id: String) = dao.delete(id)

    override suspend fun keep(id: String) = dao.setStatus(id, MemoryStatus.ACTIVE.stored)

    override suspend fun markUsed(ids: Collection<String>) {
        if (ids.isNotEmpty()) dao.markUsed(ids.toList(), now())
    }

    override suspend fun markAnnounced(ids: Collection<String>) {
        if (ids.isNotEmpty()) dao.markAnnounced(ids.toList(), now())
    }

    override suspend fun clear() {
        db.withTransaction {
            dao.clearMemory()
            dao.clearAdvice()
        }
    }

    override suspend fun addAdvice(entry: AdviceEntry) = dao.insertAdvice(
        PennyAdviceEntity(
            entry.id, entry.textMasked, MemoryValuesJson.encode(entry.values), entry.playbookId, entry.source.stored,
            entry.advisedOn.toString(), entry.periodId, entry.categoryId, entry.outcome, null, now(),
        ),
    )

    override suspend fun advice(): List<AdviceEntry> = dao.advice().map {
        AdviceEntry(
            it.id, it.adviceMasked, MemoryValuesJson.decode(it.valuesJson), it.playbookId,
            AdviceSource.entries.firstOrNull { source -> source.stored == it.source } ?: AdviceSource.PROPOSAL,
            LocalDate.parse(it.advisedOn), it.periodId, it.categoryId, it.outcomeMasked,
        )
    }

    override suspend fun setOutcome(id: String, outcome: String) = dao.setOutcome(id, outcome, now())

    private fun now(): String = Instant.now(clock).toDbTime()

    /** A kind this build doesn't know (from a newer backup) is left alone. */
    private fun line(row: PennyMemoryEntity): MemoryLine? {
        val kind = MemoryKind.parse(row.kind) ?: return null
        return MemoryLine(
            row.id, kind, row.keyNormalized, row.textMasked, MemoryValuesJson.decode(row.valuesJson),
            if (row.status == MemoryStatus.PROPOSED.stored) MemoryStatus.PROPOSED else MemoryStatus.ACTIVE,
            row.sourceMessageId, row.sourceStart, row.sourceEnd, Instant.parse(row.createdAt),
            row.lastUsedAt?.let(Instant::parse), row.announcedAt?.let(Instant::parse),
        )
    }
}
