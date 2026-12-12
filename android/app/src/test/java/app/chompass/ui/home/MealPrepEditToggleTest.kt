package app.chompass.ui.home

import android.app.Application
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.services.ai.FoodAnalysis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.util.UUID

/**
 * #204 edit-sheet toggle. Plain Application: the sheet's image store is a safe
 * cast, so the test does not need the real ChompassApp (whose debug seed opens
 * the AndroidKeyStore, unavailable under Robolectric).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MealPrepEditToggleTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var saved: FoodEntry? = null

    private fun entry(timestamp: Instant) = FoodEntry(
        id = UUID.randomUUID(),
        name = "Curry",
        calories = 400,
        protein = 20.0,
        carbs = 40.0,
        fat = 10.0,
        timestamp = timestamp,
        source = FoodSource.MANUAL,
        mealType = "lunch",
    )

    private fun render(entry: FoodEntry) {
        composeRule.setContent {
            EditFoodEntrySheet(
                entry = entry,
                planningMode = true,
                onReprocess = { _, _, _ -> sampleAnalysis() },
                onFill = { sampleAnalysis() },
                onSave = { updated, _ -> saved = updated },
                onDismiss = {},
            )
        }
    }

    private fun sampleAnalysis() = FoodAnalysis(
        name = "Curry",
        calories = 400,
        protein = 20.0,
        carbs = 40.0,
        fat = 10.0,
        servingSizeGrams = 250.0,
    )

    @Test
    fun editSheet_toggleOn_pastEntrySavesPlanned() {
        render(entry(Instant.parse("2026-09-16T12:00:00Z")))
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Mark as meal prep"))
        composeRule.onNodeWithText("Mark as meal prep").performClick()
        composeRule.onNodeWithText("Save").performClick()
        assertTrue(saved?.planned == true)
    }

    @Test
    fun editSheet_toggleOff_futureEntryStillSavesPlanned() {
        render(entry(Instant.parse("2027-01-10T12:00:00Z")))
        composeRule.onNodeWithText("Save").performClick()
        assertEquals(true, saved?.planned)
    }
}
