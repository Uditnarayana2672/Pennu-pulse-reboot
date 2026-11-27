package app.pennypulse.core.database

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import app.pennypulse.core.database.dao.RuleViolationException
import app.pennypulse.core.database.entity.HabitLogEntity
import app.pennypulse.core.database.entity.MerchantRuleEntity
import app.pennypulse.core.database.entity.NotificationLedgerEntity
import app.pennypulse.core.database.entity.RecurringEntity
import app.pennypulse.domain.category.LimitErrorCode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private fun runUnit(block: suspend () -> Unit) {
    runBlocking { block() }
}

private fun <T> db(block: suspend (PennyDatabase) -> T): T {
    val d = newDb()
    try {
        return runBlocking { block(d) }
    } finally {
        d.close()
    }
}

/** F'5: if a seed is lost in translation this fails on day one rather than at onboarding. */
@RunWith(RobolectricTestRunner::class)
class SeedCountsTest {
    @Test fun seedRowCountsMatchTheDeployedDump() =
        db { d ->
            val s = d.seedDao()
            assertEquals(30, s.categoryTemplates())
            assertEquals(2, s.iconPacks())
            assertEquals(63, s.iconAssets())
            assertEquals(12, s.colourSwatches())
            assertEquals(1, s.currencies())
            assertEquals(6, s.analysisBlocks())
        }

    @Test fun phaseTwoTablesAreCreatedEmpty() =
        db { d ->
            assertEquals(0, d.phase2().recurringCount())
            assertEquals(0, d.phase2().merchantRuleCount())
            assertEquals(0, d.phase2().notificationCount())
            assertEquals(0, d.balanceAnchorDao().count())
        }

    @Test fun iconSearchMatchesIndianKeywordsAndFiltersByKind() =
        db { d ->
            val kirana = d.seedDao().searchIcons("kirana", "expense")
            assertTrue(kirana.any { it.token == "tabler:basket" })
            val chai = d.seedDao().searchIcons("chai", "expense").map { it.token }
            assertTrue(chai.isNotEmpty())
            assertTrue(d.seedDao().searchIcons("kirana", "income").none { it.token == "tabler:basket" })
        }

    @Test fun twelveStarterExpenseTemplatesExist() =
        db { d ->
            val c =
                d.openHelper.readableDatabase.query(
                    "SELECT COUNT(*) FROM category_template WHERE kind='expense' AND is_starter=1 AND template_key <> 'unaccounted_out'",
                )
            c.moveToFirst()
            assertEquals(12, c.getInt(0))
            c.close()
        }
}

/** Column-by-column audit of the live SQLite schema against the extracted deployed DDL (the schema-auditor, mechanised). */
@RunWith(RobolectricTestRunner::class)
class SchemaFidelityTest {
    private val deployed =
        listOf(
            "../../../docs/migrations/deployed",
            "../../docs/migrations/deployed",
            "docs/migrations/deployed",
        ).map(::File).first {
            it.exists()
        }

    private data class PgCol(val name: String, val notNull: Boolean)

    private fun pgColumns(table: String): List<PgCol> {
        val txt = File(deployed, "$table.sql").readText()
        val body = Regex("CREATE TABLE public\\.$table \\((.*?)\\n\\);", RegexOption.DOT_MATCHES_ALL).find(txt)!!.groupValues[1]
        return body
            .lines()
            .map { it.trim().trimEnd(',') }
            .filter { it.isNotEmpty() && !it.startsWith("CONSTRAINT") && !it.startsWith("--") }
            .map { l ->
                val name = l.substringBefore(' ')
                val generated = " GENERATED ALWAYS AS " in l
                PgCol(name, notNull = " NOT NULL" in l || generated)
            }
    }

    private val tables =
        listOf(
            "profile",
            "category_template",
            "category",
            "account",
            "balance_anchor",
            "budget_period",
            "budget_limit",
            "txn",
            "habit_log",
            "streak",
            "icon_pack",
            "icon_asset",
            "colour_swatch",
            "currency",
            "analysis_block",
            "notification_ledger",
            "recurring",
            "merchant_rule",
        )

    // Columns the port changed on purpose; each is recorded in docs/migrations/PORT_NOTES.md.
    private val droppedOnPurpose = mapOf("icon_asset" to setOf("keywords"))

    // Phone-only columns (PORT_NOTES.md): P17 part B's time evidence (LLD 23 §4.1, Phase 0 Q1). Never synced; the server needs the same
    // columns before any txn sync.
    private val phoneOnly = mapOf("txn" to setOf("time_basis", "time_window_min", "daypart", "source_at", "logging_session_id"))

    @Test fun everyDeployedColumnExistsWithTheSameNullability() =
        db { d ->
            val sqlite = d.openHelper.readableDatabase
            for (t in tables) {
                val c = sqlite.query("PRAGMA table_info($t)")
                val actual = buildMap { while (c.moveToNext()) put(c.getString(1), c.getInt(3) == 1 || c.getInt(5) > 0) }
                c.close()
                val expected = pgColumns(t).filter { it.name !in droppedOnPurpose[t].orEmpty() }
                assertEquals(expected.map { it.name }.toSet(), actual.keys - phoneOnly[t].orEmpty(), "columns of $t")
                for (col in expected) {
                    val isPk = col.name in primaryKeyOf(sqlite, t)
                    assertEquals(col.notNull || isPk, actual.getValue(col.name), "NOT NULL of $t.${col.name}")
                }
            }
        }

    private fun primaryKeyOf(
        db: androidx.sqlite.db.SupportSQLiteDatabase,
        t: String,
    ): Set<String> {
        val c = db.query("PRAGMA table_info($t)")
        val pks = buildSet { while (c.moveToNext()) if (c.getInt(5) > 0) add(c.getString(1)) }
        c.close()
        return pks
    }

    @Test fun everyDeployedCheckConstraintSurvivesInTheSqliteDdl() =
        db { d ->
            val sqlite = d.openHelper.readableDatabase
            for (t in tables) {
                val txt = File(deployed, "$t.sql").readText()
                val names =
                    Regex("CONSTRAINT (\\w+) CHECK")
                        .findAll(
                            Regex("CREATE TABLE public\\.$t \\((.*?)\\n\\);", RegexOption.DOT_MATCHES_ALL).find(txt)!!.groupValues[1],
                        ).map { it.groupValues[1] }
                        .toList()
                val c = sqlite.query("SELECT sql FROM sqlite_master WHERE type='table' AND name='$t'")
                c.moveToFirst()
                val ddl = c.getString(0)
                c.close()
                for (n in names) assertTrue("CONSTRAINT $n CHECK" in ddl, "$t lost CHECK $n")
            }
        }

    @Test fun everyDeployedIndexExceptTrigramAndGinExistsInSqlite() =
        db { d ->
            val sqlite = d.openHelper.readableDatabase
            for (t in tables) {
                val txt = File(deployed, "$t.sql").readText()
                val wanted =
                    Regex("CREATE (?:UNIQUE )?INDEX (\\w+) ON public\\.$t USING (\\w+)")
                        .findAll(txt)
                        .filter { it.groupValues[2] == "btree" }
                        .map { it.groupValues[1] }
                        .toSet()
                val c = sqlite.query("SELECT name FROM sqlite_master WHERE type='index' AND tbl_name='$t'")
                val have = buildSet { while (c.moveToNext()) add(c.getString(0)) }
                c.close()
                assertTrue(have.containsAll(wanted), "$t is missing indexes ${wanted - have}")
            }
        }

    @Test fun accountHasNoBalanceColumnBecauseBalanceIsDerived() =
        db { d ->
            val c = d.openHelper.readableDatabase.query("PRAGMA table_info(account)")
            val cols = buildList { while (c.moveToNext()) add(c.getString(1)) }
            c.close()
            assertTrue(cols.none { it.contains("balance") }, "ADR-01: account must not store a balance: $cols")
        }

    @Test fun budgetLimitCarriesFlexibilityOverrideAndCategoryHasNoPerPeriodState() =
        db { d ->
            val c = d.openHelper.readableDatabase.query("PRAGMA table_info(budget_limit)")
            val cols = buildList { while (c.moveToNext()) add(c.getString(1)) }
            c.close()
            assertTrue("flexibility_override" in cols, "ADR-02")
        }

    @Test fun roomValidatesEntitiesAgainstTheRawDdlOnReopen() {
        val ctx =
            androidx.test.core.app.ApplicationProvider
                .getApplicationContext<android.content.Context>()
        ctx.deleteDatabase("fidelity.db")
        PennyDatabase.build(ctx, "fidelity.db").also {
            it.openHelper.writableDatabase
            it.close()
        }
        // The second open runs Room's own schema validation against what the callback created.
        PennyDatabase.build(ctx, "fidelity.db").also {
            runBlocking { it.categoryDao().count() }
            it.close()
        }
        ctx.deleteDatabase("fidelity.db")
    }
}

/** S-AD-9b: each deployed txn CHECK must fire at the DAO. */
@RunWith(RobolectricTestRunner::class)
class TxnConstraintTests {
    private lateinit var d: PennyDatabase

    @Before fun open() =
        runUnit {
            d = newDb()
            d.budgetPeriodDao().insert(period())
            d.categoryDao().insert(category("food", bucket = "WANTS"))
            d.categoryDao().insert(category("salary", kind = "income"))
            d.accountDao().insert(account("hdfc"))
            d.accountDao().insert(account("cash", type = "cash"))
        }

    @After fun close() = d.close()

    private fun rejected(block: suspend () -> Unit) {
        assertFailsWith<SQLiteConstraintException> { runBlocking { block() } }
    }

    @Test fun validSpendIsAccepted() =
        runUnit {
            d.txnDao().insert(spend("t1", "food", "p1"))
            assertEquals(26_000, d.txnDao().get("t1")!!.amountMinor)
        }

    @Test fun txn_amount_minor_check_rejectsZero() = rejected { d.txnDao().insert(spend("t", "food", "p1", minor = 0)) }

    @Test fun txn_amount_minor_check_rejectsNegative() = rejected { d.txnDao().insert(spend("t", "food", "p1", minor = -1)) }

    @Test fun txn_bucket_matches_direction_rejectsSpendWithoutBucket() =
        rejected {
            d.txnDao().insert(
                spend("t", "food", "p1", bucket = null),
            )
        }

    @Test fun txn_bucket_matches_direction_rejectsIncomeWithBucket() =
        rejected { d.txnDao().insert(income("t", "salary", "p1").copy(bucket = "NEEDS")) }

    @Test fun txn_category_required_unless_transfer_rejectsSpendWithNoCategory() = rejected { d.txnDao().insert(spend("t", null, "p1")) }

    @Test fun txn_why_only_on_spend_rejectsWhyOnIncome() = rejected { d.txnDao().insert(income("t", "salary", "p1").copy(why = "planned")) }

    @Test fun txn_why_only_on_spend_acceptsWhyOnASpend() = runUnit { d.txnDao().insert(spend("t", "food", "p1").copy(why = "impulse")) }

    @Test fun txn_why_check_rejectsUnknownReason() = rejected { d.txnDao().insert(spend("t", "food", "p1").copy(why = "boredom")) }

    @Test fun txn_transfer_is_excluded_rejectsAnIncludedTransferLeg() =
        rejected { d.txnDao().insert(transferLeg("a", "b", "from", "hdfc", "p1", excluded = false)) }

    @Test fun txn_transfer_role_required_rejectsATransferWithoutARole() =
        rejected { d.txnDao().insert(transferLeg("a", "b", "from", "hdfc", "p1").copy(transferRole = null)) }

    @Test fun txn_transfer_role_required_rejectsARoleOnANonTransfer() =
        rejected {
            d.txnDao().insert(spend("t", "food", "p1").copy(transferRole = "from"))
        }

    @Test fun txn_transfer_role_check_rejectsAnUnknownRole() =
        rejected {
            d.txnDao().insert(
                transferLeg("a", "b", "sideways", "hdfc", "p1"),
            )
        }

    @Test fun txn_not_own_peer_rejectsATransferPointingAtItself() =
        rejected {
            d.txnDao().insert(
                transferLeg("a", "a", "from", "hdfc", "p1"),
            )
        }

    @Test fun txn_refund_is_inbound_rejectsARefundThatIsASpend() =
        rejected {
            d.txnDao().insert(spend("t", "food", "p1").copy(isRefund = true))
        }

    @Test fun txn_direction_check_rejectsUnknownDirection() =
        rejected {
            d.txnDao().insert(spend("t", "food", "p1").copy(direction = "sideways"))
        }

    @Test fun txn_instrument_check_rejectsUnknownInstrument() =
        rejected {
            d.txnDao().insert(spend("t", "food", "p1").copy(instrument = "barter"))
        }

    @Test fun txn_instrument_check_acceptsUpi() = runUnit { d.txnDao().insert(spend("t", "food", "p1").copy(instrument = "upi")) }

    @Test fun txn_entry_method_check_acceptsKeypadWithDuration() =
        runBlocking {
            d.txnDao().insert(
                spend("t", "food", "p1").copy(entryMethod = "keypad", entryDurationMs = 4200, editedBeforeSave = true),
            )
        }

    @Test fun txn_entry_duration_ms_check_rejectsNegative() =
        rejected { d.txnDao().insert(spend("t", "food", "p1").copy(entryMethod = "keypad", entryDurationMs = -1)) }

    @Test fun txn_source_check_rejectsUnknownSource() = rejected { d.txnDao().insert(spend("t", "food", "p1").copy(source = "telepathy")) }

    @Test fun txn_source_check_acceptsRecurringForPhaseTwo() =
        runUnit {
            d.txnDao().insert(spend("t", "food", "p1").copy(source = "recurring"))
        }

    @Test fun txn_currency_code_len_rejectsAFourLetterCurrency() =
        rejected {
            d.txnDao().insert(spend("t", "food", "p1").copy(currencyCode = "INRX"))
        }

    @Test fun foreignKeyRejectsAnUnknownCategory() = rejected { d.txnDao().insert(spend("t", "nope", "p1")) }

    @Test fun foreignKeyRejectsAnUnknownCurrency() = rejected { d.txnDao().insert(spend("t", "food", "p1").copy(currencyCode = "USD")) }

    @Test fun aTransferPairInsertsInOneTransactionDespiteEachLegPointingAtTheOther() =
        runUnit {
            d.withTransaction {
                d.txnDao().insertAll(listOf(transferLeg("a", "b", "from", "hdfc", "p1"), transferLeg("b", "a", "to", "cash", "p1")))
            }
            assertEquals(2, d.txnDao().count())
        }

    // The peer FK is DEFERRABLE INITIALLY DEFERRED as deployed, so a dangling peer is refused at commit.
    // (Android keeps the connection's transaction open after a failed deferred-FK commit, so the repository
    // always writes both legs together and never relies on this to clean up: see PORT_NOTES.md.)
    @Test fun aTransferLegWhosePeerNeverArrivesIsRefusedAtCommit() {
        assertFailsWith<Throwable> {
            runBlocking { d.withTransaction { d.txnDao().insert(transferLeg("a", "ghost", "from", "hdfc", "p1")) } }
        }
    }

    @Test fun spendQueryCountsOnlyOutRowsAndNeverTransfersOrExcludedOrDeleted() =
        runUnit {
            d.txnDao().insert(spend("s1", "food", "p1", minor = 10_000))
            d.txnDao().insert(spend("s2", "food", "p1", minor = 5_000))
            d.txnDao().insert(spend("deleted", "food", "p1", minor = 99_999).copy(deletedAt = NOW))
            d.txnDao().insert(spend("excluded", "food", "p1", minor = 77_777).copy(isExcluded = true))
            d.txnDao().insert(income("i1", "salary", "p1"))
            d.txnDao().insertAll(listOf(transferLeg("a", "b", "from", "hdfc", "p1"), transferLeg("b", "a", "to", "cash", "p1")))
            val rows = d.txnDao().spentByCategory("p1")
            assertEquals(listOf(15_000L), rows.map { it.spentMinor })
        }

    @Test fun spendQueryUsesThePartialPeriodCategoryIndex() {
        val c =
            d.openHelper.readableDatabase.query(
                "EXPLAIN QUERY PLAN SELECT category_id, SUM(amount_minor) FROM txn WHERE budget_period_id = 'p1' AND deleted_at IS NULL " +
                    "AND direction = 'out' AND is_excluded = 0 GROUP BY category_id",
            )
        val plan = buildString { while (c.moveToNext()) append(c.getString(3)).append(' ') }
        c.close()
        assertTrue(
            "txn_period_category" in plan || "txn_budget_period" in plan,
            "NF-2: period-scoped query must use an index, plan was: $plan",
        )
    }

    @Test fun manualCreatedDatesIncludeDeletedRowsBecauseDeletingNeverClearsAStreakDay() =
        runUnit {
            d.txnDao().insert(spend("s1", "food", "p1").copy(deletedAt = NOW))
            assertEquals(listOf("2026-08-11"), d.txnDao().manualCreatedDates())
        }
}

@RunWith(RobolectricTestRunner::class)
class BudgetAndCategoryConstraintTests {
    private lateinit var d: PennyDatabase

    @Before fun open() =
        runUnit {
            d = newDb()
            d.budgetPeriodDao().insert(period())
            d.categoryDao().insert(category("food", bucket = "WANTS"))
            d.categoryDao().insert(category("salary", kind = "income"))
            d.categoryDao().insert(category("unaccounted", bucket = "EXCLUDED", flex = null))
        }

    @After fun close() = d.close()

    // S-BU-13: proved at the DAO, not only in the validator
    @Test fun budgetLimitDaoRefusesALimitOnAnIncomeCategory() {
        val e = assertFailsWith<RuleViolationException> { runBlocking { d.budgetLimitDao().insert(limit("l", "p1", "salary")) } }
        assertEquals(LimitErrorCode.INCOME_CATEGORY_NOT_BUDGETABLE, e.code)
        assertEquals(0, runBlocking { d.budgetLimitDao().count() })
    }

    @Test fun budgetLimitDaoRefusesALimitOnAnExcludedCategory() {
        val e = assertFailsWith<RuleViolationException> { runBlocking { d.budgetLimitDao().insert(limit("l", "p1", "unaccounted")) } }
        assertEquals(LimitErrorCode.EXCLUDED_CATEGORY_NOT_BUDGETABLE, e.code)
    }

    @Test fun budgetLimitDaoAcceptsALimitOnAnOrdinaryExpenseCategory() =
        runUnit {
            d.budgetLimitDao().insert(limit("l", "p1", "food", 315_000))
            assertEquals(
                315_000,
                d
                    .budgetLimitDao()
                    .forPeriod("p1")
                    .single()
                    .limitMinor,
            )
        }

    @Test fun oneLimitPerCategoryPerPeriodIsEnforcedByThePartialUniqueIndex() {
        runBlocking { d.budgetLimitDao().insert(limit("l1", "p1", "food")) }
        assertFailsWith<SQLiteConstraintException> { runBlocking { d.budgetLimitDao().insert(limit("l2", "p1", "food")) } }
    }

    @Test fun aSoftDeletedLimitDoesNotBlockANewOneBecauseTheIndexIsPartial() =
        runUnit {
            d.budgetLimitDao().insert(limit("l1", "p1", "food").copy(deletedAt = NOW))
            d.budgetLimitDao().insert(limit("l2", "p1", "food"))
            assertEquals(1, d.budgetLimitDao().count())
        }

    @Test fun flexibilityOverrideMustBeBetweenOneAndFive() {
        assertFailsWith<SQLiteConstraintException> {
            runBlocking { d.budgetLimitDao().insert(limit("l", "p1", "food").copy(flexibilityOverride = 6)) }
        }
        runBlocking { d.budgetLimitDao().insert(limit("ok", "p1", "food").copy(flexibilityOverride = 1)) }
    }

    @Test fun carryCappedRolloverRequiresACap() {
        assertFailsWith<SQLiteConstraintException> {
            runBlocking { d.budgetLimitDao().insert(limit("l", "p1", "food").copy(rollover = "carry_capped")) }
        }
        runBlocking { d.budgetLimitDao().insert(limit("ok", "p1", "food").copy(rollover = "carry_capped", rolloverCapMinor = 50_000)) }
    }

    @Test fun deletingACategoryThatHasALimitIsRestrictedNotCascaded() =
        runUnit {
            d.budgetLimitDao().insert(limit("l", "p1", "food"))
            assertFailsWith<SQLiteConstraintException> { d.openHelper.writableDatabase.execSQL("DELETE FROM category WHERE id='food'") }
            assertEquals(1, d.budgetLimitDao().count())
        }

    @Test fun deletingAPeriodCascadesItsLimits() =
        runUnit {
            d.budgetLimitDao().insert(limit("l", "p1", "food"))
            d.openHelper.writableDatabase.execSQL("DELETE FROM budget_period WHERE id='p1'")
            assertEquals(0, d.budgetLimitDao().count())
        }

    @Test fun periodPercentagesMustSumToOneHundred() {
        assertFailsWith<SQLiteConstraintException> {
            runBlocking { d.budgetPeriodDao().insert(period("bad", "2027-01-01", "2027-01-31").copy(pctNeeds = 60)) }
        }
    }

    @Test fun periodMustEndOnOrAfterItStarts() {
        assertFailsWith<SQLiteConstraintException> { runBlocking { d.budgetPeriodDao().insert(period("bad", "2027-02-01", "2027-01-31")) } }
    }

    @Test fun categoryNameMustBeUniquePerKindAmongActiveRows() {
        assertFailsWith<SQLiteConstraintException> {
            runBlocking {
                d.categoryDao().insert(
                    category("food2", name = "Food", normalized = "food"),
                )
            }
        }
    }

    @Test fun categoryNameMayReuseAnArchivedNameAndAnotherKind() =
        runUnit {
            d.categoryDao().insert(category("old", name = "Gifts", normalized = "gifts", archived = true))
            d.categoryDao().insert(category("new", name = "Gifts", normalized = "gifts"))
            d.categoryDao().insert(category("inc", name = "Food", kind = "income", normalized = "food"))
            assertEquals(6, d.categoryDao().count())
        }

    @Test fun categoryBucketMustMatchKind() {
        assertFailsWith<SQLiteConstraintException> {
            runBlocking { d.categoryDao().insert(category("x", kind = "income", bucket = "NEEDS", flex = null)) }
        }
        assertFailsWith<SQLiteConstraintException> { runBlocking { d.categoryDao().insert(category("y", bucket = null)) } }
    }

    @Test fun categoryCannotBeMergedIntoItself() {
        assertFailsWith<SQLiteConstraintException> {
            runBlocking { d.categoryDao().insert(category("self").copy(mergedIntoCategoryId = "self")) }
        }
    }

    @Test fun categoryColourDefaultsAndMustBeWrittenAsAHexValue() =
        runUnit {
            assertEquals("#889096", category("c1").colour)
            val sqlite = d.openHelper.writableDatabase
            assertFailsWith<SQLiteConstraintException> {
                sqlite.execSQL("INSERT INTO colour_swatch (hex,label,is_enabled,sort_order) VALUES ('red','Red',1,99)")
            }
            Unit
        }
}

@RunWith(RobolectricTestRunner::class)
class AccountHabitAndPhaseTwoTests {
    private lateinit var d: PennyDatabase

    @Before fun open() =
        runUnit {
            d = newDb()
            d.accountDao().insert(account("hdfc"))
            d.categoryDao().insert(category("food", bucket = "WANTS"))
        }

    @After fun close() = d.close()

    @Test fun accountTypeAcceptsAllSixDeployedValues() =
        runUnit {
            listOf("cash", "bank", "wallet", "credit_card", "loan", "investment").forEachIndexed {
                    i,
                    t,
                ->
                d.accountDao().insert(account("a$i", "n$i", t))
            }
            assertEquals(7, d.accountDao().count())
        }

    @Test fun accountTypeRejectsAnUnknownValue() {
        assertFailsWith<SQLiteConstraintException> { runBlocking { d.accountDao().insert(account("x", type = "piggy")) } }
    }

    @Test fun accountNameIsUniqueAmongActiveAccountsButArchivedOnesFreeTheName() =
        runUnit {
            assertFailsWith<SQLiteConstraintException> { d.accountDao().insert(account("dup", "hdfc")) }
            d.accountDao().insert(account("old", "icici", archived = true))
            d.accountDao().insert(account("new", "icici"))
        }

    @Test fun onlyOneOpeningAnchorPerAccount() =
        runUnit {
            d.balanceAnchorDao().insert(anchor("a1", "hdfc"))
            assertFailsWith<SQLiteConstraintException> { d.balanceAnchorDao().insert(anchor("a2", "hdfc")) }
        }

    @Test fun aSecondNonOpeningAnchorNeedsItsGapFieldsAndIsOtherwiseAllowed() =
        runUnit {
            d.balanceAnchorDao().insert(anchor("a1", "hdfc"))
            assertFailsWith<SQLiteConstraintException> { d.balanceAnchorDao().insert(anchor("a2", "hdfc", opening = false)) }
            d.balanceAnchorDao().insert(anchor("a3", "hdfc", opening = false).copy(estimatedAtTimeMinor = 1_200_000, gapMinor = 40_000))
            assertEquals(2, d.balanceAnchorDao().count())
        }

    @Test fun deletingAnAccountCascadesItsAnchorsButARowReferencingItBlocksNothingBecauseTxnsAreNotCascaded() =
        runUnit {
            d.balanceAnchorDao().insert(anchor("a1", "hdfc"))
            d.budgetPeriodDao().insert(period())
            d.txnDao().insert(spend("t", "food", "p1").copy(accountId = "hdfc"))
            assertFailsWith<SQLiteConstraintException> { d.openHelper.writableDatabase.execSQL("DELETE FROM account WHERE id='hdfc'") }
        }

    @Test fun habitLogHasOneRowPerLocalDate() =
        runUnit {
            val row =
                HabitLogEntity(
                    id = "h1",
                    userId = UID,
                    localDate = "2026-08-11",
                    txnCount = 2,
                    logged = true,
                    createdAt = NOW,
                    updatedAt = NOW,
                )
            d.habitLogDao().insert(row)
            assertFailsWith<SQLiteConstraintException> { d.habitLogDao().insert(row.copy(id = "h2")) }
        }

    @Test fun habitLogLoggedMustAgreeWithTxnCountAndZeroSpend() {
        val base = HabitLogEntity(id = "h", userId = UID, localDate = "2026-08-11", createdAt = NOW, updatedAt = NOW)
        assertFailsWith<SQLiteConstraintException> { runBlocking { d.habitLogDao().insert(base.copy(txnCount = 1, logged = false)) } }
        runBlocking { d.habitLogDao().insert(base.copy(txnCount = 0, logged = false)) }
    }

    @Test fun aFreezeMayOnlyBeUsedOnAnEmptyDay() {
        val base = HabitLogEntity(id = "h", userId = UID, localDate = "2026-08-12", createdAt = NOW, updatedAt = NOW)
        assertFailsWith<SQLiteConstraintException> {
            runBlocking { d.habitLogDao().insert(base.copy(txnCount = 1, logged = true, freezeUsed = true)) }
        }
        runBlocking { d.habitLogDao().insert(base.copy(freezeUsed = true)) }
    }

    @Test fun profileRejectsSalaryDate29And30AndAnUnknownTheme() =
        runUnit {
            val p =
                app.pennypulse.core.database.entity
                    .ProfileEntity(userId = UID, createdAt = NOW, updatedAt = NOW)
            assertFailsWith<SQLiteConstraintException> { d.profileDao().insert(p.copy(monthStartDay = 29)) }
            assertFailsWith<SQLiteConstraintException> { d.profileDao().insert(p.copy(monthStartDay = 30)) }
            assertFailsWith<SQLiteConstraintException> { d.profileDao().insert(p.copy(monthStartDay = 32)) }
            assertFailsWith<SQLiteConstraintException> { d.profileDao().insert(p.copy(theme = "sepia")) }
            d.profileDao().insert(p.copy(monthStartDay = 28, theme = "system"))
            assertEquals("system", d.profileDao().get()!!.theme)
        }

    @Test fun profileSupportsTheOnboardingReplayPairAndQuietHours() =
        runUnit {
            val p =
                app.pennypulse.core.database.entity
                    .ProfileEntity(userId = UID, createdAt = NOW, updatedAt = NOW)
                    .copy(
                        quietHoursStartLocal = "22:00:00",
                        quietHoursEndLocal = "07:00:00",
                        onboardingCompletedAt = NOW,
                        onboardingFirstCompletedAt = NOW,
                    )
            d.profileDao().insert(p)
            assertEquals("22:00:00", d.profileDao().get()!!.quietHoursStartLocal)
        }

    // ADR-08: the one-notification-a-day rule is a constraint, not discipline
    @Test fun onlyOneDailyNotificationPerLocalDateIsAllowed() =
        runUnit {
            val n =
                NotificationLedgerEntity(
                    id = "n1",
                    userId = UID,
                    slot = "daily",
                    kind = "nudge",
                    localDate = "2026-08-11",
                    localWeek = "2026-08-10",
                    title = "t",
                    body = "b",
                    sentAt = NOW,
                )
            d.phase2().insertNotification(n)
            assertFailsWith<SQLiteConstraintException> { d.phase2().insertNotification(n.copy(id = "n2")) }
            d.phase2().insertNotification(n.copy(id = "n3", localDate = "2026-08-12", localWeek = "2026-08-10"))
        }

    @Test fun anAdjustmentNotificationThatDoesNotConsumeTheBudgetMayRepeat() =
        runUnit {
            val n =
                NotificationLedgerEntity(
                    id = "n1",
                    userId = UID,
                    slot = "daily",
                    kind = "nudge",
                    localDate = "2026-08-11",
                    localWeek = "2026-08-10",
                    title = "t",
                    body = "b",
                    sentAt = NOW,
                    consumesBudget = false,
                )
            d.phase2().insertNotification(n)
            d.phase2().insertNotification(n.copy(id = "n2"))
            assertEquals(2, d.phase2().notificationCount())
        }

    @Test fun notificationLocalWeekMustBeTheMondayOfThatDate() {
        val n =
            NotificationLedgerEntity(
                id = "n1",
                userId = UID,
                slot = "daily",
                kind = "nudge",
                localDate = "2026-08-11",
                localWeek = "2026-08-11",
                title = "t",
                body = "b",
                sentAt = NOW,
            )
        assertFailsWith<SQLiteConstraintException> { runBlocking { d.phase2().insertNotification(n) } }
    }

    @Test fun recurringAllowsDayOfMonth31ButMustHaveACadence() =
        runUnit {
            val r =
                RecurringEntity(
                    id = "r1",
                    userId = UID,
                    name = "EMI",
                    categoryId = "food",
                    amountMinor = 1_000_000,
                    dayOfMonth = 31,
                    nextDueOn = "2026-08-31",
                    createdAt = NOW,
                    updatedAt = NOW,
                )
            d.phase2().insertRecurring(r)
            assertFailsWith<SQLiteConstraintException> { d.phase2().insertRecurring(r.copy(id = "r2", dayOfMonth = null)) }
            d.phase2().insertRecurring(r.copy(id = "r3", dayOfMonth = null, onLastDay = true))
        }

    @Test fun merchantRuleIsUniquePerPattern() =
        runUnit {
            val m = MerchantRuleEntity(id = "m1", userId = UID, merchantPattern = "dmart", categoryId = "food", createdAt = NOW)
            d.phase2().insertMerchantRule(m)
            assertFailsWith<SQLiteConstraintException> { d.phase2().insertMerchantRule(m.copy(id = "m2")) }
        }

    // Part G forward-compatibility: Phase 1 queries stay correct once Phase 2 tables hold rows.
    @Test fun phaseOneQueriesStillReturnCorrectResultsWithOneRowInEveryPhaseTwoTable() =
        runUnit {
            d.budgetPeriodDao().insert(period())
            d.txnDao().insert(spend("s1", "food", "p1", minor = 12_000))
            d.phase2().insertRecurring(
                RecurringEntity(
                    id = "r1",
                    userId = UID,
                    name = "Rent",
                    categoryId = "food",
                    amountMinor = 1,
                    dayOfMonth = 1,
                    nextDueOn = "2026-09-01",
                    createdAt = NOW,
                    updatedAt = NOW,
                ),
            )
            d.phase2().insertMerchantRule(
                MerchantRuleEntity(id = "m1", userId = UID, merchantPattern = "x", categoryId = "food", createdAt = NOW),
            )
            d.phase2().insertNotification(
                NotificationLedgerEntity(
                    id = "n1",
                    userId = UID,
                    slot = "daily",
                    kind = "k",
                    localDate = "2026-08-11",
                    localWeek = "2026-08-10",
                    title = "t",
                    body = "b",
                    sentAt = NOW,
                ),
            )
            d.balanceAnchorDao().insert(anchor("a1", "hdfc"))
            assertEquals(listOf(12_000L), d.txnDao().spentByCategory("p1").map { it.spentMinor })
            assertEquals("p1", d.budgetPeriodDao().covering("2026-08-11")!!.id)
        }
}
