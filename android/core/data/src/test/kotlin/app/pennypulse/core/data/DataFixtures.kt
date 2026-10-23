package app.pennypulse.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlan
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.repo.IdGenerator
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking

val IST: ZoneId = ZoneId.of("Asia/Kolkata")

fun clockOn(date: String): Clock = Clock.fixed(LocalDate.parse(date).atTime(LocalTime.NOON).atZone(IST).toInstant(), IST)

class SeqIds(private val prefix: String = "id") : IdGenerator {
    private var n = 0
    override fun newId() = "$prefix-${++n}"
}

fun newDb(): PennyDatabase = PennyDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())

/** Onboards with the comp's seed answers (income 26,250, salary day 28, ten categories) on 2026-08-11. */
fun onboard(
    db: PennyDatabase,
    ids: IdGenerator = SeqIds("o"),
    clock: Clock = clockOn("2026-08-11"),
    draft: OnboardingDraft = OnboardingDraft(Money(2_625_000), 28, OnboardingRules.COMP_SEED_SELECTION),
): OnboardingPlan =
    runBlocking {
        val repo = RoomOnboardingRepository(db, clock)
        val plan = OnboardingPlanner(clock, ids).plan(draft, repo.templates())
        repo.create(plan)
        plan
    }

/** Test bodies must return Unit for JUnit; `runBlocking { … }` returns its last expression. */
fun runUnit(block: suspend () -> Unit) {
    runBlocking { block() }
}
