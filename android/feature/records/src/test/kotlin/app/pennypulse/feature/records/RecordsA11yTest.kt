package app.pennypulse.feature.records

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
class RecordsA11yTest {
    @get:Rule val rule = createComposeRule()

    private val base = RecordsUiState(data = RecordsFixtures.data(), today = RecordsFixtures.today)

    @Test fun everyControlOnTheListIsLabelledAndAtLeast48dp() {
        rule.setContent { PhoneFrame { RecordsContent(base, RecordsActions()) } }
        assertEquals(emptyList(), rule.auditTouchTargets())
    }

    @Test fun theTransactionSheetToo() {
        val row = base.data!!.model.days.flatMap { it.rows }.first()
        rule.setContent { PhoneFrame { RecordsContent(base.copy(selected = row), RecordsActions()) } }
        assertEquals(emptyList(), rule.auditTouchTargets())
    }
}
