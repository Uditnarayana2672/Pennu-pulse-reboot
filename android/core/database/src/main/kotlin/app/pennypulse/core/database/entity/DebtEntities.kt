package app.pennypulse.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room v9 (P18, DT-C2): the schedule of a Debt category, one row per category. [debtType] is "emi", "borrowed" or "one_time".
 * EMI: [emiAmountMinor], [lastDueMonth] ("yyyy-MM", the last month an EMI falls due) and optionally [dueDay] (1..31, clamped to the
 * month's length when read). Borrowed and one-time: [totalOwedMinor] and [dueOn] (required for one-time). [counterpartyName] is the
 * lender or the person owed. Money is minor units. The remaining amount owed is computed from the entries, never stored.
 * User data: backed up and exported. Soft delete (rule 9). No foreign key, like the other tables added after the port: reads join
 * live categories, and the category's own hard delete removes this row.
 */
@Entity(tableName = "debt_detail")
data class DebtDetailEntity(
    @PrimaryKey @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "debt_type") val debtType: String,
    @ColumnInfo(name = "emi_amount_minor") val emiAmountMinor: Long?,
    @ColumnInfo(name = "last_due_month") val lastDueMonth: String?,
    @ColumnInfo(name = "due_day") val dueDay: Int?,
    @ColumnInfo(name = "total_owed_minor") val totalOwedMinor: Long?,
    @ColumnInfo(name = "counterparty_name") val counterpartyName: String?,
    @ColumnInfo(name = "due_on") val dueOn: String?,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?,
    @ColumnInfo(name = "version") val version: Int,
)
