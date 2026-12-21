package app.chompass.ui.progress

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Codeberg #231: `AnimatedVisibility` places each child at the origin, so
 * while Advanced was open in the weight and body-fat dialogs the hour and
 * minute fields drew on top of the date wheels. One column keeps the wheels
 * above the time fields.
 */
@RunWith(AndroidJUnit4::class)
// Tall enough for the weight dialog with Advanced open: in a shorter window the
// scrollable dialog leaves the time fields below the fold unplaced (zero bounds).
@Config(sdk = [34], application = Application::class, qualifiers = "w340dp-h1280dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProgressDialogsTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** Opens Advanced and checks the hour and minute fields against every wheel. */
    private fun assertTimeFieldsSitBelowTheWheels() {
        composeRule.onNodeWithText("Advanced").performClick()
        composeRule.waitForIdle()

        // Wheel containers expose their centre value as a state description
        // (WheelPickerA11yTest); that covers the weight wheels and the three
        // date wheels alike.
        val wheels = composeRule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        val wheelsBottom = wheels.maxOf { it.boundsInRoot.bottom }
        assertTrue("the dialog must show wheels", wheelsBottom > 0f)

        val fields = composeRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes()
            .sortedBy { it.boundsInRoot.left }
        val laidOut = fields.map { it.boundsInRoot }
        assertEquals("hour and minute fields", 2, fields.size)
        for (field in laidOut) {
            assertTrue(
                "a time field drew over the wheels (fields=$laidOut, wheels.bottom=$wheelsBottom)",
                field.top >= wheelsBottom - 1f,
            )
        }
        val (hour, minute) = fields
        assertTrue(
            "minute must sit beside hour (hour.right=${hour.boundsInRoot.right}, minute.left=${minute.boundsInRoot.left})",
            minute.boundsInRoot.left >= hour.boundsInRoot.right - 1f,
        )
    }

    @Test
    fun weightDialogKeepsTimeFieldsBelowDateWheels() {
        composeRule.setContent {
            MaterialTheme {
                AddWeightDialog(
                    useMetric = true,
                    initialKg = 80.0,
                    onUnitChange = {},
                    onDismiss = {},
                    onSubmit = { _, _ -> },
                )
            }
        }
        assertTimeFieldsSitBelowTheWheels()
    }

    @Test
    fun bodyFatDialogKeepsTimeFieldsBelowDateWheels() {
        composeRule.setContent {
            MaterialTheme {
                AddBodyFatDialog(
                    initialFraction = 0.2,
                    onDismiss = {},
                    onSubmit = { _, _ -> },
                )
            }
        }
        assertTimeFieldsSitBelowTheWheels()
    }
}
