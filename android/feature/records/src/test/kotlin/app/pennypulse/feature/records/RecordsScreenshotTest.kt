package app.pennypulse.feature.records

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.PhoneFrame
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class RecordsScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(name: String, state: RecordsUiState) {
        rule.setContent { PhoneFrame { RecordsContent(state, RecordsActions(), RecordsFixtures.zone) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private val state = RecordsFixtures.state()

    @Test fun records() = shoot("records", state)

    @Test fun recordsEmpty() = shoot("records-empty", RecordsFixtures.emptyState())

    @Test fun sheetTxn() = shoot("sheet-txn", state.copy(detail = RecordsFixtures.expenseDetail))

    @Test fun sheetTxnEdit() = shoot("sheet-txn-edit", state.copy(detail = RecordsFixtures.expenseDetail, edit = RecordsFixtures.editForm()))

    @Test fun sheetTxnTransfer() = shoot("sheet-txn-transfer", state.copy(detail = RecordsFixtures.transferDetail))
}
