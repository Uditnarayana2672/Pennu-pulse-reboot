package app.pennypulse.core.ai.harness

import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.SlotValue
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

/** LLD 22 §10.3: renaming by chat and the topics code titles use. */
class RenameCommandTest {
    @Test fun readsTheCommandInEachLanguage() {
        val cases = mapOf(
            "rename this chat to Dec plan" to "Dec plan",
            "Rename chat to “Bike fund”." to "Bike fund",
            "please rename the chat as groceries" to "groceries",
            "call this chat Goa trip" to "Goa trip",
            "name this chat as Rent" to "Rent",
            "is chat ka naam Dec plan rakho" to "Dec plan",
            "ye chat ka naam Shaadi kharcha rakh do" to "Shaadi kharcha",
            "इस चैट का नाम दिसंबर का बजट रखो।" to "दिसंबर का बजट",
        )
        cases.forEach { (message, title) -> assertEquals(title, RenameCommand.parse(message), message) }
    }

    @Test fun leavesEverythingElseToTheUsualPath() {
        listOf(
            "rename this chat",
            "rename this chat to",
            "rename Food to Groceries",
            "rename the category food to meals",
            "call mom about 500 rent",
            "can you tell me how to rename this chat to something",
            "chat ka naam kya hai",
            "coffee 80",
        ).forEach { assertNull(RenameCommand.parse(it), it) }
    }

    @Test fun topicsComeFromTheIntentAndThePlaybookWithItsCategory() {
        val food = CategoryOption("food", "Food", false)
        val overspend = SegmentFields.Question("overspend_why", mapOf("category" to SlotValue.Id("food")))
        assertEquals("Food overspend", ChatTopics.question(overspend, listOf(food), Language.EN))
        assertEquals("Month summary", ChatTopics.question(SegmentFields.Question("month_summary"), listOf(food), Language.EN))
        assertNull(ChatTopics.question(SegmentFields.Question("something_new"), listOf(food), Language.EN))
        assertEquals("Logged 3 entries", ChatTopics.logged(3, Language.EN))
        assertEquals("Logged 1 entry", ChatTopics.logged(1, Language.HINGLISH))
    }
}
