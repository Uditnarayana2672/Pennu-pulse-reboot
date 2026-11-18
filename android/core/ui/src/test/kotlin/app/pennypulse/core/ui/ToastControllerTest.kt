package app.pennypulse.core.ui

import app.pennypulse.core.ui.components.ToastController
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/** B3 / B4: a new save replaces the toast at once (a running pulse is cancelled, never queued), and a tap swaps in the reason. */
class ToastControllerTest {
    @Test fun aNewToastReplacesTheOldOneWithANewId() {
        val toast = ToastController()
        toast.show("Saved · Food ₹260", "HDFC · ₹740 left", pulse = true)
        val first = toast.current!!
        toast.show("Saved · Food ₹120", "HDFC · ₹620 left", pulse = true)
        val second = toast.current!!
        assertTrue(second.id > first.id, "a new id restarts the timer and the pulse")
        assertEquals("Saved · Food ₹120", second.title)
    }

    @Test fun tappingShowsTheReasonInPlaceOfTheSecondLineAndKeepsTheTitle() {
        val toast = ToastController()
        toast.show("Saved · Food ₹260", "Food now 82% used", why = "This save took Food past 80% of its limit for the month.", pulse = true)
        val shown = toast.current!!
        toast.explain()
        val explained = toast.current!!
        assertEquals("Saved · Food ₹260", explained.title)
        assertEquals("This save took Food past 80% of its limit for the month.", explained.subtitle)
        assertNull(explained.why)
        assertEquals(false, explained.pulse, "the explanation does not pulse again")
        assertTrue(explained.id > shown.id, "the toast stays up for another full stretch")
        toast.explain()
        assertEquals(explained, toast.current, "a second tap changes nothing")
    }

    @Test fun aToastWithNoReasonIgnoresTaps() {
        val toast = ToastController()
        toast.explain()
        assertNull(toast.current)
        toast.show("Updated", "Saved")
        val before = toast.current
        toast.explain()
        assertEquals(before, toast.current)
    }
}
