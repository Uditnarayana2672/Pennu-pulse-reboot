# Agent loop regression coverage

Each row maps an LLD 22 §19 scenario to an executable regression. The multilingual corpus runs alongside these tests. For AL-08 and AL-40, the 10a behavior is a policy screen link. Personal questions can still use ledger data. Knowledge retrieval belongs to a later release.

| Scenario | Named regression |
|---|---|
| AL-01 | [fc171_aiU03_theQuestionWaitsUntilTheFormIsSaved](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/harness/HarnessTest.kt) |
| AL-02 | [mixedSetupJudgementAndFollowupsUseOnlyTheirOwnSegments](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/harness/LaneAndReplyTest.kt) |
| AL-03 | [rejectingFinishedPlaybookReopensWithSameIdAndRetainsFacts](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) · [al03CloudMatchConfidenceFollowsItsQuestionSegment](../../android/core/aicloud/src/test/kotlin/app/pennypulse/core/aicloud/CloudUnderstanderTest.kt) |
| AL-04 | [mixedSetupJudgementAndFollowupsUseOnlyTheirOwnSegments](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/harness/LaneAndReplyTest.kt) |
| AL-05 | [al05LastAnswerFactsAreAvailableOnlyInTheirConversationAndAccount](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-06 | [al06ExplicitTopicChangeKeepsCompletedTraceAndDropsTheStaleTurn](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-07 | [al07MissingLocalisedTemplateFallsBackToEnglish](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/harness/TextsTest.kt) |
| AL-08 | [al08Al40PolicyOnlyGetsTheScreenAndPersonalDataKeepsItsOwnLane](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/harness/LaneAndReplyTest.kt) |
| AL-09 | [al09_aWarmSnapshotAnswersSimpleReadsWithoutAnActionCall](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/workflow/WorkflowRunnerTest.kt) |
| AL-10 | [investigateInThreeTurnsAndReuseTheOriginalResult](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-11 | [invalidTwiceFallsBackWithoutExecuting](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) · [selectorOnlyOffersAllowedReadsAndCanExpandOneToolset](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/tools/ToolCardsTest.kt) |
| AL-12 | [al12NeverAnswersGetsFinalInstructionAndBoundedFallback](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-13 | [lostCloudUsesTemplateAndLookBeforeAskUsesTheDefaultPeriod](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-14 | [al14Al15UnpermittedWritesAndDestructiveCallsNeverExecute](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) · [planBudgetRowsAreFilledOnThePhoneFromRefsForTheNextPeriod](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/playbook/PlaybookRunnerTest.kt) |
| AL-15 | [al14Al15UnpermittedWritesAndDestructiveCallsNeverExecute](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-16 | [pendingAskSeparatesAnswersFromNewRequests](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/harness/LaneAndReplyTest.kt) |
| AL-17 | [resumeAfterKillRestoresCompletedStepsAndMoneyReferences](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-18 | [al18TwoRapidMessagesEnterTheModelOneAtATime](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/harness/HarnessTest.kt) |
| AL-19 | [al19ThirdPlanRevisionIsIgnoredAndTheTraceExplainsWhy](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-20 | [emptyRangesAndHistoryClampTellTheTruth](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/tools/LedgerToolsTest.kt) |
| AL-21 | [allMeasuresUseFullMatchesAndRowsNeverExceedTen](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/tools/LedgerToolsTest.kt) |
| AL-22 | [al22ToolFailureIsVisibleInTheLedgerAndPartialAnswer](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-23 | [budgetsUseSalaryPeriodsAndCompareAtEveryRequestedBaseline](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/tools/LedgerToolsTest.kt) |
| AL-24 | [transferAndReviewRequireOptInAndGetEntryReadsOneReviewedRow](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/tools/LedgerToolsTest.kt) |
| AL-25 | [transferAndReviewRequireOptInAndGetEntryReadsOneReviewedRow](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/tools/LedgerToolsTest.kt) |
| AL-26 | [al26InstructionLikeNoteIsOneQuotedToolValue](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/context/ContextBuilderTest.kt) |
| AL-27 | [al27UnknownFestivalDatesCanBeAskedInsteadOfDefaultingToThisPeriod](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-28 | [emptyRangesAndHistoryClampTellTheTruth](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/tools/LedgerToolsTest.kt) |
| AL-29 | [anInFlightWriteCannotPublishAStaleSnapshot](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/context/MoneySnapshotTest.kt) · [savedEditedDeletedAndSetupActionsInvalidateWhileReadsAndUnconfirmedWritesDoNot](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/context/MoneySnapshotTest.kt) |
| AL-30 | [transfersReferencesAndMasksIdentityInEveryBodyLayer](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/context/ContextBuilderTest.kt) |
| AL-31 | [al31RealNameInModelOutputRequiresARewriteWithTheReference](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-40 | [al08Al40PolicyOnlyGetsTheScreenAndPersonalDataKeepsItsOwnLane](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/harness/LaneAndReplyTest.kt) |
| AL-44 | [fc175_investmentAdviceGetsTheTemplateRefusalWithNoModelAnswer](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/harness/HarnessTest.kt) |
| AL-45 | [modelChainsFilterCapabilitiesBeforeApplyingConfiguredOrder](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/harness/LaneAndReplyTest.kt) |
| AL-46 | [al46UncertainLocalAnswerWithExhaustedAllowanceStaysOnPhone](../../android/core/ailocal/src/test/kotlin/app/pennypulse/core/ailocal/LocalModelTest.kt) |
| AL-47 | [modelChainsFilterCapabilitiesBeforeApplyingConfiguredOrder](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/harness/LaneAndReplyTest.kt) |
| AL-50 | [al50Al51LastUseAllowsTheCountedQuestionToFinish](../../android/core/aicloud/src/test/kotlin/app/pennypulse/core/aicloud/AiConverseTest.kt) |
| AL-51 | [al50Al51LastUseAllowsTheCountedQuestionToFinish](../../android/core/aicloud/src/test/kotlin/app/pennypulse/core/aicloud/AiConverseTest.kt) |
| AL-52 | [al52OfflineAfterAReadRetainsItsFactsAndTheDraft](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-53 | [al53SlowCloudEndsAtTheDeadline](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) · [theThinkingLineShowsOnlyAfterASecondOfWaiting](../../android/feature/chat/src/test/kotlin/app/pennypulse/feature/chat/ChatViewModelTest.kt) |
| AL-60 | [wrongPlaybookSwitchesOnceWithExistingSteps](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-61 | [twoQuestionsGetCoverageTurnAndPartialFinal](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-62 | [al62EmptyReadIsDistinctFromAnErrorAndItsFactSurvivesFallback](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-66 | [al66NamesakesWithDifferentRelationsKeepDistinctRefsAfterResume](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/context/ContextBuilderTest.kt) |
| AL-67 | [pendingAskSeparatesAnswersFromNewRequests](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/harness/LaneAndReplyTest.kt) |
| AL-68 | [optionOrdinalMultipleOrKindOtherwiseUseUnderstanding](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/harness/LaneAndReplyTest.kt) |
| AL-69 | [al69Al72SnapshotSectionSurvivesWhenOtherGoalHasNoData](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-70 | [fiveQuestionsShareOneLedgerAndTwoAskNowChips](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-71 | [al71ContrastingQuestionsResolveTheSameLedgerFactInBothSections](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |
| AL-72 | [al69Al72SnapshotSectionSurvivesWhenOtherGoalHasNoData](../../android/core/ai/src/test/kotlin/app/pennypulse/core/ai/loop/AgentLoopTest.kt) |

P16b covers AL-32 through AL-39, AL-54 and AL-63 through AL-65 (memory, session history, summaries and reflection). Later knowledge and connector work covers AL-41 through AL-43. AL-48, AL-49 and AL-55 through AL-59 have no row in §19.

The relay also exercises last-use continuation and single charging in `ai_test.ts` and `relay_test.ts`. [Server tests](../../server/supabase/tests/functions/)

The 189 cases in the golden corpus include 63 unique messages per language, ten two-question messages and ten budget-planning requests in each language. The checked-in model recordings are synthetic. The tests run offline and check routing, resolved slots, dispatched reads, grounded reply facts, avoided asks, and review rows. Live understanding quality is evaluated separately on the phone. [Golden corpus](golden-agent.jsonl) · [Phone walkthrough](P16a-part-H.md)
