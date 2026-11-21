package app.pennypulse.core.ai.prepare

import app.pennypulse.domain.ai.AccountOption
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.EntryOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.LearnedHint
import app.pennypulse.domain.ai.Tense
import app.pennypulse.domain.ai.Word
import app.pennypulse.domain.money.Money
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/** P13 D1, D3, D4: words with positions, tense, ids, and the option lists. Amount and date values are in the fixtures. */
class PreparerTest {
    private val today = LocalDate.parse("2026-11-22")

    @Test fun wordsKeepTheirSpansAndLosePunctuationButNotMoneyMarks() {
        val text = "auto 250, dinner ₹1,250. (rs. 90) 350/- ok?"
        val words = Tokeniser.words(text)
        assertEquals(listOf("auto", "250", "dinner", "₹1,250", "rs", "90", "350/-", "ok"), words.map { it.text })
        words.forEach { assertEquals(it.text, text.substring(it.start, it.end)) }
        assertEquals(Word("250", 5, 8), words[1])
    }

    @Test fun theTenseComesFromTheVerbsInEveryLanguage() {
        fun tense(t: String) = DateNormaliser.tense(Tokeniser.words(t))
        assertEquals(Tense.PAST, tense("kal 250 diye"))
        assertEquals(Tense.FUTURE, tense("kal 250 dena hai"))
        assertEquals(Tense.PAST, tense("I paid 250 yesterday"))
        assertEquals(Tense.PAST, tense("ordered pizza 400"))
        assertEquals(Tense.FUTURE, tense("will pay 250"))
        assertEquals(Tense.PAST, tense("कल 250 दिए"))
        assertEquals(Tense.FUTURE, tense("कल 250 देना है"))
        assertEquals(Tense.UNKNOWN, tense("kal 250"))
    }

    @Test fun candidatesGetIdsInOrderAndComputedOnesComeLast() {
        val p = Preparer.prepare(PrepareRequest("2 coffee 150 each kal", Language.EN, today))
        assertEquals(listOf("a1", "a2", "a3"), p.amounts.map { it.id })
        assertEquals(listOf(false, false, true), p.amounts.map { it.computed })
        assertEquals(0..3, p.amounts[2].words)
        assertEquals(listOf("d1", "d2"), p.dates.map { it.id })
    }

    @Test fun hindiNumberWordsAreNotReadInAnEnglishMessage() {
        assertEquals(emptyList(), Preparer.prepare(PrepareRequest("do you have teen discounts", Language.EN, today)).amounts)
        assertEquals(emptyList(), Preparer.prepare(PrepareRequest("pachas", Language.EN, today)).amounts)
        assertEquals(listOf(5_000L), Preparer.prepare(PrepareRequest("pachas", Language.HINGLISH, today)).amounts.map { it.value.minor })
    }

    @Test fun optionListsCarryTheUsersDataLearnedWordsInTheMessageAndAtMostFiveRecentEntries() {
        val learned = (1..30).map { LearnedHint("word$it", "c$it") } + LearnedHint("Rapido", "transport")
        val recent = (1..9).map { EntryOption("e$it", Money(100L * it), null, today, null) }
        val p = Preparer.prepare(
            PrepareRequest(
                "rapido 120 and word3",
                Language.EN,
                today,
                categories = listOf(CategoryOption("c1", "Food", income = false)),
                accounts = listOf(AccountOption("acc", "HDFC", isDefault = true)),
                learned = learned,
                recentEntries = recent,
            ),
        )
        assertEquals(listOf("word3", "Rapido"), p.learned.map { it.word })
        assertEquals(Preparer.MAX_RECENT, p.recentEntries.size)
        assertEquals("Food", p.categories.single().name)
        assertEquals("acc", p.accounts.single().id)
    }

    @Test fun theWorkflowShortlistRanksByWordOverlapKeepsAtMostEightAndDropsNoOverlap() {
        val cards = listOf(
            WorkflowCard("balance_all", listOf("what's my balance", "kitna paisa hai")),
            WorkflowCard("budget_status_category", listOf("food budget kitna bacha", "how much is left in my food budget")),
            WorkflowCard("spend_in_period", listOf("how much on food this week", "is hafte food pe kitna gaya")),
            WorkflowCard("streak", listOf("what's my streak")),
        ) + (1..10).map { WorkflowCard("filler$it", listOf("food $it")) }
        val list = Preparer.shortlist(Tokeniser.words("food budget kitna bacha hai"), cards)
        assertEquals("budget_status_category", list.first().id)
        assertEquals(Preparer.MAX_WORKFLOWS, list.size)
        assertTrue(list.none { it.id == "streak" })
        assertEquals(emptyList(), Preparer.shortlist(Tokeniser.words("hi"), cards))
    }
}
