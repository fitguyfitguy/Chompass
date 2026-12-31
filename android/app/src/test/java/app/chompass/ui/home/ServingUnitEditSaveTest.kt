package app.chompass.ui.home

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * After the pencil added a unit, Save flushed the amount from before that edit
 * and stored other grams and calories than the sheet showed.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ServingUnitEditSaveTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val entry = FoodEntry(
        name = "Zurek",
        calories = 200,
        protein = 10.0,
        carbs = 20.0,
        fat = 8.0,
        timestamp = Instant.parse("2026-09-16T07:00:00Z"),
        source = FoodSource.MANUAL,
        mealType = "lunch",
        servingSizeGrams = 100.0,
    )
    private var saved: FoodEntry? = null

    private fun addBowlAndPickTwo() {
        composeRule.onNode(hasScrollAction() and hasScrollToIndexAction()).performScrollToNode(hasText("Quantity"))
        composeRule.onNodeWithText("Quantity").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Edit serving").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction() and hasText("g")).performTextReplacement("bowl")
        composeRule.onNode(hasSetTextAction() and hasText("100")).performTextReplacement("300")
        composeRule.onNodeWithContentDescription("Apply serving edit")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollToIndexAction() and hasAnyAncestor(hasContentDescription("wheel value", substring = true)))[0]
            .performScrollToIndex(2)
        composeRule.waitForIdle()
    }

    @Test
    fun editSheet_savesTheAmountShownAfterAUnitEdit() {
        composeRule.setContent {
            EditFoodEntrySheet(
                entry = entry,
                onReprocess = { _, _, _ -> error("no AI here") },
                onFill = { error("no AI here") },
                onSave = { updated, _ -> saved = updated },
                onDuplicate = {},
                onDelete = {},
                onDismiss = {},
            )
        }
        addBowlAndPickTwo()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        val quantity = saved!!.selectedServingQuantity!!
        assertEquals("bowl", saved!!.selectedServingUnit)
        assertEquals(quantity * 300.0, saved!!.servingSizeGrams!!, 0.5)
        assertEquals(quantity * 600.0, saved!!.calories.toDouble(), 1.0)
    }
}
