package app.pennypulse.core.actions

/** Every registered action, found by name or alias (LLD 04 §1). */
interface ActionCatalog {
    fun find(name: ActionName): Action<*, *>?

    fun all(): List<ActionSpec>
}

/**
 * Built from a set so Hilt multibinding can feed it: adding an action never edits the catalog.
 * Fails at construction when two actions share a name or alias, so a clash can never resolve silently.
 */
class SetActionCatalog(actions: Set<Action<*, *>>) : ActionCatalog {
    private val byName: Map<ActionName, Action<*, *>>
    private val specs: List<ActionSpec> = actions.map { it.spec }.sortedBy { it.name.value }

    init {
        val index = mutableMapOf<ActionName, Action<*, *>>()
        for (action in actions) {
            for (name in setOf(action.spec.name) + action.spec.aliases) {
                val existing = index.put(name, action)
                require(existing == null) {
                    "Duplicate action name '${name.value}' in ${existing?.spec?.name?.value} and ${action.spec.name.value}"
                }
            }
        }
        byName = index
    }

    override fun find(name: ActionName): Action<*, *>? = byName[name]

    override fun all(): List<ActionSpec> = specs
}
