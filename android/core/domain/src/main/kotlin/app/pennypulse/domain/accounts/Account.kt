package app.pennypulse.domain.accounts

/** An account as screens see it (P8 part B). Only the fields a screen reads; the Room entity stays in :core:data (S1-C4). */
data class Account(
    val id: String,
    val name: String,
    val type: String,
    val icon: String?,
    val isArchived: Boolean,
    /** The primary account (Charan's home item 12): an entry that doesn't say which account goes here. At most one, never archived. */
    val isPrimary: Boolean = false,
)

/** An account with its derived balance (ADR-01) and how many live transactions use it. Moved from :core:data. */
data class AccountWithBalance(val account: Account, val balanceMinor: Long, val transactionCount: Int)

/** An account to create ([id] null, [balanceMinor] the opening balance) or update ([balanceMinor] null keeps the balance; else a correction). */
data class AccountDraft(
    val id: String?,
    val name: String,
    val icon: String,
    val type: String,
    val balanceMinor: Long?,
    /** True makes this the primary account (the old one stops being it); false stops it being primary; null leaves it as it is. */
    val primary: Boolean? = null,
)
