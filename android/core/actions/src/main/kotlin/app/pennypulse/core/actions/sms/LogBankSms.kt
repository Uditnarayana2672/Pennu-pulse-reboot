package app.pennypulse.core.actions.sms

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.categories.CreateCategoryAction
import app.pennypulse.core.actions.categories.CreateCategoryInput
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.EntryOrigin
import app.pennypulse.domain.budget.SaveSummary
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.localmodel.NoteReader
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.repo.CategoryOutcome
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.repo.NewCategory
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.sms.BankSms
import app.pennypulse.domain.sms.BankSmsParser
import app.pennypulse.domain.sms.SmsLedger
import app.pennypulse.domain.sms.SmsMessage
import app.pennypulse.domain.sms.SmsVerdict
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class SmsOutcome { LOGGED, SKIPPED, FAILED }

/**
 * Turns one bank message into an entry. The category is the one this payee's accepted entries had, else "Other"; the account is the
 * one the message names, else the primary one. It goes under To review until two accepted entries in a row agree on the category.
 */
class LogBankSms(
    private val actions: ActionExecutor,
    private val ledger: SmsLedger,
    private val accounts: AccountReader,
    private val categories: CategoryReader,
    private val reader: NoteReader,
    private val clock: Clock,
) {
    private val one = Mutex()

    suspend fun log(message: SmsMessage): SmsOutcome = one.withLock {
        val day = LocalDate.ofInstant(message.receivedAt, clock.zone)
        val sms = when (val verdict = BankSmsParser.parse(message)) {
            SmsVerdict.NotBank -> return@withLock SmsOutcome.SKIPPED
            is SmsVerdict.Read -> verdict.sms
            is SmsVerdict.Unsure -> {
                if (ledger.logged(verdict.guess.reference)) return@withLock SmsOutcome.SKIPPED
                byModel(verdict, day) ?: return@withLock SmsOutcome.SKIPPED
            }
        }
        if (ledger.logged(sms.reference)) return@withLock SmsOutcome.SKIPPED
        save(sms, day)
    }

    /** The patterns found more than one figure: a model picks, and only a figure that is in the message counts. */
    private suspend fun byModel(
        unsure: SmsVerdict.Unsure,
        day: LocalDate,
    ): BankSms? {
        val read = (reader.read(unsure.masked, day) as? PennyResult.Ok)?.value ?: return null
        val said = read.entries.map { it.amount } + read.open.mapNotNull { it.amount }
        val amount = said.firstOrNull { it in unsure.amounts } ?: return null
        return unsure.guess.copy(amount = amount)
    }

    private suspend fun save(
        sms: BankSms,
        day: LocalDate,
    ): SmsOutcome {
        val kind = if (sms.credit) CategoryKind.INCOME else CategoryKind.EXPENSE
        val live = categories.observe(kind).first().map { it.category }.filterNot { it.archived }
        val memory = sms.counterparty?.let { ledger.payee(it, sms.credit) }
        val known = memory?.categoryId?.takeIf { id -> live.any { it.id == id } }
        val categoryId = known ?: live.firstOrNull { it.name.equals(otherName(kind), ignoreCase = true) }?.id
            ?: createOther(kind) ?: live.firstOrNull()?.id ?: return SmsOutcome.FAILED
        val draft = TransactionDraft(
            id = UUID.nameUUIDFromBytes(sms.reference.toByteArray()).toString(),
            mode = if (sms.credit) AddMode.INCOME else AddMode.EXPENSE,
            amount = sms.amount,
            categoryId = categoryId,
            accountId = account(sms),
            date = day,
            note = memory?.note,
            channel = Channel.SMS,
            categoryGuessed = known == null || (memory?.agreed ?: 0) < AGREED_ENOUGH,
            origin = EntryOrigin.SMS,
            counterparty = sms.counterparty,
            externalRef = sms.reference,
        )
        val saved = actions.run<SaveSummary>(LogTransactionAction.NAME, draft, CONSENTED)
        return if (saved is PennyResult.Ok) SmsOutcome.LOGGED else SmsOutcome.FAILED
    }

    /** The account whose name carries the digits or the bank the message names; otherwise the primary one. */
    private suspend fun account(sms: BankSms): String? {
        val live = accounts.observeAccountsWithBalances().first().map { it.account }.filterNot { it.isArchived }
        val byDigits = sms.last4?.let { digits -> live.firstOrNull { digits in it.name } }
        val ofBank = sms.bank?.let { bank -> live.filter { it.name.contains(bank, ignoreCase = true) } }.orEmpty()
        val byBank = ofBank.firstOrNull { it.type.contains("card") == sms.onCard } ?: ofBank.firstOrNull()
        return (byDigits ?: byBank ?: live.firstOrNull { it.isPrimary })?.id
    }

    private fun otherName(kind: CategoryKind) = if (kind == CategoryKind.INCOME) "Other income" else "Other"

    /** An entry needs a category, and onboarding offers no "Other" to people who never needed one. */
    private suspend fun createOther(kind: CategoryKind): String? {
        val expense = kind == CategoryKind.EXPENSE
        val new = NewCategory(
            name = otherName(kind),
            icon = "tabler:dots",
            kind = kind,
            bucket = Bucket.NEEDS.takeIf { expense },
            flexibility = MIDDLE.takeIf { expense },
            pinned = false,
        )
        val outcome = actions.run<CategoryOutcome>(CreateCategoryAction.NAME, CreateCategoryInput(new, confirmWarning = true), CONSENTED)
        return ((outcome as? PennyResult.Ok)?.value as? CategoryOutcome.Saved)?.category?.id
    }

    private companion object {
        const val AGREED_ENOUGH = 2
        const val MIDDLE = 3

        /** Switching the setting on, after its notice, is the person's yes to each entry; To review is where they check them. */
        val CONSENTED = ActionContext(Channel.SMS, locked = false, confirmedBy = Confirmation.Dialog)
    }
}
