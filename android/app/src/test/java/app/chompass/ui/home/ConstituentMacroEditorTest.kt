package app.chompass.ui.home

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.chompass.models.FoodConstituent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A hand-added ingredient starts at 0 kcal; the macro line must open the
 * kcal/P/C/F editor and write the values back through onRowsChange so the
 * review sheet's meal totals can recompute.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "en-w411dp-h914dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ConstituentMacroEditorTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun macroLineEditorWritesKcalAndMacros() {
        var rows = listOf(
            FoodConstituent(
                name = "Bread",
                calories = 0,
                protein = 0.0,
                carbs = 0.0,
                fat = 0.0,
                servingSizeGrams = 50.0,
            ),
        )
        composeRule.setContent {
            MaterialTheme {
                ConstituentsSection(
                    rows = rows,
                    expanded = true,
                    onExpandedChange = {},
                    onRowsChange = { rows = it },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Edit").performClick()
        composeRule.onNodeWithContentDescription("Calories").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Calories").performTextReplacement("250")
        composeRule.onNodeWithContentDescription("Protein").performTextReplacement("9")
        composeRule.onNodeWithContentDescription("Carbs").performTextReplacement("30")
        composeRule.onNodeWithContentDescription("Fat").performTextReplacement("3.5")
        composeRule.onNodeWithText("Save").performClick()

        composeRule.runOnIdle {
            val row = rows.single()
            assertEquals(250, row.calories)
            assertEquals(9.0, row.protein, 0.001)
            assertEquals(30.0, row.carbs, 0.001)
            assertEquals(3.5, row.fat, 0.001)
        }
    }
}
