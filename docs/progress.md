# Penny Pulse — Build Progress

**Purpose.** This file is the handover between Claude Code sessions. Every session reads it first and updates it last. It is the only place that records what is actually built, as opposed to what is planned (`specs.md`) or how it should be structured (`architecture.md`).

**Rules for whoever updates this file**
1. Update it at the **end of every session**, before the final commit. A session that does not update it is not finished.
2. Record only what is **verified** — tests passing, screen rendered on a device. Never mark something done because the code was written.
3. When you discover something the specs got wrong, write it in §6 and in the relevant spec file. Do not fix it silently.
4. Keep entries short. One line per fact.
5. Never delete history from §7; append.

---

## 1. Status at a glance

| Prompt | Scope | Status | Verified on device | Session date |
|---|---|---|---|---|
| P1 | Foundation: modules, theme, Room, domain rules, CI | ✅ done and verified (emulator, not yet a physical phone) | Pixel-class AVD, API 37: empty shell launches, bottom bar renders | 2026-10-12 |
| P2 | Onboarding, app lock, Categories, icon picker | ✅ done and verified (emulator; a debug build also went onto the connected phone, onboarding step 2 only) | AVD API 37: onboarding → budget → categories → archive; lock on cold start / wrong PIN / unlock / re-lock on return | 2026-10-12 |
| P3 | Settings, Accounts, Drive backup | 🟡 implemented; reviewed in session 4 (fixes below); live OAuth setup pending | API 37 emulator: create account ₹1,234.56, correct to ₹1,200.50 | 2026-10-12 |
| P4 | Budgets, + page | ✅ implemented and verified (emulator): budget page renders the seed scenario; ₹260 Groceries saved from the + page with toast “₹3,040 left this month · streak 1”; inline “Add an account” returns with the account selected. Not yet on a physical phone | AVD API 37 | 2026-10-12 |
| P5 | Records, Home, hardening | ✅ implemented and verified on the emulator (release build too). Phase 1 is feature-complete; what still stands between it and “shipped” is §8: the week on a real phone, the live Drive upload + second-phone restore, and the release keystore | AVD API 37: Home (no-transactions state with the plan intact, cap note), Records (79-row period, period navigation), cold start 1.2–1.4 s release / 2,000 transactions | 2026-10-16 |

Legend: ⬜ not started · 🟡 in progress · 🟠 blocked · ✅ done and verified

---

## 2. Requirement coverage

Tick an ID only when a test or a screenshot proves it. Source: `specs.md`.

| Group | IDs | Done | Notes |
|---|---|---|---|
| Cross-cutting | S-G-1 … S-G-11 | 5 / 11 (more are now proven by the P4/P5 tests: S-G-4, S-G-6, S-G-7, S-G-9, S-G-10) | Done: S-G-1 (`MoneyFormatterTest`), S-G-3 (`Bucket`), S-G-8 (`onlyOneDailyNotificationPerLocalDateIsAllowed`), S-G-11 (`tools/check_tokens.sh` in CI), S-G-5 schema half (`accountHasNoBalanceColumnBecauseBalanceIsDerived`; `derivedBalance` itself lands in P3). Rule layer only, UI pending: S-G-4, S-G-6, S-G-7, S-G-9, S-G-10 |
| Onboarding & lock | S-ON-1 … S-ON-10 | 8 / 10 | Done: S-ON-1 (`OnboardingUiTest.welcomeOffersStartFreshAndRestoreAndNothingElse`), -2/-3 (`OnboardingViewModelTest`), -4 (`OnboardingUiTest.stepThreeShowsTheComputedRows…` + golden `onboarding-3`), -5 (`OnboardingRepositoryTest.aFailureAnywhereRollsBackEveryRow`, `nothingIsWrittenBeforeCreateMyBudget`), -7 (`OnboardingPlannerTest`), -8 (`AppLockTest`, `AppLockRepositoryTest`, emulator run), -10 (goldens `welcome`, `lock*`, `set-pin`, `lock-settings*`). Partial: S-ON-6 (the `Created` event carries the first category; the + page is P4), S-ON-9 (`ReplayGuard`, `ReplayGuardSheet`, `ReplayOnboardingGate`, `OnboardingRepositoryTest.aReplayOnASurvivingProfile…` done; the Settings entry is P3) |
| Categories | S-CA-1 … S-CA-13 | 12 / 13 | Done: -1/-2/-3 (`CategoriesUiTest`, `CategoryOrderingTest`), -5/-6/-7 (`CategoriesViewModelTest`, `CategoryRepositoryTest`), -8, -9 (`CategoryRepositoryTest.mergeSums…`), -10, -11, -12/12b/12c (`IconCatalogRepositoryTest`, colour stored from `colour_swatch`), -13 (`CategoriesUiTest.whenEveryCategoryIsArchived…`). Partial: S-CA-4 (create works from this page; the + page picker and Budgets entry points are P4) |
| Settings | S-SE-1 … S-SE-10 | 9 / 10 locally | Profile/reminder/quiet-hours/theme, salary transaction, shortcuts/replay/lock, JSON/CSV, typed deletion, dropped flags/sign-out proved by repository/UI tests and goldens. S-SE-7 implemented; live Google authorization/upload pending |
| Accounts | S-AC-1 … S-AC-9 | 8 / 9 | AccountRules/AccountBalanceCalculator/AccountRepository tests and AccountsUi/ViewModel tests; immutable opening/correction anchors, derived signed balances, deletion guard, archive/restore. S-AC-7 callback ready; actual + picker belongs to P4 |
| Budgets | S-BU-1 … S-BU-15 | 13 / 15 | Done: -1 (`BudgetRepositoryTest.forwardNavigationCreatesAtMostOneBeyondTheCurrentOne`, `BudgetUiTest.nextIsDisabledOnThePeriodBeyondTheCurrentOne`), -2 (`BudgetUiTest.headerShowsTheSeedFiguresAndTheCarryNote`, `overAllocationIsLabelled…`), -3 (`BudgetRepositoryTest.theIncomeSplitMustTotal…`, `BudgetUiTest.incomeSheet…`), -4 (`BudgetBoardTests`, `BudgetUiTest.bucketsExpand…`; designed, the comp never draws it, §6 #28), -5/-6/-7 (`BudgetBoardTests`, `BudgetUiTest.rowsShowStatus…`, golden `budget`), -8 (`BudgetUiTest.limitSheet…`, goldens `sheet-limit*`), -9 (`BudgetRepositoryTest.theFlexibilityControlWritesTheOverride…`, `editingTheCurrentLimitLeavesEveryClosedPeriodByteIdentical`, `editingACategoryFlexibilityAndBucketDoesNotRescoreClosedPeriods`), -10 (`aCappedRolloverIsNeverFlattened…`), -11 (`carryLeftovers…`, `anOverspentCarryLimit…`, `aProvisionalCarry…`), -12 (`BudgetUiTest.theBudgetPageOffers…`), -13 (`BudgetLimitDao` + `aLimitCannotBeSetOnAnIncomeCategory`). Partial: -14 (entry point, Categories `startNew` and the id hand-back are wired and compile; the full round trip was not run on the emulator), -15 (the columns exist and `free = effective` holds; no separate `committed`/`free` fields in the board model) |
| + page | S-AD-1 … S-AD-15 | 15 / 15 | -1/-3/-13 (`AddUiTest`, goldens `add*`), -2 (`KeypadTest`, `KeypadDoubleZeroTests`, `AddUiTest.theKeypadSendsEveryKey`), -4 (`EntryGridTests`, `AddUiTest.tappingATile…`, `categoryPickerLists…`), -5 (`AddUiTest.accountSheet…`, emulator inline “Add an account”), -6/-7/-8/-9c (`AddUiTest.detailsReveal…`, `AddViewModelTest.whyChipsAppear…`, `TransactionRepositoryTest.theLocalOnlyEntryTelemetry…`), -9 (`TransactionRepositoryTest.aTransferWritesTwoLinkedExcludedRows…`), -9b (`TxnConstraintTests`), -9d (same telemetry test), -10 (`TransactionRepositoryTest`; the failed-save test proves the rollback), -11 (`savingTheSameUuidTwice…`, `twoConcurrentSaves…`), -12 (`aDatePastEveryPeriodMaterialises…`, `movingADateAcrossAPeriodBoundary…`), -14 (`AddUiTest.toastText…`, emulator), -15 (`AddViewModelTest.theFormSurvivesProcessDeath`) |
| Records | S-RE-1 … S-RE-11 | 11 / 11 | -1 (`RecordsUiTest.summaryAndSubLine…`, `RecordsViewModelTest.previousAndNext…`), -2/-3 (`RecordsBoardTests.summaryIsExpenseIncomeAndNet…`, `groupsByDayNewestFirst…`), -4 (`aTransferShowsOnceAsItsOutgoingLeg…`, `subLineJoins…`), -5 (`aDeletedCategoryRendersAsDeletedCategory…`), -6 (`RecordsUiTest.anEmptyPeriodOffersToLogAnExpense`), -7 (`RecordsUiTest.theSheetListsAccountMerchant…`, `aTransferSheetHasNoDuplicate…`, goldens `sheet-txn*`), -8 (`RecordsAndStreakTest.editChangesTheFields…`, `aDateEditAcrossAPeriodBoundary…`, `RecordsViewModelTest.editSaves…`), -9 (`duplicateCopiesTheRowDatedToday…`, `aTransferCanNotBeDuplicated`), -10 (`deletingEitherLegOfATransfer…`, `deleteIsSoftRecomputesBalances…`), -11 (same delete test: the derived balance recomputes, no repair step) |
| Home | S-HO-1 … S-HO-14 | 14 / 14 | -1 (`HomeBoardTests`, goldens `home-*`), -2/-3/-4 (`HomeBoardTests.theCompsSeedScenarioGivesTheReferenceNumbers`: ₹209, baseline ₹487, ₹4,719 behind, forecast ₹36,834; `HomeUiTest.theCapNote…`), -5 (`noBudgetExplainsAndOffersToSetOne`), -6 (`theNudgeOffers…`), -7 (`readyShowsTheForecast…`, `beforeFiveDays…`), -8 (`HomeUiTest.readyShowsTheForecastAndTheMovingTooFastRows`), -9/-10/-11 (`RecordsAndStreakTest.rolloverIsIdempotent…`, `anElevenDayAbsence…`, `freezesReset…`, `aBackwardsClock…`, `backfillingAPastDate…`), -12 (`HomeUiTest.afterExactlyOneMissedDay…`, `AddViewModelTest.theCatchUpEntry…`), -13 (`deleteIsSoft…`), -14 (`HomeUiTest.theBellSheetPreviews…`, `sheet-notif`/`sheet-menu` goldens). -9 deviates from the letter of the spec: see §6 #44 |
| Backup | S-BK-1 … S-BK-8 | 🟡 local pipeline verified | BackupCryptoTest, SnapshotArchiveTest, BackupCoordinatorTest prove real-file round-trip, corrupt snapshot refusal, schema refusal, manifest/hash checks and verify-before-rename. AuthorizationClient + REST + daily worker + Welcome restore wired; real Drive/second-phone verification awaits Cloud setup |
| Non-functional | S-NF-1 … S-NF-7 | 6 / 7 | -1 measured on the emulator only (release build, 2,000 txns: 1.2–1.4 s steady, §6 #42) — **needs one number from a real mid-range phone**; -2 (`PerformanceTest`: every period-scoped read uses an index, no scan; board 20 ms / records 12 ms / home 12 ms on 2,000 rows); -3 (`*A11yTest` audits every tappable control for a spoken label and a 48dp target, `TabHitAreaTest`, `*FontScaleTest` at 2.0×); -4 (feature and `:core:ui` strings externalised; remaining English in the domain layer and `DateLabels`, §6 #46); -5 (no crash reporter exists); -6 (`docs/data-safety.md`, `docs/privacy-policy.md` drafted; the policy still has to be hosted); -7 (`MigrationHarnessTest`, `Migration1To2Test`, schema JSON 1–2 committed) |

---

## 3. Edge-case coverage

Every case in `architecture.md` Part C needs a named, passing test. Record the test's fully qualified name.

| ID | Case | Test | Status |
|---|---|---|---|
| C-01 | Keypad expression edge cases | `ExpressionEvaluatorTest.leadingOperatorIsATypedError` + `doubledOperatorIsATypedError` + `secondDecimalPointInOneTermIsAMalformedNumber`; `KeypadTest` | ✅ |
| C-02 | Amount overflow / cap | `ExpressionEvaluatorTest.amountOneRupeeOverTheCapIsRejected` + `fifteenDigitInputIsRejectedNotOverflowed`; `KeypadTest.enteringADigitThatBreaksTheCapIsRejected` | ✅ |
| C-03 | Zero or negative result | `ExpressionEvaluatorTest.negativeResultIsATypedErrorAndNotSaveable` + `zeroIsNotSaveable` | ✅ |
| C-04 | Bucket allocation rounding | `BucketAllocatorTest.allocatedTotalEqualsEveryBucketTargetExactlyWhenSharesDoNotDivideEvenly` + `awkwardIncomeStillSumsToTheTargetWithNoLostOrInventedPaise` | ✅ |
| C-05 | Bucket with no categories | `BucketAllocatorTest.aBucketWithNoCategoriesLeavesItsWholeTargetUnallocatedAndIsNotRedistributed` | ✅ |
| C-06 | Effective limit of zero | `PaceAndLimitMathTest.effectiveLimitOfZeroHasNullSpentPctAndNoLimitStatus` | ✅ |
| C-07 | Date edit moves periods | `TransactionRepositoryTest.movingADateAcrossAPeriodBoundaryMovesTheSpendAndKeepsTheTotalsReconciled` + `movingATransferMovesBothLegs` (the use case is `TransactionRepository.changeDate`; the Records sheet that calls it is P5) | ✅ |
| C-08 | Date edit into an unmaterialised past period | `TransactionRepositoryTest.aDatePastEveryPeriodMaterialisesTheOlderPeriodWithNoLimits` + `aFailedSaveAfterMaterialisingLeavesNoPeriodBehind` | ✅ |
| C-09 | Salary-date change stretches the open period | `PeriodPlannerTest.salaryChangeStretchesTheOpenPeriodAndStartsTheNextOnTheNewDay` + `overlapIsAssertedBeforeCommit` + `salaryChangeThatWouldOverlapALaterPeriodIsRefused` | ✅ |
| C-10 | Salary date 29–30 restricted, 31 = last day of the month; recurring allows 1–31 | `PeriodPlannerTest.salaryDay29And30AreRejectedButLastDayAndRecurringUpTo31AreAllowed`, `lastDaySalaryLandsOnEachMonthsFinalDay`, `lastDayPeriodsChainThroughShortMonthsWithoutGapsOrOverlap`, `SalaryDateServiceTest.changingToLastDay_…`, `Migration1To2Test` | ✅ |
| C-11 | Midnight boundary, occurred vs created | `TransactionDatesTest.createdOnLocalIsTheClockDayEvenWhenTheUserChoseYesterday` | ✅ |
| C-12 | Time-zone change / DST | `TransactionDatesTest.sameInstantGivesDifferentLocalDatesInDifferentZonesSoTheDateMustBeFrozenAtWriteTime` + `periodLengthIsCountedInLocalDatesSoDaylightSavingDoesNotChangeIt` | ✅ |
| C-13 | Streak rollover with no server; app unopened for days | `StreakCalculatorTest.appUnopenedForElevenDaysWalksEveryMissedDayInOrderConsumingFreezesThenBreaking` | ✅ |
| C-14 | Clock moved backwards | `StreakCalculatorTest.clockMovedBackwardsIsIgnoredAndWritesNothing` + `transactionsCreatedInTheFutureNeverEarnADay` | ✅ |
| C-15 | Forward period navigation cap | `BudgetRepositoryTest.forwardNavigationCreatesAtMostOnePeriodBeyondTheCurrentOne` (20 taps, one period) + the domain test | ✅ |
| C-16 | Name normalisation for duplicates | `CategoryRulesTest.duplicateDifferingOnlyByCaseAndSpacesIsAHardBlock`, `CategoryRepositoryTest.createRefusesAnExactDuplicateIgnoringCaseAndSpaces` | ✅ |
| C-17 | Name collides with an archived category | `CategoryRepositoryTest.anArchivedNameCanBeReusedWithAWarningAndRestoringThenCollides` | ✅ |
| C-18 | Merge sums limits in the same period | `CategoryMergePlannerTest.whereBothHoldALimitInTheSamePeriodTheyAreSummedIntoTheTarget`, `CategoryRepositoryTest.mergeSumsLimitsHeldInTheSamePeriodAndMovesTransactions` | ✅ |
| C-19 | Merge leaves closed periods unchanged | `CategoryRepositoryTest.everyPeriodKeepsTheSameAllocatedTotalAndSpendAfterAMerge` | ✅ |
| C-20 | Archive with a live limit | `CategoryRepositoryTest.archiveKeepsTheCategoryItsHistoryAndItsLiveLimit` | ✅ |
| C-21 | Bucket change without rewriting the past | `CategoryRepositoryTest.changingTheBucketWithRewriteOffLeavesEveryExistingTransactionOnItsStoredBucket` | ✅ |
| C-22 | Bucket to EXCLUDED with a live limit | `CategoryRepositoryTest.changingTheBucketToExcludedWhileALiveLimitExistsIsBlocked` | ✅ |
| C-23 | Last category of a kind archived | `CategoriesUiTest.whenEveryCategoryIsArchivedTheEmptyStateOffersAddACategory`, `CategoriesViewModelTest.archivingTheLastActiveCategoryOfAKindProducesTheEmptyState` | ✅ |
| C-24 | Transfer delete removes both legs; duplicate blocked | `RecordsAndStreakTest.aTransferCanNotBeDuplicated` + `deletingEitherLegOfATransferRemovesBoth` + `RecordsUiTest.aTransferSheetHasNoDuplicateButNamesBothAccounts…` | ✅ |
| C-25 | Transfer amount edit | `RecordsAndStreakTest.editingATransferAmountMovesBothLegsAndTheDerivedBalances` | ✅ |
| C-26 | Transfer from == to | `TransactionRepositoryTest.aTransferFromAnAccountToItselfIsRefusedAndWritesNothing` + `AddViewModelTest.aTransferNeedsTwoDifferentAccounts` + `AddUiTest.twoEqualAccountsDisableTheTransfer` | ✅ |
| C-27 | Deleting an account with transactions | `app.pennypulse.core.data.accounts.AccountRepositoryTest.deletionBlocksDeletedReferencesAndOtherwiseKeepsAnchor` | ✅ |
| C-28 | Transaction with no account | `AccountRepositoryTest.cutoffUsesInstants…` + `TransactionRepositoryTest.anExpenseWithNoAccountIsValid` + `AddUiTest.accountSheetOffersNoAccount…` | ✅ |
| C-29 | Process death on the + page | `AddViewModelTest.theFormSurvivesProcessDeath` (a fresh ViewModel on the same SavedStateHandle contents) | ✅ |
| C-30 | Double-tap save is idempotent | `TransactionRepositoryTest.savingTheSameUuidTwice…` + `twoConcurrentSaves…` + `AddViewModelTest.aDoubleTapOnSaveWritesOneRow` + `aRestoredPageSavesUnderTheSameId…` | ✅ |
| C-31 | Restoring a newer-schema backup | `app.pennypulse.core.backup.BackupCoordinatorTest.newerSchemaBackup_isRefusedAndLocalDataSurvives` | ✅ |

---

## 4. Architecture decisions in force

From `architecture.md` Part A. Any session that finds a reason to break one of these must stop and ask, not work around it.

| ADR | Decision | Honoured by |
|---|---|---|
| ADR-01 | Account balance is derived, never stored | `account` has no balance column (`accountHasNoBalanceColumnBecauseBalanceIsDerived`); `balance_anchor` table + one-opening-per-account index (`onlyOneOpeningAnchorPerAccount`) |
| ADR-02 | Flexibility is period-scoped (`budget_limit.flexibility_override`) | `budget_limit.flexibility_override` with its 1–5 CHECK (`flexibilityOverrideMustBeBetweenOneAndFive`); the limit-sheet write is P4 |
| ADR-03 | `budget_limit → category` is RESTRICT; delete blocked when limits exist | `budget_limit → category` is `ON DELETE RESTRICT` (`deletingACategoryThatHasALimitIsRestrictedNotCascaded`); `CategoryValidator.canHardDelete`; hard delete counts every row, soft-deleted included, and is proved at the repository (`hardDeleteIsBlockedByALimitInAClosedPeriod`) |
| ADR-04 | Rollover stores three modes; UI exposes two | `rollover` CHECK accepts all three + `rollover_cap_required` (`carryCappedRolloverRequiresACap`) |
| ADR-05 | Five buckets; EXCLUDED exists and cannot be budgeted | `Bucket` has five values; `BudgetLimitDao.insert` refuses income and EXCLUDED (`budgetLimitDaoRefusesA…`) |
| ADR-06 | Streak: created-at, 2 automatic freezes per month | `StreakCalculator` (deterministic replay, 2 freezes/month) — `StreakCalculatorTest` |
| ADR-07 | `txn.budget_period_id` authoritative, recomputed on date change | `txn.budget_period_id` + `txn_period_category` index; recompute use case is P4/P5 |
| ADR-08 | `notification_log` has a unique-per-day index from Phase 1 | Deployed table is `notification_ledger`; `notif_cap_daily` partial unique index (`onlyOneDailyNotificationPerLocalDateIsAllowed`). See PORT_NOTES |
| ADR-09 | A transfer is `direction='transfer'` + `transfer_role`, not two opposite rows | `direction='transfer'` + `transfer_role` with all CHECKs (`TxnConstraintTests`) |
| ADR-10 | `icon_pack` + `icon_asset` ported as-is; new icons are inserts, not code | `icon_pack` + `icon_asset` ported, 63 assets seeded, keywords in `icon_asset_keyword` (`SeedCountsTest`) |
| ADR-11 | Merge sets `merged_into_category_id` and archives; never deletes | `category.merged_into_category_id` + `category_not_merged_into_self` (`categoryCannotBeMergedIntoItself`); merge use case done in P2 (`CategoryRepositoryTest.theSourceIsATombstoneNotADeletion`) |
| ADR-12 | Onboarding replay uses `onboarding_first_completed_at` | `profile.onboarding_completed_at` / `onboarding_first_completed_at` columns (`profileSupportsTheOnboardingReplayPairAndQuietHours`); first run stamps both, replay moves one (`OnboardingRepositoryTest.aReplayOnASurvivingProfileMovesOnlyOnboardingCompletedAt`) |
| ADR-13 | Phase 2: every use case is an `Action` run through `ActionExecutor`; feature modules never import `core.data`/`core.database` beyond a shrinking baseline | `:core:actions` (`PolicyEngineTest`, `ActionExecutorTest`, `SetActionCatalogTest`); `:konsist` `ArchitectureTest` with `android/konsist/konsist-baseline.txt` (14 files) |
| — | The Room schema is a **port** of the deployed Postgres schema (Part F′) | `tools/gen_room.py` generates entities, raw DDL and seeds from `docs/migrations/deployed/*.sql`; `SchemaFidelityTest` audits every column, CHECK and index; deviations listed in `docs/migrations/PORT_NOTES.md` |

---

## 5. Build environment

Fill in during P1 and keep current — this is what makes a later session reproducible.

| Item | Value |
|---|---|
| Repository path | `/Users/lapify/Documents/Penny Pulse/Pennu-pulse-reboot` (Android project in `android/`) |
| `minSdk` / `targetSdk` / `compileSdk` | 26 / 36 / 37 (minSdk is open decision D-11; 26 assumed) |
| Kotlin / AGP / Compose compiler / KSP | Kotlin 2.4.21 / AGP 9.4.1 (built-in Kotlin) / Compose compiler plugin 2.4.21, Compose BOM 2026.09.00 / KSP 2.3.12. Gradle 9.8.1. Hilt 2.60.1, Room 2.8.5, DataStore 1.2.1, WorkManager 2.12.0, Navigation 2.10.2, Roborazzi 1.76.0, Robolectric 4.17 (sdk 35 in tests), detekt 1.23.8, ktlint plugin 14.2.0. Versions were read from Maven metadata on 2026-10-12 |
| Android Studio version | "Rabbit" build installed locally; its bundled JBR (OpenJDK 25) runs Gradle. CI uses Temurin 21 |
| Test device(s) | AVD `Medium_Phone_API_37.0` (arm64). No physical phone yet — Prompt 1's "launches on my phone" still needs a manual run |
| Tooling notes | `./gradlew` (the wrapper works; JAVA_HOME = Android Studio's JBR). `tools/pixel.sh` needs Pillow: `PIXEL_PYTHON=/path/to/venv/bin/python tools/pixel.sh <reference> <module> <screenshot>`. Never run `adb` without `ANDROID_SERIAL=emulator-5554` while the phone is connected. Seeded 2,000-row database for timing: `./gradlew :core:data:testDebugUnitTest --tests '*PerformanceTest*'` then push `core/data/build/seeded/penny_pulse_2000.db` with `run-as` into a debug build. |
| CI status | `.github/workflows/android.yml` written (token guard, ktlint, detekt, test, Roborazzi verify, assembleDebug). Not yet run on GitHub: the repo has no remote. The same commands pass locally |
| Debug signing SHA-1 (for Google sign-in) | `93:19:EE:95:1D:5B:D0:FE:A0:DA:34:BC:EA:B1:72:1B:D6:99:39:15` (`:app:signingReport`, 2026-10-12) |
| Release signing SHA-1 | Not available: no release keystore configured; release build is unsigned. Create the key and register its fingerprint using [drive-setup.md](drive-setup.md). Also register Play app-signing SHA-1 when applicable |

---

## 6. Open questions and spec corrections

Anything a session discovered that the specs got wrong or left ambiguous. Each entry needs an owner and a resolution.

| # | Raised in | Question or correction | Status |
|---|---|---|---|
| 1 | Planning | D-3 daily reminder in Phase 1? | Open — awaiting Udit |
| 2 | Planning | D-4 which transaction fields are editable | Open — awaiting Udit |
| 3 | Cluster dump | ~~D-8 account icon picker scope~~ | **Closed** — one `icon_asset` catalog serves both |
| 4 | Planning | D-9 SQLCipher in v1 | Open — awaiting Udit |
| 5 | Planning | D-11 `minSdk` and target devices | Open — awaiting Udit |
| 6 | Planning | D-13 credit-card accounts in Phase 1 | Open — awaiting Udit |
| 7 | Cluster dump | ~~D-14 is "Recharge" a 13th seed template?~~ | **Closed** — keyword on `tabler:mobile`; template is `mobile_internet` |
| 8 | Cluster dump | D-15 store `category.colour` but render monochrome? | Open — recommend yes |
| 9 | Cluster dump | D-16 capture `txn.instrument` (cash/UPI/card) in Phase 1? | Open — recommend yes, cannot be backfilled |
| 10 | Cluster dump | D-17 expose `profile.quiet_hours_*` in Settings? | Open — recommend yes |
| 11 | P1 | Migration files `0001`–`0010` were not provided, only the cluster dump. The dump is the authority anyway; CLAUDE.md's precedence line mentions the migrations | Open — add them to `docs/migrations/` if they exist, otherwise ignore |
| 12 | P1 | Spec says Phase 2 table `notification_log` with `UNIQUE(local_date)`; the deployed table is `notification_ledger` with three partial unique indexes | **Closed** — port follows the dump (PORT_NOTES) |
| 13 | P1 | `analysis_block` seed keys in the dump (`spend_by_category`, `trends_over_time`, …) differ from the comp's six placeholder titles | Open — P5 chooses which to show; the seed is ported as deployed |
| 14 | P1 | Comp's onboarding step 1 is an email/Google/Facebook screen; specs S-ON-2 replaces it with income + salary date (the comp's step 2). `design/reference/onboarding-1.png` therefore shows a screen that will NOT be built | Open — pixel-review P2 against onboarding-2/3 and the welcome design |
| 15 | P1 | Comp's `longest` streak is hard-coded `max(longest, 18)`. Domain computes the real value | **Closed** — recorded as a comp bug |
| 16 | P1 | Reference screenshots are 2x of a 390x844 frame; sheets in the comp have a 40px bottom radius that belongs to the phone frame, so `PennySheet` is square at the bottom | **Closed** |
| 18 | P2 | prompt.md Prompt 2 Phase 1 asks for a ~800-icon Tabler subset as a parsed asset; ADR-10 and S-CA-12 say port `icon_pack`/`icon_asset` (63 seeded) and "do not build a parallel bundled catalog". Followed ADR-10 (higher precedence). The picker is database-driven: adding icons is an insert, and the glyph font must contain the glyph (`tools/build_assets.py` regenerates the subset) | Open — confirm; if 800 icons are wanted they go in as `icon_asset` rows plus a larger font subset |
| 19 | P2 | **Touch targets vs the comp.** S-NF-3 wants 48dp; the comp's tabs (~31dp), chips (~24dp), flexibility cells (~34dp), text inputs (~40dp) and sheet buttons are smaller. Header back/new/bell and the PIN pad keys are 48dp+ inside the comp's exact layout; the dense controls follow the comp's size so the pixel pass could match | Open — needs a design decision before P5 hardening: accept the comp sizes, or add invisible hit-slop (needs a custom layout) |
| 20 | P2 | The comp's Categories header has a notification bell. Its sheet is Home content (S-HO-14, P5), so the bell is omitted rather than shipped dead | Open — add in P5 |
| 21 | P2 | Welcome, PIN lock, set-PIN, lock settings and the replay sheet are not in the comp (S-ON-10). Designed from tokens; goldens in `feature/onboarding/src/test/screenshots/` | Open — design review |
| 22 | P2 | `unaccounted_in`/`unaccounted_out` are created silently and hidden from every list and count. Archiving a category also unpins it (an archived category leaves the entry grid, so it gives up its pin slot) | **Closed** — decided in code, tested |
| 23 | P2 | `/pixel` was run with `tools/pixel_compare.py` (vertical text bands and card/divider edges in dp, side-by-side and difference image), not the pixel-reviewer subagent. Findings fixed: CSS borders take layout space (`pennyBorder` now reserves 0.5dp), line height 1.22, header 54dp with 48dp targets, row pitch 59dp, 13/14sp buttons in sheets, 40dp icon tiles. Remaining: <=1dp on the screens compared; sheet heights differ because the picker has a search field | **Closed** |
| 24 | P3 | Salary-date changes could shorten the original open period when the new day was earlier. Planner now chooses the first occurrence after both today and the original end; missed periods materialize within the same transaction | **Closed** — assistant; S-SE-2 and D6 clarified, repository/domain regression tests |
| 25 | P3 | Literal database-file replacement would invalidate the injected live Room singleton. Restore validates a staged Room database, then atomically replaces table contents under the shared writer gate | **Closed** — assistant; D5 clarified; real-file round-trip proves live Room remains usable |
| 26 | P3 | User has no Google Cloud project or release key | Open — user setup required; [drive-setup.md](drive-setup.md), debug SHA-1 recorded; live upload/second-phone restore not yet verified |
| 27 | P3 review | **Category edits re-scored closed periods (ADR-02 leak).** `limit.flexibility_override ?: category.flexibility` and the bucket (derived from the category, `budget_limit` has no bucket column) both followed a category edit into every closed period. Fixed: before such an edit `ClosedPeriodFreezer` copies the old flexibility into `flexibility_override` and the old bucket into `budget_limit.metadata.bucket` on every closed limit; the board reads the frozen values. Proved by `BudgetRepositoryTest.editingACategoryFlexibilityAndBucketDoesNotRescoreClosedPeriods`. `applyBucketToPast` still rewrites closed `txn.bucket` when the user opts in (documented, opt-in) | **Closed** — confirm the opt-in behaviour is acceptable |
| 28 | P4 comp | The comp computes bucket rows but never draws them, and never draws the bucket-override chips (`showBucket`/`bucketChips` have no markup). S-BU-4 and S-AD-7 require both. Designed from tokens: a collapsed “Buckets” row under the summary card (expands to target / allocated / note per bucket) and a “Bucket” chip group in the Details panel | Open — design review |
| 29 | P4 comp | `commitLimit` writes `flex` onto the category (rewrites closed periods), accepts 0, negative and NaN amounts, and has no validation text; `save` falls back to the last period; the comp resets nothing on close. None reproduced | **Closed** — specs §12 #3, #5 |
| 30 | P4 | **Reference tile height.** The comp's CSS says the + page category tile is `height:58px` but the rendered reference tiles are 77dp tall. The reference wins (77dp) | Open — confirm |
| 31 | P4 | Dates: the + page refuses a future date and a date more than two years before the first period (a typo of year would otherwise materialise dozens of periods). Spec says nothing | Open — confirm |
| 32 | P4 | An account's derived balance counts transactions whose `occurred_at` is after the anchor (ADR-01). A back-dated expense logged after a balance correction therefore does not move that account: the correction already includes it. A past date is stored at local noon, today at the real time. Correct by the formula, surprising for a user who back-fills | Open — confirm the semantics |
| 33 | P4 | `carried_in_minor` is computed at period creation (S-BU-11), but the salary-date change and +1 navigation create the next period while its predecessor is still collecting spend. Provisional figures are recomputed until the predecessor closes, then settled (`budget_period.metadata.carry_settled`). Salary-change copy had also inherited a settled flag; fixed | **Closed** — `aProvisionalCarryFollowsLaterSpend…`, `thePeriodStartedByASalaryChange…` |
| 34 | P3 review | CSV export put raw cell text in the file; a value starting with `=`, `+`, `-` or `@` runs as a formula in Excel/Sheets. Now prefixed with `'` (numbers untouched). Exports are also deleted when the next one is made (plaintext financial data was left in the cache indefinitely) | **Closed** — `Prompt3ReviewFixesTest` |
| 35 | P3 review | `00` on the keypad could push a number past two decimals (`5.5` + `00`). Now rejected | **Closed** — `KeypadDoubleZeroTests` |
| 36 | P3 review | Not fixed, flagged: (a) “Delete all data” with “also delete the Drive backup” aborts when offline, leaving local data intact (safe, but the user cannot erase offline with that box ticked); (b) a database above 64 MiB can never be backed up (the whole file is held in memory and capped); (c) the restore preview compares only profile/transaction timestamps for “older than local data”; (d) restore does not carry the PIN or backup passphrase (by design) | Open |
| 37 | P4 | 48dp touch targets (§6 #19) applied on the Budget and + pages with `requiredSize` so they overflow the comp's smaller rows instead of enlarging them; sheet Save buttons stay 48dp (comp 43dp) and the income steppers make the sheet ~60dp taller. Pixel check: Add within 2dp of the reference, Budget within ~3dp, limit sheet within ~3.5dp | Open — decision |
| 38 | P4 | The account picker adds a “No account” row (C-28) the comp lacks, so the sheet is ~48dp taller than `sheet-acct.png` | Open — design review |
| 39 | P4 | The Budget header omits the notification bell (as Categories, §6 #20) | Open — P5 |
| 40 | P5 | **Bug found on the emulator: after a long absence the current period had no limits** (Home said “No budget yet”). D6 carries limits only into the first period of a chain, so a user away for two months landed in an empty one. Fixed: the period holding today also gets the last plan's limits, with no carried-in (no rollover is invented across skipped months). Proved by `BudgetRepositoryTest.comingBackAfterMonthsAway…`. A Budget-page action “copy last period's limits” for anyone who already hit it is a good Phase 2 nicety | **Closed** |
| 41 | P5 | The Records day order inside a day is newest-first; the comp's reference shows insertion order (oldest first within a day). Day totals exclude transfers (the comp's included the outgoing leg). A duplicate lands in today's period (the comp kept the original one) | Open — confirm newest-first |
| 42 | P5 | **Cold start.** Release build, Android 17 arm64 emulator, 2,000 transactions over 13 periods (`PerformanceTest` writes `core/data/build/seeded/penny_pulse_2000.db`): first frame ~1.0–1.4 s, “Fully drawn” 1.2–1.4 s steady state, ~2.4 s on the first launch after an install; the debug build is 4–5 s. Done to get there: WorkManager scheduling and the Room open moved off the main thread, the start-route and icon-catalogue reads run in parallel. Not done: a baseline profile. The target (1.5 s) is for a mid-range phone and is **unmeasured there** | Open — measure on the phone |
| 43 | P5 | Touch targets: `PennyButton`, text fields and “Add a …” rows now have a 48dp minimum (the comp draws 43–46dp), so goldens moved by a few dp. Header chevrons, tab pills and header buttons keep the comp's size and get a real 48dp hit area by overflow (`TabHitAreaTest` proves ±24dp works). Decision #19 is therefore half-closed; the **chips** (`PennyChip`, 26dp) and flexibility cells are still below 48dp and are the only controls left on it | Open — decide on the chips |
| 44 | P5 | Streak source. S-HO-9 says the streak is “derived from `habit_log`”; the implementation replays `txn.created_on_local` (manual, non-transfer, deleted rows included) because that is deterministic and cannot disagree with the data. `habit_log` is written on every save and records which days a freeze covered; `streak` is a cache. Both agree by construction | Open — confirm |
| 45 | P5 | The notification bell is on Home only (it opens the read-only nudge preview, S-HO-14). The comp also draws it on Records, Budget and Categories headers; omitted rather than shipped dead (#20, #39) | Open |
| 46 | P5 | S-NF-4: every string in `:app`, `:core:ui` and the feature modules is a resource, except the literal confirmation token `DELETE`. English still lives in the domain layer where it is a label for tests (`BudgetStatus.label`, `ForecastStatus.label`, `RecordsBoard.DELETED_CATEGORY`, the transfer sub-line) and in `DateLabels` (month and weekday names); the UI does not display those, it maps to resources. Localising dates needs `java.time` formatters, a Phase 2 task | Open |
| 47 | P5 | Large fonts: page chrome (headers, tab pills, summary cells) is capped at 1.3× font scale so single-line slots do not clip; everything else scales fully (`CapFontScale`). Checked at 2.0× in goldens `*-font2.png`; the category grid and Details rows are the next things to look at on a real device | Open |
| 48 | P5 | Release: `docs/release.md`, `docs/data-safety.md`, `docs/privacy-policy.md`. Cleartext traffic disabled. The release APK was built and run on the emulator signed with the debug key (a throwaway `signing.properties`, deleted); a real keystore, its OAuth client and the hosted policy URL are the user's | Open — user setup |
| 49 | Owner | "Last day of the month" salary option (people paid on the 30th/31st). Comp has only the 28-cell grid; a full-width cell under it, same tokens. Goldens `onboarding-1*`, `sheet-msd`, `form-controls` re-recorded. Supabase `profile` CHECK still 1–28 (PORT_NOTES #12) | **Closed** (owner approved the schema change) |
| 17 | P1 | D-11 `minSdk` assumed 26. Generated columns would need 31, so they were replaced by CHECK-guarded plain columns | Open — confirm 26 or raise it |

---

## 7. Session log

Append one entry per session. Never rewrite an earlier entry.

### Template

```
### Session <n> — <date> — Prompt <P?>
Goal:
Done:
Not done (and why):
Tests added:
Decisions taken (and by whom):
Surprises / spec corrections:
Next session should start by:
Commit:
```

---

### Session 0 — planning (this conversation)
Goal: decide the architecture and produce the build artefacts.
Done: `architecture.md` v2 (audit of the comp and migrations, 8 defects found, 31 edge cases, 7 diagrams), `specs.md`, `progress.md`, `prompt.md`.
Decisions taken: local-first with Room as the source of truth; optional encrypted Drive backup; no accounts, optional app lock; Kotlin + Compose, Android only; derived balances; ADR-01 … ADR-08.
Surprises: v1 of the architecture stored account balances, which would have broken the Phase 2 capture-rate feature; the limit sheet's flexibility control would have rewritten closed periods.

Then the deployed Supabase cluster dump was examined, and it changed the picture again: **64 tables, 129 indexes, 39 triggers, 140 RLS policies** — far more than the ten migration files describe. It confirmed ADR-01 (the deployed `account` table has no balance column at all) and ADR-02 (`flexibility_override` is already there), and corrected five more things: transfers are `direction='transfer'` with a `transfer_role` rather than two opposite rows; the icon catalog already exists as `icon_pack` + `icon_asset` with 63 seeded, keyword-tagged assets across two packs; merging a category is a tombstone (`merged_into_category_id`), not a deletion; onboarding replay is already modelled by `onboarding_first_completed_at`; and there are 30 category templates with an `is_starter` flag, not 16.

The database is therefore a **port** of the deployed schema, not a new design. Translation rules are in `architecture.md` Part F′.

Next session should start by: Prompt 1 in `prompt.md`, after Udit answers the open questions in §6.

### Session 1 — 2026-10-12 — Prompt P1
Goal: a running empty app with the complete data layer, design system and CI.
Done:
- Part 1 of prompt.md: `CLAUDE.md`, four subagents, `/pixel`, boundary hook; repo laid out as `android/`, `docs/`, `design/`, `tools/`.
- Phase 0 (done inline, not as subagents, and without the approval stop): unpacked the bundled comp, extracted tokens mechanically (`design/tokens.md`), extracted the 18 deployed tables with their indexes, constraints and the six seed COPY blocks to `docs/migrations/deployed/*.sql`, read stable versions from Maven metadata.
- Phase 1: 34 reference PNGs in `design/reference/` (all screens, sheets, five home states) by `tools/render_reference.py` (Playwright drives the comp's `setState`).
- Phase 2: 14 Gradle modules, version catalog, Hilt, nav host + bottom bar, ktlint, detekt, boundary test.
- Phase 3: `PennyTheme` (colours, radii, spacing, type, 0.5px hairline), ramp + contrast ink, chip, tag, ramp status tag, pace progress bar (ramp, plain, breach hatch, marker), sheet scaffold, divider, icon tile, button, card, Tabler glyph font subset (115 icons), Instrument Sans variable font. A preview and a Roborazzi golden per component.
- Phase 4: Room port generated by `tools/gen_room.py` (19 entities incl. `icon_asset_keyword`, raw SQLite DDL with every CHECK and partial index, seeds as `penny_seed.sql`); Phase 2 tables created empty; guarded `BudgetLimitDao`; seed counts 30/2/63/12/1/6 asserted; schema-fidelity audit mechanised as a test.
- Phase 5: Money, MoneyFormatter (en-IN), ExpressionEvaluator + Keypad, Bucket, PeriodPlanner, BucketAllocator, PaceCalculator/LimitMath, SafeToSpend (committedMinor = 0), Forecast/HomeMath, StreakCalculator, CategoryValidator/NameNormalizer/BudgetLimitValidator, Ramp. Golden test reproduces the comp's seed scenario on 2026-08-11 exactly.
- Phase 6: CI workflow, token guard script, this file.
Not done (and why):
- Running CI on GitHub: there is no remote.
- Installing on a physical phone: only an emulator is available here. The empty shell launched on the AVD and rendered the bottom bar.
- `schema-auditor` was not run as a subagent; its job was done by `SchemaFidelityTest` (column names, NOT NULL, every CHECK name, every btree index, vs the extracted dump). Same for `comp-reader`.
- Phase 0's "stop and show me your findings" was skipped because the request was to implement end to end.
Tests added: 180 (domain ~100, database 76, ui 8). `./gradlew ktlintCheck detekt test :core:ui:verifyRoborazziDebug assembleDebug` passes, plus `tools/check_tokens.sh`.
Decisions taken (and by whom): all by the assistant, to be confirmed: minSdk 26; package `app.pennypulse` (`in` is a Kotlin keyword); drop generated columns for CHECK-guarded plain ones; Room creates plain tables and a callback swaps in the ported DDL (Room then validates entities against it on every open); latest AGP 9 / Kotlin 2.4 stack.
Surprises / spec corrections: see §6 items 11–17 and `docs/migrations/PORT_NOTES.md` (Android keeps the transaction open after a failed deferred-FK commit, so transfer legs are always inserted together).
Next session should start by: Prompt 2, after answering §6 items 1, 2, 4, 5, 6, 8–10, 17 and adding migrations 0001–0010 if they exist.
Commit: see git log.

### Session 2 — 2026-10-12 — Prompt P2
Goal: a new install reaches a real budget and can fully manage categories; the app can be locked.
Done:
- Domain: `OnboardingPlanner`/`OnboardingRules` (income + salary day, 12 starter choices, preview, one plan object), `ReplayGuard`, `CategoryMergePlanner` (sum/move limits, totals preserved), `CategoryOrdering`, `AppLockSettings`/`LockPolicy`/`PinAttemptPolicy`/`PinHasher` (PBKDF2-HMAC-SHA256), `DateLabels`, repository interfaces. Tests in `Prompt2DomainTests`.
- Data: `RoomOnboardingRepository` (profile, categories, period, limits, streak row in one `withTransaction`; replay-safe; `deleteAllData` keeps the seed tables), `RoomCategoryRepository` (create/update/archive/restore/merge/hard delete on the domain validators, tombstone merge, usage stats), `RoomIconCatalogRepository` (enabled flags, `min_app_build`, keyword search), `PreferencesAppLockRepository` (DataStore, hash only, throttled), Hilt module, new DAO queries and a `MaintenanceDao`.
- UI (`:core:ui`): text field, segmented tabs, choice cell and tile, flexibility row, salary-date grid, top bar, outline action, square icon button, switch, add row, `IconPicker` + `IconResolver` + `TokenIcon`, `ToastHost`, logo, button sizes; theme fixes found by the pixel pass.
- Features: `:feature:onboarding` (welcome, three steps, ViewModel on `SavedStateHandle`, replay guard sheet and gate, PIN pad, lock screen with biometric, set PIN, app-lock settings), `:feature:categories` (list, tabs, create/edit sheet with every validation state, merge sheet, archive/restore, hard delete). `:app` wires the start destination, the lock coordinator (process lifecycle), FLAG_SECURE for "hide in recents", the toast host and temporary Home links to Categories and App lock until Settings (P3) and Home's menu (P5) exist.
- Verified on the emulator: Welcome, income and salary day, categories, preview, "Create my budget", toast "Budget created / Log one expense now"; relaunch lands on the shell; Categories lists the ten chosen; create works; archive moves the row to the bottom with a toast. App lock: set PIN, cold start shows the lock, a wrong PIN shows "4 tries before a pause", the right PIN unlocks, leaving and returning re-locks. Screenshots are black while FLAG_SECURE is on, which is the recents option working.
Not done (and why): the + page handoff beyond the toast (P4); Settings entries for replay and lock (P3); the Categories bell (§6 #20); 48dp on dense controls (§6 #19); Restore is the stub the prompt asked for.
Tests added: about 290 this session; 415 in the project. `./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug` and `tools/check_tokens.sh` pass.
Decisions taken (and by whom): all by the assistant, to be confirmed: ADR-10 over the prompt's 800-icon line; archive unpins; hide `unaccounted_*`; PBKDF2 for the PIN hash (no new dependency); PIN is 4-8 digits with an explicit confirm key; biometric through `androidx.biometric` and `androidx.fragment` (the Activity is now a `FragmentActivity`); `lifecycle-process` for the lock timer.
Surprises / spec corrections: §6 #18-#23. Also: the comp gives every list row, the first included, a top border; a CSS `border` adds layout space where Compose's does not (the root of most pixel drift); `Dp.Hairline` is a stroke width, not a height.
Next session should start by: Prompt 3. Settle §6 #19 (48dp) first: Settings and Accounts add many more dense controls.
Commit: see git log.


### Session 3 — 2026-10-12 — Prompt P3
Goal: local accounts/settings ownership and encrypted Drive backup/restore.
Done:
- Parallel read-only comp-reader, ADR-01 schema auditor and Google authorization research; capture-rate inputs remain possible because manual anchors freeze the estimate and gap. No stored balance or schema change.
- Accounts CRUD/archive/restore and guarded delete, one opening anchor, immutable correction anchors, deterministic Long-paise derived balance; emulator create and correction verified. Inline-return callback prepared for P4.
- Settings profile, salary-date stretch/materialization transaction with overlap assertion, reminder/quiet hours, stored theme, shortcuts, guarded replay, app lock, JSON/CSV sharing and exact DELETE confirmation.
- Shared writer quiescence/WAL checkpoint, manifest/hash, PBKDF2/AES-GCM, appDataFolder resumable temp upload, download verification, final rename/prune, daily WorkManager and manual backup; authenticated staged restore and atomic local replacement; Welcome Restore wired; Android Auto Backup disabled.
- Google authorization uses AuthorizationClient with only non-sensitive drive.appdata. Release signing properties supported; keys/passwords ignored; setup guide and measured debug fingerprint supplied.
Not done (and why): live Drive upload and second-phone restore require the user's new Cloud/OAuth project; release SHA-1 requires a real release keystore. + page integration is P4. Dense-touch-target decision remains §6 #19.
Tests added: domain/account repository/UI/ViewModel, settings repository/salary/export/UI goldens, crypto/archive/coordinator real-file round-trip and corrupt-snapshot tests, REST method-override and untrusted upload-session tests.
Verification: `./gradlew ktlintCheck detekt test verifyRoborazziDebug :app:assembleDebug :app:assembleRelease` passed after the final transport fix; 491 debug/domain tests, zero failures; `tools/check_tokens.sh` and `git diff --check` passed. Release APK is unsigned until signing.properties is configured.
Decisions: manual anchors retain estimated_at_time_minor and gap_minor (future capture-rate inputs); user passphrase never saved in UI state and automatic-backup secret is device-Keystore protected. Restore intentionally excludes device app-lock credentials.
Surprises/spec corrections: §6 #24–26. Drive rename uses Google's documented POST + X-HTTP-Method-Override: PATCH for HttpURLConnection compatibility.
Pixel review: all five requested goldens reviewed by pixel-reviewer; main offsets corrected. Remaining visual polish: intention input surface, trailing salary/currency icons, reminder clock/12-hour formatting, summary/header text offsets (3–7dp), salary copy line pitch. Screenshot regression verification is not a claim of an exact comp match; 0.5dp border retained per design token.
Next session: follow drive-setup.md, register certificates, run live backup + second-phone restore; implement P4 inline account selection.
Commit: no commit created in this session.


### Session 4 — 2026-10-12 — Review of Prompt 3, then Prompt 4
Goal: check what Codex built for P3, then build Budgets and the + page.
Review of P3 (read every file of accounts, salary change, backup, export): the pipeline is sound (checkpoint under the shared gate, AES-GCM with the header as AAD, verify-before-rename, staged restore validated before the logical replace). Defects and edge cases are §6 #27 (closed-period leak, fixed), #33 (stale carry after a salary change, fixed), #34 (CSV formula injection and stale plaintext exports, fixed), #35 (keypad), #36 (not fixed, flagged).
Done (P4):
- Research (parallel general agents acting as comp-reader x2, schema-auditor, inventory): the comp's gaps are §6 #28/#29; the audit found the ADR-02 leak.
- Domain: `BudgetBoardBuilder` (header, bucket rows, sorted rows, not-budgeted), `Rollover`/`RolloverMode`, `IncomeSplit`, `AddRules` (save label, why/bucket rules, grid order, when-line, transfer after-balance).
- Data: `PeriodService` (materialise per D6, carry limits, provisional carry), `BudgetRepository` (+1 navigation, board flow, limit seed, save/remove limit scoped to ONE period row, income split, closed-period refusal), `TransactionRepository` (idempotent single-transaction save, transfer pair, habit_log, streak, `changeDate`), `ClosedPeriodFreezer`.
- UI: `:feature:budget` (page, limit sheet, income sheet), `:feature:add` (keypad, grid, picker, account sheet, details, transfer, toast); “New category” and inline “Add an account” hand the new id back through the nav back-stack entry.
Verified on the emulator (never the user's phone): Budget page, Add page, save → toast → Home, inline account creation.
Pixel review (tools/pixel.sh): `add` within 2dp, `add-transfer` within ~5dp, `budget` rows ~1dp short per card, `sheet-limit` ~3.5dp, `sheet-catpick` within ~6dp growing down the list; `sheet-acct` and `sheet-income` differ by design (§6 #37, #38).
Tests added: ~120 (domain 28, data ~40, add VM 10, add UI 15, budget UI 13, goldens 15). `ktlintCheck detekt test assembleDebug` and `tools/check_tokens.sh` pass.
Decisions taken (by the assistant, to confirm): §6 #27, #28, #30, #31, #32, #33.
Next: Prompt 5 (Records, Home, hardening); then the user's Google Cloud setup (drive-setup.md) for live Drive backup and a second-phone restore.
Commit: see git log.

### Session 5 — 2026-10-16 — Prompt P5
Goal: close the loop (Records, Home) and make Phase 1 shippable.
Research (parallel agents acting as comp-reader, plus my own domain inventory): the comp's Records and Home markup/logic; findings are §6 #41 and the comp quirks listed under specs §12 (the comp's delete ignores the streak, duplicate-transfer corrupts the pair, day totals include the transfer leg).
Done:
- Domain: `RecordsBoard` (day groups, summary, transfer single-row rule, deleted-category fallback), `HomeBoard` (the five states, safe-to-spend with the 1.5x cap, forecast gate, moving-too-fast, nudge), composing `SafeToSpend`/`Forecast`/`HomeMath`/`StreakCalculator` from P1.
- Data: `TransactionRepository.edit/duplicate/delete` (date edit re-derives the period; a transfer edits and deletes both legs; duplicate goes through the ordinary save), `RecordsRepository`, `HomeRepository`, `StreakService` (idempotent rollover, freezes recorded in `habit_log`, backwards clock writes nothing), one shared `boardLimits` query behind Budget and Home.
- UI: `:feature:records` (list, summary, empty state, transaction sheet in view and edit mode, delete confirm), `:feature:home` (five states, cap note, forecast, at-risk rows, catch-up card, bell sheet, menu sheet), launch + daily WorkManager rollover (`StreakRolloverWorker`), “Log yesterday” opens the + page dated yesterday.
- Hardening: strings externalised, 48dp audit tests on Home/Records/Budget/Add, 2.0x font goldens and the `CapFontScale` fix they drove, forward-compatibility test (a row in every Phase 2 table changes no Phase 1 figure, merge/export/delete-all still correct), `PerformanceTest` with 2,000 transactions and query plans, release docs.
- Reviewed the earlier prompts' code as I went; fixed: the empty-period-after-absence bug (#40), the `00`/cap interactions, `reportFullyDrawn` added so cold start can be measured.
Verified on the emulator: Home (no-transactions state, cap note, ahead-of-pace), Records (empty and a 79-row period, navigation), cold start timings with the 2,000-row database. Not done: anything on a physical phone.
Pixel review (`tools/pixel.sh`): `records` rows ~1dp, header/summary within ~4dp, `sheet-txn` ~6-9dp (our sheet is shorter by a few dp), `home-ready` hero exact then drifting -2..-12dp down the page, `add` within ~2.5dp after the line-height fix (`Modifier.tightLine`), `sheet-notif` / `sheet-menu` within ~5dp. Edit sheet and the “Buckets” row are designed additions.
Tests added this session: ~210 (705 in the project, 0 failing). `ktlintCheck detekt test verifyRoborazziDebug assembleDebug :app:assembleRelease` and `tools/check_tokens.sh` pass.
Decisions taken (by the assistant, to confirm): §6 #40, #41, #43, #44, #46, #47.

---

### P6 · Session A (2026-10-23) — theme engine and guards, plus safe-to-spend today
- **Safe-to-spend** is now fixed for the local day: `SafeToSpend.compute` divides the flexible money left *at the start of the day* (limits minus spend on earlier days) by the days remaining, capped at 1.5× baseline. Spending today no longer moves it; Home shows "Spent today ₹x of ₹y · ₹z left/over" under it. Tests: `SafeToSpendTodayTest`. specs S-HO-3 still states the old formula and needs this amendment.
- **Themes:** `ThemeId` (domain), `PennyPalettes` (four palettes ported from the comp's `:root[data-theme]` blocks), `PennyTheme(themeId)`, `ThemeStore` (own DataStore file, default Midnight), read once before the first frame (`AppViewModel`), window background and system-bar icons follow the theme. Older roles (`surface`, `hairline`, `mutedDim`…) derive from the palette so existing screens re-skin without edits. Fraunces (OFL) added at `core/ui/res/font/fraunces.ttf` for heading roles in Parchment/Royal; it was NOT bundled before.
- **Settings → Appearance:** `ThemePicker` (2×2 cards, check on selected); verified on the emulator: Midnight → Parchment applies app-wide instantly.
- **Guards:** `.claude/rules/ui-fidelity.md`; `scripts/check-no-sample-data.sh` (fixed: it scanned nothing because sources live under `android/`) and `tools/check_tokens.sh` are Gradle tasks `check-no-sample-data` / `checkTokens` and a PostToolUse hook; both proved to fail on a deliberate violation. `/pixel` now points at `design/reference/html/<theme>/`.
- **Not done in Session A:** `shoot.mjs` has not been run (needs `playwright`, a new dev dependency: awaiting approval); shared components `StatusPill`, `BudgetProgressBar`, `Segmented`, `PeriodNavigator`, `PennyBottomNav` (new order), `AmountText`, `ListRow/RowGroup`, `IconTile`, `SectionLabel` are not yet built or previewed in four themes; Roborazzi 390×844 per-theme frame and goldens not yet set up; no Material3 scheme (core:ui uses no Material3). Pre-existing: `./gradlew check` also runs Android lint, which fails on `AddViewModel.kt:58` (`LocalDate.EPOCH`, API 34).

### P6 · Analysis page (2026-10-23)
- Built `feature/analysis` against live Room data: header (period navigator + Expense/Income/Total), dropdown of five panes, hand-drawn Canvas `DonutChart`, `AccountBarChart`, `FlowLineChart` and a `FlowCalendar` (S-AN-1..11, specs §9b). The Analysis tab no longer shows a placeholder.
- Domain (`:core:domain/analysis`): `AnalysisMath` (largest-remainder shares, top-8 + Other, daily series, calendar layout, heat steps, nice axis ticks, `12.4k` abbreviations). Data: `AnalysisRepository` over three SQL `GROUP BY` queries added to `TxnDao` (no schema change).
- Verified: `AnalysisMathTest` (14), `AnalysisRepositoryTest` (12: empty, totals, transfer excluded, no-account row, refund as income, merged and archived categories, zero day, UTC-midnight local day, deleted row, live re-emit, 10,000 txns), `AnalysisUiTest` (9), goldens for all five panes in Midnight and Parchment plus the empty period (`feature/analysis/src/test/screenshots`). On the emulator the Expense Overview and Expense Flow panes render the real period and match Home's ₹2,455.
- Performance: full snapshot (six queries) over 10,000 transactions = 23 ms best of five on the Robolectric JVM (target 50 ms). Not yet measured on a device.
- Decisions to confirm: (1) specs §13/D-12 said Analysis charts were out of scope; superseded per the request. (2) Spending in the EXCLUDED bucket counts toward Analysis (as the P6 brief says) although Records' summary excludes `is_excluded` rows, so the two can differ when an EXCLUDED-bucket expense exists. (3) Goldens were recorded in this session, not compared against the HTML targets (those need `shoot.mjs`, see Session A).

### P6 · Re-skin pass (2026-10-23)
- **Targets rendered:** `design/tools/` now has `package.json` (dev-only `playwright`, approved by the owner) and `.gitignore`; `node design/tools/shoot.mjs` wrote `design/reference/html/<theme>/<screen>.png` for 4 themes x (8 screens + 5 Analysis panes). `tools/pixel_compare_html.py` (numeric bands) and `tools/pixel_sbs.py` (target | render side by side) compare a Roborazzi render to them; both need Pillow.
- **Shared components (`:core:ui`):** `PennyHeaderBar`, `PennyStatHeader`, `PeriodNavigator`/`HeaderChevron` (the comp's chevron path drawn on a Canvas), `StatCell`/`StatDivider`, `SectionTitle`, `Segmented`, `StatusPill` (17% tint + solid text), `PaceProgressBar` (theme `ok`→`warn`(62%)→`bad` ramp, `track`, accent plain fill, hatch fill, 4dp), dashed `AddRow`, filled `OutlineAction`, `ThemePicker`; `PennyTopBar` is now the comp's `.topbar`. The bottom nav is the comp's: `surface`, circular 50dp accent FAB raised 18dp, dim/accent labels.
- **Screens restyled against the targets (appearance only, behaviour unchanged):** Budget, Home, Records, Add, Categories, Accounts, Settings (Appearance first, new row typography), App lock (wordmark, boxed 62dp keys, accent dots), Analysis. Side-by-side checks were done for Budget, Home (Midnight and Parchment), Records, Add, Categories, Accounts, Settings, Lock; the rest follow from the shared components.
- **Per-theme goldens:** home, budget, records, add, categories, accounts in Daylight/Parchment/Royal (`PreviewTheme.with`), plus Analysis panes in Midnight/Parchment. `ktlintCheck detekt test checkTokens check-no-sample-data` all green.
- **Known differences from the comp (all deliberate):** Instrument Sans instead of system-ui (narrower tabular spaces, ~1.5dp row-pitch drift in Home's forecast rows); Tabler glyph font instead of the comp's inline SVG icons (only the header chevrons are the exact SVG path); Home keeps a ⋮ menu (opens Categories/Settings/Accounts) where the comp shows a gear; Budget keeps the collapsed Buckets card the comp never draws (S-BU-4); Add shows the "why" chips only when the rules say so; PIN screens keep the ✓ confirm key because PINs are 4–8 digits; Records and Analysis amounts show two decimals like the comp.
- **Still open:** Midnight-only comparison for Categories/Accounts sheets and the onboarding screens (not in the comp's eight); contrast report per theme (Session E); TalkBack walk-through; Settings sheets and the Budget limit sheet were not re-compared against targets.

### Onboarding fixes requested by the owner (2026-10-23)
- **Bug: "Create my budget" always failed on a fresh install.** `StreakRolloverWorker` runs on launch and inserted a `streak` row before any profile existed; the onboarding transaction then hit `UNIQUE constraint failed: streak.user_id` and rolled back. Fixed both ends: `StreakService.rollover()` is a no-op without a profile, and onboarding updates an existing streak row instead of inserting. Tests: `createSucceedsAfterTheStreakRolloverRanOnAFreshInstall`, `theStreakRolloverWritesNothingBeforeOnboarding`. The Robolectric tests never ran the worker, which is why they stayed green.
- **Owner's changes (they override the comp and S-ON-2..S-ON-4 where they differ):** step 1 placeholder "Let us know your salary", salary date defaults to the 1st; step 2 starts with nothing chosen, "Other" is no longer offered, and an "Others" tile opens a sheet with the rest of the catalogue (non-starter templates) plus "create your own" (name + bucket, saved with `template_key = NULL`); step 3 is "Set your budget": one amount field per chosen category, blank by default with the suggested split as a grey placeholder, a "Use suggested amounts" action, and blank = no limit row. Period percentages still follow the 50/30/20 or 40/30/20/10 rule. Test fixtures keep the comp's selection via `OnboardingRules.COMP_SEED_SELECTION` with the suggested limits (`limits = null`).

### Drive backup diagnosis (2026-10-23)
- On the API 37 emulator with the owner's Google account signed in, "Connect Google account" fails server-side with `UNREGISTERED_ON_API_CONSOLE`: no Android OAuth client exists for `app.pennypulse` + the debug SHA-1 (§6 #26 is still open). Nothing in the code can fix that. The owner has to complete `drive-setup.md` steps 1–2.
- App fixes: Google's real failure is now shown (it used to say "connection was cancelled"), mapped to plain messages (`describeDriveFailure`, `DriveFailureMessageTest`). "Back up now" asks for a passphrase and then connects first, where it used to fail with "consent is required".

### Owner requests: tour, reminder, Change PIN, onboarding skip (2026-10-23)
- **App tour** (`AppTour.kt` script, `core/ui/.../Tour.kt` engine, progress in `TourStore`): Home ⚙ → Settings themes → ⋮ → + → Budget → Records → Analysis, each auto-opened where the owner asked. Spotlight with a themed tooltip (theme tokens only); the spotlighted control stays live, everything else is blocked; any `PennySheet` hides it. Next/Skip on every step, progress survives restarts, "Replay app tour" in Settings. The first Settings visit shows the theme tip on its own once. Verified on the API 37 emulator end to end (Daylight theme).
- **Settings** moved to a header button between the bell and ⋮; removed from the ⋮ menu (`settingsSitsInTheHeaderBetweenTheBellAndTheMenu`).
- **Daily reminder**: "Remind me at" is now an hour/5-minute picker; saving asks for POST_NOTIFICATIONS on Android 13+; `AlarmReminderScheduler` arms a 10-minute-window alarm (no exact-alarm permission), `ReminderReceiver` posts one notification (fixed id, S-G-8), respects quiet hours, re-arms after reboot/update/time change and on every launch; tapping it opens +. Verified on the emulator: set 20:40, posted 20:43, re-armed for the next day. `ReminderPlannerTest`. Not recorded in `notification_ledger` (still Phase 2).
- **Change PIN** now asks for the current PIN first (same attempt counter/pause as the lock screen), has a back button, and toasts "PIN changed" (`ChangePinTest`). Before, it skipped straight to "Choose a PIN" with no way back.
- **Onboarding Skip** on steps 2 and 3: creates the budget with no limits (all starters if nothing was picked on step 2).
- **Backup toggle**: still cannot turn on until the Google Cloud Android OAuth client exists (§ "Drive backup diagnosis"); it now says so under the switch instead of silently staying off.
- Known: Back while a sheet is open leaves the app (sheets have no BackHandler; pre-existing).

### Owner request: salary on the last day of the month (2026-10-31)
- Salary date accepts **Last day of the month**, stored as `profile.month_start_day = 31` and clamped per month (31 Jan, 28/29 Feb, 30 Apr…) by `PeriodPlanner.salaryDate`. 1–28 unchanged; 29/30 still rejected. Owner approved the shipped-schema change.
- **Room v1 → v2** (`Migrations.kt`, frozen DDL): rebuilds `profile` with the relaxed CHECK. `schemas/2.json` committed (identical to v1 bar the version: CHECKs are not in Room's hash). Drive backups made on v1 migrate on restore (the staged copy opens through `PennyDatabase.build`). `gen_room.py` gained `CHECK_OVERRIDES`; PORT_NOTES #12.
- UI: `SalaryDayGrid` (core/ui) gained the full-width cell; Settings' salary sheet now reuses it instead of its own copy. Copy updated (Settings row "Last day of each month", sheet warning, onboarding note).
- Tests: `PeriodPlannerTest` ×3, `SalaryDateServiceTest.changingToLastDay_…`, `Migration1To2Test`, `PortTests.profileRejectsSalaryDate29And30…`, `SettingsUiTest.salaryPickerOffers…LastDay`, `OnboardingViewModelTest.salaryDayIsClamped…UnlessItIsTheLastDay`. `ktlintCheck detekt test` pass; goldens re-recorded and checked by eye. Specs S-G-2, S-ON-2, S-SE-2 and architecture C-10 updated.

### P7 · Session A (2026-11-02) — read, targets, plan (no app code changed)
Goal: the low-friction pass (logger, edit, delete, dialogs, upcoming budgets). Contract: the `CHANGES · 2 Nov 2026` header of `design/reference/Penny_Pulse.html` + the P7 prompt.
Done:
- New comp in `design/reference/Penny_Pulse.html`; the seven P7 sample values appended to `design/sample-data-blocklist.txt`.
- `design/tools/shoot.mjs`: 12 new states (`txn-sheet`, `delete-confirm`, `logger-add`, `logger-errors`, `logger-ime`, `logger-edit`, `acct-picker`, `budget-upcoming`, `budget-copied`, `set-limit`, `new-category`, `new-account`), each on a freshly reloaded comp (budNav/copyLast mutate state). Fixed an old defect: the "theme applied" toast was baked into the first shots of every theme; it is now hidden. 50 PNGs per theme regenerated under `design/reference/html/<theme>/`, no JS errors. (`records` already existed.)

**Findings that shape the plan**
- **Limit carry-forward call sites (§0.5)** — all go through `PeriodService`:
  1. `PeriodService.ensureFor` → `carryLimits` into the first period of a forward chain (D6). Reached from `BudgetRepository.prepareCurrent` (the period holding today, on launch), `BudgetRepository.nextPeriodId` (+1 browsing), `TransactionRepository.save/changeDate/edit` (a date in a not-yet-materialised period).
  2. `PeriodService.ensureFor` → `copyLimits` into the period holding today after a multi-period absence (§6 #40).
  3. `SalaryDateService.change` → `carryLimits` into the next period it starts on the new date.
  4. `PeriodService.refreshCarriedIn` recomputes `carried_in_minor` (not limits) for any period with `carried_from_budget_period_id`; called by `prepareCurrent` and `nextPeriodId`. Stays: it is how a copied "carry" limit gets its rollover.
  `PeriodPlanner.Materialise.carryLimitsInto` (domain) decides which period receives limits. Onboarding writes the first period's limits directly (not a carry).
- **Per-period flexibility (§0.4)**: `budget_limit.flexibility_override` (ADR-02), already written by `BudgetRepository.saveLimit` (only when it differs from the category default). No schema question.
- **Icon keywords (§0.4)**: table `icon_asset_keyword(token, keyword)`, seeded; `IconDao.search` matches label substring OR keyword prefix. Token matching is a query change only. `icon_asset.kind_hint` CHECK allows only `income`/`expense` — there is no "account" icon set (see Q9).
- **merchant / why / instrument readers**: only the + page, the Records sheet (view + edit), `RecordsBoard` subtitle and `TransactionRepository` (save/edit/duplicate). Export and backup are `SELECT *` / whole-file and need no change; `merchant_rule` (Phase 2 table) is unrelated. Nothing else reads these columns, so no stop.
- **Duplicate**: only caller is `RecordsViewModel.duplicate` → `TransactionRepository.duplicate`. To delete with `RecordsEffect.Duplicated` and tests `RecordsAndStreakTest.duplicateCopiesTheRowDatedToday…`, `aTransferCanNotBeDuplicated`, `RecordsViewModelTest` (duplicate case), `RecordsUiTest.aTransferSheetHasNoDuplicate…` (rewritten as an Edit+Delete-only test).
- **Transfer edit** today changes amount/date/note only (`TransactionRepository.edit`); P7 needs From/To editable → extend `edit` to re-point both legs (same Room transaction, no schema change).
- **No Material3** in the project (`PennySheet` is our own, foundation only). Plan: drag-to-dismiss on `PennySheet` with foundation `AnchoredDraggable` (no new dependency). `AndroidManifest` has `adjustResize` + edge-to-edge; `AddScreen` applies `imePadding()` (to remove). On API 26–29 `adjustResize` still resizes the window, so the logger switches the window to `SOFT_INPUT_ADJUST_NOTHING` while open and restores it on close; dialogs are their own windows (`decorFitsSystemWindows = false` + `imePadding`).
- **Transfer preselection exists**: `AddViewModel.build` defaults From to the first account and To to the first other one (Q3). Expense/income start with no account, as the comp wants.
- **Device**: no physical phone attached (`adb devices` empty); only AVD `Medium_Phone_API_37.0`.

**Files per session**
- B: `core/ui` Surfaces.kt (`PennySheet` drag + BackHandler), new `PennyConfirmDialog`; `core/domain` RecordsBoard (subtitle); `core/data` TransactionRepository (edit transfer accounts, drop duplicate), RecordsRepository; `feature/records` RecordsScreen/VM (Edit + Delete only, confirm dialog, edit-in-sheet removed); `feature/add` AddViewModel (edit mode: `editId`, prefill, title, "Save changes"), AddScreen as a sheet; `app` PennyPulseRoot/AppViewModel (logger hosted by the shell over the current tab; ⊕, Records "Log an expense", Analysis, catch-up, onboarding hand-off and the notification `OPEN_ADD` open the sheet instead of the `add` route).
- C: AddScreen/AddViewModel layout + validation state; `AddRules` (error model replaces `SaveState.Blocked`), expression display with en-IN grouping; `core/ui` shake modifier; account picker dialog with "Add an account"; window soft-input handling.
- D: `core/ui` `PennyDialog` (top-anchored, imePadding) and `IconPicker` (`LazyHorizontalGrid(rows = 2)`); `IconDao.search` (token); `feature/categories` form → dialog (used by Categories, Budget, logger Others); `feature/accounts` form → dialog; `feature/budget` limit sheet → Set limit dialog; `BudgetRepository.limitSeed` default flex; `RoomCategoryRepository.create` default flex (Q12).
- E: `PeriodService`, `SalaryDateService`, `PeriodPlanner`, `BudgetRepository.copyFromPrevious`, board model (upcoming / copied flags), BudgetScreen; specs.md, architecture.md D6, CLAUDE.md.

**Questions (awaiting the owner), each with a recommendation**
1. **Carry-forward when a period *begins*.** §0.5 removes carry for periods created ahead of time (call sites 1 via `nextPeriodId`, and 3). It also "supersedes lazy materialisation", which would mean call sites 1 (via `prepareCurrent`) and 2 go too: then every salary day opens an empty month and Home says "No budget yet" until the user copies. *Recommend:* upcoming periods start empty as specified, but when a period **begins** still empty and the previous one had limits, copy them automatically (same rule as the button: amount, flex, rollover, carried by the rollover rules). One less monthly chore; the upcoming view stays empty. If you prefer the strict reading, Home's no-budget card gets a "Set budget from last month" action instead.
2. **Docs that this overrides.** architecture.md D6 ("carry limits"), S-BU-11 ("computed when a period is created") and §6 #40 encode auto-carry. *Recommend:* I amend D6, S-BU-2/11 and #40 in Session E with whatever Q1 decides.
3. **Transfer From/To preselection** (first account / first other). *Recommend:* remove, so all three tabs open on "Pick an account" as the comp does.
4. **Mandatory account vs C-28 / S-AC-8 ("accounts are optional").** *Recommend:* enforce in the logger only; `TransactionRepository` keeps accepting a null account (older rows stay valid, C-28 tests stay). The "No account" row leaves the picker (closes §6 #38). Editing an old no-account row asks for an account like any other save. A brand-new user with no accounts sees only "Add an account" in the picker.
5. **Edit and the hidden columns.** §0.2.7 says edited transactions write null *and* that existing values are kept. *Recommend:* new transactions write null; an edit leaves `merchant`, `merchant_normalized` and `instrument` untouched, and keeps `why` unless the new bucket is no longer WANTS (the current rule). Nulling silently erases data the user cannot see.
6. **After saving a new transaction.** S-AD-14 navigates Home; the comp closes the sheet and stays where you were (toast unchanged). *Recommend:* the comp — fewer jumps. After an edit: toast "Transaction updated", Records refreshes underneath.
7. **Save label.** The prompt says `Save ₹X`; the comp keeps `Add income ₹X` / `Transfer ₹X` and `Save changes` in edit. *Recommend:* the comp.
8. **Records subtitle with no note and no account** (old C-28 rows). *Recommend:* show nothing (row is name + amount only).
9. **"Account icons" in the account dialog.** The catalogue has no account set and the `kind_hint` CHECK only allows income/expense; tagging icons would need a seed migration (a DB version bump, excluded by "no schema migration"). *Recommend:* show the whole catalogue until a query is typed; keyword search ("bank", "cash", "card", "wallet") finds them.
10. **Account `type`** (S-AC-3: cash/bank/wallet) is not in the comp's dialog. *Recommend:* drop the picker; new accounts store `bank` (today's form default), edits keep the stored type.
11. **Category dialog extras not in the comp:** pin toggle (S-CA-4) and "apply new bucket to past" (S-CA-5). *Recommend:* New = Name, Icon, Bucket, Save only. Edit keeps the pin toggle and the apply-to-past card (it only appears when the bucket changed), with merge / archive-restore / delete under Save.
12. **Default flexibility of a new category.** `RoomCategoryRepository.create` writes 3 when none is given, so a new DEBT category would default to 3 in Set limit. *Recommend:* write 1 for DEBT, 3 otherwise (matches the seeds and the Set-limit rule).
13. **"+ New category" on Budget.** S-BU-14 then goes straight to Set limit for the new category. *Recommend:* keep that (dialog → Set limit dialog).
14. **Copied "carry" limits before the period starts.** Copy writes `carried_in = 0` and links the period to its predecessor, so the existing `refreshCarriedIn` shows a provisional carry in the upcoming view and settles it when the predecessor closes. *Recommend:* keep that (existing S-BU-11 behaviour); the test asserts the source's carried_in is not copied.
15. **Copy feedback.** The comp shows the right-hand label "Copied from last month" *and* a toast "Copied n limits from last month". *Recommend:* both, as the comp.
16. **Devices.** Sessions C and D require a real phone; none is connected. Please connect it (and tell me its model) before Session C. I will also run the AVD at a small and a large screen size.
Not done (and why): no app code changed (Session A is read-only by design).
**Answers (owner, 2026-11-02): every recommendation above is accepted, Q1–Q16.** In short: a period that begins empty auto-copies the previous plan, upcoming periods start empty; docs amended in E; no transfer preselection; account required in the logger only; edits keep hidden columns; stay on the current screen after save; comp save labels; no subtitle when no note/account; full icon catalogue for accounts; new accounts store `bank`; New category = name/icon/bucket, Edit keeps pin + apply-past + merge/archive/delete; new DEBT category flex 1 else 3; Budget "+ New category" → Set limit; copied carry limits show the provisional carry; copy shows label + toast; phone to be connected before C.
Next session should start by: Session B.

### P7 · Session B (2026-11-02) — Records, transaction sheet, delete, edit-as-logger
Done (all verified by tests and goldens; NOT yet run on a device: the emulator's install is PIN-locked from an earlier session):
- **Logger is a sheet, not a route.** `AddViewModel` is owned by the activity (`hiltViewModel()` in `AppNav`, outside the NavHost) and `LoggerHost` draws it over the current tab. ⊕, Home "Log"/"Log yesterday", Records "Log an expense", Analysis, the reminder tap and the onboarding hand-off (now selects the first chosen category, S-ON-6) call `openAdd`; the `add?catchUp` route and `AddEntry` are gone. Hidden (not closed) while the Categories/Accounts forms it opened are on top. After saving it closes where it was (Q6); edit toasts "Transaction updated · Budget figures recalculated".
- **Edit = the logger, prefilled** (`TransactionRepository.prefill`, either transfer leg opens the pair). Title "Edit expense/income/transfer" replaces the tabs, `setMode` is ignored, save reads "Save changes". `TxnEdit` is now amount/category/date/note/account (+ from/to for a transfer, which re-points both legs). Bucket: same category keeps the stored bucket, a new category takes its default; `why` survives only on WANTS; merchant/instrument untouched (Q5).
- **Logger layout (pulled forward from C, because `logger-edit` is the same component):** grab (handle + top bar), amount with Indian grouping (`Keypad.display`: `125000.5+2000` → `1,25,000.5 + 2,000`), sub-line `today · Category` in `ink` (the comp clears the inline colour), Paid from / Received into account button, From/swap/To, 4-col grid (Others shows a category picked from it), note field + date chip row above the keypad (51dp keys), save without border. Removed: Details panel, merchant, bucket, why, Paid with. Transfers no longer preselect accounts (Q3). New rows write merchant/why/instrument null.
- **Transaction sheet:** amount (34sp, 40dp line), date, category row (`Expense · BUCKET` / `Income` / `Transfer · not counted as spending`), Note, Paid from/Received into (From + To), Date; Edit (wide, note glyph) + trash. Duplicate deleted: `TransactionRepository.duplicate`, `RecordsViewModel.duplicate`, `RecordsEffect.Duplicated`, the in-sheet edit form (`EditForm`, `RecordsViewModel.set*`/`saveEdit`) and their tests/strings.
- **Delete confirm:** `PennyConfirmDialog` (new, `core/ui/Dialogs.kt`): red badge, "Delete this transaction?", `Category · −₹amount · Tue 11 Aug`, quiet No / `bad` Yes (`onBad` white). No closes only the dialog.
- **Records subtitle:** `RecordsBoard.subLine` = note → account → nothing; `RecordTxn` no longer carries merchant/why.
- **Shared UI:** `PennySheet(style = Classic | Grab | Full, header)`. Classic is untouched (every other screen verified unchanged). Grab/Full: radius 20, 38x4 handle, `.55` scrim, slide in/out, back press, drag the grab block (handle + header) >100dp or fling to dismiss. The handle's spoken "Close" node is 48dp. New tokens: `scrim`, `onBad`, `r18`, `r20`, `type.s34`; `PennyButton(radius, glyph, Quiet/Danger)`; `OutlineIconButton`; `Segmented(track)`; `activity-compose` added to `:core:ui` (already in the catalog).
- Merchant grep over `feature/` and `core/ui` main sources: 0 hits. `check-no-sample-data`: clean.
Tests added/renamed (passing): data `editChangesAmountAndNoteAndLeavesTheHiddenColumnsAlone`, `editKeepsTheStoredBucketForTheSameCategoryAndTakesTheNewDefaultOtherwise`, `editWithTheAccountChangedMovesTheBalanceFromTheOldAccountToTheNewOne`, `editingATransferRepointsBothLegsAndRefusesTheSameAccountTwice`, `prefillOpensAnExpenseAnIncomeAndATransferFromEitherLeg`, `aNewExpenseTakesItsCategorysDefaultBucket`, `saveNeverWritesMerchantWhyOrPaymentMethod` (date-across-periods and transfer-delete tests kept); domain `recordsSubtitleIsTheNoteElseTheAccountElseNothing`, `theAmountLineUsesIndianGrouping`; Add VM `editPrefillsAnExpenseAnIncomeAndATransfer`, `savingAnEditRewritesTheRowClosesTheLoggerAndSaysUpdated`, `anEditSurvivesProcessDeath`, `theLoggerOpensFreshEachTimeAndClosesWithoutSaving`, `theOnboardingHandOffOpensWithTheCategorySelected`; Add UI `editModeShowsATitleInsteadOfTheTabsAndSaveChanges`, `theLoggerHasNoMerchantBucketWhyPaidWithOrDetails`, `dragPastTheThresholdClosesTheLoggerAndAShortDragDoesNot`, `theCloseButtonSlidesTheLoggerAwayLikeADrag`; Records `deleteConfirmNoLeavesTheTransactionAndYesSoftDeletesIt`, `deleteConfirmNamesTheTransactionAndNoKeepsYesDeletes`, `theSheetOffersEditAndDeleteOnly`, `theSheetShowsNotePaidFromAndDateOnly`, `dragPastTheThresholdDismissesAndAShortDragSnapsBack`.
Verification: `./gradlew test verifyRoborazziDebug ktlintCheck detekt checkTokens :app:assembleDebug` BUILD SUCCESSFUL; 834 debug/domain unit tests, 0 failing. Goldens re-recorded only in `:feature:add` and `:feature:records`; every other module verifies unchanged against P6.
Difference table (target vs render, Midnight side-by-side; Daylight/Parchment/Royal checked by eye):
| Surface | Element | Comp | Render | Status |
|---|---|---|---|---|
| logger | keypad key | 51dp | was 52 | fixed |
| logger | amount | `₹6,000` | `₹6000` | fixed (grouping) |
| logger | sub-line colour | ink | muted | fixed |
| logger | edit title font (Parchment/Royal) | Fraunces | sans | fixed |
| sheet | amount line box | 40dp | 41.5 | fixed (`tightLine`) |
| logger | save button | 46dp | 48dp | kept: S-NF-3 (§6 #43) |
| sheet | Edit / trash | 43dp | 48dp | kept: S-NF-3 |
| dialog | No / Yes | 45dp | 48dp | kept: S-NF-3 |
| all | word spaces | system-ui | Instrument Sans, narrower | known since P6 |
Not done (and why): device/emulator walk-through (PIN-locked install; Session C needs a real phone anyway); validation/error states, account picker dialog, IME handling are Session C as planned.
Next session should start by: Session C. Before it: connect the phone, and either share the emulator's app PIN or allow clearing its data.

### P7 · Sessions C–E (2026-11-02) — logger validation, dialogs, upcoming budgets
Owner asked to implement the rest of the comp in one go. Verified by tests and goldens; **not run on a device** (no phone connected; the emulator walk-through was stopped by the owner).
**C — logger**
- Save is never disabled. `AddRules.missing()` replaces `SaveState`; a save with fields missing marks them (`AddUiState.errors`, cleared field by field) and bumps `shake`. Red states as the comp: account `1.5dp bad` border + 10% tint + "PAID FROM · REQUIRED", grid outline (offset 5dp) + "Pick a category", amount and sub-line `bad` "Enter an amount", transfer "Pick two different accounts"; `Modifier.shake` (300ms ±5dp) in `:core:ui`.
- Account required in the logger (repository still accepts null, C-28). Account and category pickers are dialogs (`PickRow`, `DashedRow`); "No account" is gone.
- Keyboard: the logger applies no IME insets; the activity is edge-to-edge (`adjustResize` delivers insets, nothing resizes). If the keyboard is taller than everything below the note row, only that row is lifted (`graphicsLayer.translationY` by the measured overlap).
**D — dialogs**
- `PennyDialog` is top-anchored (status bar + 64dp), `imePadding`, scrolls; `DialogHeader`, `DialogLabel`, `DialogInput` (`.inp` / `.amtbox` / `.searchbox`), `ChoiceChip`, `FlexBoxes`, `ErrorLine`, `EmptyBox`, `PillButton`, `ButtonStyle.Outline` in `:core:ui`.
- `IconPicker`: search + `LazyHorizontalGrid(rows = 2)`, 46dp cells, 8dp gaps, "No icon matches “q”". `IconDao.search` also matches the token's name.
- Category dialog (New/Edit): name (autofocus on New), icon, bucket, Save; no flexibility (new DEBT → 1, else 3 in `RoomCategoryRepository.create`); Edit keeps pin, apply-past, merge / archive / delete. Account dialog: name (autofocus), current balance ₹, icon, Save; edit keeps archive / delete; no type (new = `bank`). Set limit dialog: header with `BUCKET bucket · period`, ₹ amount (autofocus, zero refused "Enter a limit above ₹0"), leftovers, flexibility with hard/easy note, Remove + Save. Default flex = category's, else DEBT 1 / 3.
- `NewCategoryDialog` / `NewAccountDialog` are hosted by the app shell over the logger and Budget; the `categories/new` and `accounts/new` routes are gone. Logger: the created category/account is selected. Budget: straight on to Set limit (S-BU-14).
**E — budgets**
- `PeriodService.ensureFor` never copies limits; the salary-date change's next period starts empty. `startPlan` (from `prepareCurrent`): a period that begins still empty takes the latest earlier plan once (metadata `plan_started`); carry only across adjacent periods. `BudgetRepository.copyFromPrevious` / `PeriodService.copyPlan`: amount, flexibility override, rollover (+cap), carried 0 then the rollover rules (provisional until the predecessor closes); metadata `copied_from_previous`.
- Board: `isUpcoming`, `canCopyPrevious`, `copiedFromPrevious`. Budget page: upcoming note, empty box (with or without "or copy last month’s budget"), all categories under Not budgeted with real "Set limit" pills, "Set budget from last month" + "+ New category" (outline) below, header label "Copied from last month".
Tests added (passing): domain `missingFieldsAreNamedAloneAndTogether`; data `aNewFuturePeriodHasZeroLimitsAndOffersTheCopy`, `copyBringsAmountFlexibilityAndRolloverButNotTheCarriedAmount`, `theCopyIsHiddenWhenThePeriodHasLimitsOrThePreviousHasNoneAndNeverOverwrites`, `copyingIntoTheUpcomingPeriodLeavesTheCurrentBudgetUntouched`, `aPeriodThatBeginsEmptyTakesThePreviousPlanOnce`, `flexibilitySavedOnOnePeriodDoesNotChangeAnother`, `searchMatchesTheTokenNameAndKeywordsAndAMissIsEmpty` (carry tests now copy the plan first; salary tests expect an empty next period); Add VM `saveWithFieldsMissingMarksThemAndEachClearsOnFix`, `aTransferWithTheSameAccountOnBothSidesIsBlocked`, `aCategoryOrAccountCreatedFromThePickersIsSelected`; Add UI `missingFieldsShowTheirRedStates`, `aTransferWithTwoEqualAccountsSaysSo`, `savingIsAlwaysOfferedEvenWithNothingFilled`, `accountPickerListsAccountsAndAddAnAccountButNoNoAccount`; Categories `expenseDialogShowsBucketChipsAndNoFlexibility`, `editCategoryStillOffersMergeArchiveAndDelete`, `newCategoryDialogHasNoPinToggle`; Budget `BudgetViewModelTest` (zero refused, copy from the page), UI `anUpcomingEmptyPeriodOffersTheCopyAndANewCategory`, `copiedLimitsSayCopiedFromLastMonth`, `theSetLimitPillOpensTheLimitDialog`, `aZeroLimitSaysEnterALimitAboveZero`, `flexibilityNotesSayHardOrEasyToCutBack`. Duplicate-name blocking is the existing `CategoryRepositoryTest`/VM tests.
Goldens: new `logger-add/-errors/acct-picker` ×4 themes, `budget-upcoming`×4, `budget-copied`, `sheet-limit`×4; re-recorded Add, Budget sheets, Categories and Accounts dialogs, `iconPicker`. Home, Records, Settings, Onboarding, Analysis verify unchanged.
Remaining differences from the comp (deliberate): inputs, chips' touch targets and flex boxes at 48dp (comp 44); New category preselects the `dots` icon (comp: none); Budget keeps the collapsed "Buckets" card (§6 #28).
Not done: device checks (keyboard over the keypad on a real phone, dialogs with the keyboard open, TalkBack, 1.3× font) — need the phone.

### P8a (2026-11-17) — Phase 2 step 1a: guardrails and the action frame
Goal: guardrails before any screen moves; the action-registry frame with no actions (prompt `docs/prompts/P8a-guardrails.md`).
Done:
- `:core:domain`: `domain.result.PennyResult` (Ok/Err, `map`, `flatMap`, `getOrNull`) and `PennyError` (Validation, NotFound, Conflict, NotAllowed, Locked, NeedsConfirmation, Unavailable, QuotaExhausted, Unexpected; each carries a message key). `domain.gate.FeatureGate` port and `domain.gate.Channel`.
- New `:core:actions` (pure Kotlin/JVM, depends on domain only): `ActionName`, `FeatureKey` (SCREENS_ALL, READS_BASIC), `ActionKind`, `Sensitivity`, `OutputField` (no default sensitivity), `ActionSpec`, `ActionContext`, `Action`, `ActionCatalog` + `SetActionCatalog` (aliases, duplicate names rejected), `PolicyEngine` + `PolicyDecision`/`DenyReason` (LLD 04 §4), `ReviewSink` + `NoReviewSink`, `Proposed`, `ActionExecutor`.
- `:app` `di/ActionsModule`: empty `@Multibinds Set<Action>`, catalog, allow-all gate, `NoReviewSink`, policy, executor. Nothing calls the executor yet.
- New test-only `:konsist` (Konsist 0.18.1, built for Kotlin 2.4.21): rule 1 feature files vs `konsist/konsist-baseline.txt` (two-way), rule 2 `:core:actions` purity, rule 3 no zero-argument system-clock calls in `src/main` outside domain. Runs in `./gradlew test`; no CI change.
- `architecture.md` A16 / ADR-13.
Tests added (passing): `PennyResultTest` (5), `PolicyEngineTest` (8, every kind × channel cell plus locked, confirmed and gate rows, written from the LLD table), `ActionExecutorTest` (7), `SetActionCatalogTest` (4), `ArchitectureTest` (3).
Verified: `./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug` green; `tools/check_tokens.sh` and `scripts/check-no-sample-data.sh` pass; no screenshot changed (P8-C1). Guard proof: a temporary `import app.pennypulse.core.data.budget.BudgetRepository` in `RecordsScreen.kt` failed `:konsist:test` with a message naming the file and import; the file was restored.
Decisions taken (and by whom): Udit said "execute" on the Phase 0 findings: baseline is **14** files, not the prompt's 13 (`AccountsStore.kt` was missed); `Channel` lives in `:core:domain` (LLD 03), not `:core:actions` as the prompt said, because the data layer will need it; rule 3 matches only zero-argument `now()` because `now(clock)` is the correct pattern; the ADR is numbered 13 because ADR-09..12 were already taken in Part A′.
Surprises: the system has no Java on PATH; Gradle runs with `JAVA_HOME` = Android Studio's JBR (as §5 says).
Not done: no commit (waiting for Udit). The prompt's "scratch branch" proof was done as a temporary edit on the working tree instead.
Next session should start by: P8b (Records behind ports and actions; `RecordsViewModel.kt` leaves the baseline).

### P8 part A (2026-11-17) — Records behind ports, delete through the executor, filter chips
Goal: Part A of `docs/prompts/P8-step1-complete.md`.
Done:
- `ActionContext.proposalId` → `confirmedBy: Confirmation?` (`Dialog`, `Proposal(id)`); `ActionContext.MANUAL`; `ActionExecutor.run<O>()` typed helper.
- Domain: `port.PeriodNavigator`, `port.RecordsReader`, `port.TransactionDeleter`; `budget.RecordsView` (was `RecordsData` in :core:data); `RecordFilter` + `RecordsModel.filtered()`.
- Data: the three repositories implement the ports; `AdapterEdge.adapterEdge {}` turns `ClosedPeriodException` / `RuleViolationException` / others into `PennyError` (S1-C5).
- Action `delete_transaction` (`records.DeleteTransactionAction`); the existing delete dialog passes `Confirmation.Dialog`.
- Records: VM uses `PeriodNavigator`, `RecordsReader`, `ActionExecutor`; `:feature:records` no longer depends on `:core:data`/`:core:database` (test scope only). `RecordsViewModel.kt` left the baseline (14 → 13). A failed delete's toast shows "Transaction not found" for NotFound, else only the title (previously the raw exception text).
- Chips All / Expense / Income in `PennyStatHeader`'s new `below` slot (`.fchips`, 11dp under the count line, 6dp gaps); filter kept in `SavedStateHandle`; empty lines "No income/expenses logged this period." in an `EmptyBox`.
- `ChoiceChip` (:core:ui): the 48dp touch target is now an overlay at least 48×48dp, so short labels ("All", 36dp) pass S-NF-3 without moving pixels. Its visible layout is unchanged (no other golden moved).
- Konsist rule 1 now also catches fully qualified `app.pennypulse.core.data.X` in code (RecordsScreen.kt had one that the import check missed).
- Comp: `.fchips` + `setRF` ported into `design/reference/Penny_Pulse.html`; `shoot.mjs` renders `records-expense` / `records-income`; Records, txn-sheet and delete-confirm targets re-rendered (other targets re-rendered with noise only and were restored).
Tests added (passing): `RecordFilterTest` (7), `DeleteTransactionActionTest` (4), policy Dialog/Proposal rows, VM `theFilterIsKeptAcrossPeriodsAndProcessDeath`, UI `chipsFilterTheDaysButNotTheSummary`, `anEmptyChipSaysSo`; goldens `records-filter-expense`, `records-filter-income-empty`; all Records goldens re-recorded for the chip row and compared with the comp (chip 31.5dp tall, "All" 36dp, gaps 6dp, 12dp under the count line, 13dp to the rule; only the app-wide ~1.5dp text-metric difference).
Surprises: `AddViewModelTest` failed twice in one full parallel run with "Dispatchers.Main is used concurrently with setting it" and passed on two reruns alone — a flaky test-setup race, not Part A.
Not done: device check of the chips; commit (Udit commits).
Next session should start by: P8 part B (Add page: `AccountReader`, `TransactionWriter`, `log_transaction`, `edit_transaction`).

### P8 part B (2026-11-17) — Add page behind ports and actions
Goal: Part B of `docs/prompts/P8-step1-complete.md`.
Done:
- Domain: `budget.TransactionDraft`, `SaveSummary`, `TxnEdit`, `TxnPrefill` moved from :core:data (unchanged); `accounts.Account` (id, name, type, icon, isArchived: the only fields any screen reads) and `accounts.AccountWithBalance` now wrap it instead of `AccountEntity`; `budget.TransactionProblem` (11 rule keys).
- Ports `TransactionWriter` (`saveTransaction`, `editTransaction` → `PennyResult`), `TransactionLookup` (`prefill`), `AccountReader` (`observeAccountsWithBalances`), implemented by TransactionRepository / AccountRepository.
- `TransactionRepository`: the 11 `require`/`check` messages are now `TransactionProblem` keys (logic untouched); `adapterEdge` turns an `IllegalArgument/StateException` carrying one of those keys into `Validation(transaction → key)`, anything else into `Unexpected`.
- Actions `log_transaction` (WRITE, lock-safe, transfers via mode TRANSFER) and `edit_transaction` (WRITE) in `records.TransactionActions`; Add's save and edit go through `ActionExecutor`; validation, shake and "· required" unchanged (AddRules in the VM).
- Add screen: `errorText(PennyError)` maps each key to exactly the words the repository used to throw (new `txn_*` strings); anything else shows the existing "That didn't save. Try again." (before: the raw exception message).
- `:feature:add` depends on `:core:actions`, not `:core:data`/`:core:database` (test scope only). Baseline 13 → 10: AddScreen, AddViewModel, and AccountsScreen (its only data import was `AccountWithBalance`, now domain).
Tests added (passing): `TransactionActionsTest` (7: specs and sensitivities, manual save, locked quick-add saves, locked edit refused, manual edit, spoken log goes to review and saves nothing), `TransactionRepositoryTest.thePortReturnsABrokenRuleAsItsKey` / `thePortSavesAndReturnsTheSummary`, `AddUiTest.aRefusedSaveShowsTodaysWords`. Account fixtures in Add and Accounts tests now build the domain `Account`.
Verified: `./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug` green, token and sample-data guards pass; no golden changed.
Not done: device check; commit (Udit commits).
Next session should start by: P8 part C (Budget: `BudgetBoardReader`, `BudgetWriter`, `set_budget`, `remove_limit`, `copy_budgets_from_last_month`, `set_income_split`, `get_budget_status`, `budget_pace`).

### P8 part C (2026-11-17) — Budget behind ports and actions
Goal: Part C of `docs/prompts/P8-step1-complete.md`.
Done:
- Domain `budget.BudgetViews`: `BoardView` (was `BoardData`) and `LimitSeed` moved from :core:data unchanged; `LimitKey`, `LimitChange`, `IncomeSplitChange` (action inputs); `BudgetProblem` (8 rule keys); `CLOSED_PERIOD` moved here from :core:data.
- Ports `BudgetBoardReader` (`observeBoard`, `limitSeed` → null when the category has gone) and `BudgetWriter` (`setLimit`, `clearLimit`, `copyPlanFromPrevious`, `setIncomeSplit` → `PennyResult`), implemented by `BudgetRepository` through `adapterEdge`; its existing methods and logic are unchanged except that the 8 `require`/`check` messages are now `BudgetProblem` keys.
- Actions (`core.actions.budget`): `set_budget`, `remove_limit`, `copy_budgets_from_last_month` (output `copied` PUBLIC), `set_income_split` (all WRITE, screens_all, not lock-safe); READ `get_budget_status` (period dates and per-category effective limit / spent / left PUBLIC, `expected_income` CORE) and `budget_pace` (period elapsed and per-category status and spent % PUBLIC), both reads_basic, one look at the board port; no screen calls the reads.
- Budget page: every write goes through `ActionExecutor` (MANUAL); `prepareCurrent`/previous/next through `PeriodNavigator`. A closed-period refusal still closes the open sheet. The "That didn't save. Try again." toast keeps its second line: nothing for a closed period, the rule code for a database rule, the old words for each `BudgetProblem` (new `budget_*` strings); an unexpected error now has no second line (before: the raw exception text). Opening the limit sheet for a category that has gone now does nothing (before: an uncaught exception).
- `:feature:budget` depends on `:core:actions`; `:core:data`/`:core:database` test scope only. Baseline 10 → 8 (BudgetScreen, BudgetViewModel).
Tests added (passing): `BudgetActionsTest` (10: specs, kinds, keys and sensitivities; each write reaches the writer; locked write refused; spoken limit goes to review and writes nothing; status figures; pace verdicts; unknown period NotFound), `BudgetRepositoryTest.thePortReturnsRefusalsAsErrors` / `thePortSavesALimitAndReturnsOk`, `BudgetViewModelTest.savingALimitWritesItThroughTheAction` / `aClosedPeriodRefusesTheWriteAndClosesTheSheet`, `BudgetUiTest.aRefusedWriteShowsTodaysWords`.
Verified: `./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug` green, token and sample-data guards pass; no golden changed.
Not done: device check; commit (Udit commits; part B is not committed yet either).
Next session should start by: P8 part D (Home: `HomeReader`, `StreakKeeper`; Home observes only).

### P8 parts D and E (2026-11-17) — Home, Accounts and Categories behind ports and actions
Goal: Parts D and E of `docs/prompts/P8-step1-complete.md` (run together at Udit's request).
Done (D, Home):
- Domain `budget.HomeView` (was `HomeData`) and `ReminderInfo` moved from :core:data unchanged.
- Ports `HomeReader` (`observe`, HomeRepository) and `StreakKeeper` (`rollover`, StreakService; housekeeping, not an action, Phase 0 point 3). Home's `prepareCurrent` goes through `PeriodNavigator`. Home has no writes and no actions.
- `:feature:home` no longer depends on `:core:data`/`:core:database` at all.
Done (E, Accounts and Categories):
- Domain: `accounts.AccountDraft`; `accounts.AccountProblem` (7 keys); `result.KeyedProblem` with `InvalidInputException` / `InvalidStateException` (subclasses of the same `IllegalArgument/StateException` as before, same English message, plus a key and arguments). `AccountRules` and `AccountRepository` throw these instead of `require`/`check`; logic unchanged. `adapterEdge` turns a `KeyedProblem` into `Validation(field → key, "field.N" → argument N)`.
- Port `AccountWriter` (`saveAccount`, `archive`, `restore`, `delete` → `PennyResult`), implemented by AccountRepository. `CategoryRepository` split into `CategoryReader` (`observe`, `get`, `transactionCount`) and `CategoryWriter` (create, update, archive, restore, merge, hardDelete); `CategoryRepository` is now both and is no longer bound in Hilt, so screens can only read categories. `AddViewModel` takes `CategoryReader`.
- Actions: `create_account`, `update_account` (id PUBLIC; balance correction stays inside update, Phase 0 point 2), `archive_account`, `restore_account` (WRITE), `delete_account` (DESTRUCTIVE), `list_accounts` (READ: names and balances CORE), `get_balance` (READ, reads_basic, CORE); `create_category`, `rename_category` (the edit dialog's save), `archive_category`, `restore_category` (WRITE), `delete_category`, `merge_categories` (DESTRUCTIVE), `list_categories` (READ). Category actions return the repository's own `CategoryOutcome` / `MergeOutcome` as Ok, so warnings and rejections show exactly as before.
- Accounts: `AccountsStore` removed; the VM reads `AccountReader` and writes through the executor. A refusal keeps the form; each `AccountProblem` shows the repository's old words with its argument (new `account_*` strings, `AccountForm.errorArgs`, saved across process death); an unexpected error shows the existing "Could not update this account. Please try again." (before: the raw exception text).
- Categories: the VM reads `CategoryReader` and writes through the executor.
- **Deletes and confirmation (for Udit):** account delete and category delete have no confirm dialog today; the edit dialog's own Delete button is passed as `Confirmation.Dialog` (no new dialog: least friction, S1-C1). Merge's sheet is its confirmation. Category delete only works on a never-used category (ADR-03); account delete only with no transactions.
- `:feature:accounts` and `:feature:categories` depend on `:core:actions`. Baseline 8 → 4 (HomeScreen, HomeViewModel, AccountsStore, AccountsViewModel): only Analysis and Settings remain.
Tests added (passing): `AccountActionsTest` (7), `CategoryActionsTest` (5), `AccountRepositoryTest.thePortReturnsRefusalsAsKeyedErrors` / `thePortCreatesAndReturnsTheId`, `AccountsViewModelTest.anUnexpectedFailureSaysCouldNotUpdate` (the VM tests now use fake ports with the real actions; the name-taken and in-use tests assert the key and argument), `AccountsUiTest.aRefusedWriteShowsTodaysWords`. Categories VM tests unchanged except construction.
Verified: `./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug` green, token and sample-data guards pass; no golden changed.
Not done: device check; commit (Udit commits; parts B and C are not committed yet either).
Next session should start by: P8 part F (Settings and Analysis; the baseline becomes empty and the rule loses its baseline).

### P8 part F (2026-11-17) — Settings and Analysis behind ports and actions; the baseline is gone
Goal: Part F of `docs/prompts/P8-step1-complete.md`.
Done (Analysis):
- Domain `analysis.AnalysisView` (was `AnalysisData`) moved unchanged; port `AnalysisReader` (AnalysisRepository); the VM uses it and `PeriodNavigator`. Observes only.
Done (Settings):
- Domain `settings.Profile` (the nine fields the screen shows) replaces `ProfileEntity` in the screen and VM; `Preference` (Theme, DisplayName, MonthlyIncome, Intention, QuietHours, ReminderAt); `SettingsProblem` (5 keys); `ExportFormat`.
- Ports `ProfileReader`, `ProfileWriter` (SettingsRepository; `profile` now emits the domain `Profile`, which :app's reminder code also reads), `ThemePreference` (ThemeStore), `SalaryDateChanger` (SalaryDateService), `DataExporter` (core.data DataExporter), `DataEraser` (new `AppDataEraser` in :app: Drive, then the database, then lock and backup preferences, the same sequence moved out of the VM).
- Actions `set_preference` (WRITE; a reminder time also arms or cancels the notification, so chat can't leave them out of step), `change_salary_date` (WRITE), `export_data` (READ, file CORE), `delete_all_data` (DESTRUCTIVE; the typed DELETE sheet is the confirmation).
- Settings screen: `onUpdate` now takes a `Preference` instead of a `ProfileEntity` transform; the theme grid also goes through `set_preference`. Errors keep their words: quiet-hour pair, the three salary-date rules and "Type DELETE to confirm" map to the same text (new `settings_*` strings); everything else shows the existing "Could not save" (now a resource; before: the raw exception text when there was one, e.g. a bad time in the quiet-hours field or a Drive network error).
- **Baseline empty, file deleted.** Konsist rule 1 is now "no feature file imports or fully-qualifies core.data / core.database", with no baseline and no two-way check; `konsist/build.gradle.kts` no longer passes a baseline. CLAUDE.md and architecture.md updated. No feature module depends on `:core:data`/`:core:database` outside test scope.
Tests added (passing): `SettingsActionsTest` (5: specs, theme vs profile routing, reminder armed only on a successful save, salary and export, delete-all asks first even from chat), `SettingsRepositoryTest.thePortsReturnRefusalsAsKeysAndSavesShowOnTheProfile`, `SettingsUiTest.aRefusedWriteShowsTodaysWords`.
Verified: `./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug` green, token and sample-data guards pass; no golden changed.
Not done: device check; commit (Udit commits; parts B-E are not committed yet either).
Next session should start by: P8 part G (read actions for chat and the catalogue-wide test).

### P8 part G (2026-11-17) — read actions for chat and the catalogue-wide rules
Goal: Part G of `docs/prompts/P8-step1-complete.md`. No screen changes; no screen calls these actions (S1-C2).
Done:
- `core.actions.analysis.AnalysisReads` over `AnalysisReader` (one look each; conclusions computed in the action, LLD 04 §5): `get_spending(periodId, category?)` (category by id or name, any case; PUBLIC), `get_income(periodId)` (total and per category, CORE), `top_categories(periodId, n 1-20)` (name, amount, share in hundredths; PUBLIC), `compare_months(periodA, periodB, category?)` (both amounts, change, change in tenths of a percent or null with no base, trend UP/DOWN/SAME; PUBLIC), `savings_this_month(periodId)` (income minus spending CORE, share of income kept PUBLIC, null with no income). Transfers never count (the Analysis port already leaves them out).
- `search_transactions(text, periodId?)` over `RecordsReader` (+ `PeriodNavigator.prepareCurrent` when no period is given, the same housekeeping every screen runs on open): matches note, category or either account, any case; a transfer appears once; id/date/direction/amount/category PUBLIC, note NOTE, account CORE. Blank text is refused.
- All six are READ, `reads_basic`, not lock-safe; provided `@IntoSet` in :app. The catalogue now has 33 actions.
- `CatalogueTest` (LLD 04 §7), written from the policy table: the step-1 catalogue is exactly LLD 04 §5 plus the approved additions; every action has a step-1 feature key and named output fields; key money figures are CORE and notes NOTE; no action name suggests moving money or sending anything; every WRITE from VOICE, CHAT or AGENT returns ToReview through the executor and reaches the review sink; every DESTRUCTIVE asks on every channel and is not offered to SMS/IMPORT; while locked only `log_transaction` runs. Ports are dynamic proxies that fail if touched, proving the rules are decided before anything runs.
- Konsist rule 4: every `Action` class in :core:actions must be provided in `ActionsModule` and constructed in `CatalogueTest`, so the catalogue rules cannot silently miss a new action.
Tests added (passing): `AnalysisReadsTest` (8), `SearchTransactionsActionTest` (4), `CatalogueTest` (7), `ArchitectureTest.everyActionIsProvidedAndCoveredByTheCatalogueTest`.
Verified: `./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug` green, token and sample-data guards pass; no golden changed.
Not done: commit (Udit commits; parts B-G are not committed yet).
Next session should start by: P8 part H (Lilac theme).

### P8 part H (2026-11-17) — Lilac, the fifth theme
Goal: Part H of `docs/prompts/P8-step1-complete.md`.
Done:
- `ThemeId.LILAC` ("lilac"); `PennyPalettes.lilac` from THEME.md §2.1 and `:root[data-theme="lilac"]` in design/Penny_Pulse_Themes.html (core, status, charts c1-c4, donut d1-d9, heat h1-h5, grid, axis, shadow). Headings use Instrument Sans (THEME.md §3). No AI tokens (S1-C8). The default theme stays Midnight (THEME.md §1 proposes Lilac as default: not approved, so not changed).
- **THEME.md against the HTML: no mismatch.** Every Lilac value in THEME.md §2.1 equals the comp's block, and the vault's `Penny_Pulse_App_Themes.html` block is byte-identical to the repo's `design/Penny_Pulse_Themes.html`.
- Settings → Appearance shows five cards in the comp's two-column grid (the fifth alone on the left, as CSS grid places it). The card's second square is a new picker-only `PennyColors.swatch`: the surface for the first four themes, lilac `#E7D6FB` for Lilac, matching the comp's `THEMES[].s`.
- design/reference/Penny_Pulse.html: the Lilac block ported verbatim and the THEMES entry added; `design/tools/shoot.mjs` renders five themes (optional theme filter); 54 Lilac targets under `design/reference/html/lilac/`, the other four themes untouched.
- Lilac goldens next to every Royal one (home, records, sheet-txn, delete-confirm, add, logger add/errors/edit, account picker, budget, budget-upcoming, set-limit, categories, accounts) plus Analysis (five panes and empty), Settings and the lock screen: 22 new goldens. Changed: `settings.png` and `sheet-msd.png` (the grid now has five cards). No other golden changed.
- Pixel review against the Lilac targets (tools/pixel_sbs.py; Pillow in a scratch venv): home, records, budget, add, settings, lock, categories, accounts, analysis. Colours, hairlines, chip and pill fills, donut and bar ramps match; layouts are identical to the other themes. Remaining differences are the existing deliberate ones, the same in every theme (Home's ⋮ menu, Budget's Buckets card, the lock screen's ✓ key, fixture data instead of sample data). The picker swatch was the one Lilac difference and is fixed.
- `ThemeContrastTest` (THEME.md §9/§10): muted on bg and surf, ink on bg, onAccent on accent ≥ 4.5:1 for every theme. Lilac's lowest pair is 6.46:1. **Parchment's onAccent on accent is 4.29:1** (vault values), held at 3.0 in the test and listed for Udit below.

### P9 parts A and B (2026-11-17) — frozen formats; signed config format and signer (run together at Udit's request)
- Part A: backup decryption dispatches on the magic number (`BackupCrypto` registry; unknown magic -> `UnknownBackupFormatException`, key `backup_format_unknown`); golden fixture `core/backup/src/test/resources/fixtures/backup-v1.ppb` (extension is `.ppb`, not `.ppbk`) restored by `goldenV1Backup_alwaysRestores`; `FeatureKeys` (14 keys) in `:core:domain` (not `:core:actions`, so config and actions share it; Udit approved); `docs/formats/feature-keys.txt` and `action-names.txt` (33 names) locked by `FeatureKeysTest` and `CatalogueTest.everyFrozenActionNameStillResolves`; new pure module `:core:formats` with the workflow and visual formats (limits count "Other" inside the total; BAR_LINE unit per series) and 17 tests; `docs/formats/README.md` and `backup.md`.
- Part B: `ConfigEnvelope`, `ConfigPayload`, `ConfigVerifier` (ECDSA P-256/SHA-256, per-section validation, 10 tests) in `:core:formats`, which depends on `:core:domain` for `PennyResult` (approved); `:tools:configsigner` (keygen, sign, verify; keygen refuses any folder inside a git repository; 3 tests); `config/source/test.json` and `prod.json` (configVersion 1, every key `["free"]`); `.gitignore` blocks `*.key` and `*.pem`; `docs/formats/config.md`.
- Not committed (Udit commits). ktlintCheck, detekt, Konsist and the module tests are green.
- Needs the JDK from Android Studio: `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`.


### P9 part C (2026-11-17) — signed config downloaded, cached and read by the feature gate
- Keys: `dev-1` (debug builds pin it) and `prod-1` (release pins it), public halves in `core/config/src/{debug,release}/.../PinnedKeys.kt`. Private keys are in `~/.pennypulse/keys/` only. Release does not accept the dev key; no key trust comes from downloaded config.
- New Android module `:core:config`: `ConfigCache` (current.json + previous.json, atomic rename, signed envelope stored so every read is verified again), `ConfigState` (DataStore: highest accepted version, ETag, last check), `ConfigRepository` (newest valid of cache, previous and bundled; channel and strictly-newer checks), `ConfigRefresher` + `HttpsConfigHttp` (If-None-Match, HTTPS only, 256 KB cap), `ConfigRefreshWorker` (6 h, network required; server or network failure retries up to 3 times with backoff; a rejected file does not retry), `ConfigScheduler` (also one run at start when the last check is 6 h old), `ConfigFeatureGate` (replaces `FeatureGate { true }` in `ActionsModule`).
- Bundled copies are signed by the tool and verified like a download: `app/src/debug/assets/config/bundled.json` (test, dev-1) and `app/src/release/assets/config/bundled.json` (prod, prod-1). Split by build type instead of `src/main` because the two builds pin different keys.
- Debug URL `https://pennypulse.co.in/config/v1/test.json`, release `.../prod.json` (BuildConfig). Nothing is published there yet.
- 27 tests in `:core:config` (plain JVM; no `work-testing` in the catalog and no new dependencies, so the worker is a thin shell over the tested `ConfigRefresher`).
- Green: ktlintCheck, detekt, test (Konsist included), assembleDebug, assembleRelease.
- End-to-end proof (debug build, API 37 emulator, 2026-11-17): signed `test.json` v2 (kill switch on the unused key `learn`) published to `penny-pulse-site` -> fresh install logged `config applied v=2` (version only, no payload); then v3 (no kill switch) published -> fresh install logged `config applied v=3`; no crash. A restart within 6 h did not re-fetch. A forced WorkManager run before its schedule is refused by WorkManager, so a true v2->v3 update without clearing data takes 6 h; v1(bundled)->v3 was shown instead.
- Bug found by the proof and fixed: the start-up run and the periodic run overlapped and both applied v2. `ConfigRepository.accept` is now serialised by a Mutex (`twoRunsDeliveringTheSameFileAtOnceApplyItOnlyOnce`).
- PP-D76 changes from the revised prompt were applied in part D (below).

### P9 part D (2026-11-17) — Steps 2 and 3 complete
- PP-D76 applied: `config/source/prod.json` enables only `screens_all` and `reads_basic` (every other key absent, so the gate says no); `test.json` keeps all 14 keys free; new `config/source/example.json` (placeholder campaigns and content, never signed or published); new `internal` build type for testers (signed like release, test channel, pins `dev-1` and `prod-1`; trust fixed at build time) in `:app` and `:core:config`, with its own bundled test copy. The release bundled copy was re-signed from the narrowed prod.json with `prod-1` and verified.
- New tests: `ConfigSourceFilesTest` (what each source file may contain), `BundledConfigTest` (shipped copies verify against the pinned key). The verifier, cache and gate tests were written from LLD 05 and the prompt's lists, not from the code.
- Docs: `docs/formats/config.md` (source files, build types and trust, the exact publishing steps, rollback, public keys), `docs/formats/README.md`, `architecture.md` ADR-14 (signed config) and ADR-15 (frozen formats).
- Checks green: `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleRelease assembleInternal`; 1,093 tests, 0 failures, 0 skipped; `tools/check_tokens.sh` and `scripts/check-no-sample-data.sh` pass. No key file anywhere in the repo.
- Nothing on screen changed (no golden touched).

**P9 — Steps 2 and 3 complete.**

Frozen formats:

| Format | Version | Locked by |
| --- | --- | --- |
| Backup file | v1 (`PPB1`, `.ppb`) | `goldenV1Backup_alwaysRestores`, `BackupCryptoTest` |
| Feature keys | 14 (LLD 05 §3) | `FeatureKeysTest` |
| Action names | 33 | `CatalogueTest.everyFrozenActionNameStillResolves` |
| Workflow file | v1 | `WorkflowFormatTest` |
| Visual spec | v1 | `VisualFormatTest` |
| Signed config | schema 1 | `ConfigVerifierTest`, `ConfigSourceFilesTest`, `:core:config` tests |

Public keys: `dev-1` and `prod-1` (full values in `docs/formats/config.md`). Private keys are in `~/.pennypulse/keys/` only.

Design corrections for Udit (Claude Code does not edit the vault):
1. LLD 05 §5, FC-30 and the Signed Remote Config note say Ed25519; the build uses ECDSA P-256 / SHA-256 (Ed25519 is built into Android only from API 33; minSdk is 26).
2. LLD 05 §3 says the keys live in `:core:domain` (done); the P9 prompt's earlier draft said `:core:actions`.
3. LLD 11 §3 does not say whether "the rest as Other" counts inside the cap: built as inside (HBAR 8, DONUT 7); it also does not define `unit`, `link`, series roles; BAR_LINE needs the unit on each series (done).
4. LLD 08 §4 example uses a `bar` visual kind; the kinds are HBAR and VBAR.
5. LLD 05's config payload lists a `campaigns` section that the prompt omitted; it is carried like the other later sections.
6. LLD 16 §2 describes backup v2 (`PPBK`, Argon2id, recovery code); only the v1 registry exists, v2 waits for PP-Q44 and should be built before public launch.

What is next: step 4 (see the build order in the vault). Not yet checked on the physical phone; the end-to-end proof ran on the API 37 emulator.

### P10 part 0 (2026-11-18) — step 4 plan answered (PP-D78)
Udit's answers: the toast keeps its title and a rule's text replaces only its second line (tap = "Why this?"), otherwise the limit/streak line stays; `:core:rules` stays pure Kotlin, its Hilt bindings live in `:app`; the "After you log" settings live in the theme DataStore (not in backup); the toast stays at 2.8 s; the mistake check runs before saving; no "savings so far" insight, no `BatchSaved`/`ThresholdCrossed` events yet; warn at 80 % and 100 % only when a save crosses the line (thresholds from config); the streak uses the created date. The six S4-C7 tables are approved.

### P10 part A (2026-11-18) — events, stats and the mistake check
- A1 `DomainEventBus` (SharedFlow, buffer 64, no replay; `publish` suspends instead of dropping) with `TransactionSaved` / `TransactionDeleted` in `:core:domain` (`domain/event`). `TransactionRepository` publishes after `serializedTransaction` returns, so a rollback or a replayed id says nothing. Save, edit, date change and delete all publish; a transfer is one event for its "from" leg. `TransactionDraft` and `TxnEdit` gained `channel` (set by `log_transaction` / `edit_transaction` from the action context) and `mistakeSuppressions`. Tests: `TransactionEventsTest`, `TransactionActionsTest`.
- A2 Room v3: `keyword_category_stat` (PK keyword+category, index category_id), `keyword_amount_stat`, `category_amount_stat`, `mistake_suppression` (unique pattern_key), `content_shown` (index last_shown_at), `threshold_crossing` (PK category+period+threshold). `MIGRATION_2_3` uses Room's exported DDL verbatim (`schemas/3.json`); `Migration2To3Test`; harness now expects 25 tables. The rule tables are not in `PortedSchema`, so backup, export and restore leave them out; restore empties them and rebuilds the stats; "delete all data" clears all six.
- A3 `StatsUpdater` (`:core:rules`): recency-weighted median and median absolute deviation, 90-day half-life in whole numbers (`RobustStats`). A new expense refreshes its category and its note's keywords. An edit or delete rebuilds everything, and so does app start. It is idempotent. Merged categories count as their target.
- A4 `NoteTokenizer`: lower-case, splits on whitespace/punctuation, keeps any script (Devanagari marks stay in the word), extracts quantities ("5 eggs", "2kg", "1.5 l"), no word lists.
- A5 `MistakeCheck : PreSaveCheck`: checks A-D, scorer (A, B, D strong; C medium), suppression lookup, one combined fix. Thresholds come from `limits.mistakeCheck` (`ConfigRuleLimits`, falling back to the defaults field by field). Table-driven tests include the eggs example and the 2,400-for-240 lunch. A run takes well under 50 ms.
- A6 Logger: on Save of an expense (or an edit whose amount or category changed), if the gate allows `mistake_check` and the setting is on, the check runs. A suggestion opens "Check before saving" (`PennyDialog`, category icon, sentence, two pick rows with the fix chosen first, Save, and the comp's "turn this off" line). "It's right" stores the pattern in the save's own transaction. Any check failure just saves.
- A7 `AddViewModelTest`: the dialog opens and nothing is written, a normal amount never sees it, the fix saves ₹240, "It's right" saves as it is and isn't asked again, the gate key and the setting switch it off, and an edit is rechecked only when the amount changes.
- New module `:core:rules` (pure Kotlin, domain only; `RulesBoundaryTest`); `:app` `RulesModule` provides the bus, `StatsUpdater`, `PreSaveCheck`, `RuleLimits`, `RuleStatsRebuilder`.
- Checks: ktlintCheck, detekt, assembleDebug, check_tokens.sh, check-no-sample-data.sh green; verifyRoborazziDebug green against baselines recorded from the previous commit (no screen changed). On this Windows machine, 11 tests fail identically on the untouched commit (DataStore rename and SQLite short-path errors in `:core:config`, `:core:backup`, `ThemeStoreTest`; Konsist's `/` path scopes find no files). Konsist's rules were checked by hand for the new code. `BackupCoordinatorTest`'s new rebuild assertion sits in one of those Windows-failing restore tests, so it still needs a Mac run.

Design corrections for Udit (step 4, so far):
1. LLD 02 §4 types `last_seen_at`, `created_at` and `last_shown_at` as LONG; built as ISO TEXT like every other timestamp in the schema.
2. Mistake Check.md names the tables in plural (`keyword_category_stats`…); built singular, as in LLD 06 and P10.
3. The scorer says weak D never flags alone, but with no note D is the only check, so the "2,400 lunch" case could never fire. D is built as strong, and it fires only when the amount is at least 5× usual *and* ÷10 or ÷100 lands on the usual amount, so it always carries the comp's one-tap "extra zero" fix.
4. Mistake Check.md still lists "Manual save | Post-log card" and puts the check first in the post-log order; LLD 06 / PP-D67 / S4-C1 (pre-save dialog) were followed.
5. The comp's dialog footer says "Settings → Capture & more"; built as "Settings → After you log" (S4-C8).

P10 next part: B (done, see below)

### P10 part B (2026-11-18) — post-log slot, budget warning, pulse
- B1 (`:core:rules`): `PostLogRule` (priority, featureKey, `evaluate`), `PostLogContext` (the saved event, today, session), `PostLogCard` (Warning, Quote, Insight: data, not text), `PostLogSlot` (rules ordered by priority, first card wins, a rule the gate refuses or that throws is skipped, and only a new, manual, same-day, non-transfer save is eligible, S4-C9), `PostLogCoordinator` (listens on the bus, handles each save once, keeps the latest outcome in a StateFlow so the logger can ask before or after it is ready), `SessionTracker` (a session ends after 30 minutes in the background; the quote-once-per-session flag lives here for Part C). `:app` `RulesModule` is now an abstract module with `@Multibinds`, so a new rule is one `@Provides @IntoSet`; `SessionLifecycle` feeds the tracker from the process lifecycle.
- B2 `BudgetThresholdRule` (priority 10): fires only when this save CROSSES a threshold (before < t <= after, compared as exact whole-number products, no rounding). The limit is limit + carried in, the same figure the toast's "left" uses. Each crossing is claimed in `threshold_crossing` (one atomic insert-or-ignore), so a limit changed mid-period cannot make it fire twice; a save that crosses 80 and 100 together shows 100 and remembers both. Thresholds come from `limits.budgetWarning.thresholds` (default 80 and 100; one to five whole percentages, anything else keeps the default). New ports in `:core:domain`: `PostLogReader`, `ThresholdMemory`, `BudgetWarningLimits`; `PostLogRepository` in `:core:data` implements the first two. Tests: crossing, landing exactly on the line, just under, already over, 100 after 80, both at once, never twice, limit raised, limit lowered, no limit, income, config thresholds.
- B3 Pulse (`:core:ui` `Toast.kt`): a thin heartbeat line sweeps along the toast's bottom edge for 500 ms and one light haptic fires; a new save replaces the toast, so the running sweep is cancelled and never queued. Reduce motion (Android "Remove animations") keeps the haptic and the static check mark and drops the line (Post-Log Reward note). Golden `toast-pulse.png` shows the line mid-sweep; `top-bar-and-toast.png` is unchanged.
- B4 Toast: the title stays; a rule's text replaces only the second line; tapping the toast swaps in the one-sentence reason (`ToastController.explain`); with no card the second line (account, limit left, streak) stays. Every new, same-day, non-transfer save pulses; edits, backfilled dates and transfers do not. Warning wording: "Food now 82% used"; reason: "This save took Food past 80% of its limit for the month." The logger asks the slot for its card off the save, so the sheet is free at once and the toast waits at most 400 ms for it.
- Checks: ktlintCheck, detekt, verifyRoborazziDebug, assembleDebug, check_tokens.sh and check-no-sample-data.sh are green. The same 11 Windows-only test failures as part A remain (DataStore rename and SQLite short-path errors in `:core:config`, `:core:backup`, `ThemeStoreTest`, and Konsist finding no files); they fail identically on the untouched commit. All new tests pass (rules 49, toast 3, repository 3, config 3, `AddViewModelTest` 28).

Design corrections and notes for Udit (step 4, part B):
1. LLD 06 §2 gives `PostLogContext` a `locked` flag; the P10 event has no `lockedAtSave`. Manual saves are never locked, and every other channel (widget, SMS, voice…) gets no line at all, so nothing can reveal a budget on a locked quick-add. Revisit when quick-add and SMS arrive.
2. THEME §6 and LLD 06 §7 say "every save gets the pulse"; S4-C9 excludes edits, backfills and transfers. Built per S4-C9.
3. THEME §6 says the toast lasts 2.6 s; the code and your answer say 2.8 s (already settled).
4. The comp shows no "tap for why" cue, so none was added; the reason appears only on tap. Say if you want a visible hint.
5. The pulse is drawn along the bottom edge, 1.5 dp at 55 % opacity, because THEME gives no geometry. Tune on the phone.
6. Known edge: if two saves land within milliseconds, the later one's spend can be included in the earlier one's evaluation. The crossing is still claimed once, but it could be worded under the earlier save.

P10 next part: C (done, see below)

### P10 part C (2026-11-18) — quotes, insights, content, settings (not committed, at Udit's request)
- C1 Content format v1 (`docs/formats/content.md`): `ContentItem` and the ports (`ContentSource`, `ContentLanguage`, `ContentHistory`) in `:core:domain`; `ContentParser` in `:core:formats` (a bad item or section is skipped, never thrown; a quote needs a tone and a source; future types such as `lesson` and `ad` are ignored); `ContentRepository` in `:core:config` (the signed section, per type the bundled copy when it has nothing). Bundled copy: `app/src/main/assets/content/bundled.json`. Seed: the Franklin quote (The Way to Wealth, 1758; `small_leaks`, cautionary) plus 12 original "Penny Pulse" quotes and 10 insight wordings, all English. `ConfigSourceFilesTest` keeps both source files and the bundled copy identical and the seed to exactly that.
- C2 `SpecificQuoteRule` (priority 20, key `quotes`): situations top to bottom: essential (bucket NEEDS or flexibility 1; unknown category counts as essential), budget already past the first warning line, big purchase (> 3× the category's median, needs 5 entries), 3+ small entries in a category in 7 days, income, streak milestone (7, 14, 30, 60, 100, 200, 365). Investing is left out (transfers get nothing) and the default never fills the slot. A used-up situation falls to the next. Guardrails: one quote per session, never cautionary on an essential category or after a cautionary one, "Encouraging only" keeps encouraging and celebratory lines, "Off" shows none. Rotation: least recently shown, no repeat in 30 days (`content_shown`), ties broken by a mixed hash of id and date. Language: the phone's, else English.
- C3 `InsightRule` (priority 30, key `insights`) over six `InsightSource` classes, each `@IntoSet`: budget pace (80), vs same point last month (75), firsts (70), repetition (60 + count), streak (60), no-spend days (40, from days the user confirmed, not unlogged days). Best score wins; ties follow the catalogue order, so pace wins. Wording comes from `insight_text` with `{placeholders}` filled on the phone; a winner with no usable wording gives way to the next. Not built: "savings so far" (PP-D78) and "tapping an insight opens Records" (needs navigation; not in the P10 list).
- C4 "Why this?": every quote and insight carries a `PostLogWhy` (which rule, with its figures); the toast's tap shows it in one sentence ("Shown because you have logged 3 small Food entries in the last 7 days."). Tested for every reason.
- C5 Settings → "After you log", three rows only: Check unusual amounts (switch), Quotes (a small picker: On / Encouraging only / Off), Insights (switch). Stored in the theme's preferences file through `set_preference` (`Preference.AfterLog`), so no new action and the catalogue is unchanged; not in the backup. Goldens: `settings-after-log.png`, `dialog-quotes.png`; the existing `settings.png` is unchanged (the group sits below the fold).
- C6 Config source files: `mistake_check`, `quotes`, `insights` added to `prod.json` (and already in `test.json`), `limits` (`mistakeCheck`, `budgetWarning`, `quotes`, `insights`, equal to the code defaults and locked by a test) and the `content` section added to both, **configVersion 1 → 2 in both**. `ConfigSourceFilesTest` was updated: prod now enables the always-on keys plus these three.
- **Udit still has to** (I did not touch keys or sign, per S4-C6): sign and publish `test.json` (`dev-1`) and `prod.json` (`prod-1`) with the steps in `docs/formats/config.md`; then re-sign the three bundled copies (`app/src/{debug,internal,release}/assets/config/bundled.json`) from the new sources and rebuild. Until the release bundle is re-signed and prod v2 is published, a release build keeps `mistake_check`, `quotes` and `insights` off (the gate says no), and `BundledConfigTest` still checks the old v1 copies. The app's own content copy does not need signing.
- Checks: ktlintCheck, detekt, verifyRoborazziDebug, assembleDebug green. The same 11 Windows-only failures as before (DataStore rename and SQLite short-path errors in `:core:config`, `:core:backup`, `ThemeStoreTest`; Konsist finding no files); Konsist's rules were checked by hand for the new code. New tests: content parser 7, source files and seed 9, limits 4, content repository 6, quote rule 22, insight rule 9 + sources 10, rotation and wording 3, history repositories 6, after-log store 2, settings 3 new (12 in the class), why sentences 4, `set_preference` 1.
- Fixed a race in my own part A test (`anEditIsCheckedOnlyWhenTheAmountOrCategoryChanges`): it could read the previous edit's state before the next one finished opening, which showed up under load.

Design corrections and notes for Udit (step 4, part C):
1. LLD 18 §1 types `tags` as a flat list; built as `{situation: [...], tone}` so the tone can be validated. Say if you prefer the flat list.
2. Quote Engine.md lists "Essential or sensitive" as a situation that gives "encouraging or none"; built as a guard on every situation plus its own encouraging lines, so a rent entry can still get an encouraging quote and never a cautionary one.
3. "Budget crossed" as a quote situation can only be a state (already past 80 %), because the crossing itself wins the slot as the warning; built as the state.
4. "Small discretionary" and "usual" are not defined anywhere: small = at most 150 % of the category's median, usual = its median once it has 5 entries; both are in `limits.quotes`.
5. Savings-so-far insight and a Records link are left out (see C3). "Encouraging at least as frequent as cautionary" is only guaranteed by "never two cautionary in a row".
6. Settings → Quotes is a small picker dialog, not a three-way control, so nothing is added to the comp's row style; the comp shows only the mistake-check switch (under "Capture & more"), the group name and the other two rows come from S4-C8.

P10 next part: D (done, see below)

### P10 part D (2026-11-18) — verify and document — **Step 4 complete**
- Spec tests (written from LLD 06 and the prompt, already in place from parts A–C and re-read against the spec): slot order and first match wins (`PostLogSlotTest`), quote once per session and a new session allows another (`SpecificQuoteRuleTest`), crossing memory (`BudgetThresholdRuleTest`: never twice, limit raised/lowered), mistake-check thresholds and suppression (`MistakeCheckTest`: table, eggs example, "It's right" suppresses only that pattern, config thresholds, under 50 ms), quote guardrails (essential never cautionary, never two cautionary in a row, 30-day no repeat, Encouraging only, Off). No gaps found, so no duplicate tests were added.
- Screenshot tests added: `check-dialog.png` plus `-daylight`, `-parchment`, `-royal`, `-lilac` (the dialog over the logger, a usual ₹240 lunch typed as ₹2,400) in `:feature:add`; `toast-cards.png` (warning, quote and insight in the toast's second line) in `:core:ui`. No existing golden changed.
- Fixed a flaky teardown in `AddViewModelTest`: `Dispatchers.Main` was swapped per test while the previous test's ViewModel could still read it ("used concurrently with setting it"); it is now set once per class.
- Checks: ktlintCheck, detekt, verifyRoborazziDebug, assembleDebug, `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh` green. `test`: only the known Windows-only failures remain (DataStore rename and SQLite short-path errors in `:core:config`, `:core:backup`, `:core:data` `ThemeStoreTest`; Konsist finding no files); nothing new.

Rules (step 4):

| Rule | When | Priority | Feature key | Config |
|---|---|---|---|---|
| `MistakeCheck` (pre-save, `PreSaveCheck`) | before a manual save; amount/category looks wrong | n/a | `mistake_check` | `limits.mistakeCheck` |
| `BudgetThresholdRule` | this save crosses 80 % or 100 % | 10 | (always on) | `limits.budgetWarning` |
| `SpecificQuoteRule` | situation matches, once per session | 20 | `quotes` | `limits.quotes`, `content` |
| `InsightRule` (6 sources) | best usefulness score | 30 | `insights` | `limits.insights`, `content` |

Config versions: source files `test.json` and `prod.json` are at configVersion 2 (from 1). **Not yet signed or published** (S4-C6, Udit): publish `dev-1` and `prod-1`, then re-sign the three bundled copies and rebuild. Until then a release build keeps `mistake_check`, `quotes` and `insights` off.

Design corrections for Udit: see the lists under parts A, B and C above; part D adds none.

P10 next part: none (step 4 complete)

### P11 part 0 (2026-11-18) — step 5 plan answered by Udit
Udit approved LLD 07 and the step-5 parts of LLD 11 (proposals, Room v3 → v4, a separate `chat.db`), and chose: a static CFO figure in the composer slot (no Rive yet), Send keeps the message and adds a "answers arrive later" note, all nine chart renderers, chat reached from Home's menu. He also asked for: multi-colour charts instead of single-hue ramps, a "% of each limit spent" chart, and a Settings choice for the chat background (see-through over the last page by default, or solid). Order: charts first.

### P11 part 0b (2026-11-18) — vibrant charts and "Budget used"
- The donut / chart ramps `d1`–`d9` in all five themes are now eight distinct, theme-tuned hues plus a grey "Other" (was nine shades of one colour, so the donut read as one disk). Analysis goldens re-recorded; Daylight and Royal expense-overview goldens added.
- Analysis → Expense overview gains a **Budget used** card: each limited category as the share of its OWN limit spent (carried-in money counts, as on the Budget page), most used first, the Budget page's green-to-red ramp, the figure green under 80 %, yellow from 80 %, red at 100 % and over, "₹X over the limit" when past it. Categories without a limit are left out (a percentage needs a limit). `BudgetUsage` in `:core:domain` (pure), tests `BudgetUsageTest`.

### P11 part A (2026-11-18) — proposals, Room v4, re-entrant gate
- `:core:domain` `review`: `ProposedEntry`, `ProposalBatch`, field flags, review reasons, learned preferences, the ports (`ProposalStore`, `LearnedPreferences`, `ReviewMarks`, `AtomicWrites`, `ReviewFacts`, `SuspiciousAmount`) and `ProposalValidator` (LLD 07 §3: never invents a value; empty + flagged; new-category rows; archived account emptied; future date → today; mistake check; duplicate in the last 3 days; budget preview from 80 % counting earlier rows of the same batch; 15 rows per batch).
- `:core:actions` `review`: `ProposalIntake` is now the executor's `ReviewSink` (replaces `NoReviewSink`); `ProposalService` edits, removes, discards, confirms (one transaction, new categories first with an auto-picked icon, the proposal id as the transaction id and as `Confirmation.Proposal`) and undoes; learned preferences only from fields the user changed.
- Room v4 (`MIGRATION_3_4`, `schemas/4.json`, `Migration3To4Test`): `proposal_batch`, `proposal`, `learned_preference`, `txn_review`. Outside `PortedSchema` like the v3 rule tables, so backup v1, export and restore are unchanged; restore and delete-all empty them. Editing a row clears its review mark.
- `serializedTransaction` is re-entrant and `runAfterCommit` holds domain events until the outermost commit (`ReviewRepositoriesTest`: a refused row rolls the batch back, no deadlock, nothing told).

### P11 part B (2026-11-18) — voice result form, Undo, To review
- `:core:ui`: the AI tokens `soft`, `onSoft`, `hi`, `signal`, `aiScrim` (+ `onSignal`) in all five themes (THEME §2.2); `ReviewForm` (shared by voice and chat); `ReviewRows` and `ChoicePicker`; toast action (Undo, 5 s); `fillFlash` (0.9 s `hi` ring).
- New `:feature:speak`: `ReviewViewModel`, `VoiceResultOverlay` (the theme's see-through layer, the page blurred 14dp under it on Android 12+), `ReviewHost` (toasts "Saved N · ₹X" with Undo). One spoken entry opens the logger filled (`AddViewModel.openFilled`) with the `hi` flash.
- Records → To review chip with its `signal` count badge, a Review tag and the reason line on each row; `RecordFilter.TO_REVIEW`. Every Records golden re-recorded for the fourth chip.

### P11 parts C and D (2026-11-18) — Ask Penny shell, chat.db, charts
- `chat.db` (`ChatDatabase` v1, `schemas/…ChatDatabase/1.json`): conversations (a new one after 6 hours idle or "New chat"), messages with the trace and chart specs as JSON; `ChatCleanupWorker` deletes after 60 days, daily and on start; delete-all-data also deletes chats. Never in the Drive backup by construction.
- New `:feature:chat`: thread (user bubble, trace, answer, charts, inline review form, system note), composer (suggestion chips, the static line-art CFO in its 44/30dp slot, input, send), route chip "On this phone", "New chat". Opens over the last page: see-through (default) or solid, from Settings. Live answers wait for step 7: a sent message is kept and a note says so.
- `:core:ui`: `TracePanel` (collapsible, steps with phone/cloud dots, tool in mono `hi`, "Sent to Penny cloud" with placeholders as `soft` chips, "Kept on this phone"), `RouteChip`, `CfoFigure` (the comp's "him" line art), `VisualCard` + nine renderers in the multi-colour palette.
- Settings → **Penny AI**: Chat background (See-through / Solid, through `set_preference` → `Preference.ChatLook`), Things Penny has learned (remove one, forget all), Delete all chats now. **Internal testing** (debug and internal builds only, `BuildConfig.BUILD_TYPE`): try the voice result form and a chat answer with your own categories (PP-D73 stand-ins). Home ⋮ → Ask Penny.

- Checks (P11 Final): `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleRelease assembleInternal` — 1,327 tests; only the 11 known Windows-only failures remain (Konsist path scopes, DataStore rename and SQLite short-path in `:core:config`, `:core:backup`, `ThemeStoreTest`), identical to before; Konsist's five rules were checked by hand for the new code; `tools/check_tokens.sh` and `scripts/check-no-sample-data.sh` pass. Restore clearing the review tables sits in the Windows-failing `BackupCoordinatorTest` and still needs a Mac run. Not yet on a phone or emulator (no AVD on this machine).

Design corrections and notes for Udit (step 5, Claude Code does not edit the vault):
1. LLD 02 §4 puts `review_reason` and `proposal_id` on `txn` and `learned_preference` in the backup. Built as a separate `txn_review` table and the proposal id reused as the transaction id, and `learned_preference` left out of the backup: restore copies `txn` with `SELECT *` and the manifest must list exactly the PortedSchema tables, so either change would break restoring every existing `.ppb`. Learned preferences can join backup v2 (PP-Q44).
2. LLD 07 puts `ProposalService` in `:core:domain`; it calls the `ActionExecutor`, so it lives in `:core:actions` (pure Kotlin) next to it. The mistake check reaches it through a small domain port `SuspiciousAmount`, adapted in `:app`.
3. LLD 11 §4 registers renderers with `@IntoMap`; `:core:ui` has no Hilt, so they are one list in `Visuals.kt` (adding a kind is a new renderer object plus one entry). `:core:ui` and `:feature:chat` now depend on `:core:formats` for the spec types.
4. The visual format did not say what `PERCENT` values are; built as hundredths of a percent (10000 = 100 %), like Analysis. Written in `docs/formats/README.md`.
5. THEME calls the overlay token `scrim`; the code already had `scrim` for the sheets' backdrop, so the AI one is `aiScrim`. The badge text `#121212` is a token `onSignal`.
6. The toast with Undo stays 5 s (LLD 07 §4) instead of 2.8 s.
7. Forgetting a learned word and deleting chats call their ports directly from Settings, not an action: they touch only Penny's memory on the phone, never Records. Say if you want actions for them.
8. Chat background is a new Settings choice (Udit, 18 Nov) not in THEME/LLD 11; see-through is the default, solid draws the theme's `bg`. Below Android 12 see-through is scrim only (FC-115), so the page shows faintly through.
9. Instrument Serif is not bundled, so the quote voice is not used yet (no thinking line until step 7).
10. Chat's inline form supports the same edits as the voice form (amount, note, category, account, remove); proposing from chat arrives with step 7.

P11 next part: none (step 5 complete)

### P11 part E (2026-11-19) — Ask Penny crash on phones, Android Lint API errors
- Udit's phone: Home ⋮ → Ask Penny closed the app. Reproduced on an API 35 emulator (`pp35`): `ExceptionInInitializerError` in `TracePanelKt.<clinit>` ← `PatternSyntaxException` for `\{[a-z0-9_]+}`. Android's ICU regex rejects a bare `}` that the JVM (and so every Robolectric test) accepts. Escaped it, and the same bug in `:core:rules` `ContentSupport` (`\{(\w+)}`).
- Konsist rule 6 `regexBracesAreEscapedForAndroid`: every `Regex("…")` in production code with a bare `{`/`}` that is not a quantifier or `\p{…}` fails; proved by putting the bug back (failed, file restored).
- On-phone crash note (debug and internal builds): `CrashNote` keeps the last uncaught crash in `files/last_crash.txt`; Settings → Internal testing shows its first lines with Copy and Clear, so testers without adb can send it. Checked with `adb shell am crash`.
- Home ⋮ → Ask Penny now closes the menu, so closing the chat lands on Home.
- Android Lint (`lintDebug`, not in CI) found API-level crashes for phones older than the build target, all fixed: `LocalDate.EPOCH` (API 34) in AddUiState/RecordsUiState → `LocalDate.ofEpochDay(0)`; `InputStream.readNBytes` (API 33) in ConfigRefresher → `readAtMost` (tested); `PackageInfo.longVersionCode` (API 28) in AppModule → `BuildConfig.VERSION_CODE`. Left as is: `LocalContextGetResourceValueCall` warnings-as-errors in AnalysisScreen, BackupPanel and SettingsScreen (stale strings after a language change, no crash).
- Emulator walk (debug and an internal build signed locally with the debug key, R8 on): onboarding, Ask Penny open/send/history, both Internal testing demos, Save + Undo, To review, trace panel placeholders, chat background Solid, Budget used, crash note. No crash.
- Checks: `ktlintCheck detekt test` — only the 11 known Windows-only failures; `:app:lintDebug` clean of errors.
- For Udit: a **release** APK never shows Internal testing (by design). To test step 5, install the debug APK, or an internal APK once `signing.properties` exists.

### P8 Final (2026-11-17) — Step 1 complete
- Spec tests: the chip rules (`RecordFilterTest`, written from the prompt in part A), the policy table (`PolicyEngineTest`, LLD 04 §4, P8a) and the catalogue rules (`CatalogueTest`, LLD 04 §7, part G) cover the Final list; added Konsist rule 5 `featureCodeNeverHoldsAWritePort` (feature code never imports a write port nor calls `eraseAll`), proved by a temporary `BudgetWriter` import in BudgetViewModel that failed the rule (file restored).
- `./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug --rerun-tasks` green: 1,007 tests, 0 failures, 0 skipped. `tools/check_tokens.sh` and `scripts/check-no-sample-data.sh` pass.
- Device: the debug build installs and launches on the API 37 emulator with no crash (empty crash buffer) and shows its lock screen; the emulator already has a PIN this session does not know, so no screen past the lock was walked. Not tried on the physical phone.
- DONE WHEN: konsist-baseline.txt is gone and no feature file imports core.data/core.database ✅; every write goes through ActionExecutor and deletes still ask first ✅ (Konsist rule 5; `delete_transaction` keeps its dialog, other deletes use their own sheet/button as the confirmation, see below); catalogue tests pass for all 33 actions ✅; Records has the chips, Lilac works on every screen with the same layout ✅; all checks green ✅; "behaves as before on the phone" is still open (see Device above).
- architecture.md: ADR-13 extended with the final port table. CLAUDE.md: the baseline rule updated.

**Design corrections for Udit (Claude Code does not edit the vault):**
1. ~~THEME.md §9: Parchment `onAccent` on `accent #C4521F` is 4.29:1.~~ **Decided and built (Udit, 17 Nov 2026):** `accent` and `c1` become `#B34A1B` (5.02:1 under the button text, 4.59:1 as text on `bg`). **Vault THEME.md §2.1 still says `#C4521F`: update `accent` (and `c1`) for Parchment.** `--hi` (the AI accent, same clay) and the donut ramp `d4` were left at `#C4521F`: revisit `hi` when the AI tokens are built (it must reach 4.5:1 on `soft`).
2. ~~THEME.md §1: default theme "Lilac (proposed)".~~ **Decided and built (PP-Q40, Udit, 17 Nov 2026):** a brand-new install starts in Lilac; an install that already has data keeps Midnight (`ThemeStore.settle` writes the first choice once; tested in `ThemeStoreTest`). **Vault: mark PP-Q40 decided and drop "(proposed)" in THEME.md §1.**
3. THEME.md: the theme card's second swatch for Lilac is lilac (`#E7D6FB`, comp `THEMES[].s`), not its surface; built as a picker-only `swatch` token. Worth one line in §2.
4. LLD 04 §4 says a confirmed proposal re-enters "with `ctx.proposalId` set"; the code has `confirmedBy: Confirmation` (Dialog or Proposal(id)), approved in part A.
5. LLD 04 §5 should list the 11 actions added in the Phase 0 plan: `remove_limit`, `set_income_split`, `update_account`, `archive_account`, `restore_account`, `delete_account`, `restore_category`, `delete_category`, `change_salary_date`, `export_data`, `delete_all_data`. The prompt's `correct_balance` is not built (inside `update_account`, Phase 0 point 2).
6. The prompt's `StreakReader` is a writer (`StreakKeeper`, housekeeping).
7. ~~"Deletes still ask first": account and category delete never had a confirm dialog.~~ **Decided and built (Udit, 17 Nov 2026):** both now ask "Delete this account?" / "Delete this category?" over the name with No / Yes, the same card as entries (S-RE-10; specs S-AC-5 and S-CA-10 updated). The view models refuse to delete unless the question was shown, so a screen cannot skip it. Goldens `sheet-account-delete` and `sheet-category-delete`.
8. Unexpected errors now show the screen's existing generic line instead of raw exception text (Add, Budget, Accounts, Settings); every rule the user can break keeps its exact words.

## 8. Handover — what is left before Phase 1 is truly shipped, and where Phase 2 starts

**Before shipping (nothing here needs code unless it finds a bug)**
1. A full week on a real phone: log, review, correct, watch Home respond (the P5 “done when”). Keep a note of every figure that looked wrong.
2. One cold-start number from a mid-range phone (`adb logcat | grep "Fully drawn"` on a release build, §6 #42). Add a baseline profile if it is over 1.5 s.
3. Google Cloud setup (`drive-setup.md`), then a live Drive backup, a restore onto a second phone, and a restore refused on a newer-schema snapshot.
4. Release keystore + its OAuth client + hosted privacy policy (`release.md`).
5. Decide the open design items: chips below 48dp (#43), the Records within-day order (#41), the extra bell placements (#45).

**Where Phase 2 starts** (the tables already exist, empty, and are exported, backed up, restored and deleted with everything else — proved by `ForwardCompatibilityTest`)
- `recurring` (+ `Recurring` is already a disabled “PHASE 2” row in Home's menu): the comp's Home has no recurring UI; the board model already has `committed_minor` as 0, so `SafeToSpend.compute(committedMinor = …)` is the seam.
- `merchant_rule`: merging categories already re-points rules; the + page's merchant field is where suggestions plug in. `txn.merchant_normalized` is populated on every save.
- `notification_ledger`: the daily nudge. `StreakRolloverWorker` is the place a worker already runs daily; the bell sheet shows `profile.notify_time_local` and the intention text; only one notification per local day is allowed by an index.
- Analysis tab: still a placeholder; `analysis_block` is seeded.
- The capture-rate figure (ADR-01): every manual balance correction stores `estimated_at_time_minor` and `gap_minor` on its anchor.

**Things I would look at first in Phase 2:** a "copy last period's limits" action on Budget; the period-card copy when the user logs nothing for a week (the streak handles it, Home does not say much); moving the streak from a full-history replay to an incremental one if a user ever reaches tens of thousands of transactions (it is a single-column scan today, ~5 ms at 2,000 rows).

---

## 9. Phase 2

Branch `Penny-Pulse-Phase-2`. Design: vault `09 Design/LLD/` (LLD 00 index) and `09 Design/THEME.md`. Prompts in `docs/prompts/`.

| Prompt | Scope | Status | Date |
|---|---|---|---|
| P8a | Guardrails: `PennyResult`/`PennyError`, `:core:actions` frame (no actions), `:konsist` architecture tests, coupling baseline | ✅ done; all checks green, no screen changed | 2026-11-17 |
| P8 part A | Records behind ports; `delete_transaction`; `Confirmation`; All / Expense / Income chips | ✅ done (tests and goldens; not yet on a phone) | 2026-11-17 |
| P8 part B | Add page behind ports; `log_transaction`, `edit_transaction`; save errors as keys | ✅ done (tests; no golden changed; not yet on a phone) | 2026-11-17 |
| P8 part C | Budget behind ports; `set_budget`, `remove_limit`, `copy_budgets_from_last_month`, `set_income_split`, `get_budget_status`, `budget_pace` | ✅ done (tests; no golden changed; not yet on a phone) | 2026-11-17 |
| P8 parts D, E | Home behind `HomeReader`/`StreakKeeper`; Accounts and Categories behind ports; 14 account and category actions; account errors as keys | ✅ done (tests; no golden changed; not yet on a phone) | 2026-11-17 |
| P8 part F | Settings and Analysis behind ports; `set_preference`, `change_salary_date`, `export_data`, `delete_all_data`; Konsist baseline removed | ✅ done (tests; no golden changed; not yet on a phone) | 2026-11-17 |
| P8 part G | Read actions for chat (`get_spending`, `get_income`, `top_categories`, `compare_months`, `savings_this_month`, `search_transactions`); catalogue-wide tests | ✅ done (tests; no screen change) | 2026-11-17 |
| P8 part H | Lilac, the fifth theme: palette, picker, reference targets, 22 goldens, contrast test | ✅ done (pixel-reviewed against the Lilac targets) | 2026-11-17 |
| P8 Final | Step 1 complete: all checks green (1,007 tests), write-port Konsist rule, ADR-13 port table, design corrections listed | ✅ done | 2026-11-17 |
| P11 | Step 5: review list (voice result form, To review, proposals, Room v4), Ask Penny chat shell (chat.db, trace, nine chart renderers, chat background), vibrant chart palettes and Analysis "Budget used" | ✅ done (tests and goldens; not yet on a phone) | 2026-11-18 |

**P9 (`docs/prompts/P9-step2-freeze-formats.md`)** — done: see "P9 parts A and B" to "P9 part D (Steps 2 and 3 complete)" above (this line said "DRAFT, not started" until 18 Nov 2026).

**P8 (`docs/prompts/P8-step1-complete.md`) — Step 1 complete** (all parts A–H and Final done; commits by Udit). Phase 0 plan approved by Udit on 2026-11-17, including the
eight points: add `set_income_split`, `restore_account`, `delete_account`, `restore_category`, `delete_category`; account balance stays
inside `update_account`; Home's `prepareCurrent` / streak rollover are housekeeping ports, not actions; `DataEraser` port in `:app` for
delete-all; error keys map to today's exact strings; chips reuse `ChoiceChip`; Lilac AI tokens skipped; typed `ActionExecutor.run`.

- **Coupling baseline:** gone (part F). No feature file imports `core.data`/`core.database`; Konsist enforces it with no exceptions.
- **New modules:** `:core:actions` (pure Kotlin), `:konsist` (test only, Konsist 0.18.1).
- **Ports so far** (`app.pennypulse.domain.port`): `PeriodNavigator` (BudgetRepository), `RecordsReader` (RecordsRepository),
  `TransactionDeleter`, `TransactionWriter`, `TransactionLookup` (TransactionRepository), `AccountReader` (AccountRepository),
  `BudgetBoardReader`, `BudgetWriter` (BudgetRepository), `HomeReader` (HomeRepository), `StreakKeeper` (StreakService),
  `AccountWriter` (AccountRepository), `CategoryReader` / `CategoryWriter` (RoomCategoryRepository), `AnalysisReader`
  (AnalysisRepository), `ProfileReader` / `ProfileWriter` (SettingsRepository), `ThemePreference` (ThemeStore), `SalaryDateChanger`
  (SalaryDateService), `DataExporter` (export.DataExporter); `DataEraser` (AppDataEraser, bound in :app).
  Bound in `:core:data` `DataBindings`.
- **Actions so far** (provided `@IntoSet` in `:app` `ActionsModule`):

  | Action | Kind | Key | Lock-safe | Output fields |
  |---|---|---|---|---|
  | `delete_transaction` | DESTRUCTIVE | screens_all | no | none |
  | `log_transaction` | WRITE | screens_all | **yes** | mode, amount, category_name, remaining, streak, duplicate PUBLIC; account_name, to_account_name CORE |
  | `edit_transaction` | WRITE | screens_all | no | none |
  | `set_budget` | WRITE | screens_all | no | none |
  | `remove_limit` | WRITE | screens_all | no | none |
  | `copy_budgets_from_last_month` | WRITE | screens_all | no | copied PUBLIC |
  | `set_income_split` | WRITE | screens_all | no | none |
  | `get_budget_status` | READ | reads_basic | no | starts_on, ends_on, categories PUBLIC; expected_income CORE |
  | `budget_pace` | READ | reads_basic | no | period_elapsed, categories PUBLIC |
  | `create_account`, `update_account` | WRITE | screens_all | no | id PUBLIC |
  | `archive_account`, `restore_account` | WRITE | screens_all | no | none |
  | `delete_account` | DESTRUCTIVE | screens_all | no | none |
  | `list_accounts` | READ | screens_all | no | id, type, archived PUBLIC; name, balance CORE |
  | `get_balance` | READ | reads_basic | no | balance CORE |
  | `create_category`, `rename_category`, `archive_category`, `restore_category` | WRITE | screens_all | no | outcome PUBLIC |
  | `delete_category`, `merge_categories` | DESTRUCTIVE | screens_all | no | outcome PUBLIC |
  | `list_categories` | READ | screens_all | no | id, name, bucket, archived, usage PUBLIC |
  | `set_preference`, `change_salary_date` | WRITE | screens_all | no | none |
  | `export_data` | READ | screens_all | no | file CORE |
  | `delete_all_data` | DESTRUCTIVE | screens_all | no | none |
  | `get_spending`, `top_categories`, `compare_months` | READ | reads_basic | no | all PUBLIC |
  | `get_income` | READ | reads_basic | no | total, categories CORE |
  | `savings_this_month` | READ | reads_basic | no | saved CORE; saved_of_income PUBLIC |
  | `search_transactions` | READ | reads_basic | no | id, date, direction, amount, category PUBLIC; note NOTE; account CORE |

### P12 phase 0 (2026-11-20) — step 6 plan answered by Udit
- Plan written in chat (server layout, `plans` config section, plans-screen sketch, 10 vault conflicts); no code yet.
- Answers: PP-Q45 simple reads are NOT counted. `slm_pack` stays kill-switched in prod until step 11 (test channel can buy it). Allowances: Free 10, Pro 250, Max 300 a month (admin-editable; Max is only slightly above Pro — Udit to confirm it is not a typo). config-publish commits the signed file to the penny-pulse-site repo via a GitHub token in Supabase secrets; prod-1 key moves into secrets; non-plan sections come from `config/source/<channel>.json` bundled as the base.
- Still open: Udit approves the plans-screen layout before Part F.
- Approved versions to record when installed: credentials 1.6.0, googleid 1.2.1, billing-ktx 9.1.0 (confirm artifact), integrity 1.6.0.
- Needs from Udit for Part A: Supabase project (Mumbai), Supabase CLI, Docker.

### P12 part A (2026-11-20) — server schema
- New Supabase project "Penny Pulse Server", Mumbai (ap-south-1), ref `snrkfyncxakbkgjfbxxy` (the older project `aicizmcvkqcbrsxmdpyj` is untouched; the MCP had no access to it). Tools installed on the Mac in `~/.local/bin`: Supabase CLI 3.2.0, Deno 2.9.8.
- `server/supabase/`: 4 migrations (core tables, RLS deny-all + audit triggers, seed v1 matrix + pg_cron jobs, function search_path), `tests/part_a.test.sql` (18 pgTAP tests, `supabase test db` passes locally). Same 4 migrations applied to the remote project; security advisor shows only the intended "RLS enabled, no policy" notices.
- Matrix v1: Free 10, Pro 250, Max 300 `cloud_allowance`; `slm_pack` is a plan row of kind `pack`; usage resets on the 1st in India time (`usage_period`). `refund_log` has no foreign key so a deleted account cannot get a second refund.
- `.gitignore` now blocks `service-account*.json`, `.env*`.

### P12 part B (2026-11-20) — server functions: identity, entitlement, AI stub, deletion
- Code only; **nothing deployed and migration 5 is NOT pushed to the remote project** (no secrets exist yet). Everything ran against the local stack (`supabase start`, Docker).
- `server/supabase/functions/`: `_shared/` (bytes, errors envelope, env, sid, session, entitlement, google, google_auth, integrity, store, postgrest, relay, deps) and five functions, each `index.ts` + `handler.ts`: `auth-exchange`, `refresh`, `entitlement`, `ai-converse` (stub relay), `account-delete`. `config.toml` sets `verify_jwt = false` for all five (we verify our own tokens).
- Migration `20261120000005_server_functions.sql`: tables `refresh_token`, `rate_bucket`, `server_setting` (RLS deny-all, audited), column `usage_event.calls`, 10 `fn_*` SQL functions callable only by the service role (the Edge Functions call them over PostgREST; no supabase-js, **no third-party server packages**; tests use Deno's `@std/assert` from JSR).
- Contracts for part D/F (the app side):
  - Sign-in: `POST auth-exchange {idToken, integrityToken}` -> `{sid, plan, session{token,expiresAt}, refresh{token,expiresAt}, serverTime}`. Integrity token must be bound to the request: nonce (or requestHash) = base64url(SHA-256(idToken)). `POST refresh {refreshToken}` returns the same shape with a NEW refresh token (store it). Session 15 min, refresh 60 days sliding; a spent refresh token reused after 30 s revokes that sign-in.
  - `POST entitlement` (Bearer session) -> `{entitlement:{keyId,payload,signature}, serverTime}`; same envelope as the config (base64 payload, base64 DER ECDSA P-256/SHA-256), keyId `ent-…`. Payload: `v, sid, plan, packs[], grants[{key, source plan|pack|override|campaign, limit|null, validUntil|null}], matrixVersion, validUntil, offlineGraceUntil (serverTime + 7 days), serverTime`. Only enabled features appear as grants; the phone picks by precedence override > campaign > plan > pack (`pickGrant`).
  - `POST ai-converse` (Bearer session) `{requestId (8-64 of A-Za-z0-9_-), purpose log|route|workflow_explain|open_loop, integrityToken, qlog, body{question, …masked}, context{actions, workflowId, rephrased, language, appVersion}}` -> SSE `delta {text}` … then `done {counted, limit, usesLeft, resetsOn}` or `error {code}`. Integrity binding = base64url(SHA-256(requestId + ":" + purpose)). Errors before the stream: 429 `QuotaExhausted {resetsOn, used, limit}`, 429 `RateLimited` (+ `Retry-After`), 403 `FeatureLocked {feature}`, 403 `IntegrityFailed`, 409 `RequestIdReused`, 503 `ServiceBusy`, 401 `Unauthorized`. Envelope: `{error:{code,message,…}}`.
  - `POST account-delete` (Bearer session) -> `{deleted:true}`.
- Rules implemented: one use per requestId, counted only after success; later calls of the same question (route then workflow_explain) are free; a requestId is good for 12 calls in 10 minutes and only for its own user (closes a "reuse one id forever" hole); 10 calls/min per sid (`RATE_LIMIT_PER_MINUTE`); circuit breaker and daily cap are rows in `server_setting` (`ai_circuit_open`, `ai_daily_cap`, default 5000/day), edit in Studio; plain reads are decided by the relay, never by the phone (PP-Q45: not counted); Free follows the matrix version in force at the start of the usage period, payers keep `app_user.matrix_version` until the period ends (S6-C8; part C must set it at purchase and renewal).
- Tests: `deno task test` 33 pass (identity, Google verifier, integrity, session, entitlement incl. an independent DER-signature check with node:crypto, quota edge 10th ok / 11th 429, retry counts once, failure not counted, rate limit, breaker, question log, deletion); `deno task test:integration` 2 pass (the real store through PostgREST, anon key refused); `supabase test db` 77 pass (part A 18, part B 49 + 10). `deno task check` (check, lint, fmt) clean. Mutation check: breaking the quota edge, the audience check and the DER encoding each fails the suite. Part A's test no longer hard-codes version ids.
- **For Udit before part C/D can run against the server** (all in Supabase function secrets, never the repo or chat; names in `functions/_shared/env.ts`): `SID_SECRET_V1`, `SESSION_JWT_SECRET` (random 32+ bytes each), the entitlement key (`./gradlew :tools:configsigner:run --args="keygen --out ~/.pennypulse/keys --keyId ent-1"`, then `ENT_PRIVATE_KEY` = the PKCS#8 base64, `ENT_KEY_ID=ent-1`, and send me the PUBLIC key for the app), `GOOGLE_CLIENT_IDS` (web + Android OAuth client ids), `GOOGLE_SERVICE_ACCOUNT_JSON` with the Play Integrity API enabled, and `INTEGRITY_REQUIRE_RECOGNIZED=false` only while testing sideloaded debug builds. Then `supabase db push` and `supabase functions deploy` from `server/`.
- Design corrections / questions for Udit (vault not edited):
  1. LLD 14 §2 lacks `refresh_token`, `rate_bucket`, `server_setting`, `usage_event.calls`; §4 says question log only for `open_loop` but PP-D91 says workflow questions too: I log `route`, `workflow_explain`, `open_loop` (not typed `log`), one row per CALL, because grouping calls of one question would need a key that links rows (S6-C11 forbids). The workflow answer text is therefore its own row.
  2. **Deleting the account resets the Free allowance**: the sid is the same on the next sign-in and usage rows are deleted as the prompt says. Fix if wanted: keep a count-only tombstone per sid and period like `refund_log`. Not built; needs your call.
  3. Account deletion also removes audit rows that name the sid (the cascade writes some); `refund_log` is kept on purpose.
  4. A web deletion page (pennypulse.co.in) cannot pass Play Integrity, so it needs its own path; part G decides.
  5. Sid rotation (FC-103) is only prepared (`sid_version` stored); migrating rows to a new secret is not built.
  6. LLD 05 §5 still says Ed25519 (already known, config.md says ECDSA).

### P12 part C (2026-11-20) — billing, notifications, pack refund, config publish
- Built and tested against mocks and the local database only. **Nothing ran against real Google Play, Pub/Sub, GitHub or Supabase Auth yet**; nothing deployed; migrations 5 and 6 are NOT pushed to the remote project.
- Part B follow-ups decided by Udit: (1) deleting an account no longer resets the Free allowance: `usage_tombstone` keeps a count-only record (sid, month, uses; no foreign key; purged on the 1st) and `fn_usage_used` adds it to the month's count (edited into migration 5, which was never pushed). The privacy policy must say the scrambled id is kept as a count until month end after deletion. (2) The question log stays one row per call (S6-C11).
- Migration `20261120000006_billing_and_config.sql`: `rtdn_message`, `config_release`, setting `kill_switches`, and `fn_billing_apply` (purchase upsert, `refunded`/`revoked` are final, matrix version fixed at purchase and moved at renewal), `fn_recompute_plan` (best tier that still gives access: active, grace, or cancelled until it ends), `fn_purchase_lookup`, `fn_rtdn_seen/mark`, `fn_pack_for_refund`, `fn_refund_claim/release/done`, `fn_config_inputs`, `fn_config_next_version`, `fn_config_record`.
- New functions (`server/supabase/functions/`): `billing-verify`, `billing-rtdn`, `refund-pack`, `config-publish`; shared `play.ts` (subscriptionsv2.get, products.get, acknowledge, orders.refund?revoke=true), `billing.ts` (state mapping), `billing_apply.ts`, `config_build.ts`, `config_sign.ts`, `site.ts` (GitHub contents API), `admin.ts`, `entitlement_issue.ts`. `config-publish/base.ts` is GENERATED from `config/source/{test,prod}.json` by `server/scripts/sync-config-base.ts` (a test fails if stale). `config.toml`: `config-publish` keeps `verify_jwt = true`, the others false.
- Contracts for the app (part E/F):
  - `POST billing-verify` (Bearer session) `{purchases:[{productId, purchaseToken}]}` (1 to 20; send all owned purchases to restore) -> `{results:[{productId, status ok|pending|invalid|account_mismatch|unknown_product|conflict, state?, plan?}], entitlement, serverTime}`. Launch the purchase with `obfuscatedAccountId = sid` (the 64-hex sid) or it is refused as `account_mismatch`. Pending purchases return `pending` and nothing changes; Play's notification completes them later, so refresh the entitlement afterwards. Acknowledge is done by the server.
  - `POST refund-pack` (Bearer session) `{reason:"model_failed", integrityToken}` -> `{refunded:true, entitlement, serverTime}`; integrity binding = base64url(SHA-256("refund-pack:" + sid)). 404 `NotFound` no active pack, 409 `AlreadyRefunded` (once per account for ever), 500 if Google refused (the refund is given back, retry allowed).
  - Config: new `plans` section, `limits.planLimits`, generated `features` and `killSwitches`; format in `docs/formats/config.md`. The phone parser (`:core:formats`) does not read `plans` yet: part D/F adds it. In prod every matrix key the base file does not list is auto-killed (so `slm_logging` and `cloud_allowance` are Hidden in prod until step 11 / step 7 add them to `prod.json`).
- Rules: notification handling always re-reads Google's CURRENT state (reorder-safe), only revoke and voided force a state; a repeated message id is a no-op; a failure is 5xx and the id is not marked (Pub/Sub retries); a notification for a purchase the phone never reported creates it from the `obfuscatedAccountId`; a user who has not signed in yet is a 200 no-op (restore picks it up). Grace period access is capped at 7 days (`GRACE_ACCESS_DAYS`; Play's own length is not in the API answer). Paused maps to on hold. Prod publish needs `confirmProd:true`; `dryRun:true` builds and signs only (it still reads the repo for the current version).
- Tests: `deno task test` 78 pass (billing 26, config 16, plus parts A/B); `deno task test:integration` 3 pass (real store, incl. the real matrix feeding `buildConfig`); `supabase test db` 122 pass; `deno task check` clean. Mutation checks: removing the account-ownership check, replay dedupe, the refund claim, the prod flag, the pack-cancel mapping and the auto kill switches each fail the suite (the pack-cancel one exposed a missing test, now added).
- **For Udit** (all secrets via `supabase secrets set`, never the repo or chat; names listed in `functions/_shared/env.ts`):
  1. Play Console: create `pro_monthly`, `pro_yearly`, `max_monthly`, `max_yearly` (subscriptions) and `slm_pack` (one-time, ₹109); license testers; a Google service account invited in Play Console with access to the app (view financial data, manage orders and subscriptions) and the Play Android Developer API + Play Integrity API enabled; its JSON key as `GOOGLE_SERVICE_ACCOUNT_JSON`.
  2. Pub/Sub: a topic with the Play developer notifications set to it; a push subscription to the `billing-rtdn` function URL, authenticated with a service account and an audience; set `PUBSUB_AUDIENCE` and `PUBSUB_SERVICE_ACCOUNT_EMAIL` to those two values.
  3. Config publishing: copy the dev key to `CONFIG_TEST_KEY_ID`/`CONFIG_TEST_PRIVATE_KEY` (dev-1) and the prod key to `CONFIG_PROD_KEY_ID`/`CONFIG_PROD_PRIVATE_KEY` (prod-1) from `~/.pennypulse/keys` (then keep a password-manager copy and remove the loose files, as agreed in phase 0); a fine-grained GitHub token with contents:write on the site repo only (`GITHUB_TOKEN`), `SITE_REPO` (owner/name), optional `SITE_BRANCH`.
  4. Admin: a Supabase Auth user for you with an authenticator-app factor enrolled; `ADMIN_EMAILS` = that email. Publish by calling `config-publish` with that user's access token from a 2FA session (a tiny page or curl; the admin site comes later).
  5. `supabase db push` then `supabase functions deploy` from `server/`. I could not check that the Edge bundler accepts everything; if a deploy complains, tell me the error.
- Design corrections / questions for Udit (vault not edited):
  1. LLD 14 §2 still lacks the part B/C tables (`refresh_token`, `rate_bucket`, `server_setting`, `usage_tombstone`, `rtdn_message`, `config_release`) and `usage_event.calls`; §5 should say billing-verify takes a LIST of purchases (restore) and that acknowledge uses the v1 `subscriptions.acknowledge` endpoint (subscriptionsv2 has none).
  2. LLD 05 §5 lists `limits` as display-only; `plans` is a new section and should be added to the section list, plus the "key not listed in the channel's base file is auto-killed" rule.
  3. Plans-screen row order is the key order of the base file's `features` (a repo edit, not an admin setting). Say if you want a `sort_order` column editable in Studio instead.
  4. Play's real grace length is set in the console; 7 days of access is my ceiling until a renewal check exists. Say if you want it longer or shorter.
  5. `orders.refund` may be refused by Google after some time or for some purchases; the user then keeps the pack and can retry. Part E should show a plain message for a 500 from `refund-pack`.

### P12 deployed (2026-11-20) — server is live, no secrets yet
- Project `snrkfyncxakbkgjfbxxy` (Penny Pulse Server, Mumbai): migrations 1-6 applied (the remote history was repaired first: the 4 part A migrations had been recorded under MCP timestamps; same content). All 9 functions deployed with `supabase functions deploy` (the Edge bundler accepted everything, including `config-publish/base.ts`). Security advisor: only the 18 intended "RLS enabled, no policy" notices.
- Live check without secrets: `auth-exchange` and `billing-rtdn` answer 500 "Server is not configured"; `config-publish` answers 401 at the gateway. Base URL `https://snrkfyncxakbkgjfbxxy.supabase.co/functions/v1/<name>`.
- This CLI (3.2.0) defaults to the LOCAL database: use `--remote` for `db push` and `migration list`; changes to the hosted project need `--yes` after Udit approves (it refuses in agent mode otherwise).
- Still to do by Udit, one at a time: Google Cloud OAuth web client id and service account (`GOOGLE_CLIENT_IDS`, `GOOGLE_SERVICE_ACCOUNT_JSON`), the secrets (`SID_SECRET_V1`, `SESSION_JWT_SECRET`, `ENT_KEY_ID`, `ENT_PRIVATE_KEY`; later config keys, GitHub token, `ADMIN_EMAILS`, Pub/Sub values), then `supabase secrets set`. Play Console products and notifications wait for part E's build.

### P12 part D (2026-11-20) — app: sign-in, entitlements, the five-outcome gate
- Dependencies added (approved in S6-C16, versions recorded): `androidx.credentials:credentials` and `credentials-play-services-auth` 1.6.0, `googleid` 1.2.1, `com.google.android.play:integrity` 1.6.0 (`billing-ktx` 9.1.0 waits for part E). No other new dependency.
- **`:core:auth`** (new): `AuthSession` (Credential Manager "Sign in with Google" + Play Integrity -> `auth-exchange`; 15-minute session, rotating refresh token encrypted with an Android Keystore AES-GCM key, kept in DataStore), `ServerClient` (bearer calls, one refresh-and-retry on 401, the server's error envelope with its details), `ServerHttp`, ports `GoogleIdSource`, `IntegrityTokenSource`, `SecretBox`. The Google email stays on the phone and is only used to keep Drive on the same account. 25 tests.
- **`:core:entitlements`** (new): `EntitlementVerifier` (ECDSA P-256/SHA-256 DER, pinned `ent-1`; the config keys are not trusted here), `Entitlement`/`EntitlementView`/`Standing`, `pick` (override > campaign > plan > pack), `effective` (offline grace), `TrustedTime` (never earlier than the last server time plus monotonic time since, nor the highest date ever seen, so moving the clock back cannot revive a plan), `EntitlementRepository` (accept only a live server reply that verifies, matches the signed-in sid and is not older than the stored token; `refresh`, `refreshIfStale` after 6 h, `clear` on sign-out which keeps the clock anchor), `UsageTracker` (allowance from `done.usesLeft` / `QuotaExhausted`), `DeviceCapability` stub (assumed able until the model step), `EntitlementSync` (sign-in refreshes, sign-out clears; also restores a plan on a new phone). 45 tests, including a token produced by the REAL server code (`server/scripts/make-entitlement-fixture.ts`, throwaway key) that the Kotlin verifier accepts, which proves the DER signature format.
- **Gate (S6-C7)**: `GateDecision` = Allowed | Locked | Hidden | LimitReached(used, limit, resetsOn) | Unsupported in `:core:domain`; `FeatureGate.canUse(key): GateDecision` plus `FeatureGate.allows(key)` for yes/no callers; every caller migrated (PolicyEngine, PostLogSlot, ReviewModule, AddViewModel and 18 test files). `GateResolver` in `:core:config` follows LLD 05 §2 and is tested as a table (19 tests); `ConfigFeatureGate` feeds it config, entitlement, usage, device and the India-time date. Konsist rule 7: only `core/entitlements`, `core/config`, `app/src/debug` and `app/src/nonDebug` may import the entitlement types, and `isPro`/`isMax`/`isPaid`/`isPremium`/`isSubscribed` and `plan == "pro"` comparisons are banned in code. Proven by breaking it once (a temporary `isPro` in `:feature:home` failed it), then removed.
- **Debug stand-in (S6-C15)**: `DebugEntitlements` (Real/Free/Pack/Pro/Max, allowance counter, "phone can't run the model") exists only in `app/src/debug`; release and internal compile `app/src/nonDebug` (the real bindings). Switch with adb: `adb shell am broadcast -a app.pennypulse.debug.ENTITLEMENT -p app.pennypulse --es plan pro --ei used 3 --ez no_model true`. `./gradlew verifyNoDebugEntitlements` (script `scripts/check-no-debug-entitlements.sh`) assembles the three builds and fails if a release or internal build contains the class, its literals or a mapping entry; it has a positive control on the debug build and was proven to fail by leaking a literal once.
- **One Google account (Phase 0 answer 2)**: Settings -> Drive "connect" now signs in first (moment 1 of PP-D30) and then uses that same account for Drive consent, so there is one account choice, not two. If sign-in is not set up in the build (no web client id), the old account chooser still runs, so Drive backup never depends on the server.
- Also: `ServerConfig` (server URL, Google web client id) from BuildConfig in `:app` (`pennypulse.googleWebClientId` in `android/gradle.properties`, empty for now); `EntitlementSync` starts in `PennyPulseApp` and refreshes when the app comes to the front.
- Checks green: `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleRelease assembleInternal verifyNoDebugEntitlements`, `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh`. 1,425 tests, 0 failures. Two untracked `StoreScreenshotTest` outputs under `build/store` were stale from before step 5 (they lacked the "To review" chip), so I re-recorded just those two; no tracked file changed. Not run on a phone.
- **Entitlement public key** (pinned in `PinnedEntKeys.kt`): `ent-1` = `MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEJ96a31jly2aE9fQ5/tR6o3siJPByJRUJVavY3oSf/PDBUnrVyx265TBzBv1tETgWztJ6pl45eGtAobqNJuZgAQ==`. The private half is `~/.pennypulse/keys/ent-1.key` (outside the repo).
- **For Udit before real sign-in works**: (1) a Google "Web application" OAuth client id into `android/gradle.properties` (`pennypulse.googleWebClientId=`) and the same id plus the Android client id in the server's `GOOGLE_CLIENT_IDS`; (2) the server secrets (`SID_SECRET_V1`, `SESSION_JWT_SECRET`, `ENT_KEY_ID=ent-1`, `ENT_PRIVATE_KEY`, `GOOGLE_SERVICE_ACCOUNT_JSON`), then `supabase secrets set`; (3) for a sideloaded debug build, `INTEGRITY_REQUIRE_RECOGNIZED=false` on the server (Play Integrity also needs the Play Store on the phone).
- Design notes and corrections for Udit (vault not edited):
  1. LLD 05 §2: a key the app does not know answers **Hidden** (no entry point), not Locked. A pooled feature (`workflows`, `open_loop`) needs `cloud_allowance` in the plan too, and shares its limit.
  2. Offline grace: a **plan** grant is honoured until `offlineGraceUntil` (7 days after the last server word) even if the paid period ended meanwhile, so a renewal that happened offline does not switch features off; an **override or campaign** ends at its own expiry. After the grace, plan, override and campaign grants revert to Free and the **lifetime pack stays**.
  3. With no fresh token (signed out, not synced, or grace over) the gate uses the Free plan from the signed config (`features` and `limits.planLimits`); with a current token the token is authoritative.
  4. Sign-out clears the plan and allowance on the phone but cannot revoke the refresh token on the server (there is no endpoint for it); it expires in 60 days.
  5. The Drive account follows the sign-in: signing in with a different Google account than the one Drive is connected to moves Drive to the new account when "Connect" is used (it does not change it silently).
  6. The debug stand-in is switched by adb only; there is no on-screen dev menu. Say if you want one.
  7. The `plans` config section is not parsed in `:core:formats` yet (part F). Settings will need a display-only account/plan port before F3; the Konsist allow-list must grow with it.
  8. The Konsist `ArchitectureTest` now also lists the entitlement types it guards; adding a new one means adding it to `ENTITLEMENT_READERS`.

### P12 part E (2026-11-20) — app: billing
- New dependency `com.android.billingclient:billing-ktx` 9.1.0 (approved in S6-C16). The merged manifests of debug, internal and release now declare `com.android.vending.BILLING`, which Play needs before it lets you create products.
- **`:core:billing`** (new): `BillingPort` (what screens use), `BillingService` (the rules), `PlayGateway` (port over BillingClient) with the real `BillingClientGateway` (Play Billing 9.1: pending purchases on for one-time products, auto reconnection), `Product` (the five ids), `BillingPrefs`. `EntitlementApplier` (new narrow interface in `:core:entitlements`, implemented by the repository) lets billing hand over a signed token without being able to read the plan, so the Konsist rule is unchanged. `IntegrityBinding` in `:core:auth` is now the one place the integrity binding is computed.
- Rules built: buy opens Play's sheet with `obfuscatedAccountId = sid` (needs sign-in first: moment 3 of PP-D30, returns `NeedsSignIn`); every paid purchase token goes to `billing-verify` and the returned entitlement goes through the app's own signature check; the app never acknowledges (the server does); pending purchases grant nothing and complete later; user-cancel, "already owned" (restores), and "paid but the server could not be reached" (`ConfirmingLater`, retried at the next start, well inside Play's 3 days) are separate events; restore at sign-in and app start is quiet, the explicit `restore()` announces; the pack is never sold where the gate says Unsupported (phone cannot run it, PP-D93) or Hidden (kill switch, S6-C13), and a pack already owned returns `AlreadyOwned`.
- **Pack offer (PP-D82)**: `packOfferPending` turns on right after the FIRST Pro or Max purchase when the gate says Locked for `slm_logging`; `packOfferShown()` clears it and it never comes back (a later upgrade is not "first"; an existing subscription found by restore on a new phone also counts as handled; buying the pack clears it). Stored per install.
- **Refund (E3)**: `refundPack()` sends reason `model_failed` and an integrity token bound to `refund-pack:<sid>`, maps `NotFound`/`AlreadyRefunded`/errors, and applies the returned entitlement. Nothing triggers it yet: the model step (11) reports a failed model; I did not add a method to `DeviceCapability` (a shared port needs your approval).
- Tests: 27 in `:core:billing` with a fake Play, a scripted server, a fake gate and prefs (buy, pending then completed, cancelled, restore, already owned, offer shown once, server unreachable then retried, entitlement rejected, refund outcomes, prices). Mutation check: offering every time, selling a kill-switched pack, and restore not counting as "first" each fail the suite. Full gate green: `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleRelease assembleInternal verifyNoDebugEntitlements`, `check_tokens.sh`, `check-no-sample-data.sh`; 1,452 tests, 0 failures. **`BillingClientGateway` has no automated test (Play Billing cannot run on the JVM): it is compiled and reviewed against the 9.1.0 API only. It needs a license tester on the internal track to prove.**
- Contracts for part F: `BillingPort.prices` (Play's formatted price per `Product`, empty until `loadPrices()`), `events` (Purchased, Pending, Cancelled, ConfirmingLater, AlreadyOwned, Restored, Failed; no replay, so the screen must be collecting), `packOfferPending`, `buy(activity, product)` -> `BuyStart`, `restore()`, `refundPack()`. Sign in first on `NeedsSignIn`, then call `buy` again. Subscription prices are the recurring price of the base offer.
- **For Udit** (this is what unlocks the Play Console steps from part C): (1) upload a build to the internal testing track: the version code must be higher than 4 (the last upload) and the build signed with your upload key (`docs/release.md`); I can bump `versionCode` and `versionName` if you want. (2) Then create the five products, add license testers and set the Pub/Sub notification, as in the part C steps. (3) Until then nothing on a phone can be bought; the unit tests are the only proof.
- Design notes for Udit: events are not replayed, so a purchase result that arrives while no screen is collecting is only visible through the entitlement and `packOfferPending`; a purchase the server could not confirm is retried at the next start and sign-in (not on every foreground); "restore" on app start asks Play and then the server on every cold start while signed in (one small call when nothing is owned).

### P12 part F (2026-11-21) — plans screen, gate UI, Settings account, Ask Penny allowance
- Udit approved the layout before any UI: a **side-by-side comparison table** (Free, Pro, Max), **two price buttons per paid plan** (monthly and yearly, one tap), and the **Account section at the top of Settings**. Same layout in all five themes; only colours change.
- **Data**: `:core:formats` now reads the config's `plans` section (`PlansSection`; skipped if its current version is missing; tested against a payload built by the REAL server code, `server/scripts/make-config-fixture.ts`). `:core:config` `PlansProvider` builds the screen's `PlansModel` (columns, rows, the user's own column on the version they hold, `keepsEarlierFeatures`, announced change date, `hasPaidPlan`, `paidColumns`, pack status from the gate) and refreshes the config when the screen opens. Row labels are string resources keyed by feature key in `:feature:plans` (`PlanLabels.kt`); a key without a label has no row; `ads` reads "No ads". Plan names live in `:core:ui` strings.
- **`:feature:plans`** (new): `PlansRoute`/`PlansScreen`/`PlansViewModel`. Table with a bar under your own column (and "Your plan" for the screen reader), buy rows with Play's formatted prices (disabled "Not available" when Play does not list a product), the local model row (hidden when the gate says Unsupported/Hidden, "You have the local model" when owned), notices ("Your plan keeps its current features until it renews on 20 Dec", "Plans change on 1 Jan"), Manage subscription (Play's page), result messages from billing events. At font scale 1.3 and above each row reflows to the label with its three answers below. Arriving from a lock (`plans?focus=pro`) scrolls to and outlines that plan's row. Buying signs in first if needed (moment 3), then buys.
- **Gate UI**: `LockBadge` and `AllowanceLine` in `:core:ui`. Ask Penny shows "N questions left this month", "Used 10 of 10 this month · resets 1 Dec" with See plans, or a lock with "Cloud questions are part of a paid plan" (from `AllowanceSource`, implemented by the gate). Hidden removes the entry point (the old "answers come later" note stays). Locks appear only at the one cloud entry point that exists today (the Ask Penny composer); voice and other entries get theirs when they exist.
- **Ask Penny (F4)**: a typed question asks the gate for `open_loop`; Locked/LimitReached/Hidden keep the message on the phone with a note; Allowed goes to the **stub relay** through `:core:aicloud` (`CloudAsker`: needs sign-in -> Google's sheet opens, then it asks again; one request id retried once on a cut connection; 429 `QuotaExhausted` updates the allowance; each refusal has its own note). **Nothing the person typed is sent**: there is no privacy masker until step 7, so the relay receives a fixed marker and `qlog` is false. The reply is read whole, not streamed, until step 7.
- **Settings -> Account (F3)** (top of Settings): signed out = one sign-in row; signed in = Support ID (first 8 characters of the scrambled id), plan and renewal, Plans (only when a matrix is published), Manage subscription (only on a paid plan), Sign out, Delete account (a confirmation says what goes and that data on the phone stays; it calls `account-delete`, then signs out).
- Fixes found on the way: `PennyButton`'s tap area was 47dp (the hairline padding sat outside the clickable); it is now 48dp with no visible change (every existing golden still matches). Sign-in error texts moved into `:core:auth` (four screens use them). The Konsist rule caught two plan comparisons in my own new code; the decisions now come from `PlansModel` facts. `DefaultCloudAsker` takes the injected clock.
- Tests: formats 5, `PlansProvider` 9, `CloudAsker` 11, plans UI 13 (rows from data, admin change appears, screen-reader sentences, own column named, prices from Play, buttons off without prices, every tap target >= 48dp, 2.0x font), Account 14, chat view model 12 (gate outcomes, sign-in flow, each refusal). New goldens (all five themes where it matters): `plans*` 11 (incl. Pro payer, focus, message, unavailable, no prices, 2.0x font), `account*` 8 (incl. signed out, free, delete confirmation), `gate-components*` 5, `chat-allowance*`/`chat-locked-lilac` 3. Pixel review done by looking at the Midnight, Lilac, Pro and 2.0x shots. Full gate green: `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleRelease assembleInternal verifyNoDebugEntitlements`, `check_tokens.sh`, `check-no-sample-data.sh`. Not run on a phone.
- **For Udit**: (1) the plans screen shows "not available" until a config with a `plans` section is published (the bundled debug and release copies have none): run `config-publish` for the test channel once the server secrets exist. In prod the section appears only after you add keys to `prod.json`'s `features`. (2) Everything from parts D and E still stands: Google web client id, server secrets, internal-track build, Play products.
- Design notes and corrections for Udit (vault not edited):
  1. Upgrading from Pro to Max is not a Play "replacement": buying Max while holding Pro creates a second subscription. The server takes the higher tier, but Pro keeps billing until cancelled. Needs `setSubscriptionUpdateParams` (an extra step in `BillingClientGateway`); not built.
  2. S6-C11 says the question log honours a Settings opt-out. There is no such setting yet, so Ask Penny sends `qlog = false`. Add the setting (and the text of what is kept) with step 7, when real questions start to be logged.
  3. The lock appears only at the Ask Penny composer. LLD 05 §7's "Unsupported" (voice hidden on a phone that cannot run the model and is on Free, PP-Q39) has no entry point to hide until step 8.
  4. Plans screen rows: the matrix key order of the base file decides the order (part C note 3).
  5. The Account section shows the Support ID as plain text (no copy button) to keep taps down.

### P12 server go-live notes (21 Nov 2026, between F and G)
- Secrets set on the hosted project: SID_SECRET_V1, SESSION_JWT_SECRET, ENT_KEY_ID/ENT_PRIVATE_KEY, GOOGLE_CLIENT_IDS (web + Android debug client), ADMIN_EMAILS, SITE_REPO, GITHUB_TOKEN, CONFIG_TEST_*/CONFIG_PROD_*. Web client id also in `android/gradle.properties`.
- **Key format:** the signer tool's key files (`~/.pennypulse/keys/*.key`) are compact 67-byte PKCS#8 (no public half). They import and sign fine in local Deno, but the hosted edge runtime fails in `SubtleCrypto.sign` ("Error"). Secrets on the server are therefore the full 138-byte PKCS#8 (same key, same public key, re-exported through a JWK round trip). Any future key made for the server must be stored in that full form.
- `_shared/errors.ts` now logs the first stack frames (never the message) for unexpected errors.
- `server/scripts/admin-publish.mjs` (macOS): `enroll`/`finish` links the authenticator app, `publish test|prod [--dry-run] [--confirm-prod]` runs config-publish; password and code come from pop-ups.
- Test channel published as config version 4 (matrix version 1, key dev-1) with the `plans` section. Prod not published. `INTEGRITY_REQUIRE_RECOGNIZED` left at its strict default.

### P12 part G (2026-11-21) — verify and document (first half: everything except the real purchase run)
**Status: NOT complete.** The real purchase run needs the Play products, which need Udit's payments-profile verification (KYC, being redone with the Aadhaar address). "Step 6 complete" is not written until that run passes.

Done:
- **Gap check of the tests against LLD 05, LLD 14 and the prompt.** The tests written in parts A to F already cover the abuse cases: old entitlement replay (`replayingAnOlderTokenCannotBringBackAMoreGenerousPlan`), clock change (`TrustedTimeTest`, `settingTheClockBackDoesNotBringTheGraceBack`), edited storage (a saved token is used only if it still verifies; a token of another account is refused), old config replay (`aReplayIsRejectedEvenIfTheCacheFileWasDeleted`), many requests (per-user rate limit, circuit breaker, daily cap), refresh-token theft (reuse after 30 s revokes the sign-in), purchase and notification replay (message ids, refunded and revoked are final). The one gap found was the scheduled clean-up jobs: new `server/supabase/tests/part_g.test.sql` (9 checks) runs the jobs' own command text from `cron.job` and proves the 90-day question-log boundary (90 days kept, 91 deleted), 7-day notification ids and refresh tokens, 1-hour rate buckets, and that the usage-period roll-over can run twice.
- **All checks green** (21 Nov 2026): `deno task check` and `deno task test` (78 pass); `supabase test db` (5 files, 131 checks); `deno task test:integration` against the local database (3 pass); `./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleRelease assembleInternal` (build successful, mostly from cache); `tools/check_tokens.sh`; `scripts/check-no-sample-data.sh`.
- **Docs:** `docs/server.md` (new: functions, deploy, secrets, key format, publishing config, jobs, tests); `docs/data-safety.md` and `docs/privacy-policy.md` rewritten for sign-in, the server and the question log; ADR-10 in `docs/architecture.md`; account-deletion page `account-deletion.html` plus a sitemap line in the site repo (local, NOT committed or pushed).

Left for part G second half (needs Udit):
1. Create the five Play products (pro_monthly, pro_yearly, max_monthly, max_yearly, slm_pack), add license testers, set up the Pub/Sub topic and push subscription to `billing-rtdn` (then secrets PUBSUB_AUDIENCE and PUBSUB_SERVICE_ACCOUNT_EMAIL).
2. Real run on the internal track: buy Pro, renew, cancel, refund; Max by admin grant; restore on a second phone; delete account.
3. Publish the prod config (`admin-publish.mjs publish prod --confirm-prod`) and keep `INTEGRITY_REQUIRE_RECOGNIZED` strict (currently strict; sideloaded or emulator builds cannot sign in, so only the Play build can show Plans).
4. Then write "Step 6 complete".

Design corrections and decisions for Udit (vault not edited):
1. LLD 05 section 5 still says Ed25519 and key id `pp-2026-a`; the build uses ECDSA P-256 and keys `dev-1`, `prod-1`, `ent-1`.
2. LLD 14 section 2 lacks `refresh_token`, `rate_bucket`, `server_setting`, `usage_tombstone`, `refund_log`, `rtdn_message`, `config_release` and the column `usage_event.calls`. Its section 4 says the question log is for `open_loop` only; PP-D91 and the build log `route`, `workflow_explain` and `open_loop`, one row per call.
3. Part B point 2 (deleting the account resets the Free allowance) is fixed: a count-only tombstone keeps the month's count. It does mean one non-identifying row per sid survives deletion; the privacy text and the data-safety page say so.
4. **Web account deletion (part B point 4, decided here):** no self-service web form, because a web page cannot pass Play Integrity. `pennypulse.co.in/account-deletion` explains the in-app route, reinstall-and-sign-in for people who lost the app, and an email request that needs the Support ID (we hold no email, so nothing else can find the record). Say if you want a real web form instead; it would need its own Google sign-in path.
5. **The live privacy page is now wrong.** https://pennypulse.co.in/privacy says "no account, no server". It must be replaced with the text drafted in `docs/privacy-policy.md` (reviewed) before the first release that contains step 6. Same for the Play Data safety form (`docs/data-safety.md`).
6. The privacy draft says the AI provider is not allowed to keep or train on questions (LLD: zero retention). Nothing real is sent yet (stub relay); step 7 must make that true or the sentence changed.
7. Open from part F: upgrading Pro to Max creates a second subscription; the question-log opt-out in Settings is not built (`qlog=false` is hard-coded); Max allowance 300 vs Pro 250 is still awaiting your confirmation that it is not a typo.
8. The local clone of the site repo (`pennypulse sites/penny-pulse-site`) is behind GitHub: it has config v3, the server published v4. Pull before committing the new page.
9. The support email address you created is not recorded anywhere yet; the site uses privacy@pennypulse.co.in.

**21 Nov 2026, later: `INTEGRITY_REQUIRE_RECOGNIZED=false` is now SET on the hosted project at Udit's request, so APK, debug and emulator builds can sign in and see Plans. Before real users: run `supabase secrets unset INTEGRITY_REQUIRE_RECOGNIZED --project-ref snrkfyncxakbkgjfbxxy` (back to strict). Item 3 above is no longer true until then.**

P12 next part: G2 (real purchase run; needs Play products, license tester, Pub/Sub)

### P13 phase 0 (2026-11-22) — step 7 plan answered by Udit
- Branch `Penny-Pulse-Phase-2-Step-7`, cut from `Penny-Pulse-Phase-2`; all P13 parts are built here.
- **Direction: step 7 is free for everyone.** Every new feature has its own feature key from day one, the server still counts every use, and moving a feature to a paid plan later is a new plan-matrix version plus a config publish (no code change).
- Plan written in chat: files per part, the 12 `route` tools (ids and word spans only), 19 new actions, 27 starting workflows, 20 vault/code conflicts.
- Answers:
  - (a) `DebugEntitlements` moves to a source set shared by debug and internal (`src/debugInternal`); release keeps `nonDebug`; `verifyNoDebugEntitlements` checks release, with a positive control on internal.
  - (b) A3 yes: a plain Kotlin loop, not Koog. Part I builds I1-I4 and I6 with a fake runtime; I5 (Play AI pack) and the runtime dependency wait until a real model file exists.
  - (c) Trace dot shows status (running `signal`, done `ok`, failed `bad`); where it ran becomes a tag ("This phone" `ok` / "Penny cloud" `hi`), as in design/ai-trace.
  - (d) IBM ICA is OpenAI-compatible: `GET /chat-models/models`, `POST /chat-models/chat/completions` (`model`, `messages`, `stream`; reply `choices[].message`, `usage`). Key received from Udit; it goes ONLY into the Supabase secret `ICA_API_KEY` and is never written to the repo. Still needed: the base URL (`ICA_ENDPOINT`), the Haiku model id, and proof that `tools` and `stream:true` work. PP-Q49, 22 Nov: Udit confirms Penny Pulse may legally use ICA, for testing only; it will be swapped for another provider before launch (a change of adapter and secret, no app update). ICA's retention and region are still unknown, so `privacy-policy.md` must name the real provider and its retention when the swap happens, and no one outside the team uses ICA. The API path prefix is `/chat-models`.
  - (e) No new dependency for parts A-H, J (HttpsURLConnection streams). Part I's runtime and Play AI Delivery come back for approval with versions.
  - (f) Plan matrix version 2: `cloud_allowance` limit null (unlimited) for Free, Pro and Max, and every new step 7 key on for Free; takes effect 1 Dec (Free follows the version in force at the start of the month). Until then the team uses override grants (`server/scripts/grant-tester.sql`). Limits are tested with an override `cloud_allowance` limit 10 on a second account.
  - (g) Question log ON in step 7, with a Settings switch and the switch inside the first-use cloud notice (PP-D60 default on).
  - (h) New feature keys: `chat_logging`, `chat_setup`, `chat_settings`, `ai_trace_detail`, all on for every plan.
  - (i) Approved: `ServerHttp.postStream` (port method), server migration 7 (token daily cap, `question_log.prompt_version`, rate limit counts new requestIds only), `Trace` JSON grows (not Room).
- Vault notes for Udit to update later (not edited): PP-D104 superseded (anonymous sign-in not built; step 6 came first); PP-D105 replaced by DebugEntitlements in debug+internal plus admin grants; LLD 21 §18/§20 and Step 7 Build Guide A4 out of date; THEME §5 dot = status; plus the LLD 05/14 corrections from P12 G.

### P13 part A (2026-11-22) — domain contracts
- **A1 Understanding** (`core/domain/.../domain/ai/`): `Understanding(segments, modelId, confidence)`, `Segment(words: IntRange, intent, fields, ask)`, the 15 `Intent`s (stored names locked by `UnderstandingTest`), sealed `SegmentFields` (Log, Setup, Edit, Delete, None, Question, Setting, Navigate, Help, Learned, AnswerToAsk, OutOfScope) whose fields are only ids or word ranges (`AmountChoice`, `CategoryChoice`, `AccountChoice`, `DateChoice`, `EntryTarget`, `SlotValue`); the one free-text field is `Question.reasoning`, display-only and number-guarded later. `Confidence` is thousandths (Int; no floating point in domain). `Understander` port (`fun interface`, returns `PennyResult<Understanding>`) and `PreparedInput` (words with spans, amount/date/time candidates, categories, accounts, learned hints, recent entries, workflow shortlist, pending ask, `Language` en/hinglish/hi).
- **A2 Sealed proposals** (`domain/review/Proposal.kt`): `Proposal` = Log (the old `ProposedEntry`), CreateCategory, SetLimit, CopyBudgets, CreateAccount, EditEntry (before/after `EntryValues`), SettingChange (`salary_date` maps to `change_salary_date`, the rest to `set_preference`). Each case names its frozen action. `ProposalBatch.entries` is now `proposals` with a `logs` view; port `ProposalStore.replaceEntries` became `replaceProposals`. Every caller migrated (intake, service, validator, Room store, voice review, chat, DevDemo, tests). `ProposalJson` stores each row under its own `action_name` with a per-kind JSON; an unknown name or broken JSON is left out, never guessed. The validator checks Log rows and passes the others through; `ProposalService.confirm` refuses a batch with a ready non-log row (`review_kind_not_savable`) until part G builds those writes; an edit cannot change a row's kind. One row contract: `ReviewRows.row(Proposal)` maps every kind to `ReviewRowUi` (new `ReviewRowKind`, `title`, `detail`); `ReviewForm` draws non-log rows with the same tile, a one-line summary and the amount field where the kind has one. **That non-log look is provisional and has no golden yet**: nothing produces those rows before part G, which reviews it with screenshots.
- **A3 Workflow slots**: `SlotType` (Period, Category, Account, Amount, Words, Count, Direction) parsed from the existing string `Slot.type`; a type this build doesn't know is a validation problem (`unknown_slot_type`), so the workflow is skipped. `Explain.template` documented as a content-library key. Format version unchanged; the frozen samples still pass.
- **A4 Feature keys** (add only): `chat_logging`, `chat_setup`, `chat_settings`, `ai_trace_detail` in `feature-keys.txt`, `FeatureKeys`, and `config/source/test.json` (`free`); `base.ts` regenerated. **The server's plan matrix does not list them yet**, so the gate says Locked for them until part B's migration (plan version 2, everything on for Free) lands. Nothing uses them yet.
- **A5 Konsist**: new `coreAiIsPureKotlin` (empty until :core:ai exists in part C); `DomainBoundaryTest` now also bans floating point under `/ai/` and `/review/`. Existing rules (feature modules never import data, no plan checks) unchanged and green.
- **Schema audit (schema-auditor): APPROVED, no Room change.** `proposal.action_name` / `input_json` are plain TEXT with no CHECK; no query filters on `action_name`; all eight names are in the frozen `action-names.txt`; ADR-16 defines no action list; no Part G table depends on `proposal`. Conditions for part G: (1) recording the ids a setup batch created (for undo, R16) must happen inside the same `atomic.run` as the creates (CLAUDE.md rule 6), with the new fields decoded as optional; (2) `CreateAccount.opening` must be saved as a balance anchor through the account action, never on `account` (ADR-01). Its suggestion to skip a row with broken JSON was applied.
- Tests added: `UnderstandingTest` 5, `ReviewRowsTest` 4, round trip of every proposal kind through action_name + input_json, unknown/broken row skipped, validator pass-through, confirm refuses non-log rows, edit cannot change kind, slot types. Checks green: `./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease` (every existing golden unchanged), `deno task check` and `deno task test` (78 pass), `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh`.

### P13 part B (2026-11-22) — server: the real model relay (code and tests; NOT deployed)
- **Model port** `server/supabase/functions/_shared/model/`: `provider.ts` (`ModelProvider.call(req) -> AsyncIterable<ModelEvent>`: text, tool_call with the RAW argument text, usage; `ModelTimeout`, `ModelFailed(status)`), `ica_haiku.ts` (OpenAI-compatible `POST {ICA_ENDPOINT}/chat-models/chat/completions`, `Authorization: Bearer`, tools as `{type:"function"}`, reads a streamed SSE reply or a whole JSON reply whatever was asked, 20 s for the whole call, one retry on a network error/429/5xx, a failed reply's body is never read), `fake.ts` (scripted, records requests), `route_tools.ts` (the 12 Phase 0 tools; `LOG_TOOLS` subset; `FREE_TOOLS`).
- **Relay** (`_shared/relay.ts`, replaces `stubRelay` in `ai-converse` only): `route`/`log` = one non-streamed call with the tools, the calls go back as ONE delta text `{"calls":[{"name","arguments"}]}` (arguments unparsed: the phone validates, a malformed call passes through); `workflow_explain` = one streamed call, text as written; `open_loop` = the canned stub (step 10). Not counted, decided from the model's answer: settings, navigation, help, learned, short replies, no call at all, `simple_read`, and template workflows (read from the base config's `workflows`; none exist until part F). SSE contract (delta/done/error) unchanged.
- **Prompts** `_shared/prompts/route.v1.ts`, `log.v1.ts`, `workflow_explain.v1.ts`, picked in `prompts.ts`; id written to `question_log.prompt_version`. **Deviation:** TypeScript modules, not `.md` files, so the Edge bundler always includes them.
- **Handler**: request-id state is read first; the rate limit applies to NEW questions only (R21); `ServiceBusy` also when today's tokens reach `ai_daily_token_cap`; tokens are recorded after every call, success or not; prompt version logged.
- **Migration 7** `20261122000007_ai_model.sql` (local only, NOT pushed): `question_log.prompt_version`; `ai_token_day` (RLS forced, 90-day purge job) + `fn_add_tokens`; setting `ai_daily_token_cap` = 2,000,000; `fn_ai_state` returns `tokensToday`/`tokenCap`; **plan matrix v2** effective 1 Dec 2026 00:00 India time: v1 copied, `cloud_allowance` unlimited on every plan, `chat_logging`/`chat_setup`/`chat_settings`/`ai_trace_detail` on for Free, Pro, Max (Phase 0 answer f). Until 1 Dec the team uses `server/scripts/grant-tester.sql` (Max-level override rows per key until a date, by Support ID; a commented block caps a second account at 10 for real Free tests).
- **Scripts**: `server/scripts/ica-check.sh` (from the Mac: lists models, then one tool call and one streamed answer; key from the environment only).
- **Tests**: `model_test.ts` 6 (OpenAI request shape, whole and streamed replies, tool calls joined across frames, gateway ignoring stream, retry rules, timeout, failure body never logged); `relay_test.ts` 14 (route JSON and prompt/tools, log tools, every free case, route + explain = one use, malformed call passed through, timeout not counted + retry counts once, quota edge over the real relay, token cap, ask-back not rate-limited, prompt version logged, open_loop never calls the model, no request/reply text in any log even on failure, missing ICA secret = 500 and nothing counted, template workflow ids); `part_p13b.test.sql` 16. Two older SQL tests assumed v1 was the only seeded version and were adjusted (part A audit count and "before" date; part C "announced" = only the next future version). Green: `deno task check`, `deno task test` 98, `deno task test:integration` 3 (local database), `supabase test db` 147.
- **Not verified (needs ICA access):** the auth header (Bearer assumed), that ICA accepts `tools` and `stream:true`, the model id, and that a Supabase Edge Function in Mumbai can reach the gateway. If ICA rejects `tools`, the fallback is the same calls as JSON text, parsed by the same phone validator.
- **For Udit, in order:** (1) run `server/scripts/ica-check.sh` on the Mac (host + key in the environment; first without `ICA_MODEL` to list models); (2) `supabase secrets set --project-ref snrkfyncxakbkgjfbxxy ICA_ENDPOINT=... ICA_MODEL=...` and `ICA_API_KEY` yourself; (3) say "deploy": then `supabase db push --remote` (migration 7) and `supabase functions deploy` (all functions: `_shared` changed); (4) the first real proof that the deployed function reaches ICA is a `route` call from the phone (part E), or tell me if you want a one-off admin check before that. Next test-channel publish will announce matrix v2 ("plans change on 1 Dec").
- **Live ICA check (22 Nov, from the Mac; key passed in the environment only):** host `https://api.servicesessentials.ibm.com/v1` (`ICA_ENDPOINT`); the model list has `claude-haiku-5-5` (`ICA_MODEL`); `Authorization: Bearer` works; streaming works in exactly the SSE shape the adapter parses (usage in the last frame). The gateway is LiteLLM in front of Claude. **Found and fixed:** with extended thinking on, Haiku used the whole token budget thinking and returned no tool call (`finish_reason: length`), so the adapter now sends `thinking: {type: "disabled"}` and, when tools are offered, `tool_choice: "required"` (test added). The real route prompt and tools then gave the right calls for "auto 250, dinner 300" (two logs, a1/a2, Transport/Food), "food budget kitna bacha" (budget_status_category, Food, simple read), "set theme to dark" (theme midnight), "which mutual fund should I buy" (out of scope, advice), and, after a prompt fix (asked vs paid words, account only when named), "auto wale ne 250 maange, 220 diye" (220). About 3.5 to 7 s and about 5,300 tokens per route call (the tool list is most of it); the 2,000,000-token daily cap is therefore roughly 375 route calls a day. Not yet checked: that the deployed Edge Function (Mumbai) reaches the gateway.
- **Deployed (22 Nov, Udit's go-ahead):** secrets `ICA_ENDPOINT`, `ICA_MODEL` (`claude-haiku-5-5`), `ICA_API_KEY` set on `snrkfyncxakbkgjfbxxy`; migration 7 applied to the hosted database (`supabase migration list --remote` shows it on both sides); all nine functions redeployed. `ai-converse` without a session answers 401 as before. Not yet proven: a real `route` call from the deployed function to ICA (needs a signed-in phone; part E). The ICA key appeared in the chat: ask IBM for a new one and replace the secret.

### P13 part C (2026-11-22) — the privacy floor (LLD 09) in the new :core:ai module
- **New module `:core:ai`** (pure Kotlin JVM, depends on `:core:actions` only; Konsist `coreAiIsPureKotlin` now has files to check). Package `app.pennypulse.core.ai.privacy`. No new third-party dependency.
- **Outbound** (`Outbound.kt`, `PrivacyFloor.kt`): `IdentityScrubber` (emails and UPI ids, Indian phone numbers, any run of 9+ digits (FC-139), the user's names, the Support ID; replaced by digit-free words `[contact]`/`[phone]`/`[number]`/`[name]`), `AccountMasker` (the user's own account names and aliases, whole words, any script, longest first; last four digits only after a cue such as `xx`, `ending`, `a/c`; accounts numbered in list order so `{ACCOUNT_n}` is stable), `CoreMasker` (income-word rule FC-61: the nearest amount within 4 words after or 2 before `salary`/`income`/`ctc`/`pagaar`/`tankhwah`/`तनख्वाह`/`वेतन`..., stopped by a clause break; CORE result fields become `{TYPE_n}`, NOTE and IDENTITY fields are dropped, PUBLIC fields go as formatted values), `TokenTable` (one per request, same value = same placeholder), `PrivacyFloor.shapeOutbound(OutboundParts) -> ShapedRequest` (text, shaped fields, account id -> placeholder map, masked history as stored, table, `KeptItem`s for the trace, grounded numbers), and `OutboundLint.leaks(payload, table, identity)`: the canary check part E must run on the final JSON before sending (amounts of ₹1,000 and more in every spelling, account names, names, emails, phones, Support ID).
- **Inbound** (`Inbound.kt`): `Unmasker.fill` (accepts `{ACCOUNT_1}` and a bare `ACCOUNT_1`; a placeholder this request never sent is reported as unknown, so the answer is not shown), `StreamUnmasker` (holds back an unclosed `{` or a tail that can still grow into a placeholder; keeps the masked reply for the guard and the history).
- **Number guard** (`NumberGuard.kt`, `Numbers.kt`): reads digits with Indian or Western grouping, decimals, k/lakh/crore, Devanagari digits, and skips placeholders. Every number in the MASKED answer must be one the model was given (exact or rounded to the rupee), a count up to 31, or a year; `GuardReport(checked, invented)` feeds the trace. Not read: number WORDS in an answer ("paanch sau"), recorded as a limit.
- **Tests** (14): parts one by one; golden canaries (salary ₹7,31,337, "ZZCANARY BANK" with alias and last four, "Canaryname", email, phone) in en, hinglish and hi never in the payload while a public ₹2,700 still goes; seeded property test, 400 random cases per language (random accounts, names, salary written four ways, balances): lint clean, no name/account/salary/balance spelling left, every placeholder swaps back; stream split at every pair of points equals the whole fill; unknown placeholder reported; guard passes given numbers and blocks an invented one per language. Mutation check: removing account masking, income masking or the identity scrub, or letting the guard pass everything, each fails the suite. The suite runs in `./gradlew test` (CI: part J3).
- **Limits and follow-ups:** amounts under ₹1,000 are not linted (a small balance may equal a typed expense, which may leave); "my bank" is not masked; the income-word list is the built-in default until config carries it (part F); old turns are re-sent in their stored masked form, so an `{INCOME_n}` or `{RESULT_n}` from an earlier request is opaque text to this one (accounts keep their numbers because they are numbered in list order); the "Other transactions" kept chip is added by the caller (part E).

### P13 part D (2026-11-22) — the preparer and amount normaliser (`:core:ai` `prepare/`)
- **D1 `Tokeniser`**: words with character spans; sentence punctuation trimmed, money marks kept ("₹1,250", "250/-", "1.5k", "2x150").
- **D2 `AmountNormaliser`** (+ `NumberWords`): digits with Indian or Western grouping, decimals, k/l/lakh/cr suffixes, ₹/rs/inr prefixes and /-/rs suffixes; number words 1 to 99 plus hundred/thousand/lakh/crore in English, Hinglish (common spellings) and Devanagari (nukta and chandrabindu normalised); dedh, dhai (whole) and sawa, saade, paune (fractions), also straight before a multiplier ("सवा सौ" = 125); "two fifty" = 250, "twenty five" = 25, "two hundred and fifty"; words and digits mixed ("2 hazaar", "1.5 lakh"); Devanagari digits. Hindi words are read only in Hinglish/Hindi messages, and everyday words that are also numbers ("do", "saath", "teen", "char", "das", ...) count only before a multiplier. `strong` when ₹/rs/rupees/रुपये is next to the amount (new field on the domain `AmountCandidate`). Computed candidates (after the written ones): products ("2x150", "2 x 150", "3 chai 15 wala", "2 coffee 150 each") and the remainder for "rest/baaki/बाकी" when the first amount covers the others. A number that is part of a time is not an amount.
- **D3 `DateNormaliser`**: aaj/today, yesterday, tomorrow, "day before yesterday"; kal and parso by the message's tense (past verbs = yesterday, future verbs = tomorrow, no verb = both, FC-143); weekdays in all three languages (most recent, today included; next one when the message is about the future; "last/pichle" and "next/agle"); times ("9 pm", "8:30am", "21:00", "raat 9 baje", "subah 8 baje", "रात 10 बजे").
- **D4 `Preparer.prepare(PrepareRequest) -> PreparedInput`**: ids a1.., d1.., t1..; the user's categories and accounts as given; learned words that appear in the message (at most 20); recent entries (at most 5); the workflow shortlist by word overlap with the examples in every language (at most 8, none when nothing overlaps). Language comes from the caller (the user's setting).
- **D5 fixtures** (new frozen format `NormaliserFixtures` in `:core:formats`, doc `docs/formats/normaliser-fixtures.md`): `core/formats/src/test/resources/normaliser/en.json` 112, `hinglish.json` 116, `hi.json` 102 cases, today 2026-11-22. Expected values come from hand-written truth tables in a generator (kept outside the repo), never from the Kotlin code. Cases include FC-127 to FC-137, FC-143, FC-146, FC-152, FC-168, "auto wale ne 250 maange, 220 diye", "ke saath", "de do".
- Tests: `NormaliserFixturesTest` (all 330 cases exact: amounts in order, computed, dates, times, strong), `PreparerTest` 6, `NormaliserFixturesFormatTest`. Mutation check: saade as +1/4, "saath" always a number, and past "kal" as tomorrow each fail the suite. Full gate green (`ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease`, tokens, sample data).
- Found on the way: `ChatViewModelTest.eachRefusalFromTheRelayIsItsOwnNote` (P12) failed once in a full run and passed three times alone and in the next full run: a timing-flaky test (`runBlocking` + `await`). Not changed here; to fix when part H rewrites the chat view model.
- Limits: "2.5" for a ₹2,500 bill stays ₹2.50 (the model decides, FC-129); ranges ("300-400", "ek do sau") are not split (ask-back ASK_WHICH_AMOUNT); dates written as "19 Nov" or "19/11" are not read yet; foreign currency (FC-138) is not converted.

### P13 part E (2026-11-22) — the harness core (branch `Penny-Pulse-Phase-2-Step-7-Part-E`)
Plan approved by Udit with every recommendation: (1) plan as written; (2) a fixed settings / screens / periods / help list in code (`RouteCatalog`), acted on in part G; (3) tasks for parts F/G go to ports whose default replies "I can't do that from chat yet"; (4) ask-back, refusal and template texts in code for en / hinglish / hi, moved to the content library in part F; (5) `qlog` stays false until part H builds the Settings switch and first-use notice; (6) recent entries go to the cloud as id, category and date only (no amount, no note); (7) `WordMasker` added to the privacy floor; (8) `CategoryOption.archived` added (domain data class, default false). No Room change, no new dependency, the only shared-port change is the approved `ServerHttp.postStream`.
- **E1 cloud understander.**
  - `:core:auth`: `ServerHttp.postStream(url, body, bearer, onLine)` (a default that reads the whole reply, so test fakes need nothing; `UrlConnectionServerHttp` streams line by line, same HTTPS / no-redirect / 1 MiB rules) and `ServerClient.postStream` (same refresh-once on 401). `ServerClient.postText` and `toTextResult` removed (only the stub asker used them).
  - `:core:aicloud` (now `api(:core:ai)`): `SseReader`; `AiConverse` (one ai-converse call: integrity bound to `requestId:purpose`, `qlog:false`, retry once on a cut connection with the SAME id, 409 `RequestIdReused` = the question again under one new id, every server code mapped to a `Stop`, allowance into `UsageTracker`); `RouteRequest` (privacy floor → the route body the server prompt expects: masked `question` and `words`, amounts/dates/times as `{id, words}` with no values, categories with masked names, accounts as `ACCOUNT_n`, recent `{id, category, date}`, workflows, settings, screens, periods, help, learned words, `pending_ask {template, asked}`, masked turns, language; then `OutboundLint.leaks` on the exact `{body, context}` payload); `RouteReplyParser` (`{"calls":[...]}` → `Understanding`; a call that does not parse, has an unknown tool, a wrong type or a missing field is UNCLEAR for its own words; a broken call with no words is the whole message when alone, else dropped; `ACCOUNT_n` mapped back); `CloudUnderstander` + `CloudUnderstanderFactory` (one per question, so one request id and one token table; a lint hit means nothing is sent and the trace says why); `PhoneContext` (categories, live accounts, learned words, learned account words as account aliases, the current period's last 5 entries, identity = display name, Google email, Support ID); `AiCloudModule` provides the `Harness`. `AppVersion` comes from `:app` `ServerModule`.
  - **Removed:** `CloudAsker`, `DefaultCloudAsker`, `CloudAskerTest` (cases carried into `AiConverseTest`).
- **E2 `UnderstandingValidator`** (`:core:ai` `harness/`, LLD 21 §5.5/§5.6): segments in range, ordered, overlaps trimmed, empties dropped, a second part with the same amount dropped; fields must fit the intent (else UNCLEAR); amount not a candidate → empty + `ASK_MISSING_AMOUNT`; any ask on a LOG row empties its amount (money is never guessed); unknown / archived / wrong-direction category → none + flag; unknown account → not said; transfer to the same account → `to_account` emptied (FC-150); new-category words must be in the message and not an existing category or learned word; note and slot words outside the message dropped; workflow must exist, be runnable and pass `canUse(featureKey)`, else none fits; a `why` line with a number the user did not give is dropped (number guard); edit/delete target not offered → `ASK_WHICH_ENTRY`; settings, screens, help and learned ids must be from the lists; an answer with no open ask is UNCLEAR, an amount reply that is not a candidate is "restated".
- **E3 `Router`**: answer-to-ask first, then all LOG rows as one `Propose`, then the rest in message order; a question in the same message as a log waits for the form (R8); no workflow → "I can't answer that yet" + 3 chips; out of scope → the §12.3 refusal (advice gets the `savings_month` chip); not-a-log → template; any unclear part → one "I didn't get that" at the end; a greeting next to anything else is dropped (FC-169). Rows: amount from the candidate, category or "New category: Kapda", the account said or the default (flagged as a guess), the date candidate or today (R14), note words. **Transfers by chat wait for part G** (`Proposal.Log` has no destination account), as do setup, edit, delete, undo, settings, navigation, help and learned words; `chat_logging`, `chat_setup` and `chat_settings` are checked before each.
- **E4 `AskBack`** (§9): `HarnessTexts` holds the 7 ask templates, the second-ask chips, the §12.3 refusals, the template replies, the 3 suggestion chips, the not-paid and R8 notes, each in en / hinglish / hi (**drafted by Claude: please review the Hinglish and Hindi wording**). First ask = text + amount chips; second = chips only ("Paid ₹250 · Paid a different amount · Didn't pay"); then parked. Reply rules: amount or "paid" with one amount → filled (not learned, §13); not paid → row removed with a note; defer → parked; restated → asked again once. One open ask per batch, the next row's ask starts when it ends; a new log while asking joins the batch and keeps the ask; anything else, or 10 minutes, parks it.
- **E5 `ConversationState`**: last 3 masked turns (reset after 6 idle hours), open and queued asks, open batch (R9: `ProposalIntake.append` fills the open batch up to 15 rows, then new batches), last saved ids, last workflow, the waiting question (answered on Save/Discard via `Harness.formClosed`, after 2 minutes via `waitingDue`, or before the next message, with "This doesn't include the N entries waiting to be saved" when rows still wait).
- **E6 events**: `HarnessEvent` = StepStarted / StepFinished / StepFailed (step name, `PHONE`/`CLOUD`, tool, result line, elapsed from the injected clock), Sent (the exact payload), Kept, Reasoning (only a returned `why`), Proposed, Asked, Replied (+ chips), Waiting, Stopped (`Stop`), Done. Steps: prepare → privacy (reported by the cloud adapter with its real start/end) → understand (cloud) → check → route → propose / ask / answer. `TraceRecorder.fold` maps them onto the existing stored `Trace` (no JSON change yet; part H grows it). `KeptItem.OTHER_TRANSACTIONS` added; a route request always reports balances, notes and other transactions as kept.
- **Chat migrated**: `ChatViewModel` takes the `Harness` instead of `CloudAsker`/`FeatureGate`; it writes a run into the thread when it ends (form message with the trace, Penny's lines for asks and replies, a note for a stop), schedules the 2-minute R8 timer, tells the harness when a form is saved or discarded, and asks again after a needed sign-in. New notes `privacy` ("Something in that message has to stay on your phone, so nothing was sent.") and `app_locked`. A message is gated on `cloud_allowance` first; Hidden/Unsupported now show the Locked note.
- **Tests** (all new, all green): `HarnessTest` 24 (AI-U01, AI-U02 incl. same request id, AI-U03, R1, R4, R8 ×3, R9, R14, R15, R21, gates, cloud stop, refusals, 6-hour reset, trace pairs), `UnderstandingValidatorTest` 15 (every §5.5 row), `WordMaskerTest` 4, `AiConverseTest` 11, `CloudUnderstanderTest` 7 (body shape, golden canary in en / hinglish / hi: salary, account, name, email, phone, Support ID, note never in the request; lint hit = nothing sent; reply parsing), `ProposalServiceTest` +2 (append), `ServerClientAndStoreTest` +2 (`postStream`), `ChatViewModelTest` rewritten 11 (incl. "nothing written before Save"). §19 rows outside part E: R2, R3, R11, R13 (part F), R16 (G), R17 (step 10), R10 (I).
- **Checks** (this session ran on Windows): `ktlintCheck`, `detekt`, `assembleDebug`, `assembleInternal`, `assembleRelease`, `tools/check_tokens.sh` and `scripts/check-no-sample-data.sh` green; every test of the changed modules green (`:core:ai`, `:core:aicloud`, `:core:actions`, `:feature:chat` incl. its screenshots; `ChatViewModelTest` 3 runs in a row). **Windows-only failures, identical on the untouched base commit `75fb16d` (checked in a clean worktree):** Konsist `ArchitectureTest` 4 (its file filters use `/`, so on Windows they find no files; `coreAiIsPureKotlin` therefore checks nothing here, and `:core:ai` was checked by hand: no Android/DI/data imports, no floating point, no system clock), DataStore/file-rename tests in `:core:auth` 2, `:core:entitlements` 2, `:core:config` 5, `:core:data` 1, `:core:backup` 2, and `:feature:records` `StoreScreenshotTest.records`. Please run the full gate on the Mac before merging.
- The P12 flaky chat test is gone: the rewritten `ChatViewModelTest` cancels and joins each view model's scope before resetting `Dispatchers.Main` (the race behind `eachRefusalFromTheRelayIsItsOwnNote`).
- **Gaps and follow-ups:** language is English until a language setting exists (so templates show in English); the domain `Account` has no default flag, so "not said" leaves the account empty for the form to fill; workflow examples are sent as written, so an example naming an account the user has makes the lint refuse the request (part F should keep account names out of examples); the live trace, chips and the ask-back UI are part H (until then a run appears when it ends, chips as text); a row joined to an open batch adds no new chat message; the server is still not proven to reach ICA from a signed-in phone (first real `route` call); `chat_welcome_body` still says answers arrive later (part H).

P13 next part: F

### P13 part F (2026-11-22) — actions, workflow runner, starting workflows, templates (branch `Penny-Pulse-Phase-2-Step-7-Part-F`)
Udit's answers: (1) the 13 reads the workflows need now; navigation and writes (`open_screen`, `undo_last_batch`, `forget_learned`, ...) in part G; (2) template lines in the bundled library AND both source files (prod.json unpublished), so `ConfigSourceFilesTest` keeps all three identical and the phone has them offline; (3) part E's lines moved into the content library too, the code keeps them as the last fallback; (4) workflow files only in `test.json`, nothing bundled; (5) the cloud explanation is built now; (6) charts are built from step results now (drawing is part H). Udit also asked for the vault read end to end and the gaps and edge cases handled: they are listed below.
- **F1 new reads** (`:core:actions`, all `READ`, `reads_basic`, not lock-safe, each field with its own sensitivity; `action-names.txt` add-only, 46 names; `ActionsModule`; `CatalogueTest`): `safe_to_spend` (Home's figure, CORE as SPENDABLE; optional amount gives a band within/over today), `days_left_in_period` (pace clock, today counted; budget left and per day, rounded down), `spending_by_account` (names CORE), `spending_by_day` (days up to today, weekday/weekend averages per day passed, rounded down; Saturday and Sunday are the weekend), `category_trend` (N periods, oldest first, UP/DOWN when the latest differs by more than a tenth from the average before), `biggest_entries`, `unusual_entries` (the mistake check's category rule D: at least 5 times the median and 4 spreads above, from 5 entries; nothing before then), `logging_gaps` (from the period's first logged day to yesterday), `last_entries` (current and previous period, newest saved first), `no_spend_days` (the confirmed count, as Post-Log Insights; dates are not stored, so the chart is a figure, not a calendar), `streak_status`, `list_open_proposals` (counts only), `list_learned` (word NOTE, target CORE). `WorkflowReadsTest` 11 on invented data.
- **F2 runner** (`:core:ai` `workflow/`, now `api(:core:formats)`): `WorkflowLibrary` (a file runs only if it validates, `minAppVersion` ≤ this app, every step's action is in the catalogue and has a binding, and it says how it answers; else it is skipped and the question gets "I can't answer that yet"), `WorkflowBindings` (21 actions: step args → input, result → template values, privacy-tagged fields with the action's own sensitivity, chart series, template variant, empty reason; conclusions stay in the actions), `StepArgs` (`this`/`last`/`last_2` periods; category ids go to actions by name), `Visuals` (LLD 11 limits; HBAR/DONUT fold into "Other"; a chart that fails validation is left out; `PERCENT` in hundredths), `WorkflowRunner` (slots from the understanding checked against their type; a slot left out keeps the last answer's value for the same workflow, §8.11; one trace step per action with channel AGENT; all steps empty → "No entries for that period yet" or the no-budget line, no cloud, FC-177; a failing step → "couldn't work that out"; a template answer or one cloud explanation under the question's request id, PP-D48; no explanation → the template line + "Here are the numbers. Penny's explanation needs Penny cloud.", R3). Harness: `QuestionAnswerer`/`ChatTasks` now get a `RunTrace` (their own steps with harness ids) and the answerer returns its slots (kept as `lastWorkflow`); `Replied` carries the chart; the chat stores it with the answer.
- **Explanation** (`:core:aicloud` `CloudExplainer`, purpose `workflow_explain`): results through the privacy floor (CORE → `{RESULT_n}` etc., notes dropped), canary check on the exact payload, then on the reply: sentences recommending a product removed with the "explains, doesn't recommend" line, cut after 4 sentences, number guard, unknown placeholder check, fill. Any failure shows the numbers instead (no rewrite round yet). No profile card yet.
- **F3 content** (`ContentType.TEMPLATE`, add-only; `docs/formats/content.md`): 310 template items = 103 keys in en, hinglish and hi (workflow answers and variants, chart titles, part E's lines) plus `note.waiting_one` in English; `Texts` resolves the user's language, then English, then the built-in line, and never shows a half-filled line. **Hinglish and Hindi are drafted by Claude: please review.**
- **Starting workflows** (`config/source/test.json` `workflows`, 26 files, `minAppVersion` 0.3.0): T (template, free, H6): balance_all, safe_to_spend_today, spend_in_period, budget_status_category (all `reads_basic`), budget_tight, where_money_went, biggest_spends, savings_month, daily_average, days_left_plan, by_account, spent_on_words, logging_gaps, no_spend_days, streak, review_waiting, what_learned. E (explanation, counted): budget_health, compare_last_month, category_trend, overspend_why, unusual_spends, savings_trend, weekday_weekend, month_summary, can_i_spend. **Left out:** `plan_next_month` (a write: part G) and `affordability` (step 14). Generator kept outside the repo (session folder), as in part D.
- **Server:** `config-publish/base.ts` regenerated with `sync-config-base.ts` (additive; the relay now knows the 17 template workflows and does not count them); new prompt `workflow_explain.v2` in force (names the body; follows the workflow's `instruction`). `relay_test` +1. `deno check`, `deno lint`, `deno task test` (99 pass) green; `deno fmt --check` fails on this Windows checkout only because of CRLF line endings.
- **Checks (Windows):** `ktlintCheck`, `detekt`, `assembleDebug`, `assembleInternal`, `assembleRelease`, `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh` green; every test of the changed modules green. The only failures are the same 17 Windows-only ones recorded in part E, identical on the base commit (Konsist 4, DataStore/file renames, the records screenshot); Konsist's action-coverage and `:core:ai` purity rules were checked by hand (46 actions provided and in `CatalogueTest`; no Android, DI, data or floating point in `:core:ai`). Please run the full gate on the Mac before merging.
- **Tests:** `WorkflowRunnerTest` 16 (all 26 shipped workflows runnable; each answers in en, hinglish and hi with every number one its actions produced and its chart valid; templates in all three languages; part E lines unchanged; slots and periods; follow-up keeps the last slot; unknown/archived category → default; no data and no budget → template, no cloud; variants; explanation with CORE results marked CORE and the same request id; no cloud → numbers + line; failing step; locked workflow; files this app cannot run skipped; versions), `CloudExplainerTest` 7, `WorkflowReadsTest` 11, `CatalogueTest` extended, `ConfigSourceFilesTest` (templates in three languages; the "English only" rule now applies to quotes and insights only), `HarnessTest` (+ follow-up slots kept).
- **Gaps and edge cases handled:** no budget, no previous period, an empty period, an archived or unknown category, CORE values in charts (marked) and explanations (placeholders), savings compared by share of income only (amounts are private), "this month is not over yet" in the comparison instruction, Hindi answers keep ₹ and digits as the app shows them, rounding always down for per-day amounts and half up for percentages. **Still open:** the language setting (answers follow English until it exists); `compare_months` compares the whole of last month with this month so far (the instruction says so; a "same point last month" read would be better); the profile card for explanations; no-spend days as dates; medium-confidence "Did I get that right?" (step 10).
- **For Udit (F4):** (1) `node server/scripts/admin-publish.mjs publish test` on the Mac (the app then picks up the workflows and templates); (2) say "deploy": `supabase functions deploy` (base.ts and prompt v2; until then the server counts template answers and uses prompt v1 for explanations). Nothing was deployed or published here.

### P13 review fixes for parts E and F (2026-11-22, branch `Penny-Pulse-Phase-2-Step-7-Fixes`, cut from `Penny-Pulse-Phase-2-Step-7-Part-F`)
Both parts were reviewed end to end (full gate on the Mac, a probe of what each explanation workflow sends to the cloud, a live read of every file). Everything below is fixed and each fix has a test that was shown to fail without it (mutation check).
**Part E**
- `RouteReplyParser`: a reply with no `calls` array (`{}`, `{"foo":1}`) threw a NullPointerException; it now gives one UNCLEAR part for any reply that is not `{"calls":[...]}`. Garbled "§" in a comment fixed.
- `UnderstandingValidator`: a part whose range only ENDED past the last word (an end-exclusive slip) was dropped whole, so a valid parse became "I didn't get that"; it is now cut back to the last word and flagged `OUT_OF_RANGE` (a part that STARTS outside is still dropped).
- `Harness`: the masked turn was added to the history before the cloud call, so a failed call that was asked again left it twice; it is added only after the model answered.
- `ChatViewModelTest.eachCloudStopIsItsOwnNote` (and `aMessageThePlanDoesNotIncludeIsKeptButNeverSent`, same pattern): `newChat()` plus `await { items.isEmpty() }` returned at once (the first state is already empty), so a case could read the previous case's note. They clear the store directly. Under 2x CPU load the original file failed 1 run in 6; the fixed one passed 6 of 6 (and 6 of 6 unloaded).
- `ServerHttp.postStream`: read timeout 30 s (was 20 s, the same as the server's total model budget, so a slow answer timed out on the phone just before the server delivered it). Not unit-testable (a socket constant).
- Waiting line "1 entries" in Hinglish and Hindi, and the English-only singular that gave Hinglish/Hindi users an English sentence: see plurals below.
**Part F**
- `can_i_spend`: the verdict (`band`, public) was only used to pick a local line, so the cloud never saw it and could not say whether the amount fits; it is now a public result `s1.band` (`within` / `over`).
- `category_trend`: the trend compared the month IN PROGRESS with whole months, so early in every month every category read "down". `CategoryTrend` now has `lastComplete` and `thisSoFar`; the trend is the last COMPLETE month against the complete months before it (null with fewer than two). Binding values `last_month` / `this_so_far` replace `latest`; the local templates (up, down, plain, new `first`) and the instruction say so; `savings_trend`'s instruction now says this month is not over.
- Plurals: the template syntax gains `{name|one|many}` (`{count} {count|account|accounts}`, verb inside the forms in Hindi, `#` = the number); 13 keys changed in en/hinglish/hi, the English-only `note.waiting_one` is gone; documented in `docs/formats/content.md`. "1 days", "1 accounts", "1 entries" no longer appear.
- Advice filter (`CloudExplainer`): wider product and recommend patterns in en/hinglish/hi ("consider buying gold", "kharidna chahiye", "सोना खरीदना चाहिए"...) with a keep-list proving descriptions of the user's own numbers ("you bought gold for 5,000 rupees") are not cut. Heuristic only; the server prompt is the first line of defence.
- Weak F test replaced: the 26 exact English answers are pinned (each checked by hand against the canned action results), and a second test requires every language to show the same set of figures as English. It does not check the ORDER of two figures in a line.
- Seeded-database tests (F1 asked for them): `WorkflowReadsOnRealDataTest` (:core:data, 12 tests) builds the 13 new actions from the real repositories over in-memory Room, as `ActionsModule` does, and runs them through `ActionExecutor` on the AGENT channel with a seeded month (28 Jul to 27 Aug, today 11 Aug; expected values worked out by hand; Home and the Budget board are read back as cross-checks). No wiring bug was found. Test-only project dependencies added to `:core:data`: `:core:actions`, `:core:rules` (for `StatsUpdater`, which `unusual_entries` needs).
- **Found while proving the fixes:** the content tests read `config/source/*.json` and the bundled library at run time, outside Gradle's tracked inputs, so after a content-only change Gradle restored the test result `FROM-CACHE` and the guarding tests could stay green on stale data (this hid a mutation for a while). The files are now declared test inputs in `:core:ai` and `:core:formats`.
- Regenerated `server/.../config-publish/base.ts` (content changed); `deno task check` and `deno task test` (99) green.
**Checks:** `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease` green on the Mac (release lint-vital skipped: it hung in a fresh worktree earlier and was not run here; run a normal release build once). Counts: `:core:ai` 94, `:core:aicloud` 28, `:core:actions` 109, `:core:data` 226, `:core:formats` 50, Konsist 10, `:feature:chat` 22. Mutation check: nine deliberate breaks (parser cast, span rule, history order, plural form, trend periods, band, advice patterns, gaps day, a Hindi template figure), each caught by its test.
**Not done (and why):** the chat's allowance line is still keyed to `open_loop` while the harness gates on `cloud_allowance` (they only differ if the keys are moved apart; Part H rewrites that screen); the explanation's profile card is still empty; `compare_months` still compares last month in full with this month so far (the instruction says so); no Windows (CRLF) line endings were committed in either part. Nothing was deployed or published: F4 is still Udit's (deploy the functions first, then `admin-publish.mjs publish test`).
**Profile card (22 Nov, Udit approved the recommended three fields; S7-C16 grows by exactly this):** an explanation request now carries `profile: {encouraging_only, streak_days, months_using}` (was empty). `encouraging_only` = the quotes setting is "encouraging only"; `streak_days` = Home's current streak; `months_using` = whole months since the profile row was made (new optional `Profile.createdAt`, from the existing `created_at` column: no Room change). Not sent: name, intention, income, balances, account names, buckets, other settings. The number guard now counts the card's two numbers as given ("your 45 day streak" is not invented, 46 still is). `ProfileCard` lives in `:core:ai`; `PhoneContext` reads the three values (quotes setting, `HomeReader`, profile). Server prompt `workflow_explain.v3` explains the fields (v2 stays in the repo, no longer in force). Tests: `ProfileCardTest` 4 (whole months, India time zone, unknown/future = 0, streak never negative), `CloudExplainerTest` +2 (exactly the three keys and nothing else about the person; guard), server `relay_test` +1 (v3 in force and logged). Mutation check: dropping a card field and dropping the card's numbers from the guard each fail a test. Privacy policy and data-safety drafts name the card; Part L rewrites them with the real provider. Full gate green again.
**Deployed (22 Nov, Udit said "deploy"):** all nine functions on `snrkfyncxakbkgjfbxxy` from branch `Penny-Pulse-Phase-2-Step-7-Fixes` (the first attempt stopped on a Supabase API transport error at `config-publish`; the retry deployed everything). This puts in force: the 17 free template workflows in the server's `base.ts` (template answers are no longer counted), `workflow_explain.v3` and the profile card. Hosted migrations 1 to 7 were already applied; nothing pending. Unauthenticated calls to `ai-converse`, `config-publish` and `entitlement` answer 401. **Still Udit's:** `node server/scripts/admin-publish.mjs publish test` (password and authenticator code in pop-ups); until then the phone has no workflows, so every question gets "I can't answer that yet".
**Test channel published (22 Nov, Udit signed in as admin):** `admin-publish.mjs publish test` (dry run first) wrote config version 6 (matrix version 1, key `dev-1`, 18 features, no kill switches) to the site repo as commit `b6728f3f`; `https://pennypulse.co.in/config/v1/test.json` serves it (checked: 26 workflows, 312 templates, channel test). Debug and internal builds pick it up on app open or within 6 hours. **Testing needs before 1 Dec:** the hosted plan matrix is still v1, which has no `chat_logging`, `chat_setup`, `chat_settings`, `ai_trace_detail` and limits `cloud_allowance` to 10 for Free, so a tester account needs `server/scripts/grant-tester.sql` (Support ID from Settings, Account) or the gate locks those keys. Matrix v2 (everything on, no limit) starts 1 Dec 2026 India time.

**Sign-in failure found and fixed (22 Nov):** the server's log showed `integrity refused: binding` on every `auth-exchange` (emulator and a real phone). Google had issued the ID token and had decoded the Play Integrity token, so it was not OAuth; the server's strict string compare of the binding failed. `integrity.ts` now compares the two as bytes (padding and URL-safe or standard base64 are the same value), and logs only the length and first 6 characters on a mismatch. `identity_test.ts` covers padded and standard spellings accepted and a different hash still refused. Deployed `auth-exchange` and `ai-converse` (not `refund-pack`, which shares the check). **Why chat logging says "Cloud questions are part of a paid plan":** `chat_logging` is not in the hosted matrix v1 for Free, and the signed-in entitlement token is authoritative, so the harness stops with `Stop.Locked`, whose note names cloud questions whatever key was locked. A tester grant (`server/scripts/grant-tester.sql`) or matrix v2 (1 Dec) clears it. The wording is part H's.

## P13 part G, slice 1: settings, navigation, help by chat (22 Nov)
Written: `ChatSettings` (`:core:actions`): one mapping from a setting key and value to its action, apply-with-Undo that remembers the old value, undo (a second undo, or one after the person changed it again, does nothing), and save for a confirm card. `ChatTaskRunner` (`:core:ai`, replaces `ChatTasks.NOT_YET` for SETTING, NAVIGATE, HELP): the three classes of LLD 21 §7.4 and rule H9. Apply class (theme, quotes, insights, mistake check, reminder, quiet hours off, chat background) runs at once through `set_preference` with a proposal as the confirmation and a toast with Undo. Confirm class (monthly income, salary date) never writes from chat: it becomes a `SettingChange` card in the review form, and `ProposalService.confirm` now saves those cards through `ChatSettings`. Open-screen class (app lock, backup) and every account-level screen (new ids `account`, `delete_data`, plus `plans`, `backup`) only emit `OpenScreen`; the host navigates, nothing else runs. Help cards for the 11 topics, in English, Hinglish and Hindi, built in (`ChatTexts`) with the content library able to override the same keys.
Tests: `ChatSettingsTest` (7), `ChatTaskRunnerTest` (12: one per class, every catalogue setting follows its class, the account-level screens write nothing, every topic and screen has text in all three languages), `ProposalServiceTest` (a saved card runs its action with the card as confirmation; without the engine a card cannot be saved), `ChatViewModelTest` (Undo toast and Undo; account-level request only opens the screen). Check: making the confirm class or the open-screen class call `apply` fails 3 tests. Full unit suite, ktlint and detekt green.
**Not done in G yet:** setup by chat (AI-U06: categories, limits, copy last month, account), edit and delete and undo of entries (AI-U07, R16), forget learned words. The review form already draws those row kinds; `ProposalService.confirm` still refuses them, and the validator passes them through. Part H still draws chips (the help card's "Open ..." button and the Undo chip are carried in the event; the Undo reaches the user as a toast). The route prompt does not yet tell the model that delete-all-data, delete-account and sign-out mean the `delete_data` and `account` screens (needs `route.v2`).

### P13 part G, slice 2: setup by chat (AI-U06) (22 Nov)
`Router` turns SETUP parts into one `Task.Setup` ordered new categories and accounts, then one "same as last month", then the single limits (so a limit the person named overrides the copied one); a limit for a name that does not exist yet names a new category; an amount never said stays empty and the form asks; an account type the app does not offer falls back to bank; the income split is not a row (the runner still says "not yet"). `Harness` gates it on `chat_setup` and puts the rows in the chat's one open form (R9). `ProposalValidator` now checks setup rows at propose time and again on Save: "Gym" when Gym exists is kept and marked "already there" (skipped on Save), a limit needs a real expense category (income, archived, unknown are emptied and flagged, ADR-05) and an amount in range, "gym 2k" naming an existing category is that category's limit. `ChatSetup` (`:core:actions`) saves them inside the batch's one transaction through `create_category`, `create_account`, `copy_budgets_from_last_month`, `set_budget` with each row as the confirmation; a refusal rolls the whole batch back. `CategoryMaker` is the category creation moved out of `ProposalService` so logging and setup share it. The chat form now passes a typed limit amount to its row before Save.
Tests: `SetupRoutingTest` (5), `ProposalValidatorTest` (+3), `ProposalServiceTest` (+2: order of actions, confirmations, new category id used by its limit), `HarnessTest` (+3: one form in order, joins the open form, locked without `chat_setup`). Check: saving the limits before the copy fails a test. Full gate green.
**Known edge:** "add Gym" and "gym 300" in one message creates Gym twice, so Save is refused and nothing is saved (atomic); the form shows the error. **Not done:** `EditEntry` rows, delete confirm and undo (slice 3).

### P13 part G, slice 3: edit, delete, undo by chat (AI-U07, R16) (22 Nov)
`EntryDesk` port (`:core:ai`, adapter `ActionEntryDesk` over `search_transactions`, the logger's lookup and `delete_transaction`). **Edit:** `ChatTaskRunner` finds the entry (named by id, "the last one" = last saved, or a search with exactly one hit; none or several get a plain reply, never a guess), changes only the field the person named from a candidate or option the phone supplied, and puts an old to new `EditEntry` row in the form; `ProposalService.confirm` saves it through `edit_transaction` with the row as confirmation. An edit that changes nothing says "already like that". **Delete:** the runner only emits `ConfirmDelete`; the view model holds it as `deleteAsk` and `ChatHost` shows the shared `PennyConfirmDialog`; `delete_transaction` runs only after Yes, with the dialog as confirmation; No keeps the entry. Deleting a category, account or limit opens its own screen (`categories`, `accounts`, `budget`). **Undo:** inside five seconds of a save, "undo that" takes the batch back with no dialog; later it becomes a delete of the last saved entry with the dialog; nothing recent says so. `ConversationState` now keeps the last saved batch and its time. `ProposalService.undo` refuses a batch that holds anything but logged entries (`review_not_undoable`) and `SavedBatch.undoable` is false for those, so the save toast offers no Undo that would leave an edit, a setting or a setup in place while saying it was undone.
Tests: `ChatTaskRunnerTest` (21 now: edit old to new, last means last saved, no change and no entry, search needs one hit, delete only raises the dialog, category/account/limit only open screens, undo inside and after five seconds, nothing to undo), `ProposalServiceTest` (+2), `ChatViewModelTest` (+1: the dialog's No deletes nothing, its Yes deletes once). Check: a runner that deletes itself fails 2 tests. ktlint, detekt, all unit tests and `assembleDebug` green.
**Part G is built except:** forgetting learned words (`forget_learned`; not in the prompt's G1 list), the income split by chat (opens Budget later), the route prompt `route.v2` (delete-all-data, delete-account and sign-out wording), chips drawn in the thread (part H), and a phone check of the whole of G on a signed-in debug build (part K). Matrix v1 still locks `chat_logging`, `chat_setup` and `chat_settings` for Free: a tester grant or matrix v2 (1 Dec) is needed to try any of it.

### P13 part H (2026-11-22) — chat UI and the live trace (branch `Penny-Pulse-Phase-2-Step-7-Fixes`)
Udit's answers this session: (1) `CloudSink` gets two methods with no-op defaults, `replied(text)` and `retried(reason)`; (2) follow-up chips and "Did I get that right?" live in memory only (latest answer), no Room change. No new dependency, no Room change, no server change.
- **H1 live trace** (`TracePanel` rewritten in `:core:ui`, layout `design/ai-trace`): header with a status dot (`signal` pulsing while running, `ok` done), "Working · <step>…" or "Worked 3.4 s · 6 steps · 2 cloud calls · private details stayed on this phone", and "private" with a lock. Steps: dot + rail by status (done `ok`, running `signal`, failed `bad`; Phase 0 answer c), friendly name, tag "THIS PHONE" `ok` / "PENNY CLOUD" `hi`, real time ("38 ms", "1.6 s", "running…"), tool in mono `hi`, ⎿ result. Tap a step: phone steps show the tool call, "What came back" (the step's own formatted values) and "Worked out by the app's code, not by AI", with "Ran on this phone · N ms" / "Nothing sent for this step" chips; cloud steps show "Sent to Penny cloud · exactly this" (`hi` box, placeholders as `soft` chips), "Kept on this phone" chips, "What came back" (the raw reply, before the swap), "Then, on this phone" (each placeholder → value, number guard counts), a "PENNY CLOUD · 1.9 S" chip, "One request id for the whole question, so it counts once at most" and the model line. Reasoning lines are drawn only from a `Reasoning` event (the model's `why` field). Open while running, collapsed when done, reopened by tap. Running dot pulses 0.8 s unless Remove animations is on.
- **Trace data** (`Trace`/`TraceStep` in `:core:domain`, `trace_json` grows, not Room): step `status`, `ms`, `data` rows, `cloud` (`CloudDetail`: sent, kept, reply, swaps, checked, invented), `reasoning`, `retry`; `Trace.cloudCalls`, `Trace.running`. Rows written before part H decode as done steps with no detail. New events: `StepData` (workflow runner, each step's plain values), `CloudReply` (route via `CloudSink.replied`, explanation directly), `Swapped` + `Guarded` (explainer), `Retrying` (marks the next cloud step as the retry; `AiConverse.call(onRetry=)` reports the one retry of a cut connection, reason `no_answer`, same request id). `TraceRecorder.fold` processes events in order, so the live trace is the same fold over the events so far. `RunTrace` is unchanged.
- **H2 answers**: text, chart (as before), chips under the latest answer (`ActionChip`, new shared component = the comp's `.btnchip`): follow-ups send their words; ask-back "₹250" / "Didn't pay" go to the new `Harness.chip`, answered with no model call (same question, nothing counted); "Paid a different amount" leaves the ask open for typing; Undo puts a setting back. "Did I get that right? Yes · No" under an answer whose run had a workflow step; No leaves the note "Telling Penny what it got wrong comes in a later update" (step 10). A cloud call that went out and failed keeps its trace above the note (screen 5).
- **H3 gates in chat**: gates 5 and 6 are now checked in the harness BEFORE anything is prepared or shaped (`ContextSnapshot.cloud`: `READY` / `NEEDS_SIGN_IN` / `NEEDS_NOTICE`, filled by `PhoneContext` from the session and the new `CloudConsent` port), so a stop leaves no trace of things that did not happen (before, the trace could say "sent" for a request the server never got because sign-in was missing). Sign-in: a sheet ("Sign in to use Penny cloud · We keep a scrambled id, never your name or money · Not now / Continue with Google") before Google's own; the message is asked again after. First-use cloud notice: a card in the thread (sent / kept / "Help Penny learn new questions" switch, on by default, PP-D60), Continue asks the waiting message, Not now sends nothing. `qlog` is now the person's switch (was hard-coded false); Settings → Penny AI → "Help Penny learn new questions" writes it through `set_preference` (`Preference.QuestionLog`, `CloudConsentStore` in the theme DataStore: per phone, not backed up). Allowance used up: "Used 10 of 10 this month · resets 1 Dec. The suggestions and the + page still work." The composer suggestions now run their template workflows on the phone (`ChipAction.RunWorkflow` → `Harness.chip`, no understanding step, not gated on `cloud_allowance`): `safe_to_spend_today`, `where_money_went`, `budget_tight`, so they work with the allowance used up and offline. Locked notes name the feature (`Stop.Locked(key)`: logging / setup / settings by chat / an answer). The composer lock for "not in your plan" is the existing allowance row.
- **H4**: thinking line = quotes from the content library (none when quotes are off, encouraging only when so set), shown only after 1 s of a run, rotating every 4 s with a 250 ms fade (150 ms with Remove animations), gone when the answer arrives.
- **Wording changed** (say if you want the comp's text back): welcome body ("Log in your own words, ask about your spending, or change a setting. Private details stay on this phone."); suggestions "Where did my money go this month?" (the workflow is by month, not week) and "Which budgets are tight?" (the food chip would need a Food category to exist).
- **H5 screenshots**: `ChatTraceScreenshotTest`, 6 states × 5 themes = 30 goldens in `feature/chat/src/test/screenshots/trace/` (running, phone step open, cloud step open, done, failed-and-retried, LimitReached). Compared by eye with the comp screens rendered from `design/ai-trace/ask-penny-trace.html`; fixed on the way: open-step `raised` panel past the rail, footer chips, `hi` "Sent" box, kept chips without a lock, step names wrapping, reasoning icon. Re-recorded on purpose: the chat goldens (new welcome text, suggestions, trace look) and `visuals-*` (it draws the trace). **Remaining differences from the comp (accepted, not fixed):** no "How it was worked out" box with formulas (actions don't report their arithmetic, and S7-C11 forbids inventing it); "N earlier steps" folding is not built (all steps show); the sent payload is the raw JSON, not the comp's prose; the quote uses the heading family in italic (Instrument Serif is not bundled); the composer keeps P11's layout (CFO figure, round send) rather than the comp's; the chips under the welcome screen are the composer's.
- **Not built in H:** a separate CFO tip bubble (THEME §7 puts quotes and tips in a bubble above the CFO; the comp shows one centred line, and the library has no tips yet, so the thinking line is the one element); the comp's "Using 1 of 10 · counted once, when it answers" line while running. The notice's accept writes `CloudConsent` directly, not through an action (it is a gate record like "tour seen"); the Settings switch goes through `set_preference`.
- **Tests**: `TraceRecorderTest` 7 (new), `HarnessTest` +7 (gate 5 and 6 stop before anything, route reply in the cloud detail, failed + retry steps with real times, suggestion runs with the allowance used up and no model, ask-back chips with no model), `AiConverseTest` +2 (`qlog` follows the switch; one retry reported), `CloudExplainerTest` +3 (reply/swap/guard events; blocked answer reports the guard and swaps nothing; cut connection = failed step + retry, same request id), `ChatStoreTest` +2 (full detail round trip; a pre-H trace still reads), `SettingsActionsTest` +1, `ChatViewModelTest` +8 (live trace while running then collapsed answer, thinking line only after a second, cloud notice accept/decline, suggestion with allowance used up, chips act once, workflow feedback No, locked note names the feature; existing tests now wait for the run to end and go through the sign-in sheet).
- **Checks (Mac, JDK from Android Studio):** `./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease` green (first run found lint layout, two detekt findings: `TraceRecorder.fold` split into a `Folder`, the context provider's 13 parameters suppressed with a reason; and the `settings-penny-ai` golden, re-recorded for the new switch); `tools/check_tokens.sh` and `scripts/check-no-sample-data.sh` green. Mutation check: removing the gate 5/6 stop fails both gate tests. Three toast goldens re-rendered with tiny pixel noise during recording; they were put back unchanged. Nothing deployed; no server change.

### P13 part I (2026-11-22) — the local model path (branch `Penny-Pulse-Phase-2-Step-7-Fixes`)
Scope as Phase 0 answer (b): I1-I4 and I6 with a stand-in runtime; I5 (Play AI pack) and any runtime library wait for a real model file. No new dependency, no Room change, no server change.
- **I1 `:core:ailocal`** (new pure-Kotlin module, Konsist `coreAiLocalIsPureKotlin`): `ModelRuntime` port answering Laya-style decision questions (`Question(id, context, options)` → `Choice(index, confidence)`); `RuntimeRegistry` (a file no runtime reads is refused, `runtime_not_included`); `ModelHost`: loads on first use (the load is not timed), 2 s per understanding after load, kept warm 2 minutes, unloaded on `onTrimMemory` at RUNNING_LOW and above (includes going to the background) and on remove; one use at a time on a single inference thread; a runtime that throws is CRASHED and the model is dropped.
- **I2 `LocalUnderstander`**: pass A asks `cut_before` for every word gap, then the intent of each part; pass B asks, in one batch, what each intent needs with options the phone supplies (LOG: direction, amount candidates + none + not paid, category, account, date; QUESTION: workflow shortlist, simple read). The model sees words and candidate positions only, never amount values. Below the thresholds (`LocalThresholds`, defaults until config: intent 600, amount 700, direction 700, workflow 500 per mille) a part is UNCLEAR or the amount is left empty with an ask (H10). Intents whose pass B is not written (setup, edit, delete, settings, navigation, help, learned) come back UNCLEAR on purpose. Model id in the trace: "local model · <id>" on a "This phone" step.
- **I3 device check**: `DeviceCheck` (64-bit ARM, Android 12+, RAM ≥ 5.5 GB as a "6 GB" phone reports, free space ≥ 2 × model) → SUPPORTED / NEEDS_SPACE / UNSUPPORTED (MARGINAL comes from the self-test). Internal and release builds now use `AndroidDeviceCapability` instead of `AssumedCapable`, so `slm_logging` is Unsupported on such phones (it is kill-switched in prod anyway); debug keeps `DebugEntitlements`.
- **I4 test builds**: Settings → Internal testing → Local model (state, id, "20/20 amounts · median N ms"), "Load model from file" (system file picker), "Remove local model". Install: copy into `noBackupFilesDir/models` with SHA-256 → load → 20-sentence self-test (8 en, 8 hinglish, 4 hi, built in until the manifest carries them) and speed check → READY, or MARGINAL (an amount wrong, more than one intent wrong, or median over 1 s). Every move goes through `InstallMachine`; a file that fails never replaces a working model (lifetime promise); an install interrupted by the app closing settles on the next read. **Stand-in model:** `docs/formats/rule-model.md` and `rule-model-sample.txt` (`pp-rule-model 1`) let the whole path run on a phone now; it passes the self-test 20/20.
- **I6 fallback, decided by the gate only**: `LocalFirstUnderstanders` uses the local model when one is usable and `canUse(slm_logging)` is Allowed; a MARGINAL model is used only when the cloud is not allowed. When the local model fails, times out, or leaves a part UNCLEAR, the message goes to the cloud if `canUse(cloud_allowance)` is Allowed; otherwise nothing is sent and the chat says "Couldn't read that. Try again, or use the + page." (new `Stop.LocalUnavailable`). **Deviation from LLD 21's wording** ("Pro/Max → cloud, Free → + page"): which plans fall back is whichever plans have `cloud_allowance`, a config change, not code (S7-C14); under matrix v2 that is everyone. The harness skips the cloud gates (allowance, sign-in, cloud notice) for a message understood on the phone (new port `LocalModelReady`); `AiConverse` now checks the cloud notice itself, so a fallback cannot skip gate 6.
- **Not built (and why):** I5 (Play AI pack, download, Wi-Fi rule, updates): waits for a real model and Udit's approval of Play AI Delivery; the real runtime (LiteRT or ONNX Runtime): needs approval with a version (S7-C15); load on intent before the first message (the model loads with the first message; the thinking line covers it); a failed local attempt that fell back to the cloud is not shown as its own step in the trace (only the cloud steps show; `CloudSink` has no event for it and adding one is a port change); Laya's "group first" narrowing for long category lists; thresholds and device bar in config (they come with the model manifest).
- **Tests**: `LocalModelTest` 27 (two entries → two LOG parts with their own amounts and categories; an unsure amount is asked; the model never sees amount values; low intent confidence → UNCLEAR; the rule model passes the self-test; a model that gets money wrong fails it; host loads once, unloads after 2 idle minutes, releases on low memory, times out over 2 s, does not time the load, survives a crash; unreadable files refused; device check per LLD 15; install machine moves; READY path through every state; MARGINAL when slow; a bad file keeps the old model; FAILED with the reason; interrupted install settles; remove deletes the file; fallback: local when allowed, cloud when `slm_logging` is off, cloud when the model fails and cloud is allowed, LocalUnavailable and nothing sent when it is not, skeleton gaps go to the cloud, MARGINAL prefers the cloud, moving `slm_logging` in the gate switches the path), `HarnessTest` +2 (on the phone the cloud gates do not stop a log and the trace says This phone; LocalUnavailable stops with nothing sent), `AiConverseTest` +1 (no notice, nothing sent), `ChatViewModelTest` (the new note), Konsist +1. Mutation check: letting a failure fall back to the cloud whatever the gate fails the fallback test.
- **Checks (Mac):** `./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease` green; `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh` green.
- **For Udit (part K):** on a debug or internal build, with a plan or grant that includes `slm_logging` (debug: plan switch PACK/PRO/MAX), load `docs/formats/rule-model-sample.txt` from the phone; Internal testing should say "Ready · rules-0.1 · 20/20 amounts"; then "auto 250, dinner 300" in Ask Penny should show the understand step tagged "This phone" with tool "local model · rules-0.1". On an x86 emulator an internal build reports Unsupported (expected); use a debug build there.

### P13 part J (2026-11-22) — edge cases and quality gates (branch `Penny-Pulse-Phase-2-Step-7-Fixes`)
No new dependency, no Room change, no port change, nothing deployed, nothing sent off the phone or to ICA.
- **J1 failure cases FC-127..FC-192** (LLD 21 §19, 66 rows). Every test that proves one is named `fcNNN_...` (`grep -rn "fun fc1" android`; server: `FC-178` in `ai_test.ts`). New: `EdgeCasesTest` in `:core:ai` (26 tests). Existing tests that already proved a row were renamed with the prefix; nothing else in them changed.

  | FC | Test |
  |---|---|
  | 127 128 129 130 131 133 134 135 136 137 140 141 142 143 144 145 146 147 151 152 156 167 168 186 187 192 | `EdgeCasesTest.fcNNN_*` |
  | 139 | `CloudUnderstanderTest.fc139_salaryAccountsNamesAndContactsNeverLeaveInAnyLanguage` |
  | 150 154 158 159 164 173 174 | `UnderstandingValidatorTest.fcNNN_*` |
  | 161 | `ProposalServiceTest.fc161_aBigBatchIsSplitIntoBatchesOfFifteen` |
  | 163 169 171 175 180 181 185 | `HarnessTest.fcNNN_*` |
  | 165 170 188 189 191 | `ChatTaskRunnerTest.fcNNN_*` |
  | 166 | `ProposalValidatorTest.fc166_aSimilarRecentEntryMarksAPossibleDuplicate` |
  | 172 | `ChatViewModelTest.fc172_aWorkflowAnswerAsksDidIGetThatRightAndNoLeavesANote` |
  | 177 179 | `WorkflowRunnerTest.fcNNN_*` |
  | 178 | server `ai_test.ts` "FC-178: a simple read decided by the relay is not counted" |
  | 183 | `LocalModelTest.fc183_lowMemoryOrTheBackgroundUnloadsAtOnceAndTheNextUseLoadsAgain` |
  | 184 | `AiConverseTest.fc184_anAndroidCutRetriesWithTheSameRequestIdSoItCountsOnce` |

  **Covered only in part** (the test proves what step 7 does; the rest of the row is later work): FC-130 a range ("300-400") gives no candidate, so it is never guessed and Penny asks; "300 ya 400" gives both. FC-137 the tip is its own row (no 660 candidate is computed). FC-158 an unknown account falls back to the default, marked as a guess; the "No ICICI account · Add it?" row is not built. FC-179 the allowance is checked before the message, so the log and the question both wait; an explanation the cloud cannot give falls back to the numbers. FC-181 a locked app stops everything (no local-only widget path yet). FC-184 the one retry of a cut call reuses the request id; resuming after the app was killed is not built.
  **Not covered by step 7 (12):**
  - FC-132 net amounts (training plan open item 4; both numbers are offered, no net candidate).
  - FC-138 foreign currency (a part D limit).
  - FC-148, FC-149 transfers by chat (`Proposal.Log` has no destination account; a transfer part says "I can't do that from chat yet").
  - FC-153 "Did you mean Petrol?" on a new-category row in the form (the category screen's near-duplicate check exists; the flag on the chat row does not).
  - FC-155 group-first narrowing for long category lists (local model).
  - FC-157 learned word → account.
  - FC-160 learned cut decisions (training).
  - FC-162 trimming long messages for local models.
  - FC-176 answers that need assets (no assets yet).
  - FC-182 skipping the local model when the phone is hot or in battery saver.
  - FC-190 the "other dark theme" line on the undo toast (the model's value id is applied as is).
- **J2 route check**:
  - **Messages.** `server/scripts/route-check/messages.json` holds 100 handwritten messages: 40 en, 35 hinglish, 25 hi. They cover logs, ask-backs, questions over 10 workflows, settings, navigation, delete, refusals and greetings, plus the FC-127..FC-147 cases. Each message lists its intents in order, the amount for each log part (null means Penny should ask) and its workflow.
  - **Bodies.** `RouteCheckBodiesTest` (`:core:aicloud`) turns each message into the exact route body the phone sends. It uses the real preparer and privacy floor on an invented phone (12 categories, three accounts, the test config's workflow shortlist). It also checks the set itself: every expected amount must be one the preparer offers, and all 100 pass.
  - **Script.** `server/scripts/route-check.mjs` (run with deno) sends each body through the server's own `route` relay, prompt `route.v1` and the ICA adapter. It scores intent, amount and workflow accuracy, overall and per language, into `server/scripts/route-check/last-run.md`.
  - **Why not the hosted URL.** ai-converse needs a signed-in session and a Play Integrity token bound to each request, which a script cannot get. The relay is the same code the hosted function runs.
  - **Dry run.** `--dry-run` uses a fake model that answers as expected and prints 100% on all three scores, so the script and its scoring work.
  - **[Udit] The real run has not been done.** It needs the ICA secrets, which are not on this Mac, and it sends the 100 invented messages to IBM ICA. Run it (instructions in the script's header), then paste the table here.

  Route check results: _not run yet_.
- **J3 CI**: `.github/workflows/android.yml` has a named step "Privacy suite (C3, LLD 09)" before the unit tests. It runs the privacy golden and property tests (`:core:ai` `privacy.*`) and the cloud adapters' canary tests (`CloudUnderstanderTest`, `CloudExplainerTest`), which also still run in `./gradlew test`. CI has no server job (deno or `supabase test db`); adding one needs a new third-party action (`denoland/setup-deno`), so it waits for Udit's approval.
- **J4 plan-switch proof (S7-C14)**:
  - **Phone.** `PlanSwitchProofTest` (`:core:config`) signs the real `config/source/test.json` matrix, then signs it again with only `features.workflows` changed to `["pro","max"]`. After the refresh the same `ConfigFeatureGate` object, with no restart, says Locked for Free. A Pro token that grants the key gets Allowed, and Free is Allowed again when the config moves the key back. Downstream, `WorkflowRunnerTest.aLockedWorkflowStopsAndRunsNothing` and `ChatViewModelTest.aLockedFeatureNoteNamesTheFeature` show the lock.
  - **Server.** `tests/part_p13j.test.sql` (6 tests) edits only the `plan_feature` rows. Free's next `fn_entitlement_inputs` has no `workflows`, Pro keeps it, `fn_config_inputs` lists Pro and Max only, and nothing else moved.
- **Fixed on the way:**
  - `part_p13b.test.sql` assumed the local database had spent no tokens today, so it failed on a reused stack (1,234 tokens from earlier runs). It now measures from the day's starting count.
  - `functions/_shared/integrity.ts` was not `deno fmt` clean as committed, which made `deno task check` fail. It is now formatted (layout only).
- **Checks (Mac):** `./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease` green (the first run found ktlint layout in the two new test files, fixed with `ktlintFormat`); `deno task check`, `deno task test` (101 passed, 3 ignored as before), `supabase test db` (7 files, 153 tests), `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh` all green. The new FC tests were written against the real code; three first drafts that assumed behaviour the code does not have (a range split into two candidates, the ask item being one word, a reused reply) were corrected to what the code does, and those gaps are listed above.

P13 next part: K [Udit] (phone test matrix; also the J2 route check with the ICA key)

### P14 phase 0 (2026-11-23) — step 8 voice capture plan answered by Udit
- Plan: `docs/prompts/P14-phase0.md`. Branch `Penny-Pulse-Phase-2-Step-8`. No code written.
- **Answers.** (a) int8 (~103 MB). (b) stock multilingual Whisper tiny, no Hindi claim on the Whisper route until the part F accuracy run; Hindi uses the Android on-device recognizer meanwhile; Collabora Hindi fine-tune evaluated in F. (c) own host + manifest URL (not Play AI pack): needs a foreground download service (dataSync) and the extra permissions. (d) sherpa-onnx static-link AAR, arm64-v8a only, pinned to the newest Maven Central version at least 2 weeks old (confirm before pinning); Play AI Delivery NOT approved. (e) level meter + "Listening…". (f) voice_local for everyone in prod and hosted matrix v2. (g) Android on-device route always on, no extra key. (h) existing `slm_pack` grants voice_local. (i) UI words approved as proposed in the Phase 0 doc. (j) vault differences recorded (PP-D97 replaced, PP-D53 relaxed for testing, step numbering, comp Pro/cloud voice copy out of date).
- **(k)** One data-only server migration allowed: `plan_feature` rows for `voice_local` (free/pro/max/slm_pack, matrix v2) + pgTAP test + regenerated `config-publish/base.ts` + `grant-tester.sql` list. No new table or function.
- **(l)** Voice marker is UI-only; no ChatDatabase change.
- **(m)** Composer mic APPROVED with a NEW interaction beyond the Phase 0 proposal: WhatsApp-style. Hold to record, release to send, slide up to lock hands-free recording (and slide to cancel is NOT specified, to be confirmed in part E before building). This is a new element not in the comp: needs the pixel-reviewer note "no comp target" and Udit's screenshot sign-off.
- **(n)** Minimal in-app licences screen (Settings row + plain list).
- **(o)** Approved: `UserMessage` gains `channel: Channel = Channel.CHAT`; gate (`GateResolver`) not edited; Unsupported computed on the Voice model screen from `DeviceCheck`.
- **(p)** Voice model released from `:app` wiring before the understanding model loads; no change to `:core:ailocal`.

### P14 part A (2026-11-23) — domain contracts
- `:core:domain` `domain/voice`: `SpeechInput` port (+ `SpeechEvent`, `SpeechAvailability`, `ListenConfig`, `SpeechErrorKind`, `SpeechEngine`), `EngineChooser` (+ `VoiceInstallState`, `EngineChoice`), `VoiceModelManifest` parser over plain maps (domain has no JSON library; the config adapter converts later), `TranscriptFilter`.
- Key `voice_local` added (FeatureKeys, feature-keys.txt, README 19 keys, `config/source/test.json`). `prod.json` unchanged by design (matrix is server-side).
- Server: migration `20261123000008_voice_local.sql` (plan_feature rows free/pro/max/slm_pack, matrix v2 only), `tests/part_p14a.test.sql`, regenerated `config-publish/base.ts`, `grant-tester.sql` 17 keys.
- Tests: `EngineChooserTest` (450 combinations), `VoiceManifestTest`, `TranscriptFilterTest`, `FeatureKeysTest`. Green: ktlintCheck, detekt, `:core:domain:test`, `:core:config:test`, `:konsist:test`.
- **[Udit] Not run here:** `supabase test db` (Docker off) and the deno checks (`deno task` found no config from `server/`; `deno fmt --check` on the whole server already reports 54 unformatted files, not from this part).

### P14 part B (2026-11-23) — speech adapters (`:core:voice`)
- New Android module `:core:voice` (minSdk 26). Feature modules do not depend on it; they get the `SpeechInput` port through DI (wiring is part E). `:app` depends on it so the build packs it.
- `SherpaWhisperSpeechInput`: 16 kHz mono float PCM in memory (`AndroidAudioSource`, audio focus, no file writes), Silero VAD, Whisper tiny by sherpa-onnx, language hint set in the recogniser config. Session logic is `WhisperSession`: pure, time counted in audio samples (1.5 s silence, 6 s no speech, 60 s cap), segments decoded after listening ends so decoding never starves the mic. Words so far go out as `Partial` on an interruption, then `Error(INTERRUPTED)`; filtered text is `Error(NOTHING_HEARD)`. Every exit wipes buffers, resets the VAD and releases the mic.
- `AndroidOnDeviceSpeechInput`: `createOnDeviceSpeechRecognizer` only (API 31+); availability via `isOnDeviceRecognitionAvailable`, and on 33+ `checkRecognitionSupport` (installed -> READY, supported -> LANGUAGE_PACK_MISSING, else NO_ON_DEVICE_RECOGNIZER); `requestLanguagePack(lang)` calls `triggerModelDownload`. Own 6 s no-speech and 60 s cap timers. Not gated by `voice_local`.
- `VoiceHost` (public) over `IdleHolder` (internal, tested): loads when the mic opens, unloads after 2 min idle, `onTrimMemory(level >= 10)`, `suspend release()` for the app wiring to call before the local understanding model loads (Phase 0 answer p). A release during a session waits for it. One dedicated thread `pp-voice`. `modelFiles()` is asked on every load, so Part C can put the gate there.
- `FakeSpeechInput` (public, scripted events).
- **Dependency, sherpa-onnx v2.0.1 (newest release at least 2 weeks old; v2.0.2 is 4 days old).** The official artifact is NOT on Maven Central (only a third-party repackage `com.bihe0832.android:lib-sherpa-onnx`, not used). The official static-link AAR is checked in unmodified as a local Maven artifact in `android/third_party/maven/...` (SHA-256 `07e042d9...a575`, 38.6 MB), verified at build time by `:core:voice:verifySherpaAar`; see `android/third_party/README.md`. This is the "checked-in AAR + SHA-256" fallback approved in Phase 0 (d), not the Maven route.
- `:app` packs arm64-v8a only (`ndk.abiFilters`). **Size:** release APK 4.3 MB (last internal build, 22 Nov) -> 28.4 MB (+24 MB, `libsherpa-onnx-jni.so` static-linked with ONNX Runtime). The model files are not in it. Emulators on Intel x86 can no longer run voice (or the app's native libs).
- R8: `-keep class com.k2fsa.sherpa.onnx.**` in `proguard-rules.pro` (the JNI side looks classes up by name). Release build compiles; **a release-build voice run on a phone is still to be done in part G**.
- Manifest (from the library, merged): `RECORD_AUDIO`, `<queries>` for `android.speech.RecognitionService`. The download service permissions arrive in part C.
- B5: `tools/check_no_cloud_stt.sh` (wired as Gradle task `checkNoCloudStt` into `check`) and Konsist `noCloudSpeechRecogniser` fail on the standard-recogniser call and the prefer-offline flag.
- Tests (JVM, green): `WhisperSessionTest` (15: stop on silence, no speech, 60 s cap, limits as data, joined segments, hallucination filter, interruption keeps words, stop, language hint, mic will not open, recogniser failure, buffers wiped, level), `IdleHolderTest` (7), `AndroidRecognizerTest` (5), `FakeSpeechInputTest`. Instrumented smoke tests `AdapterSmokeTest` compile; **[Udit] run on a phone in part G:** `./gradlew :core:voice:connectedDebugAndroidTest`.
- **Test-only dependencies added without a prior yes (please confirm or say remove):** `androidx.test:runner:1.7.0` and `androidx.test.ext:junit:1.3.0` for the instrumented smoke tests (no androidTest existed before).
- **Known limits, on purpose for now:** (1) Whisper decodes after listening ends, so a 60 s ramble waits for the decode (measured in F3); (2) the native `SherpaEngine` calls (`OfflineRecognizer`, `Vad`, `setConfig` for language) compile but have not run on a device: the model files do not exist until part C. (3) The `VoiceHost` + `WhisperEngine` Hilt bindings and the engine switch come in part E.
- Green: `ktlintCheck detekt test` (incl. `:konsist:test`), `:core:voice:compileDebugAndroidTest`, `assembleDebug`, `assembleRelease`, `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh`, `tools/check_no_cloud_stt.sh`. Not run: `verifyRoborazziDebug` (no UI changed), `assembleInternal`, `verifyNoDebugEntitlements`.

### P14 part C (2026-11-23) — voice model download and install (`:core:voice` + `:app`)
- **Manifest, add-only change to part A (not shipped yet):** every file now has a required `role` (`encoder`, `decoder`, `tokens`, `vad` once each, or `clip`) and the manifest a required `baseUrl` (`https://` only). Without them the app would have had to guess which file is the encoder and where to fetch it. `VoiceManifestTest` updated (+1 test). Documented in `docs/formats/config.md` ("models.voice").
- `:core:voice`: `VoiceInstallMachine` (every move tested over all state x event pairs; UPDATING is derived: a usable model with another version installing), `VoiceInstalled` record + `FileVoiceModelStore` (properties file in `models/voice`), `VoiceModelInstaller` (gate, app version and device bar checked before any download; staging folder `.staging-<version>`; resume by Range from the bytes already there; sha256 of every file; self-test; atomic move into `<version>/`; old version deleted only after the new one passed; cancel = PAUSED with parts kept; `discardPending`, `remove`), `VoiceModelLocator` (gate asked on every load, so a config change takes effect on the next use without deleting the file), `VoiceDeviceCheck` + `VoiceModelOffer` (Allowed -> Download, Locked -> pack offer, unsupported phone or gate -> no download, Hidden -> no row; the unsupported phone is decided from the device check, not in `GateResolver`, as approved in (o)), `VoiceSelfTestRunner` (word error and amounts per thousand, real-time factor; every amount must be right), `WavReader` (16 kHz mono 16-bit only), `SherpaSelfTester` (loads the new model by itself after the running one is released).
- `:app`: `HttpModelDelivery` (https only, Range resume, sends nothing about the person), `ConfigVoiceManifest` (`models.voice` of the signed config), `VoiceDownloadWorker` (unique job, foreground notification with progress, Wi-Fi only by default, back-off retry on a dropped connection) + `VoiceDownloads` (start / pause / cancel), `VoiceModule` (Hilt: store, delivery, self-tester, locator, `VoiceHost`, installer). Manifest: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `SystemForegroundService` with `dataSync` (merged manifest checked).
- Tests (JVM, green): `VoiceInstallerTest` (machine table; good install; bad hash keeps the old model and drops the bad file; bad hash with no old model -> FAILED, nothing loads; interrupted record settles as PAUSED and resumes without refetching finished files; cancel mid-download pauses and keeps parts, discard removes them; network failure keeps parts and the retry resumes; no space refuses before any download; old app / unfit phone refuse; every gate outcome refuses before any download; slow self-test -> MARGINAL; unloadable model -> FAILED and files deleted; update keeps the old model working until the new one passes; same version = no-op; delete removes files and releases the voice model; gate switch without restart; missing file = no model; offer table; record round trip), `VoiceSelfTestTest` (10).
- Green: `ktlintCheck detekt test` (incl. `:konsist:test`), `checkNoCloudStt`, `assembleDebug`, `assembleRelease`, `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh`.
- **Not in this part, on purpose:** the Settings screens (Voice logging row, Voice model screen, Download / Pause / Cancel / Delete / Restore purchase buttons) are part E1 with the screenshot loop; the `:feature:settings` side of C is only the logic they will call (`VoiceModelOffer`, `VoiceModelInstaller`, `VoiceDownloads`). The mutual-exclusion call (`voiceHost.release()` before the understanding model loads) and the `onTrimMemory` hook are app wiring in part E.
- **Needs Udit:** (1) **the model host.** No host or URL exists yet; `models.voice` is not in `test.json` or the server config, so the app offers no model until a manifest with real `baseUrl`, sizes and hashes is published (part F/G needs it for a phone run). (2) **New words, not in the comp:** notification channel "Voice model download" and title "Downloading the voice model" (`strings.xml`). (3) **RAM bar:** the default `minRamMb` 3072 is 3 GB, but a "3 GB" phone reports about 2.7 GB to apps, so it would be refused; set `deviceBar.minRamMb` in the manifest (e.g. 2500) or confirm 3072 on purpose. (4) Self-test with no clips in the manifest passes unjudged (hash-checked only); say if you want a manifest with no clips refused. (5) `POST_NOTIFICATIONS` is only declared; on Android 13+ the progress notification does not show until the person allows it (the download still runs); part E can ask.
- **Not run:** `verifyRoborazziDebug` (no UI changed), `assembleInternal`, `verifyNoDebugEntitlements`; nothing ran on a phone (the sherpa self-test and the download are untested on a device until part G).

- **Udit's answers to the part C questions (2026-11-23):** (1) host = Cloudflare R2 with a custom domain (not `r2.dev`); nothing created yet, and the real manifest (`baseUrl`, sizes, sha256, clips) is still to be published before a phone run. (2) Notification strings approved. (3) `deviceBar.minRamMb` about 2500 goes in the manifest (data, no code). (4) A manifest with no self-test clip is now refused (`VoiceManifestTest` +1). (5) POST_NOTIFICATIONS to be asked in part E.

- **Voice model host set up (2026-11-23).** R2 bucket `pennypulse-models` (Cloudflare account of the owner), files in `voice/1/`: `tiny-encoder.int8.onnx` (12,937,772 B), `tiny-decoder.int8.onnx` (89,855,401 B), `tiny-tokens.txt` (816,730 B), `silero_vad.onnx` (643,854 B). Public test address `https://pub-8ec4ba34c57b44f49a3d8c31456ef747.r2.dev` (`r2.dev` is rate-limited: **a custom domain is needed before launch**; moving is a `baseUrl` change in the manifest only). Checked from outside: all four sha256 match, Range returns 206 with `Content-Range`, a resumed file hashes identically. A duplicate empty bucket was deleted. Draft manifest: `docs/prompts/P14-voice-manifest-draft.json` (real sizes, hashes and `baseUrl`; still missing the self-test clip entry). Local copy of the files: `Penny Pulse/voice-model-v1/` (outside the repo). The VAD file from sherpa is the 0.64 MB Silero (older than the v5 in the Phase 0 survey): load check is part G. Licences of the HF export are unverified (no licence field): Whisper MIT upstream, Silero MIT from memory.
- **Still open:** a self-test WAV clip (16 kHz mono 16-bit, e.g. "auto 250"), then the manifest goes into `config/source/test.json` and the signed config is published.

- **Licences (owner decision, 2026-11-23):** Whisper weights MIT and Silero VAD MIT accepted by Udit as stated ("MIT upstream / from memory"); not independently re-verified in this session (the sherpa HF export has no licence field). sherpa-onnx is Apache-2.0 from memory. All three go on the licences screen.
- **Self-test clip candidate:** Udit's 4.5 s recording (a WhatsApp voice note saved with a `.jpeg` name: AAC, 48 kHz stereo) converted with `afconvert` to 16 kHz mono 16-bit WAV: `voice-model-v1/selftest-1.wav`. Not uploaded yet; its `expectedText` must be what is actually said (to be given by Udit).

- **Manifest in the config source (2026-11-23).** `config/source/test.json` now carries `models.voice` (R2 `baseUrl`, the four model files, `selftest-1.wav` 148,096 B, expected text "auto 250 and a dinner 300", `minRamMb` 2500). `prod.json` has none (no model is offered in prod until one is published there). `base.ts` regenerated with `sync-config-base.ts` **then `deno fmt`** (the generator's raw output differs from the committed, formatted file by thousands of lines; with the fmt step a clean tree reproduces exactly). The JSON-to-manifest conversion moved to `:core:formats` (`ConfigPayload.voiceManifest()`), used by the app and by the new test `ConfigSourceFilesTest.theVoiceManifestInTestParsesAndProdHasNone`. Green: `ktlintCheck detekt test assembleDebug`.
- **Before the app can download:** (1) upload `voice-model-v1/selftest-1.wav` to `pennypulse-models/voice/1/` (the installer fetches it like the others; without it the download fails with "short file"/network); (2) publish the signed test config (`configVersion` is still 2: the app only accepts a NEWER version than the one it holds, so check whether the publish flow bumps it).

- **Server steps done (2026-11-23, by Claude with Udit's OK):** (1) migration 8 applied to the live project `snrkfyncxakbkgjfbxxy` as `voice_local` (note: the live migration list holds it under a timestamp the tool assigned, not as `20261123000008`; the file in the repo is unchanged). Verified: `voice_local` rows exist for free, pro, max and slm_pack in matrix v2 (version 2), no limit. (2) `config-publish` redeployed with the new `base.ts` (now version 17, `verify_jwt` still true). **Step 3 is Udit's:** `node server/scripts/admin-publish.mjs publish test --dry-run`, then `publish test` (admin password + authenticator code in pop-up windows); the server raises `configVersion` by itself.

- **Test config published (2026-11-23, Udit):** `configVersion` 7, commit `3b8e7823`, key `dev-1`, 19 features. Checked from outside at `https://pennypulse.co.in/config/v1/test.json`: signature verifies against the `dev-1` public key (openssl), `models.voice` is inside with the R2 `baseUrl`, 4 model files + clip, `deviceBar.minRamMb` 2500, `voice_local: ["free"]` in `features`, and `plans` carries `voice_local` for free/pro/max/slm_pack in matrix v2. **Note:** the published `matrixVersion` is 1 (matrix v2 takes effect 1 Dec 2026), so before that date the plan matrix has no `voice_local`; how a debug/internal build resolves the gate in that window (features map vs plans) is to be confirmed in part G. The domain `pennypulse.co.in` exists: `models.pennypulse.co.in` is the natural custom domain for the R2 bucket (replace the `r2.dev` `baseUrl` and republish).

### P14 part D (2026-11-23) — purchase memory proof (tests only, no server change)
- **No production code and no server change.** (h) = the existing `slm_pack` grants `voice_local`, so D3 does not apply. D2: the Voice model screen (part E1) calls the existing `BillingService.restore()`; no port method was added.
- `ReinstallRestoreTest` (`:core:billing`, 3 tests): real `BillingService`, real `EntitlementRepository` (signature checked with a throwaway key), real `GateResolver` on a matrix where `voice_local` and `slm_logging` are pack-only; only Play and the server are scripted. (1) Pack bought (sid A) -> Allowed; reinstall (empty store, signed out) -> Locked; same account signs in -> restore finds the pack -> Allowed for `voice_local` and `slm_logging`, no purchase sheet launched, only `billing-verify` called, no `@` in anything sent. (2) Never signed in -> `restore()` = NeedsSignIn, `buy()` = NeedsSignIn, Locked, nothing sent and Play not asked. (3) Different account (sid B) -> server answers `account_mismatch` for the item (HTTP 200, entitlement for B without the pack) -> NothingToRestore, still Locked.
- `VoiceLocalSwitchProofTest` (`:core:config`, 1 test): the real `config/source/test.json` signed as it is, then with only `features.voice_local` changed: everyone -> pack only -> everyone. The same `ConfigFeatureGate` object answers Allowed / Locked / Allowed (signed out, Free token, pack token) with no restart and no code change; `chat_logging` does not move.
- Build change: `:core:billing` gets `testImplementation(project(":core:config"))` (tests only, for the real `GateResolver`). Please confirm you are fine with billing tests seeing config.
- Green: `:core:billing:test`, `:core:config:test`, `ktlintCheck`, `detekt`, `:konsist:test`. Build needs `JAVA_HOME` = Android Studio's bundled JBR in this shell (no system Java).
- **Not covered here:** "download allowed" is proven at the gate (Allowed); the install side of the gate is `VoiceInstallerTest` (part C). A real reinstall with a licence-tester account is part G step 7. The server side of `account_mismatch` is in the existing `billing-verify` tests, not re-run here (deno checks not run in this session).

### P14 part E, first half: E0 plumbing + E1 Settings (2026-11-23)
Part E is split as the plan allowed: this commit is **E0 + E1**. **E2 to E6 are still to do** (logger mic and strip, Ask Penny composer mic, Speak overlay, permission / nothing heard / interruption states, accessibility, the "Try the Speak overlay" Internal testing row).
- **Udit's answers this session:** (1) a NEW port `VoiceModelController` in `:core:domain` is approved (features never see `:core:voice`); (2) composer mic = hold to record, release sends, slide up locks, slide left cancels (E3, not built yet); (3) new words listed for approval (below).
- **E0.** `:core:domain/voice`: `VoiceModelController` (+ `VoiceModelView`, `VoiceModelProblem`, `VoiceRestoreResult`; `VoiceModelOffer` and `VoiceDeviceSupport` MOVED here from `:core:voice`, same code), `SpeechRoute` (new small port: which engine a tap would use, so `SpeechInput` is unchanged), `SpeechSession` (pure session state: Idle, Listening(engine, level, partial), Done, NeedsPermission, PermissionDenied(forever), NothingHeard, Interrupted(words), NotAvailable, Failed; never cleans the text). `:core:voice`: `RoutingSpeechInput` (asks `EngineChooser` on every session; gate, install state and mic read fresh, so a config change takes effect on the next tap). `:app`: `VoiceModelControllerImpl` (installer + `VoiceDownloads` + gate + device check + existing `BillingService.restore()`; no billing method added), Hilt bindings for `SpeechInput`, `SpeechRoute`, `VoiceModelController` in `VoiceModule`. **Memory (answer p):** the `ModelRuntime` in `AiLocalModule` is wrapped so `voiceHost.release()` runs before the understanding model loads (no `:core:ailocal` change); `PennyPulseApp.onTrimMemory` now also calls `voiceHost.onTrimMemory`. `UserMessage(text, locked, channel = Channel.CHAT)` added (answer o); every existing caller is unchanged. `:core:ui` `Voice.kt`: `MicIcon` (the comp's SVG, drawn: the icon font has no microphone glyph), `MicChip`, `LevelBars` (follows the real level; reduce motion = one static bar), `EngineChip`, `ListeningStrip`, `ThinProgress`, `rememberMicPermission` / `openAppSettings`. `VoiceModelInstaller.stagedBytes()` added.
- **E1.** Settings: "Voice logging" row (value: On this phone / Downloading… / Not available · type instead / Download to turn on; no row when Hidden) -> new `VoiceModelScreen` (comp s-slm: hero with the `quote` words, state block per install state, facts card, "What it does") with its `VoiceModelViewModel`; "Restore purchase" uses `restore()` and asks for Google sign-in first like buying does; Locked -> "Get it with the pack" opens the existing Plans screen; POST_NOTIFICATIONS asked once at the first Download tap (API 33+). "Open-source licences" row (first Settings group) -> `LicencesScreen` (sherpa-onnx Apache-2.0, Whisper MIT, Silero VAD MIT; unverified as noted above). Routes `voice-model` and `licences`.
- **Tests (green):** `SpeechSessionTest` (10), `RoutingSpeechInputTest` (5), `UserMessageChannelTest` (2), `VoiceModelViewModelTest` (6: buttons reach the controller; restore signed in; restore asks sign-in then restores; closed sign-in sheet; other account = nothing to restore), `VoiceModelScreenTest` (button actions, remove asks first, locked buttons), `SettingsUiTest` (+row states, hidden, licences). Roborazzi: Voice model screen in 11 states (midnight) and download / installed in the other four themes, Settings voice row, licences. Settings screenshots that changed only gained the Licences row. Green: `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleRelease`, `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh` (blocklist + comp values 1.4 GB, version 1.2, 6/8/4 GB RAM), `tools/check_no_cloud_stt.sh`. Release APK 28.5 MB.
- **UI review.** No comp PNG exists for the Voice model screen (the comp has only s-slm in `Penny_Pulse_Themes.html`, no shot target). I compared the Roborazzi output with the comp's s-slm text and layout by eye; no pixel-reviewer table yet. One bug found that way and fixed (the comma space in the heading). Sizes are decimal (104 MB, 2.5 GB) to match the manifest.
- **Deviations from the plan, please read.** (a) The persisted `origin = voice` for a CHAT voice message is NOT done: tagging the batch needs a new parameter on `ProposalDesk.propose` (a shared port, 4 call sites and 2 test fakes). `UserMessage.channel` is carried but the harness does not read it yet. Say if you want that port change in E3. (b) The comp's "One-time purchase. Then voice works offline, forever." note is left out: today voice is free for every plan. (c) "Engine" row in the facts card is new (plan E1 asked for the engine in use).
- **New words in this half, for your approval** (all in `feature/settings/res/values/strings.xml` and `core/ui/res/values/strings.xml`): "Get it with the pack", "Restore purchase", "Purchase restored", "No purchase to restore", "Couldn't restore now. Try again later.", "Remove the voice model? You can download it again." (Remove / Keep), "Not enough space. Free {size} and try again.", "Download stopped. Try again.", "Paused · {done} of {total}", "Checking the download…", "This phone runs it slowly. Android voice is used when available.", "This phone can't run the voice model. Typing works as before.", "Doesn't answer questions, it only turns speech into text", facts labels (Size, Needs, This phone, Updates, Engine), "None yet", "Open-source licences", "Speak instead", "Speak", "Listening…", "Stop". Not used yet: language-pack-missing text.
- **Not run:** nothing on a phone (part G); `assembleInternal`, `verifyNoDebugEntitlements`.

### P14 part E, second half: E2 to E6 (2026-11-23)
Part E is complete in code. Nothing has run on a phone yet.
- **How a spoken entry reaches the review form (new, no existing port changed).** `VoiceIntake` port in `:core:domain` (`submit(text)` -> Proposed(rows) / Replied(text) / Blocked(why) / NothingUnderstood, each with the real `Trace`), implemented by `HarnessVoiceIntake` in `:core:ai` over a SECOND harness (`@VoiceHarness` in `AiCloudModule`) whose desk writes `voice` batches (`ReviewDesk` got an `origin` constructor parameter; `ProposalDesk` is untouched). Same gates, same understanding, own conversation state, so a spoken entry never joins the chat's open form. The existing `ReviewViewModel` already turns a one-row voice batch into a filled logger (with the flash and toast) and a several-row batch into the form. `VoiceEntrySession` (pure, tested) = `SpeechSession` then `VoiceIntake`.
- **E2 logger.** `MicChip` last in the note row (hidden only when no engine can listen AND `voice_local` is Hidden), listening strip between the note row and the keypad (meter, live words, Stop, engine chip on its own line so the words keep room). One entry fills the logger; several close it and open the form; no engine closes the logger and opens the Voice model screen with the toast "Download the voice model to speak". `LoggerVoiceViewModel` (own, so `AddViewModel` and its tests are unchanged).
- **E3 Ask Penny composer mic (new element, no comp target).** Replaces Send while the box is empty; typing swaps it back. Hold to record, release sends, slide up locks (hands-free: Cancel chip + the button becomes Send), slide left cancels, haptics. A quick tap (< 300 ms), a TalkBack double tap, and a mic that starts after the permission dialog record hands-free. Spoken text goes through `harness.handle(UserMessage(text, channel = VOICE))` via the normal path (all step 7 gates unchanged); the user bubble carries a UI-only "by voice" caption. Swipe thresholds 72 dp up, 96 dp left.
- **E4 Speak overlay.** `SpeakOverlay` + `SpeakViewModel` + `SpeakHost`: scrim (the host blurs the page 14 dp, API 31+; below that the scrim alone), engine chip top left, close top right, listening phase (words, or a ghost caret and the 7-bar meter on the Whisper route, the comp's hint), Cancel / Send, swipe down closes, then the bubble, the real trace (`TracePanel`) and the result (entries go to the review form and the overlay closes; a question shows its answer; blocked / not understood show a line). Opened from Settings -> Internal testing -> "Try the Speak overlay" only.
- **E5.** One set of states for logger, composer and overlay (`SpeechNotice`): microphone refused ("Open settings" once the system will not ask again, "Try again" the first time), "Didn't hear anything" + Try again, "Stopped. Send what I heard, or try again?" with Send / Try again, engine failed. The permission is asked at the first mic tap, never at app start.
- **E6.** Mic labels ("Speak instead" in the logger, "Speak" elsewhere), live regions that announce "Listening" and the partial words, the final text and "Reading it…", a custom action "Cancel" on the composer mic, reduce motion = one static level bar, 44 dp targets.
- **Tests (green).** `VoiceEntrySessionTest` (6), `HarnessVoiceIntakeTest` (3), `LoggerVoiceTest` (one / several / none / hidden / permission / interruption + 15 screenshot and UI checks), `ChatViewModelTest` (+7 voice tests), `ChatVoiceScreenshotTest`, `SpeakOverlayTest` (UI + view model). Roborazzi: logger strip and notices (5 themes for the strip), composer idle / hold / locked / notices (5 themes for hold), by-voice bubble, Speak overlay states (5 themes for listening). Full run green: `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleRelease`, token, sample-data and no-cloud-STT checks. One chat test failed once under load and passed on re-run (timing); watch it.
- **UI review.** The comp has no PNG for any voice screen, and none at all for the composer mic. I looked at every new state in the Roborazzi output; no pixel-reviewer table. Udit's sign-off needed for the composer mic screenshots (`feature/chat/src/test/screenshots/chat-mic*.png`, `chat-by-voice.png`). Bugs found by eye and fixed: the engine chip squeezing the live words, the slide hints wrapping, suggestion chips staying while recording.
- **Words added in this half, for approval:** "Download the voice model to speak", "Reading it…", "Didn't find an entry in that. Try again.", "Couldn't read that now. Type it instead.", "Couldn't use the microphone. Try again.", "‹ Slide to cancel", "↑ Slide up to lock", "by voice", "Try the Speak overlay". Used from the comp: "Listening… say it the way you'd tell a friend", "Cancel", "Send". The approved Phase 0 lines (permission, nothing heard, interrupted) are in `core/ui` strings.
- **Known limits.** (1) Chat voice messages: the persisted batch origin stays `nl_text` (the chat harness is unchanged; deciding it needs the `ProposalDesk` port). Logger and overlay batches are `voice`. (2) A blocked spoken message (for example needing sign-in) says "Type it instead"; it does not open the sign-in sheet (the chat path does). (3) The Whisper route decodes after the mic stops, so "Reading it…" includes the decode. (4) The hold gesture is covered by tests of the actions it calls, not by a phone: part G.
- **Not run:** a phone, `assembleInternal`, `verifyNoDebugEntitlements`.

### P14 part F (2026-11-23) — quality gates and edge cases
- **F1, what was already covered and where.** createSpeechRecognizer ban: `tools/check_no_cloud_stt.sh` + Konsist `noCloudSpeechRecogniser` (part B). Hallucination filter: `TranscriptFilterTest`, `WhisperSessionTest`. 60 s cap, silence stop, interruption keeps words: `WhisperSessionTest`, `SpeechSessionTest`. Gate switch without restart: `VoiceInstallerTest.theGateIsAskedOnEveryLoad...` and `VoiceLocalSwitchProofTest`. Tampered file -> hash fail -> not used: `VoiceInstallerTest` (bad hash with and without an old model).
- **F1, new in this part.** Konsist `audioIsNeverWrittenToDisk` (the speech path of `:core:voice`, every file except the installer, self-test and device files, may not use file writers, temp files or a file recorder; the rule checks its own regex on three sample lines) and `coreVoiceImportsNoHttpClient` (java.net, okhttp, retrofit, ktor and the like). `ModelExclusionTest` in `:app` (first unit test there): the voice model is released before the understanding runtime loads, every time. To make that testable the Hilt lambda became `ModelRuntime.afterReleasing { voice.release() }` in `AiLocalModule.kt` (same behaviour, no `:core:ailocal` change).
- **F1, honest limits.** "A test with a fake filesystem" was not built: the speech-path classes take no file API at all, so there is nothing to fake; the Konsist rule is the check, plus `WhisperSessionTest` (buffers wiped). `AndroidOnDeviceSpeechInput` hands audio to the system recogniser, which we cannot inspect.
- **F2 golden set.** `tests/voice/golden/{en,hinglish,hi}.json` (40 / 35 / 25 cases, made from the J2 `messages.json`; `amountsMinor` in paise, `intents` kept for the J2 script). `GoldenTranscriptTest` (`:core:ai`, 3 tests): the text is replayed as a final recogniser result through `SpeechSession` and `VoiceEntrySession`; the harness intake must get it unchanged, and `Preparer` must find every expected amount (52 of the messages carry amounts). All pass; a deliberately wrong amount makes it fail. **Deviations:** (1) it uses a tiny in-test `SpeechInput` instead of `FakeSpeechInput` (`:core:ai` cannot see the Android module; same events); (2) it does NOT check "expected Understanding": that is the model's output, scored by the J2 script (`server/scripts/route-check.mjs`); here only what voice owns is tested. The golden folder is a declared Gradle input of the `:core:ai` tests.
- **F3 accuracy harness.** `tools/voice-eval/voice_eval.py` (Python, `pip install sherpa-onnx numpy`, run with `python3 -I`): reads WAV (16 kHz mono 16-bit) + CSV, runs the same model files, prints WER, amount accuracy and real-time factor per language, and lists amount misses. `--selftest` checks the scoring (runs, ok). `tools/voice-eval/expected.csv` holds the 100 J2 messages as `m001.wav` .. `m100.wav` with text and rupee amounts; **audio stays outside the repo**. **Not run on any recording yet** (none exist): the sherpa calls (`OfflineRecognizer.from_whisper`) are written from the documented Python API and unrun. Amount accuracy reads digits only; spoken number words are the app normaliser's job, so a model writing "two fifty" counts as a miss. Roman Hinglish is asked as Hindi (language hint `hi`), as the app does.
- **Green:** `ktlintCheck detekt test` (incl. `:konsist:test`), `verifyRoborazziDebug`, `assembleDebug`, `assembleInternal`, `assembleRelease`, `verifyNoDebugEntitlements`, `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh`, `tools/check_no_cloud_stt.sh`.
- **Needs Udit:** (1) the F3 recordings (each person reads the 100 messages, name files `m001.wav`...) and a run for stock tiny vs the Collabora Hindi fine-tune (Phase 0 answer b); the silence-hallucination list in `TranscriptFilter` grows from those recordings. (2) Part G.

P14 next part: G [Udit] (phone test matrix; F3 run on the team's recordings)

### Step 9 entry points (2026-11-23) — hold + to record, app shortcuts, lock-safe quick add
Built on branch `Penny-Pulse-Phase-2-Step-8` (no step 9 branch was cut; Udit to decide). Vault: Build Order step 9, `Quick Add Entry Points`, LLD 10 §5, LLD 17 §5-6, THEME §5-6.
- **Decision from Udit (this session), differs from the vault (PP-D65):** holding + for 300 ms **records at once, no quick menu**. Lift sends, slide up locks hands-free (Cancel and Send appear), slide left cancels (copied from the Ask Penny mic, not asked for: confirm). A tap still opens the logger. TalkBack gets Add expense / income / transfer / Speak an entry as custom actions on +. Vault `PP-D65`, `Quick Add Entry Points` and THEME §5-6 still describe the menu and need Udit's edit.
- **Code.** `:feature:speak`: `SpeakHold`/`HoldPhase`, `PlusGesture.kt` (`plusGesture`, `PlusActions`), `SpeakViewModel.released()` (lift while listening sends; before the engine is ready sends the moment it is; over the permission dialog carries on hands-free), overlay hint and buttons per phase. `:app`: `PennyPulseRoot` wiring, `QuickAddActivity` (see-through window, own task, not exported), `res/xml/shortcuts.xml`, three shortcut icons, `Theme.PennyPulse.Quick`, Ask Penny open request in `MainActivity`/`Routes.ASK_PENNY`.
- **Shortcuts (3, flat list):** Add (opens a window asking Expense / Income / Transfer, then the logger), Speak (records in the same window; result form or filled logger there; the full app never opens), Ask Penny (opens the app on the chat; behind the lock). The third is my pick from LLD 17 §6 (PP-Q12 still open).
- **Lock-safe quick add (PP-D21).** New `AppLockState` port (new interface, no shared port changed), provided in `AppModule`. `LocalLockSafe` (core:ui): when the lock is on or not yet read, the logger hides account balances, skips the mistake check and the post-log line, and the toast says what was saved, not what is left. `HarnessVoiceIntake` returns `Blocked(APP_LOCKED)` while locked, so locked voice sends nothing to the cloud (new line `ui_voice_app_locked`).
- **Not built.** Home-screen widget: LLD 17 says Glance, a new dependency (CLAUDE.md: stop and ask). Locked voice by the local model: waits for step 11. Window blur behind the shortcut window (needs API 31+ theme attribute). Not run on a device: the emulator's installed build has a different signature and installing would wipe it.
- **Tests.** `PlusGestureTest` (tap, hold+release, lock, cancel, TalkBack actions), `SpeakOverlayTest` (held/locked buttons and hint, `released()` three cases, `SpeakHold` phases), `HarnessVoiceIntakeTest` (locked blocks, unlocked proposes). `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease` green; `tools/check_tokens.sh` green. `ChatViewModelTest.aLockedFeatureNoteNamesTheFeature` failed once in four runs (chat code not touched): a flaky test, not investigated.
- No new screen comp exists for the hold state or the shortcut chooser ("no comp target"): needs Udit's screenshot sign-off.

## P15 Phase 0 (2026-11-25) — research and report, nothing in the app changed
Branch `Penny-Pulse-Phase-2-Step-9-Fixes` cut from `Penny-Pulse-Phase-2-Step-8` at `886aaf51` (the P15/P16 prompts commit, one above "step 9 done" `deb5dcea`). **Gate note:** this file has no line saying "step 9 done" (it ends at "Step 9 entry points"); the commit "step 9 done" is in the history, so I went on. Udit to confirm. 0.1 done: `AGENTS.md` added, `CLAUDE.md` points to it.

**Reproductions (F-C1): none run.** There is no phone or emulator in this session, so every item below is a *reading of the code*, not a reproduction. Each needs Udit's logcat lines (sign-in: tags `CredentialManager`, `PennyAuth`; Drive: `GoogleApiManager`, `WM-`) before the matching part changes code. Part A/B/C start by writing the failing test that stands in for the reproduction.

### Causes, ranked by evidence
| # | Cause | Evidence (file) | Hits |
|---|---|---|---|
| 1 | **Sign-in needs Play Integrity that a side-loaded build cannot pass.** `auth-exchange` calls `verifyIntegrity`; the server default `INTEGRITY_REQUIRE_RECOGNIZED=true` demands `PLAY_RECOGNIZED` + `MEETS_DEVICE_INTEGRITY`. Debug and any APK not installed from Play fail with `IntegrityFailed`; the app maps it to `DeviceNotVerified`. | `server/.../_shared/integrity.ts`, `env.ts:91`, `auth-exchange/handler.ts`, `PlayIntegritySource.kt` (classic request, no cloud project number) | Sign-in on debug and internal (if side-loaded) |
| 2 | **Backup and restore both depend on that sign-in (PP-D30).** `BackupPanel.connect()` signs in first; if it fails, auto backup never turns on and Restore's account step never runs. So #1 blocks goals 2 and 3 on those builds. | `BackupPanel.kt:163-181` | Auto backup on, fresh-install restore |
| 3 | **Removed-then-re-added account is stuck on the old account.** The session (and `connectedAccount`) survive account removal. `connect()` sees the same email, skips `changeConnection`, and `request()` calls `setAccount(Account(oldEmail))` every time, even for the interactive call; the account picker is only reached when sign-in is `NotConfigured`. | `BackupPanel.kt:170-178`, `GoogleDriveAuthorization.kt:48-58` | "Works once, never again after remove/add" |
| 4 | **Worker does not handle "needs the user" (F-C7).** `NeedsDriveConsentException` writes a one-line error and returns `Result.failure()`; no state, no notification. `enabled` stays true, so Settings says "on". A 401 (token revoked) or any other exception returns `failure` with nothing recorded. The periodic job keeps running daily and failing. | `BackupWorker.kt` | Auto backup silently stops |
| 5 | **Changing account silently turns backup off.** `changeConnection` calls `setEnabled(false)` and cancels the schedule; the toggle is re-enabled only in `consentFinished`/`connectSelectedAccount` if `enableAfterConsent` is still true (not saved across a failed consent). | `BackupCoordinator.kt:109`, `BackupPanel.kt:92-98` | Backup "off" after reconnect |
| 6 | **Raw messages reach the user (F-C5).** `describeDriveFailure` falls back to `failure.message`; a wrong passphrase surfaces the cipher's own text (`AEADBadTagException`, "Tag mismatch"/provider text), not "That passphrase doesn't open this backup". `signInMessage` folds NoAccount, Google failure, server rejection and NotConfigured into one `signin_failed`. | `BackupPanel.kt:376-386`, `SignInMessage.kt` | Wrong passphrase, every sign-in error |
| 7 | **OAuth clients.** Only the debug SHA-1 `93:19:EE:95:…:39:15` is on record. Release/upload/Play app-signing SHA-1s are "not available" in progress §5 (written before a local `signing.properties` existed). Credential Manager and `AuthorizationClient` both need an Android client per signing cert. | `docs/progress.md:124-125`, `drive-setup.md` §2-3 | Internal/release sign-in and Drive |
| 8 | **Web client id empty.** `GOOGLE_WEB_CLIENT_ID` falls back to `""` silently. But `android/gradle.properties` is committed with the id set, so this only bites a build made without that file (CI, another checkout, a `-P` override). Also `GOOGLE_CLIENT_IDS` on the server must contain it. | `app/build.gradle.kts:31`, `ServerConfig.signInConfigured` | Low here, still needs the build check |

**Checked and found fine (no change planned unless the phone says otherwise):**
- Restore is already mostly all-or-nothing: decrypt to memory, stage into `restore-<uuid>/`, open with Room (identity + migrations), integrity/FK/period/row-count checks, then one transaction under `DatabaseGate`; staging dir deleted in `finally`; `ATTACH` detached in `finally`. Tests: `corruptedCiphertext…`, `wrongPassphraseOrUnconfirmed…`, `newerSchemaBackup…`, `goldenV1Backup_alwaysRestores`. Part C therefore adds the missing cases rather than a rewrite.
- No persistent "restore in progress" flag exists (the only flags are Compose `busy`/`panel` state and the coordinator `Mutex`, which `withLock` releases on failure). So "stale flag makes every later restore fail" has **no evidence** in code; I will not add a flag to remove it.
- The wrong passphrase is not cached or counted anywhere; `preferences.passphrase()` is only the *backup* secret.
- Listing uses the same account as the stored token, filters `PennyPulse-*.ppb`, sorts by `appProperties.created` descending. Not the wrong-account bug; the real list gaps are in Part C below.

**Restore gaps against the Part C spec:** list shows the raw ISO time and the device UUID (no phone name, no app version: `appProperties` only holds schema/created/device, version is inside the encrypted manifest); nothing is preselected (`selected = null`); after a restore nothing checks whether the Drive account differs; the "newer app version" text is a raw `require` message, not a string resource.
**Open question for Udit (touches F-C2 / privacy):** phone name and app version in the list need two more `appProperties` keys (`METADATA_KEYS` allows only version/date/created/device/schema; `version` is allowed but never written). Adding them changes what is stored on Drive in plaintext, not the file format or encryption. Old backups would show "Unknown phone". I will write `version` and a phone *model* name only if you approve.

### Planned fix per part
- **A** build fails for internal/release when the web client id is blank; `signInMessage` maps `GoogleIdResult.Failed` codes, `NoAccount` (add an account), Network, DeviceNotVerified (install from Play / update Play services), ServerRejected; Cancelled stays silent; `scripts/print-signing-sha1.sh`; `drive-setup.md` lists every SHA-1 and its source. **Decision needed on #1 (STOP item):** how should debug/internal builds pass the server's integrity check? Options: (a) server env `INTEGRITY_REQUIRE_RECOGNIZED=false` on the test project only, (b) ship internal builds through Play internal testing so they are recognised, (c) a signed debug bypass on the server. (a)+(b) need no code; (c) is a security change. I recommend (b) for internal and (a) on the dev server for debug.
- **B** store the chosen account; toggle turns on only after interactive authorization succeeds; if the stored account is no longer on the phone, drop it and show the account picker (fixes #3); `BackupState` gains `NEEDS_RECONNECT` / `FAILED_NETWORK`; worker records state, posts one notification "Backup paused · Reconnect Google Drive", returns success-without-retry until the user acts (F-C7); `changeConnection` no longer turns the setting off.
- **C** list with date, phone name, version, newest valid preselected; plain wrong-passphrase and newer-version messages as strings; reconnect prompt when the Drive account differs after a restore; tests below.
- **D** waits for Udit's flaw list.

### Test list (written first, red before green)
A: `SignInMessageTest` (every `GoogleIdResult`/`SignInResult` case, cancel = null), build check for blank id. B: `BackupStateMachineTest` with fake authorization + transport (OFF→ON only after consent; RUNNING→NEEDS_RECONNECT on consent error; FAILED_NETWORK retries; worker never loops on a consent error; account removed/added ×5). C: restore after 1, 2 and 5 earlier restores; after remove/add; with 3 backups (newest preselected); wrong then right passphrase; failure halfway leaves rows unchanged; old-format golden still restores; plain messages. Existing `BackupCoordinatorTest`, `DriveTransportTest` stay green.

### [Udit] before part A — please send
1. **Step 9 flaw list** (screen, steps, expected, actual). Part D is built only from it.
2. **Logcat** from one failed sign-in on debug and one on internal (the lines tell causes 1, 7 and 8 apart).
3. **Google Cloud console:** the OAuth clients (Web + Android) with their SHA-1s. **Play Console:** app-signing SHA-1 and upload SHA-1. (`signing.properties` exists locally, so `./gradlew :app:signingReport` will print the upload key's SHA-1.)
4. Where internal/release builds get `pennypulse.googleWebClientId` (the committed `gradle.properties` already has one).
5. **Decision** on the integrity options above, and **yes/no** on writing `version` + phone model to Drive file properties.

STOP. Waiting for Udit.

## P16a Phase 0 (2026-11-25) — research and report, nothing in the app or server changed
Branch `Penny-Pulse-Phase-2-Step-10`, cut from `Penny-Pulse-Phase-2-Step-9-Fixes` (`d4fc855e`). **Gate note:** the prompt says "if progress does not show P15 done, STOP". It does not: P15 stopped after its Phase 0. Udit chose to do step 10 first, so this Phase 0 went ahead. The P15 fixes (sign-in, backup, restore) are not on this branch. Read for this report: LLD 22 (all), LLD 21 §2-§11 by section, Decision Log (latest entries), the code named below.

**Q1 first, because the prompt says STOP on it.** LLD 22 is `status: proposed` and its §24 asks Udit to approve HL1-HL29 and 14 open decisions. The Decision Log's last entry is PP-D106 (Haiku via the IBM gateway); **there is no entry approving LLD 22**, HL1-HL29, people-name masking, playbook v2, or the 10a/10b split. Nothing below may be built until that entry exists.

### a. LLD 22 §22 against the code
| LLD 22 says | Today | What changes in 10a |
|---|---|---|
| `harness/Harness.kt` adds `LaneSelector`, hands L2-L4 to `AgentLoop` | `Harness` (460 lines) does preflight gates, prepare, understand, `Router.route`, then `perform` per `Task`. `Task.Question` runs `QuestionAnswerer` (the `WorkflowRunner`); `Task.CantAnswerYet` is the only "no workflow" outcome | New `LaneSelector` between `Router` and `perform`; `CantAnswerYet` becomes L3 for questions with the loop on |
| `ConversationState.kt` becomes `SessionState` | In-memory: last 3 masked turns, one open row ask, queued asks, waiting question, 6-hour idle reset | **10b.** In 10a it only gains the loop's open ask, snapshot and last refs; the 6-hour rule stays (S10-C8: C6 = today's turns) |
| `AskBack.kt` + `AskResolver` | `AskBack` handles money asks on log rows only (`AskTemplate`, `RowAsk`, `AskCard` with chips, max 2 per row) | New `AskResolver` and a loop ask type beside it; `RowAsk` untouched |
| `Router.kt` emits `Task.Investigate/Open/RenameChat` | `Router.route` maps segments to `Task`; question with `workflowId == null` is `CantAnswerYet` | Add `Task.Open`; `RenameChat` is 10b. `Intent` has no `RENAME_CHAT` (domain `Understanding.kt`), 10b |
| `WorkflowRunner` becomes `PlaybookRunner` (v1+v2) | Runs linear `steps` through `ActionExecutor` (channel AGENT), then template or one `workflow_explain` call | New `PlaybookRunner`; v1 path stays byte for byte (S10-C2) |
| new `loop/`, `context/`, `tools/`, `models/` | None exist | New packages in `:core:ai` (it already depends on `:core:actions`; `:core:domain` stays pure for the budget maths) |
| `models/ModelRouter` + `modelPolicy` config | `LocalFirstUnderstanders` (`:core:ailocal`) is the only routing: local first, else cloud, for *understanding only* | `ModelRouter` generalises it to four tasks. Config has no `modelPolicy` key (sections are `meta, killSwitches, features, limits, content, workflows, models`) |
| new actions `query_ledger`, `get_entry`; skills | None. Reads take a period id or `this/last` | Part A / D |
| `ai-converse` adds `agent_turn` (`summarise`, `reflect` are 10b) | `PURPOSES = log, route, workflow_explain, open_loop`; `open_loop` is the canned stub (`relay.ts`, `stubRelay`) | Part C |
| feature chat: ask card | Chat has `ChatItem.Answer/Live/Form/Note/Thinking/Notice`, `TracePanel`, `ActionChip`; the row ask appears as chips under a message | Part F; history screen / rename / new chat are 10b |
| `chat_conversation` columns, `penny_memory`, `penny_advice` | **Room changes: all 10b.** 10a changes no Room schema (CLAUDE.md stop-and-ask not triggered) | none |

### b. The actions (46 in code, not 47)
`docs/formats/action-names.txt`, `CatalogueTest.everyFrozenActionNameStillResolves` and the frozen-formats table all say **46**; I counted 46 `ActionName(...)` in `:core:actions` and none elsewhere. The prompt says 47. Also the code's `ActionKind` is `READ, NAVIGATE, WRITE, DESTRUCTIVE`: there is **no kind `A`** and no action of kind NAVIGATE (navigation is an intent, `HarnessEvent.OpenScreen`). LLD 22's "R · N · W · D · A" does not match the code.

Totals: **25 READ** (24 loop-safe + `export_data`, which makes a file and must never be offered), **17 WRITE**, **4 DESTRUCTIVE**. **Only `log_transaction` is `lockSafe`**; every read is `lockSafe = false`, so while locked no read runs (PolicyEngine `READ` + locked = deny). That matters for the snapshot (see Q7-3).

| Read | Output fields (sensitivity) | Can exceed 10 rows | Fixed periods only |
|---|---|---|---|
| `get_spending` | category P, spent P | no | period id + one category |
| `get_income` | total C, categories C | yes (categories) | period |
| `top_categories` | categories P | no (count clamped 1..MAX_TOP) | period |
| `compare_months` | category, spent_a/b, change, change_pct, trend: all P | no | two periods |
| `savings_this_month` | saved C, saved_of_income P | no | period |
| `spending_by_account` | account C, spent P | yes | period |
| `spending_by_day` | days, spent, days_passed, averages, busiest_day: P | yes (up to ~31 days) | period |
| `category_trend` | category, points, previous_average, last_complete, trend: P | yes (points) | N periods |
| `get_budget_status` | starts_on, ends_on P, expected_income C, categories P | yes | period |
| `budget_pace` | period_elapsed, categories P | yes | period |
| `safe_to_spend` | today C, left_today C, spent_today P, ahead C, band P | no | today |
| `days_left_in_period` | starts_on, ends_on, total, elapsed, left, budget_left, per_day_left: P | no | period |
| `biggest_entries` | id, date, direction, amount, category P, note NOTE, account C | yes (max 20) | period + category |
| `last_entries` | same row fields | yes (max 20) | current period |
| `unusual_entries` | same row fields | maybe (rule limits) | current period |
| `search_transactions` | same row fields | **yes, no cap** | period (optional) + words |
| `logging_gaps` | gaps, checked_from/to, logged_days: P | yes (gaps) | period |
| `no_spend_days` | count, from, to: P | no | period |
| `streak_status` | current, longest, freezes_left, logged_today: P | no | none |
| `list_accounts` | id P, name C, type P, archived P, balance C | yes | none |
| `get_balance` | balance C | no | none |
| `list_categories` | id, name, bucket, archived, usage: P | yes | kind |
| `list_open_proposals` | batches, rows, ready: P | no | none |
| `list_learned` | word NOTE, target C, confirmations P | yes | none |
| `export_data` | file C | n/a | not for the loop |

No read declares an `IDENTITY` field today. P = PUBLIC, C = CORE, NOTE = NOTE. **`query_ledger` candidates** (fixed period, one filter): `get_spending`, `get_income`, `top_categories`, `spending_by_account`, `spending_by_day`, `biggest_entries`, `last_entries`, `search_transactions`, `no_spend_days`, `logging_gaps`. They stay (they carry business rules or are the fast path), `query_ledger` sits beside them. The 10-row cap (LLD 22 §8.1) is not applied by any existing read, so the descriptor layer must clamp or mark `rows_truncated`.

### c. The normaliser's dates (`prepare/DateNormaliser.kt`)
Gives single-date candidates only (`FoundDate(value, words, tense)`, ids d1, d2...).
| Phrase | Today |
|---|---|
| today / aaj / aj / आज / tonight, yesterday, tomorrow (tmrw), day before yesterday, day after tomorrow | resolved |
| kal / कल, parso / परसों | resolved by the message's verb tense; with no verb **both** past and future are offered |
| weekday names (en, Hinglish, Hindi), "last Tuesday", "next Friday", pichle/agle + weekday | resolved to ONE date (most recent, today included; `last` = strictly before) |
| "12 Nov", "12/11", "2026-11-12", "12th" | **missing** (no day-month, no ISO, no ordinals) |
| "last 10 days", "N days ago", "past week" | **missing** |
| "this week", "last week", "this month", "last month", "last 3 months" | **missing** as dates (the router picks `this/last` period slots through the model, not the normaliser) |
| "weekends", "Saturdays", "Saturdays in October" | **missing** (singular weekday only; no plural; no month names at all) |
| ranges ("from 5 to 12 Nov") | **missing** (`DateCandidate` has no `to`) |
| "Diwali week" and festivals | **missing**, needs a calendar in signed config (Q6) |
| times ("9 pm", "raat 9 baje") | resolved (not needed by the loop) |

`query_ledger` needs: day-month and ISO dates; N-days-ago and last-N-days; week/month/period ranges; plural weekdays; month names; a range candidate type with `from`/`to` and tense-free resolution; budget-period awareness. This is an addition to `DateCandidate` (a domain type used by the understanding contract and the normaliser fixtures): a new field or a second candidate class, plus entries in `docs/formats/normaliser-fixtures.md`, which is a frozen format. **Needs Udit's approval (Q7-5).**

### d. The relay
`ai-converse/handler.ts` + `_shared/relay.ts`.
- **Purposes:** `log`, `route` (one non-streamed call with tools, replies one JSON `{calls:[...]}`), `workflow_explain` (one streamed call), `open_loop` (stub: three canned chunks, no model call, feature key `open_loop`, kind `normal`, so it counts a use today).
- **Order:** session -> body (max 64 KB) -> request id state (closed = reused) -> per-user rate limit (new questions only, 10/min) -> circuit breaker, daily use cap, daily token cap -> feature and allowance -> Play Integrity (bound to `requestId:purpose`) -> relay -> tokens -> count once per request id on success only -> optional anonymous question log -> `done` event.
- **Counting:** `relay.kind()`: `simple_read` is free (settings, navigation, help, a template workflow, `simple_read: true`); otherwise one use per request id (`countUse`, idempotent by id). Later calls of the same id are not new requests; they are bounded by **12 calls in 10 minutes per request id**.
- **Limits that will bite:** (1) 12 calls per id: a Max loop is 1 understand + up to 9 turns + ask replies + explain; tight. (2) 64 KB body: a 10k-token turn is ~40 KB of masked JSON, fine alone, close with long history. (3) Provider thinking is **already disabled** in `ica_haiku.ts` (matches S10-C10). (4) Step 7 allowance: from 1 Dec 2026 **no plan has a limit** (`docs/server.md`), so "budget hit on Free" is a turn/tool budget, not an allowance.
- **What `agent_turn` needs:** a new purpose (and `PURPOSE_FEATURE`); a `agent_turn.v1` prompt in `_shared/prompts` (system layer C1, server-side by prompt version, as `route.v1` is); one forced tool (or JSON text) the phone decodes with `TurnCodec`; a per-request-id turn counter and a plan-based turn cap checked on the server (S10-C7); count on **success of the first turn only**, never again for later turns or extra questions (HL14, HL29: up to 3 cloud questions = 1 use); streaming for the final answer only; `promptVersion` into the question log; raise or special-case the 12-call bound for `agent_turn`; unit tests in `server/supabase/tests`.

### e. Workflow files v1 and the frozen-format rules
- 26 workflows in `config/source/test.json` (`workflows` array), each: `id`, `version` (int, the file's own version, currently 1), `minAppVersion`, `featureKey`, `examples`, `slots[{name,type,default}]`, linear `steps[{action,args}]`, `explain{instruction?,template?}`, optional `visual`. 17 are template-only and 9 explain with a cloud `instruction`: budget_health, compare_last_month, category_trend, overspend_why, unusual_spends, savings_trend, weekday_weekend, month_summary, can_i_spend. The five proposed for v2 are **all E workflows with 1-4 steps**, so they map cleanly to `open` + `agent`.
- Rules: `WorkflowValidator` needs id, `version >= 1`, at least one step, every action known, every slot type known; `WorkflowLibrary.canRun` also needs `minAppVersion` satisfied, every action bound in `WorkflowBindings`, and `explain.template` or `instruction`. `FormatJson` has `ignoreUnknownKeys = true`. Frozen by `WorkflowFormatTest` (samples in `core/formats/src/test/resources/workflows`); docs/formats/README: adding is fine, removing or renaming fails a test.
- **What this means for v2:** (1) a v2 file in the same signed config would be read by this app version as a v1 file with **no `steps`** (the LLD's `open` replaces them), which fails `no_steps` and is skipped. That is the safe fall-back, but it means a v2 playbook silently disappears on an old app unless the v1 file stays beside it (same id, `minAppVersion` decides which one runs; `WorkflowLibrary.all()` keeps the **first** id, so order matters). (2) LLD 22 uses `formatVersion: 2` but today's `version` already means "this file's revision"; they would collide. (3) The config is `schema 1`, signed; a new section shape needs the `ConfigVerifier` per-section validation extended and `docs/formats/config.md` updated.

### f. Chat UI and trace
- `feature/chat`: `ChatOverlay.kt` (616 lines: `Thread`, `Answer` with `TracePanel` and `ActionChip` follow-ups, `Form`, `ThinkingLine`, `Composer` with suggestion chips) and `ChatViewModel.kt` (835 lines, `ChatItem` = User, Answer, Note, Form, Live, Thinking, Notice). Trace: `core/ui/components/TracePanel.kt`, fed by `TraceRecorder` from `HarnessEvent`s (`StepStarted/Finished/Failed`, `Sent`, `Kept`, `StepData`, `CloudReply`, `Swapped`, `Guarded`, `Reasoning`, `Proposed`, `Asked`, `Replied`, `Done`). `Reasoning` today is the short `reasoning` text the understanding model returns for a question (already a visible note, not provider thinking).
- Where things go: **notes** and **plan changes** = new trace line kinds (new `HarnessEvent`s `Note`, `PlanChanged`, `FoundInData`; `TraceRecorder` and `TracePanel` extended, no new component); **proposal rows** under an answer = existing `Form` item (`Proposed` event, `ReviewDesk`); **multi-section answers** = several `Answer` blocks (or one answer with sections) each with `Visuals`; **ask card** = new, docked above the composer.
- **What the comp shows:** `design/ai-trace/ask-penny-trace.html` has the live run, a tapped phone step, a tapped cloud step, the finished answer with its chart, and a failed step with retry (its example is exactly an L3 question). It shows **no ask card above the composer, no plan-change line, no note line other than "written reasoning", no multi-section answer, no parked-ask "Resume" chip**. LLD 22 §12.1 only has an ASCII sketch and says "Udit to approve the design". So the ask card (S10-C15) and the plan-change/note line styles have **no comp**.

### Other findings that change the plan
1. **No `ModelRouter`, no refs, no `{USER_NAME}`, no people tokens.** `TokenTable` is per request with types `ACCOUNT, BALANCE, INCOME, SPENDABLE, NETWORTH, HOLDING, RESULT` (`{ACCOUNT_1}`); there is no `{r2.total}` reference form. `IdentityScrubber` already masks name, contacts, 9+ digit runs. Refs (HL5) are a new concept layered on `TokenTable`/`NumberGuard`; the number guard today checks the model's numbers against what it was given, it does not yet reject literals in *proposal arguments*.
2. **Fast-path tests that will change lane in part E (S10-C2).** `CantAnswerYet` is asserted in `HarnessTest`, `EdgeCasesTest` and `WorkflowRunnerTest`. They are the ones to list in the part E commit message.
3. **Konsist:** loop, context and tools go in `:core:ai`; feature modules may not import `core.data/database`; `:core:domain` stays pure Kotlin with Long money (budget skills).
4. **Server tests:** `server/supabase/tests` and `deno.json` are under `server/supabase/`; AGENTS.md's server line should say to run deno from there.

### Questions for Udit
**Q1. Approve LLD 22?** Not in the Decision Log. Please approve HL1-HL29 and §24 #1-#9, #12 (or say what to change), and I will draft the PP-D107 text for you to paste (I cannot edit the vault). Until then: STOP.
**Q2. Playbook v2.** Proposed: keep the file's `version` for its own revision and add `format: 2` (not `formatVersion`, which collides in meaning); v2 playbooks ship **beside** a v1 file with the same id so older apps keep the v1 template. Convert `overspend_why`, `budget_health`, `month_summary`, `can_i_spend`, `compare_last_month` and add `plan_budget`. All five are E workflows today. OK? (Frozen-format change: needs your yes and the number.)
**Q3. Budgets per plan.** LLD 22 §7.3 (turns 3/5/7, tools 3/6/10, asks 1/2/2, revisions 1/2/2, wall 20/30/40 s, tokens 6k/8k/10k) and HL29 (+1 turn per extra question, cap 5/7/9, 3 cloud questions per use). Note that from 1 Dec 2026 all plans have an unlimited cloud allowance and step 7 features are free for all, so Free vs Max only differ by these loop budgets. Accept, or change?
**Q4. Model for `agent_turn` in testing.** Recommend the same Haiku through the IBM gateway as step 7 (PP-D106), thinking disabled, one forced tool `turn` returning the JSON action, prompt id `agent_turn.v1`. Risk: the gateway was only checked for short tool calls; I will test 3-turn runs with the fake model first and with the real one in part C. OK?
**Q5. Ask card layout.** There is no comp. I need either your design or your approval of a proposal. I have **not** drawn one yet: a screenshot needs the chat theme tokens; tell me if you want it in this report (one Roborazzi render of the LLD §12.1 sketch with existing `ActionChip`/`ChoiceChip`, no new component) or will you supply a comp.
**Q6. Festival calendar ("Diwali week").** Recommend **later**: it needs a config section and a yearly maintenance rule. 10a handles "Diwali" as an unresolved date (the model gets no date candidate and must ask or say so).
**Q7. Ambiguities found.**
 1. The prompt and LLD say 47 actions and a kind `A`; code has 46 and no `A`. Confirm 46 and treat "D or A" as "D" only.
 2. Date candidates (c) need a new range type in a frozen contract; approve adding it (and fixtures).
 3. **Lock:** every read is `lockSafe = false`, but the snapshot answers simple reads "with no action call" (AL-09) and LLD 22 §4.1 L1. While locked, PP-D21 hides balances. Proposal: the snapshot is not built or used while locked; locked questions get "Unlock to see that" (preflight P4).
 4. Server: lift the 12-calls-per-10-minutes bound for `agent_turn` (up to 1 + 9 + asks), keep one use per request id.
 5. `export_data` is a READ that writes a file: never offered to the loop (add a `loopSafe` flag or a deny list in `ToolsetSelector`).
 6. LLD 22 §7.3 "Uses counted: 1" vs `open_loop` stub that counts today: switching the stub to the real loop changes what a Free user pays per question; confirm that is intended.
 7. People-name masking `{P1}` needs a list of known names: memory is 10b, so in 10a only names the user typed in the same message and contacts the scrubber already finds can be masked. Say if that is enough.

STOP. Waiting for Udit. (Nothing outside docs/progress.md was changed.)

### P16a Phase 0: Udit's answers and decisions (2026-11-25)
- **Q1 approved:** LLD 22 HL1-HL29 and §24 #1-#9, #12. The Decision Log (vault) still has no entry, so Udit should paste this as **PP-D107**: *"LLD 22 v2.1 is approved: HL1-HL29, people-name masking, budgets per plan §7.3 + HL29, playbook format v2 (ships beside v1), Room changes for 10b, session and history rules, reflection rules, summaries and reflection uncounted with a 20/day cap, step 10 split into 10a and 10b. Festival calendar later. Ask card follows the Claude phone app's question card."*
- **Q2 ok:** playbook format v2 as proposed: new key `format: 2` (the file's own `version` keeps its meaning); a v2 playbook ships **beside** a v1 file with the same id and a higher `minAppVersion`, so old apps keep running v1. Convert `overspend_why`, `budget_health`, `month_summary`, `can_i_spend`, `compare_last_month`; add `plan_budget`. Config stays schema 1.
- **Q3 ok:** budgets as LLD 22 §7.3 and HL29, in signed config.
- **Q4 ok:** Haiku via the IBM gateway, thinking off, one forced tool `turn`, prompt `agent_turn.v1`.
- **Q5:** the ask card looks like the Claude phone app's question card: docked above the composer; the question on top; 2-4 options as full-width tappable rows (label, optional one-line hint); a last row "Something else…" that focuses the composer; collapses to one line when scrolled away. Built only from existing `core:ui` tokens and rows; part F renders it with Roborazzi for Udit's sign-off before it counts as done.
- **Q6:** festival calendar later. In 10a "Diwali week" is an unresolved date: the model gets no candidate and says so or asks.
- **Q7, decided by me (Udit delegated), tell me if any is wrong:**
  1. 46 actions, no kind `A`. "D or A are never offered" is enforced as "D (and anything not READ)". Docs say 46.
  2. Dates: add a **new** `DateRangeCandidate` (ids r1, r2..) beside the unchanged `DateCandidate`, for day-month, ISO, N days ago, last N days, this/last week/month/period, plural weekdays and month names. Additive only; new cases go in `normaliser-fixtures.md`; no existing fixture changes.
  3. Locked app: the money snapshot is not built or read while locked; locked questions answer "Unlock to see that" (preflight P4). No change to `lockSafe`.
  4. Server: `agent_turn` is outside the 12-calls-per-10-minutes bound and has its own cap = the plan's turn budget + 3; still one use per request id, counted on the first successful turn only.
  5. `export_data` and every non-READ action are excluded by `ToolsetSelector` through a fixed deny list in `:core:ai`; no change to a shared port.
  6. The real loop counts one use per message (the stub did too). All plans are unlimited from 1 Dec, so there is no user-visible cost change.
  7. Names masked as `{Pn}` in 10a: contacts the scrubber already finds plus names typed in the same message; remembered people come with memory in 10b.

Phase 0 is closed. **P16a next part: A** (tool cards, results and `query_ledger`). Reminder: P15 (sign-in, backup, restore) is still open; it is not on this branch.

### P16a part A (2026-11-25)

- Added app tool cards and projected results for all 27 READ actions. The selector applies the gate and lock policy, supports one toolset expansion, and excludes export and non-reads. Money refs and account placeholder values stay on the phone.
- Registered `query_ledger` and `get_entry` through `ActionExecutor`. Ledger reads use saved budget periods, cap results at 10 rows with an uncapped count, and report the date range used and exclusions. Transfers appear once when included. “To review” refers to saved transactions marked for review.
- Added date-range candidates and English, Hinglish, and Hindi fixtures. “This month” and “last month” use budget periods. Named months use calendar dates. Festival phrases remain unresolved per Phase 0.
- Verified the tool-card snapshot, every read projection, candidate-only arguments, ledger filters and comparisons, and a Room-backed test for transfers, review marks and soft deletes. The existing fast-path action outputs are preserved.
- Kept `AGENTS.md` and `CLAUDE.md` in sync. The vault was consulted read-only.

- Passed `ktlintCheck detekt test verifyRoborazziDebug`, Debug/Internal/Release APK assembly, and the token and sample-data guards. The broader Android `check` task reported existing lint errors in voice, auth, plans and analysis.

**P16a next part: B** (context layers, money snapshot, turn codec and request privacy).

### P16a part B (2026-11-25)

- Chat opens with a local money snapshot built from existing reads. The cache refreshes after executor writes and at the local day boundary, including budget rollover. Confirmed review batches keep the cache unavailable until their outer transaction ends. A locked app cannot warm or serve the snapshot.
- Existing single-step templates can use snapshot-backed spending, safe-to-spend, pace, days-left and streak results. AL-09 is verified by a warm-snapshot workflow test with zero action calls.
- Added ordered C1–C9 and C11 context, verified-config budget overrides, and shape validation for the six turn actions. C6 includes conversation messages from the current local day. Budget compaction drops the oldest turns until P16b supplies summaries.
- Request refs live only on the phone. The new encoder masks identities and clear person mentions, including financial values typed in digits or written out, then lints the serialized body. Agent requests are prepared locally in this part. Part C connects the relay.
- Snapshot coverage uses the app's current data and read actions. Upcoming recurring items and goal progress depend on the recurring and goal features. The vault stayed read-only.

- Passed `ktlintCheck detekt test verifyRoborazziDebug`, the token and sample-data guards, and Debug, Internal and Release assembly. Tests cover 12 lane and language combinations, compaction, outbound privacy canaries, all six turn actions and cache invalidation. The chat note test now waits for the expected note to appear.

**P16a next part: C** (agent loop, task ledger, turn validation, and the relay).

### P16a part A review follow-up (2026-11-25)

- Guarded bare “May”, “March” and “August” candidates with date cues and aligned yearless numeric dates with named dates.
- For custom ledger ranges, `previous_period` uses the immediately preceding equal-length window. Tool facts show both windows. Unequal windows report values without a percentage change.
- Aligned the appended fixtures with the existing JSON indentation and restored both repository guidance files to their pre-Part-A text.
- Verified the new date and comparison cases and passed `ktlintCheck detekt test`.

### P16a part C (2026-11-25)

- Added the bounded agent loop, turn validator, request-scoped task ledger, parallel reads, plan revision, coverage rewrite, resolver-backed asks and local fallback. An open-loop handoff keeps the ledger and request ID. Proposal turns return a validated review intent. Playbook-specific proposal rows belong to Part D.
- Chat groups multiple validated question segments under one request. Single-step template questions run on the phone first. Up to three cloud questions share the turn budget and the rest become “Ask now” chips. Questions accompanying a log wait for the review form. Single-question workflow routing continues through the existing runner until Parts D and E.
- Checkpoints live in the app’s no-backup directory. They carry the remaining budget, steps and local bindings. Chat opening checks the last user message for an interrupted request. A live request can resume under its original ID. After its deadline, the phone can show completed work and uncovered goals. Chat deletion also removes checkpoints.
- Fixed UUIDs at the request boundary. Structured database UUIDs receive short, reversible local refs, including in the snapshot, ledger rows and entry lookups. Free text still passes through contact lint. Recognized merchant and payment names stay visible while explicit person names are masked.
- The relay now uses the versioned Haiku turn prompt and required turn tool. Only final answer text produces text deltas. Attempt reservations enforce the server plan cap across concurrent calls, and a successful request ID counts once. The migration was exercised on local Supabase.
- Verified UUID round trips through the real ledger and entry tools, a five-entry snapshot, merchant masking, and phone-number blocking. Fake-model tests cover parallel and repeated reads, plan edits, a forced final answer, invalid turns, resolver-backed and user-only asks, two and five questions, process restart and local money refs.
- Passed Android ktlint, detekt, unit and architecture tests, Roborazzi verification, Debug/Internal/Release assembly, token and sample-data checks. Passed Deno checks, 102 function tests, three local integration tests and 166 database assertions. The gateway and phone walkthrough remain for the later live test. No hosted changes were deployed.

**P16a next part: D** (playbooks v2 and budget proposals).

### P16a part D (2026-11-25) — playbooks v2 and plan_budget
- **Format v2** (`core/formats` `Playbook.kt`, `docs/formats/playbook-v2.md`): `format: 2`, `open` steps `r1..rN`, `agent` limits, `answer.template` required. It ships in its **own** config section `playbooks` (so a phone from before v2 ignores it and keeps the v1 file of the same id), not beside the v1 file in `workflows` as Phase 0 first said: the library keeps the first file of an id, so a v2 file ahead of its v1 twin would have hidden it from old phones. `Playbooks.fromV1` reads a v1 file as v2; the v1 runner and the 26 v1 files are untouched. Config `configVersion` 2 -> 3 on the test channel; prod has no workflows today and got no playbooks.
- **Shipped (test channel):** `overspend_why`, `budget_health`, `month_summary`, `can_i_spend`, `compare_last_month` (each keeps its v1 file) and the new `plan_budget`. The other 21 stay v1. `ShippedPlaybooksTest` checks every step, argument and proposal against the real tool cards.
- **Skills** (pure Kotlin, Long money, no Double/Float, `domain/budget/plan/BudgetPlanning.kt`): `BudgetBasis` (projects an unfinished period from the days used, sets aside one-offs above 3x the category median, 3-period average, trend, data depth), `LimitSuggester` (same_as_basis, trim_overspend, save_more, average; cut and keep adjustments; fixed costs kept; flexible limits scaled to income minus the savings goal; rounding to ₹100 under ₹5,000 and ₹500 above; never below what is already spent; EXCLUDED bucket and income categories never; no history = no limit), `RecurringDetector`. Three READ actions wrap them: `budget_basis`, `suggest_limits`, `recurring_detector` (action names 48 -> 51, tool cards up to 20 rows for these three).
- **PlaybookRunner** (`core/ai/playbook`): slots by resolver before any ask (`SnapshotSlotResolver`), opening steps run together, hand-off to `AgentLoop` with the playbook card (`context.playbook`), `maxExtraSteps` as the loop's extra-call cap (new `AgentRequest.maxCalls`), and a proposal turned into review rows filled on the phone from refs. A required slot nothing can fill comes back as `NeedsSlot` for the caller to ask.
- **Proposals:** `TurnAction.Propose` now takes `args` (one row) or `rows` (up to 20 rows of one action), never both; the relay and `agent_turn.v1` say so. `Proposal.SetLimit` and `CopyBudgets` gained an optional `periodId` (stored as `period_id` in the proposal JSON; null = the period holding today), so "next month" rows save to the next period. A row whose category is unknown, archived, income, or whose amount is not a positive reference is dropped before the form.
- **Fallback:** every v2 playbook has `answer.template`; the loop shows it with the facts when the cloud cannot answer (`LoopOutcome.Reply.degraded` says why). For `plan_budget` that also puts one `CopyBudgets` row for the target period in the form, free (BG-10); the same happens after two invalid turns.
- **Tests (green):** `BudgetPlanningTest` (17: BG-01, 02, 04, 05, 07, 08, 09, rounding, floor, cut/keep, each strategy), `PlanReadsTest` (5: what counts and what does not, next period, EXCLUDED bucket, fixed bills), `PlaybookFormatTest` (6), `ShippedPlaybooksTest` (6), `PlaybookRunnerTest` (9: slots, parallel opening, plan_budget rows for the next period, literal amount refused, BG-10, mode none, extra-step cap, locked), `TurnCodecTest` (+1), `ToolCardsTest` (+3 tools, snapshot updated), `CatalogueTest` (51), server `relay_test.ts` (+1, 103 pass). BG-03 (next period already has limits) and BG-06 (income unknown) are carried as facts (`target_has_limits`, `income`) the model must act on; they have no test of their own yet.
- **Deviations and open items.** (1) Nothing calls the runner yet: `GroupedQuestions` still routes questions through the v1 `WorkflowRunner`; the lane selector in part E hands L2 questions to `PlaybookRunner`. (2) The playbook's visual is not built (the model's answer may carry one); `answer.visual` is read but unused. (3) New English lines, for approval: "Edit any row before saving." and, for `plan_budget` only, "I can't plan this right now. Copy last month's budget? Check the row and save." (built into the runner; no content-library key yet, since the content library must be identical in both source files and the bundled copy). (4) `agent_turn.v1` text was amended in place (it has not shipped). (5) Part A items still open from my review: `query_ledger` counts entries marked "excluded from budget" that `get_spending` leaves out. (The other item I raised, tools offered without the feature gate, was wrong: `ToolsetSelector` goes through `PolicyEngine`, which asks the gate.)

**P16a next part: E** (lane selector, open loop, ModelRouter).

### P16a part E · 2026-11-25

Chat now sends validated question segments to the template runner, a signed v2 playbook, or the open loop. Direct operations still use Router. A question accompanying a log waits for the review form. An affordability question can select `can_i_spend`, and budget setup that asks Penny to choose the amounts can select `plan_budget`. Policy-only questions offer a screen link. A medium-confidence playbook answer can reopen as an investigation under its original request ID. “Tell me more” runs a template in agent mode.

The signed config source now includes worker chains for understanding, ask replies, agent turns and explanation. The device checks installation, self-test, warmth, power saver, thermal state, connectivity and lock state. The cloud path also checks entitlement, consent and a five-minute server-busy cooldown. A relay regression exercises a free template followed by a counted explanation and a same-ID correction. The local-model regression now requires a marginal model to be skipped even when offline.

`query_ledger` omits excluded expenses from the requested window and its comparison window. A regression checks the row count and both monetary totals. Explicit transfer reads and direct entry lookup remain available.

P16a next part: F.

### P16a part F · 2026-11-25

The ask card docks above the composer and supports collapsing, selecting an option and typing or speaking a reply. The resolver tries an option match and an ask-kind parser before requesting understanding with the pending question. An unrelated request parks the ask with a resume chip. A reply that also starts a request answers the ask first and queues the new request. An unclear reply shows the options once before parking.

The trace groups steps by goal and distinguishes plan changes from facts found in local data. Multi-section replies can show a visual and follow-ups for each section. Five Lilac screenshot tests cover the open ask, parked ask, multi-section reply, plan change and partial answer. The screenshots were reviewed against the trace comp. Udit’s visual sign-off and a real-device run with a live provider remain pending.

Android lint, static analysis, tests, screenshot verification and debug, internal and release assembly passed. Server checks passed with 104 tests, three additional local integration tests and 166 database assertions.

P16a next part: G.

### P16a part G · 2026-11-25

The JVM replays 189 recorded-model cases (63 English, 63 Hinglish, 63 Hindi) across all four lanes. Each language has ten budget-planning requests and ten two-question messages. The tests check resolved slots, reads, monetary references, final facts, avoided asks, ordered sections, and editable next-period proposals. The AL index maps every §19 row in 10a scope to named regressions and identifies the deferred rows. [Corpus](test-plans/golden-agent.jsonl) · [Edge-case index](test-plans/P16a-edge-cases.md)

Checks exposed several differences at the boundaries. Empty reads now have a distinct ledger status. An explicit topic change stops the old investigation at a turn boundary and retains its trace. A third revision leaves a trace note. An unresolved festival period can reach the ask card. Explicit friend and colleague mentions with the same name can keep separate private references through restoration. A written answer containing the profile name as a literal requires a rewrite. The policy lane recognises Hindi refund questions. One sign-in UI test now waits for both the sign-in state and the independently emitted chat item before checking them.

Only the internal app installs the local diagnostic sink (`PennyAgentMetrics`). It reports lane, turns, tool calls, asks, avoided asks, revisions, budget stops, fallbacks, corrections, model per task and a reference cost per call and per question. The cost uses four characters per estimated token and reference rates of USD 1 and 5 per million input and output tokens. Hidden provider prompts and billing adjustments are outside the estimate. The sink emits fixed metric names and integer values.

The signed internal APK bundles test config v8. Its base is the verified hosted test v7 (including the published plan matrix), with the six v2 playbooks, agent limits and model policy from the branch. This lets a test phone load the playbooks on first launch. A future remote config must be newer than v8 to supersede the bundle. The server and hosted config were not deployed during Part G. Live provider and phone results remain for the owner.

Passed Android ktlint, detekt, JVM and Android unit tests, screenshot verification, debug/internal/release assembly, token and sample-data guards. Verified the internal APK signature, package, ABI and bundled signed payload. Phone walkthrough and result capture are in [P16a part H](test-plans/P16a-part-H.md).

P16a next part: H (Udit’s phone walkthrough and visual sign-off).

### P16a done (recorded 2026-11-27, Udit confirmed part H in session)

## P17 Phase 0 (2026-11-27) — research for step 11, branch `Penny-Pulse-Phase-2-Step-11`

Design source: vault `LLD 23 Spending Behaviour Engine and Diagnose Overspending (1).md` (v1.0, decided 27 Nov). Paths below are under `android/` unless noted.

### a. Txn write paths and time fields
- One insert and three updates, all in `core/data/.../budget/TransactionRepository.kt`. Every caller goes through `ActionExecutor` (`LogTransactionAction` / `EditTransactionAction` in `core/actions/.../records/TransactionActions.kt`).
- **Insert, `save()` (:58-105).**
  - `occurredOnLocal` is the chosen date, or today if none was chosen.
  - `occurredAt` is the save time when the date is today, and **12:00 local** otherwise (:77-83). **Noon stamping confirmed.**
  - `createdAt` and `updatedAt` are the save time.
  - `metadata` stays `"{}"`, so no time zone is stored.
  - `entryMethod` is hardcoded to `"keypad"` for every caller (:89), voice and review included.
- **`edit()` (:145-202):** sets 12:00 when the date changed (:162); otherwise it keeps `occurredAt`. `createdAt` is never touched.
- **`changeDate()` (:111-137):** always sets 12:00. It has no callers in `src/main`.
- **Callers.**
  - Keypad and the edit screen: `feature/add/.../AddViewModel.kt:463-490`. A new entry dated today passes `date = null`.
  - Voice/chat result form and the review list: `core/actions/.../review/ProposalService.kt:202-213` (new rows) and `:235` (edits).
- **Not built:** SMS writer or parser, import, backup restore, and split/refund/adjustment writes. The `is_refund`, `refunds_txn_id` and `split_parent_txn_id` columns exist but nothing writes them.
- **Room:** `PennyDatabase.VERSION = 4`. The latest migration is `MIGRATION_3_4`. Schema JSON `core/database/schemas/.../4.json`. `ChatDatabase` is v1.
- **Backup:** no restore and no backup format constant. Only `DataExporter.kt:29` writes `schema_version 1` and `database_schema_version`.

### b. Pace, budget_pace, budget_tight
- **Pace.** `PaceCalculator` (`BudgetMath.kt:40-48`): pace = completed days ÷ days in the period.
- **Verdict.** `LimitMath.figures` (`:70-95`):
  - Breached when remaining < 0.
  - OverPace when spent% − pace > 5 pp.
  - UnderPace when pace − spent% > 5 pp.
  - So an EMI paid on day 1 shows "100 %, OverPace" or "Breached".
- **`budget_pace` tool card** (`core/ai/.../tools/ReadDefinitions.kt:191-205`): accepts only `period`.
  - The v1 runner (`WorkflowBindings.kt:164-180`) honours `only` through `PaceFilter`.
  - The v2 path does not.
- **Readers of the pace verdict:**
  - `SnapshotSlotResolver` (`SlotResolver.kt:20-35`, `over_pace_categories` = first Breached/OverPace, so EMI)
  - `TurnValidator.kt:102-104`
  - `MoneySnapshot.kt:58,71,122-131`
  - `WorkflowRunner.kt:201`
- **Why "Tell me more" fails.**
  - `Playbooks.fromV1` (`formats/Playbook.kt:79-95`) copies the args verbatim. `PlaybookValidator` doesn't check argument names.
  - At run time, `AppActionProvider.Arguments` (`:113-118`) throws `BadArg("only")`. The step is recorded as failed: "Could not check budget_pace" (`PlaybookRunner.kt:170-180`).
  - `PlaybookLibrary.canRun` would catch it, but converted v1 files never pass through it.
- **Test gap.** `ShippedPlaybooksTest` checks v2 files against the tool cards but never converts v1 files, so `budget_tight`'s `only` (`config/source/test.json:2660-2690`, `base.ts:4043`) is missed.
- **Fallback text.** `AgentLoop.finish` (`:448-456`) leads to `terminal()`. "I couldn't finish checking this" is hardcoded **English only** at `:465` (per goal, when there is no `localResult`) and `:495` (budget, when facts are blank). `facts` only joins *done* steps, so a successful opening read already counts. The ×3 failure on 25 Nov had no done step.

### c. What can seed commitments
- **`RecurringDetector`** (`domain/budget/plan/BudgetPlanning.kt:326-366`). Pure.
  - It groups by (category, note label).
  - A group counts when it appears in ≥ 2 periods and ≥ half of its amounts are within ±10 % of the median.
  - It writes nothing. `fixedCategories()` = recurring share ≥ 50 %.
- **`recurring` table** (`PortedSchema.kt:443-485`): full schema, but **no production writer** (only tests call `insertRecurring`). `txn` has no `recurring_id`.
  - So LLD §4.3 rule 1 (linked to a `recurring` row) is inert today.
  - Rules 2 and 3 work: template key or flexibility 1, and the detector.
- **BudgetBasis:** `SPIKE_FACTOR = 3`, `SPIKE_MIN_ENTRIES = 3`, `MIN_DATA_DAYS = 10`, `AVERAGE_PERIODS = 3`. These match LLD §5.6.
- **Commitment template keys present** (`penny_seed.sql:361-390`), with default flexibility:

  | LLD 23 name | Template key | Default flexibility |
  |---|---|---|
  | EMI & Loans | `emi_loans` | 1 |
  | Rent | **`rent_housing`** | 1 |
  | Bills & Utilities | `bills` | 2 |
  | Insurance | `insurance` | 1 (non-starter) |
  | Subscriptions | `subscriptions` | **4** (non-starter) |

  - Close candidate: `mobile_internet` (2).
  - `category.template_key` exists (nullable FK). `category.flexibility` and `budget_limit.flexibility_override` exist.

### d. Coverage inputs today
- **`habit_log`:** one row per day. `txn_count`, `logged` and `freeze_used` are written.
  - **`zero_spend_confirmed` is never written** (no "nothing spent today" action).
- **Streak** (`StreakCalculator`) replays manual created dates.
- **SMS reader (LLD 12): not built.** No permission, receiver, parser or health state.
- **Usable today:** `entries` (txn dates) and `bracketed` (derived from logged days).
  - `zero_confirmed` will stay empty until a writer exists.
  - `sms_healthy` is always false.

### e. Visuals and Records
- **`VisualKind`** (`core/formats/.../Visual.kt:12`): STAT, HBAR, VBAR, LINE, BAR_LINE, DONUT, PROGRESS, CALENDAR, TABLE. An unknown kind decodes to TABLE.
  - LINE allows ≤ 3 series and ≤ 60 points. Frozen as "Visual spec v1" (`docs/formats/README.md:12`).
  - Fixtures: `core/formats/src/test/resources/visuals/*.json`.
  - Renderer: `core/ui/.../components/Visuals.kt` `LineRenderer` (`:274-312`).
- **Forecast variant, proposed without a new enum value:**
  - new `Series.role` values: `forecast` (dashed), `whatif` (dashed), `limit` (horizontal reference), `range` (band);
  - an optional `todayIndex`;
  - spec `v: 2`.
  - An older app ignores the roles and draws plain lines.
- **Records:** route `"records"` has no nav args (`PennyPulseRoot.kt:302`). `RecordsViewModel` reads only `period`, `selected` and `filter` (ALL/EXPENSE/INCOME/TO_REVIEW).
  - `PennyPulseRoot.kt:215` **drops** the periodId and categoryId of `ChatEffect.OpenScreen`.
  - **Evidence chips need:** a route with args (`records?period=&category=&ids=`), an `OpenScreen` ids field, and an id/category predicate in the records view.
  - That is plumbing, no new component.

### f. Session state
- **`ConversationState`** (`core/ai/.../harness/ConversationState.kt:14`): in memory, 6 h idle reset, holds `lastWorkflow(id, slots)`. **The `QuestionFrame` goes here**, next to `lastWorkflow`, cleared in `clear()`.
- **"Tell me more"** is one closure in `GroupedQuestions.kt:276-281` (one pending escalation at a time). Its slots aren't in state.
- **Sections:** `AnswerPart(goal, text, visual, followups)`.
- **A new READ skill plugs into `ToolProvider`** (`ToolCatalog.kt:137`) without a new port method.
- **`MoneySnapshot.SnapshotFacts`** (`MoneySnapshot.kt:50`) gets the new fields in part F.

### g. Normaliser (`core/ai/.../prepare/`)
- **Dates:** today/yesterday/kal/parso and weekdays in en, hi-Latn and hi.
- **Ranges:** weekends, weekdays, this/last period/month/week, "last N days", "N days ago", explicit ranges.
- **Times:** "9 pm", "1:05", "raat 9 baje". subah/dopahar/shaam/raat shift the hour.
- **Missing:**
  - dayparts as categories of time (lunch, dinner, breakfast, nashta, "khaana raat ka")
  - "around 1" (a bare number is rejected), "just paid"
  - "first 20 days"
- **Times never feed `occurred_at` today.**

### h. Timing
- **Device.** The Free limit is 20 s (`TaskLedger.kt:30`, config `limits.agentLoop.free.seconds`).
  - The deadline is set when the loop `Session` is built (`AgentLoop.kt:134`).
  - That is **after** understand and after the playbook opening reads.
  - **So the device clock already counts loop time only.**
- **The real wall** is the per-request 20 s timeout in two places, which bites a ~20 s agent turn:
  - server `_shared/model/ica_haiku.ts` (`timeoutMs ?? 20_000`);
  - relay client `ServerHttp.kt:84` (`TIMEOUT_MS = 20_000`, stream read 30 s).
- **Part A proposal:**
  - Give the loop's model turn the remaining loop budget as its request timeout. Today the HTTP/server 20 s cuts it first.
  - Record loop ms in the trace.
  - Rely on SB3 local-first rendering.

### Proposed migrations
| Part | Room version | Changes |
|---|---|---|
| B | **4 → 5** | `txn` + `time_basis TEXT NOT NULL DEFAULT 'unknown'`, `time_window_min INTEGER`, `daypart TEXT`, `source_at TEXT`, `logging_session_id TEXT`. Backfill per §4.1: `logging` where occurred_at = created_at and the dates are equal. Everything else stays `unknown`, including the 12:00 rows. The made-up noon is **kept** in `occurred_at` but untrusted by basis, so the edit preserves history |
| C | none | Profile cache in memory, keyed like `MoneySnapshot` (day + write revision). The `behaviour_profile` table is deferred unless C shows a need |
| G | next after P16b part I (likely 6 → 7) | `behaviour_label`, `spend_preference`, `behaviour_dismissal` |
| H | next (likely 7 → 8) | `txn_link` |

- **Backup:** there is no restore yet, so only `DataExporter` gains the new columns. "Old backups restore" has nothing to test until LLD 16 restore exists.
- **Separate question:** should `entry_method` stop being hardcoded `keypad` in part B? Voice and review rows need their own capture path for the time basis. `ctx.channel` is available.

### Proposed config block (`behaviour.*`, all defaults in code; read like `limits.agentContext`, or as a new top-level `behaviour` section)
```json
"behaviour": {
  "commitmentTemplates": ["emi_loans","rent_housing","bills","insurance","subscriptions"],
  "loggingSessionMinutes": 3,
  "promptness": {"medianGapMinutes": 20, "minMatches": 5},
  "coverage": {"minShare": 0.5, "minObservedDays": 10, "bracketLoggedShare14d": 0.8, "smsHealthyDays": 2},
  "routine": {"windowDays": 28, "minDays": 4, "minSpanDays": 7, "minWeeks": 2, "burstMaxDays": 4,
              "timeMinDays": 4, "timeHalfWindowMin": 45, "bimodalRatio": 2, "bimodalMinDays": 4,
              "amountBandPct": 35, "weekdayShare": 0.8, "minWeekendObserved": 2, "dormantWeeks": 2, "changeDays": 14},
  "addOn": {"maxShareOfAnchor": 0.4, "minDays": 4},
  "smallLeak": {"maxMinor": 15000, "maxBudgetShare": 0.05},
  "occasion": {"spikeFactor": 3, "spikePercentile": 90, "clusterDays": 3, "sequenceHours": 3, "minComparable": 2, "recurringPeriods": 2},
  "repayment": {"windowDays": 21, "splitMaxN": 6},
  "drift": {"categoryPctPerPeriod": 10, "categoryPeriods": 3, "pricePct": 15, "paydayDays": 5, "paydayFactor": 1.5, "lateNightFrom": "22:00", "lateNightTo": "02:00", "duplicateMinutes": 2},
  "forecast": {"historyPeriods": 3, "minObservedDaysThisPeriod": 10, "rangeWeeks": 3},
  "claimGuard": {"en": {}, "hi-Latn": {}, "hi": {}}
}
```
(Share values are config-only ratios, not money. Money stays Long minor units. Claim-guard word lists are filled in part D.)

### Sketches for the two UI items (need Udit's comp)
Forecast chart (LINE, variant forecast):
```
₹  ┤                      ╌╌╌╌ ₹32,500 what-if
   ┤  ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─  Plan ₹30,000
   ┤               ╭╌╌╌╌╌╌╌╌ ₹29,500 usual
   ┤          ╭────╯   ┃ electricity due 28
   ┤ ╭────────╯ today
   └─1───────────24──────30
```
Review row / edit screen time line (one line under the date, tap opens the existing time picker):
```
Food · ₹180                     Lunch
Today                     
1:05 pm · from logging time        ← small, secondary text token
```

### Questions for Udit
- **Q1** Are migrations 4→5 (part B), none in C, the next numbers after P16b for G and H, and keeping the old noon instant but marking it `unknown` OK? Should part B also fix the hardcoded `entry_method`?
- **Q2** Do you approve the two sketches above, or will you send comps? Is the chart OK as new `Series` roles plus spec `v: 2` rather than a new `VisualKind`?
- **Q3** The keys are `emi_loans`, `rent_housing`, `bills`, `insurance` and `subscriptions`; add `mobile_internet`? `subscriptions` defaults to flexibility 4: still committed?
- **Q4** These findings contradict LLD 23 or the prompt:
  1. The SMS reader isn't built, so `sms_healthy` and the SMS-boundary work in B are limited to a parser-output type plus tests.
  2. `zero_spend_confirmed` has no writer, so coverage relies on entries and bracketed days. Should a "nothing spent today" action be added? It would be new UI.
  3. No backup restore exists.
  4. The `recurring` table is never written, so commitment rule 1 is inert.
  5. The device loop clock already excludes understand. The real wall is the 20 s per-request timeout in the relay and server; changing the server part needs a deploy by you.
  6. The fallback line is English only.
  7. Evidence chips need Records nav args and an id filter.

**STOP: waiting for Udit on Q1–Q4.**

### P17 Phase 0 answers (Udit, 2026-11-27)
- Q1 approved as proposed:
  - Room 4→5 in part B.
  - No migration in part C.
  - Parts G and H take the next versions after P16b part I.
  - The old noon instants are kept, marked `unknown`.
  - Part B also stops recording every entry as `entry_method = keypad`.
- Q2: the forecast chart sketch is approved, built as new `Series` roles and visual spec `v: 2`. The review-row time-line sketch is approved too.
- Q3: commitment templates are `emi_loans`, `rent_housing`, `bills`, `insurance`, `subscriptions` and `mobile_internet`. Subscriptions count as committed despite their default flexibility of 4.
- Q4: the gaps are accepted as limitations:
  - no SMS reader;
  - no zero-spend writer;
  - no restore;
  - no recurring writer;
  - per-request timeouts;
  - English-only fallback;
  - Records needs nav args.

  Whether to add a "nothing spent today" action (new UI) is still to be asked separately before anything is built.

P17 next part: A

### P17 part A (2026-11-27): fixes that don't need the engine (LLD 23 §11.1)

Read LLD 23 v1.1 end to end. Since Phase 0 it gained §5.11 (category kinds, pace by kind, daily allowance) and §6.5 (the month-end answer). Part A builds only the "Fixed" kind. The gradual, lumpy and mixed kinds and the daily allowance come with the engine in parts C–E.

- **Committed spend is paid or due, never over pace (SB6).**
  - New pure package `domain/behaviour`: `BehaviourRules`, `BehaviourRulesSource` and `Commitments.isFixed`. This is where the engine will live.
  - A category is fixed when any of these holds:
    - it has an active `recurring` row (new DAO query `recurringCategoryIds`);
    - its template key is in the commitment list (`emi_loans`, `rent_housing`, `bills`, `insurance`, `subscriptions`, `mobile_internet`);
    - its flexibility is 1;
    - it was already "committed" on the Budget screen.
  - `LimitMath.figures(…, fixed)` gives a fixed row the status `Paid` or `Due`, or `Breached` when it was paid above its limit (over plan). A fixed row never gets a pace verdict.
  - `BoardLimit` and `BudgetedRow` carry `fixed`, and `BoardQueries` decides it.
  - Planning (`PlanReads`) uses the same flag.
- **Config.** New optional top-level `behaviour` section, read by `BehaviourConfig` and bound through `ConfigModule`. Documented in [config.md](formats/config.md#behaviour-p17-lld-23). Its defaults live in code; nothing was published.
- **Budget screen.**
  - Fixed rows show a Paid / Due pill (new strings) and no pace tick.
  - `PaceProgressBar.reserveMarkerSpace` keeps those rows the same height.
  - The screenshots were re-recorded: Rent and Bills now show PAID with no tick. Every other row is unchanged and row heights didn't move.
- **`budget_pace` and `get_budget_status` tool cards.**
  - `budget_pace` now takes `category` and `only` (`all` | `over_pace`). Its rows gain a `fixed` flag, and its status text names Paid / Due.
  - `get_budget_status` now takes `category`.
  - The agent boundary narrows the output with the same helpers the v1 runner uses (`BudgetPaceReport.narrow`, `BudgetStatusReport.forCategory`).
- **v1 → v2 conversion.** `Playbooks.fromV1` renames `compare_months`' `periodA`/`periodB` to `period_a`/`period_b`.
  - `ShippedPlaybooksTest.everyShippedV1AndV2StepValidatesAgainstItsToolCard` checks every shipped step (6 v2 files, 26 v1 files) against the real cards.
- **Slot and snapshot readers.**
  - `over_pace_categories` and the `which_category` ask hint skip fixed categories.
  - The snapshot's "near limit" list no longer counts a paid commitment.
- **`AgentLoop` fallback.**
  - Each section shows the facts of its own successful reads.
  - The bare "I couldn't finish checking this" (and "I can't answer that yet") appears only when no local result, template or successful read exists.
- **Free wall clock (decision 11).** The device deadline already starts when the loop session begins, after understanding and after the playbook's opening reads.
  - `PlaybookRunnerTest.theLoopClockStartsAfterUnderstanding` pins this down.
  - What still limits a slow turn is the per-request 20 s timeout in the relay client (`ServerHttp`) and on the server (`ica_haiku.ts`). Part F's local-first rendering (SB3) answers that. Raising those timeouts would need a server deploy by Udit, and nothing was changed.
- **Tests.**
  - `CommitmentsTest`: EMI paid on day 1 is Paid, unpaid is Due, over plan, part paid, ordinary pace unchanged.
  - `CommittedBoardTest`: on the real Room board, rent is Paid, templates are Due, the config list applies, and a recurring row makes its category fixed.
  - `BehaviourConfigTest`.
  - `PaceNarrowingTest`.
  - `OverPaceResolverTest`: EMI is skipped and Food is picked.
  - `PlaybookRunnerTest`:
    - `budgetTightTellMeMoreRunsTheOverPaceStep`. The replay fixture now rejects unknown arguments the way `AppActionProvider` does.
    - `aTimeoutAfterASuccessfulReadShowsTheRead`.
  - `AgentLoopTest`: `aTimeoutKeepsEachSectionsOwnReadInsteadOfCouldNotFinish`, `aTimeoutWithOnlyATemplateShowsTheTemplateNotTheBareLine`.
- **Checks:** ktlintCheck, detekt, test, verifyRoborazziDebug, assembleDebug/Internal/Release, `tools/check_tokens.sh` and `scripts/check-no-sample-data.sh` all passed. Server code was not touched, so the deno and supabase checks were not run. Two flakes were outside this part's code:
  - `AddViewModelTest.theExpressionGrammarIsLive` failed once on a timing race (it reads the state before the second "+" lands) and passed three reruns.
  - One run of `RecordsViewModelTest` hung in its Robolectric setup; a rerun in every variant passed in 30 s.
  - Both are worth fixing on their own.
- **Not changed:** the "couldn't finish" line is still English only, which is a Phase 0 Q4 limit. Templates in three languages arrive with part C.

P17 next part: B

### P17 part B (2026-11-27): time evidence (LLD 23 §4.1, SB5)

Udit's decisions this session:
- **No-time rows.** `occurred_at` stays NOT NULL, because it is the sort key and the balance position (ADR-01). It holds the start of the day for a past date, and the save time for today so a morning balance anchor still counts the entry. `time_basis` marks it, so the time is never claimed.
- **Time picker.** Tapping the time line opens a shared version of the Settings reminder grid.

Changes:
- **Room v5 (`MIGRATION_4_5`).**
  - New `txn` columns `time_basis` (NOT NULL, default `unknown`, CHECK), `time_window_min`, `daypart` (CHECK), `source_at` and `logging_session_id`.
  - They are appended, so a fresh table and a migrated table have the same column order. Restore still copies with `SELECT *`.
  - Backfill: `logging` where `occurred_at = created_at` on the same day, `unknown` for everything else, the old 12:00 rows included. `occurred_at` is never rewritten.
  - `schemas/5.json` is committed. `Migration4To5Test` covers the backfill and the column order.
  - The earlier migration tests now downgrade `txn` to its v4 shape first (`downgradeTxnToV4`).
  - `SchemaFidelityTest` lists the five as phone-only columns, recorded in [PORT_NOTES.md](migrations/PORT_NOTES.md). The server needs them before any txn sync.
- **Correction to Phase 0.** Drive backup restore does exist (`BackupCoordinator`). It opens the snapshot through the migration chain, so a pre-v5 backup restores with backfilled bases. The golden v1 backup test now checks this. The backup format is unchanged.
- **Domain (`domain/behaviour/TimeEvidence.kt`).**
  - `TimeBasis`, `Daypart`, `StatedTime`, `SmsTiming` (the parser contract; no reader built), `TimeChange` and `StoredTime`.
  - `TimeEvidenceRules.forCapture`, `forSms` and `forEdit` implement every row of the §4.1 table.
  - An SMS keeps the bank's own date (the midnight case).
  - A time the user sets is `user_exact` and authoritative.
  - A moved date keeps the user's or the bank's time and drops a logging time.
- **`TransactionRepository`.**
  - No 12:00 stamping on save, edit or `changeDate`.
  - `metadata.tz` is recorded so a row keeps its own zone (DS-16).
  - `entry_method` comes from the channel: keypad, quick_add, voice, nl_text and so on.
  - Logging sessions: entries saved within 3 minutes share the first row's id.
  - `TxnPrefill.time` feeds the time line.
- **Normaliser.**
  - Dayparts in English, Hinglish and Hindi, including "raat ka khana" / "khaana raat ka" as dinner.
  - Approximate times: "around 1", "lagbhag 1 baje", "1 baje ke aaspaas", "करीब 1 बजे". A bare "around N" is a time only when the message has another amount, so "spent around 10" stays ₹10.
  - "just paid", "abhi", "अभी अभी", but not "abhi tak" or a message about the future.
- **Chat and voice rows.**
  - `Proposal.Log` carries `time` and `daypart` from the row's own words only. The cloud understanding format is unchanged.
  - The fields are stored in the proposal JSON and passed to the draft by `ProposalService`.
- **UI (approved sketch).**
  - The edit screen shows one small line under the date chip ("1:05 pm · from logging time"). A new entry gets no field.
  - A review row shows the line only when its words gave a time.
  - Tapping the line opens `EntryTimeSheet`: the shared `TimeGrid` (now also used by the Reminder sheet, whose screenshots are unchanged), Save, and "Time unknown".
  - New screenshots: `logger-edit-time`, `logger-edit-time-unknown-lilac`, `entry-time-sheet`, `review-row-time`.
- **Tests.**
  - `TimeEvidenceTest`: every §4.1 row and the midnight alert.
  - `TransactionTimeTest`:
    - logging time
    - backdated rows unknown, not noon
    - entry methods
    - sessions
    - user-set and moved times
    - "Same money, three capture paths" (₹215 on the right date, totals unchanged)
    - time-zone change keeps dates and the row's own time
  - `TimeWordsTest`: English, Hinglish and Hindi.
  - `HarnessVoiceIntakeTest.eachRowKeepsItsOwnTimeWords`.
  - Proposal JSON round trip.
  - `AddViewModelTest.anEditShowsTheTimeLineAndSavesAPickedTimeAsTheUsers`.
- **Not built:** an SMS reader (Phase 0 Q4) and logging promptness (engine, part C/D). Records and the engine read the new columns from part C.

P17 next part: C

### P17 part C (2026-11-28): engine core and the simple asks (LLD 23 §4.3, §4.5, §5.1–5.2, §5.11, §8.1, §8.4)

No Room change, as approved in Phase 0 Q1: the profile cache is in memory.

- **Engine (`:core:domain/behaviour`, pure Kotlin, Long money, no floating point).**
  - `LedgerSlice` / `SpendEntry` / `CategoryFacts`: the engine's input. `LedgerSlice.spending` keeps outgoing spending only. Transfers, excluded rows and the EXCLUDED bucket never enter it (DS-10). To-review rows are kept so they can be counted, never summed (DS-09).
  - `Coverage` (§4.5): day statuses entries / zero-confirmed / SMS-healthy / bracketed / unknown, and window coverage with a thin-data rule. Zero-confirmed and SMS-healthy have no writer yet (Phase 0 Q4), so they stay empty.
  - `ProfileBuilder` → `BehaviourProfile` (§4.3, §5.11):
    - category kinds fixed / fixed (tentative) / gradual / lumpy / mixed, with their source;
    - commitments paid / due / not expected, with expected amount and due date from history;
    - steady-weekend ratio;
    - spend nature per entry (committed or ordinary until part D's detectors add routine and occasion).
  - `KindPace` (§5.11):
    - Fixed: paid / due / not expected / over plan, never pace.
    - Gradual and mixed: over pace with a straight-line crossing date. Part E's forecaster refines that date.
    - Lumpy: ahead of pace, with no projection.
    - First-days rule: flagged only once 25% of the limit is used.
    - Daily allowance (weekday/weekend split, unknown days skipped, longest run, top days). `net = over − under = spent − allowance` on observed days.
  - `QuestionFrame` (§8.1), `FrameWindows` and `YearResolver` (DS-18). A date without a year is the nearest past one. The other year is mentioned only when both years have entries and the date is older than 31 days.
  - `Finding` (§5.2) and `PatternDetector` (SB13). Part C has no detectors; the engine runs whatever list it is given.
  - `BehaviourEngine.analyse`. Exclusions apply before ranking and summing (by category, entry or nature). Ties are named. Daily totals are the sum per day. Answer order: verdict, total, rank, when, peak day, biggest entry, then notes (year, To review).
  - `FindingTemplates`: every finding sentence in en, Hinglish and Hindi, with plural-aware counted nouns. Amounts and notes go through `FindingSlots`: refs at the tool boundary, plain text on the phone.
- **Skills (`:core:actions/behaviour`), READ only.**
  - `diagnose_spending` (frame) and `overrun_status` (period, exclusions).
  - `BehaviourLoader` reads the frame's window plus the three budget periods before it from the existing ports: LedgerReader, BudgetBoardReader, PeriodNavigator, CategoryReader and the config rules. No port gained a method.
  - `ProfileCache` is keyed by period, day, executor write revision and rules, so it is stale after any write (DS-19).
  - Wired in `ActionsModule`. The revision comes through a `Provider<ActionExecutor>`, which avoids a cycle.
  - Added to `action-names.txt` and `CatalogueTest`.
- **Tool cards (`BehaviourTools.kt`).**
  - `diagnose_spending` takes asks (total, rank, peak_day, biggest_entry, overrun, when), the same date / weekday arguments as `query_ledger` (shared `dateFilter`), category, words, `exclude_category`, `exclude_fixed`, rank and `rank_by`. Unknown asks are a bad argument.
  - Facts are the findings' own sentences in the user's language, with amounts as refs (`{r1.F1.over}`). Notes are masked like text fields. Entry ids never leave the phone.
  - `Projection` gained `moneyRef`, `quoted`, `language` and `today`. It is internal to the tools package, not a port.
  - `tool-cards.txt` snapshot updated.
- **Config.** `behaviour.coverage` and `behaviour.kinds` are read key by key, with shares held as whole percents. Documented in [config.md](formats/config.md#behaviour-p17-lld-23). Nothing was published.
- **Tests.**
  - `BehaviourEngineTest`:
    - ranking with exclusions: EMI largest but paid; the third highest without EMI; the largest overrun is Food, not EMI;
    - 3 × ₹600 beats ₹1,500, while the biggest entry is the ₹1,500;
    - a single-day total;
    - DS-01..DS-10;
    - weekend and words scope;
    - an entry exclusion lowers the overrun ("without that dinner");
    - closest to limit;
    - the daily allowance with reconciliation;
    - the year note;
    - 1,500 rows under 150 ms.
  - `BehaviourProfileTest`:
    - coverage: unknown, bracketed, thin;
    - every kind rule;
    - due, and not expected after the period ends;
    - pace by kind and the first-days rule;
    - allowance skipping unknown days, and the weekend split;
    - templates present in all three languages with the same placeholders;
    - Hinglish and Hindi rendering;
    - slots;
    - year resolution.
  - `BehaviourReadsTest`: the cache rebuilds after a write and on a new day; an old day outside the slice is read and the other year is said; the slice covers three periods; no limits gives `no_budgets`.
  - `ToolCardsTest`: both cards are complete, canaries never leak, and the facts carry refs.
  - `BehaviourConfigTest`: the new keys, and a bad key keeps only its own default.
- **Decisions taken inside the LLD.** Udit reviewed these on 28 Nov; see "P17 part C follow-up" below.
  - With no history, a template default decides the kind: gradual for food, groceries, transport, fuel and cafe; lumpy for shopping and gifts (the seed has no Clothing or Electronics); mixed for everything else.
  - The §5.11 history rule for fixed (1–2 payments a period within 10%) also covers the RecurringDetector rule of §4.3.
  - DS-18 is a note in the answer, not an ask card yet. The ask chip belongs with part F's follow-ups.
  - The skills are not lock-safe, like every other read. DS-20 (locked diagnosis) is decided in part F.
- **Checks:** ktlintCheck, detekt, test, verifyRoborazziDebug, assembleDebug/Internal/Release, `tools/check_tokens.sh` and `scripts/check-no-sample-data.sh` passed. The one failure was the known `AddViewModelTest.theExpressionGrammarIsLive` timing flake (part A), which passed three reruns. Server code was not touched, so the deno and supabase checks were not run.
- **Not built (later parts):** WHY, PATTERNS, FORECAST, WHAT_IF and CUT asks; the detectors and the claim guard (D); the forecaster and chart (E); the playbook, the frame in session state, evidence chips and snapshot fields (F).

### P17 part C follow-up (2026-11-28): kinds and repeating bills (Udit's review)

Udit approved these changes. **Vault edits to LLD 23, for Udit to copy across (the vault is read only here):**

1. **§5.11 rule 6, defaults with no history:**
   - everyday: food, groceries, transport, fuel, cafe;
   - occasional: shopping, gifts, festivals, trips, repairs, health, education, personal care;
   - in between: entertainment, fitness, pets, family support, other;
   - fixed stays: EMI, rent, bills, insurance, subscriptions, mobile and internet.
   - A category in none of these (one the user made) **projects nothing**: it is paced like an occasional one until its own data decides. Code still decides; no LLM.
2. **§5.11 rule 2a (the 70% single-payment rule) is removed.** A single purchase cannot show that something repeats. The `tentativeFixedShare` config key and the `fixed_tentative` kind are gone.
3. **§4.3 rule 3 is now per entry** (`RecurringBills`, reusing `RecurringDetector`). A bill is:
   - the same category and note wording;
   - amounts within 10%;
   - in at least 2 periods, posted once or twice a period;
   - with a note.

   Those entries are committed even inside a category that isn't fixed (Netflix under Entertainment). A first-time charge waits for its second period, or the user's confirmation (part G). The earlier part C note that the history rule covered this was wrong.
- **Also decided:** the user's "treat this as occasional / this is fixed" correction (§5.11 rule 1) is built in part G, with the confirm-a-bill question. The year note stays a line. Lock-safe behaviour (DS-20) is decided in part F. A name list (Netflix, Prime) is not used.

### P17 part D (2026-11-28): detectors, change decomposer and claim guard (LLD 23 §5.3–5.10)

No Room change. No port gained a method: `LedgerEntry` gained a `time` field, and `LedgerRepository` fills it from each row's own zone (DS-16).

- **Time evidence in the engine.** `SpendEntry` carries basis, clock, daypart, logging session and save time. `TimeUse` applies §4.1: bank, user and alert times count; a save time counts only outside a batch session. `LedgerSlice.incoming` holds income for repayment candidates and the payday pattern only; it is never part of a total.
- **Occasions (§5.6).**
  - A spike is a day compared with the category's *other* days (above 3× the median day and above their 90th percentile), or an entry above 3× the median entry.
  - Cross-category clusters, and similar earlier occasions (the same words or the same part of the day, at least two).
  - Only **one** same-day link per occasion, best evidence first: the user's own words linking the two (user-confirmed), then usable times in order ("after"), else "the same day". The LLD doesn't cap links; linking every small payment that day padded answers.
- **Routines (§5.3).**
  - Grouped by words, else part of day, else amount bands.
  - A learned ±45-minute window (circular, re-centred twice, no chaining), so two windows at one place are two routines.
  - The amount split (medians 2× apart, 4 days each), weekday versus any day, frequency over observed days (bracketed days count half), dormancy, and bursts.
  - No routines when the 28-day window is thin.
- **Add-ons, small leaks, drift, data quality, repayment candidates** (§5.4, 5.5, 5.8, 5.9), each a `PatternDetector` in `detectors/`, registered in `Detectors.ALL`.
  - Repayments are read-only candidates and change no number.
  - A suspected duplicate is only suggested: both entries stay in totals (DS-14).
- **Change decomposer (§5.7).** The order is bills, occasions, routines, new routines, then the rest. The residual is defined as what's left, so Σ parts = Δ exactly. In whole paise, frequency is computed and price is the remainder. How often versus how much is split only when both sides are at least 50% observed. The baseline is last period's same days, or the average of three periods ("usual").
- **Claim guard (§5.10).**
  - `ClaimGuard` (next to `NumberGuard`) checks place, purpose, item, order, time of day, "always", cause and judgment words, in the question's language and English.
  - A word passes only if a **cited** finding (by its money ref, `{r1.F3.x}`) allows it, or it is the user's own word (a quoted note or a category name). Cause and judgment words pass only as the user's own.
  - It is active only once behaviour findings reach the model, and its state survives an ask-and-resume.
  - A violation gets one rewrite with the words named, then the engine's own sentences.
  - Config can only add words.
- **Engine and skill.** `diagnose_spending` now answers `why`, `patterns` and `occasion_cost`, with `compare` set to `last_period` or `usual`. Findings have templates in en, Hinglish and Hindi. Data-quality notes are never crowded out of the six facts.
- **Config.** `behaviour.routine`, `addOn`, `smallLeak`, `occasion`, `repayment`, `drift` and `claimGuard` are documented in [config.md](formats/config.md#behaviour-p17-lld-23). Nothing was published.
- **Fixed from the part C follow-up:** the repeating-bill rule also needs the payments to be at least 10 days apart. Without that, a new habit starting at the end of a period (two juices two days apart) became a "bill".
- **Tests.**
  - `BehaviourPatternsTest`:
    - lunch: ₹1,440 → ₹1,650, +₹210, 14 payments over 8 days, no "office" or item;
    - Church Street: ₹600 over, ₹5,600 without the dinner, "same day" when date-only, "after" only with times, and a user's own note links them;
    - the Hyderabad ticket gets no attribution;
    - routine boundaries: 2 days, a burst, 4 payments on one day, 5 of 10, dormant, learned windows, midnight, two windows, batch logging with no time claim, weak single logging times, thin data;
    - small leaks ₹675;
    - ₹800 frequency + ₹420 price;
    - the property over 60 random ledgers: parts add up to the change and no entry is counted twice;
    - price and category drift, duplicates, payday;
    - repayment candidates;
    - all asks on 1,500 rows under 150 ms.
  - `ClaimGuardTest`: every kind in three languages, grants, user words, config additions, resume, and the property that **no finding's own sentence claims more than it allows**, in all three languages.
  - `AgentLoopTest`: one rewrite, then the engine's facts; other playbooks aren't guarded.
  - `BehaviourConfigTest`.
- **LLD points for Udit** (vault is read only here):
  1. §5.9's price example (₹160 → ₹180, "now ₹180") is 12.5%, below its own 15% threshold. The code uses 15%.
  2. The values used where the LLD gives no number: period-start "concentrated" means 40% or more in the first 7 days in 2 periods; a cluster day is above 2× its category's median day; a price drift needs 3 entries in each period; a burst needs 4 entries within 4 days.
  3. Journey dates written in a note aren't parsed yet, so a spike is only linked to a trip once labels exist (part G). A ticket alone is never linked.
- **Not built (later parts):** the small-leak remaining and month-end figures and the repeat-occasion forecast (E); `spend_patterns` and `occasion_detail` as separate skills, and the confirm chip for repayments (F/H); `confirm_label` "office lunch?" (G).

P17 next part: E

### P17 part E (2026-11-28): forecast, month-end answer and forecast chart (LLD 23 §6, §6.5, SB9)

No Room change. No port gained a method. No new dependency. Nothing was deployed or published.

- **Forecaster (`domain/behaviour/Forecaster.kt`, pure, `Long`).** Period end = actual + unpaid commitments on their due dates + habits' remaining days + the ordinary rate + returning one-offs.
  - Each entry has one nature (committed, occasion, routine, ordinary), and a routine entry belongs to one habit only. Category totals add up to the overall total.
  - **Dues:** unpaid fixed categories, a second instalment when the category is usually paid more often, and repeating bills inside other categories (`RecurringBills.upcoming`: paid in the latest finished period and not seen yet). A bill past its usual day is "not seen yet" and counted once. A bill with no history uses its limit.
  - **Habits:** frequency = matched ÷ observed comparable days, bracketed days counting half, applied to the days after today.
  - **Ordinary rate:** per category and day type, from the last three periods; else this period with ≥ 10 observed days, leaving lumpy categories out.
  - **Returning one-offs:** the same category and words (else part of day) in ≥ 2 periods.
  - **Thin data** (the 28-day window or the rate basis): no projection. Only actuals and dues.
  - **Range:** the lowest to the highest weekly rate of the last three weeks.
  - **What-ifs:** skip a habit k times, one more one-off, without a day's one-off. They never change data.
- **Month-end answer (§6.5).**
  - Headline, over-budget categories, habits, excess breakdown (adds up exactly) and scenarios: halve or stop a habit, an over category at its daily allowance, and all together (no rupee saved twice).
  - Fixed spending, flexibility 1, `family_support` and `health` are never a scenario.
  - An overspending answer that is heading over keeps the headline, the main habit and one scenario among its six sentences.
  - Templates in en, Hinglish and Hindi. All of them pass the claim-guard property.
  - Part D's small-leak findings now give the remaining and month-end figures, with the share of a named budget.
- **Behaviour change to part C (§5.11).** A gradual or mixed category is over pace only when the forecast also crosses its limit, and the crossing date now comes from the forecast. With nothing to project, part C's straight line stands. One part C fixture moved from ₹500 to ₹600 days so that it still crosses.
- **Chart.**
  - Visual spec v2: `LINE` variant `forecast` ([visual-forecast.md](formats/visual-forecast.md); sample `visuals/line_forecast.json`).
  - `ForecastVisual` (`core/ai`) builds it from the same `ForecastResult` as the sentences, with a text summary for screen readers.
  - `ForecastChart` (`core/ui`) follows the sketch approved in Phase 0 Q2: end labels beside the lines that never overlap, today marked, dues dotted and captioned. Screenshots `forecast-<theme>.png` in all five themes.
- **Skills.** New READ `spend_forecast` (frozen action name). `diagnose_spending` answers `forecast` and `what_if`. An extra what-if amount is only a candidate or a ref (HL5). `tool-cards.txt` updated.
- **Config.** `behaviour.forecast` ([config.md](formats/config.md#behaviour-p17-lld-23)).
- **Tests.**
  - `ForecastTest`:
    - ₹29,500 with ₹500 left, and the ₹32,500 what-if;
    - Food ₹9,280 / ₹8,980 / ₹8,680 with the ₹680 gap;
    - small leaks ₹675 → ₹1,215 (15% of budget);
    - half-rate habit; thin data; past period; dues; returning one-offs; category against overall;
    - breakdown and protected spending; the over-pace change; whole-rupee estimates;
    - one bucket per entry over 40 random ledgers; chart end = text end; 1,500 rows under 150 ms.
  - Also `ForecastVisualTest`, `VisualFormatTest`, `ForecastChartScreenshotTest`, `ToolCardsTest`, `BehaviourConfigTest` and `ClaimGuardTest` (forecast sentences).
- **Checks:** ktlintCheck, detekt, test, verifyRoborazziDebug, assembleDebug/Internal/Release, `tools/check_tokens.sh` and `scripts/check-no-sample-data.sh` passed. Server code was not touched, so the deno and supabase checks were not run. Nothing was run on a phone.
- **Decisions taken inside the LLD, for Udit to check.**
  - The days still to forecast start tomorrow, even if nothing is logged today yet.
  - Projected amounts are whole rupees. Actuals and allowance rates keep paise.
  - A returning one-off is counted as often as it came after this point of the earlier periods, at its median amount.
- **Not built.**
  - **§6.5 layout:** the excess split bar, the per-category cards with mini charts, and the habit cards with a dot calendar. They are new UI with no approved comp (S11-C15). Only the §6.4 forecast chart is drawn, and the rest is said in sentences.
  - **Tap on a due step:** the due is a dot with a caption instead.
  - **Reserve line:** the data has no explicit reserve. The format allows a second limit line.
  - **In chat (part F):** the playbook is what puts the chart into an answer (`answer.visual` from `r1.forecast`).
- **Noticed, not changed:** part C's daily-allowance sentence can read "the other 0 days were ₹0 under" when every observed day was over.

P17 next part: F

### P17 part E2 (2026-11-28): the month-end cards (LLD 23 §6.5)

Part E left the §6.5 layout unbuilt because it had no comp. Udit asked for it and approved
[`design/forecast-cards/`](../design/forecast-cards/README.md) with these limits: at most two category cards and one habit card,
cards only when something is heading over, display only. Checked first: a chat message already saves a list of visuals and the
thread draws them all, so there is **no Room change and no port change**.

- **Format.** Visual spec v2 variants on existing kinds: `split` (HBAR), `habit` (CALENDAR), `changes` (TABLE), and the forecast
  LINE with no `todayLabel` as a category card. New optional keys: `subtitle`, `badge`, `lines`, `stats`, `columns`,
  `leadingBlanks`, `greyIndex`. See [visual-forecast.md](formats/visual-forecast.md).
- **Builder.** `ForecastCards` (`core/ai`) returns the chart and then the cards from the same `ForecastResult`.
  - Split bar: over categories (at most five, the rest folded), habits elsewhere and everything else. What other limits take
    back is said in a line, never drawn as a negative part.
  - Category card: status, spent and over, a small chart against the limit, the highest days (or the purchases when there are
    three or fewer), and the days above the daily allowance.
  - Habit card: so far, still expected and month-end, with a Monday-first calendar. It says when under 80% of payments have a
    usable time.
  - Changes: each habit halved and each over category at its daily rate, largest saving first (at most five), then all
    together. It says when a habit is already inside a category's saving.
  - A question about one category gets no category card or split bar.
  - `CardTemplates` holds the words in en, Hinglish and Hindi. `HabitForecast` gained `paidByDay`.
- **Renderers.** `MonthEndCards.kt` and the shared `VisualCard` heading. Screenshots `month-end-<theme>.png` in all five themes,
  with the comp's figures.
- **Tests.** `ForecastCardsTest` (order and limits, split adds up, category cards end at their forecast, habit calendar, changes,
  within budget, one category, three languages), `VisualFormatTest`, `MonthEndCardsScreenshotTest`.
- **Checks:** ktlintCheck, detekt, test, verifyRoborazziDebug, assembleDebug/Internal/Release, `tools/check_tokens.sh` and
  `scripts/check-no-sample-data.sh` passed. Server code was not touched. Nothing was run on a phone.
- **For part F.**
  - Nothing puts these cards into a chat answer yet: the playbook must call `ForecastCards.all`.
  - A message holds a list of visuals, but each section of a multi-question answer holds only one. Part F must decide what a
    section shows; changing that is a saved-chat change to check first.
  - Hindi weekday headings and the Hinglish and Hindi card words have not been proofread by Udit.

P17 next part: F

### P17 part F (2026-11-28): the `diagnose_spending` playbook in chat (LLD 23 §8, §11.4)

No Room change. No port gained a method. No new dependency. Nothing was deployed or published.

- **Frame (`FrameParser`, on the phone).** English, Hinglish and Hindi give the asks, categories, exclusions ("apart from",
  "chhod ke", "के अलावा"), dates, budget periods, "first N days", weekends, rank, comparison and "one bad week". Hindi month
  names were added to the date reader. "What can I do?" answers with the forecast and its what-ifs; suggestions by flexibility
  are part G.
- **Routing (`SpendRoute`).** `overspend_why` and `budget_tight` picks go to the new playbook when it can run (SB14). A simpler
  workflow keeps its question unless the words need the engine. Lookups use no model; why, habits and forecast get one turn.
- **Local first (SB3).** The engine's sentences and cards are on screen while the model works ("Penny is polishing this…" for
  1 s). The draft lives only on screen. A failed, late or guard-breaking model reply leaves the phone's answer, never "couldn't
  finish". `ForecastCards` is now attached to answers that say where the period is heading.
- **Offline and out of uses (DS-21).** If understanding can't be reached, a question the phone reads with confidence is still
  answered. Sign-in, the cloud notice, the privacy block and the app lock are not worked around.
- **Follow-ups (§8.6).** The frame is kept for 5 messages and ends when the subject changes. "Tell me more" (occasion and pattern
  details first), weekends or weekdays (with a per-day figure), "without that dinner", "the third highest?", "pattern or one bad
  week?" (new weekly finding over 6 weeks), "what can I do?", and a new period, date or category. They are read on the phone,
  with no understanding call.
- **Several questions.** Each spending part gets its own section, answered on the phone first, so another part's failure can't
  take it. A section shows one visual, the chart. No saved-chat change.
- **Evidence chips.** Up to 3 one-day findings ("21 Nov · ₹3,250") open Records on just those entries, shown as a
  "From Penny: N ✕" chip in the existing filter row. Entry ids stay on the phone.
- **Money snapshot (§11.4).** Top habit, fixed payments paid or due, and observed days. They sit with the snapshot's details, so
  trimming drops them first.
- **Config (source files only).** The playbook is in `config/source/test.json`; its template line is in test, prod and the bundled
  content. `base.ts` was regenerated.
- **Where this differs from the LLD §8.3 file.**
  - `minAppVersion` is `0.3.0`: the app is 0.3.0, and a phone without the skill already skips the file.
  - `extraTools` is empty. **With the LLD's tools the turn never fits:** their cards are about 2,560 tokens against a 1,800
    layer, so no model turn would be sent on any plan. `DiagnoseContextBudgetTest` now checks the shipped budgets.
  - `mayAsk` is false and `mayPropose` is empty. The three new proposals are parts G and H, and `explain` mode can't propose.
  - The open step has no `frame` argument (see [playbook-v2.md](formats/playbook-v2.md)).
- **Tests.**
  - `DiagnoseSpendingFlowTest`, through the real `Harness` with the shipped file and Free budgets: the §14 follow-up chain, the
    cloud failing after local reads, claim-guard fallback, forecast cards, offline, evidence chip, three questions with
    affordability and budget goals, frame expiry.
  - `DiagnoseGoldenTest`: 52 English, 47 Hinglish and 47 Hindi single questions (including ones it must not claim), 31 follow-up
    chains, 31 multi-question messages and every follow-up chip. All pass. **First run, before any fix: 86.5% / 87% / 85%.**
    The parser was then tuned on these same cases, so this is not a held-out score, and the multi-question parts are split by
    hand (in the app the understanding model splits them).
  - `DiagnoseContextBudgetTest`, `ShippedPlaybooksTest`, `PlaybookFormatTest`, `RecordsViewModelTest`.
- **Checks.** ktlintCheck, detekt, test, verifyRoborazziDebug, assembleDebug/Internal/Release, `tools/check_tokens.sh`,
  `scripts/check-no-sample-data.sh`, `deno task check` and `deno task test` passed. `supabase test db` was not run (no database
  change). Nothing was run on a phone. No new screenshot for the draft answer or the Records chip.
  - **The single combined Gradle command did not finish: it hung twice** (about 10 and 19 minutes) in the `@Before` of
    `RecordsViewModelTest`, the place part A saw hang once. The same command without the Records tests passed. The Records tests
    passed 5 of 5 alone, and all unit tests forced to rerun together passed in 60 s. It was not run on the pre-F commit, so
    whether part F makes the hang more frequent is not known.
- **Found, not changed (from P16a).** By card size, `plan_budget` (about 3,100 tokens) and `overspend_why` (about 2,100) also
  exceed the 1,800-token tool-card layer, so their model turns are probably never sent. This is an estimate, not a test.
- **For Udit to decide.**
  - DS-20 (diagnosis while locked) is not built: chat still needs unlock (R15). Changing it would show money on a locked phone.
  - When the cloud picks `diagnose_spending` for a plain lookup, the relay counts a use unless the model also marks it
    `simple_read` (`relay.ts` `isFree`; it only knows v1 template workflows). The phone then answers with no further call.
- **Not built.** The DS-18 "other year" chip (typing the date with its year works as a follow-up). Metrics are part I.

**Commands for Udit (nothing was run).** From the repo root, after reviewing:

```
cd server
supabase functions deploy ai-converse --yes --project-ref snrkfyncxakbkgjfbxxy
supabase functions deploy config-publish --yes --project-ref snrkfyncxakbkgjfbxxy
cd ..
node server/scripts/admin-publish.mjs publish test --dry-run
node server/scripts/admin-publish.mjs publish test
```

Both functions bundle `config-publish/base.ts`. Publish the test channel only; the playbook is not in the prod source.

### P17 part F follow-up (2026-11-28): free spending lookups (Udit: "fix it")

- **Server (`relay.ts`).** Picking `diagnose_spending` or `overspend_why` is now free at routing. A lookup makes no further
  call, so it costs nothing. A "why" or forecast question is counted once, by its model turn under the same request ID. An
  older phone's `overspend_why` explanation is that later call, so it still counts once. A message with another counted
  question still counts. Tests are in `relay_test.ts`. `deno task check` and `deno task test` passed (107 tests).
  - This also means an `overspend_why` whose explanation fails is not counted. Routing stays limited by the rate limit and
    the daily token cap.
  - **Not deployed.** It takes effect with the `ai-converse` deploy in the commands above.
- **DS-20 (diagnosis while locked): not built, waiting for Udit.** Udit asked to unlock it. Two facts weren't in the earlier
  question: the lock screen replaces the whole app, so there is nowhere to ask from while locked; and `PP-D21` (vault
  Decision Log) with LLD 21 R15 ("Fixed") says anything showing budgets or records needs unlock. Building it needs a new
  locked screen (a comp) and a change to `PP-D21`.

P17 next part: G (after P16b part I)

## P16b Phase 0 (2026-11-28) — research for step 10b, branch `Penny-Pulse-Phase-2-Step-11`

Gate: "P16a done" is recorded and no "P16b next part" exists, so this was Phase 0. Design source: vault `LLD 22.md` v2.1. LLD 22 §24 #1–#9 and #12 were approved in the P16a Phase 0 answers (PP-D107 is still not in the vault's Decision Log). §24 #10 covered only the ask card; the history screen layout is still open. No app or server code changed. No tests were run. Vault read only (`Secrets.md` not opened). Paths are under `android/` unless noted.

### a. Chat storage, state, loading, retention
- `ChatDatabase` v1 (`chat.db`): `chat_conversation(id, started_at, last_message_at)` and `chat_message(id, conversation_id, role, text, text_masked, trace_json, visuals_json, proposal_batch_id, created_at)`.
- **`text_masked` is never written** (`RoomChatStore.append` stores null).
- `ChatStore` has `observeCurrent`, `append`, `startNew`, `deleteBefore`, `deleteAll`. "Current" means the newest `last_message_at`; nothing can open an older chat.
- **The 6-hour rule is in two places:** `ConversationState.IDLE`, and `ChatRules.NEW_CONVERSATION_AFTER` inside `append`.
- `startNew()` inserts an empty row at once; §10.1 says an empty session is not saved.
- `ChatViewModel` is activity-scoped. It reads `observeCurrent()`; chips, feedback, "by voice" marks and the open ask are memory only.
- Header today: back, "Ask Penny", route chip, **+ (already New chat)**. Only the history entry is new.
- `ConversationState` (memory only): last 3 masked **user** turns (understanding calls only), asks, open batch, last save, workflow, spend frame, waiting question. Resume loses all of it.
- **C6** (`ContextBuilder`) keeps only messages from **today**, re-masks `text` (`maskAnswer` for answers) and drops the oldest turns to fit. A chat resumed the next day would send no history.
- `harness.recovery()` (P16a, AL-17) resumes an interrupted request from the current chat's last message.
- Retention (`ChatCleanupWorker`, daily and at start) deletes **each message** 60 days after it was written, then empty chats except the newest.

### b. Lifecycle and the Speak handoff
- `ProcessLifecycleOwner` is in use. `SessionTracker` (`core/rules`, via `SessionLifecycle`) already starts a new post-log session on the first foreground or after ≥ 30 min in the background. Part G can feed a chat `SessionManager` from the same events.
- A new process has no current chat in memory, which covers "cold start". A swipe from recents doesn't always kill the process, and Android gives no reliable callback for "killed". `ended_at` has to be filled in later, at the next start.
- WorkManager, the reminder receiver and `QuickAddActivity` can start the process without the user opening chat. This is harmless because nothing is saved before a message.
- **Speak today:** a second `@VoiceHarness` with **no `GroupedQuestions`** (v1 runner only, no playbooks v2 or loop), its own conversation, and nothing appended to chat. A spoken question is answered inside the overlay.
- `HarnessVoiceIntake` blocks everything while locked, local logs included; §13 wants locked voice logs to work.
- `QuickAddActivity` can't show chat, so part J must open `MainActivity`. Part J must also hand over without a second understanding call.

### c. Learned words and Settings
- `learned_preference(id, kind, key_normalized, value_id, confirmations, updated_at)` maps a word to a category or account id. It has no free text, source or masking, so **the table can't hold memory**.
- Reusable: the port/repository pattern, the row layout of `LearnedDialog`, `PennyConfirmDialog`, and the existing "forget" path by chat (`LEARNED` intent).
- Settings → Penny AI already has "Question log", "Things Penny has learned" and "Delete all chats now".
- "Delete all my data" clears the review tables by name in `Daos.kt`; the new tables must be added there.
- **People:** only agent turns mask them (from cues in the current message). The understanding call (`RouteRequest.build`) masks no people. Remembered names must be masked there too (P10), and the route prompt must accept `{Pn}`.

### d. Backup
- Format `PPB1`: an encrypted ZIP of the **whole main database file** plus a manifest (`schema_version`, `row_counts`). `chat.db` is never included.
- Restore migrates a staged copy, then replaces only `PortedSchema` tables and empties the rule and review tables. So learned words are in the file but are **not restored**.
- Restore requires `row_counts.keys == PortedSchema.tableNames`.
- **Adding the two tables:** keep the `PPB1` container and magic; add both to the manifest counts, the restore copy and delete-all; expect their count keys only when `schema_version >= 6`. In an older backup the migration creates them empty, so it still restores and memory ends up empty. Older apps already refuse a newer schema. Needed: an update to `docs/formats/backup.md`, a v5 fixture next to the v1 golden one, and a round trip with memory.
- **Correction:** P17 Phase 0 said no restore exists. It does: `BackupCoordinator.restore`, the `BackupPanel` screen, and the `goldenV1Backup_alwaysRestores` test.
- P15 (sign-in, backup, restore fixes) is still open and not on this branch. A later merge could conflict in `core/backup`.

### e. Relay: `summarise` and `reflect`
- Purposes today: `log`, `route`, `workflow_explain`, `open_loop`, `agent_turn`. Neither new one exists.
- **No per-user daily cap exists.** `ai_daily_cap` and `ai_daily_token_cap` cover all users together; the per-user limit is 10 a minute.
- **Server:** two purposes, `summarise.v1` and `reflect.v1` prompts, relay cases, and a migration (per-user, per-day counter, atomic reserve function, `server_setting.ai_background_daily_cap`, purge job).
- **Handler, for these two purposes:** skip the monthly-allowance check, `countUse` and the 10-a-minute bucket. Keep sign-in, integrity, circuit breaker and token cap. Keep them out of `LOGGED`, so no summary can reach the question log.
- Bodies are limited to 64 KB. 6k tokens of Devanagari can exceed that, so the phone must trim by bytes.
- **Phone:** `AiConverse.unavailable` would stop these calls when uses run out, so they need their own task type, plus a small port in `:core:ai` like `AgentModel`. Run only when signed in, cloud notice seen, unlocked and online.
- Udit deploys the migration and function. Nothing was deployed.

### Other findings
1. `docs/architecture.md` has **no P16a hybrid-loop ADR**, though the prompt lists it as reading. I used the P16a notes here and LLD 22.
2. **The question log is already live in code, and the docs say it isn't.** The phone sends `qlog` from the consent setting (default on, with a switch on the first-cloud notice and in Settings), and the relay writes rows. `docs/data-safety.md` and `docs/privacy-policy.md` still say it is off or a placeholder. Hosted rows were not checked. For agent turns, `actions` and `workflowId` arrive empty and notes aren't logged (PP-D91 and S10b-C9 want actions and notes). Fix in part K, or earlier if anyone outside the team has the build.
3. Reflection sends a chat transcript to the test gateway. PP-Q49 still limits that model to the team.

### Layout proposal (Q2)
Source: [`design/p16b/`](../design/p16b/) (`python3 design/p16b/build.py && node design/p16b/render.mjs`). Lilac only, hand-drawn HTML with made-up data, not app renders. The composer's suggestion chips and CFO figure are left out and stay unchanged. The empty-chat text is a stand-in; today's empty state stays.

![Header, new chat, history](../design/p16b/sessions-lilac.png)
![Long-press, rename, resumed chat](../design/p16b/rename-resume-lilac.png)
![Memory screen, remembered line, goal card](../design/p16b/memory-lilac.png)

- With the history icon, the header title fits about 12 characters before it is cut off (A).
- G is a full screen because 40 lines plus learned words don't fit a dialog. It replaces the "Things Penny has learned" row and dialog, so Settings gains no row.
- New text to approve: "Chat history", "Rename chat", "Expired. Ask again if you still need it.", "Numbers updated to today", "Penny remembered N things · See", "Keep this goal? …" with No and Keep, the section names, and "You said this · date".

### Questions for Udit

**Q1. Approve the schema change?** Part G would ship both migrations, each with a migration test and committed schema JSON.

`ChatDatabase` 1→2, `chat_conversation` gains:

| Column | Type |
|---|---|
| `title` | TEXT null |
| `title_source` | TEXT not null, default `'auto'` (`auto`, `user`) |
| `summary_masked` | TEXT null |
| `summary_upto_message_id` | TEXT null |
| `ended_at` | TEXT null |
| `reflected_at` | TEXT null |
| `message_count` | INTEGER not null, default 0 |
| `summary_values` | TEXT null. **Not in S10b-C1** (see Q5-f) |

Backfill: count the messages; set `ended_at` and `reflected_at` to `last_message_at`, so old chats are **never sent for reflection**; leave `title` null (shown as "Chat · 24 Nov"). `pinned` is not added.

`PennyDatabase` 5→6 (P17 G and H then take 6→7 and 7→8):

| `penny_memory` | Type |
|---|---|
| `id` | TEXT PK |
| `kind` | TEXT not null: `person`, `category_meaning`, `preference`, `routine`, `goal` |
| `key_normalized` | TEXT not null; unique with `kind` (for a person it includes the relation, AL-66) |
| `text_masked` | TEXT not null |
| `values_json` | TEXT not null (placeholder → name, or amount in Long minor units) |
| `status` | TEXT not null: `proposed` (goal awaiting Keep), `active` |
| `source_message_id` | TEXT not null (no foreign key: it points into `chat.db`) |
| `source_start`, `source_end` | INTEGER not null (the evidence span) |
| `created_at` | TEXT not null |
| `last_used_at`, `announced_at` | TEXT null |

| `penny_advice` | Type |
|---|---|
| `id` | TEXT PK |
| `advice_masked`, `values_json` | TEXT not null |
| `playbook_id` | TEXT null (open loop) |
| `source` | TEXT not null: `proposal`, `chip` |
| `advised_on` | TEXT not null (local date) |
| `period_id`, `category_id` | TEXT null (what code judges the outcome on) |
| `outcome_masked`, `outcome_at` | TEXT null |
| `created_at` | TEXT not null |

Neither table has `deleted_at`. "Forget", "Forget all", replaced contradictions and dropped lines over 40 would be **hard deletes**. That departs from rule 9 (soft delete), so it needs your yes. It follows the learned-words rule that "forget" deletes at once.

**Q2. Layouts.** Approve A–I above, or send changes or a comp. Expired ask-cards show as in F. For the narrow title in A, I recommend keeping the one-line cut-off; the alternative is dropping the "On this phone" chip once a chat has a title.

**Q3. Daily cap.** Recommend 20 per user per India day, shared by `summarise` and `reflect`, counting every accepted attempt, in `server_setting` so you can edit it. These calls cost no uses and still run for a Free user with none left. At the cap, a summary falls back to code, and reflection retries at a later app start, giving up after 7 days. OK?

**Q4. What Penny saves.**
- **Auto-save:** people (name and relation, plus a harmless habit such as "splits dinners"), category meanings, preferences, routines. A goal asks once.
- **Only from the user's typed or spoken words.** §11.1 also names "repeated edits" and "recurring" as sources, but those have no message span, so S10b-C6 rules them out.
- **Never save, about the user or anyone else:** physical or mental health, pregnancy, disability, medicines; family hardship (death, illness, divorce, abuse, job loss); debts and money trouble (loans, who owes whom, defaults, struggling with an EMI; plain "rent is paid on the 1st" is fine); religion or caste; political views; sexual orientation or sex life; legal or criminal matters; ID, card or account numbers, passwords and PINs; details about children.
- **Enforcement:** the prompt, the kind allow-list, and a phone-side word list in en, Hinglish and Hindi that rejects a candidate. A word list can't catch everything, so every line stays visible and deletable.
- OK, or change?

**Q5. Ambiguities.** Each has my recommendation.
- **a. Cold start.** A new process means a new chat. A swipe that leaves the process alive follows the 30-minute rule. Use "30 minutes or more", as `SessionTracker` does.
- **b. Process killed mid-question.** A new chat on cold start would break P16a recovery. Recommend: if a request was still running and its time budget hasn't passed, reopen that chat and finish it. Open asks expire.
- **c. Unsaved review forms.** §10.5 closes old forms as "expired" on resume, which discards entries not yet saved. Recommend following §10.5 and showing "Not saved · expired". The alternative keeps the form saveable (no data loss, but it differs from the LLD).
- **d. Retention.** §10.2 counts 60 days from a chat's last message, but today each message expires on its own. Recommend deleting whole chats 60 days after the last message, and changing the privacy text to match. Under this, old text in a chat you keep resuming lasts longer than 2 months (PP-D69).
- **e. Masked history.** Part H and LLD 09 want C6 from stored `text_masked`, but it is never written, and placeholder numbers restart with every question. Recommend: part G masks at build time with one table per chat and drops the today-only filter; part H decides whether to store `text_masked`, which changes `ChatStore.append`.
- **f. Rebuilding placeholders.** `{P1}` and `{M.*}` in a summary can't be rebuilt from the masked summary alone. Recommend the extra `summary_values` column (in `chat.db` only; never sent or backed up).
- **g. Shared port (S10b-C11).** History needs list, open, current id, rename, delete, mark ended and save title or summary. Recommend a **new `ChatSessions` port** implemented by `RoomChatStore`, so `ChatStore` keeps its signatures. `startNew()` would stop inserting a row, and `append` would lose the 6-hour rule. OK?
- **h. New chat intents.** Recommend matching "rename this chat to …", "forget X" and "what do you know about me" in code on the phone (en, Hinglish, Hindi). This is L1 with no server change.
- **i. Learned words.** §11.1 says memory is backed up and lists learned words, which are excluded today (ADR-16). Recommend leaving them excluded; S10b-C6 names only the two new tables.
- **j. Export.** Should JSON export include memory and the advice log? The LLD is silent. Recommend yes, since it is the user's own data.
- **k. Restoring an older backup** replaces current memory with nothing, like other restored data. OK?

**Q6. Which database?** Recommend the **main database** for `penny_memory` and `penny_advice`: memory must be in Drive backup, and `chat.db` is left out by design (PP-D69). That makes **two migrations** where S10b-C1 says one (`chat.db` 1→2 and main 5→6). Approve both?

**Q7. Can part H wait?** **Yes, until after P17 G–I.** P17 G needs only part I; its prompt names no summaries.
- **Part G must still:** replace the today-only C6 filter with "this chat's messages, oldest dropped to fit"; on resume, send the last 10 and rebuild the 3 understanding turns.
- **Part I then:** sends reflection the newest messages that fit in about 6k tokens and 64 KB. Reflection still writes the title and final summary. The shared background-call server work and daily cap move into part I.
- **What is lost until H:**
  - In a very long chat, reflection can miss facts from the oldest messages.
  - Penny forgets those messages mid-chat, as it does today.
  - A resumed chat that never got a final summary has only its last 10 messages. One that did can send that summary too.
  - The 30-message / 6k fold, `summary_upto_message_id` and AL-63 stay unbuilt.

**STOP: waiting for Udit on Q1–Q7.**

### P16b Phase 0 answers, round 1 (Udit, 2026-11-28)
- **Q1 agreed:** both schema tables as listed, including `summary_values` (settles Q5-f) and hard delete for forgotten, replaced and dropped memory lines.
- **Q2:** chat titles, automatic or user-set, are limited to about **45 characters** and truncated. A screen with less room cuts with "…" (the header shows about 12 characters beside the chip and two icons). Udit asked for no other layout change; confirmation of A–I and the new text is still to be recorded.
- **Q3, overrides S10b-C5's daily cap:** background calls (`summarise`, `reflect`) have **no per-user daily cap**. They still cost no uses. Free users get **20 user questions**, and an admin must be able to raise that without an app update.
- **Q4 lists accepted.** Udit asked for usage examples and a plan (below).
- **Q7 agreed:** part H waits until after P17 G–I, on the Q7 conditions.
- **Open:** Q5 a–e and g–k (Udit asked to see them again); Q6 (the "deleted after 60 days" answer, see below).

**Q3 facts (read from the repo; the hosted database was not checked).**
- Matrix v1 gives Free 10 cloud uses a calendar month (India time). **Matrix v2, from 1 Dec 2026, makes every plan unlimited**, so Free = 20 needs a matrix version 3 that takes effect no earlier than v2 (otherwise v2 replaces it on 1 Dec). v3 = v2 with Free `cloud_allowance` = 20.
- Admin controls already built: (1) a new plan-matrix version in Supabase Studio, then publish config (everyone on a plan); (2) a per-user `grant` row with `source = 'override'` by Support ID (`server/scripts/grant-tester.sql`). `campaign` grants also exist in the precedence order; no tool for them was checked. There is no admin screen.
- Without a background cap, what remains is sign-in, Play Integrity, the circuit breaker and `ai_daily_token_cap` (2,000,000 tokens a day **across all users**). One faulty or abusive phone could use that up and pause cloud AI for everyone. With no cap, part I needs no per-user counter migration.
- Open: is 20 per month (what is built) or per day (new server code)? Do Pro and Max stay unlimited? Is this a separate small server change before 1 Dec (it is outside P16b parts G–K)?

**Q6, open.** Memory in the main database fits "stored on the phone and backed up". "Deleted after 60 days" does not yet fit one design:
- A (LLD 22, AL-65): **chats** are deleted after 60 days and are not backed up; memory stays until forgotten, dropped over 40 lines, or replaced.
- B: memory is **also** deleted 60 days after it was last used. This changes AL-65. No extra column needed (`last_used_at`, else `created_at`).
- C: memory is deleted 60 days after it was saved, used or not. This changes AL-65.
- D: **chats** are backed up too and deleted after 60 days. This changes PP-D69 and the backup contents.

**Q4: where memory is used (made-up examples).**

| Kind | You say | Later | What the cloud sees |
|---|---|---|---|
| Person | "Ravi is my friend, we split dinners" | "Ravi paid for dinner, my share 400": Penny knows who Ravi is and doesn't ask | `{P1}` = friend, splits dinners |
| Category meaning | "kapda means clothes" | "how much on kapda this month?" reads Clothes | the sentence as saved |
| Preference | "keep answers short, in Hinglish" | later answers are short and in Hinglish | the preference |
| Routine | "rent goes out on the 1st" | on the 29th, "can I spend 5k this weekend?" mentions rent is due | the routine |
| Goal (after **Keep**) | "I want a bike by March, 90 thousand" | "can I buy 8k headphones?" mentions the bike goal | goal and month; the amount only as a reference |
| Advice | you accept a Food limit | after the period: "last month's Food limit worked" | masked advice and the outcome code computed |
| Never saved | "my father is in hospital", "I owe Ravi 20,000" | used in that chat only | nothing is stored |

These shape what the model is told. They don't change any computed number, and the phone's own parsing and the P17 forecast don't read them.

**Q4 plan (part I, after part G; not started).**
1. `penny_memory` and `penny_advice` with their repository (the migration ships in G).
2. `MemoryValidator`, pure Kotlin: the span is in a user message, allowed kind, sensitive word list (en, Hinglish, Hindi), duplicate, contradiction, 40-line limit. Tests first, using the rows above.
3. `reflect` purpose and prompt on the relay; the phone sends the trimmed, masked transcript and masked memory.
4. Run it when a session ends, or at the next start if offline or locked.
5. C4 gets up to 10 relevant lines and the last 3 advice outcomes; remembered names are masked in **every** cloud call, understanding included.
6. Advice log, with outcomes added by code.
7. Memory screen (G), remembered line (H), goal card (I), "forget X" and "what do you know about me".
8. Backup, restore, delete-all, export if Q5-j is yes; privacy docs.

**Still STOP: Q5 and Q6 are open. Part G has not started.**

### P16b Phase 0 answers, round 2 (Udit, 2026-11-28): Phase 0 closed
- **Q3:** every plan stays **unlimited for now**; Udit will change limits later. No matrix version 3 and no server change for this (this replaces "20 for Free" from round 1). Background calls have no per-user daily cap, and no switched-off safety limit is added. The shared token cap and circuit breaker stay.
- **Q4:** the examples and the part I plan are accepted.
- **Q5:** the recommendations for a–e and g–k are all accepted (f was settled by Q1).
- **Q6: A.** "Okay" was read as accepting the recommendation. `penny_memory` and `penny_advice` go in the main database and are backed up. Chats stay out of backup and are deleted after 60 days. Memory does not expire with chats (AL-65).
- **Q2:** layouts A–I and their new text are taken as accepted with the 45-character title limit (Udit was asked to say if not, and raised nothing).

**Where these override the prompt** (the prompt file is unchanged):
- **S10b-C1:** two migrations, `ChatDatabase` 1→2 and `PennyDatabase` 5→6, with the Phase 0 Q1 columns, including `summary_values`. Both ship in part G.
- **S10b-C5:** no server-side per-user daily cap. So part I adds no counter table or function; AL-54's cap is not built.
- **S10b-C11:** the new `ChatSessions` port is approved (Q5-g).
- **Part H:** waits until after P17 G–I. Part G replaces the today-only C6 filter, sends the last 10 messages on resume and rebuilds the 3 understanding turns.

P16b next part: G

### P16b part G (2026-11-28): sessions, chat history, titles, rename, resume (LLD 22 §10)

Built in the same session as Phase 0, at Udit's request. Not run on a phone or emulator.

- **Schema (Phase 0 Q1, Q6).** `ChatDatabase` 1→2 (8 columns on `chat_conversation`; old chats are marked ended and reflected, old empty rows removed). `PennyDatabase` 5→6 (`penny_memory`, `penny_advice`, empty until part I; "Delete all data" clears them). Schema JSON 2 and 6 committed. No new dependency.
- **Port.** New `ChatSessions` (Q5-g), implemented by `RoomChatStore`, now one instance for the app. `ChatStore` signatures are unchanged; `startNew()` ends the chat and writes no row.
- **Sessions.** `ChatSessionManager` (`:core:ai`), driven by `SessionLifecycle` at 30 minutes or more in the background and by **+**. A new process has no current chat. Both 6-hour rules are gone. Each message and its answer are written inside one session. At process start, a chat is reopened only if a question in it was still running with time left; an open question is noted as expired.
- **Titles.** Code title from the first words, replaced once by "<topic> · date" from the first message's intent or playbook. At most 45 characters; the date isn't cut. A user's title is never replaced (AL-64). Rename from the header, from history, or by chat in en, Hinglish and Hindi. Rename by chat is matched on the phone (Q5-h): **no `RENAME_CHAT` value was added to `Intent`**, and nothing changed on the server.
- **History and resume.** Layouts `design/p16b` A–F. A reopened chat shows "Numbers updated to today", unsaved forms become "Not saved · expired" (new batch status `expired`; no schema change), and Penny's old question shows as expired. It sends its last 10 old messages plus new ones, and rebuilds the 3 understanding turns.
- **Model history (Q7, Q5-e).** C6 is now this chat's text, not only today's, oldest dropped to fit. Names found by the existing cues anywhere in the chat are masked in agent turns. `text_masked` is still unused. **More chat history now leaves the phone than before.** A name the cues miss goes as typed, and the understanding call still masks no names (part I).
- **Retention (Q5-d).** Whole chats go 60 days after their last message. `privacy-policy.md` and `data-safety.md` updated (both still drafts). The in-app footer and Settings wording are unchanged.
- **Fixed on the way.** After "Delete all chats" (or the 60-day rule removing the open chat), the harness kept that chat's last masked turns and would have sent them with the next message. It now forgets them first.
- **Differences from the layouts.** Save is the shared primary button (ink in Lilac, not the cobalt drawn). The history icon is drawn in `:core:ui` (`HistoryGlyph`): the Tabler subset has no `history` glyph and can't be rebuilt here.
- **Text not in the approved layouts, for Udit to check:** "Delete this chat?" with "Keep", "No chats yet", "Rename or delete" (TalkBack only), the three "Renamed this chat to …" replies, and the title topics in `ChatTopics` (English and Hindi).
- **§10.1 tests** (`ChatSessionsTest` unless noted):

| Row | Test |
|---|---|
| Cold start | `sessions_coldStartOpensANewChatAndKeepsTheOldOne` |
| Background 30 minutes or more; less | `sessions_thirtyMinutesInTheBackgroundIsANewChatAndLessIsNot` |
| Voice question | **Part J** |
| "New chat" | `sessions_newChatTappedAgainAndAgainSavesNoEmptyChat` |
| Voice log only | `sessions_aVoiceLogMakesNoChat` |
| Reopen from history | `sessions_reopeningFromHistoryResumesItAndExpiresTheUnsavedForm` |
| Empty session not saved | as "New chat"; `ChatStoreTest.onlyEndingAChatStartsAnother` |

- **Other tests:** `ChatMigration1To2Test`, `Migration5To6Test`, `ChatStoreTest` (retention, AL-65, titles), `titles_*` and `history_*` in `ChatSessionsTest`, `RenameCommandTest`, five session cases in `DiagnoseSpendingFlowTest` (older history and masking, last 10, expired and still-running questions, rename without a model), `ChatSessionScreenshotTest` (9 images).
- **AL-38:** the resume test covers the line and the expired form without changing data in between. The rebuild after a write is covered by `MoneySnapshotTest.savedEditedDeletedAndSetupActionsInvalidateWhileReadsAndUnconfirmedWritesDoNot`.
- **Changed expectations:** the two six-hour tests now expect no idle reset; `ContextBuilderTest` now expects an earlier day's message in history. 57 chat screenshots were re-recorded; a pixel comparison found differences only in the header strip. `ChatViewModelTest` was split (shared `ChatViewModelFixture`).
- **Checks:** `ktlintCheck detekt`, then `test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease`, `tools/check_tokens.sh` and `scripts/check-no-sample-data.sh` passed. The old v1 backup still restores. The server is unchanged, so Deno and `supabase test db` were not run.
- **For part I:** backup restore doesn't yet copy the memory tables (they are empty).
- **Found, not changed:** the 60-day rule still leaves an old chat's unsaved review rows in the main database (as before). Deleting one chat from history does expire them.

P16b next part: I

### P16b part I (2026-11-28): memory, advice log, reflection, "Things Penny knows about you" (LLD 22 §11)

Not run on a phone, and not against a real model. **The server is not deployed.**

- **No schema change and no database migration** (tables from part G; no server counter, per Q3). No new dependency. New port `MemoryStore`. `ChatSessions` gained `awaitingReflection`, `saveReflection` and `summary` (the "save title or summary" of Q5-g).
- **Reflection** (`Reflector`). Runs when a chat ends, at process start and after unlock; never while locked, signed out or before the cloud notice. A call needs at least 2 user messages, one about the user; otherwise the chat is marked done. Sends only messages since the last reflection, newest first up to 40,000 bytes and 24,000 characters. Offline or refused: retried at a later start, dropped after 7 days. A malformed reply is not retried. A chat deleted during the call teaches nothing.
- **What gets saved** (`MemoryValidator`, `SensitiveWords`, `:core:domain`). The evidence is a quote from a user message; the stored span is its place in the real message. The subject, every name and number, and at least half the other words must be in the quote. Sensitive words are checked on the whole sentence as typed. Goals wait for Keep. Replaced and over-40 lines are hard-deleted.
- **Strictness to watch on the phone test:** a line written in other words or another script than the quote is refused. For example, "Prefers short answers" from "chhote jawab do" is dropped. The prompt asks for the user's language. This errs toward forgetting.
- **Masking.** Remembered people and goal amounts are in `Identity`, so understanding, explanation, agent and reflection calls all mask them. Understanding and explanation use `{PERSON_n}`; agent and reflection use `{Pn}`, and goals are `{G.n}`. Understanding also masks a name introduced as "friend X" or "colleague X". It does not use the looser cues, which would hide brands. Remembered category meanings go to understanding as category hints (cloud only; the phone's own parsing is unchanged).
- **C4 and C6.** Up to 10 relevant lines and the last 3 advice entries, ahead of learned words. A reopened chat sends its stored summary, then its last 10 messages; trimming drops the messages before the summary.
- **Advice log.** Saved `plan_budget` (and other playbook) rows, with the amount the user actually saved. Code adds the outcome after the period. **No `chip` entries:** no answer chip today takes advice.
- **UI** (`design/p16b` G–I). The memory screen replaces the "Things Penny has learned" dialog; the Settings row shows its value under the label because the label is too long for the fixed column. "Penny remembered N things · See" and the goal card appear at the start of a chat, once. A goal left unanswered is dropped at the next start.
- **By chat, on the phone:** "what do you know about me", "forget X" (only when something remembered or a learned word matches; otherwise the usual path) and "forget everything about me" with a confirm. "Forget all", on screen or by chat, also clears learned words.
- **Backup and export.** Both tables are counted and restored from schema 6; older backups restore with memory empty (`formats/backup.md`). Export includes them. Learned words stay out of the backup.
- **Server.** New purpose `reflect` (not counted, not logged, outside the per-minute limit, no per-user cap), `reflect.v1`, and `agent_turn.v2`, which explains C4 and the summary.
- **Text not in the approved layouts, for Udit:** the two "Forget everything?" dialogs, the memory screen's empty text, the replies in `MemoryTexts` (en, Hinglish, Hindi), the Settings value "N things", the advice and outcome lines in `AdviceBook`, and "means X" under learned words (the drawing had "→ X").
- **LLD 22 §19.4:**

| Case | Test |
|---|---|
| AL-30, AL-31 | `ChatMemoryTest.reflectionSendsNoCanariesAndSavesWhatTheUserSaid_al30_al31` |
| AL-32 | `MemoryValidatorTest.al32_refusesAModelsGuess` |
| AL-33 | `ChatMemoryTest.al33_forgetEverythingWaitsForTheYes` |
| AL-34 | `MemoryValidatorTest.al34_…`, `ChatMemoryTest.al34_al36_…` |
| AL-35 | `MemoryOutboundTest.al35_…`, server `relay_test` "al35" and "reflect" |
| AL-36 | `MemoryValidatorTest.al36_…` (en, Hinglish, Hindi), `ChatMemoryTest.al34_al36_…` |
| AL-37 | `ChatMemoryTest.al37_…` |
| AL-38, AL-65 | part G |
| AL-39 | `ChatMemoryTest.al39_…` |
| AL-63 | **Not built: part H** (the summarise call) |
| AL-64 | `ChatMemoryTest.al64_…` |
| AL-66 | `MemoryValidatorTest.al66_…` |

- **Also tested:** v5 and v1 backups restore, a memory round trip, route and context canaries, C4/C6 layers, the commands, notices, the advice log, the 40-line cap, and screenshots of the new screens.
- **Checks:** `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease`, `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh`, `deno task check` and `deno task test` (111) passed. `supabase test db` was not run (no database change).
- **Still open:** the question log's docs (part K). PP-Q49 still limits the test gateway to the team, and reflection now sends chat transcripts to it.

**Command for Udit (nothing was deployed).** `config-publish` is unchanged.

```
cd server
supabase functions deploy ai-converse --yes --project-ref snrkfyncxakbkgjfbxxy
```

Until then reflection calls are refused; each chat is retried at later starts for 7 days. The deploy also ships the P17 part F `relay.ts` change if that is not live yet.

P16b part I done

P16b next part: H (after P17 parts G–I)

### Udit, 2026-11-28
- **Approved** the P16b part I text that wasn't in the layouts (the list in the part I notes).
- **P17 parts G–I:** start them. They are done in one session at Udit's request, one commit each, with the prompt's STOP at I1.

### P17 part G, slice 1 (2026-11-28): tables and which preference wins (LLD 23 §7.1, §7.4, §10). **Part G is not finished.**
- **Room 6→7** (approved: P17 Phase 0 Q1): `spend_preference`, `behaviour_label`, `behaviour_dismissal`, empty, soft-delete columns. LLD 23 §10 names the fields; the column types and unique keys are this build's. Schema 7 committed, `Migration6To7Test`.
- **Backup, export and delete-all** include them. Restore expects them from schema 7; older backups restore with them empty (`formats/backup.md`).
- **ADR-02** gained exactly the §7.4 line.
- **`SpendChoices.resolve`** (`:core:domain`): the §7.1 order, period and usual scope, committed and seeded-protected spending, unknown means ask. `SpendChoicesTest` (6): protect-this-month expires, usual carries forward, a limit override is not made usual, protected is never a cut. **Nothing calls it yet.**
- **Not built in G:** reading and writing the tables, pattern signatures, the CUT ask, suggestions, the three proposals, the label question, the memory-screen sections, dismissals in the engine.
- **Checks:** `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease`, token and sample-data guards passed. `BehaviourPatternsTest.everyPatternAskOn1500RowsStaysUnder150Ms` failed once (157–249 ms) while all builds ran together; it passed 3 of 3 alone and in the full rerun. No server change.
- **Parts H and I1:** not started.

**STOP: waiting for Udit on the part G questions (asked in chat, 2026-11-28).**

P17 next part: G (continued)

### P17 part G answers (Udit, 2026-11-28): all recommendations agreed. The part G STOP is cleared.
1. **Ask card (LLD 23 §7.2), what each button saves** in `spend_preference`:

   | Button | `value` | `scope` |
   |---|---|---|
   | Usually flexible | `4` | `usual` |
   | Only this month | `4` | the current budget period id (asked again next period) |
   | Keep them | `protect` | `usual` (never suggested until the user changes it) |

   A typed "keep it this month" saves `protect` for the current period only.
2. **"Don't show this again"** hides the finding for good (`behaviour_dismissal.until` null). It can be undone on the memory screen.
3. **How it is triggered:** only by typing or saying it, then a confirm row in the review form (`dismiss_finding`). No new chip or button.
4. **Naming a habit:** if the user's own notes already hold a suitable name, ask yes or no using their words; otherwise ask "What do you call these ₹35 payments?" (the real amount). Asked once per pattern, and only when the user asks about that pattern. Code never invents a name.
5. **Memory screen:** new sections **"What you keep or can cut"** and **"Names for your habits"**, plus **"Hidden"** shown only when something is hidden. Existing list design (`MemoryGroup`).
- **Next session:** the rest of part G ("Not built in G" in the slice 1 notes), then H, then I up to its STOP at I1. One part per session, one commit each.

P17 next part: G (continued; answers recorded, no STOP)

### P17 part G, slice 2 (2026-11-28): flexibility, names, hiding and "what can I do?" (LLD 23 §7). **Part G done.**
Not run on a phone, and not against a real model. No schema change since slice 1, no server change, no config change, no new dependency.

- **Store.** New port `SpendChoiceStore` (`RoomSpendChoiceStore`, `ChoiceDao`). No method was added to an existing port. Removal is soft. A second answer for the same target and scope replaces the first.
- **Writes.** `set_spend_preference`, `confirm_label`, `dismiss_finding` (added to `formats/action-names.txt`) and three review-row kinds (`ChoiceProposal`). None changes a limit, entry or budget.
- **Engine.** Choices go through `SpendChoices.resolve`. A habit has a signature (`PatternSignature`) that still matches after one 30-minute step and one amount step. Confirmed names replace the habit's wording; notes are never rewritten. Hidden habits and one-offs aren't said, shown on cards, offered as a what-if or put in the money snapshot. Totals are unchanged by any choice.
- **"What can I do?"** (`CutPlan`, `CUT_*` sentences in en, hi-Latn, hi): up to two habits that may be reduced, each with a half and a full saving, then whether skipping all of them covers the excess or what remains.
- **Ask card** (part G answers 1 and 4). One question after the answer. A tap saves at once with the same request ID; the rerun is on the phone, so no new use. Any message that doesn't answer it lets the question lapse, so follow-ups still work. Only code reads the reply, so other phrasings ("sure, reduce those") are not understood.
- **Typed commands** ("don't show this again", "keep food this month", "call these office lunch", "that was one outing"; en, Hinglish, Hindi) are read on the phone and become review rows. While Penny's question is open, "keep it this month" answers it and saves directly. The voice harness has no commands.
- **Memory screen:** "What you keep or can cut", "Names for your habits", "Hidden". "Forget all", on screen or by chat, now clears these too, and its dialog says so.
- **Choices this build made, for Udit to check:**
  - **When Penny asks.** A template category's own flexibility is a default, so nothing is asked about it. A category the user made is "unknown" unless it is fixed: Room stores 3 for every new category, which can't be told apart from a chosen 3.
  - **Name question.** Only for habits with no note (a habit with a note is already called by it), and only when the message says "payments" or "habit" and gives its amount, time of day or words.
  - The model can't propose these three writes: the shipped playbook is `explain` mode, so LLD 23 §8.3 `mayPropose` is not set.
  - A one-period choice on the memory screen says "one budget period", not which one, and stays listed after that period ends.
- **New text for Udit to check:** the two questions, their three buttons and Yes/No, "I haven't changed anything", the review-row sentences and the `cut_*` sentences (all three languages: `SpendChoiceTexts`, `ChoiceTemplates`), the `memory_*` strings, and the changed "Forget everything?" summary.
- **Tests:** `SpendChoiceEngineTest` (8), `SpendChoiceCommandTest` (5), 5 flow cases in `DiagnoseSpendingFlowTest` (no ask during a diagnosis, one ask, once only), `ChoiceRepositoryTest` (4), 1 save case in `ProposalServiceTest`, 2 in `MemoryScreenTest`. Protect-this-month and usual carry-forward are also in `SpendChoicesTest`; `Migration6To7Test` shows no override is migrated. Screenshots: `memory-spending-lilac` new, `memory-forget-all-lilac` re-recorded for its text.
- **Seen once:** in one full run, `RecordsViewModelTest` hung in its `@Before` database setup for over 15 minutes. The `feature:records` tests passed alone and the next full run passed. Cause not known. `AddViewModelTest.theExpressionGrammarIsLive` failed once and passed on rerun. Neither module changed.
- **Checks:** `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease`, `tools/check_tokens.sh` and `scripts/check-no-sample-data.sh` passed. No server change, so Deno and `supabase test db` were not run.
- Builds from the shell need `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`.

P17 next part: H

### P17 part H answers (Udit, 2026-11-28): all recommendations chosen
1. **Where personal cost applies:** chat only. Penny's spending answers, forecast and income answers use it and say what was paid and what came back. Home, Budget, Records and Analysis keep showing what was recorded. `specs.md` S-AN-2 is unchanged.
2. **Splits and "still owed":** left for later. `txn_link` can hold them; nothing creates one.
3. **Candidate chips:** "Yes, it was" adds a review-form row (the link counts only after Save). "No" is remembered at once.
4. **Undo:** a "Money that came back" section on "Things Penny knows about you", shown only when there is one.

### P17 part H (2026-11-28): refunds and repayments (LLD 23 §4.4, §5.8)
Not run on a phone, and not against a real model. No server change, no config change, no new dependency.

- **Room 7→8** (approved: P17 Phase 0 Q1): `txn_link`, empty, soft delete, no foreign keys. LLD 23 §4.4 names the fields; the column types, unique pair and indexes are this build's. Schema 8 committed, `Migration7To8Test`. In backup (from schema 8; older backups restore with it empty), export and delete-all.
- **Counting** (`Recoveries`, `:core:domain`). Personal cost is paid minus what confirmed links brought back, on the payment's date. Money that settled a payment is not income. A link counts only while both entries are live, and never for more than either entry now holds. A link never edits an entry.
- **Kind.** Money in the Refund category is `refund`; anything else is `repayment`. `person_token` is null.
- **Port and writes.** New port `TxnLinkStore`. `confirm_link` and `remove_link` (added to `formats/action-names.txt`). No method was added to an existing port.
- **Where personal cost applies** (answer 1). Penny's spending engine (diagnosis, overrun, ranking, forecast), and chat's `get_spending`, `get_income`, `top_categories`, `compare_months`, `savings_this_month`, `spending_by_account`, `spending_by_day`, `category_trend`, `query_ledger` and the money snapshot's figures from these. `NetAnalysisReader` and `NetLedgerReader` are given only to these; screens read the recorded figures.
- **Where it doesn't, for Udit to check:**
  - Only the spending engine's answers **say** what was paid and what came back. The simple lookups in the list above use the adjusted figure without saying so.
  - `get_budget_status`, `budget_pace` and safe-to-spend still give the Budget screen's recorded figures.
  - `budget_basis`, `suggest_limits` and `recurring_detector` read recorded amounts, as do the entry lists (search, biggest, last, one entry).
- **Candidates** (answer 3). Only for a cost question (en, Hinglish, Hindi: "what did that dinner cost me", "my share"), or an answer that already looks at a one-off's cost. The payment is the one whose note has the named word, else the biggest one-off. One pair per answer. The share test (payment ÷ 2–6) uses the amount paid, so a second person's share is still found. Repayments are looked for up to 21 days past the window, so next-period ones are found. "Yes, it was" adds a review row; "No" saves a dismissal (`l|from|to`) that isn't listed under "Hidden".
- **Memory screen** (answer 4): "Money that came back", each line removable. **"Forget all" leaves these**, because removing one changes what a payment cost; the button is hidden when they are all there is.
- **Not built** (answer 2): splits and "still owed". LLD 23 §4.4's `{P1}` in the question isn't used: manual income has no payee.
- **New text for Udit to check:** the `personal_cost` and `cost_total` sentences and the chips, review row and "No" reply (`ChoiceTemplates`, `SpendChoiceTexts.link`, all three languages), the cost words in `FrameParser`, and the `memory_came_back*` strings.
- **Tests:** `LinksTest` (7: ₹4,000 − ₹2,500 = ₹1,500, unconfirmed changes nothing, several people, one repayment for two payments, December settlement of a November dinner, refusal, three languages), `LinkRepositoryTest` (4, including that Analysis keeps recorded figures while chat's reader doesn't), 3 flow cases in `DiagnoseSpendingFlowTest`, 2 in `MemoryScreenTest`, `Migration7To8Test`. Screenshot `memory-came-back-lilac` new.
- **Checks:** `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease`, `tools/check_tokens.sh` and `scripts/check-no-sample-data.sh` passed, with `feature:records` tests run on their own first (below). No server change, so Deno and `supabase test db` were not run.
- **`RecordsViewModelTest` hung in two full builds** (parts G and H). Fixed afterwards; see below.

### Fix before part I (2026-11-28): the `RecordsViewModelTest` hang
- **Cause (reproduced).** A new `RecordsViewModel` writes at once (`refresh` → `prepareCurrent`), holding `DatabaseGate.mutex`, which every test in a process shares. Two tests make a second model from saved state, whose data shows at once, so they could end mid-write. After `resetMain()` that write resumed on Android's main looper, which in Robolectric is the test thread; the next test's `@Before` write then blocked it for good. A temporary test that reset Main right after making a model stuck on its first try; with the fix it passed 20 of 20.
- **Fix (test only).** Teardown cancels and joins every model's work before `resetMain()`, with a 10 s limit, as `ChatViewModelFixture` already did. No app code changed: the app's main thread isn't blocked this way.
- **Checks:** `ktlintCheck detekt` passed. `test --rerun-tasks` ran 7 times: no hang, 6 passed. In the first, one of 106 `feature:chat` tests failed. Its name was lost (quiet log, report overwritten); it didn't recur in 5 chat-only reruns or the 6 later full runs. Not known to be related; this change touches only `feature:records` tests.
- **`BudgetViewModelTest` had the same flaw** (Udit asked for it too). Reproduced the same way: stuck on the first try before, 20 of 20 after the same teardown fix. After it, `ktlintCheck detekt`, the budget tests and 3 more `test --rerun-tasks` runs passed.
- **Not changed:** `ReviewViewModelTest` resets Main without waiting; its model writes only on an action, and no hang has been seen. `AddViewModelTest` keeps Main set for the whole class, a different guard.

P17 next part: I

### P17 part I, up to I1 (2026-11-29): golden set, case tests, counts, phone test plan, APK
Not run on a phone or emulator, and not against a real model. **Nothing deployed or published.**

- **Case index:** [P17-edge-cases.md](test-plans/P17-edge-cases.md) maps every LLD 23 §13 row, §14 fixture and property to its test.
  - **Definition of done is not fully met.** DS-20 (diagnosis while locked) is not built (PP-D21; Udit's decision is still open). Partly built: DS-13 (no SMS reconciliation), DS-18 (no "other year" chip), DS-23 ("that wasn't one outing" isn't read), ticket-and-spike with confirmed trip dates.
- **New tests:** `SpendingEdgeCasesTest` (DS-13, 15, 22, 23, 24; time evidence changes no total), `FindingClaimsPropertyTest` (2), and in `DiagnoseSpendingFlowTest` 3 recorded-turn replays, the counts, and DS-20's current refusal. The recorded replies are hand-written.
- **Bug found by the claim property test, fixed.** The engine's own sentences used words its claim guard forbids: tied peak days (Hinglish, Hindi "har din"), the weekend per-day line (Hinglish, Hindi) and the two combined what-ifs ("daily rate", now "per-day rate"). A model repeating one would have had its answer rejected.
- **Golden questions:** English 52/52, Hinglish 47/47, Hindi 47/47, chains 31/31, multi-question no wrong part. Seven expected frames were stale since part G ("what can I do" also asks CUT); updated. They were failing inside the 90% bar.
- **Counts (internal build only, fixed names, no content):** `findings.shown`, `answer.local_only`, `claim_rewrite` (already there), `ask.spend_choice`, `ask.spend_label`, `ask_avoided.spend_choice`, `dismissed.<finding type>` (when saved), `dismissed.repayment_candidate`. `ChoiceProposal.Dismiss` carries the finding type.
- **Test config:** the internal build's bundled copy is now **version 9**, signed `dev-1` (Udit, 29 Nov: sign a bundled copy for testing). Base: `config/source/test.json`, with `features`, `plans`, `planLimits` and `killSwitches` from the verified live version 8. Signature verified; `BundledConfigTest` passes. Debug and release copies are unchanged. Before this, neither the bundled nor the live test config had `diagnose_spending`, so parts F–H could not run on a phone.
  - Publishing later makes the live file version 9, which a phone with this APK ignores; publish again for 10 if it must receive the change.
- **Found while preparing the demos** (entries run through the engine on a computer):
  - The exact demo figures need the phone dated 20 or 24 Nov. Setting the date back hasn't been tried on a phone.
  - Church Street: the same-day ride comes with "Tell me more", not in the first answer.
  - The phone doesn't read "what if I skip all the tea?", and offline answers don't state the ₹680 gap. The engine computes it (`ForecastTest`).
- **Phone test:** [P17-part-I.md](test-plans/P17-part-I.md).
- **APK:** `Phone builds/P17-I/PennyPulse-P17-internal.apk` (outside the repo), 0.3.0 (5), arm64, release key, SHA-256 `a34a1ee328d30e7a1d629585beab23ee4084bf93ccc2440f1bb8e881f2a7462a`.
- **Checks:** `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease verifyNoDebugEntitlements`, token and sample-data guards, `deno task check`, `deno task test` (111 passed, 3 ignored) and `supabase test db` (166, local stack) passed.

**STOP (I1): waiting for Udit's phone results.** I2 follows them: the behaviour-engine ADR, final notes, deploy and publish commands, the list of vault notes to update, then "P17 done".

P17 next part: I (I2, after Udit's results)

### P17 part I2, in progress (2026-11-29): phone test results and fixes. Not committed, nothing deployed.
- **Results:** [P17-part-I-results-2026-11-29.md](test-plans/P17-part-I-results-2026-11-29.md). P17 is **not done**.
- **Weekend crash, fixed:** `OccasionDetector` now keeps only the entries the day filter counts (`DayFilterPropertyTest`). On the phone: no crash.
- **Test-entry importer (internal and debug builds):** Settings → Internal testing; current budget month only; removes only what it imported (`TestEntryImportTest`).
- **Wrong reworded answers, fixed in code, not yet tried on the phone:** a word learned for an account is restored as written (`TaughtWordsTest`); a currency sign before an amount reference is refused; a reworded spending answer must keep every amount, hidden word and number in order (count `facts_rewrite`); an answer the model can't reword isn't sent. Tests in `DiagnoseSpendingFlowTest`. The last two are stricter than LLD 23: the vault note needs them.
- **"Excluding EMI", fixed:** a word naming several categories means all of them when leaving out (`CategoryWordsTest`); also "premium"/"parents" no longer match EMI/rent words, and "money" alone names no category.
- **Weekend habit on a Monday, fixed:** new `DayType.WEEKENDS`; pattern signatures saved as `any` carry over (no schema change); no "₹0 more" habit line; new "not expected again" sentence for "what can I do?" (`WeekendHabitTest`). LLD 23 §5.3 has only weekdays and any day: the vault note needs this and the new sentence in three languages (Hinglish and Hindi not reviewed by a person).
- **"Delete everything?" for one entry, fixed:** three resource names clashed across modules; renamed, and `ResourceNamesTest` guards it.
- **Three smaller wording issues, fixed** (causes in the results file): the ranking basis follows the list just shown (`RankFollowUpTest`); a cost question tells only of the payment it names (`CostQuestionTest`); a form with no logged entry shows no "entry", total or "Records" (`SavedBatch.inRecords`, screenshot `review-choice-only`). New text for Udit to check: `ui_review_changes_title`, `chat_saved_changes`, `chat_saved_toast_changes`.
- **Retested on the phone, 30 Nov:** the fixes above passed with `P17-I-fix2` (details in the results file).
- **Three more found there, fixed and rechecked:** about chosen days, month limits are no longer said, so a weekend answer isn't cut off (`WeekendAnswerTest`; LLD 23 §8.6 needs this in the vault note); a cost follow-up drops the unrelated total (`CostQuestionTest`; linked case by test only); "this" in "don't show this again", "keep it" and "call that …" means the latest answer's habit or one-off (`BehaviourAnswer.told`, `DiagnoseSpendingFlowTest`).
- **Missed tests:** F3 and F4 passed; Hinglish questions are understood but answered in English (no language setting); Hindi, offline, P2, P3, P7, L1 and demos A–C not run.
- **On the phone now:** `Phone builds/P17-I-fix3/PennyPulse-P17-fix3-internal.apk` (outside the repo), 0.3.0 (5), same certificate and bundled config, SHA-256 `ccdaec00d368763320dff244fad8218e25b178cc7670afad221d4344e89ba2bb`.
- **Checks (30 Nov):** `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease verifyNoDebugEntitlements`, token and sample-data guards passed. One earlier full run failed on `AddViewModelTest.theExpressionGrammarIsLive` (untouched; passed three reruns).


### P16b part H (2026-11-30): conversation window and long-chat summaries (LLD 22 §9.5–§9.7). Not on a phone, server not deployed.
- **Window** (`ConversationWindow`): at 30 unsummarised messages or about 6,000 tokens, the oldest 20 are folded; the last 10 are never folded. A question carries the stored summary, then every message it doesn't cover, never fewer than the last 10. A reopened chat with no summary still sends its last 10 old messages (part G).
- **Summary** (`Summariser`): runs in the background after an exchange (`ChatSessionManager.onExchange`). Not a use, never while locked, nothing sent signed out or before the cloud notice. A call that fails, or a reply without the headings or with an unknown placeholder, gives a summary built on the phone (AL-63). A fold is sent in parts if over 40,000 bytes, and skips nothing. At most 5 folds a run.
- **Stored** in the part G columns. **No schema change, no new dependency.** `ChatSummary` now carries `uptoMessageId`; `ChatSessions` gained `saveFold`, which writes only over the summary it was made from, so a slow fold can't replace reflection's summary or revive a deleted chat (under the Phase 0 Q5-g approval, "save title or summary"). New port `SummaryModel`.
- **`text_masked` stays unused** (the Q5-e decision left to this part): messages are masked when a request is built, with one placeholder table per request.
- **Server:** purpose `summarise`, prompt `summarise.v1`, background like `reflect` (not counted, not logged). **Udit deploys:** `cd server && supabase functions deploy ai-converse --yes --project-ref snrkfyncxakbkgjfbxxy`. Until then long chats are summarised on the phone.
- **Two privacy-floor faults fixed**, each shown by a test first (`ContextBuilderTest`):
  1. A stored summary's hidden balance, income or answer figure was sent **as a plain number** the next time (since part I). It is now hidden again.
  2. A figure hidden in one history turn and typed in another ("chai 21", then "Logged ₹21") made the lint refuse the **whole** request, so later cloud answers in that chat fell back to the phone. Within history and summaries it is now hidden in both. This sends less, never more.
- **Still open:** (a) the same refusal still happens when the repeated figure is in the **current question** or another layer; (b) from the code, `Reflector` builds its transcript the same way, so a chat of short logs is likely marked done without being reflected on. Not tested or changed: its memory evidence quotes depend on the masked text.
- **Tests:** `ChatWindowTest` (11, real chat store: both triggers, second fold, AL-63, canaries, lock and sign-in, stale and deleted chats, byte limit, short logs), `DiagnoseSpendingFlowTest` (summary + tail; resumed summary + last 10; no gap), two in `ContextBuilderTest`; server `relay_test` and `ai_test`.
- **Checks:** `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease verifyNoDebugEntitlements`, token and sample-data guards, `deno task check`, `deno task test` (114 passed, 3 database tests skipped) passed. `supabase test db` not run (no database change). Not run against a real model.

P16b part H done

P16b next part: J

### P16b part J (2026-11-30): voice question → new chat, and Penny's new mark (Udit's additions). Not committed, not on a phone.
**Udit's additions** (design: [`design/Penny_AI_CFO_mark.html`](../design/Penny_AI_CFO_mark.html)):
- **The mark** (`PennyOrb`, `:core:ui`): the design's shader ported to AGSL (Android 13+); below that the design's picture breathes, with rings or lights, **in its own colours in every theme**. Theme colours from the design's table (`OrbPalettes`). The picture is a 52 KB webp from the design file. One fault of the original fixed (a bright pixel at the centre). It replaces the drawn CFO figure (`CfoFigure` deleted).
- **Corner button** on Home, Records, Budget, Analysis: bottom right, body 46 dp in a 50 dp target (the + is 50), forms from fog each time the app comes to the front, then rests (about 30 fps; stopped while something covers the page). Tap opens Ask Penny. It floats over page content.
- **Chat:** the thread stays at its newest line until the reader scrolls up (`FollowNewest`; `ChatFollowTest`). A 26 dp mark on the right under the thread: thinking while working, still afterwards. The composer slot holds a still mark; the empty chat a resting one.
- **Chat mic:** a rolling wave (`Waveform`) replaces the level bars, and a 46 dp listening mark sits above the message box.
- **Holding +** opens the voice screen (`VoiceChat`): large listening mark, live words (Android recogniser only; the Penny voice model gives no live words), then ✕ and ✓ once the finger is off. **✓ opens a new chat with the words as its first message.** Nothing is sent without ✓, also when the engine stops after a silence.
  - **Replaces step 9's gesture** (lift sends, slide up locks, slide left cancels). TalkBack's "Speak an entry" opens the same screen.
  - **Differs from LLD 22 §13 and PP-D66:** from this screen, entries go to chat too (reviewed in chat's form), not to the Speak overlay or logger. The vault notes need this.

**Part J (LLD 22 §13), for the Speak shortcut and the Speak window:** the voice harness answers no question. A question closes the window into a new chat; the chat gets what was already understood and the same request id, so **no second understanding call**. With entries said in the same breath, the voice form comes first and the question is asked after Save or Discard (PP-D42); the chat shows the whole sentence, and only its question is answered. The shortcut's window hands over through `SpokenInbox` (memory only) and opens the app. Follow-ups by voice or typing stay in that chat; voice replies to Penny's questions use the existing resolver. `askAloud` ends the current chat.
- **Not built:** "locked: voice logs only, local model only". While locked the window still sends nothing at all, and asks to unlock with the words on screen.
- Logger mic: unchanged.

**Also fixed**
- **Learning from chats with short logs:** such a chat's `reflect` call was refused by the privacy check and the chat marked done (confirmed by test). Figures are now hidden consistently, as in part H (`ChatMemoryTest.aChatWithShortLogsIsStillReflectedOn`).
- A change row in the review form is read as "Remove this change".
- `AddViewModelTest.theExpressionGrammarIsLive` waits for the operator it checks.

**No schema change, no new dependency, no server change.** `UserMessage` gained `spoken`; new `VoiceIntakeResult.Question`, `Proposed.question`, `HarnessEvent.AskInChat`.
- **Tests:** §13 rows in `ChatVoiceSessionTest` (6) and `SpeakOverlayTest`; voice question → chat image `chat-by-voice.png`; `VoiceChatTest` (8), `PlusGestureTest`, `ChatFollowTest` (3), `PennyOrbScreenshotTest` (five themes and the pre-13 drawing). 70 chat and chart images re-recorded for the new mark and the footer.
- **Checks:** `ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease verifyNoDebugEntitlements`, token and sample-data guards passed. One earlier full run failed on `ChatSessionsTest.sessions_reopeningFromHistoryResumesItAndExpiresTheUnsavedForm` (no expired line yet); it passed 5 runs alone, 3 full chat runs and the next full run. It looks like a timing race under load; not changed.
- **To check on a phone:** the shader on the real GPU, battery feel of the corner mark, live words with the recogniser in use, scrolling during a long answer.

P16b part J done

P16b next part: K

## P18 Phase 0 (2026-12-02) — debt categories and Budget sections, branch `Penny-Pulse-Debt-Categories`

Cut from `Penny-Pulse-Phase-2-Step-11` with a clean tree. Room was at schema 8. No P16b or P17 migration is open: P17's two (6→7, 7→8) are committed, and P16b part K adds none. P17 itself is still in its I2 phone-test stage. Paths are under `android/`.

**Findings**
- **Flexibility** lives on `category.flexibility` and `budget_limit.flexibility_override`; a limit has no bucket column. The seed has one Debt template (`emi_loans`, flexibility 1) and no Future template.
- **Two flexibility gaps:** custom onboarding categories got 3 whatever their bucket (`Onboarding.kt`), and `BoardQueries` fell back to 3 for a Debt category with no value.
- **Limits:** one live row per (period, category). `copyPlan` resets a copied limit's `metadata`, so a metadata marker would not survive; derived limits are therefore identified by "its category has a live `debt_detail` row" and there is no marker.
- **Period paths** that needed the sync: `prepareCurrent`, `nextPeriodId` and the salary-date change, which does not call `startPlan`.
- **Paid/due (P17 part A)** is built but only asks "anything spent this period?".
- **+ page** shows every non-archived expense category, so Debt categories already appear there.
- **Chat** proposals carry only a name and income today, and the server route schema (`route_tools.ts`) has no bucket or debt fields.
- **Backup** `PPB1` is unchanged; only the table list for schema 9 and `docs/formats/backup.md` change. Old backups restore with the new table empty.
- **Privacy:** no new port method. Counterparty names go through `Identity.people` (`{Pn}`), amounts through `ToolResult.refs`.
- **The comp** has no onboarding HTML (three PNGs only), no stepper and no EMIs-left field. The repo has no `values-hi*` resource folders: every string is English today.

**Udit's answers (2 Dec)**
- **Q1:** migration 8→9, one `debt_detail` table; Debt flexibility 1 on categories and on every limit including closed periods; no metadata marker; fix both flexibility gaps with a test each; hook the sync into all three period paths.
- **Q2:** no stepper (a number field with a numeric keyboard and the live "Last EMI" line); keep Future as its own chip when editing an existing Future category; a Debt category with no schedule shows one "Add details" link on its Budget row; sketches before Phase 3.
- **Q3:** no new onboarding step; the "EMI & Loans" tile opens a debt mini-form inline, with "Add another".
- **Q4:** no phone-side parser; optional debt fields on `NewCategory`, `CategoryEdit` and the chat proposal; server route schema change in this branch, not deployed, deploy commands written here; note LLD 09 `{Pn}` in the vault list.
- **Q5:** extend the paid/due function with an optional due amount; keep hand-set Debt limits until a schedule exists, then overwrite current and future periods.

## P18 Phase 1 (2026-12-02): migration and data layer. Done.
- **Room 8→9** (approved: Q1): `debt_detail` (one row per category, soft delete), plus `category.flexibility = 1` for every Debt category and `budget_limit.flexibility_override = 1` on every limit of one, closed periods included. No amount changes. Schema 9 committed, `Migration8To9Test` (open and closed periods, Debt with 4, 3, 1, other buckets untouched).
- **No foreign key** from `debt_detail` to `category`, like every table added after the port; reads join live categories and a category's hard delete removes the row. DT-C2 named a foreign key, so this is a deliberate difference to confirm.
- `DebtDetailEntity`, `DebtDao`, and `RoomDebtStore` behind the domain-owned `DebtStore`.
- **Backup, export, delete-all:** `DEBT_TABLES`, `DEBT_SINCE = 9`, the export list, `clearDebtDetails`, `docs/formats/backup.md`. `BackupCoordinatorTest.aDebtScheduleRoundTripsThroughABackup`; the schema-5 backup test now also drops the debt table; the golden v1 backup still restores.

## P18 Phase 2 (2026-12-02): domain and derived limits. Done.
- **`:core:domain` `debt` package** (pure, injected `Clock`): `DebtSchedule` (due dates in a period, limit for a period, EMIs left ⇄ last EMI month, remaining owed, finished), `DebtValidator` (one validator for the form, onboarding and chat), `DebtTypeRules` (type change and "flexibility always 1"), `DebtInput`/`DebtDetail`, `DebtStore` port.
- **Derived limits** (`DebtLimitSync`, in the caller's transaction): current and future periods only; closed periods never change; written on `prepareCurrent`, `nextPeriodId`, the salary-date change, and whenever a schedule is saved or removed. `copyPlan`, `startPlan` and "Set budget from last month" ignore Debt categories with a schedule, so "empty" means "no hand-set limits".
- **Type changes** (`RoomCategoryRepository`): becoming Debt needs its details; leaving Debt needs a flexibility, soft-deletes the schedule, removes its limits from the current period on and clears the committed 1 on the open ones. Debt flexibility is stored as 1 whatever is asked. Both flexibility gaps fixed.
- **Paid/due:** `LimitMath.figures` takes an optional `dueAmount`; a Debt row is Paid, **Part paid** (new status, new string) or Due against it. Every other committed row is unchanged.
- **Differences from the prompt's wording to confirm:**
  - A borrowed or one-time limit is what was still owed at the **start** of the period (total less what was logged from the day the debt was entered), not at the moment of sync. Otherwise a payment made inside the period would shrink the limit it is measured against.
  - An EMI "finishes" the day after its last EMI date (the due day of the last month, or that month's end with no due day).
  - Merging a Debt category into another leaves its schedule unused; nothing handles it yet.
- **Tests (all passing):** `DebtScheduleTest` (17: salary-date periods, due day 5/28/31 with the February clamp and a leap year, no due day, a stretched period with two EMIs, last month inclusive, no limit after it, EMIs left 14 ⇄ month, borrowed ₹20,000 with ₹8,000 → ₹12,000, no due date, remaining 0, one-time in a future period, the type-change round trip, flexibility always 1, validation), `DebtPaidDueTest` (3), `DebtLimitsTest` (10: current period, new empty period, no duplicate on "Set budget from last month", edit mid-period with a closed period untouched, last EMI, salary date mid-EMI, hand-set limit kept then overwritten, borrowed, Need → Debt → Need, both flexibility gaps), `Migration8To9Test`. `ktlintCheck` and `detekt` pass.
- **Not yet built:** Phases 3–5.

## P18 Phases 3 to 5 (2 Dec 2026): UI, chat, verification. Done.

**Udit's sketch answers (2 Dec), all built:** no lender field; the row title is always the category name and the person goes in the second line; fewer words per state ("Paid · 14 EMIs left · ends Mar 2028", "₹4,200 of ₹8,400 paid · 14 left · …", "₹4,200 due 5 Dec · 14 left · …", "Not logged yet · was due 5 Dec" for an EMI, "Overdue" only for borrowed or one-time money, "₹12,000 owed to Asha"); "EMIs left" = this period's unpaid EMIs plus every later one; the Debt heading is hidden with no Debt categories; Archive at any time (stops derived limits from the current period on, past periods untouched); onboarding as sketched; English-only strings (every new string is in a resource file; there are still no translation files); no foreign key, with the cases a foreign key would cover handled in code (hard delete removes the schedule; merging a category with a live schedule is refused with "Archive instead"; delete-all and backup cover the table).

**Phase 3, UI**
- **Categories:** type picker Need / Want / Debt (an existing Future category keeps its own tab; new ones never offer it); the shared `DebtFields` (type chips, EMI: amount, EMIs left with the live "Last EMI: Mar 2028" line, optional payment day; borrowed: amount, optional person and date; other: amount and date); the card-bill hint with "Add as account" (opens the new-account form); leaving Debt asks for a flexibility; the list reads "Need · flex 3", "Want · flex 5", "Debt · EMI · 14 left", "Debt · owed to Asha"; the icon follows the debt type until the user picks one (receipt, users, wallet).
- **Budget:** "Budget categories" and "Debt" sections; Debt rows (Paid, Part paid, Due, Not logged, Overdue, Finished with Archive, none, "Add details" for an existing Debt category with no schedule); no pace bar and no flexibility on a Debt row; tapping a row opens the debt sheet (the same fields, Save and Archive). The section heading now reads "Budget categories".
- **Onboarding:** the "EMI & Loans" tile opens a mini-form (name plus the shared fields, "Add", "Add another", "I have none"); each debt becomes a Debt category with its schedule and first-period limit; no step was added; step 3 asks no amount for a debt.
- **Components:** no new component beyond the shared `DebtFields`, built from existing pieces. No stepper (a number field with the live line, as Udit asked).
- **Screenshots:** every new state in all five themes (`budget-debt-*`, `sheet-debt-*`, `sheet-category-debt-*` (emi, borrowed, onetime, missing, card), `sheet-category-leaving-debt-*`, `categories-debt-rows-*`, `onboarding-debt-*`); goldens whose text changed were re-recorded. Reviewed by eye: Budget page and category form in all themes.

**Phase 4, chat and voice** (built by a separate agent, checked here)
- A setup segment of kind CREATE_CATEGORY can carry a bucket, debt type, amount, EMIs-left and payment-day references, a date reference and the person as a word span. The model never writes a number (HL5); the person's name goes through the people placeholders; validation is the one `DebtValidator`; a failing row is flagged and not saved; saving calls the existing `create_category` with the debt (no new action name; `docs/formats/action-names.txt` unchanged).
- **Server:** the `setup` tool in `server/supabase/functions/_shared/model/route_tools.ts` has the new optional fields, with tests (`deno task test` passes). **Not deployed.** Deploy, from `server/`: `supabase functions deploy ai-converse --yes --project-ref snrkfyncxakbkgjfbxxy`. A phone on this build works against the old relay; debt messages just won't produce debt calls until then. No new prompt version was added.
- **Open points for Udit:** a person's name is masked only when a cue is present ("borrowed from Asha", "owe Asha", "Asha se … udhaar"); a borrowed debt's category is named by the words the model points at, with no fallback to the person; a flagged chat row can only be removed, not edited (an editor would be a new component); the normaliser reads "15 Jan" as a one-day range, so the phone rolls a past date forward to its next occurrence.

**Phase 5, verification**
- Two independent reviewers (no part in the build) went through the work: a test-author (78 tests, coverage table against every DT-C item, the Phase 2 list and Udit's decisions) and a QA verifier (22 end-to-end tests: each debt type from Categories, onboarding and chat; three periods through the last EMI; type change both ways; archive and restore; "Set budget from last month"; salary-date change mid-EMI; backup and restore including the golden v1 file and a schema-8 backup).
- **Defects they found, all fixed and kept as tests:** a hand-set limit on a Debt category could store a flexibility other than 1 (`BudgetRepository.saveLimit` now forces 1); a huge EMI could overflow and crash the limit sync (`DebtValidator` now caps amounts at the one-entry maximum); an EMI with no payment day put a limit in one period too many (a period now counts as the month it ends in, so "14 left" is 14 periods); a last EMI that was not logged read as Finished (it reads "Not logged yet" until it is logged, then Finished).
- **Checks:** `./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease` passed (exit 0); `tools/check_tokens.sh` and `scripts/check-no-sample-data.sh` pass; `deno task test` passes.
- **Behaviour to know about:** when a schedule exists and a period's derived amount is nothing (a borrowed debt with no due date, or a period after the last EMI), a hand-set limit in that open period is removed, per "overwritten once a schedule exists"; a refund of a debt payment does not raise the amount owed (the sum counts money going out only); an unknown stored debt type reads as one-time instead of failing.

**Migration:** Room 8 to 9 (`debt_detail`; Debt flexibility 1). Schema `9.json` committed. Backup format unchanged.

**Vault notes to update (not edited, per the prompt):** LLD 02 Data Model (new `debt_detail`; Debt flexibility always 1; no foreign key); LLD 04 Action Registry (`create_category` and `rename_category` take an optional debt; no new action); LLD 09 Privacy Floor and Placeholders (the `{Pn}` person placeholder is missing from the placeholder list; counterparty names use it; debt cues in `PeopleMasker`); LLD 16 Backup and Restore (schema 9 adds `debt_detail`; format unchanged); LLD 23 (§4.3 committed paid/due: Part paid and the due amount for Debt rows; Debt rows are not paced); THEME.md (section headings on the Budget page); Decision Log (Debt categories carry a schedule and their limits are derived; Future is no longer offered for new categories; English-only strings, which corrects DT-C14 of the P18 prompt); LLD 22 or the chat design (the setup tool's debt fields).

P18 done

## P19 Phase 0 (2026-12-11) — Affordability Agent, branch `Penny-Pulse-Affordability`

Design source: vault `LLD 24 Affordability Agent.md` v1.1 (read in full). Gate: "P18 done" is present. Branch cut from `Penny-Pulse-Debt-Categories` (`cf035060`). Room schema: **9**. Read only: no app or server code changed, no tests run. Paths are under `android/` unless noted.

### Node → code map
| Node | Status | Where / what |
|---|---|---|
| N0 preflight | extend | `core/ai` `harness/Harness.kt` (`refusedWhenLocked`, `Stop.AppLocked`). **No distress template and no security-purchase refusal found**; both are new |
| N1 understand | extend | cloud route tool `answer_question` already takes open `slots` with option ids (`server/.../model/route_tools.ts`); payment strength needs a new `SlotType` (`core/formats/Workflow.kt`) |
| N2–N3 normalise | extend | `prepare/AmountNormaliser`, `DateNormaliser`, `DateRanges`; ranges, sums, strength table are new |
| N4 tier / T0 | extend | `SafeToSpendAction` + `domain/budget/SafeToSpend.kt`; `harness/LaneSelector.kt` (`AFFORD` regex → `can_i_spend`) |
| N5 gather | new `StateBuilder` | reads `port/LedgerReader`, accounts, `SettingsPorts.ProfileReader`, `debt/DebtStore`. No `dataVersion` exists: use a hash of the snapshot (no schema change) |
| N6 freshness | new | balance anchors exist (`AccountBalanceCalculator`); no capture-rate code |
| N7 commitments | new port + adapters | `debt/DebtSchedule.emiDueDates` / `periodLimit` reuse; `behaviour/Commitments.isFixed`, `RecurringBills.upcoming` reuse |
| N8 spending | new `SpendingModeler` | reuse `behaviour/KindPace` kinds and `LedgerSlice` |
| N9 income | new | `profile.monthly_income_minor`, `budget_period.expected_income_minor`, `PeriodPlanner.salaryDate`. "Last day of month" already exists (`LAST_DAY`), so LLD 24 §20 #15 is done |
| N10 opening | new | derived balances; To review = `SpendEntry.needsReview` |
| N11 cushion | new | no cushion setting, no emergency-fund goal |
| N12–N14 asks, writes | extend | `ActionExecutor`; balance correction and profile writes exist; `AskCard` is chips only, `TurnAction.Ask` is kind/text/options: **no form, multi-select or typed inputs** |
| N15–N21 engine | new | nothing to reuse beyond date maths |
| N22–N26 dialogue | new | `harness/AskResolver` (`option`, `parse`) extend |
| N27 cuts | **new** | `behaviour/CutPlan` skips habit occasions to close a period-end gap; it does not set lower category limits. Not a fit |
| N28–N30 decision, report | new | templates go in `app/src/main/assets/content/bundled.json` |
| N31 writer, N31b | new purpose `afford_write`; `loop/AgentLoop` reuse for Tell me more | |
| N32 guards | extend | `privacy/NumberGuard`, `ClaimGuard`; verdict and wording guards new |
| N33 proposals | extend | `set_budget`, `create_category` (with debt) exist; **`create_goal`, `add_wishlist` don't**; `PlaybookLibrary.PROPOSABLE` is `set_budget`, `copy_budgets_from_last_month` |
| N34 case | new | `harness/ConversationState` |
| N35 advice log | extend | `memory/AdviceBook`, `penny_advice` (budget advice only today) |
| Chart | reuse | `core/ui` `ForecastChart` (primary + forecast + flat limit line + marks) can draw balance, cushion and payments. Its scale assumes values ≥ 0; a balance below zero needs handling |
| Config | extend | `core/formats/Config.kt` + `core/config`, the same way as `behaviour` (optional top-level section, lenient reader, defaults in domain) |

Salary day, dates and money: `PeriodPlanner` accepts 1..28 or last day. LLD 24 §20 #16 (Room): see below.

### What the app does not have
- **Goals and wishlist:** no table, no action, no screen. (Memory has a chat "goal" line only.)
- **Cushion and accepted-methods settings:** none.
- **Card accounts:** `account` has `is_liability`, `due_day`, `statement_day`, but `AccountRules.offeredTypes` is cash/bank/wallet and nothing sets `is_liability`. `CardDueSource`, `CARD_FLOAT` and ask A7 would never have data. P18's "Add as account" does not create a card.
- **Item type for tenure limits:** category templates can't tell a phone from a laptop. G5 needs a word list in config (item words → kind).

### Room
Recommended: **no schema change for P19**.
- Cushion and accepted methods in `profile.metadata` (already backed up), written through a new `Preference` subtype; no new port method.
- Confirmed recurring items in the existing, unused-for-writes `recurring` table. Side effect: the behaviour engine then treats that category as committed.
- Goals and wishlist deferred (reserved money = 0; the "goal from cuts" and "add to wishlist" proposals are not built).

If Udit wants them now: schema 9 → 10 adds `goal` (id, name, target_minor, saved_minor, monthly_minor, due_on, category_id, is_emergency, timestamps, deleted_at) and `wishlist` (id, title, amount_minor, category_id, remind_on, state, timestamps, deleted_at), with `Migration9To10Test`, schema JSON, backup/export/delete-all lists, new action names (frozen-format change) and screens that are not in the comp.

### Config `afford.*` (LLD 24 §10 defaults; money in paise, ratios in basis points, no floating point)
```json
{
  "tiers": { "t2BalanceShareBps": 2500, "t2IncomeShareBps": 5000 },
  "fresh": { "balanceDays": 7, "salaryDeltaBps": 1000, "salaryDays": 60, "commitmentsCheckIncomeShareBps": 1000, "gapIncomeShareBps": 1000 },
  "horizon": { "minDays": 90, "maxDays": 365 },
  "spend": { "spikeMultiple": 3, "captureRateFloorBps": 9000 },
  "cushion": { "defaultMonths": 1 },
  "guard": {
    "debtLoadBps": { "wants": 3000, "needs": 4000, "emergency": 5000 },
    "emiCostBps": { "wants": 500, "needs": 1200 },
    "rateBps": { "warn": 1800, "reject": 2400 },
    "tenureMonths": { "phone": 12, "laptop": 18, "appliance_furniture": 24, "two_wheeler": 36, "car": 60, "travel": 6, "clothes_events_gifts": 3, "medical": 24, "unknown": 12 }
  },
  "emi": { "defaultFeeMinor": 69900, "gstRateBps": 1800, "assumedCardRateBps": 1600, "envelopeRatesBps": [0, 1300, 1800] },
  "loan": { "defaultFeeShareBps": 100, "floatingStressBps": 100 },
  "ask": { "voiRanges": { "balanceDownBps": 2000, "incomeBps": 1000, "salaryDays": 3, "fixedCostsUpBps": 2000, "firstEmiDays": 30 } },
  "answer": { "wordsT1": [80, 150], "wordsT2": [150, 300] },
  "tellMore": { "maxTurns": 2 },
  "stress": { "salaryDelayDays": 3, "essentialUpliftBps": 1000 },
  "cut": { "maxShareBps": 5000, "maxChanges": 3 },
  "maxAsks": 3
}
```
Education tenure follows the loan's own schedule, so it has no number.

### UI the comp does not show (sketches)
```
1 Facts card                              2 EMI offer form (only missing rows)
Before I check, are these right?          Your EMI offer
 Balance        ₹…            ✎            Months   [3][6][9][12][18][24] other
 Salary         ₹… on 1st     ✎            Monthly  ₹____   or  Rate ___ %
 Fixed costs    ₹…            ✎            Type     [No-cost][Interest][Not sure]
 (Rent, Bike loan. Anything new?)          Paid by  [Credit card][Finance co.][Debit]
 [All correct]                             Fee ₹___   Down ₹___   (optional)
                                           First EMI [Next month][date]
                                           [Check this offer]
3 Cut picker                              4 Report card: option rows
Cut a little to make it fit                EMI 6 × ₹…    ₹… total  ✓ fits
 [x] Food      ₹6,000 → ₹4,500  ✎           Wait to 1 Jan ₹…        ✗ misses date
 [x] Shopping  ₹4,000 → ₹3,000  ✎           Pay now       ₹…        ✗ ₹… short
 [ ] Fun       ₹2,000                      then chart, risk line, confidence line, chips
 Still ₹2,300 short  /  ✓ Safe by 12 Jan
 [Use these]
5 "Can I afford?" sheet
 Amount ₹____   By [date, optional]   (+ EMI offer → sketch 2)   [Check]
```
Manual sheet entry point: **holding + is already the voice screen**, so the "long-press on +" option in LLD 24 §20 is taken. Proposed: a "Can I afford?" chip in Ask Penny's empty state (no permanent space on Home).

### Server
- `ai-converse/handler.ts` `PURPOSES` gains `afford_ask` and `afford_write`; `_shared/prompts/` gains `afford_ask.v1.ts`, `afford_write.v1.ts`, and `route.v2.ts` for payment strength; tests beside them.
- `afford_ask` is not counted but keeps the per-user rate limit (not the `BACKGROUND` set, which has none). `afford_write` counts once per request id through `fn_count_use`. No SQL migration expected.
- `fn_count_use` closes a request id after 10 minutes: a user who answers the asks slowly would get `RequestIdReused` on the writer. The phone must then fall back to the code-built report, or the server needs a longer window for these purposes (SQL migration).
- Deploy (Udit, from `server/`): `supabase functions deploy ai-converse --yes --project-ref snrkfyncxakbkgjfbxxy`. **P18's route schema change is still recorded as not deployed**; this command ships it too.
- Config publish: `docs/formats/config.md` § Publishing (raise `meta.configVersion`, sign `config/source/test.json`, copy to the site repo).

### Golden data (hackathon)
Found: `~/Downloads/hackerrank-orchestrate-september26/dataset/`. 25 sample rows: 5 depend on images (request_03, 16, 17, 19, 20) → 20 usable; 12 have request messages; 3 need spending changes (06, 11, 21); user_25 has FX. Nothing copied into the repo yet.
- Plan: a script outside the app reduces each user's rows to a small JSON (`FinancialState` + `AffordRequest` → the 7 expected outputs) under `tests/fixtures/affordability/hackathon/`; message facts are transcribed into the state by hand.
- The fixtures run with a **hackathon profile** of the config: no G2–G7 (the dataset only has `max_installment_months`), no stress test, no capture-rate residual, 90-day horizon, cushion = `minimum_balance_to_keep`, cut cap = `minimum_allowed_amount`.
- **Exact match on all seven fields is not promised.** The dataset expects recurring income and spending to be derived from ~2 years of raw events under unstated rules; the engine takes limits and 3-period averages. Cuts are per event there, per category here. Propose: decision rules (status, method, plan shape) asserted exactly; each amount or date mismatch listed with its cause, never fitted.

### LLD 24 against itself and against the code
1. **§12 contradicts §6 N19.** The laptop offer (6 × ₹7,825 on ₹45,000) is costed at 4.3%, with no fee and no GST. §6 applies a default fee ₹699 + GST and 18% GST on card interest: **real cost 6.9% (> 5% for wants, G3) and effective rate 26.7% a year (> 24%, G4)**. By the rules the offer is rejected and the answer is "wait until 1 Jan, which misses Christmas". Both worked examples (and Part B's end-to-end tests) depend on this. Even without GST on interest the cost is 6.2%.
2. N33 and the playbook propose goals and wishlist items that don't exist.
3. N7 counts only flex-1 limits as committed; `behaviour/Commitments.isFixed` also treats rent, bills, insurance, subscriptions and `recurring` rows as committed. With N7 as written, a Rent at flex 2 is spread daily instead of front-loaded. Propose: use `isFixed` (never more optimistic).
4. N0 calls the distress template "existing"; none was found.
5. §13 lists `:feature:afford`; fine (a new module, no new dependency).

### Risks
Real data is thinner than the design assumes (no cards, goals or cushion), so many answers will be grade B/C on a default cushion. The hackathon set may not validate the maths as closely as §14 expects; the property tests and §12 examples then carry that weight. Part A's spending model depends on limits and logged history, so a user with neither gets grade D.

### Questions for Udit (answer before Part A)
- **Q0 (blocker for B):** §12 vs §6 N19. (a) keep the rules, and the laptop example becomes "wait" (**not recommended:** §6 decided values stay, but then the flagship example is a no); (b) default fee and GST apply only to the *warning* and the shown total, not to G3/G4 unless the user or offer states a fee; (c) raise the wants limits (about 7% cost, 28% rate). Recommendation: **(b)**.
- **Q1 Room:** no schema change, goals and wishlist deferred (**recommended**), or schema 10 with both now?
- **Q2 Reuse:** `DebtSchedule`, `Commitments.isFixed`, `RecurringBills`, `KindPace` reused; new projector and cut optimiser (not `Forecaster` / `CutPlan`). OK?
- **Q3 UI:** sketches above OK? Manual sheet as a chip in Ask Penny's empty state, or a Home card?
- **Q4 Understanding:** payment-strength as a new slot type filled by the cloud route prompt (`route.v2`) first, local model later (**recommended**)? Or phone-side cue words only (no deploy, works offline, misses unusual phrasing)?
- **Q5 Hackathon:** OK to commit a trimmed copy of the 20 usable rows to the repo (competition data), with the partial-match plan above?
- **Q6:** Confirm items 3 and 4 above (use `isFixed`; write a new distress template).
- **Q7 Cards:** leave card dues and card float dormant in P19 (**recommended**), or add a card account type?

P19 Phase 0 recorded
P19 next part: A (after Udit's answers)

### P19 Phase 0 answers (Udit, 2026-12-11)
- Q0: option (b). The default fee and GST only feed the warning and the shown total. G3 and G4 apply them only when the user or the offer states a fee.
- Q1: no schema change (stays at 9). Goals and wishlist are deferred. Cushion and accepted methods go in `profile.metadata`.
- Q2 and Q6: reuse as proposed (`DebtSchedule`, `Commitments.isFixed`, `RecurringBills`, `KindPace`). New projector and cut optimiser. New distress template.
- Open, blocks Part A (N8) and Part E: the vault's LLD 24 is v1.1. The prompt cites v1.2 (AF26-AF28, §21, the budget-per-category worked case, AF-C12) and that text is not in the vault copy.

## P19 part A (2026-12-11): engine core, domain side

Built in `android/core/domain/.../affordability/`, pure Kotlin, `Long` minor units, injected `Clock`. Tests are in the matching test folder (about 55, all green). `ktlintCheck`, `detekt`, `:core:domain:test`, `tools/check_tokens.sh` and `scripts/check-no-sample-data.sh` pass.

| Node | File |
|---|---|
| §5 contracts (request, state, commitment, cash event, grade, assumption, need) | `AffordContracts.kt`, `AffordFacts.kt` (the raw input) |
| Config values, AF-C7 | `AffordRules.kt` (LLD defaults in bps and minor units, behind `AffordRulesSource`) |
| N7 commitments and dedup | `CommitmentSources.kt`: `DebtScheduleSource`, `BudgetCommittedSource` (via `Commitments.isFixed`), `CardDueSource`, `UserConfirmedSource` |
| N8 spending (AF-C12) | `SpendingModeler.kt`, `BudgetPlan` in `CommitmentSources.kt` |
| N9 income | `IncomeModeler.kt` |
| N10, N11 | `OpeningAndCushion.kt` |
| N5 | `StateBuilder.kt` (`dataVersion` = hash of the facts, no schema change) |
| N15, N16 | `CashProjector.kt` (`Horizon`, `Projection`) |
| N17 | `HeadroomSolver.kt` (safe today, earliest full date, schedule test, lowest point, EMI envelope) |

Tests: §12 example 1 (M(0) 4,800; t* 1 Jan; lowest 19,800 on 31 Dec; grade B) and example 2 (M(0) 86,800) match exactly. The schedule test equals a brute-force day-by-day check on 200 random schedules (seed 20261211). The properties hold, the AF-C12 rules are each named, and AF-E21, E22, E26-E28, E32-E35, E38, E39 are covered. State plus projection runs in under 30 ms for 2,000 entries.

### Not done in part A (open)
1. **Vault LLD 24 is v1.1.** The prompt cites v1.2 (AF26-AF28, §21, the budget-per-category worked case). The v1.2 text was not on this machine after a Drive re-check, so N8 follows the AF-C12 wording in the prompt. **The third worked case (still to spend ₹19,210; M(0) = 35,790; full now → zero on 27 Dec; 31 Jan low ₹57,290; earliest full date 1 Feb) has no test**: its inputs are not in the prompt.
2. **Adapters in `:core:data` are not written**: nothing yet fills `AffordFacts` from Room (accounts and anchors, budget limits and rollover, entries, debt schedules, settings). The domain is complete without them.
3. **Signed config `afford.*` is not wired** into `core/formats/Config.kt`. `AffordRules` holds the defaults and takes overrides, but no config reader sets them.
4. `NeedItem` production (N6 checks) is part C. `StateBuilder` returns an empty need list and the freshness facts.

### Deviations to confirm
- N8, a category with no limit: the LLD table says `3-period average × remaining share − spent so far`. I used `max(average − spent, 0)`, which is never more optimistic.
- N9: if the period's first day has passed and no salary is logged, no salary is counted (the LLD implies an event). It is never optimistic; it adds the `SALARY_NOT_RECEIVED` assumption.
- AF-E33 is followed: a debt with no due date is not deducted; it adds the `DEBT_NO_DATE` assumption.

P19 part A domain done

## P19 part A2 (2026-12-11): Room reader and `afford` config

- **Config:** `ConfigPayload.afford` (optional, lenient, like `behaviour`), `AffordConfig.from(payload)` and `ConfigAffordRules` in `:core:config`, provided as `AffordRulesSource`. Shares are read as basis points, months as tenths; a bad key keeps its own default; a `minDays` above `maxDays` keeps both defaults. Documented in `docs/formats/config.md` ("afford"). `AffordConfigTest` covers it. **No version bump needed** (an unknown section is skipped by older phones), but the section is not in the source files, so the defaults apply until you publish a config that has it.
- **Reader:** new port `AffordFactsReader` (domain) and `RoomAffordFactsReader` (`:core:data/affordability`), bound in `DataModule`. One read-only transaction fills `AffordFacts` from accounts and derived balances, the board's limits and spend (`boardLimits`), later periods' limits, the last three completed periods' spending, Debt schedules (`DebtStore`), the profile, and the saved cushion in `profile.metadata` under `afford.cushionMinor` (the write side comes with part F or H). `RoomAffordFactsReaderTest` (7 tests, Robolectric) covers it, including the engine running end to end on the read facts.
- Checks: `ktlintCheck`, `detekt`, `:core:domain:test`, `:core:config:test`, `:core:data:testDebugUnitTest`, `:app:compileDebugKotlin` (the Hilt graph), `:konsist:test`, `check_tokens.sh` and `check-no-sample-data.sh` pass.

### Still open after A2
- `pending` (To-review) is empty: To-review rows are ledger rows already in the balances, and open proposals are not parsed yet.
- `CategoryFact.kind` is set to LUMPY only from the lumpy template list. The behaviour engine's per-period kinds are not read.
- Cards (`AccountKind.CARD`) come from `is_liability`; nothing sets it today, so `CardDueSource` stays dormant (Q7).
- Capture samples use each account's last two anchor gaps; this is untested against real data, so check it in the phone test.
- The vault LLD 24 v1.2 text and the third worked case are still missing (see part A).

P19 part A2 done

## P19 part B (2026-12-12): options, guardrails, stress test, ranker, decision

Pure Kotlin in `:core:domain` `affordability/`: `EmiMath`, `EmiCosting` (guard view = stated facts only, shown view adds default fee and GST, per Q0 b), `OptionGenerator`, `Guardrails` (G2-G7; G1 is the schedule test), `StressTester` (S1 salary +3 days, S2 essentials +10%, run separately), `Ranker`, `AffordEngine.evaluate` / `evaluateBundle`, `ConfidenceGrader` via `Grade.from`. Config keys for guardrails and EMI are in `AffordConfig` and `docs/formats/config.md`. Tests: `EmiMathTest` (11), `AffordDecisionTest` (38), `AffordConfigTest` (+3).

Checks run: ktlintCheck, detekt, `:core:domain:test`, `:core:config:test`, `:core:data:testDebugUnitTest`, `:app:compileDebugKotlin`, `:konsist:test`, `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh`.

Open items and simplifications:
- Hackathon golden fixtures are NOT built: they need the dataset committed to the repo (Q5, waiting for Udit).
- CUTS is a hook only; the cut optimiser (AF-E47) is part C.
- A bundle is evaluated as the summed amount with the earliest deadline.
- Payments beyond the 365-day horizon are not checked.
- An emergency with nothing safe returns a least-harm option with status NOT_AFFORDABLE and no NOT_RECOMMENDED option.
- DEFAULT_FEE and ASSUMED_CARD_RATE are listed as assumptions but do not lower the grade (keeps the section 12 example at grade B).
- Q3, Q4, Q7 still unanswered.

P19 part B done

## P19 part C (2026-12-12): questions engine and cut optimiser

Pure Kotlin in `:core:domain` `affordability/`: `NeedChecks` (N6, wired into `StateBuilder`, so `FinancialState.needs` is filled), `FactSchemas` (§7.2), `VoiTester` + `MissingFacts` (§7.3), `Dialogue` + `DialoguePlanner` (N12, N22, N23-N26: `AskSpec`, `DialogueSession`, `DialogueStep`), `ConsistencyChecks` (§7.5), `RequestNormaliser` (N2) and `Tiers.isMicro` (N4 T0), `LoanTerms` (long loans as one offer; study break AF-E88; floating +1% AF-E89), `CutOptimiser` (N27; `AffordEngine.evaluate(..., cuts)`, `suggestCuts`, `cutOutcome`). New config keys in `AffordConfig` and `docs/formats/config.md` (`maxAsks`, `ask.voiRanges.*`, `cut.*`, `loan.*`). Tests: `AffordNeedsTest` (30), `CutOptimiserTest` (10), `AffordDialogueTest` (28), `AffordConfigTest` (+2). No Room, dependency, port or format change.

Checks run: ktlintCheck, detekt, `:core:domain:test`, `:core:config:test`, `:core:data:testDebugUnitTest`, `:app:compileDebugKotlin`, `:konsist:test`, `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh`.

Decisions taken where LLD 24 is silent or ambiguous (please confirm):
- **G3 does not apply to a long loan** (a car or education loan's interest is its purpose; G3 would reject every loan). G4 rate and G2 debt load still apply. A loan's own G5 cap follows the table; education has none.
- **A3, A4, A5 are rows of the facts card A2**, not three separate asks (one card, fewer taps). A6 and A7 stay single asks.
- **VOI guardrail comparison looks at the chosen option only**, so a fee that only changes an option nobody would pick is not asked.
- **Cuts apply as a monthly reduction to every budget period that starts on or before the target date** (the deadline, else today); the optimiser caps each at `cut.maxShare` of the period's expected amount and never produces `stop`. The picker may go past the cap.
- **With no offer and EMI accepted, the envelope ends the dialogue** (N25 step 5) instead of asking "is it needed now?".
- A loan with no stated preference accepts EMI only.
- `ASK_UNTRACKED` uses the biggest anchor gap; `ASK_IS_EMI` needs the amount to repeat once a month (not several times inside a month) and to be at least 5% of income.
- A fact with no VOI range (new commitment, card due day, repeating payment) is asked whenever its need is raised.

Open items:
- Adapter gap: `IncomeFacts.salaryDayDrifted` and the "salary arrives on a different day twice running" check are not filled by `RoomAffordFactsReader`, so `CONFIRM_SALARY_DAY` never fires on a phone yet.
- A loan's default fee (`loan.defaultFeeShare`) is read but unused until the writer shows costs of loans (part G).
- The consistency asks return `Inconsistency` values; wording and the likely-fix option come with the ask composer (part E/F).
- A1 (amount) is `DialoguePlanner.amountAsk`; the language side of N1/N2 (words to amounts and dates) is the harness's.
- Hackathon golden fixtures still wait for Q5 (dataset in the repo). Q3, Q4, Q7 unanswered.

P19 part C done
P19 next part: D

## P19 part D (2026-12-12): insights, layered report, tools, playbook, routing

`:core:domain` `affordability/`: `InsightBuilder` (N29: waterfall, binding day, what-would-change-it, month-by-month balances, comparison rows, habit levers from the ledger only, past-outcome hook, cushion impact, over-pace) and `ReportBuilder` (N30: layered report with template keys `tmpl.afford.<key>`). `:core:actions`: five reads (`afford_check`, `afford_scenario`, `emi_envelope`, `offer_check`, `cut_plan`) on `AffordRunner`. `:core:ai`: tool cards and argument binding, `AffordRouting` (T0 to `can_i_spend`, T1/T2 to `afford_purchase`), `PaymentHints` (N1), `AffordPreflight` (N0), `AffordReply` (template-only answer, zero model calls), `AffordTrace` (§15). 111 template keys x 3 languages in `test.json`, `prod.json` and `bundled.json`; playbook `afford_purchase` in `test.json`. Tests: `AffordInsightTest` (21), `AffordToolsTest` (privacy canaries, §12 examples in en/hinglish/hi, trace), `AffordRoutingTest` (routing table, golden payment strength in en/hinglish/hi, preflight), `AffordTemplatesShippedTest`.

Checks run: ktlintCheck, detekt, `test`, `:app:compileDebugKotlin`, `:konsist:test`, `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh`. `ChatSessionsTest` failed once in a full run and passed on the re-run (looks flaky, unrelated).

Decisions (please confirm):
- `mayPropose` is empty and `agent.mode` is `explain`: the prompt asked for set_budget/create_goal/add_wishlist/create_debt, but the validator allows only set_budget and copy_budgets_from_last_month, and only in `investigate`. Proposal writes arrive in part G.
- `extraTools` empty and `maxExtraSteps` 0 (tool-card context budget).
- Five names appended to the frozen `action-names.txt` (append-only, "Adding is fine"); count 54 to 59 in the README. Flag for Udit.
- A locked app reuses the existing `Stop.AppLocked` path.
- Distress: new `tmpl.afford.distress`, no phone number until a verified helpline is supplied.
- N1 is phone-side only; no server or `SegmentFields.Question` change (see `docs/prompts/P19-part-D-server-note.md`; nothing deployed).
- Signed `bundled.json` config copies were not re-signed (needs Udit's key).

Open items: `salaryDayDrifted` still not filled by the Room reader; hackathon golden fixtures wait on Q5; Q3, Q4, Q7 unanswered; LLD v1.2 text missing on this machine.

P19 part D done
P19 next part: E

## P19 part E (2026-12-12): Penny voice and response pipeline (LLD 24 §21, built as the P19 prompt wrote it)

Note: LLD 24 v1.3 says LLD 25 (P20) supersedes the pipeline mechanics (answer brief, `compose`, guards v2) and that P20 is built first. Udit chose to build part E as written; P20 will replace or reuse these pieces. The voice, mood signals, session thread, shapes, readability rules, tone, exemplars and quality measures stay in force there.

`:core:ai` `response/`: `Shape` and `Mood` (§21.5, §21.7), `ShapeSelector` (playbook to shape table, mood overrides, one choice per question), `AnswerBrief` (frozen format v1, [answer-brief.md](formats/answer-brief.md)), `BriefBuilder` and `FindingMeanings` (plain meanings from LLD 23 findings, no new maths), `SessionThread` (C12, masked, sensitive statements never kept, folds to 400 tokens), `StyleLint` (§21.8, with `fix`), `SentenceRepair` and `Guards` (number, claim, advice, verdict; regenerate once under the same request id, else drop; verdict failure or over 30% dropped gives the template), `ShapeRenderer` (template of every shape in en, hinglish, hi), `ExemplarLibrary`, `VoiceSettings` (config `voice`), `ResponsePipeline`, `ResponseVoice` and `PipelineVoice`. `:core:aicloud`: `CloudComposer` (purpose `compose`) and `ComposingExplainer` (replaces `CloudExplainer` in DI; the old class stays for older servers). `AgentLoop` runs every answer through `ResponseVoice` (per-answer and per-section). Playbook format: `answer.shape` (replaces `maxWords`, which still loads). `ConfigPayload.voice` added. Server: `compose.v1` prompt, relay and handler (see [P19-part-E-server-note.md](prompts/P19-part-E-server-note.md); NOT deployed). Chat: `AnswerMarkdown.kt` renders bold lead and labels, italic basis line, bullets and headings with weight and slant only.

Tests: `ResponsePipelineTest`, `VoiceRulesTest`, `VoiceWiringTest`, `StyleRubricTest` (80 golden English answers, results in `tests/style/rubric-en.json`), `ComposingExplainerTest` (privacy canaries on the compose body), `AnswerMarkdownTest`, `ChatAnswerShapeScreenshotTest` (five themes), Deno `relay_test.ts` (+2, 117 pass). Checks run: ktlintCheck, detekt, `test`, `:app:compileDebugKotlin`, `:konsist:test`, `:feature:chat:verifyRoborazziDebug`, `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh`, `deno task check` and the Deno tests. `ChatSessionsTest` and `ChatMemoryTest` fail now and then in a full parallel run and pass alone (timing, not part E).

Decisions and honest limits (please confirm):
- **Compose is wired for workflow explanations and the loop's final answer.** Workflow explanations call `compose`. The loop's model-written answer still comes from its own `agent_turn` call; `PipelineVoice` then mends it (bold lead, filler, banned phrases) and renders a template answer as its shape. No model call is added there. So `explain` is gone from the phone, but the full brief-to-compose path for loop answers (and affordability's N29 brief) is part G.
- **The style rubric scorer is deterministic code on code-written golden answers**, so it proves the template and lint bar, not model tone. The offline reviewer-model run is still to do; it reads the same recorded briefs.
- **Pixel review:** the VERDICT answer was looked at in midnight and parchment (all five themes are recorded). One difference is left: wrapped bullet lines are not indented under the bullet, because a hanging indent needs a literal text unit (token rule). Colours and sizes are the theme's.
- `base.ts` in `config-publish` had been stale since part D (the config test failed on it); regenerated here. It needs the deploy as well.
- Server must be deployed before the app version with part E ships.

Still to write (the team, never invented): Hinglish and Hindi exemplars for all 8 shapes (16), English exemplars for `plan` and `comparison`. Listed by `ExemplarLibrary.missing()`.

Open items carried over: `salaryDayDrifted` not filled by the Room reader; hackathon golden fixtures wait on Q5; Q3, Q4 unanswered.

P19 part E done
P19 next part: F


## P19 part F (2026-12-12): asks in the chat (LLD 24 §7.4–§7.7, N12–N14, N22–N27)

Udit approved the UI sketches (Q3) and the new server purpose `afford_ask`.

Built. `:core:domain` `affordability/`: `AskCards` (plans per ask, typed answers), `AskValidator` (§7.4 rules), `AskTemplates` (en, hi-Latn, hi), `CaseUpdates` (`AffordCase`, `FactOverrides`, case re-run after every answer, EMI offer consistency checks). `:core:ai` `afford/`: `AskComposer` and `AskWire`, `AskSheet(s)` (facts card, offer form, cut picker with live re-run line, method and multi-select), `AffordReplies`, `AffordDialogue` (next, resolve, skip, reask), `FactProposals` (Save cards). `PlaybookRunner` stops at an ask and resumes under the same request id (no new use); `AskResolver` reads "both", "all" and typed amount, date, percent. `:core:aicloud`: `CloudAskComposer` (purpose `afford_ask`, blocks the send if any `₹` or 3+ digit run is present). `:core:actions`: `AffordQuery.case`. `:feature:chat`: `AskSheetView`. Server: purpose `afford_ask` (see [P19-part-F-server-note.md](prompts/P19-part-F-server-note.md); NOT deployed).

Tests: `AffordAskTest` (18), `AffordDialogueTest`, `AffordFlowTest` (real runner and tools, bike question with fake model: 0 model calls for the answer), `CloudAskComposerTest` (3), Deno relay test (+1), `ChatAskSheetScreenshotTest` (4 sheets × 5 themes). Checks run: ktlintCheck, detekt, `test`, `:app:compileDebugKotlin`, `:konsist:test`, `:feature:chat:verifyRoborazziDebug`, `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh`, `deno task check`, Deno tests.

Pixel review (20 shots, five themes):
| Shot | Looked at | Differences |
|---|---|---|
| facts card | midnight | none |
| EMI offer form | parchment | none |
| cut picker | royal | none |
| method ask | daylight | none |
| the other 16 | recorded only | not yet looked at (incl. the disabled "Done" style) |

Honest limits (please confirm):
- A1 (the amount) still uses the playbook's existing slot ask, not the composer.
- A new balance is a chip "Update my balances" that opens Accounts, not a review row (no proposal type for an anchor).
- The card due day is not saved (cards are dormant, Q7). Goal and wishlist proposals are not built (no tables). The "can wait" Wishlist step just shows the report.
- Dates are typed (ISO or d-M-y); no date picker, since a new component needs approval.
- The resume path through `GroupedQuestions` is covered at `PlaybookRunner` and `AffordDialogue.resolve` level, not by a full Harness test.
- Hindi and Hinglish ask templates were written by me; the team should review them.
- Ask templates are domain code, so `bundled.json` and the config are unchanged; configs were not re-signed.

Awaiting Udit: deploy `ai-converse` (and `config-publish` from part E) before shipping; exemplars; Q4, Q5, Q7.

P19 part F done
P19 next part: G

## P19 part G (2026-12-12): writer, Tell me more, report card, proposals, follow-ups (LLD 24 N28–N35)

No server change in this part: the writer uses purpose `compose` (part E) and "Tell me more" uses `agent_turn`; nothing new to deploy. The deploys still waiting for Udit are `ai-converse` (parts E and F) and `config-publish` (part E).

Built. `:core:ai` `afford/`: `AffordBrief` (the layered report's own sentences, with their references, become the VERDICT brief: lead, why, every option, risk, what changes it, basis line only when the grade is not A; HEADS_UP prefix when the stress test fails or the balance is already under the cushion; TOUGH_MOMENT for an emergency), `AffordWriter` (the part E pipeline with the guards: number, claim, advice, StyleLint, sentence repair, plus the new `AffordWordingGuard` ("you should buy" and the like) and `AffordVerdictGuard` (no other way to pay named as the pick; no "affordable" on a no); the model call reuses the question's request id), `AffordChart` (the LLD 23 forecast line: month-end balance of the chosen way to pay, the cushion as the limit line, a marker at each payment; made and drawn on the phone), `AffordSession` and `AffordFollowUps` (the open case, kept six messages in `ConversationState`; follow-ups read on the phone). `AffordReply.parts` exposes the report's sections so the brief and the phone's own answer come from the same sentences. `PlaybookRunner`: after the report the written answer replaces the draft; offline, locked, out of allowance, a failed verdict sentence or too much dropped leaves the phone's own layered report as the answer (AF-C5); `affordStep` holds the dialogue, the case and the writer; "Tell me more" is the same playbook with two read-only turns (`query_ledger`, `category_trend`, `diagnose_spending`, `budget_pace`), no asks, no proposals, and the verdict locked from the case. `Harness`: `affordFollowUp` ("what if ₹40k?", "show without cuts", "I took the EMI", "tell me more") with the case's own request id, so there is no new use. `FactProposals.tookEmi`: the Debt form pre-filled (monthly payment, EMIs left, due day). `AgentPrivacy.maskNames`: names only, so the engine's own sentence "if your salary comes 3 days late" is not mistaken for an amount by the income cue masker. `:core:actions` `AffordRunner`: one-entry cache (AF-E70) keyed on the facts, request, cuts and habits.

Tests: `AffordWriterTest` (18): AF-E63 offline report after a draft, brief is VERDICT with no money, composed answer replaces the draft and keeps chart and chips, AF-E66 opposite lead falls back, "should buy" and an invented number are dropped while the rest of the composed answer stays, one request id, AF-E70 cache, "Numbers updated", Tell me more read-only, chip hidden by the gate, §12 examples 1 and 3 (waterfall, full date, every option, risk line, over-pace category in the why), AF-E68 follow-ups, I took the EMI. `ChatAffordReportScreenshotTest` (5 themes). Checks run: ktlintCheck, detekt, `test`, `:app:compileDebugKotlin`, `:konsist:test`, `:feature:chat:verifyRoborazziDebug`, `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh`.

Pixel review (report card: written verdict, forecast chart with cushion line and payment markers, three chips):
| Shot | Looked at | Differences |
|---|---|---|
| midnight, parchment, lilac | yes | none; the chart's future line is dashed by the forecast variant's design, markers show as dots with their labels under the axis |
| daylight, royal | recorded only | not yet looked at |

Honest limits (please confirm):
- **No new UI component.** The report card is the existing chat answer with the existing forecast chart and chips. The "option table" is the bulleted option lines, not a table.
- **Tell me more uses the `workflows` feature key** (free for all now), not a Pro/Max key. A dedicated key needs a config change and a re-sign: `AffordFollowUps.TELL_MORE_FEATURE` is the one place to change. Goal progress is not among its tools (there is no read tool for it); the others in the prompt are.
- **Follow-ups read on the phone:** an amount ("what if ₹40k?", the old offers are dropped), "show without cuts", "I took the EMI" (only when the chosen way to pay is an EMI offer), "tell me more". "What if I wait till …", "show with my bonus", "show with cushion off" and "Add rent's date" are chips that go through the normal path as new questions (a new use), because they need case fields that do not exist yet.
- **Proposals:** limit changes from cuts and the Debt row for "I took the EMI" exist. The wishlist reminder and the goal from cuts are not built (no tables, Q1). "Wait" shows the report only.
- **Harness-level follow-up path is covered by unit tests of its parts** (`AffordFollowUps.parse`, the runner with the case, `tookEmi`, the cache) but there is no full `Harness` test through `GroupedQuestions.answer`; the follow-up has been read against the code, not run on a phone.
- **Style rubric:** the §21.13 scorer is deterministic code on code-written text. No separate affordability golden set was added; the ≥ 4/5 bar for model-written affordability answers needs the offline reviewer-model run on recorded briefs.
- **Category and habit names** reach the brief as the user wrote them, after `maskNames` (the user's name, people met in the chat, account words, relations). A category named after a person that the chat has not met stays as written; the explain path (part E) works the same way.
- The cache is per `AffordRunner` instance; the first run after a data change is worked out in full.

Open items carried over: `salaryDayDrifted` not filled by the Room reader; hackathon golden fixtures wait on Q5; Q4 and Q7 unanswered; Hindi/Hinglish ask templates (part F) and exemplars (part E) still need the team.

P19 part G done
P19 next part: H

Decisions (Udit, 12 Dec 2026, after part G): Q4 OK (payment hints stay phone-side for now; the cloud understand prompt can carry them later). Q7 OK (the playbook-to-shape mapping and the `compose` rollout as built; old app versions keep `explain`). Udit acknowledged the open list: deploy `ai-converse` and `config-publish`, write the exemplars, team review of the Hindi/Hinglish ask templates. Those stay Udit's to do; nothing was deployed by Claude.

## P19 part H: manual sheet, advice log, metrics, silent mode (12 Dec 2026)

Built (LLD 24 AF16, AF17, N35, §15, §16):
- **"Can I afford?" sheet (AF17).** A "Can I afford it?" chip in the composer's suggestion row (Q3 entry point: Ask Penny's empty state; long-press on + is voice). The sheet is amount, by when (optional) and an "I have an EMI offer" toggle (months, monthly), then Check. `ManualAfford` (domain) turns the form into the same `AffordCase` the chat builds; `ChipAction.CheckAfford` runs it through `Harness.affordManual` → `GroupedQuestions` with `QuestionTask.manual`: the playbook runs with mode none (no model, no writer), asks use the fixed templates (`AffordDialogue.next(offline = true)`), no gate check and no use counted. The report card is the same one as in chat.
- **Advice log + outcome (N35).** `AffordAdviceLog` (core:actions) writes each answer into the existing `penny_advice` table (no schema change; id `afford:<requestId>`, one per question, `periodId` null so the period pass leaves it alone). `link()` runs after every chat end / app resume via `MemoryWork.kick`, and before each new answer: the first expense of the same category (when known), within ±5% of the amount, from the check day up to 45 days, gives "Bought on …, N days after the check, as advised / earlier than advised"; 45 days with none gives "Not bought within 45 days". The newest outcome feeds `InsightBuilder` as `PastOutcome`, so the report says "last time you waited, you bought it N days later". Code decides, never a model.
- **Metrics (internal, anonymous counts via `AgentMetrics`).** `afford.verdict.<status>`, `afford.grade.<a-d>`, `afford.ask_skipped` (VOI), `ask.<id>` (asks shown), `afford.writer_dropped`, `afford.followup`, `afford.plan_accepted`, `afford.manual`, `afford.outcome.as_advised|earlier|never`, `afford.evaluate_ms` (injected clock).
- **Silent mode (AF16).** `AffordSilent.check(request, language)` → `SilentVerdict(status, method, earliestFullDate, line)`; the request runs with `Mode.SILENT`, the planner returns the report (never an ask), no cloud. No UI, as the prompt says.

Tests: `ManualAffordTest` (6), `AffordPartHTest` (16: sheet run with zero model calls and no composer, silent mode and planner, logged once, ±5% edge, 45-day edge, category, income/transfer/excluded ignored, purchase before the check, no re-link, runner evaluate time). `ChatAffordSheetScreenshotTest` (5 themes; looked at midnight, parchment, lilac, no differences). Checks run: ktlintCheck, detekt, `test`, `:app:compileDebugKotlin`, `:konsist:test`, `:feature:chat:verifyRoborazziDebug`, `tools/check_tokens.sh`, `scripts/check-no-sample-data.sh`. No server change, no deploy.

Honest limits (please confirm):
- **No `:feature:afford` module** (YAGNI): the sheet lives in `:feature:chat`.
- **Typed date, no date picker** (a picker is a new component). The hint shows the format; "12-1" means this year, or next if that day has passed.
- **No full Harness test of the sheet.** "Free with 0 uses / offline" is proven for the playbook run (zero model calls, fixed asks) and read in code for the gate bypass in `GroupedQuestions` (`open`, `modelLane`, `phoneOnly`); it has not been run on a phone.
- **Outcome matching is by amount and category only.** An EMI purchase will not match (the instalment is not the price); a purchase with no category matches any category.
- **The sheet cannot name an item or category**, so manual checks match on amount alone.
- **Metrics have a sink but no screen**: they are read the way the other `AgentMetrics` counts are.
- The silent API has no caller yet (checkout warning is later).

P19 part H done
P19 next part: I

## Charan's home redesign (19 Dec 2026, branch `Penny-Pulse-Home-Redesign`)

Charan (PO) asked for 17 changes in `changes suggested by charan/`; Udit's answers on 19 Dec: Qwen2.5-0.5B-Instruct through MediaPipe
LLM Inference (new dependency approved), hosted on R2; forecast and "moving too fast" stay below Charan's sections; mascot lilac on dark
themes, peach on light; mascot body about 52 dp.

Built:
- **Bottom bar**: Budget, Records, Home, Categories, Analysis. The + is gone, Categories is a tab (no back arrow there). The hold-to-speak
  screen from the + is removed with it.
- **Home**: hero (or No budget), then the note box, then "Logged today", then catch-up, forecast / countdown, moving too fast. The streak
  nudge and the "no expenses yet" card are gone (Logged today covers both).
- **Note box** (`HomeLog.kt`): "Today, h:mm" and a Text / Voice switch on top (the switch only when both models are on the phone), the
  note or the mic in the middle, the tick at the bottom. Shown only when a model is ready or can be downloaded; a model in the plan but not
  on the phone shows a Download row with size, progress or "free up N MB". Text needs the text model; Voice needs the voice model. With
  voice and no text model, the words go to the existing review form.
- **Tick**: `NoteReader` reads each line on the phone (`LocalNoteReader`: prepare → local understand → check → route, nothing leaves the
  phone). Complete lines are logged through `LogTransactionAction`; a line missing an amount, a category or an account stays in the note
  with a hint. Toast "Logged N entries" with Undo (deletes them and puts the lines back).
- **Logged today**: a table, type, description, cost filling the visible width (description ellipsised), then category, account, date &
  time and remove, scrolling sideways. Description and cost edit in place; category and account open the shared `PickListDialog` (never a
  dropdown) with "New category" / "Add an account" (the shell's dialogs; the new one lands on that row); date & time open
  `DateTimeDialog` (month calendar, then an analog clock, hours then minutes in 5s). Remove asks first. Type can't change (TxnEdit can't).
  With no text model, a + under the empty table opens the add form.
- **Primary account** (item 12): a switch in the account dialog ("Entries that don't name an account go here"), "Primary · N logged here" in
  the list. Uses the existing `is_default` column and `account_one_default` index: no schema change, no new port method (the flag rides on
  `AccountDraft.primary`). Making another primary clears the old one in the same transaction; archiving clears it. The first account is
  offered as primary. The note reader and the chat (`PhoneContext` now passes `isDefault`) use it when no account is said; the add form
  starts new expenses and income on it (this changes P7's "no account preselected"; transfers still pick both sides).
- **Mascot** (`PennyMascot.kt`): a Compose port of Charan's buddy (idle sway, happy, spend, sad, delulu, poke; coins, sparks, hearts,
  tears, sign), 52 dp body, lilac / peach. `MascotViewModel` reacts to new entries today (income → happy; ≥ ₹2,000 or ₹1,500 past today's
  amount → delulu; past today's amount → sad; else spend) and droops while today is over. Tap pokes, then opens the chat as before. Reduce
  motion shows still poses.
- **Text model** (items 4, 5, 8, 9): `models.text` manifest (`TextModelManifest`, https only, sha-256, size, device bar), its own download
  job and notification (`TextDownloadWorker`, Wi-Fi only, resumable, hash checked) into `noBackupFilesDir/models/text`, then the existing
  `LocalModelInstaller` (load, 20-sentence self-test, promote). `MediaPipeRuntime` loads it; `LlmModel` lets the rules answer first and asks
  the model only what the rules are unsure of (category, intent, direction, account), one prompt per line; a reply that doesn't parse
  keeps the rules' answer. Model host limit raised to 8 s for the LLM. Gate: `slm_logging` (free for now).
- `AddScreen` pickers now use `PickListDialog` (same look).

Tests: `LlmModelTest` (4), `LocalModelsTest` (3), `AccountRepositoryTest.primaryAccountMovesAndArchivingClearsIt`, Home UI tests updated
for the new layout, `HomeScreenshotTest` `home-note` and `home-note-download` (looked at: midnight), `PennyMascotScreenshotTest`
(midnight, daylight; looked at). Checks run: ktlintCheck, detekt, unit tests of every module touched, `tools/check_tokens.sh`,
`scripts/check-no-sample-data.sh`, `:app:assembleInternal`. Full `test` once: `ChatMemoryTest` failed under load and passed twice alone.

Not done / open:
- **The model file is not on R2 yet** and `models.text` is not in the config, so no one is offered the text model until both are done.
  The file: `litert-community/Qwen2.5-0.5B-Instruct`, `Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task`, 546,660,344 bytes,
  sha-256 `e608953f169aeb1bd7b9155fec2559825e08453fc209b84eda3a781ed0452fd2` (Apache-2.0). Upload needs Udit's go-ahead and R2 access.
- **Not run on a phone**: the MediaPipe load, speed and the self-test with Qwen are untested. The APK grew from 29.5 MB to 56 MB
  (MediaPipe's native library, 26.6 MB).
- No screenshots for other themes of the new Home sections, and no pixel review against a rendered target (Charan's HTML is a wireframe).
- Transfers can't be written in the note (they need two accounts); such a line stays in the note.
- Vault notes (LLD for Home, THEME, the + / hold rule in "Step 9 hold + records") need updating to match.

- **Text model hosted (19 Dec 2026).** `pennypulse-models/text/1/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task` (546,660,344 B, sha256 `e608953f169aeb1bd7b9155fec2559825e08453fc209b84eda3a781ed0452fd2`), uploaded with a single S3 PUT (an R2 key scoped to the bucket, 24 h). Checked from the public `r2.dev` address: full download hashes identically, Range returns 206 with `Content-Range`. Local copy: `Penny Pulse/text-model-v1/` (outside the repo). `config/source/test.json` now carries `models.text` (minAppVersion 5, minSdk 26, minRamMb 3000, spaceFactor 2); `prod.json` has none. `base.ts` regenerated + `deno fmt`; `ConfigSourceFilesTest.theTextManifestInTestParsesAndProdHasNone` added. Green: `:core:formats` ktlintCheck + test (11), server `config_test.ts` (18). **Published 19 Dec 2026:** test config v12 (live v11 + `models.text` only, signed `dev-1`, verified OK) pushed to `penny-pulse-site` as commit `36371da`; `https://pennypulse.co.in/config/v1/test.json` serves v12. The `config_release` table has no row for v12 (signed locally, not through `config-publish`); the deployed `config-publish` still bundles the old `base.ts`, so redeploy it before the next server publish or `models.text` drops out. Still to do: move the bucket to a custom domain before launch.

- **Text model: why it never showed, and fixes (21 Dec 2026).**
  - Test config v12 was published indented (354,834 B), over the app's 256 KB limit, so phones rejected it (`config_too_large`). v13 (compact, 227,382 B, commit `741916e` in `penny-pulse-site`) replaced it; Udit's phone logged `config applied v=13` and Home offered the text model. **Always sign compact JSON and check the size before publishing.**
  - Opening the app checks the config again after 60 minutes (`isStaleOnOpen`); the background check stays 6-hourly.
  - A slow (MARGINAL) model with every amount right now reads notes (`InstalledModel.readsNotes`, `LocalPath.readsNotes`). Before, Home would have offered Download again after a full download. The chat still prefers the cloud for a slow model.
  - "Use mobile data" on the row waiting for Wi-Fi (Udit's request): `TextModelController.download(mobileData)`. The download job stops early if the same file is already installed.
  - Tests: `theNoteBoxTakesASlowModelButNeverOneThatGetsMoneyWrong`, `aTextModelWaitingForWifiCanUseMobileDataInstead`, screenshot `home-note-waiting`. Not yet proven on a phone: the full download, Qwen loading, its speed and self-test.

- **Qwen runs on Udit's POCO X5 Pro (22 Dec 2026, build 4).** It could not load in any earlier build. Two causes, both invisible to unit tests:
  - R8 renamed and removed MediaPipe's option classes (its AAR has no consumer rules). Keep rules added in `app/proguard-rules.pro`, plus `-dontwarn` for the unused image package.
  - The installer stored the file as `.bin`; MediaPipe recognises a bundle only by the `.task` ending. `AndroidModelStorage` now uses `.task`.
  - `MediaPipeRuntime` logs why a load failed (tag `PennyTextModel`, path removed) and catches `LinkageError`. Answers use topK 1 and temperature 0 (the default sampled at 0.8).
  - Seen on the phone: load about 2 s, about 0.9 s a line, about 1 GB of memory while loaded; Text/Voice switch shown; a line with no amount is refused and nothing logged. The model was copied over adb and loaded from Settings, so the in-app download to 100% is still unproven, as is logging a real line.

### 22 Dec 2026: note box for everyone, forecast and "Moving too fast" on Analysis

- **Note box always types.** No model needed. Order: phone rules (names, own history, kinds of things) -> Penny cloud (purpose `log`, masked; needs
  sign-in, the one-time notice and `cloud_allowance`) -> Qwen when installed, marked "Check the category". `PennyNoteReader`, `LogLine`.
- **Fixed:** description is the person's own words (was the category name); an account name no longer picks a category ("noodles 125 hdfc" went to
  "HDFC Bank EMI"), while "hdfc emi 8500" still does; the longest category name wins ("outside food" before "Food"); fast typing no longer
  jumbles letters (the field shows text at once and ignores late echoes).
- **Description and cost look like fields** (filled box, pencil) and save on Done or when leaving them.
- **Similar entries are flagged** (`SaveReview` in `log_transaction`): same amount and category, same day or later, however logged. Shown on the row, in
  the toast and under Records -> To review. The forecast leaves flagged rows out (DS-09) and its card says how many.
- **Analysis, running period only:** month-end forecast graph for everything or one category (`spend_forecast`, the chat's own numbers; drag to read a
  day), and "Moving too fast" as a race along the month (`SpendSpeed`). Both are gone from Home.
- **Mascot everywhere** (`PennyMark`); the old orb, its shader and image are deleted.
- **Qwen2.5-0.5B measured** on 30 everyday lines: 9 right with the best prompt. A last resort only.
- **Server, NOT deployed:** `log.v2` prompt. v1 answered "none" for 4 of 10 ordinary lines (gym, laundry, passport photo, temple donation); v2 gave all 10 a
  category. Needs a redeploy of `ai-converse`.
- **Before launch:** `prod.json` features have no `cloud_allowance`; add it or the cloud stays off for everyone.
- Phone build 5, checked on Udit's phone and the emulator. Nothing committed.

### 25 Dec 2026: daily notes that log themselves, bank message logging, sign-in kept (owner request)

Branch `Penny-Pulse-Message-Reader`, from `Penny-Pulse-Home-Redesign`.

**Changed decisions (owner's words win over the vault; the vault is not edited yet).**
- PP-D15 (nothing reaches Records before a confirm): note lines and bank messages now log straight away. What needs a look sits under To review.
- PP-D61 (bank SMS read by templates only, never a model or the server): templates first, then the phone model, then Penny cloud with account
  numbers, balances and names hidden. The consent dialog says so.

**Sign-in forgotten on every app close.** A lost refresh reply left the phone with a used token. Fixed in the app, and migration
`refresh_token_reuse_grace` plus `ai-converse` with `log.v2` were **deployed to production on 25 Dec** (owner approved).

**Daily notes.** A note per day, 60 days back, saved as typed and logged 3 s after typing stops. Each line stays tied to its record, so editing
a line edits that record and erasing it removes it (Undo offered). Unclear lines ask in a window. Note icon on the record; end-of-day review on
the first open after "Remind me at"; "+" for an empty manual entry; a locked state when there is neither a model nor a subscription.
"Logged today" is gone from Home.

**Bank messages** (Settings -> Penny AI -> "Log from bank messages"; feature key `sms_reader`, free now).
- `BankSmsParser` in `:core:domain` drops anything that is not money moving (phone-number senders, OTPs, requests, offers, due, failed, future).
- `LogBankSms` picks the account (last digits, bank name, else primary) and the category (the payee's last one, else "Other", created if missing).
  The entry shows in To review until the same category has been agreed twice for that payee. The reference makes a re-read harmless.
- A message and a typed entry for the same amount and day are flagged as a possible duplicate.
- `SmsReceiver` -> `SmsWorker`, plus a catch-up when the app opens. Only messages that arrive after the setting is turned on.
- New ports: `NoteCloudAccess`, `SmsLedger`, `SmsLogging`. `NoteReader` signature changed. Room is at version 10.
- **SMS permissions are in the debug and internal manifests only.** The store build has none until Google approves the
  "SMS-based money management" exception.

**Checked.** ktlintCheck, detekt, test, the three APK builds, no-debug-entitlements, token and sample-data scripts. Emulator: the setting, the
consent and permission prompts, and three made-up messages logged with the app in the foreground task, in the background and not running. The
emulator has no model or sign-in, so the model requirement was bypassed in that one throwaway build (not committed).

**Not done / open.**
- `verifyRoborazziDebug` fails in `feature:accounts` (3) and `feature:categories`: references from before the "Primary account" switch and before
  Categories became a tab. Re-record on the previous branch's terms.
- Not run on a phone, and no real bank message has been read. MIUI may need "Service SMS" and Autostart allowed; a sideloaded APK may need
  "Allow restricted settings".
- A message neither the templates nor a model can read is not logged and is not shown.
- Test build: `Phone builds/Message-reader/PennyPulse-Message-reader-internal.apk` (outside the repo).
