package app.chompass.models

import app.chompass.services.ai.FoodAnalysis
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Changing a saved meal before it is logged. */
class MealChangeTest {
    private fun row(name: String, kcal: Int, grams: Double, potassium: Double? = null) = FoodConstituent(
        name = name, calories = kcal, protein = 2.0, carbs = 10.0, fat = 1.0,
        servingSizeGrams = grams, potassium = potassium,
    )

    private val oats = row("Oats", 200, 50.0, potassium = 100.0)
    private val berries = row("Berries", 40, 80.0, potassium = 60.0)
    private val banana = row("Banana", 90, 100.0, potassium = 350.0)

    private val porridge = FoodEntry(
        name = "Porridge with berries", calories = 240, protein = 4.0, carbs = 20.0, fat = 2.0,
        source = FoodSource.SNAP_FOOD, servingSizeGrams = 130.0, potassium = 160.0,
        constituents = listOf(oats, berries), imageFilename = "old.jpg", customNote = "small bowl",
        timestamp = Instant.parse("2026-12-01T08:00:00Z"),
    )

    @Test
    fun `swapping a topping changes totals, weight and micronutrients`() {
        val change = MealChange.of(porridge).remove(1).add(banana)
        val entry = change.toEntry("Porridge with Banana")
        assertEquals(290, entry.calories)
        assertEquals(150.0, entry.servingSizeGrams!!, 1e-9)
        assertEquals(450.0, entry.potassium!!, 1e-9)
        assertEquals(listOf("Oats", "Banana"), entry.constituents.map { it.name })
    }

    @Test
    fun `the original is not overwritten and its photo and note stay with it`() {
        val before = porridge.copy()
        val entry = MealChange.of(porridge).remove(1).toEntry("Porridge")
        assertEquals(before, porridge)
        assertNotEquals(porridge.id, entry.id)
        assertEquals("porridge with berries", entry.variantOf)
        assertNull(entry.imageFilename)
        assertNull(entry.customNote)
    }

    @Test
    fun `a variant of a variant links to the first base`() {
        val entry = MealChange.of(porridge.copy(variantOf = "porridge")).remove(1).toEntry("Plain")
        assertEquals("porridge", entry.variantOf)
    }

    @Test
    fun `an unchanged mix keeps the saved values`() {
        val odd = porridge.copy(calories = 777)
        val entry = MealChange.of(odd).toEntry(odd.name)
        assertEquals(odd, entry)
    }

    @Test
    fun `a planned template is logged as eaten`() {
        val planned = porridge.copy(planned = true)
        assertFalse(MealChange.of(planned).toEntry(planned.name).planned)
        assertFalse(MealChange.of(planned).add(banana).toEntry("X").planned)
    }

    @Test
    fun `a food without a breakdown becomes the base row and additions add up`() {
        val plain = porridge.copy(constituents = emptyList())
        val change = MealChange.of(plain)
        assertEquals(1, change.rows.size)
        assertEquals(240, change.rows.single().current.calories)
        assertEquals(130.0, change.rows.single().current.servingSizeGrams, 1e-9)
        val entry = change.add(banana).toEntry("X")
        assertEquals(330, entry.calories)
        assertEquals(230.0, entry.servingSizeGrams!!, 1e-9)
        assertEquals(510.0, entry.potassium!!, 1e-9)
    }

    @Test
    fun `rows without any nutrition get the meal totals as a base row`() {
        val imported = porridge.copy(constituents = listOf(row("Flour", 0, 0.0).copy(protein = 0.0, carbs = 0.0, fat = 0.0)))
        val rows = seedBaseRow(imported.constituents, imported)
        assertEquals(listOf("Porridge with berries", "Flour"), rows.map { it.name })
        assertEquals(330, MealChange.of(imported).add(banana).toEntry("X").calories)
    }

    @Test
    fun `an unknown weight counts in totals and leaves the serving alone`() {
        val meal = porridge.copy(constituents = listOf(oats.copy(servingSizeGrams = 0.0), berries))
        val entry = MealChange.of(meal).add(banana).toEntry("X")
        assertEquals(330, entry.calories)
        assertEquals(130.0, entry.servingSizeGrams!!, 1e-9)
        // Half a portion of a row whose weight nobody knows.
        assertEquals(140, MealChange.of(meal).setAmount(0, 0.5).toEntry("X").calories)
    }

    @Test
    fun `typing an amount digit by digit does not compound`() {
        val typed = MealChange.of(porridge).setAmount(0, 1.0).setAmount(0, 10.0).setAmount(0, 100.0)
        assertEquals(400, typed.rows[0].current.calories)
        assertEquals(porridge.copy(), MealChange.of(porridge).setAmount(0, 1.0).setAmount(0, 50.0).toEntry(porridge.name))
    }

    @Test
    fun `nutrition the rows never explained follows the original rows`() {
        val corrected = porridge.copy(calories = 480)
        assertEquals(400 + 90, MealChange.of(corrected).remove(1).add(banana).toEntry("X").calories)
        assertEquals(90, MealChange.of(corrected).remove(0).remove(1).add(banana).toEntry("X").calories)
    }

    @Test
    fun `an empty mix cannot be logged`() {
        assertTrue(MealChange.of(porridge).canLog)
        assertFalse(MealChange.of(porridge).remove(0).remove(1).canLog)
    }

    @Test
    fun `an AI reply keeps untouched rows exactly and swaps the rest`() {
        val reply = FoodAnalysis(
            name = "Porridge with banana", calories = 300, protein = 4.0, carbs = 20.0, fat = 2.0,
            servingSizeGrams = 150.0,
            constituents = listOf(row("oats", 211, 51.0), row("Banana", 89, 100.0)),
        )
        val change = MealChange.of(porridge).withAiResult(reply)
        assertEquals(oats, change.rows[0].current)
        assertEquals(289, change.toEntry("X").calories)
        assertEquals(2, change.rows.size)
    }
}
