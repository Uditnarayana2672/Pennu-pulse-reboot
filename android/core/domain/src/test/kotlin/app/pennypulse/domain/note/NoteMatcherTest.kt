package app.pennypulse.domain.note

import app.pennypulse.domain.money.Money
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class NoteMatcherTest {
    private fun rec(id: String, item: String, rupees: Long) = NoteRecord(id, item, Money(rupees * 100))

    private fun item(item: String, rupees: Long?) = NoteItem(item, rupees?.let { Money(it * 100) })

    /** Udit's example: eggs and maggie stay, soup is corrected on the same record, biryani is new. */
    @Test fun aCorrectedAmountUpdatesTheSameRecordAndANewItemIsAdded() {
        val old = listOf(rec("1", "eggs", 25), rec("2", "maggie", 150), rec("3", "soup", 2000))
        val new = listOf(item("eggs", 25), item("maggie", 150), item("soup", 200), item("chicken biryani", 200))
        val m = NoteMatcher.match(old, new)
        assertEquals(mapOf(0 to "1", 1 to "2", 2 to "3"), m.matched.mapValues { it.value.txnId })
        assertEquals(listOf(3), m.added)
        assertEquals(emptyList(), m.removed)
    }

    @Test fun aSpellingFixOrARenameKeepsTheRecord() {
        val old = listOf(rec("1", "magi", 20), rec("2", "tea", 10))
        val m = NoteMatcher.match(old, listOf(item("maggie", 20), item("chai", 10)))
        assertEquals(mapOf(0 to "1", 1 to "2"), m.matched.mapValues { it.value.txnId })
    }

    @Test fun anErasedItemIsRemovedAndAnUnrelatedOneIsNotTakenForIt() {
        val m = NoteMatcher.match(listOf(rec("1", "soup", 150)), listOf(item("auto", 60)))
        assertEquals(listOf(0), m.added)
        assertEquals(listOf("1"), m.removed.map { it.txnId })
    }

    @Test fun anItemWhosePriceIsBeingRetypedKeepsItsRecord() {
        val m = NoteMatcher.match(listOf(rec("1", "maggie", 150)), listOf(item("maggie", null)))
        assertEquals("1", m.matched[0]?.txnId)
    }

    @Test fun unchangedLinesAreNotReadAgainAndRetryLinesAre() {
        val stored = listOf(NoteLine("eggs 25"), NoteLine("soup 40", retry = true), NoteLine("old line"))
        val diff = NoteLineDiff.of(stored, "eggs 25\n\n  soup 40 \nauto 60")
        assertEquals(listOf("soup 40", "auto 60"), diff.changed)
        assertNull(diff.current[1].second)
        assertEquals(listOf("soup 40", "old line"), diff.gone.map { it.text })
    }
}
