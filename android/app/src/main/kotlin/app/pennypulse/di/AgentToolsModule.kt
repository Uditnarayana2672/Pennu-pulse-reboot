package app.pennypulse.di

import app.pennypulse.core.actions.ActionCatalog
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.ai.tools.AppActionProvider
import app.pennypulse.core.ai.tools.ToolCatalog
import app.pennypulse.core.ai.tools.ToolsetSelector
import app.pennypulse.domain.port.LedgerReader
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AgentToolsModule {
    @Provides
    @Singleton
    fun catalog(actions: ActionCatalog, executor: ActionExecutor, ledger: LedgerReader, policy: PolicyEngine): ToolCatalog =
        ToolCatalog(AppActionProvider(actions, executor, ledger, policy))

    @Provides
    fun selector(catalog: ToolCatalog, policy: PolicyEngine): ToolsetSelector = ToolsetSelector(catalog, policy)
}
