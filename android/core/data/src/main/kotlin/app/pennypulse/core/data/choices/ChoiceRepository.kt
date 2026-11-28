package app.pennypulse.core.data.choices

import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.BehaviourDismissalEntity
import app.pennypulse.core.database.entity.BehaviourLabelEntity
import app.pennypulse.core.database.entity.SpendPreferenceEntity
import app.pennypulse.domain.behaviour.BehaviourLabel
import app.pennypulse.domain.behaviour.Dismissal
import app.pennypulse.domain.behaviour.LabelKind
import app.pennypulse.domain.behaviour.PreferenceTarget
import app.pennypulse.domain.behaviour.PreferenceValue
import app.pennypulse.domain.behaviour.SpendChoiceData
import app.pennypulse.domain.behaviour.SpendChoiceStore
import app.pennypulse.domain.behaviour.SpendPreference
import app.pennypulse.domain.repo.IdGenerator
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [SpendChoiceStore] on the main database, so the Drive backup carries it. A row this build can't read is left alone. */
class RoomSpendChoiceStore @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) : SpendChoiceStore {
    private val dao get() = db.choiceDao()

    override fun observe(): Flow<SpendChoiceData> = dao.changes().map { load() }

    override suspend fun load(): SpendChoiceData = SpendChoiceData(
        dao.preferences().mapNotNull(::preference),
        dao.labels().mapNotNull(::label),
        dao.dismissals().map { Dismissal(it.signature, it.until?.let(LocalDate::parse)) },
    )

    override suspend fun savePreference(preference: SpendPreference) {
        val at = now()
        dao.insert(
            SpendPreferenceEntity(
                ids.newId(), preference.target.stored, preference.key, preference.value.stored, preference.periodId ?: USUAL, SOURCE, at, at, null,
            ),
        )
    }

    override suspend fun saveLabel(label: BehaviourLabel) {
        val at = now()
        dao.insert(BehaviourLabelEntity(ids.newId(), label.signature, label.kind.stored, label.label, USUAL, label.sourceMessageId, at, at, null))
    }

    override suspend fun dismiss(signature: String, until: LocalDate?) =
        dao.insert(BehaviourDismissalEntity(ids.newId(), signature, until?.toString(), now(), null))

    override suspend fun removePreference(target: PreferenceTarget, key: String, periodId: String?) =
        dao.deletePreference(target.stored, key, periodId ?: USUAL, now())

    override suspend fun removeLabel(signature: String, kind: LabelKind) = dao.deleteLabel(signature, kind.stored, now())

    override suspend fun restore(signature: String) = dao.deleteDismissal(signature, now())

    override suspend fun clear() = dao.clearAll(now())

    private fun preference(row: SpendPreferenceEntity): SpendPreference? {
        val target = PreferenceTarget.entries.firstOrNull { it.stored == row.targetKind } ?: return null
        val value = PreferenceValue.parse(row.value) ?: return null
        return SpendPreference(target, row.target, value, row.scope.takeIf { it != USUAL })
    }

    private fun label(row: BehaviourLabelEntity): BehaviourLabel? =
        LabelKind.entries.firstOrNull { it.stored == row.kind }?.let { BehaviourLabel(row.signature, it, row.label, row.sourceMessageId) }

    private fun now(): String = Instant.now(clock).toDbTime()

    private companion object {
        const val USUAL = "usual"

        /** Only an answer of the user's own is ever saved. */
        const val SOURCE = "user"
    }
}
