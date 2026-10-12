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
| P5 | Records, Home, hardening | 🟠 implemented; **not compiled or run** — the session container could not reach Google Maven (`dl.google.com`), so no Android module could build. Pure-Kotlin domain verified (211 tests, 0 failures) | — | 2026-10-12 |

Legend: ⬜ not started · 🟡 in progress · 🟠 blocked · ✅ done and verified

---

## 2. Requirement coverage

Tick an ID only when a test or a screenshot proves it. Source: `specs.md`.

| Group | IDs | Done | Notes |
|---|---|---|---|
| Cross-cutting | S-G-1 … S-G-11 | 5 / 11 | Done: S-G-1 (`MoneyFormatterTest`), S-G-3 (`Bucket`), S-G-8 (`onlyOneDailyNotificationPerLocalDateIsAllowed`), S-G-11 (`tools/check_tokens.sh` in CI), S-G-5 schema half (`accountHasNoBalanceColumnBecauseBalanceIsDerived`; `derivedBalance` itself lands in P3). Rule layer only, UI pending: S-G-4, S-G-6, S-G-7, S-G-9, S-G-10 |
| Onboarding & lock | S-ON-1 … S-ON-10 | 8 / 10 | Done: S-ON-1 (`OnboardingUiTest.welcomeOffersStartFreshAndRestoreAndNothingElse`), -2/-3 (`OnboardingViewModelTest`), -4 (`OnboardingUiTest.stepThreeShowsTheComputedRows…` + golden `onboarding-3`), -5 (`OnboardingRepositoryTest.aFailureAnywhereRollsBackEveryRow`, `nothingIsWrittenBeforeCreateMyBudget`), -7 (`OnboardingPlannerTest`), -8 (`AppLockTest`, `AppLockRepositoryTest`, emulator run), -10 (goldens `welcome`, `lock*`, `set-pin`, `lock-settings*`). Partial: S-ON-6 (the `Created` event carries the first category; the + page is P4), S-ON-9 (`ReplayGuard`, `ReplayGuardSheet`, `ReplayOnboardingGate`, `OnboardingRepositoryTest.aReplayOnASurvivingProfile…` done; the Settings entry is P3) |
| Categories | S-CA-1 … S-CA-13 | 12 / 13 | Done: -1/-2/-3 (`CategoriesUiTest`, `CategoryOrderingTest`), -5/-6/-7 (`CategoriesViewModelTest`, `CategoryRepositoryTest`), -8, -9 (`CategoryRepositoryTest.mergeSums…`), -10, -11, -12/12b/12c (`IconCatalogRepositoryTest`, colour stored from `colour_swatch`), -13 (`CategoriesUiTest.whenEveryCategoryIsArchived…`). Partial: S-CA-4 (create works from this page; the + page picker and Budgets entry points are P4) |
| Settings | S-SE-1 … S-SE-10 | 9 / 10 locally | Profile/reminder/quiet-hours/theme, salary transaction, shortcuts/replay/lock, JSON/CSV, typed deletion, dropped flags/sign-out proved by repository/UI tests and goldens. S-SE-7 implemented; live Google authorization/upload pending |
| Accounts | S-AC-1 … S-AC-9 | 8 / 9 | AccountRules/AccountBalanceCalculator/AccountRepository tests and AccountsUi/ViewModel tests; immutable opening/correction anchors, derived signed balances, deletion guard, archive/restore. S-AC-7 callback ready; actual + picker belongs to P4 |
| Budgets | S-BU-1 … S-BU-15 | 13 / 15 | Done: -1 (`BudgetRepositoryTest.forwardNavigationCreatesAtMostOneBeyondTheCurrentOne`, `BudgetUiTest.nextIsDisabledOnThePeriodBeyondTheCurrentOne`), -2 (`BudgetUiTest.headerShowsTheSeedFiguresAndTheCarryNote`, `overAllocationIsLabelled…`), -3 (`BudgetRepositoryTest.theIncomeSplitMustTotal…`, `BudgetUiTest.incomeSheet…`), -4 (`BudgetBoardTests`, `BudgetUiTest.bucketsExpand…`; designed, the comp never draws it, §6 #28), -5/-6/-7 (`BudgetBoardTests`, `BudgetUiTest.rowsShowStatus…`, golden `budget`), -8 (`BudgetUiTest.limitSheet…`, goldens `sheet-limit*`), -9 (`BudgetRepositoryTest.theFlexibilityControlWritesTheOverride…`, `editingTheCurrentLimitLeavesEveryClosedPeriodByteIdentical`, `editingACategoryFlexibilityAndBucketDoesNotRescoreClosedPeriods`), -10 (`aCappedRolloverIsNeverFlattened…`), -11 (`carryLeftovers…`, `anOverspentCarryLimit…`, `aProvisionalCarry…`), -12 (`BudgetUiTest.theBudgetPageOffers…`), -13 (`BudgetLimitDao` + `aLimitCannotBeSetOnAnIncomeCategory`). Partial: -14 (entry point, Categories `startNew` and the id hand-back are wired and compile; the full round trip was not run on the emulator), -15 (the columns exist and `free = effective` holds; no separate `committed`/`free` fields in the board model) |
| + page | S-AD-1 … S-AD-15 | 15 / 15 | -1/-3/-13 (`AddUiTest`, goldens `add*`), -2 (`KeypadTest`, `KeypadDoubleZeroTests`, `AddUiTest.theKeypadSendsEveryKey`), -4 (`EntryGridTests`, `AddUiTest.tappingATile…`, `categoryPickerLists…`), -5 (`AddUiTest.accountSheet…`, emulator inline “Add an account”), -6/-7/-8/-9c (`AddUiTest.detailsReveal…`, `AddViewModelTest.whyChipsAppear…`, `TransactionRepositoryTest.theLocalOnlyEntryTelemetry…`), -9 (`TransactionRepositoryTest.aTransferWritesTwoLinkedExcludedRows…`), -9b (`TxnConstraintTests`), -9d (same telemetry test), -10 (`TransactionRepositoryTest`; the failed-save test proves the rollback), -11 (`savingTheSameUuidTwice…`, `twoConcurrentSaves…`), -12 (`aDatePastEveryPeriodMaterialises…`, `movingADateAcrossAPeriodBoundary…`), -14 (`AddUiTest.toastText…`, emulator), -15 (`AddViewModelTest.theFormSurvivesProcessDeath`) |
| Records | S-RE-1 … S-RE-11 | 0 / 11 verified (rule layer proved) | Domain proved by passing tests: S-RE-2/3/4/5 rules (`RecordsBuilderTest`), S-RE-9 rule (`duplicatingATransferIsNeverOffered`). Written, not yet run: `RecordsRepositoryTest` (S-RE-1, -7, -8, -9, -10, -11), Records UI/screenshot tests. Run `./gradlew :core:data:test :feature:records:test recordRoborazziDebug` and tick here |
| Home | S-HO-1 … S-HO-14 | 0 / 14 verified (rule layer proved) | Domain proved by passing tests: S-HO-1/3/4/7/8 goldens (`HomeGoldenTest`: ₹209, baseline ₹487, ₹4,719 behind, forecast ₹36,834 — these goldens did not exist before this session despite the earlier note), S-HO-1/6/12 (`HomeBuilderTest`), S-HO-9/10/11 (`StreakCalculatorTest`). Written, not yet run: `StreakServiceTest` (S-HO-11, C-13, C-14 persisted), Home UI/screenshot tests |
| Backup | S-BK-1 … S-BK-8 | 🟡 local pipeline verified | BackupCryptoTest, SnapshotArchiveTest, BackupCoordinatorTest prove real-file round-trip, corrupt snapshot refusal, schema refusal, manifest/hash checks and verify-before-rename. AuthorizationClient + REST + daily worker + Welcome restore wired; real Drive/second-phone verification awaits Cloud setup |
| Non-functional | S-NF-1 … S-NF-7 | 1 / 7 verified | Done: S-NF-7. Written, not run: S-NF-2 (`PerformanceTest.theRecordsQueryUsesAPeriodIndex`, `theHomeSpendQueryUsesAPeriodIndex`; no new index was needed), S-NF-1 JVM proxy (`twoThousandTransactionsLoadHomeAndRecordsQuickly`; the real 1.5 s cold start needs a phone), S-NF-3 (48dp targets, content descriptions, merged row semantics, `Role.Tab` on the bar; largest font scale not checked), S-NF-4 (remaining literals in core:ui, Add, Categories, onboarding and the bottom bar moved to resources), S-NF-5 (no crash reporter; `docs/data-safety.md`), S-NF-6 (`docs/data-safety.md`, `docs/privacy-policy.md` stub) |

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
| C-07 | Date edit moves periods | `TransactionRepositoryTest.movingADateAcrossAPeriodBoundaryMovesTheSpendAndKeepsTheTotalsReconciled` + `movingATransferMovesBothLegs` + `RecordsRepositoryTest.editingTheDateIntoThePreviousPeriodMovesTheSpendBetweenPeriods` (not yet run) | ✅ |
| C-08 | Date edit into an unmaterialised past period | `TransactionRepositoryTest.aDatePastEveryPeriodMaterialisesTheOlderPeriodWithNoLimits` + `aFailedSaveAfterMaterialisingLeavesNoPeriodBehind` | ✅ |
| C-09 | Salary-date change stretches the open period | `PeriodPlannerTest.salaryChangeStretchesTheOpenPeriodAndStartsTheNextOnTheNewDay` + `overlapIsAssertedBeforeCommit` + `salaryChangeThatWouldOverlapALaterPeriodIsRefused` | ✅ |
| C-10 | Salary date 29–31 restricted; recurring allows 1–31 | `PeriodPlannerTest.salaryDayAbove28IsRejectedButRecurringAllowsUpTo31` | ✅ |
| C-11 | Midnight boundary, occurred vs created | `TransactionDatesTest.createdOnLocalIsTheClockDayEvenWhenTheUserChoseYesterday` | ✅ |
| C-12 | Time-zone change / DST | `TransactionDatesTest.sameInstantGivesDifferentLocalDatesInDifferentZonesSoTheDateMustBeFrozenAtWriteTime` + `periodLengthIsCountedInLocalDatesSoDaylightSavingDoesNotChangeIt` | ✅ |
| C-13 | Streak rollover with no server; app unopened for days | `StreakCalculatorTest.appUnopenedForElevenDaysWalksEveryMissedDayInOrderConsumingFreezesThenBreaking`; persisted by `StreakService` (launch + `StreakWorker` daily + Home resume), `StreakServiceTest.anElevenDayAbsenceWalksEveryDayUsesBothFreezesAndBreaks` (not yet run) | ✅ |
| C-14 | Clock moved backwards | `StreakCalculatorTest.clockMovedBackwardsIsIgnoredAndWritesNothing` + `transactionsCreatedInTheFutureNeverEarnADay`; `StreakServiceTest.aBackwardsClockIsIgnoredAndWritesNothing` (not yet run) | ✅ |
| C-15 | Forward period navigation cap | `BudgetRepositoryTest.forwardNavigationCreatesAtMostOnePeriodBeyondTheCurrentOne` (20 taps, one period) + the domain test | ✅ |
| C-16 | Name normalisation for duplicates | `CategoryRulesTest.duplicateDifferingOnlyByCaseAndSpacesIsAHardBlock`, `CategoryRepositoryTest.createRefusesAnExactDuplicateIgnoringCaseAndSpaces` | ✅ |
| C-17 | Name collides with an archived category | `CategoryRepositoryTest.anArchivedNameCanBeReusedWithAWarningAndRestoringThenCollides` | ✅ |
| C-18 | Merge sums limits in the same period | `CategoryMergePlannerTest.whereBothHoldALimitInTheSamePeriodTheyAreSummedIntoTheTarget`, `CategoryRepositoryTest.mergeSumsLimitsHeldInTheSamePeriodAndMovesTransactions` | ✅ |
| C-19 | Merge leaves closed periods unchanged | `CategoryRepositoryTest.everyPeriodKeepsTheSameAllocatedTotalAndSpendAfterAMerge` | ✅ |
| C-20 | Archive with a live limit | `CategoryRepositoryTest.archiveKeepsTheCategoryItsHistoryAndItsLiveLimit` | ✅ |
| C-21 | Bucket change without rewriting the past | `CategoryRepositoryTest.changingTheBucketWithRewriteOffLeavesEveryExistingTransactionOnItsStoredBucket` | ✅ |
| C-22 | Bucket to EXCLUDED with a live limit | `CategoryRepositoryTest.changingTheBucketToExcludedWhileALiveLimitExistsIsBlocked` | ✅ |
| C-23 | Last category of a kind archived | `CategoriesUiTest.whenEveryCategoryIsArchivedTheEmptyStateOffersAddACategory`, `CategoriesViewModelTest.archivingTheLastActiveCategoryOfAKindProducesTheEmptyState` | ✅ |
| C-24 | Transfer delete removes both legs; duplicate blocked | `RecordsBuilderTest.duplicatingATransferIsNeverOffered` (passing) + `RecordsRepositoryTest.deletingEitherLegOfATransferSoftDeletesBoth` + `duplicatingATransferIsRefusedAndWritesNothing` (written, not run) | 🟡 |
| C-25 | Transfer amount edit | `RecordsRepositoryTest.editingATransfersAmountUpdatesBothLegsAndBothBalancesFollow` (written, not run) | 🟡 |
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
| ADR-07 | `txn.budget_period_id` authoritative, recomputed on date change | `txn.budget_period_id` + `txn_period_category` index; recomputed by `TransactionRepository.changeDate` and `RecordsRepository.update` |
| ADR-08 | `notification_log` has a unique-per-day index from Phase 1 | Deployed table is `notification_ledger`; `notif_cap_daily` partial unique index (`onlyOneDailyNotificationPerLocalDateIsAllowed`). See PORT_NOTES |
| ADR-09 | A transfer is `direction='transfer'` + `transfer_role`, not two opposite rows | `direction='transfer'` + `transfer_role` with all CHECKs (`TxnConstraintTests`) |
| ADR-10 | `icon_pack` + `icon_asset` ported as-is; new icons are inserts, not code | `icon_pack` + `icon_asset` ported, 63 assets seeded, keywords in `icon_asset_keyword` (`SeedCountsTest`) |
| ADR-11 | Merge sets `merged_into_category_id` and archives; never deletes | `category.merged_into_category_id` + `category_not_merged_into_self` (`categoryCannotBeMergedIntoItself`); merge use case done in P2 (`CategoryRepositoryTest.theSourceIsATombstoneNotADeletion`) |
| ADR-12 | Onboarding replay uses `onboarding_first_completed_at` | `profile.onboarding_completed_at` / `onboarding_first_completed_at` columns (`profileSupportsTheOnboardingReplayPairAndQuietHours`); first run stamps both, replay moves one (`OnboardingRepositoryTest.aReplayOnASurvivingProfileMovesOnlyOnboardingCompletedAt`) |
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
| 20 | P2 | The comp's Categories header has a notification bell. Its sheet is Home content (S-HO-14, P5), so the bell is omitted rather than shipped dead | Partly closed in P5 — Records has the bell (opens Home's sheet); Categories and Budget still omit it (§6 #39) |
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
| 40 | P5 | **Build environment.** The P5 session ran in a cloud container whose network policy blocks `dl.google.com`, so AGP, AndroidX, Compose and Room could not be downloaded and no Android module compiled. Domain tests ran through a standalone Gradle build. Every Android-side file of P5 is unverified until `./gradlew ktlintCheck detekt test` runs locally | Open — run the checks locally; or allow `dl.google.com` in the cloud environment |
| 41 | P5 | `streak` has no "evaluated through" column. The rollover uses the day before `streak.updated_at` (local) as that marker (C-14), so no schema change was needed | Open — confirm |
| 42 | P5 | Records edit (D-4) offers amount, category, date, merchant, note, account and bucket. The comp's edit form has only amount, category, date and note; the extra fields are designed from its tokens. `why` is kept but not editable (it follows the bucket: cleared if the bucket stops being WANTS) | Open — design review |
| 43 | P5 | Comp behaviours not reproduced: day totals counted the transfer out-leg; net used a different minus sign from the rows; delete was a hard delete with no soft-delete; duplicate kept the source's period and copied one transfer leg; edit parsed money as a float and fell back to the old period; Edit/Duplicate were shown for transfers. The comp has no delete confirmation; none was added (soft delete, so recoverable in data) | Closed — recorded |
| 44 | P5 | "Never miss twice" (S-HO-12) has no comp design. Built as a Home card with "Log yesterday" (opens + pre-dated to yesterday via `add?date=`) and "Log today". Logging yesterday's spend today earns today, not yesterday (S-G-7) | Open — design review |
| 45 | P5 | `manualCreatedDates()` (streak input) includes soft-deleted rows by design (S-HO-13), so the partial index `txn_user_created_local` cannot serve it; it scans `txn`. Fine at 2,000 rows; revisit (would need an index = schema change, ask first) if cold start suffers | Open |
| 46 | P5 | Analysis tab stays a locked placeholder (D-12); §6 #13 (which analysis blocks) moves to Phase 2 | Open |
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


### Session 5 — 2026-10-12 — Prompt P5
Goal: Records, Home, hardening; close Phase 1.
Environment: a cloud container that could not reach Google Maven (`dl.google.com` blocked by network policy). No Android module could be compiled, linted or tested; no emulator; no `/pixel` run. The pure-Kotlin domain was built and tested with a standalone Gradle build pointed at `core/domain/src`. §6 #40.
Done (written; Android side unverified):
- Phase 0: comp-reader on Records, the transaction sheet (view/edit) and Home in all states plus the notification and menu sheets; the five Home references already existed in `design/reference/`. Finding: `SafeToSpend`, `Forecast` and `HomeMath` had **no** golden tests, contrary to the P1 note; added.
- Domain: `records/Records.kt` (`RecordsBuilder`: day grouping newest-first, transfer shown once as its out-leg, totals exclude transfers/excluded rows, logged-days, deleted-category fallback; `TxnActions.canDuplicate`), `home/Home.kt` (`HomeBuilder`: five states incl. over-pace, nudge, catch-up, at-risk with names; `HomeLimit.committed`).
- Data: `RecordsRepository` (period list, detail opening a transfer on its out-leg, single-transaction edit of every D-4 field with period recompute (C-07) and both transfer legs (C-25), duplicate through the ordinary save path and refused for transfers, soft delete of both legs (C-24), never touching habit_log), `StreakService` (persisted, idempotent rollover; backwards clock writes nothing), `HomeRepository`. DAO additions only: `TxnDao.forPeriod/softDelete/spentInPeriod`, `CategoryDao.all`, `AccountDao.all`, `HabitLogDao.all`, `StreakDao.update`. No schema change.
- UI: `:feature:records` (header with period navigator and bell, summary, logged line, day groups, empty state, transaction sheet view/edit), `:feature:home` (all states, hero, pace card, nudge, catch-up, forecast, insufficient-data, moving-too-fast, notification and menu sheets). Navigation: Home/Records replace the placeholders; `add?date=` pre-fills the + page; the Records bell opens Home's sheet; Analysis keeps a locked placeholder.
- Streak rollover runs on app launch (`PennyPulseApp`), from a daily `StreakWorker`, and on every Home resume.
- Hardening: strings externalised (incl. core:ui, Add, Categories, onboarding, bottom bar), 48dp targets and merged semantics on new screens, `Role.Tab` on the bar, `PerformanceTest` (index plans + 2,000-row load), `ForwardCompatibilityTest` (Phase 2 rows leave Budget/Records/Home/streak unchanged), `docs/data-safety.md`, `docs/privacy-policy.md` stub. Release build was already configured (R8, shrink, optional signing).
Not done (and why): any Android compile/lint/test run, Roborazzi recording, `/pixel` comparison, cold-start timing on a phone, largest-font-scale check, the one-week real-phone run — all need a machine that can reach Google Maven and a device.
Tests added: domain 33 (`HomeGoldenTest` 12, `RecordsBuilderTest` 12, `HomeBuilderTest` 9) — passing. Android (written, not run): `RecordsRepositoryTest` 11, `StreakServiceTest` 5, `ForwardCompatibilityTest` 1, `PerformanceTest` 3, Records/Home UI and screenshot tests.
Decisions taken (by the assistant, to confirm): §6 #41, #42, #44, #45, #46.
Next session should start by: `cd android && ./gradlew ktlintCheck detekt test` and fix whatever fails (expect small compile fixes: none of the P5 Android code has met a compiler); then `./gradlew recordRoborazziDebug` for the new goldens and `/pixel` records, sheet-txn, sheet-txn-edit, home-ready, home-no_budget, home-no_transactions, home-insufficient_data; then a week on the phone.
Commit: see git log (branch `ccr-204a8f4f-7wxtv4`).

## Handover — first Phase 2 session

Phase 1 is feature-complete in code but **not yet verified** (§1, §6 #40). Do not start Phase 2 until the commands above pass and the
one-week phone run has produced no wrong number. Then:
- Open decisions still waiting for Udit: §6 #1, #2, #4, #5, #6, #8–#11, #17–#19, #21, #26–#28, #30–#32, #36–#38, #41, #42, #44–#46.
- Phase 2 tables already exist and are empty (`recurring`, `merchant_rule`, `notification_ledger`); `ForwardCompatibilityTest` guards Phase 1 reads against them. Recurring auto-posts must use `source='recurring'` so the streak ignores them (A6, already enforced by `manualCreatedDates`).
- Notifications: `notification_ledger` + its daily unique index are in place; the Home bell sheet is the read-only preview (S-HO-14) to replace.
- Goals: `SafeToSpend.compute` already takes `committedMinor` (fixed at 0) for envelope balances (FR-87).
- Analysis: decide which `analysis_block` rows to show (§6 #13, #46).
