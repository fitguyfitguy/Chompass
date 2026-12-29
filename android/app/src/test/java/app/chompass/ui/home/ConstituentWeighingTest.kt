package app.chompass.ui.home

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.chompass.models.FoodConstituent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The first weight of a 0 g row does not scale its nutrition; the next one does. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "en-w411dp-h914dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ConstituentWeighingTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var rows by mutableStateOf(
        listOf(FoodConstituent(name = "Bread", calories = 200, protein = 8.0, carbs = 40.0, fat = 2.0, servingSizeGrams = 0.0)),
    )

    @Before
    fun setUp() {
        composeRule.setContent {
            MaterialTheme {
                ConstituentsSection(rows = rows, expanded = true, onExpandedChange = {}, onRowsChange = { rows = it })
            }
        }
        toggleCard()
    }

    private fun toggleCard() {
        composeRule.onNodeWithText("Quantity").performClick()
        composeRule.waitForIdle()
    }

    private fun wheelTo(index: Int): FoodConstituent {
        composeRule.onAllNodes(hasScrollToIndexAction())[0].performScrollToIndex(index)
        composeRule.waitForIdle()
        return rows.single()
    }

    @Test
    fun wheelPassesValuesWithoutScalingUntilTheCardCloses() {
        val passing = wheelTo(3)
        assertTrue(passing.servingSizeGrams > 0)
        assertEquals(200, passing.calories)
        val set = wheelTo(12)
        assertTrue(set.servingSizeGrams > passing.servingSizeGrams)
        assertEquals(200, set.calories)

        toggleCard()
        toggleCard()
        val changed = wheelTo(6)
        assertEquals(200 * changed.servingSizeGrams / set.servingSizeGrams, changed.calories.toDouble(), 1.0)
        assertTrue(changed.calories < 200)
    }

    @Test
    fun typedWeightCountsOnceItIsCommitted() {
        composeRule.onAllNodesWithText("0")[0].performClick()
        composeRule.waitForIdle()
        fun field() = composeRule.onAllNodes(hasSetTextAction())[1]
        for (typed in listOf("1", "10", "100")) field().performTextReplacement(typed)
        composeRule.runOnIdle { assertEquals(200, rows.single().calories) }
        field().performImeAction()
        composeRule.runOnIdle {
            assertEquals(100.0, rows.single().servingSizeGrams, 0.0)
            assertEquals(200, rows.single().calories)
        }
        field().performTextReplacement("50")
        field().performImeAction()
        composeRule.runOnIdle {
            assertEquals(50.0, rows.single().servingSizeGrams, 0.0)
            assertEquals(100, rows.single().calories)
        }
    }
}
