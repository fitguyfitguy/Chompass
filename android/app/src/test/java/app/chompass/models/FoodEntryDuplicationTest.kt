package app.chompass.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.Instant

class FoodEntryDuplicationTest {
    @Test
    fun duplicatedForLogging_usesNewTimestampAndCurrentMealDefault() {
        val source = FoodEntry(
            name = "Oats",
            calories = 150,
            protein = 5.0,
            carbs = 27.0,
            fat = 3.0,
            source = FoodSource.MANUAL,
            mealType = MealType.BREAKFAST.id,
            timestamp = Instant.parse("2026-01-15T08:30:00Z"),
        )
        val logAt = Instant.parse("2026-07-22T18:05:00Z")
        val copy = source.duplicatedForLogging(logAt)

        assertNotEquals(source.id, copy.id)
        assertEquals(logAt, copy.timestamp)
        assertEquals(MealType.currentMealId, copy.mealType)
        assertEquals(source.name, copy.name)
        assertEquals(source.calories, copy.calories)
    }

    @Test
    fun duplicatedForLogging_canStillOverrideMealType() {
        val source = FoodEntry(
            name = "Salad",
            calories = 200,
            protein = 10.0,
            carbs = 15.0,
            fat = 8.0,
            source = FoodSource.MANUAL,
            mealType = MealType.LUNCH.id,
        )
        val copy = source.duplicatedForLogging(
            Instant.parse("2026-07-22T12:00:00Z"),
            mealType = MealType.DINNER.id,
        )
        assertEquals(MealType.DINNER.id, copy.mealType)
    }

    @Test
    fun decodesLegacyBucketWithoutPlannedFlag() {
        // Meal planning mode: the local-only `planned` flag must default to
        // false when older bucket JSON predates it.
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val legacy = """
            {"name":"Curry","calories":450,"protein":20.0,"carbs":40.0,"fat":15.0,
             "timestamp":${Instant.parse("2026-07-22T18:05:00Z").toEpochMilli()},
             "source":"snapFood","mealType":"dinner"}
        """.trimIndent()
        val decoded = json.decodeFromString<FoodEntry>(legacy)
        assertEquals(false, decoded.planned)
    }

    @Test
    fun duplicatedForLogging_carriesImageFilenameForRelog() {
        // #12: the duplicated entry must keep the source's image so the
        // repository can copy the JPEG to the new entry's own filename on save.
        val source = FoodEntry(
            name = "Oats",
            calories = 150,
            protein = 5.0,
            carbs = 27.0,
            fat = 3.0,
            source = FoodSource.SNAP_FOOD,
            imageFilename = "11111111-2222-3333-4444-555555555555.jpg",
            emoji = "🥣",
        )

        val copy = source.duplicatedForLogging(Instant.parse("2026-07-22T18:05:00Z"))

        assertEquals(source.imageFilename, copy.imageFilename)
        assertEquals(source.emoji, copy.emoji)
        assertNotEquals(source.id, copy.id)
    }

    @Test
    fun duplicatedForLogging_keepsServingNoteBreakdownAndNutrients() {
        val source = FoodEntry(
            name = "Porridge",
            calories = 300,
            protein = 10.0,
            carbs = 50.0,
            fat = 6.0,
            timestamp = Instant.parse("2026-01-15T08:30:00Z"),
            emoji = "🥣",
            source = FoodSource.TEXT_INPUT,
            mealType = MealType.BREAKFAST.id,
            fiber = 7.0,
            sodium = 40.0,
            omega3 = 0.2,
            servingSizeGrams = 320.0,
            servingUnitOptions = listOf(ServingUnitOption(unit = "bowl", gramsPerUnit = 320.0)),
            selectedServingUnit = "bowl",
            selectedServingQuantity = 1.0,
            customNote = "oat milk",
            constituents = listOf(
                FoodConstituent(name = "Oats", servingSizeGrams = 60.0, calories = 230, protein = 8.0, carbs = 40.0, fat = 4.0),
            ),
            planned = true,
        )
        val at = Instant.parse("2026-07-22T18:05:00Z")

        val copy = source.duplicatedForLogging(at, MealType.DINNER.id)

        // A copy is logged, not planned, whatever the source row was.
        assertEquals(
            source.copy(id = copy.id, timestamp = at, mealType = MealType.DINNER.id, planned = false),
            copy,
        )
        assertNotEquals(source.id, copy.id)
    }
}
