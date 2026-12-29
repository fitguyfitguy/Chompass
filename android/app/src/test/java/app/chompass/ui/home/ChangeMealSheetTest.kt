package app.chompass.ui.home

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.chompass.AppContainer
import app.chompass.ChompassApp
import app.chompass.data.FreshDataStoreRule
import app.chompass.models.FoodConstituent
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

/** Today's porridge: remove berries, tap Banana, Log. No typing, no AI. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChangeMealSheetTest {
    @get:Rule(order = 0) val freshDataStore = FreshDataStoreRule()
    @get:Rule(order = 1) val composeRule = createComposeRule()

    private fun row(name: String, kcal: Int) =
        FoodConstituent(name = name, calories = kcal, protein = 1.0, carbs = 1.0, fat = 1.0, servingSizeGrams = 50.0)

    private fun meal(name: String, vararg rows: FoodConstituent) = FoodEntry(
        name = name, calories = rows.sumOf { it.calories }, protein = 2.0, carbs = 2.0, fat = 2.0,
        source = FoodSource.MANUAL, servingSizeGrams = 100.0, constituents = rows.toList(),
        timestamp = Instant.parse("2026-12-01T08:00:00Z"),
    )

    private fun container(): AppContainer {
        // Attached but not created: onCreate would start process-wide observers.
        val app = ChompassApp()
        ReflectionHelpers.callInstanceMethod<Unit>(
            app,
            "attachBaseContext",
            ReflectionHelpers.ClassParameter.from(Context::class.java, RuntimeEnvironment.getApplication()),
        )
        return AppContainer(app)
    }

    private val berries = meal("Porridge with berries", row("Oats", 200), row("Berries", 40))
    private val banana = meal("Porridge with banana", row("Oats", 200), row("Banana", 90))
    private var logged: FoodEntry? = null

    private fun open(): AppContainer {
        val container = container()
        runBlocking { container.prefs.replaceAllFoodEntries(listOf(berries, banana)) }
        composeRule.setContent {
            ChangeMealSheet(container, berries, aiFeaturesEnabled = false, onLog = { logged = it }, onDismiss = {})
        }
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithContentDescription("Add Banana").fetchSemanticsNodes().isNotEmpty()
        }
        return container
    }

    @Test
    fun swapToppingAndLog() {
        val container = open()
        composeRule.onNodeWithContentDescription("Remove Berries").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Add Banana").performScrollTo().performClick()
        assertNull(logged)
        composeRule.onNodeWithText("Log").performClick()
        composeRule.waitUntil(10_000) { logged != null }
        assertEquals(290, logged!!.calories)
        assertEquals("Porridge with Banana", logged!!.name)
        assertEquals("porridge with berries", logged!!.variantOf)
        // The sheet itself writes nothing.
        assertEquals(listOf(berries, banana).toSet(), runBlocking { container.prefs.foodEntries.first() }.toSet())
    }

    @Test
    fun removingTheLastRowDisablesLog() {
        open()
        composeRule.onNodeWithContentDescription("Remove Berries").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Remove Oats").performScrollTo().performClick()
        composeRule.onNodeWithText("Log").assertIsNotEnabled()
    }
}
