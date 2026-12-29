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
}
