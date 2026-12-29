package app.chompass.ui.home

import android.app.Application
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.services.ai.FoodAnalysis
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Toolbar menu and the Save / Correct with AI pair of the edit sheet. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditFoodEntrySheetActionsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val entry = FoodEntry(
        name = "Porridge",
        calories = 300,
        protein = 10.0,
        carbs = 50.0,
        fat = 6.0,
        timestamp = Instant.parse("2026-09-16T07:00:00Z"),
        source = FoodSource.SNAP_FOOD,
        imageFilename = "missing.jpg",
        customNote = "small bowl",
        mealType = "breakfast",
    )
    private var saved: FoodEntry? = null
    private var duplicated: FoodEntry? = null
    private var deletes = 0
    private var aiCalls = 0

    private fun render(entry: FoodEntry = this.entry, planningMode: Boolean = false) = composeRule.setContent {
        EditFoodEntrySheet(
            entry = entry,
            planningMode = planningMode,
            onReprocess = { _, _, _ -> aiCalls++; analysis() },
            onFill = { aiCalls++; analysis() },
            onSave = { updated, _ -> saved = updated },
            onDuplicate = { duplicated = it },
            onDelete = { deletes++ },
            onDismiss = {},
        )
    }

    private fun analysis() = FoodAnalysis(
        name = "Porridge", calories = 420, protein = 12.0, carbs = 60.0, fat = 9.0, servingSizeGrams = 300.0,
    )

    private fun editNote() {
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Reanalyze"))
        composeRule.onNodeWithText("Reanalyze").performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("small bowl"))
        composeRule.onNode(hasText("small bowl") and hasSetTextAction()).performTextReplacement("large bowl")
    }

    @Test
    fun changedNote_savesWithoutAi() {
        render()
        editNote()
        composeRule.onNodeWithText("Correct with AI").assertExists()
        composeRule.onNodeWithText("Save").performClick()
        assertEquals("large bowl", saved?.customNote)
        assertEquals(entry.id, saved?.id)
        assertEquals(0, aiCalls)
    }

    @Test
    fun changedNote_correctWithAiStillReprocesses() {
        render()
        composeRule.onNodeWithText("Correct with AI").assertDoesNotExist()
        editNote()
        composeRule.onNodeWithText("Correct with AI").performClick()
        composeRule.waitForIdle()
        assertEquals(1, aiCalls)
        assertNull(saved)
        composeRule.onNodeWithText("Save").performClick()
        assertEquals(420, saved?.calories)
        assertEquals("large bowl", saved?.customNote)
    }

    @Test
    fun duplicate_takesUnsavedEditsAndDoesNotSave() {
        render()
        composeRule.onNode(hasText("Porridge") and hasSetTextAction()).performTextReplacement("Porridge with banana")
        composeRule.onNodeWithContentDescription("More actions").performClick()
        composeRule.onNodeWithText("Duplicate").performClick()
        assertEquals("Porridge with banana", duplicated?.name)
        assertNull(saved)
    }

    @Test
    fun plannedEntry_saveKeepsTheFlagAndTheCopyIsEaten() {
        render(entry.copy(planned = true), planningMode = true)
        composeRule.onNodeWithText("Save").performClick()
        assertEquals(true, saved?.planned)

        composeRule.onNodeWithContentDescription("More actions").performClick()
        composeRule.onNodeWithText("Duplicate").performClick()
        val now = Instant.parse("2026-09-15T12:00:00Z")
        val copy = duplicated!!.duplicatedAsEatenNow(now, "lunch")
        assertEquals(false, copy.planned)
        assertEquals(now, copy.timestamp)
        assertEquals("lunch", copy.mealType)
    }

    @Test
    fun delete_runsOnceAndHiddenActionsStayOut() {
        render()
        composeRule.onNodeWithContentDescription("More actions").performClick()
        composeRule.onNodeWithText("Copy to day").assertDoesNotExist()
        composeRule.onNodeWithText("Delete").performClick()
        assertEquals(1, deletes)
        assertTrue(saved == null && duplicated == null)
    }
}
