package app.chompass.ui.home

import android.app.Application
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.chompass.services.quickpaste.QuickPasteDraft
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #204: the "Mark as meal prep" toggle rides the time setting on the food
 * logging screens. It shows only with meal planning on, and the save carries
 * the flag so the entry lands as planned whatever the clock time says.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MealPrepToggleTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val savedDrafts = mutableListOf<QuickPasteDraft>()
    private var savedMealPrep: Boolean? = null

    private fun renderQuickPaste(planningMode: Boolean) {
        composeRule.setContent {
            val state = remember { QuickPasteState() }
            QuickPasteSheetContent(
                state = state,
                isSaving = false,
                planningMode = planningMode,
                onDismiss = {},
                onSave = { drafts, mealPrep ->
                    savedDrafts.addAll(drafts)
                    savedMealPrep = mealPrep
                },
            )
        }
    }

    @Test
    fun quickPaste_toggleOn_savesAsMealPrep() {
        renderQuickPaste(planningMode = true)
        composeRule.onNodeWithTag(QuickPasteTestTags.INPUT)
            .performTextReplacement("鸡胸肉 350kcal 蛋白质60g 脂肪8g 碳水0g")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Mark as meal prep").performScrollTo().performClick()
        composeRule.onNodeWithTag(QuickPasteTestTags.SAVE).performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(1, savedDrafts.size)
        assertEquals(true, savedMealPrep)
    }

    @Test
    fun quickPaste_toggleOff_savesNotMealPrep() {
        renderQuickPaste(planningMode = true)
        composeRule.onNodeWithTag(QuickPasteTestTags.INPUT)
            .performTextReplacement("鸡胸肉 350kcal 蛋白质60g 脂肪8g 碳水0g")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(QuickPasteTestTags.SAVE).performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(1, savedDrafts.size)
        assertEquals(false, savedMealPrep)
    }

    @Test
    fun quickPaste_planningOff_hidesToggle() {
        renderQuickPaste(planningMode = false)
        composeRule.onAllNodesWithText("Mark as meal prep").assertCountEquals(0)
    }

    @Test
    fun manualEntry_planningOn_showsToggle() {
        composeRule.setContent {
            ManualEntryDialog(
                planningMode = true,
                onDismiss = {},
                onSave = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
            )
        }
        composeRule.onNodeWithText("Mark as meal prep").assertExists()
    }

    @Test
    fun manualEntry_planningOff_hidesToggle() {
        composeRule.setContent {
            ManualEntryDialog(
                onDismiss = {},
                onSave = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
            )
        }
        composeRule.onAllNodesWithText("Mark as meal prep").assertCountEquals(0)
    }

    @Test
    fun toggleRow_mergedSemantics_announcesOneToggle() {
        composeRule.setContent {
            var checked by remember { mutableStateOf(true) }
            MealPrepToggleRow(checked = checked, onCheckedChange = { checked = it })
        }
        composeRule.onNodeWithText("Mark as meal prep").assertIsOn()
        composeRule.onNodeWithText("Mark as meal prep").performClick()
        composeRule.onNodeWithText("Mark as meal prep").assertIsOff()
    }

    @Test
    fun foodResultSheet_toggleOn_savesMealPrep() {
        var savedMealPrep: Boolean? = null
        composeRule.setContent {
            FoodResultSheet(
                analysis = app.chompass.services.ai.FoodAnalysis(
                    name = "Curry",
                    calories = 400,
                    protein = 20.0,
                    carbs = 40.0,
                    fat = 10.0,
                    servingSizeGrams = 250.0,
                ),
                planningMode = true,
                onSave = { _, _, _, _, _, _, _, _, mealPrep -> savedMealPrep = mealPrep },
                onDismiss = {},
            )
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Mark as meal prep"))
        composeRule.onNodeWithText("Mark as meal prep").performClick()
        composeRule.onNodeWithText("Log").performClick()
        assertEquals(true, savedMealPrep)
    }
}
