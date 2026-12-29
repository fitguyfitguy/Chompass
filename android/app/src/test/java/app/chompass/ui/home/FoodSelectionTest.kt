package app.chompass.ui.home

import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.MealChange
import app.chompass.models.NutrientSourceKind
import app.chompass.models.Recipe
import app.chompass.models.RecipeIngredient
import app.chompass.models.toConstituent
import app.chompass.services.grounding.DatabaseSearchResult
import app.chompass.services.grounding.FoodSuggestion
import app.chompass.services.grounding.SuggestionKind
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodSelectionTest {
    private val at = Instant.parse("2026-12-29T08:00:00Z")

    private fun saved(name: String, kcal: Int, kind: SuggestionKind = SuggestionKind.RECENT) = FoodSuggestion.SavedFood(
        template = FoodEntry(
            name = name, calories = kcal, protein = 2.0, carbs = 10.0, fat = 1.0,
            source = FoodSource.MANUAL, mealType = "dinner", servingSizeGrams = 100.0,
            timestamp = Instant.parse("2026-12-01T18:00:00Z"),
        ),
        kind = kind, logCount = 1, daysSince = 1, score = 1.0,
    )

    private val porridge = saved("Porridge", 240)
    private val banana = saved("Banana", 90)
    private val soup = FoodSuggestion.SavedRecipe(
        Recipe(
            name = "Soup",
            ingredients = listOf(RecipeIngredient(name = "Lentils", baseCalories = 300, baseProtein = 20.0, baseCarbs = 40.0, baseFat = 2.0)),
        ),
        score = 1.0,
    )
    private val hit = FoodSuggestion.DatabaseHit(
        DatabaseSearchResult(NutrientSourceKind.USDA, "1", "Oats", servingGrams = 100.0, caloriesPerServing = 380.0),
        score = 0.5,
    )

    private fun picking(vararg foods: FoodSuggestion) =
        foods.fold(FoodSelection().start(), FoodSelection::toggle)

    @Test
    fun `toggle adds, then removes, and stays in select mode`() {
        val one = picking(porridge)
        assertTrue(porridge in one)
        val none = one.toggle(porridge)
        assertEquals(0, none.count)
        assertTrue(none.active)
        assertFalse(none.canLog)
    }

    @Test
    fun `nothing is picked outside select mode`() {
        assertEquals(0, FoodSelection().toggle(porridge).count)
    }

    @Test
    fun `the same food from another tab is one pick`() {
        val asFavorite = saved(" porridge", 250, SuggestionKind.FAVORITE)
        assertTrue(asFavorite in picking(porridge))
        assertEquals(0, picking(porridge, asFavorite).count)
    }

    @Test
    fun `totals add foods and recipes`() {
        val all = picking(porridge, banana, soup)
        assertEquals(3, all.count)
        assertEquals(630, all.calories)
    }

    @Test
    fun `database hits cannot be picked`() {
        assertEquals(0, picking(hit).count)
    }

    @Test
    fun `picks survive the list they came from`() {
        // The next list holds a new object for porridge and no banana at all.
        val nextList = listOf(saved("Porridge", 240), soup)
        val picks = picking(porridge, banana)
        assertEquals(listOf(true, false), nextList.map { it in picks })
        assertEquals(330, picks.calories)
    }

    @Test
    fun `each pick becomes its own new entry in the logging slot`() {
        val entries = picking(porridge, banana, soup).toEntries(at, planned = true) { "breakfast" }
        assertEquals(listOf("Porridge", "Banana", "Soup"), entries.map { it.name })
        assertEquals(listOf(240, 90, 300), entries.map { it.calories })
        assertTrue(entries.all { it.timestamp == at && it.mealType == "breakfast" && it.planned })
        // Undo deletes by id: new ids, all different, never the saved food's.
        assertEquals(3, entries.map { it.id }.toSet().size)
        assertFalse(entries.any { it.id == porridge.template.id || it.id == banana.template.id })
    }

    @Test
    fun `the saved meal is offered to the slot rule`() {
        assertEquals("dinner", picking(porridge).toEntries(at, planned = false) { it }.single().mealType)
    }

    @Test
    fun `combining starts from the first pick and adds the rest as ingredients`() {
        assertFalse(picking(porridge).canCombine)
        val meals = picking(porridge, banana, soup).toMeals(at)
        val change = meals.drop(1).map { it.toConstituent() }.fold(MealChange.of(meals.first()), MealChange::add)
        val entry = change.toEntry("Breakfast")
        assertEquals(listOf("Porridge", "Banana", "Soup"), entry.constituents.map { it.name })
        assertEquals(630, entry.calories)
        assertEquals("porridge", entry.variantOf)
    }
}
