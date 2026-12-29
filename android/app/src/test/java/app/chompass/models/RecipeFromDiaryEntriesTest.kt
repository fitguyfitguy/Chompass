package app.chompass.models

import org.junit.Assert.assertEquals
import org.junit.Test

/** "Make this into a recipe" on selected diary rows. */
class RecipeFromDiaryEntriesTest {
    /** A distinct value per field, so a dropped or swapped mapping fails. */
    private val allMicros = MicronutrientField.entries
        .foldIndexed(MicronutrientValues()) { i, acc, field -> acc.with(field, (i + 1).toDouble()) }

    private fun entry(name: String, mealType: String) = allMicros.applyTo(
        FoodEntry(
            name = name,
            calories = 100,
            protein = 5.0,
            carbs = 10.0,
            fat = 4.0,
            emoji = "🍞",
            source = FoodSource.MANUAL,
            mealType = mealType,
        ),
    )

    @Test
    fun `each entry becomes one ingredient with its macros and every nutrient`() {
        val entries = listOf(entry("Bread", MealType.LUNCH.id), entry("Cheese", MealType.LUNCH.id))
        val recipe = Recipe.fromDiaryEntries(entries)

        assertEquals("", recipe.name)
        assertEquals(listOf("Bread", "Cheese"), recipe.ingredients.map { it.name })
        assertEquals(200, recipe.totalCalories)
        assertEquals(10.0, recipe.totalProtein, 1e-9)
        assertEquals(20.0, recipe.totalCarbs, 1e-9)
        assertEquals(8.0, recipe.totalFat, 1e-9)
        for (ingredient in recipe.ingredients) {
            assertEquals("🍞", ingredient.emoji)
            assertEquals(1.0, ingredient.quantityScale, 0.0)
            assertEquals(allMicros, ingredient.micros)
        }
    }

    @Test
    fun `the meal type is kept only when all entries share it`() {
        val lunch = entry("Bread", MealType.LUNCH.id)
        val dinner = entry("Soup", MealType.DINNER.id)
        assertEquals(MealType.LUNCH.id, Recipe.fromDiaryEntries(listOf(lunch, lunch)).mealType)
        assertEquals(MealType.OTHER.id, Recipe.fromDiaryEntries(listOf(lunch, dinner)).mealType)
    }
}
