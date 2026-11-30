package app.pennypulse.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.components.BarFill
import app.pennypulse.core.ui.components.ButtonsPreview
import app.pennypulse.core.ui.components.ChipsPreview
import app.pennypulse.core.ui.components.ChoiceTilesPreview
import app.pennypulse.core.ui.components.DividersAndTilesPreview
import app.pennypulse.core.ui.components.FormControlsPreview
import app.pennypulse.core.ui.components.IconPickerPreview
import app.pennypulse.core.ui.components.IconsPreview
import app.pennypulse.core.ui.components.ProgressBarsPreview
import app.pennypulse.core.ui.components.SheetPreview
import app.pennypulse.core.ui.components.TagsPreview
import app.pennypulse.core.ui.components.ToastCardsPreview
import app.pennypulse.core.ui.components.ToastPulsePreview
import app.pennypulse.core.ui.components.TopBarAndToastPreview
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * One golden image per shared component (Prompt 1 Phase 3). Record with `./gradlew :core:ui:recordRoborazziDebug`,
 * verify with `./gradlew :core:ui:verifyRoborazziDebug`. 320dpi = 2x, the density of design/reference.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ComponentScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(
        name: String,
        content: @Composable () -> Unit,
    ) {
        rule.setContent(content)
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun chips() = shoot("chips") { ChipsPreview() }

    /** P17 part B: a review row whose words gave a time shows the line under its note ("Around 1 pm · from your words"). */
    @Test fun reviewRowTimeLine() = shoot("review-row-time") {
        app.pennypulse.core.ui.components.ReviewForm(
            rows = listOf(
                app.pennypulse.core.ui.components.ReviewRowUi(
                    "r1",
                    "180",
                    categoryLabel = "Food",
                    categoryIcon = "tabler:tools-kitchen-2",
                    note = "lunch",
                    time = app.pennypulse.domain.behaviour.StatedTime.Approx(java.time.LocalTime.of(13, 0)),
                    daypart = app.pennypulse.domain.behaviour.Daypart.LUNCH,
                ),
                app.pennypulse.core.ui.components.ReviewRowUi("r2", "120", categoryLabel = "Transport", categoryIcon = "tabler:car", note = "auto"),
            ),
            totalText = "₹300",
            saveCount = 2,
            actions = app.pennypulse.core.ui.components.ReviewFormActions(),
        )
    }

    /** A form with no logged entry (here money that came back) counts changes and shows no total. */
    @Test fun reviewChoiceOnly() = shoot("review-choice-only") {
        app.pennypulse.core.ui.components.ReviewForm(
            rows = listOf(
                app.pennypulse.core.ui.components.ReviewRowUi(
                    "r1",
                    "",
                    kind = app.pennypulse.core.ui.components.ReviewRowKind.CHOICE,
                    title = "₹200 on 3 Nov came back for the ₹900 payment on 2 Nov",
                ),
            ),
            totalText = "₹0",
            saveCount = 1,
            actions = app.pennypulse.core.ui.components.ReviewFormActions(),
        )
    }

    @Test fun tags() = shoot("tags") { TagsPreview() }

    @Test fun progressBarWithPaceMarker() = shoot("progress-bars") { ProgressBarsPreview() }

    @Test fun rowDividerAndIconTile() = shoot("dividers-and-tiles") { DividersAndTilesPreview() }

    @Test fun buttons() = shoot("buttons") { ButtonsPreview() }

    @Test fun bottomSheetScaffold() = shoot("bottom-sheet") { SheetPreview() }

    @Test fun tablerIcons() = shoot("icons") { IconsPreview() }

    @Test fun formControls() = shoot("form-controls") { FormControlsPreview() }

    @Test fun choiceTiles() = shoot("choice-tiles") { ChoiceTilesPreview() }

    @Test fun topBarAndToast() = shoot("top-bar-and-toast") { TopBarAndToastPreview() }

    @Test fun toastPulse() = shoot("toast-pulse") { ToastPulsePreview() }

    @Test fun toastCards() = shoot("toast-cards") { ToastCardsPreview() }

    @Test fun iconPicker() = shoot("icon-picker") { IconPickerPreview() }

    @Test fun barFillEnumIsStable() = org.junit.Assert.assertEquals(listOf(BarFill.Plain, BarFill.Hatch, BarFill.Ramp), BarFill.entries)
}
