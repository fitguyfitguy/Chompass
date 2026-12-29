package app.chompass.export

import app.chompass.models.BodyCompositionEntry
import app.chompass.models.DailyNote
import app.chompass.models.FoodConstituent
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.MealType
import app.chompass.models.CaffeineEntry
import app.chompass.models.NicotineEntry
import app.chompass.models.WaterEntry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import app.chompass.parity.ParityFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

class SyncDocumentTest {
    @Test
    fun paritySampleParses() {
        val json = ParityFixtures.readText("sync-sample.json")
        val result = SyncDocument.parse(json, ZoneOffset.UTC)
        assertTrue("expected Success but was $result", result is SyncDocument.ParseResult.Success)
        val parsed = (result as SyncDocument.ParseResult.Success).parsed
        assertEquals(2, parsed.foodEntries.count { it.entry != null })
        assertEquals("Chicken salad", parsed.foodEntries.first { it.entry != null }.entry?.name)
        val salad = parsed.foodEntries.first { it.entry?.name == "Chicken salad" }.entry!!
        assertEquals("🥗", salad.emoji)
        assertEquals("bowl", salad.selectedServingUnit)
        assertEquals(2, salad.constituents.size)
        assertEquals(90.0, salad.constituents[0].servingUnitOptions.single().gramsPerUnit, 0.0)
        // #86: the 1.3 fixture carries constituent micros; nulls stay null.
        val chicken = salad.constituents[0]
        assertEquals(0.0, chicken.sugar)
        assertEquals(6.2, chicken.monounsaturatedFat)
        assertEquals(145.0, chicken.cholesterol)
        assertEquals(220.0, chicken.sodium)
        assertEquals(640.0, chicken.potassium)
        assertEquals(0.5, chicken.vitaminB12)
        assertEquals(null, chicken.caffeine)
        val rice = salad.constituents[1]
        assertEquals(2.0, rice.sugar)
        assertEquals(100.0, rice.vitaminK)
        assertEquals(50.0, rice.folate)
        val coffee = parsed.foodEntries.first { it.entry?.name == "Black coffee" }.entry!!
        assertTrue(coffee.constituents.isEmpty())
        assertEquals(1, parsed.weights.count { it.entry != null })
        assertEquals(1, parsed.water.count { it.entry != null })
        assertTrue(parsed.profile != null)
        // Sync 1.4 (#122): refs parse into the model; ref-less rows stay empty.
        assertEquals(listOf("photos/0123456789abcdef.jpg"), salad.photoFilenames)
        assertTrue(coffee.photoFilenames.isEmpty())
        // #122: the additive UTC instant is authoritative for entry time.
        assertEquals(Instant.parse("2026-07-24T12:30:00Z"), salad.timestamp)
        // Recipe notes ride the recipe record (#200).
        val oatsRecipe = parsed.recipes.single().entry!!
        assertEquals("Overnight oats", oatsRecipe.name)
        assertEquals("Mix at night. Add berries in the morning.", oatsRecipe.notes)
    }

    @Test
    fun buildJsonStamps14OnlyWithPhotoRefsAndRoundTrips() {
        val zone = ZoneOffset.UTC
        val plain = FoodEntry(
            name = "Oats",
            calories = 300,
            protein = 10.0,
            carbs = 50.0,
            fat = 5.0,
            timestamp = Instant.parse("2026-07-24T08:00:00Z"),
            source = FoodSource.MANUAL,
            mealType = MealType.BREAKFAST.id,
        )
        val withPhotos = plain.copy(photoFilenames = listOf("photos/0123456789abcdef.jpg"))

        val photolessJson = SyncDocument.buildJson(
            foodEntries = listOf(plain), favorites = emptyList(),
            weights = emptyList(), bodyFats = emptyList(), measurements = emptyList(),
            water = emptyList(), recipes = emptyList(), zone = zone,
        )
        val photolessRoot = Json.parseToJsonElement(photolessJson).jsonObject
        assertEquals("1.3", photolessRoot["export"]!!.jsonObject["format_version"]!!.jsonPrimitive.content)
        assertEquals(null, photolessRoot["food_entries"]!!.jsonArray.single().jsonObject["photos"])

        val photoJson = SyncDocument.buildJson(
            foodEntries = listOf(withPhotos), favorites = emptyList(),
            weights = emptyList(), bodyFats = emptyList(), measurements = emptyList(),
            water = emptyList(), recipes = emptyList(), zone = zone,
        )
        val photoRoot = Json.parseToJsonElement(photoJson).jsonObject
        assertEquals("1.4", photoRoot["export"]!!.jsonObject["format_version"]!!.jsonPrimitive.content)
        val photos = photoRoot["food_entries"]!!.jsonArray.single().jsonObject["photos"]!!.jsonArray
        assertEquals(listOf("photos/0123456789abcdef.jpg"), photos.map { it.jsonPrimitive.content })

        // Round-trip through parse.
        val parsed = SyncDocument.parse(photoJson, zone) as SyncDocument.ParseResult.Success
        assertEquals(
            listOf("photos/0123456789abcdef.jpg"),
            parsed.parsed.foodEntries.single().entry?.photoFilenames,
        )
        // Refs that fail the shape guard are dropped, not crash the parse.
        val hostile = photoJson.replace("photos/0123456789abcdef.jpg", "  ../../evil  ")
        val hostileParsed = SyncDocument.parse(hostile, zone) as SyncDocument.ParseResult.Success
        assertTrue(hostileParsed.parsed.foodEntries.single().entry?.photoFilenames.isNullOrEmpty())
    }

    @Test
    fun recipeNotesRoundTripThroughBuildJson() {
        val recipe = app.chompass.models.Recipe(
            name = "Overnight oats",
            notes = "Mix at night. Add berries in the morning.",
        )
        val json = SyncDocument.buildJson(
            foodEntries = emptyList(), favorites = emptyList(),
            weights = emptyList(), bodyFats = emptyList(), measurements = emptyList(),
            water = emptyList(), recipes = listOf(recipe), zone = ZoneOffset.UTC,
        )
        val parsed = SyncDocument.parse(json, ZoneOffset.UTC) as SyncDocument.ParseResult.Success
        assertEquals("Mix at night. Add berries in the morning.", parsed.parsed.recipes.single().entry?.notes)
        // Docs written before notes existed parse with null notes.
        val legacy = (SyncDocument.parse(json.replace("\"notes\": \"Mix at night. Add berries in the morning.\",", ""), ZoneOffset.UTC) as SyncDocument.ParseResult.Success)
        assertEquals(null, legacy.parsed.recipes.single().entry?.notes)
    }

    @Test
    fun mergeRawDocumentsStamps14OnlyWhenMergedRowsCarryPhotos() {
        val base = """{"app":"Chompass","kind":"sync","format_version":"%s"}"""
        fun foodRow(id: String, photosJson: String = ""): String =
            """{"id":"$id","updated_at":"2026-07-24T08:00:00Z","deleted_at":null,"name":"Oats","date":"2026-07-24","time":"08:00","meal_type":"breakfast","calories":300,"protein_g":10,"carbs_g":50,"fat_g":5$photosJson}"""
        val photoRow = foodRow("f1", ""","photos":["photos/0123456789abcdef.jpg"]""")
        val plainRow = foodRow("f2")
        fun doc(version: String, row: String): String = """
            {"export":${base.format(version)},
             "food_entries":[$row],
             "favorites":[],"weights":[],"body_fat":[],"measurements":[],"water":[],"recipes":[],"profile":null,"prefs":null}
        """.trimIndent()

        fun mergedVersion(local: String, remote: String): String {
            val l = (SyncDocument.parse(local, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed.raw
            val r = (SyncDocument.parse(remote, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed.raw
            return SyncDocument.mergeRawDocuments(l, r)["export"]!!.jsonObject["format_version"]!!.jsonPrimitive.content
        }

        assertEquals("1.4", mergedVersion(doc("1.4", photoRow), doc("1.0", plainRow)))
        assertEquals("1.4", mergedVersion(doc("1.0", plainRow), doc("1.4", photoRow)))
        assertEquals("1.3", mergedVersion(doc("1.0", plainRow), doc("1.0", plainRow.replace("\"f2\"", "\"f3\""))))
    }

    @Test
    fun mergeRawDocumentsKeepsBothMeals() {
        val phone = """
            {"export":{"app":"Chompass","kind":"sync","format_version":"1.0"},
             "food_entries":[{"id":"b","updated_at":"2026-07-24T08:00:00Z","deleted_at":null,"name":"Oats","date":"2026-07-24","time":"08:00","meal_type":"breakfast","calories":300,"protein_g":10,"carbs_g":50,"fat_g":5}],
             "favorites":[],"weights":[],"body_fat":[],"measurements":[],"water":[],"recipes":[],"profile":null,"prefs":null}
        """.trimIndent()
        val desktop = """
            {"export":{"app":"Chompass","kind":"sync","format_version":"1.0"},
             "food_entries":[{"id":"l","updated_at":"2026-07-24T12:30:00Z","deleted_at":null,"name":"Salad","date":"2026-07-24","time":"12:30","meal_type":"lunch","calories":420,"protein_g":38,"carbs_g":12,"fat_g":22}],
             "favorites":[],"weights":[],"body_fat":[],"measurements":[],"water":[],"recipes":[],"profile":null,"prefs":null}
        """.trimIndent()
        val local = (SyncDocument.parse(phone, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed.raw
        val remote = (SyncDocument.parse(desktop, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed.raw
        val merged = SyncDocument.mergeRawDocuments(local, remote)
        assertEquals(2, merged["food_entries"]!!.jsonArray.size)
    }

    @Test
    fun mergeRawDocumentsDedupesWeightRows() {
        // #39: same date+value written under different ids (and different wire
        // styles: Android writes 80.0, the PWA writes 80) must collapse, while
        // distinct rows and tombstones pass through.
        val phone = """
            {"export":{"app":"Chompass","kind":"sync","format_version":"1.0"},
             "food_entries":[],"favorites":[],
             "weights":[
               {"id":"11111111-1111-4111-8111-111111111111","updated_at":"2026-07-20T08:00:00Z","deleted_at":null,"date":"2026-07-20T08:00:00Z","weight_kg":80.0},
               {"id":"33333333-3333-4333-8333-333333333333","updated_at":"2026-07-19T08:00:00Z","deleted_at":null,"date":"2026-07-19T08:00:00Z","weight_kg":78.9},
               {"id":"99999999-9999-4999-8999-999999999999","updated_at":"2026-07-20T08:00:00Z","deleted_at":"2026-07-20T08:00:00Z"}
             ],
             "body_fat":[],"measurements":[],"water":[],"recipes":[],"profile":null,"prefs":null}
        """.trimIndent()
        val desktop = """
            {"export":{"app":"Chompass","kind":"sync","format_version":"1.0"},
             "food_entries":[],"favorites":[],
             "weights":[
               {"id":"22222222-2222-4222-8222-222222222222","updated_at":"2026-07-21T08:00:00Z","deleted_at":null,"date":"2026-07-20T08:00:00Z","weight_kg":80}
             ],
             "body_fat":[],"measurements":[],"water":[],"recipes":[],"profile":null,"prefs":null}
        """.trimIndent()
        val local = (SyncDocument.parse(phone, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed.raw
        val remote = (SyncDocument.parse(desktop, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed.raw
        val merged = SyncDocument.mergeRawDocuments(local, remote)
        val weights = merged["weights"]!!.jsonArray
        assertEquals(3, weights.size)
        val ids = weights.map { it.jsonObject["id"]!!.jsonPrimitive.content }.toSet()
        // The 80.0/80 duplicate collapsed to the newest row (remote 2222...).
        assertTrue("22222222-2222-4222-8222-222222222222" in ids)
        assertTrue("11111111-1111-4111-8111-111111111111" !in ids)
        // Distinct row and tombstone pass through untouched.
        assertTrue("33333333-3333-4333-8333-333333333333" in ids)
        assertTrue("99999999-9999-4999-8999-999999999999" in ids)
        assertTrue(weights.any { it.jsonObject["deleted_at"] != null })
    }

    @Test
    fun buildRoundTripsDatesInZone() {
        // EMUI java.time defect: LocalDate/LocalTime.ofInstant are missing on some
        // Android 10 ROMs. buildJson must use atZone(...).toLocalDate()/toLocalTime()
        // so sync export works there; this pins the equivalent output.
        val zone = ZoneId.of("Europe/Berlin")
        val food = FoodEntry(
            name = "Oats",
            calories = 300,
            protein = 10.0,
            carbs = 50.0,
            fat = 5.0,
            timestamp = Instant.parse("2026-08-15T22:30:00Z"),
            source = FoodSource.MANUAL,
            mealType = MealType.BREAKFAST.id,
        )
        val water = WaterEntry(date = Instant.parse("2026-08-15T23:00:00Z"), milliliters = 250)
        val json = SyncDocument.buildJson(
            foodEntries = listOf(food),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = listOf(water),
            recipes = emptyList(),
            zone = zone,
        )
        val result = SyncDocument.parse(json, zone)
        assertTrue("expected Success but was $result", result is SyncDocument.ParseResult.Success)
        // The wire date/time are exactly what the atZone(...) conversion emits.
        val root = Json.parseToJsonElement(json).jsonObject
        val foodWire = root["food_entries"]!!.jsonArray.single().jsonObject
        // 22:30Z in Europe/Berlin (UTC+2 in August) is 2026-08-16 00:30 local.
        assertEquals("2026-08-16", foodWire["date"]!!.jsonPrimitive.content)
        assertEquals("00:30", foodWire["time"]!!.jsonPrimitive.content)
        val waterWire = root["water"]!!.jsonArray.single().jsonObject
        assertEquals("2026-08-16", waterWire["date"]!!.jsonPrimitive.content)
    }

    @Test
    fun dateOnlyTrackerRowsParseInTheLocalZone() {
        // A15: water/nicotine/caffeine carry a date-only `date`. Parsing it as
        // UTC midnight shifted the row a day in a negative-offset zone.
        val utc = ZoneOffset.UTC
        val newYork = ZoneId.of("America/New_York")
        val stamp = Instant.parse("2026-08-15T23:00:00Z")
        val json = SyncDocument.buildJson(
            foodEntries = emptyList(),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = listOf(WaterEntry(date = stamp, milliliters = 250)),
            nicotine = listOf(NicotineEntry(date = stamp, count = 1)),
            caffeine = listOf(CaffeineEntry(date = stamp, mg = 95.0)),
            recipes = emptyList(),
            zone = utc,
        )
        val root = Json.parseToJsonElement(json).jsonObject
        assertEquals("2026-08-15", root["water"]!!.jsonArray.single().jsonObject["date"]!!.jsonPrimitive.content)
        assertEquals(
            "2026-08-15",
            root["nicotine_entries"]!!.jsonArray.single().jsonObject["date"]!!.jsonPrimitive.content,
        )
        assertEquals(
            "2026-08-15",
            root["caffeine_entries"]!!.jsonArray.single().jsonObject["date"]!!.jsonPrimitive.content,
        )

        val result = SyncDocument.parse(json, newYork)
        assertTrue("expected Success but was $result", result is SyncDocument.ParseResult.Success)
        val parsed = (result as SyncDocument.ParseResult.Success).parsed
        val written = LocalDate.of(2026, 8, 15)
        assertEquals(written, parsed.water.single().entry!!.date.atZone(newYork).toLocalDate())
        assertEquals(written, parsed.nicotine.single().entry!!.date.atZone(newYork).toLocalDate())
        assertEquals(written, parsed.caffeine.single().entry!!.date.atZone(newYork).toLocalDate())
    }

    @Test
    fun buildWritesTimestampInstantBesideWallClock() {
        // #122: food rows carry an additive UTC instant, authoritative for
        // entry time; date/time stay as the writing device's zone rendering
        // so older readers keep working unchanged.
        val zone = ZoneId.of("Europe/Berlin")
        val food = FoodEntry(
            name = "Oats",
            calories = 300,
            protein = 10.0,
            carbs = 50.0,
            fat = 5.0,
            timestamp = Instant.parse("2026-08-15T22:30:00Z"),
            source = FoodSource.MANUAL,
            mealType = MealType.BREAKFAST.id,
        )
        val json = SyncDocument.buildJson(
            foodEntries = listOf(food),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = emptyList(),
            recipes = emptyList(),
            zone = zone,
        )
        val foodWire = Json.parseToJsonElement(json).jsonObject["food_entries"]!!.jsonArray.single().jsonObject
        assertEquals("2026-08-15T22:30:00Z", foodWire["timestamp"]!!.jsonPrimitive.content)
        assertEquals("2026-08-16", foodWire["date"]!!.jsonPrimitive.content)
        assertEquals("00:30", foodWire["time"]!!.jsonPrimitive.content)
    }

    @Test
    fun parsePrefersTimestampInstantOverWallClock() {
        // #122: the instant wins even when date/time disagree, and entry
        // placement never depends on the reading device's zone (the traveler
        // case: rows synced abroad must not shift when read back home).
        val hostile = """
            {"export":{"app":"Chompass","kind":"sync","format_version":"1.4"},
             "food_entries":[{"id":"22222222-2222-4222-8222-222222222222","updated_at":"2026-10-30T23:00:00Z",
               "deleted_at":null,"name":"Hawaii lunch","date":"2026-10-30","time":"12:00",
               "timestamp":"2026-10-31T00:00:00Z","meal_type":"lunch","calories":100,
               "protein_g":1.0,"carbs_g":1.0,"fat_g":1.0,"source":"manual"}],
             "favorites":[],"weights":[],"body_fat":[],"measurements":[],"water":[],"recipes":[]}
        """.trimIndent()
        val result = SyncDocument.parse(hostile, ZoneId.of("Asia/Tokyo"))
        assertTrue("expected Success but was $result", result is SyncDocument.ParseResult.Success)
        val entry = (result as SyncDocument.ParseResult.Success).parsed.foodEntries.single().entry
        assertEquals(Instant.parse("2026-10-31T00:00:00Z"), entry!!.timestamp)
    }

    @Test
    fun parseWithoutTimestampFallsBackToWallClockInReaderZone() {
        // Rows written before the timestamp field keep their legacy
        // semantics: date/time interpreted in the reading device's zone.
        fun parseLegacy(zoneTag: String): Instant {
            val doc = """
                {"export":{"app":"Chompass","kind":"sync","format_version":"1.3"},
                 "food_entries":[{"id":"33333333-3333-4333-8333-333333333333","updated_at":"2026-10-30T23:00:00Z",
                   "deleted_at":null,"name":"Legacy lunch","date":"2026-10-30","time":"12:00","meal_type":"lunch",
                   "calories":100,"protein_g":1.0,"carbs_g":1.0,"fat_g":1.0,"source":"manual"}],
                 "favorites":[],"weights":[],"body_fat":[],"measurements":[],"water":[],"recipes":[]}
            """.trimIndent()
            val result = SyncDocument.parse(doc, ZoneId.of(zoneTag))
            assertTrue("expected Success but was $result", result is SyncDocument.ParseResult.Success)
            return (result as SyncDocument.ParseResult.Success).parsed.foodEntries.single().entry!!.timestamp
        }
        assertEquals(Instant.parse("2026-10-30T12:00:00Z"), parseLegacy("UTC"))
        assertEquals(Instant.parse("2026-10-30T03:00:00Z"), parseLegacy("Asia/Tokyo"))
    }

    @Test
    fun buildRoundTripsEmoji() {
        // Entry emoji must survive the sync wire (#34 family): photos are
        // intentionally excluded, emoji is not.
        val food = FoodEntry(
            name = "Oats",
            calories = 300,
            protein = 10.0,
            carbs = 50.0,
            fat = 5.0,
            timestamp = Instant.parse("2026-08-15T22:30:00Z"),
            source = FoodSource.MANUAL,
            mealType = MealType.BREAKFAST.id,
            emoji = "🥣",
        )
        val json = SyncDocument.buildJson(
            foodEntries = listOf(food),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = emptyList(),
            recipes = emptyList(),
            zone = ZoneOffset.UTC,
        )
        val result = SyncDocument.parse(json, ZoneOffset.UTC)
        assertTrue("expected Success but was $result", result is SyncDocument.ParseResult.Success)
        val parsed = (result as SyncDocument.ParseResult.Success).parsed
        assertEquals("🥣", parsed.foodEntries.single().entry?.emoji)
    }

    @Test
    fun buildRoundTripsCaffeine() {
        // Caffeine rides the food wire as an optional mg field (caffeine plan 4.6).
        val food = FoodEntry(
            name = "Espresso",
            calories = 5,
            protein = 0.0,
            carbs = 1.0,
            fat = 0.0,
            timestamp = Instant.parse("2026-08-15T08:00:00Z"),
            source = FoodSource.MANUAL,
            mealType = MealType.BREAKFAST.id,
            caffeine = 95.0,
        )
        val json = SyncDocument.buildJson(
            foodEntries = listOf(food),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = emptyList(),
            recipes = emptyList(),
            zone = ZoneOffset.UTC,
        )
        val result = SyncDocument.parse(json, ZoneOffset.UTC)
        assertTrue("expected Success but was $result", result is SyncDocument.ParseResult.Success)
        val parsed = (result as SyncDocument.ParseResult.Success).parsed
        assertEquals(95.0, parsed.foodEntries.single().entry?.caffeine)
    }

    @Test
    fun buildRoundTripsConstituentMicros() {
        // #86: constituent micros ride the sync wire (1.3); absent stays null.
        val food = FoodEntry(
            name = "Bowl",
            calories = 520,
            protein = 42.0,
            carbs = 40.0,
            fat = 18.0,
            timestamp = Instant.parse("2026-08-15T12:00:00Z"),
            source = FoodSource.MANUAL,
            mealType = MealType.LUNCH.id,
            constituents = listOf(
                FoodConstituent(
                    name = "Chicken",
                    calories = 280,
                    protein = 32.0,
                    carbs = 0.0,
                    fat = 12.0,
                    servingSizeGrams = 150.0,
                    saturatedFat = 4.5,
                    cholesterol = 145.0,
                    sodium = 320.0,
                    vitaminB12 = 0.5,
                ),
            ),
        )
        val json = SyncDocument.buildJson(
            foodEntries = listOf(food),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = emptyList(),
            recipes = emptyList(),
            zone = ZoneOffset.UTC,
        )
        val root = Json.parseToJsonElement(json).jsonObject
        val row = root["food_entries"]!!.jsonArray.single().jsonObject["constituents"]!!
            .jsonArray.single().jsonObject
        assertEquals(4.5, row["saturated_fat_g"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(145.0, row["cholesterol_mg"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(320.0, row["sodium_mg"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(0.5, row["vitamin_b12_mcg"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertTrue(row["caffeine_mg"] is kotlinx.serialization.json.JsonNull)

        val result = SyncDocument.parse(json, ZoneOffset.UTC)
        assertTrue("expected Success but was $result", result is SyncDocument.ParseResult.Success)
        val got = (result as SyncDocument.ParseResult.Success).parsed
            .foodEntries.single().entry!!.constituents.single()
        assertEquals(4.5, got.saturatedFat)
        assertEquals(145.0, got.cholesterol)
        assertEquals(320.0, got.sodium)
        assertEquals(0.5, got.vitaminB12)
        assertEquals(null, got.caffeine)
        assertEquals(null, got.sugar)
    }

    @Test
    fun buildRoundTripsNicotineEntries() {
        // Optional nicotine tracker rides its own sync array + revisions kind.
        val nicotine = NicotineEntry(
            date = Instant.parse("2026-08-15T10:00:00Z"),
            kind = "pouch",
            count = 2,
            mg = 6.5,
        )
        val json = SyncDocument.buildJson(
            foodEntries = emptyList(),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = emptyList(),
            nicotine = listOf(nicotine),
            recipes = emptyList(),
            zone = ZoneOffset.UTC,
        )
        val result = SyncDocument.parse(json, ZoneOffset.UTC)
        assertTrue("expected Success but was $result", result is SyncDocument.ParseResult.Success)
        val parsed = (result as SyncDocument.ParseResult.Success).parsed
        val wire = parsed.nicotine.single()
        assertEquals(nicotine.id, wire.entry?.id)
        assertEquals("pouch", wire.entry?.kind)
        assertEquals(2, wire.entry?.count)
        assertEquals(6.5, wire.entry?.mg)
        // The wire key and kind are what the PWA mirrors.
        val root = Json.parseToJsonElement(json).jsonObject
        val wireArray = root["nicotine_entries"]!!.jsonArray
        assertEquals(1, wireArray.size)
        assertEquals("pouch", wireArray.single().jsonObject["kind"]!!.jsonPrimitive.content)
        assertEquals("2026-08-15", wireArray.single().jsonObject["date"]!!.jsonPrimitive.content)
    }

    @Test
    fun parseNicotineCustomKindRoundTripsVerbatim() {
        // Old/new client interop (#55 follow-up): custom preset kinds are free
        // strings on the wire. New clients round-trip them verbatim; old
        // clients degrade them to "other" on their side (mg/count preserved).
        val nicotine = NicotineEntry(
            date = Instant.parse("2026-08-15T10:00:00Z"),
            kind = "t_abcd1234",
            count = 1,
            mg = 6.0,
        )
        val json = SyncDocument.buildJson(
            foodEntries = emptyList(),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = emptyList(),
            nicotine = listOf(nicotine),
            recipes = emptyList(),
            zone = ZoneOffset.UTC,
        )
        val root = Json.parseToJsonElement(json).jsonObject
        assertEquals("t_abcd1234", root["nicotine_entries"]!!.jsonArray.single().jsonObject["kind"]!!.jsonPrimitive.content)
        val parsed = (SyncDocument.parse(json, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed
        assertEquals("t_abcd1234", parsed.nicotine.single().entry?.kind)
        assertEquals(6.0, parsed.nicotine.single().entry?.mg)

        // Caffeine custom kinds round-trip too.
        val caffeine = CaffeineEntry(
            date = Instant.parse("2026-08-15T10:00:00Z"),
            kind = "t_c0ffee01",
            mg = 65.0,
        )
        val caffeineJson = SyncDocument.buildJson(
            foodEntries = emptyList(),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = emptyList(),
            nicotine = emptyList(),
            caffeine = listOf(caffeine),
            recipes = emptyList(),
            zone = ZoneOffset.UTC,
        )
        val caffeineParsed = (SyncDocument.parse(caffeineJson, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed
        assertEquals("t_c0ffee01", caffeineParsed.caffeine.single().entry?.kind)
        assertEquals(65.0, caffeineParsed.caffeine.single().entry?.mg)
    }

    @Test
    fun parseNicotineAbsentKindDefaultsAndUnknownPassesThrough() {
        // Old/new client interop: an unknown wire kind must not break the parse.
        val json = SyncDocument.buildJson(
            foodEntries = emptyList(),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = emptyList(),
            nicotine = emptyList(),
            recipes = emptyList(),
            zone = ZoneOffset.UTC,
        )
        val root = Json.parseToJsonElement(json).jsonObject
        val withUnknownKind = buildJsonObject {
            put("export", root["export"]!!)
            put("food_entries", buildJsonArray {})
            put("favorites", buildJsonArray {})
            put("weights", buildJsonArray {})
            put("body_fat", buildJsonArray {})
            put("measurements", buildJsonArray {})
            put("water", buildJsonArray {})
            put("nicotine_entries", buildJsonArray {
                add(buildJsonObject {
                    put("id", "eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee")
                    put("updated_at", "2026-08-15T10:00:00Z")
                    put("deleted_at", null)
                    put("date", "2026-08-15")
                    put("kind", "snus_future")
                    put("count", 3)
                })
            })
            put("recipes", buildJsonArray {})
        }
        val result = SyncDocument.parse(withUnknownKind.toString(), ZoneOffset.UTC)
        assertTrue("expected Success but was $result", result is SyncDocument.ParseResult.Success)
        val entry = (result as SyncDocument.ParseResult.Success).parsed.nicotine.single().entry
        // Unknown ids pass through verbatim (custom-preset interop); they
        // render as the localized "Other" fallback when not in the catalog.
        assertEquals("snus_future", entry?.kind)
        assertEquals(3, entry?.count)
    }

    @Test
    fun parseNicotineAbsentKindDefaultsToCigarette() {
        val json = SyncDocument.buildJson(
            foodEntries = emptyList(),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = emptyList(),
            nicotine = emptyList(),
            recipes = emptyList(),
            zone = ZoneOffset.UTC,
        )
        val root = Json.parseToJsonElement(json).jsonObject
        val noKind = buildJsonObject {
            put("export", root["export"]!!)
            put("food_entries", buildJsonArray {})
            put("favorites", buildJsonArray {})
            put("weights", buildJsonArray {})
            put("body_fat", buildJsonArray {})
            put("measurements", buildJsonArray {})
            put("water", buildJsonArray {})
            put("nicotine_entries", buildJsonArray {
                add(buildJsonObject {
                    put("id", "eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee")
                    put("updated_at", "2026-08-15T10:00:00Z")
                    put("deleted_at", null)
                    put("date", "2026-08-15")
                    put("count", 2)
                })
            })
            put("recipes", buildJsonArray {})
        }
        val result = SyncDocument.parse(noKind.toString(), ZoneOffset.UTC)
        assertTrue("expected Success but was $result", result is SyncDocument.ParseResult.Success)
        val entry = (result as SyncDocument.ParseResult.Success).parsed.nicotine.single().entry
        // Absent kind defaults like the web's ?? default.
        assertEquals("cigarette", entry?.kind)
    }

    @Test
    fun dailyNotesRoundTripAndTombstone() {
        val note = DailyNote(
            id = DailyNote.idFor(LocalDate.of(2026, 8, 3)),
            date = LocalDate.of(2026, 8, 3),
            text = "Solid day: energy held up.",
        )
        val json = SyncDocument.buildJson(
            foodEntries = emptyList(),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = emptyList(),
            dailyNotes = listOf(note),
            recipes = emptyList(),
            revisions = mapOf(
                note.id.toString() to SyncDocument.Revision(
                    updatedAt = "2026-08-03T21:00:00Z",
                    kind = "daily_note",
                ),
                // A tombstoned note from another day must ride along.
                "00000000-0000-0000-0000-0000000050b2" to SyncDocument.Revision(
                    updatedAt = "2026-07-24T21:00:00Z",
                    deletedAt = "2026-07-24T22:00:00Z",
                    kind = "daily_note",
                ),
            ),
            zone = ZoneOffset.UTC,
        )
        val root = Json.parseToJsonElement(json).jsonObject
        val notesWire = root["daily_notes"]!!.jsonArray
        // Live note + tombstone, and the format stamped 1.3.
        assertEquals(2, notesWire.size)
        val export = root["export"]!!.jsonObject
        assertEquals("1.3", export["format_version"]!!.jsonPrimitive.content)

        val result = SyncDocument.parse(json, ZoneOffset.UTC)
        assertTrue("expected Success but was $result", result is SyncDocument.ParseResult.Success)
        val parsed = (result as SyncDocument.ParseResult.Success).parsed
        assertEquals(1, parsed.dailyNotes.count { it.entry != null })
        assertEquals(1, parsed.dailyNotes.count { it.deletedAt != null })
        val live = parsed.dailyNotes.first { it.entry != null }.entry!!
        assertEquals(LocalDate.of(2026, 8, 3), live.date)
        assertEquals(note.id, live.id)
        assertEquals("Solid day: energy held up.", live.text)
    }

    @Test
    fun dailyNotesMergeCollapsesSameDayLastWriteWins() {
        val phone = """
            {"export":{"app":"Chompass","kind":"sync","format_version":"1.2"},
             "food_entries":[],"favorites":[],"weights":[],"body_fat":[],"measurements":[],"water":[],
             "daily_notes":[
               {"id":"00000000-0000-0000-0000-0000000050b2","updated_at":"2026-07-24T18:00:00Z","deleted_at":null,"date":"2026-07-24","text":"phone draft"}
             ],
             "recipes":[],"profile":null,"prefs":null}
        """.trimIndent()
        val desktop = """
            {"export":{"app":"Chompass","kind":"sync","format_version":"1.2"},
             "food_entries":[],"favorites":[],"weights":[],"body_fat":[],"measurements":[],"water":[],
             "daily_notes":[
               {"id":"00000000-0000-0000-0000-0000000050b2","updated_at":"2026-07-24T19:00:00Z","deleted_at":null,"date":"2026-07-24","text":"desktop wins"}
             ],
             "recipes":[],"profile":null,"prefs":null}
        """.trimIndent()
        val local = (SyncDocument.parse(phone, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed.raw
        val remote = (SyncDocument.parse(desktop, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed.raw
        val merged = SyncDocument.mergeRawDocuments(local, remote)
        val notes = merged["daily_notes"]!!.jsonArray
        assertEquals(1, notes.size)
        assertEquals(
            "desktop wins",
            notes.single().jsonObject["text"]!!.jsonPrimitive.content,
        )
    }

    @Test
    fun importsStillAcceptSync11() {
        // Old documents (no daily_notes key) keep parsing under 1.2 rules.
        val legacy = """
            {"export":{"app":"Chompass","kind":"sync","format_version":"1.1"},
             "food_entries":[],"favorites":[],"weights":[],"body_fat":[],"measurements":[],"water":[],
             "recipes":[],"profile":null,"prefs":null}
        """.trimIndent()
        val result = SyncDocument.parse(legacy, ZoneOffset.UTC)
        assertTrue("expected Success but was $result", result is SyncDocument.ParseResult.Success)
        val parsed = (result as SyncDocument.ParseResult.Success).parsed
        assertTrue(parsed.dailyNotes.isEmpty())
        // The #60 goal journal rides the same optional-array rule.
        assertTrue(parsed.goalJournal.isEmpty())
    }

    @Test
    fun goalJournalRoundTripsWithDeterministicIds() {
        val day = LocalDate.of(2026, 7, 23)
        val entry = app.chompass.models.GoalJournalEntry(
            date = day.toString(),
            calories = 2100,
            proteinG = 150,
            carbsG = 160,
            fatG = 78,
            profileId = "r",
            profileName = "Rest day",
            updatedAtMillis = 1_784_300_700_000L,
            source = app.chompass.models.GoalJournalSource.MANUAL_SWITCH,
        )
        val json = SyncDocument.buildJson(
            foodEntries = emptyList(),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = emptyList(),
            recipes = emptyList(),
            goalJournal = listOf(entry),
            zone = ZoneOffset.UTC,
        )
        val root = Json.parseToJsonElement(json).jsonObject
        val wire = root["goal_journal"]!!.jsonArray.single().jsonObject
        // Deterministic per-day id (daily_notes scheme) — merge-by-id == per-day LWW.
        assertEquals(app.chompass.models.GoalJournal.idFor(day).toString(), wire["id"]!!.jsonPrimitive.content)
        assertEquals("2026-07-23", wire["date"]!!.jsonPrimitive.content)
        assertEquals("manual_switch", wire["source"]!!.jsonPrimitive.content)
        assertEquals(2100, wire["calories"]!!.jsonPrimitive.content.toInt())

        val parsed = (SyncDocument.parse(json, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed
        val live = parsed.goalJournal.single().entry!!
        assertEquals(entry, live)
        assertEquals(1_784_300_700_000L, live.updatedAtMillis)
    }

    @Test
    fun goalJournalMergeCollapsesSameDayLastWriteWins() {
        val id = app.chompass.models.GoalJournal.idFor(LocalDate.of(2026, 7, 24)).toString()
        val phone = """
            {"export":{"app":"Chompass","kind":"sync","format_version":"1.2"},
             "food_entries":[],"favorites":[],"weights":[],"body_fat":[],"measurements":[],"water":[],
             "goal_journal":[
               {"id":"$id","updated_at":"2026-07-24T18:00:00Z","deleted_at":null,"date":"2026-07-24","calories":2800,"protein_g":170,"carbs_g":350,"fat_g":78,"profile_id":"t","profile_name":"Training day","source":"plan"}
             ],
             "recipes":[],"profile":null,"prefs":null}
        """.trimIndent()
        val desktop = """
            {"export":{"app":"Chompass","kind":"sync","format_version":"1.2"},
             "food_entries":[],"favorites":[],"weights":[],"body_fat":[],"measurements":[],"water":[],
             "goal_journal":[
               {"id":"$id","updated_at":"2026-07-24T19:00:00Z","deleted_at":null,"date":"2026-07-24","calories":2100,"protein_g":150,"carbs_g":160,"fat_g":78,"profile_id":"r","profile_name":"Rest day","source":"manual_switch"}
             ],
             "recipes":[],"profile":null,"prefs":null}
        """.trimIndent()
        val local = (SyncDocument.parse(phone, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed.raw
        val remote = (SyncDocument.parse(desktop, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed.raw
        val merged = SyncDocument.mergeRawDocuments(local, remote)
        val rows = merged["goal_journal"]!!.jsonArray
        assertEquals(1, rows.size)
        assertEquals(2100, rows.single().jsonObject["calories"]!!.jsonPrimitive.content.toInt())
        assertEquals("manual_switch", rows.single().jsonObject["source"]!!.jsonPrimitive.content)
    }

    @Test
    fun wipeTombstonesMarksIdDeleted() {
        val id = UUID.fromString("11111111-1111-4111-8111-111111111111")
        val tombs = app.chompass.sync.wipeTombstones(
            listOf(id to "food"),
            "2026-09-29T12:00:00Z",
        )
        val rev = tombs.getValue(id.toString())
        assertEquals("2026-09-29T12:00:00Z", rev.deletedAt)
        assertEquals("food", rev.kind)
    }

    @Test
    fun wipeTombstoneWinsOverOlderRemoteFood() {
        val id = UUID.fromString("11111111-1111-4111-8111-111111111111")
        val tombs = app.chompass.sync.wipeTombstones(
            listOf(id to "food"),
            "2026-09-29T12:00:00Z",
        )
        val revisions = tombs.mapValues { (_, rev) ->
            SyncDocument.Revision(
                updatedAt = rev.updatedAt,
                deletedAt = rev.deletedAt,
                kind = rev.kind,
            )
        }
        val localJson = SyncDocument.buildJson(
            foodEntries = emptyList(),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = emptyList(),
            recipes = emptyList(),
            revisions = revisions,
            zone = ZoneOffset.UTC,
        )
        val remote = """
            {"export":{"app":"Chompass","kind":"sync","format_version":"1.0"},
             "food_entries":[{"id":"$id","updated_at":"2026-09-01T00:00:00Z","deleted_at":null,"name":"Oats","date":"2026-09-01","time":"08:00","meal_type":"breakfast","calories":300,"protein_g":10,"carbs_g":50,"fat_g":5}],
             "favorites":[],"weights":[],"body_fat":[],"measurements":[],"water":[],"recipes":[],"profile":null,"prefs":null}
        """.trimIndent()
        val local = (SyncDocument.parse(localJson, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed.raw
        val remoteRaw = (SyncDocument.parse(remote, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed.raw
        val merged = SyncDocument.mergeRawDocuments(local, remoteRaw)
        val parsed = (SyncDocument.parse(merged.toString(), ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed
        assertTrue(parsed.foodEntries.none { it.id == id.toString() && it.entry != null })
    }

    @Test
    fun compositionRowsRoundTripAndStamp15() {
        val t0 = Instant.parse("2026-07-20T07:10:00Z")
        val entry = BodyCompositionEntry(
            date = t0,
            boneMassKg = 3.2,
            totalBodyWaterKg = 45.6,
            muscleMassKg = 30.1,
            leanMassKg = 64.9,
            visceralFatRating = 8.0,
        )
        val json = SyncDocument.buildJson(
            foodEntries = emptyList(),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            compositions = listOf(entry),
            water = emptyList(),
            recipes = emptyList(),
            zone = ZoneOffset.UTC,
        )
        assertTrue(
            "expected a 1.5 stamp",
            json.contains("\"format_version\": \"${SyncDocument.FORMAT_VERSION_COMPOSITION}\""),
        )
        val parsed = (SyncDocument.parse(json, ZoneOffset.UTC) as SyncDocument.ParseResult.Success).parsed
        val row = parsed.compositions.single().entry!!
        assertEquals(entry.id, row.id)
        assertEquals(3.2, row.boneMassKg!!, 0.0001)
        assertEquals(45.6, row.totalBodyWaterKg!!, 0.0001)
        assertEquals(30.1, row.muscleMassKg!!, 0.0001)
        assertEquals(64.9, row.leanMassKg!!, 0.0001)
        assertEquals(8.0, row.visceralFatRating!!, 0.0001)
    }

    @Test
    fun compositionFreeDocumentStaysAtBaseVersion() {
        val json = SyncDocument.buildJson(
            foodEntries = emptyList(),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = emptyList(),
            recipes = emptyList(),
            zone = ZoneOffset.UTC,
        )
        assertTrue(json.contains("\"format_version\": \"${SyncDocument.FORMAT_VERSION}\""))
        // The array is always emitted (like every other sync list) but empty; older
        // readers ignore the unknown key, and the stamp stays at the base version.
        assertTrue(json.contains("\"body_composition\": []"))
    }

    @Test
    fun compositionSampleFixtureParses() {
        val json = ParityFixtures.readText("sync-composition-sample.json")
        val result = SyncDocument.parse(json, ZoneOffset.UTC)
        assertTrue("expected Success but was $result", result is SyncDocument.ParseResult.Success)
        val parsed = (result as SyncDocument.ParseResult.Success).parsed
        // Two live rows + one tombstone.
        assertEquals(3, parsed.compositions.size)
        assertEquals(2, parsed.compositions.count { it.entry != null })
        val live = parsed.compositions.firstNotNullOf { row -> row.entry?.takeIf { it.leanMassKg != null } }
        assertEquals(64.9, live.leanMassKg!!, 0.0001)
        assertTrue(parsed.compositions.any { it.deletedAt != null })
    }

    @Test
    fun `a leading byte order mark is ignored`() {
        val json = "\uFEFF" + ParityFixtures.readText("sync-sample.json")
        assertTrue(SyncDocument.parse(json, ZoneOffset.UTC) is SyncDocument.ParseResult.Success)
    }

    @Test
    fun `malformed json is Malformed`() {
        assertTrue(SyncDocument.parse("{not json", ZoneOffset.UTC) is SyncDocument.ParseResult.Malformed)
    }

    @Test
    fun `unknown version or kind is UnsupportedFormat`() {
        assertEquals(
            SyncDocument.ParseResult.UnsupportedFormat,
            SyncDocument.parse("""{"export":{"app":"Chompass","kind":"sync","format_version":"2.0"}}""", ZoneOffset.UTC),
        )
        assertEquals(
            SyncDocument.ParseResult.UnsupportedFormat,
            SyncDocument.parse("""{"export":{"app":"Chompass","kind":"diary","format_version":"1.5"}}""", ZoneOffset.UTC),
        )
    }

    private fun planDoc(fields: String, updatedAt: String = "2026-12-29T10:00:00Z") = Json.parseToJsonElement(
        """{"export":{"app":"Chompass","kind":"sync","format_version":"1.3"},"food_entries":[{
        "id":"00000000-0000-0000-0000-0000000000a1","name":"Soup","updated_at":"$updatedAt",
        "date":"2026-12-30","time":"12:00","calories":500$fields}]}""",
    ).jsonObject

    private fun mergedPlan(local: kotlinx.serialization.json.JsonObject, remote: kotlinx.serialization.json.JsonObject) =
        (SyncDocument.parse(SyncDocument.mergeRawDocuments(local, remote).toString(), ZoneOffset.UTC) as SyncDocument.ParseResult.Success)
            .parsed.foodEntries.single()

    @Test
    fun plannedFlagIsNullWhenTheWriterPredatesIt() {
        assertEquals(null, mergedPlan(planDoc(""), planDoc("")).planned)
        assertEquals(null, mergedPlan(planDoc(""), planDoc(""","planned":null""")).planned)
        assertEquals(true, mergedPlan(planDoc(""","planned":true"""), planDoc(""","planned":true""")).entry?.planned)
    }

    @Test
    fun planWinsWhenTwoCopiesOfOneRevisionDisagree() {
        val plan = planDoc(""","planned":true""")
        assertEquals(true, mergedPlan(plan, planDoc("")).planned)
        assertEquals(true, mergedPlan(plan, planDoc(""","planned":false""")).planned)
        assertEquals(true, mergedPlan(planDoc(""","planned":false"""), plan).planned)
    }

    @Test
    fun loggingOrDeletingAPlanElsewhereWins() {
        val plan = planDoc(""","planned":true""")
        assertEquals(false, mergedPlan(plan, planDoc(""","planned":false""", updatedAt = "2026-12-29T11:00:00Z")).planned)
        assertEquals(null, mergedPlan(plan, planDoc(""","deleted_at":"2026-12-29T10:00:00Z"""")).entry)
    }
}
