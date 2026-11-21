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

P13 next part: B (needs from Udit: the ICA host for ICA_ENDPOINT, the Haiku model id, ICA_API_KEY set as a Supabase secret by Udit, and OK to deploy)

