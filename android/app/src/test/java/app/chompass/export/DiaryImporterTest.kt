package app.chompass.export

import app.chompass.models.FoodConstituent
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.MealDef
import app.chompass.models.MealType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class DiaryImporterTest {
    private val zone: ZoneId = ZoneId.of("UTC")

    @Test
    fun acceptsFormat11WithMicronutrients() {
        val json = """
            {
              "export": {
                "app": "Fud AI",
                "format_version": "1.1",
                "date_range": { "start": "2026-07-20", "end": "2026-07-20" }
              },
              "days": [{
                "date": "2026-07-20",
                "totals": { "calories": 200, "protein_g": 22.0, "carbs_g": 0.0, "fat_g": 12.0 },
                "targets": { "calories": 2000, "protein_g": 150.0, "carbs_g": 200.0, "fat_g": 60.0 },
                "remaining": { "calories": 1800, "protein_g": 128.0, "carbs_g": 200.0, "fat_g": 48.0 },
                "meals": [{
                  "type": "lunch",
                  "items": [{
                    "name": "Salmon",
                    "quantity_g": 150.0,
                    "calories": 200,
                    "protein_g": 22.0,
                    "carbs_g": 0.0,
                    "fat_g": 12.0,
                    "sugar_g": null,
                    "added_sugar_g": null,
                    "fiber_g": 1.2,
                    "saturated_fat_g": 2.0,
                    "monounsaturated_fat_g": null,
                    "polyunsaturated_fat_g": null,
                    "cholesterol_mg": 55.0,
                    "sodium_mg": 50.0,
                    "potassium_mg": null,
                    "trans_fat_g": null,
                    "calcium_mg": null,
                    "iron_mg": null,
                    "magnesium_mg": null,
                    "zinc_mg": null,
                    "vitamin_a_mcg": null,
                    "vitamin_c_mg": null,
                    "vitamin_d_mcg": 10.5,
                    "vitamin_b12_mcg": null,
                    "vitamin_e_mg": null,
                    "vitamin_k_mcg": null,
                    "folate_mcg": null,
                    "omega3_g": 1.8,
                    "caffeine_mg": 95.0,
                    "time": "12:30",
                    "source": "ai_estimated",
                    "note": "grilled"
                  }]
                }]
              }]
            }
        """.trimIndent()

        val result = DiaryImporter.parse(json, zone)
        assertTrue(result is DiaryImportResult.Success)
        val entry = (result as DiaryImportResult.Success).entries.single()
        assertEquals("Salmon", entry.name)
        assertEquals(200, entry.calories)
        assertEquals(22.0, entry.protein, 0.0)
        assertEquals(150.0, entry.servingSizeGrams)
        assertEquals(1.2, entry.fiber)
        assertEquals(50.0, entry.sodium)
        assertEquals(10.5, entry.vitaminD)
        assertEquals(1.8, entry.omega3)
        assertEquals(95.0, entry.caffeine)
        assertEquals(2.0, entry.saturatedFat)
        assertEquals(55.0, entry.cholesterol)
        assertEquals("grilled", entry.customNote)
        assertEquals(MealType.LUNCH.id, entry.mealType)
        assertEquals(FoodSource.TEXT_INPUT, entry.source)
        assertEquals(
            LocalDate.of(2026, 7, 20).atTime(12, 30).atZone(zone).toInstant(),
            entry.timestamp,
        )
    }

    @Test
    fun acceptsLegacyFormat10MacrosOnly() {
        val json = """
            {
              "export": {
                "app": "Chompass",
                "format_version": "1.0",
                "date_range": { "start": "2026-01-01", "end": "2026-01-01" }
              },
              "days": [{
                "date": "2026-01-01",
                "totals": { "calories": 100, "protein_g": 10.0, "carbs_g": 5.0, "fat_g": 2.0 },
                "targets": { "calories": 2000, "protein_g": 150.0, "carbs_g": 200.0, "fat_g": 60.0 },
                "remaining": { "calories": 1900, "protein_g": 140.0, "carbs_g": 195.0, "fat_g": 58.0 },
                "meals": [{
                  "type": "breakfast",
                  "items": [{
                    "name": "Oats",
                    "quantity_g": 80.0,
                    "calories": 100,
                    "protein_g": 10.0,
                    "carbs_g": 5.0,
                    "fat_g": 2.0,
                    "time": "08:00",
                    "source": "manually_edited",
                    "note": null
                  }]
                }]
              }]
            }
        """.trimIndent()
        val result = DiaryImporter.parse(json, zone)
        assertTrue(result is DiaryImportResult.Success)
        val entry = (result as DiaryImportResult.Success).entries.single()
        assertEquals("Oats", entry.name)
        assertEquals(100, entry.calories)
        assertEquals(10.0, entry.protein, 0.0)
        assertEquals(5.0, entry.carbs, 0.0)
        assertEquals(2.0, entry.fat, 0.0)
        assertEquals(80.0, entry.servingSizeGrams)
        assertEquals(MealType.BREAKFAST.id, entry.mealType)
        assertEquals(FoodSource.MANUAL, entry.source)
        assertEquals(null, entry.fiber)
        assertEquals(null, entry.sodium)
    }

    @Test
    fun acceptsNoFudAppStampFormat11() {
        val json = """
            {
              "export": {
                "app": "NoFUD",
                "format_version": "1.1",
                "date_range": { "start": "2026-07-20", "end": "2026-07-20" }
              },
              "days": [{
                "date": "2026-07-20",
                "totals": { "calories": 200, "protein_g": 22.0, "carbs_g": 0.0, "fat_g": 12.0 },
                "targets": { "calories": 2000, "protein_g": 150.0, "carbs_g": 200.0, "fat_g": 60.0 },
                "remaining": { "calories": 1800, "protein_g": 128.0, "carbs_g": 200.0, "fat_g": 48.0 },
                "meals": [{
                  "type": "lunch",
                  "items": [{
                    "name": "Salmon",
                    "quantity_g": 150.0,
                    "calories": 200,
                    "protein_g": 22.0,
                    "carbs_g": 0.0,
                    "fat_g": 12.0,
                    "fiber_g": 1.2,
                    "time": "12:30",
                    "source": "ai_estimated",
                    "note": null
                  }]
                }]
              }]
            }
        """.trimIndent()
        val result = DiaryImporter.parse(json, zone)
        assertTrue(result is DiaryImportResult.Success)
        val entry = (result as DiaryImportResult.Success).entries.single()
        assertEquals("Salmon", entry.name)
        assertEquals(1.2, entry.fiber)
        assertEquals(MealType.LUNCH.id, entry.mealType)
    }

    @Test
    fun rejectsUnknownFormatVersion() {
        val json = """
            {
              "export": { "app": "Fud AI", "format_version": "2.0",
                "date_range": { "start": "2026-01-01", "end": "2026-01-01" } },
              "days": []
            }
        """.trimIndent()
        val result = DiaryImporter.parse(json, zone)
        assertTrue(result is DiaryImportResult.UnsupportedFormat)
        assertTrue(
            (result as DiaryImportResult.UnsupportedFormat).reason.contains("format_version"),
        )
    }

    @Test
    fun mapsBarcodeAndGroundedSources() {
        val json = """
            {
              "export": {
                "app": "Chompass",
                "format_version": "1.1",
                "date_range": { "start": "2026-07-20", "end": "2026-07-20" }
              },
              "days": [{
                "date": "2026-07-20",
                "totals": { "calories": 0, "protein_g": 0.0, "carbs_g": 0.0, "fat_g": 0.0 },
                "targets": { "calories": 0, "protein_g": 0.0, "carbs_g": 0.0, "fat_g": 0.0 },
                "remaining": { "calories": 0, "protein_g": 0.0, "carbs_g": 0.0, "fat_g": 0.0 },
                "meals": [{
                  "type": "snack",
                  "items": [
                    {
                      "name": "Bar", "calories": 1, "protein_g": 0.0, "carbs_g": 0.0, "fat_g": 0.0,
                      "time": "10:00", "source": "barcode", "note": null
                    },
                    {
                      "name": "Grounded", "calories": 1, "protein_g": 0.0, "carbs_g": 0.0, "fat_g": 0.0,
                      "time": "11:00", "source": "grounded", "note": null
                    }
                  ]
                }]
              }]
            }
        """.trimIndent()

        val entries = (DiaryImporter.parse(json, zone) as DiaryImportResult.Success).entries
        assertEquals(FoodSource.BARCODE, entries[0].source)
        assertEquals(FoodSource.GROUNDED, entries[1].source)
    }

    @Test
    fun roundTripPreservesMicronutrients() {
        val original = FoodEntry(
            name = "Salmon",
            calories = 200,
            protein = 22.0,
            carbs = 0.0,
            fat = 12.0,
            source = FoodSource.MANUAL,
            mealType = MealType.LUNCH.id,
            timestamp = Instant.parse("2026-07-20T12:00:00Z"),
            fiber = 1.2,
            sodium = 50.0,
            vitaminD = 10.5,
            servingSizeGrams = 150.0,
            constituents = listOf(
                FoodConstituent(
                    name = "Fillet",
                    calories = 180,
                    protein = 20.0,
                    carbs = 0.0,
                    fat = 8.0,
                    servingSizeGrams = 120.0,
                    saturatedFat = 2.5,
                    cholesterol = 90.0,
                    sodium = 60.0,
                    vitaminD = 12.5,
                    omega3 = 1.8,
                ),
            ),
            // Display-only OFF enrichment: never serialized into the export.
            productMetadata = app.chompass.models.FoodProductMetadata(
                barcode = "9339687206605",
                nutriScore = "A",
                novaGroup = 2,
            ),
        )
        val exported = DiaryExporter.build(
            entries = listOf(original),
            start = LocalDate.of(2026, 7, 20),
            end = LocalDate.of(2026, 7, 20),
            format = DiaryFormat.JSON,
            profile = null,
            mealDisplay = { it },
        ) ?: error("expected export")

        assertTrue(exported.second.contains("\"format_version\": \"1.6\""))
        assertTrue(!exported.second.contains("productMetadata"))
        val imported = DiaryImporter.parse(exported.second, ZoneId.systemDefault())
        assertTrue(imported is DiaryImportResult.Success)
        val entry = (imported as DiaryImportResult.Success).entries.single()
        assertEquals("Salmon", entry.name)
        assertEquals(1.2, entry.fiber)
        assertEquals(50.0, entry.sodium)
        assertEquals(10.5, entry.vitaminD)
        assertEquals(FoodSource.MANUAL, entry.source)
        val row = entry.constituents.single()
        assertEquals("Fillet", row.name)
        assertEquals(2.5, row.saturatedFat)
        assertEquals(90.0, row.cholesterol)
        assertEquals(60.0, row.sodium)
        assertEquals(12.5, row.vitaminD)
        assertEquals(1.8, row.omega3)
        assertEquals(null, row.caffeine)
        assertEquals(null, row.addedSugar)
    }

    @Test
    fun roundTripKeepsInstantAcrossZones() {
        // #122: diary items carry the entry instant; import must place the
        // entry from the instant, not from wall clock re-read in the
        // importing device's zone.
        val original = FoodEntry(
            name = "Oats",
            calories = 300,
            protein = 10.0,
            carbs = 50.0,
            fat = 5.0,
            source = FoodSource.MANUAL,
            mealType = MealType.BREAKFAST.id,
            timestamp = Instant.parse("2026-08-15T22:30:00Z"),
        )
        val exported = DiaryExporter.build(
            entries = listOf(original),
            // 22:30Z is already the next day in positive offsets; the range
            // spans that so day-bucketing keeps the entry in every zone.
            start = LocalDate.of(2026, 8, 15),
            end = LocalDate.of(2026, 8, 16),
            format = DiaryFormat.JSON,
            profile = null,
            mealDisplay = { it },
        ) ?: error("expected export")
        assertTrue(exported.second.contains("\"timestamp\": \"2026-08-15T22:30:00Z\""))

        val imported = DiaryImporter.parse(exported.second, ZoneId.of("Asia/Tokyo"))
        assertTrue(imported is DiaryImportResult.Success)
        val entry = (imported as DiaryImportResult.Success).entries.single()
        assertEquals(Instant.parse("2026-08-15T22:30:00Z"), entry.timestamp)
    }

    @Test
    fun keepsDayNoteOnMealDay() {
        val result = DiaryImporter.parse(dayJson(note = "\"kept\"", meals = oneMeal()), zone)
        assertTrue(result is DiaryImportResult.Success)
        val success = result as DiaryImportResult.Success
        assertEquals("kept", success.notesByDay[LocalDate.of(2026, 4, 27)])
    }

    @Test
    fun noteOnlyDayIsSuccessNotEmpty() {
        val result = DiaryImporter.parse(dayJson(note = "\"kept\"", meals = "[]"), zone)
        assertTrue(result is DiaryImportResult.Success)
        val success = result as DiaryImportResult.Success
        assertTrue(success.entries.isEmpty())
        assertEquals("kept", success.notesByDay[LocalDate.of(2026, 4, 27)])
    }

    @Test
    fun untrackedOnlyDayIsSuccessNotEmpty() {
        val result = DiaryImporter.parse(
            dayJson(note = "null", meals = "[]", extra = """, "untracked": true, "untracked_kcal": 2100"""),
            zone,
        )
        assertTrue(result is DiaryImportResult.Success)
        val success = result as DiaryImportResult.Success
        val date = LocalDate.of(2026, 4, 27)
        assertTrue(date in success.untrackedDates)
        assertEquals(2100, success.untrackedKcalByDay[date])
    }

    @Test
    fun emptyMealsWithoutNoteOrUntrackedIsEmptyPayload() {
        val result = DiaryImporter.parse(dayJson(note = "null", meals = "[]"), zone)
        assertTrue(result is DiaryImportResult.EmptyPayload)
    }

    @Test
    fun blankNoteIsNotStored() {
        val result = DiaryImporter.parse(dayJson(note = "\"  \"", meals = oneMeal()), zone)
        assertTrue(result is DiaryImportResult.Success)
        val success = result as DiaryImportResult.Success
        assertTrue(success.notesByDay.isEmpty())
    }

    @Test
    fun mealCatalogKeepsBuiltinAndCustomIds() {
        val catalog = """,
              "meal_catalog": [
                { "id": "c_ab12cd34", "label": "Comida" },
                { "id": "lunch", "label": "Almuerzo" },
                { "id": "nope", "label": "x" }
              ]"""
        val result = DiaryImporter.parse(dayJson(note = "null", meals = oneMeal(), catalog = catalog), zone)
        assertTrue(result is DiaryImportResult.Success)
        val imported = (result as DiaryImportResult.Success).mealCatalog
        assertEquals(
            listOf(
                MealDef("c_ab12cd34", "Comida", startMinutes = null, enabled = true),
                MealDef("lunch", "Almuerzo", startMinutes = null, enabled = true),
            ),
            imported,
        )
        assertTrue(imported.none { it.id == "nope" })
    }

    @Test
    fun `malformed json and foreign app are rejected`() {
        assertTrue(DiaryImporter.parse("{not json", ZoneOffset.UTC) is DiaryImportResult.Malformed)
        assertTrue(
            DiaryImporter.parse("""{"export":{"app":"nobody","format_version":"1.7"}}""", ZoneOffset.UTC)
                is DiaryImportResult.UnsupportedFormat,
        )
    }

    @Test
    fun `one digit day dates and item times are read as written`() {
        val json = """
            {
              "export": { "app": "Chompass", "format_version": "1.6" },
              "days": [{
                "date": "2026-8-5",
                "meals": [{
                  "type": "breakfast",
                  "items": [
                    { "name": "Oats", "calories": 100, "protein_g": 10.0, "carbs_g": 5.0, "fat_g": 2.0, "time": "7:05" },
                    { "name": "Tea", "calories": 2, "protein_g": 0.0, "carbs_g": 0.0, "fat_g": 0.0, "time": "19:30:15.250" }
                  ]
                }]
              }]
            }
        """.trimIndent()

        val result = DiaryImporter.parse(json, ZoneOffset.UTC)

        assertTrue(result is DiaryImportResult.Success)
        val entries = (result as DiaryImportResult.Success).entries
        assertEquals(
            LocalDate.of(2026, 8, 5).atTime(7, 5).atZone(ZoneOffset.UTC).toInstant(),
            entries[0].timestamp,
        )
        assertEquals(
            LocalDate.of(2026, 8, 5).atTime(19, 30, 15, 250_000_000).atZone(ZoneOffset.UTC).toInstant(),
            entries[1].timestamp,
        )
    }

    @Test
    fun `impossible day dates are still rejected`() {
        for (date in listOf("2026-13-05", "2026-02-30", "2026-8-32")) {
            val json = """{"export":{"app":"Chompass","format_version":"1.6"},"days":[{"date":"$date","meals":[]}]}"""
            val result = DiaryImporter.parse(json, ZoneOffset.UTC)
            assertTrue("$date: $result", result is DiaryImportResult.Malformed)
        }
    }

    @Test
    fun `a leading byte order mark is ignored`() {
        val result = DiaryImporter.parse("\uFEFF" + dayJson("null", oneMeal()), ZoneOffset.UTC)

        assertTrue("expected Success but was $result", result is DiaryImportResult.Success)
        assertEquals(100, (result as DiaryImportResult.Success).entries.single().calories)
    }

    @Test
    fun `whole number calories written with a decimal point import as written`() {
        val meals = """
            [{
              "type": "lunch",
              "items": [{
                "name": "Soup",
                "calories": 500.0,
                "protein_g": 20.0,
                "carbs_g": 50.0,
                "fat_g": 15.0,
                "constituents": [{ "name": "Broth", "calories": 120.0, "protein_g": 2.0, "carbs_g": 3.0, "fat_g": 4.0 }]
              }]
            }]
        """.trimIndent()
        val result = DiaryImporter.parse(
            dayJson("null", meals, extra = """, "untracked": true, "untracked_kcal": 150.0"""),
            ZoneOffset.UTC,
        )

        assertTrue("expected Success but was $result", result is DiaryImportResult.Success)
        val success = result as DiaryImportResult.Success
        assertEquals(500, success.entries.single().calories)
        assertEquals(120, success.entries.single().constituents.single().calories)
        assertEquals(150, success.untrackedKcalByDay[LocalDate.of(2026, 4, 27)])
    }

    private fun oneMeal(): String = """
        [{
          "type": "breakfast",
          "items": [{
            "name": "Oats",
            "calories": 100,
            "protein_g": 10.0,
            "carbs_g": 5.0,
            "fat_g": 2.0,
            "time": "08:00"
          }]
        }]
    """.trimIndent()

    private fun dayJson(
        note: String,
        meals: String,
        extra: String = "",
        catalog: String = "",
    ): String = """
        {
          "export": {
            "app": "Chompass",
            "format_version": "1.6",
            "date_range": { "start": "2026-04-27", "end": "2026-04-27" }$catalog
          },
          "days": [{
            "date": "2026-04-27",
            "note": $note,
            "meals": $meals$extra
          }]
        }
    """.trimIndent()
}
