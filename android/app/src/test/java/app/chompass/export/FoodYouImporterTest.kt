package app.chompass.export

import app.chompass.models.MealType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class FoodYouImporterTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private val breakfast = FoodYouMealRow(id = 1, fromHour = 6, fromMinute = 30)

    @Test
    fun `measurement grams converts every Food You unit`() {
        assertEquals(150.0, FoodYouImporter.measurementGrams(0, 150.0, null, null)!!, 0.0001)
        assertEquals(300.0, FoodYouImporter.measurementGrams(1, 2.0, 150.0, null)!!, 0.0001)
        assertEquals(120.0, FoodYouImporter.measurementGrams(2, 2.0, null, 60.0)!!, 0.0001)
        assertEquals(250.0, FoodYouImporter.measurementGrams(3, 250.0, null, null)!!, 0.0001)
        assertEquals(28.3495, FoodYouImporter.measurementGrams(4, 1.0, null, null)!!, 0.0001)
        assertEquals(29.5735, FoodYouImporter.measurementGrams(5, 1.0, null, null)!!, 0.0001)
    }

    @Test
    fun `unresolvable grams are skipped`() {
        assertNull(FoodYouImporter.measurementGrams(1, 1.0, null, null))
        assertNull(FoodYouImporter.measurementGrams(2, 1.0, null, null))
        assertNull(FoodYouImporter.measurementGrams(1, 1.0, 0.0, null))
        assertNull(FoodYouImporter.measurementGrams(2, 1.0, null, -5.0))
        assertNull(FoodYouImporter.measurementGrams(9, 1.0, 100.0, 100.0))
        assertNull(FoodYouImporter.measurementGrams(0, 0.0, null, null))
        assertNull(FoodYouImporter.measurementGrams(0, -1.0, null, null))
        assertNull(FoodYouImporter.measurementGrams(0, Double.NaN, null, null))
    }

    @Test
    fun `meal ids map to Chompass meal types`() {
        assertEquals(MealType.BREAKFAST, FoodYouImporter.mealTypeFor(1))
        assertEquals(MealType.LUNCH, FoodYouImporter.mealTypeFor(2))
        assertEquals(MealType.DINNER, FoodYouImporter.mealTypeFor(3))
        assertEquals(MealType.SNACK, FoodYouImporter.mealTypeFor(4))
        assertEquals(MealType.OTHER, FoodYouImporter.mealTypeFor(5))
        assertEquals(MealType.OTHER, FoodYouImporter.mealTypeFor(99))
    }

    @Test
    fun `timestamp uses the meal start time in the device zone`() {
        val expected = LocalDate.ofEpochDay(20613).atTime(6, 30).atZone(zone).toInstant()
        assertEquals(expected, FoodYouImporter.timestampFor(20613, breakfast, zone))
        val midnight = LocalDate.ofEpochDay(20613).atStartOfDay(zone).toInstant()
        assertEquals(midnight, FoodYouImporter.timestampFor(20613, null, zone))
    }

    @Test
    fun `history row scales nutrients from per 100 grams`() {
        val product = FoodYouProductRow(
            id = 1,
            name = "Almond",
            energy = 624.0,
            proteins = 25.6,
            fats = 52.1,
            carbohydrates = 7.8,
            sugars = 6.6,
            dietaryFiber = 10.6,
            sodiumMilli = 1.0,
            vitaminEMilli = 25.44,
        )
        val row = FoodYouMeasurementRow(
            id = 10,
            mealId = 1,
            epochDay = 20613,
            productId = 1,
            measurement = 0,
            quantity = 150.0,
        )
        val entry = FoodYouImporter.mapMeasurement(row, product, breakfast, zone)!!
        assertEquals("Almond", entry.name)
        assertEquals(936, entry.calories)
        assertEquals(38.4, entry.protein, 0.0001)
        assertEquals(11.7, entry.carbs, 0.0001)
        assertEquals(78.15, entry.fat, 0.0001)
        assertEquals(9.9, entry.sugar!!, 0.0001)
        assertEquals(15.9, entry.fiber!!, 0.0001)
        assertEquals(1.5, entry.sodium!!, 0.0001)
        assertEquals(38.2, entry.vitaminE!!, 0.0001)
        assertEquals(150.0, entry.servingSizeGrams!!, 0.0001)
        assertEquals(MealType.BREAKFAST.id, entry.mealType)
        assertEquals(FoodYouImporter.timestampFor(20613, breakfast, zone), entry.timestamp)
    }

    @Test
    fun `package measurement uses the product package weight`() {
        val product = FoodYouProductRow(
            id = 1,
            name = "Almond",
            packageWeight = 50.0,
            energy = 624.0,
        )
        val row = FoodYouMeasurementRow(
            id = 11,
            mealId = 2,
            epochDay = 20613,
            productId = 1,
            measurement = 1,
            quantity = 2.0,
        )
        val entry = FoodYouImporter.mapMeasurement(row, product, null, zone)!!
        assertEquals(100.0, entry.servingSizeGrams!!, 0.0001)
        assertEquals(624, entry.calories)
        assertEquals(MealType.LUNCH.id, entry.mealType)
    }

    @Test
    fun `hand-added products become favorites scaled to their serving`() {
        val product = FoodYouProductRow(
            id = 7,
            name = "Huevo",
            sourceType = 0,
            servingWeight = 60.0,
            energy = 137.0,
            proteins = 12.8,
            fats = 8.2,
            carbohydrates = 3.0,
        )
        val favorite = FoodYouImporter.mapFavorite(product)!!
        assertEquals("Huevo", favorite.name)
        assertEquals(82, favorite.calories)
        assertEquals(7.68, favorite.protein, 0.0001)
        assertEquals(60.0, favorite.servingSizeGrams!!, 0.0001)
        assertEquals(MealType.OTHER.id, favorite.mealType)
        assertNull(FoodYouImporter.mapFavorite(product.copy(sourceType = 3)))
    }

    @Test
    fun `hand-added product without serving weight defaults to 100 grams`() {
        val product = FoodYouProductRow(
            id = 8,
            name = "Nachos verdes",
            sourceType = 0,
            energy = 467.8,
        )
        val favorite = FoodYouImporter.mapFavorite(product)!!
        assertEquals(100.0, favorite.servingSizeGrams!!, 0.0001)
        assertEquals(468, favorite.calories)
    }

    @Test
    fun `rows without a product or resolvable grams are skipped`() {
        val product = FoodYouProductRow(id = 1, name = "Almond", energy = 624.0)
        val base = FoodYouMeasurementRow(
            id = 1,
            mealId = 1,
            epochDay = 20613,
            productId = 1,
            measurement = 0,
            quantity = 100.0,
        )
        assertNull(FoodYouImporter.mapMeasurement(base.copy(recipeId = 2), product, breakfast, zone))
        assertNull(FoodYouImporter.mapMeasurement(base.copy(productId = null), product, breakfast, zone))
        assertNull(FoodYouImporter.mapMeasurement(base, null, breakfast, zone))
        assertNull(FoodYouImporter.mapMeasurement(base.copy(measurement = 1), product, breakfast, zone))
        assertNull(FoodYouImporter.mapMeasurement(base.copy(quantity = 0.0), product, breakfast, zone))
        assertNull(FoodYouImporter.mapMeasurement(base, product.copy(name = "   "), breakfast, zone))
    }

    @Test
    fun `mapping is deterministic for re-imports`() {
        val product = FoodYouProductRow(id = 1, name = "Almond", energy = 624.0)
        val row = FoodYouMeasurementRow(
            id = 42,
            mealId = 1,
            epochDay = 20613,
            productId = 1,
            measurement = 0,
            quantity = 100.0,
        )
        val first = FoodYouImporter.mapMeasurement(row, product, breakfast, zone)!!
        val second = FoodYouImporter.mapMeasurement(row, product, breakfast, zone)!!
        assertEquals(first.id, second.id)
    }

    @Test
    fun `mapRows imports history and hand-added favorites`() {
        val meals = listOf(breakfast)
        val products = listOf(
            FoodYouProductRow(id = 1, name = "Almond", sourceType = 3, energy = 624.0),
            FoodYouProductRow(
                id = 2,
                name = "Huevo",
                sourceType = 0,
                servingWeight = 60.0,
                energy = 137.0,
            ),
        )
        val measurements = listOf(
            FoodYouMeasurementRow(
                id = 1,
                mealId = 1,
                epochDay = 20613,
                productId = 1,
                measurement = 0,
                quantity = 100.0,
            ),
            FoodYouMeasurementRow(
                id = 2,
                mealId = 1,
                epochDay = 20613,
                productId = 2,
                measurement = 2,
                quantity = 1.0,
            ),
            FoodYouMeasurementRow(
                id = 3,
                mealId = 1,
                epochDay = 20613,
                productId = 1,
                recipeId = 5,
                measurement = 0,
                quantity = 100.0,
            ),
        )
        val result = FoodYouImporter.mapRows(meals, products, measurements, zone)
        assertTrue(result is FoodYouImportResult.Success)
        val success = result as FoodYouImportResult.Success
        assertEquals(2, success.entries.size)
        assertEquals(1, success.favorites.size)
        assertEquals("Huevo", success.favorites.single().name)
    }

    @Test
    fun `mapRows returns empty when nothing is importable`() {
        assertEquals(
            FoodYouImportResult.EmptyPayload,
            FoodYouImporter.mapRows(emptyList(), emptyList(), emptyList(), zone),
        )
    }
}
