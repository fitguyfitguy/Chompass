package app.chompass.models

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Logging a recipe must keep every nutrient its ingredients carry. */
class RecipeNamedMealEntryTest {
    private val at = Instant.parse("2026-12-29T12:00:00Z")

    private fun ingredient(name: String, micros: MicronutrientValues, scale: Double = 1.0) =
        RecipeIngredient.fromFoodEntry(
            micros.applyTo(
                FoodEntry(name = name, calories = 100, protein = 5.0, carbs = 10.0, fat = 4.0, source = FoodSource.MANUAL),
            ),
        ).copy(quantityScale = scale)

    /** A distinct value per field, so a swapped mapping fails. */
    private fun allMicros() = MicronutrientField.entries
        .foldIndexed(MicronutrientValues()) { i, acc, field -> acc.with(field, (i + 1).toDouble()) }

    @Test
    fun `every nutrient is scaled and summed in the entry and kept per ingredient`() {
        val recipe = Recipe(
            name = "Bowl",
            ingredients = listOf(ingredient("A", allMicros(), scale = 2.0), ingredient("B", allMicros())),
        )
        val entry = recipe.toNamedMealEntry(at)
        MicronutrientField.entries.forEachIndexed { i, field ->
            val base = (i + 1).toDouble()
            assertEquals(field.name, base * 3, MicronutrientValues.from(entry)[field]!!, 1e-9)
            assertEquals(field.name, base * 2, MicronutrientValues.from(entry.constituents[0])[field]!!, 1e-9)
            assertEquals(field.name, base, MicronutrientValues.from(entry.constituents[1])[field]!!, 1e-9)
        }
    }

    @Test
    fun `an unknown nutrient stays unknown and a real zero stays zero`() {
        val entry = Recipe(
            name = "Tea",
            ingredients = listOf(
                ingredient("Water", MicronutrientValues(iron = 0.0)),
                ingredient("Leaves", MicronutrientValues(caffeine = 40.0)),
            ),
        ).toNamedMealEntry(at)
        assertEquals(0.0, entry.iron!!, 0.0)
        assertEquals(40.0, entry.caffeine!!, 0.0)
        assertNull(entry.zinc)
        assertNull(entry.constituents[0].caffeine)
    }

    @Test
    fun `imported recipe totals still win over the ingredient sums`() {
        val entry = Recipe(
            name = "Imported",
            ingredients = listOf(ingredient("A", allMicros())),
            nutritionSugar = 50.0,
            nutritionFiber = 60.0,
            nutritionSodium = 70.0,
        ).toNamedMealEntry(at)
        assertEquals(50.0, entry.sugar!!, 0.0)
        assertEquals(60.0, entry.fiber!!, 0.0)
        assertEquals(70.0, entry.sodium!!, 0.0)
        assertEquals(allMicros().iron!!, entry.iron!!, 0.0)
    }

    @Test
    fun `known ingredient weights are logged and an unknown one leaves the meal weight open`() {
        val oats = RecipeIngredient.fromFoodEntry(
            FoodEntry(name = "Oats", calories = 200, protein = 5.0, carbs = 30.0, fat = 4.0, source = FoodSource.MANUAL, servingSizeGrams = 50.0),
        ).copy(quantityScale = 2.0)
        val known = Recipe(name = "Bowl", ingredients = listOf(oats)).toNamedMealEntry(at)
        assertEquals(100.0, known.constituents[0].servingSizeGrams, 0.0)
        assertEquals(100.0, known.servingSizeGrams!!, 0.0)
        val mixed = Recipe(name = "Bowl", ingredients = listOf(oats, ingredient("Milk", MicronutrientValues()))).toNamedMealEntry(at)
        assertEquals(0.0, mixed.constituents[1].servingSizeGrams, 0.0)
        assertNull(mixed.servingSizeGrams)
    }

    @Test
    fun `an imported gram amount counts only for a single serving`() {
        val flour = RecipeIngredient(name = "Flour", baseCalories = 0, baseProtein = 0.0, baseCarbs = 0.0, baseFat = 0.0, amountText = "250", unitText = "g")
        assertEquals(250.0, Recipe(name = "Bread", ingredients = listOf(flour)).toNamedMealEntry(at).constituents[0].servingSizeGrams, 0.0)
        assertEquals(0.0, Recipe(name = "Bread", ingredients = listOf(flour), servingsPerRecipe = 4.0).toNamedMealEntry(at).constituents[0].servingSizeGrams, 0.0)
    }
}
