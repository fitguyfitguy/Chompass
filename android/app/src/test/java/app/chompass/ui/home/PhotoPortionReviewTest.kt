package app.chompass.ui.home

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.chompass.models.FoodSource
import app.chompass.services.ai.FoodAnalysis
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Portion buttons inside the real result sheet, down to what Log saves. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h2000dp")
class PhotoPortionReviewTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var saved: Pair<Double?, Int>? = null

    private fun show(source: FoodSource, preConfirmed: Boolean = false) = composeRule.setContent {
        MaterialTheme {
            FoodResultSheet(
                analysis = FoodAnalysis(
                    name = "Porridge", calories = 400, protein = 10.0, carbs = 60.0, fat = 8.0,
                    servingSizeGrams = 200.0,
                ),
                source = source,
                portionPreConfirmed = preConfirmed,
                onSave = { _, grams, _, _, _, _, edited, _, _ -> saved = grams to edited.calories },
                onDismiss = {},
            )
        }
    }

    private fun portion(symbol: String) =
        composeRule.onNodeWithContentDescription("$symbol of the estimated portion")

    @Test
    fun portionsScaleFromTheOriginalEstimate() {
        show(FoodSource.SNAP_FOOD)
        composeRule.onNodeWithText("Photo estimate").assertExists()
        portion("1").assertIsSelected()
        portion("½").performClick()
        portion("½").performClick()
        portion("½").assertIsSelected()
        portion("1").assertIsNotSelected()
        portion("1½").performClick()
        portion("1½").assertIsSelected()
        composeRule.onNodeWithText("Log").performClick()
        composeRule.runOnIdle { assertEquals(300.0 to 600, saved) }
    }

    @Test
    fun hiddenForBarcode() {
        show(FoodSource.BARCODE)
        composeRule.onNodeWithText("Photo estimate").assertDoesNotExist()
    }

    @Test
    fun hiddenWhenTheWeightWasGiven() {
        show(FoodSource.SNAP_FOOD, preConfirmed = true)
        composeRule.onNodeWithText("Photo estimate").assertDoesNotExist()
    }
}
