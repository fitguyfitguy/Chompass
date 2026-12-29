package app.chompass.ui.home

import android.app.Application
import androidx.activity.ComponentDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.NutrientSourceKind
import app.chompass.services.grounding.DatabaseSearchResult
import app.chompass.services.grounding.FoodSuggestion
import app.chompass.services.grounding.SuggestionKind
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** Select mode in the real Add Food sheet, modal window included. */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AddFoodSelectModeTest {
    @get:Rule val composeRule = createComposeRule()

    private fun saved(name: String, kcal: Int) = FoodSuggestion.SavedFood(
        template = FoodEntry(
            name = name, calories = kcal, protein = 1.0, carbs = 1.0, fat = 1.0,
            source = FoodSource.MANUAL, timestamp = Instant.parse("2026-12-01T08:00:00Z"),
        ),
        kind = SuggestionKind.RECENT, logCount = 1, daysSince = 1, score = 1.0,
    )

    private val porridge = saved("Porridge", 240)
    private val banana = saved("Banana", 90)
    private val hit = FoodSuggestion.DatabaseHit(
        DatabaseSearchResult(NutrientSourceKind.USDA, "1", "Banana, raw", caloriesPerServing = 89.0), score = 0.5,
    )

    private var selection by mutableStateOf(FoodSelection())
    private var query by mutableStateOf("")
    private var picked = 0
    private var dismissed = 0
    private var logged: FoodSelection? = null

    private fun open() {
        composeRule.setContent {
            AddFoodSheet(
                onPhoto = {}, onNote = {}, onSavedMeals = {}, onVoice = {}, onBarcode = {}, onManual = {},
                onCopyFromDay = {},
                onDismiss = { dismissed++; selection = FoodSelection() },
                savedRows = listOf(porridge, banana),
                query = query,
                suggestions = listOf(banana, hit),
                onPickSuggestion = { picked++ },
                planningMode = true,
                selection = selection,
                onSelectionChange = { selection = it(selection) },
                onLogSelection = { logged = selection },
            )
        }
        composeRule.waitForIdle()
    }

    private fun back() {
        composeRule.runOnUiThread {
            (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun pickTwoAndLog() {
        open()
        composeRule.onNodeWithText("Select").performClick()
        composeRule.onNodeWithText("Log").assertIsNotEnabled()
        composeRule.onAllNodesWithContentDescription("Change before logging").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Plan for a day").assertCountEquals(0)

        composeRule.onNodeWithText("Porridge")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .assertIsOff().performClick().assertIsOn()
        composeRule.onNodeWithText("Combine into one meal").assertIsNotEnabled()
        composeRule.onNodeWithText("Banana").performClick()
        composeRule.onNodeWithText("Combine into one meal").assertIsEnabled()
        composeRule.onNodeWithText("2 selected", substring = true).assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeRule.onNodeWithText("330", substring = true).assertIsDisplayed()

        composeRule.onNodeWithText("Log").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(porridge, banana), logged!!.items)
        assertEquals(0, picked)
        assertEquals(1, dismissed)
    }

    @Test
    fun searchKeepsPicksAndHidesDatabaseFoods() {
        open()
        composeRule.onNodeWithText("Select").performClick()
        composeRule.onNodeWithText("Banana").performClick()
        query = "banana"
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Banana").assertIsOn()
        composeRule.onAllNodesWithText("Banana, raw").assertCountEquals(0)
        composeRule.onNodeWithText("Database foods need a portion check", substring = true).assertExists()
        query = ""
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Banana").assertIsOn()
        composeRule.onNodeWithText("Porridge").assertIsOff()
    }

    @Test
    fun selectIsReachableFromSearch() {
        query = "banana"
        open()
        composeRule.onNodeWithText("Select").performClick()
        assertTrue(selection.active)
    }

    @Test
    fun backLeavesSelectModeBeforeTheSheet() {
        open()
        composeRule.onNodeWithText("Select").performClick()
        composeRule.onNodeWithText("Banana").performClick()
        back()
        assertFalse(selection.active)
        assertEquals(0, dismissed)
        composeRule.onNodeWithText("Banana").assertIsDisplayed()
        repeat(2) { if (dismissed == 0) back() }
        assertEquals(1, dismissed)
    }

    @Test
    fun normalTapStillLogsAndCloses() {
        open()
        composeRule.onNodeWithText("Banana").performClick()
        assertEquals(1, picked)
        assertEquals(1, dismissed)
    }
}
