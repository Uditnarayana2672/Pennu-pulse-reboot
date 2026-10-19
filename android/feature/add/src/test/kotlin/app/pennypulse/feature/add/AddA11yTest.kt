package app.pennypulse.feature.add

import androidx.compose.ui.test.junit4.createComposeRule
import app.pennypulse.core.ui.preview.PhoneFrame
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class AddA11yTest {
    @get:Rule val rule = createComposeRule()

    @Test fun everyControlOnTheAddPageIsLabelledAndAtLeast48dp() {
        val today = java.time.LocalDate.parse("2026-08-11")
        rule.setContent { PhoneFrame { AddContent(AddUiState(today = today, date = today, timeLabel = "6:10 pm"), AddActions()) } }
        assertEquals(emptyList(), rule.auditTouchTargets())
    }
}
