package app.pennypulse.core.actions.behaviour

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.domain.behaviour.BehaviourLabel
import app.pennypulse.domain.behaviour.SpendChoiceStore
import app.pennypulse.domain.behaviour.SpendPreference
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult

/*
 * The user's own choices about their spending (LLD 23 §7, §11.3). Chat reaches these through the review form, or through the answer to
 * Penny's one question (§7.2). None of them changes a budget, a limit or an entry.
 */

private fun spec(name: ActionName) = ActionSpec(name, ActionKind.WRITE, FeatureKey.SCREENS_ALL, lockSafe = false, outputFields = emptyList())

/** `set_spend_preference`: how flexible a category or a habit is, usually or for one budget period. */
class SetSpendPreferenceAction(private val store: SpendChoiceStore) : Action<SpendPreference, Unit> {
    override val spec = spec(NAME)

    override suspend fun run(input: SpendPreference, ctx: ActionContext): PennyResult<Unit> {
        if (input.key.isBlank()) return PennyResult.Err(PennyError.Validation(mapOf("target" to "blank")))
        store.savePreference(input)
        return PennyResult.Ok(Unit)
    }

    companion object {
        val NAME = ActionName("set_spend_preference")
    }
}

/** `confirm_label`: the name the user gave a habit or a one-off. It never rewrites a note. */
class ConfirmLabelAction(private val store: SpendChoiceStore) : Action<BehaviourLabel, Unit> {
    override val spec = spec(NAME)

    override suspend fun run(input: BehaviourLabel, ctx: ActionContext): PennyResult<Unit> {
        val label = input.label.trim().take(MAX_LENGTH)
        if (label.isEmpty()) return PennyResult.Err(PennyError.Validation(mapOf("label" to "blank")))
        store.saveLabel(input.copy(label = label))
        return PennyResult.Ok(Unit)
    }

    companion object {
        val NAME = ActionName("confirm_label")
        const val MAX_LENGTH = 40
    }
}

/** `dismiss_finding`: "don't show this again", for good until undone on the memory screen. */
class DismissFindingAction(private val store: SpendChoiceStore) : Action<String, Unit> {
    override val spec = spec(NAME)

    override suspend fun run(input: String, ctx: ActionContext): PennyResult<Unit> {
        if (input.isBlank()) return PennyResult.Err(PennyError.Validation(mapOf("signature" to "blank")))
        store.dismiss(input)
        return PennyResult.Ok(Unit)
    }

    companion object {
        val NAME = ActionName("dismiss_finding")
    }
}
