package app.chompass.ui.home

import android.app.Application
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.chompass.ui.theme.AppThemeColor
import app.chompass.ui.theme.ChompassTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Codeberg #191: the Add Food query field used to be single-line, so a long
 * description scrolled sideways and the tail stayed invisible. It now wraps to
 * about four lines and caps there; Enter still submits and never leaves a
 * newline in the query.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "de-w411dp-h941dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AddFoodQueryFieldTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun setRow(query: MutableState<String>, onAnalyze: (String) -> Unit) {
        composeRule.setContent {
            ChompassTheme(darkTheme = true, themeColor = AppThemeColor.TEAL) {
                AddFoodQueryRow(
                    query = query.value,
                    onQueryChange = { query.value = it },
                    onPhoto = {},
                    onVoice = {},
                    onBarcode = {},
                    onAnalyze = onAnalyze,
                    onNote = {},
                    onSavedMeals = {},
                    onManual = {},
                    onCopyFromDay = {},
                    onManualActive = {},
                    onQueue = {},
                    onGrounded = {},
                    queuePendingCount = 0,
                    groundedEnabled = false,
                    aiFeaturesEnabled = true,
                    barcodeEnabled = true,
                )
            }
        }
    }

    @Test
    fun longQueryGrowsToFourLinesThenStops() {
        val query = mutableStateOf("")
        setRow(query) {}

        composeRule.onNode(hasSetTextAction()).performTextReplacement(
            "Haferflocken mit Milch und Banane zum Fruehstueck, dazu ein grosser Kaffee mit viel Milchschaum"
        )
        composeRule.waitForIdle()

        val heightPx = composeRule.onNode(hasSetTextAction()).fetchSemanticsNode().size.height
        val grownFloorPx = with(composeRule.density) { 72.dp.roundToPx() }
        val fourLineCapPx = with(composeRule.density) { 121.dp.roundToPx() }
        assertTrue(
            "field height $heightPx px is outside $grownFloorPx..$fourLineCapPx px " +
                "(one-line field = 48 dp, four lines + padding = 120 dp)",
            heightPx in grownFloorPx..fourLineCapPx,
        )
    }

    @Test
    fun newlineSubmitsAndNeverStaysInTheQuery() {
        val query = mutableStateOf("")
        var analyzed: String? = null
        setRow(query) { analyzed = it }

        composeRule.onNode(hasSetTextAction()).performTextReplacement("Haferflocken\nmit Milch")
        composeRule.runOnIdle {
            assertEquals("Haferflocken mit Milch", analyzed)
            assertEquals("Haferflocken mit Milch", query.value)
        }
    }
}
