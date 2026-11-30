package app.pennypulse.core.ai.prepare

import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Language
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** Which of the user's categories a word means. Found on a phone on 29 Nov 2026: "excluding EMI" left only one of three EMIs out. */
class CategoryWordsTest {
    private val categories = listOf(
        "food" to "Food",
        "pet" to "Pet Food",
        "loans" to "EMI & Loans",
        "bank" to "HDFC Bank EMI",
        "view" to "Money view EMI",
        "premium" to "Insurance Premium",
        "rent" to "Rent",
        "parents" to "Parents",
    ).map { (id, name) -> CategoryOption(id, name, false) }

    private val emis = setOf("loans", "bank", "view")

    private fun frame(text: String, language: Language = Language.EN) = checkNotNull(
        FrameParser.parse(Preparer.prepare(PrepareRequest(text, language, LocalDate.parse("2026-11-29"), categories))),
        { text },
    ).frame

    @Test fun excludingAWordLeavesOutEveryCategoryItNames() {
        assertEquals(emis, frame("Where did I overspend this month excluding EMI?").exclusions.categoryIds)
        assertEquals(emis, frame("Is mahine kahan zyada kharch hua EMI chhod ke?", Language.HINGLISH).exclusions.categoryIds)
        assertEquals(emis, frame("इस महीने EMI छोड़कर कहाँ ज़्यादा खर्च हुआ?", Language.HI).exclusions.categoryIds)
        assertEquals(emis + "rent", frame("Where did I overspend apart from EMI and rent?").exclusions.categoryIds)
        assertEquals(emptySet(), frame("Where did I overspend apart from EMI?").categoryIds)
    }

    @Test fun aFullNameLeavesOutOnlyThatCategory() {
        assertEquals(setOf("view"), frame("Where did I overspend excluding Money view EMI?").exclusions.categoryIds)
        assertEquals(setOf("bank"), frame("Where did I overspend excluding HDFC Bank EMI?").exclusions.categoryIds)
    }

    @Test fun askingAboutAWordCoversEveryCategoryItNamesUnlessOneIsCalledExactlyThat() {
        assertEquals(emis, frame("How much did I spend on EMI this month?").categoryIds)
        assertEquals(setOf("food"), frame("Why is food so high?").categoryIds)
        assertEquals(setOf("pet"), frame("Why is pet food so high?").categoryIds)
    }

    /** An everyday word belongs to a category only by a whole word of its name: "premium" holds no EMI and "Parents" no rent. */
    @Test fun anEverydayWordNeedsAWholeWordOfTheName() {
        assertEquals(setOf("rent"), frame("Where did I overspend excluding kiraya?").exclusions.categoryIds)
        assertEquals(emis, frame("Where did I overspend excluding kist?").exclusions.categoryIds)
    }

    /** "Money" in a question is money, not the lender in a category's name. */
    @Test fun theWordMoneyAloneNamesNoCategory() {
        assertEquals(emptySet(), frame("Where did most of my money go this month?").categoryIds)
    }
}
