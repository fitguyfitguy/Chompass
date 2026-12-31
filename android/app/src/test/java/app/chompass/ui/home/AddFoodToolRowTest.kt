package app.chompass.ui.home

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.chompass.ui.theme.AppThemeColor
import app.chompass.ui.theme.ChompassTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The buttons under the Add Food field show their whole label, also with the trackers as a fourth. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h941dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AddFoodToolRowTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun assertLabelsWhole(labels: List<String>, trackers: Boolean) {
        composeRule.setContent {
            ChompassTheme(darkTheme = false, themeColor = AppThemeColor.TEAL) {
                Box(Modifier.padding(horizontal = 20.dp)) {
                    AddFoodQueryRow(
                        query = "", onQueryChange = {}, onPhoto = {}, onVoice = {}, onBarcode = {}, onAnalyze = {},
                        onNote = {}, onSavedMeals = {}, onManual = {}, onCopyFromDay = {}, onManualActive = {},
                        onQueue = {}, onGrounded = {}, queuePendingCount = 0, groundedEnabled = false,
                        aiFeaturesEnabled = true, barcodeEnabled = true, trackersPillVisible = trackers,
                    )
                }
            }
        }
        labels.forEach { label ->
            val layouts = mutableListOf<TextLayoutResult>()
            composeRule.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
                .config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            val text = layouts.single()
            assertFalse("$label is cut off", text.isLineEllipsized(text.lineCount - 1))
        }
        assertEquals(
            "buttons differ in height",
            1,
            labels.map { composeRule.onNodeWithText(it).fetchSemanticsNode().size.height }.distinct().size,
        )
    }

    @Test
    fun fourButtons_english() = assertLabelsWhole(listOf("Photo", "More ways", "Barcode", "Trackers"), trackers = true)

    @Test
    @Config(qualifiers = "w360dp-h720dp")
    fun fourButtons_smallPhone() = assertLabelsWhole(listOf("Photo", "More ways", "Barcode", "Trackers"), trackers = true)

    @Test
    @Config(qualifiers = "es-w411dp-h941dp")
    fun fourButtons_longLabelTakesTwoLines() =
        assertLabelsWhole(listOf("Foto", "Código de barras", "Seguimiento"), trackers = true)

    @Test
    fun threeButtons() = assertLabelsWhole(listOf("Photo", "More ways", "Barcode"), trackers = false)
}
