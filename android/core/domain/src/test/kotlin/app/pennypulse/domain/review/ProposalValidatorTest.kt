package app.pennypulse.domain.review

import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.money.Money
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class ProposalValidatorTest {
    private val today = LocalDate.parse("2026-08-11")
    private val clock = Clock.fixed(today.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC)

    private class Facts : ReviewFacts {
        var categories = listOf(
            ReviewCategory("food", "Food", isIncome = false, archived = false),
            ReviewCategory("old", "Old", isIncome = false, archived = true),
            ReviewCategory("salary", "Salary", isIncome = true, archived = false),
        )
        var accounts = listOf(ReviewAccount("hdfc", archived = false), ReviewAccount("closed", archived = true))
        var duplicates = emptySet<Long>()
        var limits = mapOf("food" to LimitUse("Food", 10_000, 7_000))

        override suspend fun categories() = categories

        override suspend fun accounts() = accounts

        override suspend fun similarSince(amount: Money, categoryId: String?, since: LocalDate) = amount.minor in duplicates

        override suspend fun categoryUse(categoryId: String, on: LocalDate) = limits[categoryId]
    }

    private val facts = Facts()
    private var suspicious = SuspiciousAmount { _, _, _ -> false }
    private fun validator() = ProposalValidator(facts, { a, c, n -> suspicious.isSuspicious(a, c, n) }, clock)

    private fun entry(
        amount: Long? = 500,
        categoryId: String? = "food",
        newCategory: String? = null,
        account: String? = null,
        date: LocalDate? = null,
        mode: AddMode = AddMode.EXPENSE,
    ) = Proposal.Log("e", mode, amount?.let(::Money), categoryId, account, date, null, newCategoryName = newCategory)

    private suspend fun ProposalValidator.validateLogs(rows: List<Proposal.Log>): List<Proposal.Log> = validate(rows).map { it as Proposal.Log }

    @Test fun rowsThatAreNotLogEntriesPassThroughUntouchedAndKeepTheirPlace() = runTest {
        val limit = Proposal.SetLimit("l", categoryId = "gone", amount = Money(800_000))
        val setting = Proposal.SettingChange("s", "monthly_income", "a1")
        val rows = validator().validate(listOf(limit, entry(), setting))
        assertEquals(limit, rows[0])
        assertTrue(rows[1] is Proposal.Log)
        assertEquals(setting, rows[2])
    }

    @Test fun anAmountThatIsMissingOrOutOfRangeIsLeftEmptyAndFlaggedNeverGuessed() = runTest {
        val rows = validator().validateLogs(listOf(entry(amount = null), entry(amount = 0), entry(amount = Money.MAX_ENTRY.minor + 1)))
        rows.forEach {
            assertNull(it.amount)
            assertEquals(FieldFlag.EMPTY, it.flags[EntryField.AMOUNT])
        }
    }

    @Test fun anUnknownCategoryNameBecomesANewCategoryRowAndAKnownOneIsMatched() = runTest {
        val (fresh, known) = validator().validateLogs(
            listOf(entry(categoryId = null, newCategory = "Pet care"), entry(categoryId = null, newCategory = "food")),
        )
        assertEquals(FieldFlag.NEW_CATEGORY, fresh.flags[EntryField.CATEGORY])
        assertEquals("Pet care", fresh.newCategoryName)
        assertEquals("food", known.categoryId)
        assertNull(known.newCategoryName)
        assertTrue(fresh.isComplete)
    }

    @Test fun anArchivedOrWrongKindCategoryIsEmptiedAndFlagged() = runTest {
        val rows = validator().validateLogs(listOf(entry(categoryId = "old"), entry(categoryId = "salary")))
        rows.forEach {
            assertNull(it.categoryId)
            assertEquals(FieldFlag.EMPTY, it.flags[EntryField.CATEGORY])
        }
    }

    @Test fun anArchivedAccountIsEmptiedButAGuessedOneKeepsItsFlag() = runTest {
        val guessed = entry(account = "hdfc").copy(flags = mapOf(EntryField.ACCOUNT to FieldFlag.GUESSED))
        val (closed, kept) = validator().validateLogs(listOf(entry(account = "closed"), guessed))
        assertNull(closed.accountId)
        assertEquals(FieldFlag.EMPTY, closed.flags[EntryField.ACCOUNT])
        assertEquals("hdfc", kept.accountId)
        assertEquals(FieldFlag.GUESSED, kept.flags[EntryField.ACCOUNT])
    }

    @Test fun aFutureDateFallsBackToTodayAndIsFlagged() = runTest {
        val row = validator().validateLogs(listOf(entry(date = today.plusDays(1)))).single()
        assertNull(row.date)
        assertEquals(FieldFlag.EMPTY, row.flags[EntryField.DATE])
    }

    @Test fun theMistakeCheckFlagsASuspiciousAmountUnlessTheUserTypedIt() = runTest {
        suspicious = SuspiciousAmount { a, _, _ -> a.minor == 240_000L }
        assertEquals(FieldFlag.SUSPICIOUS, validator().validateLogs(listOf(entry(amount = 240_000))).single().flags[EntryField.AMOUNT])
        val typed = entry(amount = 240_000).copy(edited = setOf(EntryField.AMOUNT))
        assertNull(validator().validateLogs(listOf(typed)).single().flags[EntryField.AMOUNT])
    }

    @Test fun aSimilarRecentEntryMarksAPossibleDuplicate() = runTest {
        facts.duplicates = setOf(500)
        assertTrue(validator().validateLogs(listOf(entry())).single().possibleDuplicate)
    }

    @Test fun theBudgetPreviewCountsEarlierRowsOfTheSameBatch() = runTest {
        val (first, second) = validator().validateLogs(listOf(entry(amount = 500), entry(amount = 1_000)))
        assertNull(first.preview, "75 % is under the warning line")
        assertEquals(BudgetPreview("Food", 85), second.preview)
    }
}
