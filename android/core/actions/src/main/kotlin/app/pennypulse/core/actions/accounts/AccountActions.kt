package app.pennypulse.core.actions.accounts

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.accounts.AccountDraft
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.port.AccountWriter
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import kotlinx.coroutines.flow.first

private fun spec(
    name: ActionName,
    kind: ActionKind = ActionKind.WRITE,
    outputFields: List<OutputField> = emptyList(),
    featureKey: FeatureKey = FeatureKey.SCREENS_ALL,
) = ActionSpec(name, kind, featureKey, lockSafe = false, outputFields = outputFields)

private val ID = listOf(OutputField("id", Sensitivity.PUBLIC))

/** `create_account` (LLD 04 §5): name, icon, type and the opening balance anchor (ADR-01). Input: a draft with no id. Output: the new id. */
class CreateAccountAction(private val writer: AccountWriter) : Action<AccountDraft, String> {
    override val spec = spec(NAME, outputFields = ID)

    override suspend fun run(
        input: AccountDraft,
        ctx: ActionContext,
    ): PennyResult<String> =
        if (input.id != null || input.balanceMinor == null) {
            PennyResult.Err(PennyError.Validation(mapOf("account" to "create_needs_no_id_and_an_opening_balance")))
        } else {
            writer.saveAccount(input)
        }

    companion object {
        val NAME = ActionName("create_account")
    }
}

/**
 * `update_account`: name, icon, type and, when it changed, a new balance anchor (a correction, ADR-01) in one Room transaction.
 * Phase 0 point 2: there is no separate `correct_balance` until chat needs it.
 */
class UpdateAccountAction(private val writer: AccountWriter) : Action<AccountDraft, String> {
    override val spec = spec(NAME, outputFields = ID)

    override suspend fun run(
        input: AccountDraft,
        ctx: ActionContext,
    ): PennyResult<String> =
        if (input.id == null) PennyResult.Err(PennyError.Validation(mapOf("account" to "update_needs_an_id"))) else writer.saveAccount(input)

    companion object {
        val NAME = ActionName("update_account")
    }
}

/** `archive_account`: hidden from pickers, history kept. Input: the account id. */
class ArchiveAccountAction(private val writer: AccountWriter) : Action<String, Unit> {
    override val spec = spec(NAME)

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<Unit> = writer.archive(input)

    companion object {
        val NAME = ActionName("archive_account")
    }
}

/** `restore_account` (approved in Phase 0). Input: the account id. */
class RestoreAccountAction(private val writer: AccountWriter) : Action<String, Unit> {
    override val spec = spec(NAME)

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<Unit> = writer.restore(input)

    companion object {
        val NAME = ActionName("restore_account")
    }
}

/** `delete_account` (DESTRUCTIVE, approved in Phase 0): soft delete, refused while any transaction points at it. */
class DeleteAccountAction(private val writer: AccountWriter) : Action<String, Unit> {
    override val spec = spec(NAME, kind = ActionKind.DESTRUCTIVE)

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<Unit> = writer.delete(input)

    companion object {
        val NAME = ActionName("delete_account")
    }
}

/** `list_accounts` (READ): names and balances are CORE. Input: nothing. Archived accounts are included and say so. */
class ListAccountsAction(private val reader: AccountReader) : Action<Unit, List<AccountWithBalance>> {
    override val spec =
        spec(
            NAME,
            kind = ActionKind.READ,
            outputFields =
            listOf(
                OutputField("id", Sensitivity.PUBLIC),
                OutputField("name", Sensitivity.CORE),
                OutputField("type", Sensitivity.PUBLIC),
                OutputField("archived", Sensitivity.PUBLIC),
                OutputField("balance", Sensitivity.CORE),
            ),
        )

    override suspend fun run(
        input: Unit,
        ctx: ActionContext,
    ): PennyResult<List<AccountWithBalance>> = PennyResult.Ok(reader.observeAccountsWithBalances().first())

    companion object {
        val NAME = ActionName("list_accounts")
    }
}

/** `get_balance` (READ, reads_basic): one account's derived balance (ADR-01), CORE. Input: the account id. */
class GetBalanceAction(private val reader: AccountReader) : Action<String, Long> {
    override val spec = spec(NAME, kind = ActionKind.READ, featureKey = FeatureKey.READS_BASIC, outputFields = listOf(OutputField("balance", Sensitivity.CORE)))

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<Long> =
        reader.observeAccountsWithBalances().first().firstOrNull { it.account.id == input }
            ?.let { PennyResult.Ok(it.balanceMinor) }
            ?: PennyResult.Err(PennyError.NotFound)

    companion object {
        val NAME = ActionName("get_balance")
    }
}
