package app.chompass.export

import app.chompass.parity.ParityFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/**
 * Android importers must accept the committed cross-app samples in testdata/parity/.
 */
class ParityFixtureImportTest {
    @Test
    fun diarySampleImports() {
        val json = ParityFixtures.readText("diary-sample.json")
        val result = DiaryImporter.parse(json, ZoneOffset.UTC)
        assertTrue(result is DiaryImportResult.Success)
        val success = result as DiaryImportResult.Success
        val entries = success.entries
        assertTrue(java.time.LocalDate.of(2026, 4, 26) in success.untrackedDates)
        assertEquals(2100, success.untrackedKcalByDay[java.time.LocalDate.of(2026, 4, 26)])
        assertEquals(
            "First day back on plan; dinner portion was generous.",
            success.notesByDay[java.time.LocalDate.of(2026, 4, 27)],
        )
        assertEquals(
            "Rest day with the lower-carb target; nothing logged.",
            success.notesByDay[java.time.LocalDate.of(2026, 4, 29)],
        )
        assertTrue(entries.isNotEmpty())
        assertTrue(entries.all { it.name.isNotBlank() && it.calories >= 0 })

        val lunch = entries.first { it.name == "Sample Lunch Item 1" }
        assertEquals(3, lunch.constituents.size)
        assertEquals("piece", lunch.constituents[0].selectedServingUnit)
        assertEquals(2.0, lunch.constituents[0].selectedServingQuantity!!, 0.0)
        assertEquals(110.0, lunch.constituents[0].servingUnitOptions.single().gramsPerUnit, 0.0)
        // Diary 1.5: constituent rows carry optional micros (null stays null).
        val chicken = lunch.constituents[0]
        assertEquals(0.0, chicken.sugar)
        assertEquals(7.0, chicken.saturatedFat)
        assertEquals(195.0, chicken.cholesterol)
        assertEquals(330.0, chicken.sodium)
        assertEquals(0.6, chicken.vitaminB12)
        assertEquals(null, chicken.addedSugar)
        assertEquals(null, chicken.caffeine)
        assertEquals("bowl", lunch.selectedServingUnit)
        assertEquals(1.0, lunch.selectedServingQuantity!!, 0.0)

        val emptyConstituents = entries.first { it.name == "Sample Dinner Item 1" }
        assertTrue(emptyConstituents.constituents.isEmpty())
        assertEquals("cup", emptyConstituents.selectedServingUnit)
    }

    @Test
    fun bodyMetricsSampleImports() {
        val json = ParityFixtures.readText("body-metrics-sample.json")
        val result = BodyMetricsImporter.parse(json, ZoneOffset.UTC)
        assertTrue("expected Success but was $result", result is BodyMetricsImportResult.Success)
        val success = result as BodyMetricsImportResult.Success
        assertEquals(BodyMetricsSourceFormat.NOFUD_JSON, success.sourceFormat)
        assertTrue(success.weights.isNotEmpty())
        assertTrue(success.bodyFats.isNotEmpty())
        assertTrue(success.measurements.isNotEmpty())
    }

    @Test
    fun bodyMetricsCompositionSampleImports() {
        val json = ParityFixtures.readText("body-metrics-composition-sample.json")
        val result = BodyMetricsImporter.parse(json, ZoneOffset.UTC)
        assertTrue("expected Success but was $result", result is BodyMetricsImportResult.Success)
        val success = result as BodyMetricsImportResult.Success
        assertTrue(success.weights.isNotEmpty())
        assertTrue(success.bodyFats.isNotEmpty())
        assertTrue(success.measurements.isNotEmpty())
        val full = success.compositions.first { it.date == Instant.parse("2026-01-01T07:10:00Z") }
        assertEquals(65.2, full.leanMassKg!!, 0.001)
    }

    @Test
    fun diaryCustomMealSampleImports() {
        val json = ParityFixtures.readText("diary-custom-meal.json")
        val result = DiaryImporter.parse(json, ZoneOffset.UTC)
        assertTrue("expected Success but was $result", result is DiaryImportResult.Success)
        val success = result as DiaryImportResult.Success
        val entry = success.entries.single()
        assertEquals("Comida plate", entry.name)
        assertEquals(500, entry.calories)
        assertEquals("c_ab12cd34", entry.mealType)
        assertEquals("Comida", success.mealCatalog.first { it.id == "c_ab12cd34" }.label)
    }
}
