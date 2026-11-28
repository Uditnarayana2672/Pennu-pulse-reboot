# P17: LLD 23 cases and the tests that cover them

Test classes are under `android/core/…/src/test`. "Partly" and "Not built" rows need Udit's attention.

## §13 edge cases

| ID | Test | State |
|---|---|---|
| DS-01 … DS-10 | `BehaviourEngineTest.ds01…` to `ds10…` | Covered |
| DS-11 | `LinksTest.fourThousandLessAConfirmedTwoThousandFiveHundredCostsFifteenHundred`, `LinkRepositoryTest.theKindFollowsFromTheMoneyAndNeitherSideCanBeOverclaimed` | Covered. "Gross on request" is the cost sentence, which states what was paid |
| DS-12 | `LinksTest.aDecemberSettlementLeavesNovembersDinnerInNovemberAndIsNotDecemberIncome` | Covered |
| DS-13 | `SpendingEdgeCasesTest.ds13APossibleDoubleEntryIsSuggestedAndNeverMergedByTheEngine` | **Partly.** SMS reading and its reconciliation aren't built |
| DS-14 | `BehaviourPatternsTest.twoEntriesSavedWithinTwoMinutesAreOnlySuggestedAsADuplicate` | Covered |
| DS-15 | `SpendingEdgeCasesTest.ds15NightlyBatchLoggingGivesNoTimeClaimButDatePatternsStillWork` | Covered |
| DS-16 | `TransactionTimeTest.aTimeZoneChangeKeepsDatesAndTheRowsOwnTime` | Covered |
| DS-17 | `TimeEvidenceTest.aMidnightAlertKeepsTheBanksDateAndHasNoTime` | Covered (parser output only; no inbox reader) |
| DS-18 | `BehaviourProfileTest.aDayWithoutAYearIsTheNearestPastOne`, `theOtherYearIsOfferedOnlyWhenBothHaveEntries` | **Partly.** The "other year" chip isn't built |
| DS-19 | `BehaviourReadsTest.theProfileIsCachedUntilAWrite` | Covered |
| DS-20 | `DiagnoseSpendingFlowTest.ds20WhileLockedNothingIsDiagnosedLocallyOrInTheCloud` | **Not built.** The test holds the current rule: locked chat is refused (PP-D21). Needs Udit's decision |
| DS-21 | `DiagnoseSpendingFlowTest.offlineASpendingQuestionIsStillAnswered`, `replayABrokenReplyAndASilentCloudKeepTheLocalAnswer` | Covered |
| DS-22 | `SpendingEdgeCasesTest.ds22AProtectedCategoryOverItsLimitIsReportedAndNeverSuggested` | Covered |
| DS-23 | `SpendingEdgeCasesTest.ds23ADisputedFindingIsHiddenOrUnnamedAndRecomputed` | **Partly.** "Don't show this again" and removing a name work; the words "that wasn't one outing" aren't read |
| DS-24 | `SpendingEdgeCasesTest.ds24ALabelStaysOnItsSignatureAndAChangedHabitIsANewPattern` | Covered |
| DS-25 | `BehaviourReadsTest.ds25TheSliceCoversThreePeriodsBeforeTheBudgetPeriod` | Covered |
| DS-26 | `DiagnoseGoldenTest`, `SpendChoiceCommandTest`, `FindingClaimsPropertyTest` | Covered |

## §14 golden fixtures

| Fixture | Test | State |
|---|---|---|
| Lunch frequency vs count | `BehaviourPatternsTest.lunchRoseBecauseASecondPaymentAppearedNotBecauseOfMoreLunches` | Covered |
| Same money, three capture paths | `TransactionTimeTest.sameMoneyThreeCapturePaths` | Covered |
| Midnight alert | `TimeEvidenceTest.aMidnightAlertKeepsTheBanksDateAndHasNoTime` | Covered |
| Church Street | `BehaviourPatternsTest.churchStreetIsOverBySixHundredAndFiveThousandSixHundredWithoutTheDinner` | Covered. In chat the ride comes with "Tell me more", not in the first answer |
| Ranking with exclusions | `BehaviourEngineTest.emiIsTheLargestButOnBudget`, `theThirdHighestWithoutEmi`, `theLargestOverrunIsFoodNotEmi` | Covered |
| Daily aggregation | `BehaviourEngineTest.threeEntriesOfSixHundredBeatOneOfFifteenHundred` | Covered |
| Ticket and spike | `BehaviourPatternsTest.aTicketBoughtEarlierIsNeverTiedToALaterSpike` | **Partly.** No attribution is covered; "with confirmed dates, the trip answer" isn't built |
| Overall forecast | `ForecastTest.theMonthFinishesAtTwentyNineThousandFiveHundredWithFiveHundredLeft`, `oneMoreOutingMakesItThirtyTwoThousandFiveHundredAndChangesNoData` | Covered |
| Food ₹400 left | `ForecastTest.foodWithFourHundredLeftEndsAtNineThousandTwoHundredEighty`, `skippingThreeAndThenAllSixSnacksLeavesSixHundredEightyOver` | Covered in the engine. The phone doesn't read "what if I skip tea" without the cloud |
| Small leaks | `ForecastTest.smallLeaksOfSixHundredSeventyFiveBecomeTwelveHundredFifteen` | Covered |
| Routine thresholds | `BehaviourPatternsTest.twoConsecutiveDaysAreNotAPattern`, `fiveOfTenObservedWeekdaysIsSaidAsFiveOfTen`, `fourPaymentsPackedIntoFourDaysAreABurstNotAHabit`, `aHabitWithNothingInTheLatestTwoObservedWeeksIsDormant`; `ForecastTest.aHabitSeenOnHalfTheDaysIsForecastAtHalfTheRate` | Covered |
| Repayment | `LinksTest` (7) | Covered |
| Thin data | `BehaviourPatternsTest.thinDataGivesFactsOnlyAndNoTrend`, `ForecastTest.twoLoggedDaysGiveFactsAndNoProjection` | Covered |
| Follow-up chain | `DiagnoseSpendingFlowTest.theFollowUpChainKeepsItsScopeAndNeedsNoUnderstandingCall` | Covered |

§5.3 routine boundaries are in the "Routine thresholds" row, with `ninePmBatchLoggingGivesNoTimeClaim`.

## §14 property tests

| Property | Test |
|---|---|
| Contributions + residual = Δ | `BehaviourPatternsTest.contributionsAndResidualAlwaysAddUpToTheChange` |
| Every entry in exactly one forecast bucket; chart end = text end | `ForecastTest.everyEntryHasOneBucketAndTheBucketsAddUpOverRandomLedgers` |
| No finding text exceeds its allowed claims | `FindingClaimsPropertyTest` (random ledgers, and every template in three languages) |
| Totals unchanged by time-basis changes | `SpendingEdgeCasesTest.timeEvidenceNeverChangesATotalOrARanking` |

## Golden questions and recorded model turns

- `DiagnoseGoldenTest` on 28 Nov: English 52/52, Hinglish 47/47, Hindi 47/47; follow-up chains 31/31; no wrong part in the multi-question set. The bar is 90% per language, and no message that belongs elsewhere may be claimed. These measure the phone's own reading of the words, not a real model's understanding.
- Recorded model turns for `diagnose_spending` (`DiagnoseSpendingFlowTest`): a clean polish replaces the local answer; a forbidden claim, an invented amount, a broken reply and no reply all keep it. These replies are written by hand, not captured from a live model.
