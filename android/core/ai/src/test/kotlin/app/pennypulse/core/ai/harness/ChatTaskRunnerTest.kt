package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.domain.ai.AccountOption
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.DeleteKind
import app.pennypulse.domain.ai.EditField
import app.pennypulse.domain.ai.EntryTarget
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.LearnedAction
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.EntryValues
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * P13 part G, §7.4 and H9: one test per class of setting and per account-level action, each proving the chat never runs what it must
 * only show: confirm-card settings reach the review form and nothing else, screens only open.
 */
class ChatTaskRunnerTest {
    private class Settings : SettingsDesk {
        val applied = mutableListOf<Pair<String, String>>()
        val undone = mutableListOf<String>()
        var fails = false

        override suspend fun apply(key: String, value: String): PennyResult<String> {
            if (fails) return PennyResult.Err(PennyError.NotFound)
            applied += key to value
            return PennyResult.Ok("undo-${applied.size}")
        }

        override suspend fun undo(undoId: String): PennyResult<Unit> = PennyResult.Ok(Unit).also { undone += undoId }

        override suspend fun canWrite(key: String, value: String) = key in setOf("monthly_income", "salary_date")
    }

    private class Desk : ProposalDesk {
        val proposed = mutableListOf<Proposal>()

        override suspend fun propose(transcript: String, rows: List<Proposal>, intoBatch: String?): List<String> {
            proposed += rows
            return listOf(intoBatch ?: "batch-1")
        }

        override suspend fun batch(batchId: String): ProposalBatch? = null

        override suspend fun update(batchId: String, row: Proposal) = Unit

        override suspend fun remove(batchId: String, rowId: String) = Unit
    }

    private class Trace : RunTrace {
        val events = mutableListOf<HarnessEvent>()
        val steps = mutableListOf<String>()

        override suspend fun emit(e: HarnessEvent) {
            events += e
        }

        override suspend fun begin(name: StepName, where: Where, tool: String): RunStep {
            steps += tool
            return object : RunStep {
                override suspend fun finish(result: String) = Unit

                override suspend fun fail(reason: String) = Unit
            }
        }
    }

    private class Entries : EntryDesk {
        val saved = mapOf("e1" to EntryValues(Money(45_000), "c-food", "acc-1", LocalDate.parse("2026-11-20"), "dinner"))
        var found = listOf<String>()
        val deleted = mutableListOf<String>()
        val undone = mutableListOf<String>()

        override suspend fun load(id: String): EntryValues? = saved[id]

        override suspend fun search(text: String): List<String> = found

        override suspend fun delete(id: String): PennyResult<Unit> = PennyResult.Ok(Unit).also { deleted += id }

        override suspend fun undoBatch(batchId: String): PennyResult<Unit> = PennyResult.Ok(Unit).also { undone += batchId }
    }

    private val settings = Settings()
    private val desk = Desk()
    private val entries = Entries()
    private var n = 0
    private val runner = ChatTaskRunner(settings, desk, { "row-${n++}" }, Texts(), entries)
    private val clock = MutableClock()
    private val state = ConversationState(clock)

    private fun input(text: String, language: Language = Language.EN): PreparedInput =
        Preparer.prepare(
            PrepareRequest(
                text = text,
                language = language,
                today = LocalDate.parse("2026-11-22"),
                categories = listOf(CategoryOption("c-food", "Food", income = false)),
                accounts = listOf(AccountOption("acc-1", "HDFC", isDefault = true)),
            ),
        )

    private suspend fun run(fields: SegmentFields, intent: Intent, text: String, language: Language = Language.EN): Trace {
        val trace = Trace()
        val prepared = input(text, language)
        runner.run(ChatTask(intent, fields, 0..prepared.words.lastIndex, prepared), trace, state)
        return trace
    }

    private fun Trace.reply() = events.filterIsInstance<HarnessEvent.Replied>().single()

    // ------------------------------------------------------------------ class 1: apply + undo
    @Test fun aQuietingOrStylingSettingIsAppliedAtOnceWithAnUndoChip() = runTest {
        val t = run(SegmentFields.Setting("theme", "lilac"), Intent.SETTING, "switch to lilac theme")
        assertEquals(listOf("theme" to "lilac"), settings.applied)
        assertEquals("Theme set to Lilac.", t.reply().text)
        assertEquals(ChipAction.UndoSetting("undo-1"), t.reply().chips.single().action)
        assertTrue(desk.proposed.isEmpty(), "no form for an apply-and-undo setting")
    }

    @Test fun aTimeSettingTakesTheTimeTheUserSaid() = runTest {
        val t = run(SegmentFields.Setting("reminder", "t1"), Intent.SETTING, "remind me at 9 pm")
        assertEquals(listOf("reminder" to "21:00"), settings.applied)
        assertEquals("Daily reminder set to 21:00.", t.reply().text)
    }

    @Test fun aSettingTheActionLayerRefusesIsNotClaimedToHaveWorked() = runTest {
        settings.fails = true
        val t = run(SegmentFields.Setting("theme", "lilac"), Intent.SETTING, "lilac theme")
        assertTrue(t.reply().chips.isEmpty(), "no Undo for a change that did not happen")
        assertEquals("I can't change that from chat. You can do it in Settings.", t.reply().text)
    }

    // ------------------------------------------------------------------ class 2: confirm card
    @Test fun fc189_incomeAndSalaryDateNeverApplyFromChatTheyBecomeAConfirmCardInTheForm() = runTest {
        val income = run(SegmentFields.Setting("monthly_income", "a1"), Intent.SETTING, "my salary is 60000 now")
        val date = run(SegmentFields.Setting("salary_date", "5"), Intent.SETTING, "salary date is 5")
        assertTrue(settings.applied.isEmpty(), "chat never writes a confirm-class setting itself: ${settings.applied}")
        assertEquals(
            listOf<Proposal>(
                Proposal.SettingChange("row-0", "monthly_income", "6000000", "my salary is 60000 now"),
                Proposal.SettingChange("row-1", "salary_date", "5", "salary date is 5"),
            ),
            desk.proposed,
        )
        assertIs<HarnessEvent.Proposed>(income.events.last())
        assertIs<HarnessEvent.Proposed>(date.events.last())
        assertEquals("batch-1", state.openBatchId)
    }

    @Test fun aConfirmCardForAValueTheAppCannotWriteIsRefusedNotOffered() = runTest {
        val t = run(SegmentFields.Setting("salary_date", "29"), Intent.SETTING, "salary date 29")
        assertTrue(desk.proposed.isEmpty())
        assertEquals("I can't change that from chat. You can do it in Settings.", t.reply().text)
    }

    // ------------------------------------------------------------------ class 3 and H9: open the screen only
    @Test fun appLockAndBackupOnlyOpenTheirScreenWhatEverTheValue() = runTest {
        for ((key, value, screen) in listOf(
            Triple("app_lock", "off", "app_lock"),
            Triple("app_lock", "on", "app_lock"),
            Triple("backup", "now", "backup"),
            Triple("backup", "off", "backup"),
        )) {
            val t = run(SegmentFields.Setting(key, value), Intent.SETTING, "turn $key $value")
            assertEquals(HarnessEvent.OpenScreen(screen), t.events.filterIsInstance<HarnessEvent.OpenScreen>().single(), "$key $value")
            assertFalse(t.events.any { it is HarnessEvent.Proposed })
        }
        assertTrue(settings.applied.isEmpty() && desk.proposed.isEmpty(), "security and system settings are never changed from chat")
    }

    @Test fun everySettingOfTheCatalogueFollowsItsClassAndNoOpenScreenOneEverWrites() = runTest {
        for (def in RouteCatalog.settings) {
            val value = def.values.firstOrNull() ?: "a1"
            settings.applied.clear()
            desk.proposed.clear()
            val t = run(SegmentFields.Setting(def.key, value), Intent.SETTING, "set ${def.key} to 60000")
            when (def.how) {
                RouteCatalog.How.OPEN_SCREEN -> assertTrue(
                    settings.applied.isEmpty() && desk.proposed.isEmpty() && t.events.any { it is HarnessEvent.OpenScreen },
                    def.key,
                )
                RouteCatalog.How.CONFIRM_CARD -> assertTrue(settings.applied.isEmpty(), def.key)
                RouteCatalog.How.APPLY_WITH_UNDO -> assertTrue(desk.proposed.isEmpty(), def.key)
            }
        }
    }

    @Test fun fc188_deleteAllDataDeleteAccountSignOutPlansAndRestoreOnlyOpenAScreen() = runTest {
        for (screen in listOf("delete_data", "account", "plans", "backup", "settings")) {
            val t = run(SegmentFields.Navigate(screen), Intent.NAVIGATE, "open $screen")
            assertEquals(HarnessEvent.OpenScreen(screen), t.events.filterIsInstance<HarnessEvent.OpenScreen>().single())
        }
        assertTrue(settings.applied.isEmpty() && desk.proposed.isEmpty(), "opening a screen writes nothing")
        assertTrue("delete_data" in RouteCatalog.screens && "account" in RouteCatalog.screens)
    }

    @Test fun navigationCarriesThePeriodAndCategoryTheValidatorAccepted() = runTest {
        val t = run(SegmentFields.Navigate("records", "last", "c-food"), Intent.NAVIGATE, "open last month's food records")
        assertEquals(HarnessEvent.OpenScreen("records", "last", "c-food"), t.events.filterIsInstance<HarnessEvent.OpenScreen>().single())
    }

    // ------------------------------------------------------------------ help
    @Test fun fc191_everyHelpTopicHasACardInEveryLanguageAndItsScreenButtonOpensARealScreen() = runTest {
        for (topic in RouteCatalog.helpTopics) {
            for (language in Language.entries) {
                val t = run(SegmentFields.Help(topic), Intent.HELP, "how do i $topic", language)
                assertTrue(t.reply().text.isNotBlank() && '{' !in t.reply().text, "$topic $language")
                (t.reply().chips.singleOrNull()?.action as? ChipAction.Open)?.let {
                    assertTrue(it.screenId in RouteCatalog.screens, "$topic -> ${it.screenId}")
                }
            }
        }
        assertTrue(ChatTexts.HELP_SCREEN.getValue("font_size") == null, "the font-size answer needs no screen (FC-191)")
    }

    @Test fun everySettingKeyAndScreenHasAReadableNameInEveryLanguage() {
        for (language in Language.entries) {
            for (def in RouteCatalog.settings) assertNotNull(ChatTexts.label(language, def.key).takeIf { it != def.key }, "${def.key} $language")
            for (screen in RouteCatalog.screens) assertNotNull(ChatTexts.screen(language, screen).takeIf { it != screen }, "$screen $language")
        }
    }

    @Test fun otherKindsOfPartsStillGoToTheNextRunner() = runTest {
        val t = run(SegmentFields.Learned(LearnedAction.LIST), Intent.LEARNED, "what have you learned")
        assertEquals(HarnessTexts.template(Language.EN, TemplateKind.NOT_YET), t.reply().text)
    }

    // ------------------------------------------------------------------ AI-U07: edit
    @Test fun anEditBecomesAnOldToNewRowInTheFormAndChangesNothingYet() = runTest {
        val i = input("make the dinner 300")
        val t = run(SegmentFields.Edit(EntryTarget.Recent("e1"), EditField.AMOUNT, i.amountAt("300")), Intent.EDIT, "make the dinner 300")
        val row = desk.proposed.single() as Proposal.EditEntry
        assertEquals("e1", row.txnId)
        assertEquals(Money(45_000), row.before.amount)
        assertEquals(Money(30_000), row.after.amount)
        assertEquals(row.before.copy(amount = Money(30_000)), row.after, "only the field that was named changes")
        assertIs<HarnessEvent.Proposed>(t.events.last())
        assertTrue(entries.deleted.isEmpty() && entries.undone.isEmpty())
    }

    @Test fun theLastOneMeansTheLastEntryThatWasSaved() = runTest {
        state.lastSaved = listOf("x", "e1")
        run(SegmentFields.Edit(EntryTarget.Last, EditField.CATEGORY, "c-food-2"), Intent.EDIT, "change the last one to food two")
        assertEquals("e1", (desk.proposed.single() as Proposal.EditEntry).txnId)
    }

    @Test fun anEditThatChangesNothingOrNamesNoEntryAsksNothingOfTheForm() = runTest {
        val same = run(SegmentFields.Edit(EntryTarget.Recent("e1"), EditField.CATEGORY, "c-food"), Intent.EDIT, "make the dinner food")
        assertEquals("It's already like that.", same.reply().text)
        val gone = run(SegmentFields.Edit(EntryTarget.Recent("nope"), EditField.CATEGORY, "c-food"), Intent.EDIT, "make that food")
        assertTrue(gone.reply().text.startsWith("I couldn't find that entry"))
        assertTrue(desk.proposed.isEmpty())
    }

    @Test fun fc165_aSearchTargetNeedsExactlyOneHit() = runTest {
        entries.found = emptyList()
        assertTrue(
            run(
                SegmentFields.Edit(EntryTarget.Search(0..0), EditField.NOTE, null, listOf(2)),
                Intent.EDIT,
                "petrol note lunch",
            ).reply().text.startsWith("I couldn't find"),
        )
        entries.found = listOf("e1", "e2")
        assertTrue(
            run(
                SegmentFields.Edit(EntryTarget.Search(0..0), EditField.NOTE, null, listOf(2)),
                Intent.EDIT,
                "petrol note lunch",
            ).reply().text.startsWith("I found more than one"),
        )
        assertTrue(desk.proposed.isEmpty(), "never guesses between entries")
        entries.found = listOf("e1")
        run(SegmentFields.Edit(EntryTarget.Search(0..0), EditField.NOTE, null, listOf(2)), Intent.EDIT, "petrol note lunch")
        assertEquals("lunch", (desk.proposed.single() as Proposal.EditEntry).after.note)
    }

    // ------------------------------------------------------------------ AI-U07: delete never runs from chat
    @Test fun fc170_aDeleteOnlyRaisesTheConfirmDialogAndDeletesNothing() = runTest {
        val t = run(SegmentFields.Delete(DeleteKind.ENTRY, EntryTarget.Recent("e1")), Intent.DELETE, "delete the dinner")
        assertEquals(HarnessEvent.ConfirmDelete("e1", entries.saved.getValue("e1")), t.events.filterIsInstance<HarnessEvent.ConfirmDelete>().single())
        assertTrue(entries.deleted.isEmpty(), "chat never deletes by itself: the dialog's yes does")
    }

    @Test fun deletingACategoryAnAccountOrALimitOnlyOpensItsOwnScreen() = runTest {
        for ((kind, screen) in listOf(DeleteKind.CATEGORY to "categories", DeleteKind.ACCOUNT to "accounts", DeleteKind.LIMIT to "budget")) {
            val t = run(SegmentFields.Delete(kind, EntryTarget.Recent("c-food")), Intent.DELETE, "delete $screen")
            assertEquals(HarnessEvent.OpenScreen(screen), t.events.filterIsInstance<HarnessEvent.OpenScreen>().single())
            assertTrue(t.events.none { it is HarnessEvent.ConfirmDelete })
        }
        assertTrue(entries.deleted.isEmpty())
    }

    // ------------------------------------------------------------------ R16: undo
    @Test fun undoWithinFiveSecondsOfASaveTakesTheBatchBackWithNoDialog() = runTest {
        state.lastSaved = listOf("e1")
        state.lastSavedBatchId = "b1"
        state.lastSavedAt = clock.instant()
        clock.advance(java.time.Duration.ofSeconds(4))
        val t = run(SegmentFields.None, Intent.UNDO, "undo that")
        assertEquals(listOf("b1"), entries.undone)
        assertTrue(t.events.none { it is HarnessEvent.ConfirmDelete })
        assertEquals("Done. I took those entries back out.", t.reply().text)
    }

    @Test fun undoLaterThanFiveSecondsBecomesADeleteWithAConfirmDialog() = runTest {
        state.lastSaved = listOf("e1")
        state.lastSavedBatchId = "b1"
        state.lastSavedAt = clock.instant()
        clock.advance(java.time.Duration.ofSeconds(6))
        val t = run(SegmentFields.None, Intent.UNDO, "undo that")
        assertTrue(entries.undone.isEmpty() && entries.deleted.isEmpty(), "nothing is removed without the person's yes")
        assertEquals("e1", t.events.filterIsInstance<HarnessEvent.ConfirmDelete>().single().entryId)
    }

    @Test fun undoWithNothingRecentSaysSo() = runTest {
        assertEquals("There's nothing recent to undo.", run(SegmentFields.None, Intent.UNDO, "undo").reply().text)
    }
}
