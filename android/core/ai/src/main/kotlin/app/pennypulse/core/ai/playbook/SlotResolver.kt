package app.pennypulse.core.ai.playbook

import app.pennypulse.core.ai.context.MoneySnapshot
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.port.ProfileReader
import app.pennypulse.domain.result.getOrNull
import kotlinx.coroutines.flow.first

/** Fills a playbook slot from the user's own data before anyone is asked (LLD 22 §7.4). Null means the data has no answer. */
fun interface SlotResolver {
    suspend fun resolve(name: String, question: PreparedInput): String?

    companion object {
        val NONE = SlotResolver { _, _ -> null }
    }
}

/** The six resolvers a playbook slot may name (`Playbooks.RESOLVERS`), all read from the money snapshot, the profile and the message's own lists. */
class SnapshotSlotResolver(private val snapshot: MoneySnapshot, private val profile: ProfileReader) : SlotResolver {
    override suspend fun resolve(name: String, question: PreparedInput): String? {
        val facts = snapshot.current().getOrNull()
        fun idOf(categoryName: String?) =
            question.categories.firstOrNull { !it.income && !it.archived && it.name.equals(categoryName, ignoreCase = true) }?.id
        return when (name) {
            "over_pace_categories" ->
                idOf(facts?.pace?.categories?.firstOrNull { it.status == BudgetStatus.Breached || it.status == BudgetStatus.OverPace }?.name)
            "top_categories" -> idOf(facts?.top?.firstOrNull()?.name)
            "last_entries" -> facts?.recent?.firstOrNull()?.category?.let(::idOf)
            "default_period" -> "this"
            "default_account" -> question.accounts.firstOrNull { it.isDefault }?.id
            "profile_income" -> profile.profile.first()?.monthlyIncomeMinor?.takeIf { it > 0 }?.toString()
            else -> null
        }
    }
}
