package app.chompass.ui.home

import android.content.Context
import android.os.Looper
import androidx.lifecycle.viewModelScope
import app.chompass.AppContainer
import app.chompass.ChompassApp
import app.chompass.data.FreshDataStoreRule
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.Recipe
import app.chompass.models.RecipeIngredient
import app.chompass.services.grounding.FoodSuggestion
import app.chompass.services.grounding.SuggestionKind
import java.time.Instant
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** The write behind select mode's Log, against the real diary store. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class LogFoodSelectionTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()

    private fun food(name: String, kcal: Int) = FoodEntry(
        name = name, calories = kcal, protein = 1.0, carbs = 1.0, fat = 1.0,
        source = FoodSource.MANUAL, timestamp = Instant.parse("2026-12-01T08:00:00Z"),
    )

    private fun row(entry: FoodEntry) =
        FoodSuggestion.SavedFood(entry, SuggestionKind.RECENT, logCount = 1, daysSince = 1, score = 1.0)

    private fun waitUntil(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!done()) {
            check(System.currentTimeMillis() < end) { "timed out: $what" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    /** Runs [block] off the main thread: a store write in flight needs the main looper to finish. */
    private fun <T> offMain(block: suspend () -> T): T {
        val work = CoroutineScope(Dispatchers.IO).async { block() }
        waitUntil("store") { work.isCompleted }
        return runBlocking { work.await() }
    }

    private fun container(): AppContainer {
        val app = ChompassApp()
        ReflectionHelpers.callInstanceMethod<Unit>(
            app,
            "attachBaseContext",
            ReflectionHelpers.ClassParameter.from(Context::class.java, RuntimeEnvironment.getApplication()),
        )
        return AppContainer(app)
    }

    @Test
    fun `a double tap logs once and undo removes only those entries`() {
        val container = container()
        val porridge = food("Porridge", 240)
        val banana = food("Banana", 90)
        offMain {
            container.prefs.fastingSession.first()
            container.prefs.replaceAllFoodEntries(listOf(porridge, banana))
        }
        fun diary() = offMain { container.prefs.foodEntries.first() }
        val vm = HomeViewModel(container)
        try {
            vm.updateFoodSelection { it.start().toggle(row(porridge)).toggle(row(banana)) }
            val acks = mutableListOf<List<FoodEntry>>()
            repeat(2) { vm.logFoodSelection(onLogged = { acks += it }, onFailed = { error("failed") }) }
            assertFalse(vm.foodSelection.value.active)
            waitUntil("log") { acks.isNotEmpty() }
            assertEquals(listOf("Porridge", "Banana"), acks.single().map { it.name })
            assertEquals(4, diary().size)
            assertTrue(diary().map { it.id }.containsAll(acks.single().map { it.id }))

            vm.deleteEntries(acks.single())
            waitUntil("undo") { diary().size == 2 }
            assertEquals(setOf(porridge.id, banana.id), diary().map { it.id }.toSet())
        } finally {
            vm.viewModelScope.cancel()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun `a logged recipe is reported and undo removes it`() {
        val container = container()
        offMain { container.prefs.fastingSession.first() }
        fun diary() = offMain { container.prefs.foodEntries.first() }
        val vm = HomeViewModel(container)
        try {
            val acks = mutableListOf<List<FoodEntry>>()
            val recipe = Recipe(
                name = "Tofu soba",
                ingredients = listOf(
                    RecipeIngredient(name = "Tofu", baseCalories = 200, baseProtein = 20.0, baseCarbs = 4.0, baseFat = 12.0),
                ),
            )
            vm.logRecipe(recipe) { acks += it }
            waitUntil("log") { acks.isNotEmpty() }
            assertEquals(listOf("Tofu soba"), diary().map { it.name })

            vm.deleteEntries(acks.single())
            waitUntil("undo") { diary().isEmpty() }
        } finally {
            vm.viewModelScope.cancel()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun `foods picked for the meal being built stay out of the diary`() {
        val container = container()
        val porridge = food("Porridge", 240)
        val soup = Recipe(
            name = "Soup",
            ingredients = listOf(
                RecipeIngredient(name = "Lentils", baseCalories = 300, baseProtein = 18.0, baseCarbs = 40.0, baseFat = 2.0),
            ),
        )
        offMain { container.prefs.fastingSession.first() }
        val vm = HomeViewModel(container)
        try {
            fun meal() = vm.ui.value.progressiveMeal?.items.orEmpty().map { it.analysis.name to it.analysis.calories }

            vm.addEntriesToMeal(listOf(porridge))
            waitUntil("saved food") { meal().size == 1 }
            vm.updateFoodSelection {
                it.start().toggle(row(porridge)).toggle(FoodSuggestion.SavedRecipe(soup, score = 1.0))
            }
            repeat(2) { vm.addFoodSelectionToMeal() }
            waitUntil("selection") { meal().size >= 3 }
            vm.saveManualEntry("Bread", 100, 3.0, 20.0, 1.0, logTime = LocalTime.NOON, barcode = "4006381333931", toMeal = true)
            waitUntil("manual entry") { meal().size >= 4 }

            assertEquals(listOf("Porridge" to 240, "Porridge" to 240, "Soup" to 300, "Bread" to 100), meal())
            assertEquals("4006381333931", vm.ui.value.progressiveMeal?.items?.last()?.analysis?.barcode)
            assertTrue(vm.ui.value.showProgressiveMealSheet)
            assertTrue(offMain { container.prefs.foodEntries.first() }.isEmpty())

            waitUntil("idle") { !vm.ui.value.saving }
            vm.logProgressiveMeal()
            waitUntil("log meal") { offMain { container.prefs.foodEntries.first() }.size == 4 }
        } finally {
            vm.viewModelScope.cancel()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
