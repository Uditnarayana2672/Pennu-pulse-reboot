package app.pennypulse.core.ai.harness

import app.pennypulse.domain.behaviour.BehaviourLabel
import app.pennypulse.domain.behaviour.Dismissal
import app.pennypulse.domain.behaviour.LabelKind
import app.pennypulse.domain.behaviour.PreferenceTarget
import app.pennypulse.domain.behaviour.SpendChoiceData
import app.pennypulse.domain.behaviour.SpendChoiceStore
import app.pennypulse.domain.behaviour.SpendPreference
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow

/** The spending choices in memory. */
class FakeChoices : SpendChoiceStore {
    val data = MutableStateFlow(SpendChoiceData())

    override fun observe() = data

    override suspend fun load() = data.value

    override suspend fun savePreference(preference: SpendPreference) {
        data.value = data.value.copy(preferences = data.value.preferences + preference)
    }

    override suspend fun saveLabel(label: BehaviourLabel) {
        data.value = data.value.copy(labels = data.value.labels + label)
    }

    override suspend fun dismiss(signature: String, until: LocalDate?) {
        data.value = data.value.copy(dismissals = data.value.dismissals + Dismissal(signature, until))
    }

    override suspend fun removePreference(target: PreferenceTarget, key: String, periodId: String?) = Unit

    override suspend fun removeLabel(signature: String, kind: LabelKind) = Unit

    override suspend fun restore(signature: String) = Unit

    override suspend fun clear() {
        data.value = SpendChoiceData()
    }
}
