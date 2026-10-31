package app.pennypulse.core.data

import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.entity.ProfileEntity
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.onboarding.PlannedLimit
import app.pennypulse.domain.onboarding.ReplayDecision
import app.pennypulse.domain.onboarding.ReplayGuard
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OnboardingRepositoryTest {
    private lateinit var db: app.pennypulse.core.database.PennyDatabase
    private val clock = clockOn("2026-08-11")
    private lateinit var repo: RoomOnboardingRepository

    @Before fun open() {
        db = newDb()
        repo = RoomOnboardingRepository(db, clock)
    }

    @After fun close() = db.close()

    @Test fun templatesComeFromTheDeployedSeedAndHoldThirtyRows() = runUnit {
        assertEquals(30, repo.templates().size)
    }

    // S-ON-5
    @Test fun nothingIsWrittenBeforeCreateMyBudget() = runUnit {
        repo.templates()
        val c = repo.counts()
        assertEquals(0, c.transactions + c.categories + c.periods + c.limits)
        assertEquals(false, repo.profileExists())
    }

    // The launch-time streak rollover ran before onboarding and left a streak row; "Create my budget" then failed on its primary key.
    @Test fun createSucceedsAfterTheStreakRolloverRanOnAFreshInstall() = runUnit {
        db.streakDao().insert(app.pennypulse.core.database.entity.StreakEntity(userId = LocalUser.ID, updatedAt = "2026-08-10T00:00:00Z"))
        onboard(db)
        assertEquals(1, db.streakDao().count())
        assertTrue(repo.profileExists())
    }

    @Test fun theStreakRolloverWritesNothingBeforeOnboarding() = runUnit {
        app.pennypulse.core.data.budget.StreakService(db, clock, SeqIds("s")).rollover()
        assertEquals(0, db.streakDao().count())
    }

    @Test fun createWritesProfileCategoriesPeriodLimitsAndStreakInOneGo() = runUnit {
        val plan = onboard(db)
        val c = repo.counts()
        assertEquals(plan.categories.size, c.categories)
        assertEquals(1, c.periods)
        assertEquals(10, c.limits)
        assertEquals(0, c.transactions)
        val profile = db.profileDao().get()!!
        assertEquals(28, profile.monthStartDay)
        assertEquals(2_625_000, profile.monthlyIncomeMinor)
        assertEquals("Asia/Kolkata", profile.timezone)
        assertEquals("2026-07-28", profile.monthStartDayEffectiveFrom)
        assertEquals(1, db.streakDao().count())
        assertEquals(2, db.streakDao().get()!!.freezesLeft)
    }

    @Test fun theFirstPeriodAndItsLimitsMatchTheCompSeed() = runUnit {
        onboard(db)
        val p = db.budgetPeriodDao().covering("2026-08-11")!!
        assertEquals("2026-07-28", p.startsOn)
        assertEquals("2026-08-27", p.endsOn)
        assertEquals(listOf(50, 30, 20, 0), listOf(p.pctNeeds, p.pctWants, p.pctFuture, p.pctDebt))
        val byName = db.budgetLimitDao().forPeriod(p.id).associate { l -> db.categoryDao().get(l.categoryId)!!.name to l.limitMinor }
        assertEquals(315_000, byName["Food"])
        assertEquals(590_625, byName["Rent & Housing"])
        assertEquals(26_250, byName["Other"])
    }

    @Test fun savedCategoriesCarryTheDeployedTemplateKeysIconTokensAndColours() = runUnit {
        onboard(db)
        val rent = db.categoryDao().active("expense").first { it.templateKey == "rent_housing" }
        assertEquals("tabler:home", rent.icon)
        assertEquals("#8E4EC6", rent.colour)
        assertEquals(1, rent.flexibility)
        assertEquals("NEEDS", rent.defaultBucket)
        assertTrue(db.categoryDao().active("expense").none { it.templateKey?.startsWith("unaccounted") == true && !it.isSystem })
    }

    @Test fun incomeStartersAndTheSilentSystemPairExistButTheSystemPairIsNotListed() = runUnit {
        onboard(db)
        val all = db.categoryDao().allLive().mapNotNull { it.templateKey }.toSet()
        assertTrue(setOf("salary", "freelance", "refund", "other_income", "unaccounted_in", "unaccounted_out").all { it in all })
        val listed = CategoryRepositoryHelper.visibleKeys(db, "expense") + CategoryRepositoryHelper.visibleKeys(db, "income")
        assertTrue(listed.none { it.startsWith("unaccounted") })
    }

    @Test fun aFailureAnywhereRollsBackEveryRow() {
        val plan = OnboardingPlanner(clock, SeqIds("f")).plan(
            OnboardingDraft(Money(2_625_000), 28, OnboardingRules.COMP_SEED_SELECTION),
            runBlocking {
                repo.templates()
            },
        )
        val income = plan.categories.first { it.template.kind == CategoryKind.INCOME }
        val poisoned = plan.copy(limits = plan.limits + PlannedLimit("bad", income.id, Money(1)))
        assertFailsWith<Throwable> { runBlocking { repo.create(poisoned) } }
        val c = runBlocking { repo.counts() }
        assertEquals(0, c.categories + c.periods + c.limits)
        assertEquals(false, runBlocking { repo.profileExists() })
        assertEquals(0, runBlocking { db.streakDao().count() })
    }

    @Test fun aSecondBudgetIsRefusedInsideTheTransaction() {
        onboard(db)
        val again = OnboardingPlanner(clock, SeqIds("again")).plan(
            OnboardingDraft(Money(1), 5, OnboardingRules.COMP_SEED_SELECTION),
            runBlocking {
                repo.templates()
            },
        )
        assertFailsWith<IllegalStateException> { runBlocking { repo.create(again) } }
        assertEquals(1, runBlocking { repo.counts().periods })
    }

    // S-ON-9 / ADR-12
    @Test fun aFirstRunStampsBothCompletionColumns() = runUnit {
        onboard(db)
        val p = db.profileDao().get()!!
        assertNotNull(p.onboardingCompletedAt)
        assertEquals(p.onboardingCompletedAt, p.onboardingFirstCompletedAt)
    }

    @Test fun aReplayOnASurvivingProfileMovesOnlyOnboardingCompletedAt() = runUnit {
        val first = clockOn("2026-08-11")
        val later = clockOn("2026-09-02")
        onboard(db, clock = first)
        val firstStamp = db.profileDao().get()!!.onboardingFirstCompletedAt
        // data wiped but the profile row survives
        db.maintenanceDao().let { m ->
            m.clearHabitLog()
            m.clearStreak()
            m.clearLimits()
            m.clearPeriods()
            m.clearCategories()
        }
        assertEquals(ReplayDecision.ReplayWithoutData, ReplayGuard.decide(repo.profileExists(), repo.counts()))
        onboard(db, ids = SeqIds("r"), clock = later, draft = OnboardingDraft(Money(3_000_000), 5, OnboardingRules.COMP_SEED_SELECTION))
        val p = db.profileDao().get()!!
        assertEquals(firstStamp, p.onboardingFirstCompletedAt)
        assertTrue(p.onboardingCompletedAt!! > firstStamp!!)
        assertEquals(5, p.monthStartDay)
        assertEquals(1, db.profileDao().count())
    }

    @Test fun replayWithDataIsBlockedByTheGuard() = runUnit {
        val plan = onboard(db)
        val blocked = ReplayGuard.decide(repo.profileExists(), repo.counts()) as ReplayDecision.Blocked
        assertEquals(plan.categories.size, blocked.counts.categories)
        assertEquals(10, blocked.counts.limits)
        assertEquals(1, blocked.counts.periods)
    }

    @Test fun deleteAllDataClearsUserRowsButKeepsTheSeedCatalogues() = runUnit {
        onboard(db)
        repo.deleteAllData()
        val c = repo.counts()
        assertEquals(0, c.categories + c.periods + c.limits + c.transactions)
        assertEquals(false, repo.profileExists())
        assertEquals(30, db.seedDao().categoryTemplates())
        assertEquals(63, db.seedDao().iconAssets())
        // after the wipe the guard allows a fresh first run again
        assertEquals(ReplayDecision.FirstRun, ReplayGuard.decide(repo.profileExists(), repo.counts()))
        onboard(db, ids = SeqIds("again"))
        assertEquals(10, repo.counts().limits)
    }

    @Test fun profileTableStillRejectsAnInvalidSalaryDay() {
        assertFailsWith<Throwable> {
            runBlocking {
                db.profileDao().insert(
                    ProfileEntity(
                        userId = LocalUser.ID,
                        monthStartDay = 30,
                        createdAt = "2026-08-11T00:00:00Z",
                        updatedAt = "2026-08-11T00:00:00Z",
                    ),
                )
            }
        }
        assertNull(runBlocking { db.profileDao().get() })
    }
}

internal object CategoryRepositoryHelper {
    suspend fun visibleKeys(db: app.pennypulse.core.database.PennyDatabase, kind: String): List<String> {
        val repo = RoomCategoryRepository(db, clockOn("2026-08-11"), SeqIds("h"))
        val k = if (kind == "expense") CategoryKind.EXPENSE else CategoryKind.INCOME
        return repo.observe(k).first().mapNotNull { it.category.templateKey }
    }
}
