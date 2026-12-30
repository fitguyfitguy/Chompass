package app.chompass.export

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import app.chompass.services.InputSanitizer
import app.chompass.models.FoodConstituent
import app.chompass.models.FoodEntry
import app.chompass.models.FoodGroundingProvenance
import app.chompass.models.FoodSource
import app.chompass.models.GroundedComponentProvenance
import app.chompass.models.MealCatalog
import app.chompass.models.MealDef
import app.chompass.models.MealType
import app.chompass.models.NutrientSourceKind
import app.chompass.models.ServingUnitOption
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.floor

sealed class DiaryImportResult {
    data class Success(
        val entries: List<FoodEntry>,
        val untrackedDates: Set<LocalDate> = emptySet(),
        val untrackedKcalByDay: Map<LocalDate, Int> = emptyMap(),
        val notesByDay: Map<LocalDate, String> = emptyMap(),
        val mealCatalog: List<MealDef> = emptyList(),
        /** Content-addressed photo refs (ZIP-relative) keyed by entry id; bytes come from the archive. */
        val photosByEntryId: Map<String, List<String>> = emptyMap(),
    ) : DiaryImportResult()
    object EmptyPayload : DiaryImportResult()
    data class UnsupportedFormat(val reason: String) : DiaryImportResult()
    data class Malformed(val reason: String) : DiaryImportResult()
}

/**
 * Parses the JSON structure emitted by [DiaryExporter] (and upstream Fud AI) into [FoodEntry] rows.
 * Accepts format 1.0 (macros), 1.1 (macros + micros), 1.2 (serving units + constituents),
 * 1.3 (day notes, #58a), 1.4 (custom meal types, #61), 1.5 (constituent
 * micros, #86), 1.6 (untracked days, #106), and 1.7 (opt-in photo refs,
 * #122). Exports stamp 1.7 only when photos are included, else 1.6.
 */
object DiaryImporter {
    /** Versions accepted on import. New exports stamp 1.7 only with photos, else 1.6. */
    private val SUPPORTED_IMPORT_VERSIONS = setOf("1.0", "1.1", "1.2", "1.3", "1.4", "1.5", "1.6", "1.7")

    private val parser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parse(jsonText: String, zone: ZoneId = ZoneId.systemDefault()): DiaryImportResult {
        val root = try {
            parser.parseToJsonElement(jsonText.withoutByteOrderMark()).jsonObject
        } catch (t: Throwable) {
            // The UI copy is generic; a parser message leaks JSON internals.
            return DiaryImportResult.Malformed("invalid JSON")
        }

        val export = root["export"]?.asObjectOrNull()
            ?: return DiaryImportResult.UnsupportedFormat("missing export metadata")
        val appRaw = export["app"]?.asString().orEmpty().trim()
        val app = appRaw.lowercase()
        if (app != "chompass" && app != "fud ai" && app != "nofud") {
            return DiaryImportResult.UnsupportedFormat(
                if (appRaw.isEmpty()) "missing app" else "unrecognized app \"$appRaw\"",
            )
        }

        val version = export["format_version"]?.asString()
        if (version == null || version !in SUPPORTED_IMPORT_VERSIONS) {
            return DiaryImportResult.UnsupportedFormat(
                "unsupported format_version \"${version ?: ""}\" (need ${SUPPORTED_IMPORT_VERSIONS.sorted().joinToString(", ")})",
            )
        }

        val mealCatalog = parseImportedMealCatalog(export["meal_catalog"]?.asArrayOrNull())

        val days = root["days"]?.asArrayOrNull()
            ?: return DiaryImportResult.UnsupportedFormat("missing days array")
        if (days.isEmpty()) return DiaryImportResult.EmptyPayload

        val collected = mutableListOf<FoodEntry>()
        val untrackedDates = mutableSetOf<LocalDate>()
        val untrackedKcal = mutableMapOf<LocalDate, Int>()
        val notesByDay = mutableMapOf<LocalDate, String>()
        val photosByEntryId = mutableMapOf<String, List<String>>()
        for (dayElement in days) {
            val day = dayElement.asObjectOrNull()
                ?: return DiaryImportResult.Malformed("Invalid day object")
            val date = day["date"]?.asString()?.let { parseDate(it) }
                ?: return DiaryImportResult.Malformed("Invalid day date")
            day["note"]?.asString()?.trim()?.takeIf { it.isNotEmpty() }?.let { notesByDay[date] = it }
            if (day["untracked"]?.asBoolean() == true) {
                untrackedDates += date
                day["untracked_kcal"]?.asInt()?.takeIf { it >= 0 }?.let { untrackedKcal[date] = it }
            }
            val meals = day["meals"]?.asArrayOrNull()
                ?: if (date in untrackedDates) JsonArray(emptyList())
                else return DiaryImportResult.Malformed("Missing meals array")
            for (mealElement in meals) {
                val meal = mealElement.asObjectOrNull()
                    ?: return DiaryImportResult.Malformed("Invalid meal object")
                val mealType = parseMealType(meal["type"]?.asString())
                val items = meal["items"]?.asArrayOrNull()
                    ?: return DiaryImportResult.Malformed("Missing meal items")
                for (itemElement in items) {
                    val item = itemElement.asObjectOrNull()
                        ?: return DiaryImportResult.Malformed("Invalid meal item")
                    val name = item["name"]?.asString()?.trim().orEmpty()
                    if (name.isEmpty()) return DiaryImportResult.Malformed("Food name cannot be blank")
                    // #122: the additive timestamp instant wins; day date + item
                    // time are a legacy fallback interpreted in the reading
                    // device's zone for 1.7-and-older writers.
                    val wireInstant = parseInstant(item["timestamp"]?.asString())
                    val time = parseTime(item["time"]?.asString()) ?: LocalTime.NOON
                    val timestamp = wireInstant ?: date.atTime(time).atZone(zone).toInstant()
                    val photoRefs = item["photos"]?.asArrayOrNull()
                        ?.mapNotNull { it.asString()?.trim() }
                        ?.filter { it.isNotEmpty() }
                        .orEmpty()

                    val entry = FoodEntry(
                        name = name,
                        calories = item["calories"]?.asInt() ?: 0,
                        protein = item["protein_g"]?.asDouble() ?: 0.0,
                        carbs = item["carbs_g"]?.asDouble() ?: 0.0,
                        fat = item["fat_g"]?.asDouble() ?: 0.0,
                        timestamp = timestamp,
                        source = parseSource(item["source"]?.asString()),
                        mealType = mealType,
                        sugar = item["sugar_g"]?.asDouble(),
                        addedSugar = item["added_sugar_g"]?.asDouble(),
                        fiber = item["fiber_g"]?.asDouble(),
                        saturatedFat = item["saturated_fat_g"]?.asDouble(),
                        monounsaturatedFat = item["monounsaturated_fat_g"]?.asDouble(),
                        polyunsaturatedFat = item["polyunsaturated_fat_g"]?.asDouble(),
                        cholesterol = item["cholesterol_mg"]?.asDouble(),
                        sodium = item["sodium_mg"]?.asDouble(),
                        potassium = item["potassium_mg"]?.asDouble(),
                        transFat = item["trans_fat_g"]?.asDouble(),
                        calcium = item["calcium_mg"]?.asDouble(),
                        iron = item["iron_mg"]?.asDouble(),
                        magnesium = item["magnesium_mg"]?.asDouble(),
                        zinc = item["zinc_mg"]?.asDouble(),
                        vitaminA = item["vitamin_a_mcg"]?.asDouble(),
                        vitaminC = item["vitamin_c_mg"]?.asDouble(),
                        vitaminD = item["vitamin_d_mcg"]?.asDouble(),
                        vitaminB12 = item["vitamin_b12_mcg"]?.asDouble(),
                        vitaminE = item["vitamin_e_mg"]?.asDouble(),
                        vitaminK = item["vitamin_k_mcg"]?.asDouble(),
                        folate = item["folate_mcg"]?.asDouble(),
                        omega3 = item["omega3_g"]?.asDouble(),
                        caffeine = item["caffeine_mg"]?.asDouble(),
                        servingSizeGrams = item["quantity_g"]?.asDouble(),
                        servingUnitOptions = parseServingUnitOptions(item["serving_unit_options"]?.asArrayOrNull()),
                        selectedServingUnit = item["selected_serving_unit"]?.asString()?.takeIf { it.isNotBlank() },
                        selectedServingQuantity = item["selected_serving_quantity"]?.asDouble(),
                        customNote = item["note"]?.asString()?.takeIf { it.isNotBlank() },
                        grounding = parseGrounding(item["grounding"]?.asObjectOrNull()),
                        constituents = parseConstituents(item["constituents"]?.asArrayOrNull()),
                        barcode = item["barcode"]?.asString()?.trim()?.takeIf { it.isNotEmpty() },
                    )
                    collected += entry
                    if (photoRefs.isNotEmpty()) photosByEntryId[entry.id.toString()] = photoRefs
                }
            }
        }
        if (collected.isEmpty() && untrackedDates.isEmpty() && notesByDay.isEmpty()) {
            return DiaryImportResult.EmptyPayload
        }
        return DiaryImportResult.Success(
            collected.sortedBy { it.timestamp },
            untrackedDates,
            untrackedKcal,
            notesByDay,
            mealCatalog,
            photosByEntryId,
        )
    }

    private fun parseImportedMealCatalog(arr: JsonArray?): List<MealDef> {
        if (arr == null) return emptyList()
        val out = mutableListOf<MealDef>()
        for (element in arr) {
            val row = element.asObjectOrNull() ?: continue
            val id = row["id"]?.asString()?.trim().orEmpty()
            if (id.isEmpty()) continue
            if (MealType.fromId(id) == null && !MealCatalog.CUSTOM_ID_REGEX.matches(id)) continue
            val label = row["label"]?.asString().orEmpty().trim().take(MealCatalog.MAX_LABEL)
            out += MealDef(id, label, startMinutes = null, enabled = true)
        }
        return out
    }

    /** ISO first; a hand-edited `2026-8-5` (one-digit month or day) is accepted too. */
    private fun parseDate(raw: String): LocalDate? =
        runCatching { LocalDate.parse(padSingleDigitDateParts(raw.trim())) }.getOrNull()

    /** ISO first; a hand-edited `7:05` (one-digit hour) is accepted too. */
    private fun parseTime(raw: String?): LocalTime? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        return runCatching { LocalTime.parse(padSingleDigitHour(cleaned)) }.getOrNull()
    }

    private fun padSingleDigitDateParts(raw: String): String {
        val parts = raw.split('-')
        if (parts.size != 3) return raw
        return parts.mapIndexed { i, part -> if (i > 0 && part.length == 1) "0$part" else part }.joinToString("-")
    }

    private fun padSingleDigitHour(raw: String): String =
        if (raw.length >= 2 && raw[1] == ':' && raw[0] in '0'..'9') "0$raw" else raw

    /** #122: additive ISO-8601 instant on diary items; null when absent/unparsable. */
    private fun parseInstant(raw: String?): Instant? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        return runCatching { Instant.parse(cleaned) }.getOrNull()
            ?: runCatching { Instant.parse(cleaned.replace(" ", "T")) }.getOrNull()
    }

    private fun parseMealType(raw: String?): String {
        val id = raw?.trim().orEmpty()
        if (id.isEmpty()) return MealType.OTHER.id
        return id
    }

    private fun parseSource(raw: String?): FoodSource =
        when (raw?.trim()?.lowercase()) {
            "manually_edited" -> FoodSource.MANUAL
            "barcode" -> FoodSource.BARCODE
            "grounded" -> FoodSource.GROUNDED
            "search" -> FoodSource.SEARCH
            else -> FoodSource.TEXT_INPUT
        }

    private fun parseSourceKind(raw: String?): NutrientSourceKind =
        when (raw?.trim()) {
            "usda" -> NutrientSourceKind.USDA
            "openFoodFacts" -> NutrientSourceKind.OPEN_FOOD_FACTS
            "swiss" -> NutrientSourceKind.SWISS
            "history" -> NutrientSourceKind.HISTORY
            "nutritionLabel" -> NutrientSourceKind.NUTRITION_LABEL
            else -> NutrientSourceKind.MODEL_ESTIMATE
        }

    private fun parseServingUnitOptions(arr: JsonArray?): List<ServingUnitOption> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { el ->
            val o = el.asObjectOrNull() ?: return@mapNotNull null
            val unit = o["unit"]?.asString()?.trim().orEmpty()
            val grams = o["grams_per_unit"]?.asDouble()
            if (unit.isEmpty() || grams == null || grams <= 0) return@mapNotNull null
            ServingUnitOption(
                unit = unit,
                gramsPerUnit = grams,
                quantity = o["quantity"]?.asDouble(),
            )
        }
    }

    private fun parseConstituents(arr: JsonArray?): List<FoodConstituent> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { el ->
            val o = el.asObjectOrNull() ?: return@mapNotNull null
            val name = o["name"]?.asString()?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            FoodConstituent(
                name = name,
                calories = o["calories"]?.asInt() ?: 0,
                protein = o["protein_g"]?.asDouble() ?: 0.0,
                carbs = o["carbs_g"]?.asDouble() ?: 0.0,
                fat = o["fat_g"]?.asDouble() ?: 0.0,
                servingSizeGrams = o["quantity_g"]?.asDouble() ?: 0.0,
                emoji = o["emoji"]?.asString()?.takeIf { it.isNotBlank() },
                servingUnitOptions = parseServingUnitOptions(o["serving_unit_options"]?.asArrayOrNull()),
                selectedServingUnit = o["selected_serving_unit"]?.asString()?.takeIf { it.isNotBlank() },
                selectedServingQuantity = o["selected_serving_quantity"]?.asDouble(),
                // Constituent micros sanitize like the AI parse and meal-share
                // decode (InputSanitizer.micro); entry-level fields keep the
                // pre-existing raw policy.
                sugar = InputSanitizer.micro(o["sugar_g"]?.asDouble()), addedSugar = InputSanitizer.micro(o["added_sugar_g"]?.asDouble()),
                fiber = InputSanitizer.micro(o["fiber_g"]?.asDouble()), saturatedFat = InputSanitizer.micro(o["saturated_fat_g"]?.asDouble()),
                monounsaturatedFat = InputSanitizer.micro(o["monounsaturated_fat_g"]?.asDouble()),
                polyunsaturatedFat = InputSanitizer.micro(o["polyunsaturated_fat_g"]?.asDouble()),
                cholesterol = InputSanitizer.micro(o["cholesterol_mg"]?.asDouble()), sodium = InputSanitizer.micro(o["sodium_mg"]?.asDouble()),
                potassium = InputSanitizer.micro(o["potassium_mg"]?.asDouble()), transFat = InputSanitizer.micro(o["trans_fat_g"]?.asDouble()),
                calcium = InputSanitizer.micro(o["calcium_mg"]?.asDouble()), iron = InputSanitizer.micro(o["iron_mg"]?.asDouble()),
                magnesium = InputSanitizer.micro(o["magnesium_mg"]?.asDouble()), zinc = InputSanitizer.micro(o["zinc_mg"]?.asDouble()),
                vitaminA = InputSanitizer.micro(o["vitamin_a_mcg"]?.asDouble()), vitaminC = InputSanitizer.micro(o["vitamin_c_mg"]?.asDouble()),
                vitaminD = InputSanitizer.micro(o["vitamin_d_mcg"]?.asDouble()), vitaminB12 = InputSanitizer.micro(o["vitamin_b12_mcg"]?.asDouble()),
                vitaminE = InputSanitizer.micro(o["vitamin_e_mg"]?.asDouble()), vitaminK = InputSanitizer.micro(o["vitamin_k_mcg"]?.asDouble()),
                folate = InputSanitizer.micro(o["folate_mcg"]?.asDouble()), omega3 = InputSanitizer.micro(o["omega3_g"]?.asDouble()),
                caffeine = InputSanitizer.micro(o["caffeine_mg"]?.asDouble()),
            )
        }
    }

    private fun parseGrounding(obj: JsonObject?): FoodGroundingProvenance? {
        if (obj == null) return null
        val components = obj["components"]?.asArrayOrNull()?.mapNotNull { el ->
            val c = el.asObjectOrNull() ?: return@mapNotNull null
            val name = c["name"]?.asString()?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            GroundedComponentProvenance(
                name = name,
                grams = c["grams"]?.asDouble() ?: 0.0,
                sourceKind = parseSourceKind(c["source_kind"]?.asString()),
                sourceId = c["source_id"]?.asString(),
                sourceName = c["source_name"]?.asString(),
                matchedBy = c["matched_by"]?.asString(),
            )
        }.orEmpty()
        return FoodGroundingProvenance(
            sourceKind = parseSourceKind(obj["source_kind"]?.asString()),
            sourceId = obj["source_id"]?.asString(),
            sourceName = obj["source_name"]?.asString(),
            datasetVersion = obj["dataset_version"]?.asString(),
            identityEvidence = obj["identity_evidence"]?.asString(),
            portionEvidence = obj["portion_evidence"]?.asString(),
            identityConfirmed = obj["identity_confirmed"]?.let { (it as? JsonPrimitive)?.booleanOrNull } ?: false,
            portionConfirmed = obj["portion_confirmed"]?.let { (it as? JsonPrimitive)?.booleanOrNull } ?: false,
            userCorrected = obj["user_corrected"]?.let { (it as? JsonPrimitive)?.booleanOrNull } ?: false,
            components = components,
            validationNotes = obj["validation_notes"]?.asArrayOrNull()
                ?.mapNotNull { it.asString() }
                .orEmpty(),
        )
    }

    private fun JsonElement.asObjectOrNull(): JsonObject? = this as? JsonObject
    private fun JsonElement.asArrayOrNull(): JsonArray? = this as? JsonArray
    private fun JsonElement.asString(): String? = (this as? JsonPrimitive)?.contentOrNull
    /** Whole numbers only: a hand-edited `500.0` reads as 500, a fraction stays null. */
    private fun JsonElement.asInt(): Int? {
        val primitive = this as? JsonPrimitive ?: return null
        primitive.intOrNull?.let { return it }
        val whole = primitive.doubleOrNull ?: return null
        return whole.takeIf { it.isFinite() && it == floor(it) && it >= Int.MIN_VALUE && it <= Int.MAX_VALUE }?.toInt()
    }
    private fun JsonElement.asBoolean(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
    private fun JsonElement.asDouble(): Double? = (this as? JsonPrimitive)?.doubleOrNull
}
