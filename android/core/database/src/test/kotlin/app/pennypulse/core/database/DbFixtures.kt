package app.pennypulse.core.database

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.database.entity.AccountEntity
import app.pennypulse.core.database.entity.BalanceAnchorEntity
import app.pennypulse.core.database.entity.BudgetLimitEntity
import app.pennypulse.core.database.entity.BudgetPeriodEntity
import app.pennypulse.core.database.entity.CategoryEntity
import app.pennypulse.core.database.entity.TxnEntity

const val NOW = "2026-08-11T12:00:00Z"
const val UID = LocalUser.ID

fun newDb(): PennyDatabase = PennyDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())

fun period(
    id: String = "p1",
    start: String = "2026-07-28",
    end: String = "2026-08-27",
) = BudgetPeriodEntity(
    id = id,
    userId = UID,
    startsOn = start,
    endsOn = end,
    createdAt = NOW,
    updatedAt = NOW,
)

fun category(
    id: String,
    name: String = id,
    kind: String = "expense",
    bucket: String? = if (kind == "expense") "NEEDS" else null,
    flex: Int? = if (kind == "expense") 3 else null,
    archived: Boolean = false,
    normalized: String = name.lowercase(),
) = CategoryEntity(
    id = id,
    userId = UID,
    name = name,
    nameNormalized = normalized,
    icon = "tabler:dots",
    kind = kind,
    defaultBucket = bucket,
    flexibility = flex,
    isArchived = archived,
    createdAt = NOW,
    updatedAt = NOW,
)

fun account(
    id: String,
    name: String = id,
    type: String = "bank",
    archived: Boolean = false,
) = AccountEntity(
    id = id,
    userId = UID,
    name = name,
    nameNormalized = name.lowercase(),
    type = type,
    isArchived = archived,
    createdAt = NOW,
    updatedAt = NOW,
)

fun limit(
    id: String,
    periodId: String,
    categoryId: String,
    minor: Long = 100_000,
) = BudgetLimitEntity(
    id = id,
    userId = UID,
    budgetPeriodId = periodId,
    categoryId = categoryId,
    limitMinor = minor,
    createdAt = NOW,
    updatedAt = NOW,
)

fun spend(
    id: String,
    categoryId: String?,
    periodId: String?,
    minor: Long = 26_000,
    bucket: String? = "WANTS",
) = TxnEntity(
    id = id,
    userId = UID,
    categoryId = categoryId,
    budgetPeriodId = periodId,
    amountMinor = minor,
    direction = "out",
    bucket = bucket,
    occurredAt = NOW,
    occurredOnLocal = "2026-08-11",
    createdAt = NOW,
    createdOnLocal = "2026-08-11",
    updatedAt = NOW,
)

fun income(
    id: String,
    categoryId: String,
    periodId: String?,
    minor: Long = 2_625_000,
) = TxnEntity(
    id = id,
    userId = UID,
    categoryId = categoryId,
    budgetPeriodId = periodId,
    amountMinor = minor,
    direction = "in",
    occurredAt = NOW,
    occurredOnLocal = "2026-08-11",
    createdAt = NOW,
    createdOnLocal = "2026-08-11",
    updatedAt = NOW,
)

fun transferLeg(
    id: String,
    peer: String,
    role: String,
    accountId: String?,
    periodId: String?,
    excluded: Boolean = true,
) = TxnEntity(
    id = id,
    userId = UID,
    categoryId = null,
    accountId = accountId,
    budgetPeriodId = periodId,
    amountMinor = 500_000,
    direction = "transfer",
    bucket = null,
    transferRole = role,
    transferPeerTxnId = peer,
    isExcluded = excluded,
    source = "manual",
    occurredAt = NOW,
    occurredOnLocal = "2026-08-11",
    createdAt = NOW,
    createdOnLocal = "2026-08-11",
    updatedAt = NOW,
)

fun anchor(
    id: String,
    accountId: String,
    opening: Boolean = true,
) = BalanceAnchorEntity(
    id = id,
    userId = UID,
    accountId = accountId,
    amountMinor = 1_240_000,
    observedAt = NOW,
    observedOnLocal = "2026-08-11",
    source = if (opening) "opening" else "manual",
    isOpening = opening,
    createdAt = NOW,
)

/** Migration tests that start below v5: rebuilds `txn` exactly as v4 had it: the v5 DDL without the five columns and their checks (SQLite cannot drop them). */
fun downgradeTxnToV4(raw: android.database.sqlite.SQLiteDatabase) {
    val v5 = app.pennypulse.core.database.schema.PortedSchema.createTables.single { "CREATE TABLE txn (" in it }
    val v4 = v5.lines().filterNot { line ->
        V5_COLUMNS.any { line.trim().startsWith("$it ") } || V5_CHECKS.any { it in line }
    }.joinToString("\n")
    val columns = raw.rawQuery("PRAGMA table_info(txn)", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(1)) } }
        .filterNot { it in V5_COLUMNS }.joinToString()
    raw.execSQL("PRAGMA foreign_keys = OFF")
    raw.execSQL("PRAGMA legacy_alter_table = ON")
    raw.execSQL("ALTER TABLE txn RENAME TO txn_v5")
    raw.execSQL(v4)
    raw.execSQL("INSERT INTO txn ($columns) SELECT $columns FROM txn_v5")
    raw.execSQL("DROP TABLE txn_v5")
    app.pennypulse.core.database.schema.PortedSchema.createIndexes.filter { " ON txn " in it || " ON txn(" in it || " ON txn (" in it }.forEach(raw::execSQL)
}

private val V5_COLUMNS = setOf("time_basis", "time_window_min", "daypart", "source_at", "logging_session_id")
private val V5_CHECKS = listOf("txn_time_basis_check", "txn_daypart_check", "txn_time_window_check")
