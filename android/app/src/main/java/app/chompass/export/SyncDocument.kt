package app.chompass.export

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import app.chompass.services.InputSanitizer
import app.chompass.models.BodyFatEntry
import app.chompass.models.BodyCompositionEntry
import app.chompass.models.BodyMeasurement
import app.chompass.models.DailyNote
import app.chompass.models.FoodConstituent
import app.chompass.models.FoodEntry
import app.chompass.models.FoodGroundingProvenance
import app.chompass.models.FoodSource
import app.chompass.models.GoalJournal
import app.chompass.models.GoalJournalEntry
import app.chompass.models.GoalJournalSource
import app.chompass.models.MealType
import app.chompass.models.CaffeineEntry
import app.chompass.models.NicotineEntry
import app.chompass.models.normalizeKindId
import app.chompass.models.NutrientSourceKind
import app.chompass.models.Recipe
import app.chompass.models.RecipeIngredient
import app.chompass.models.ServingUnitOption
import app.chompass.models.WaterEntry
import app.chompass.models.WeightEntry
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

/**
 * Sync-1.3 document parse/build. Mirrors web/.../sync-format.js.
 * 1.2 added the day-granular `daily_notes` array (Codeberg #58a) and, since the
 * #60 goal-journal phase, the optional `goal_journal` array (per-day frozen
 * targets; old docs parse with an empty array — daily_notes precedent).
 * 1.3 adds per-constituent micronutrients (#86).
 * 1.4 adds optional content-addressed food photo refs (`photos`, #122); the
 * 1.4 stamp is emitted iff any emitted food/favorite row carries refs, because
 * clients that only accept ≤1.3 would otherwise be locked out. The bytes live
 * as sibling `photos/` files on the WebDAV server (opt-in); API keys stay
 * excluded. Imports also accept 1.0-1.3.
 */
object SyncDocument {
    const val APP_NAME = "Chompass"
    const val KIND = "sync"
    const val FORMAT_VERSION = "1.3"

    /** Stamped instead of [FORMAT_VERSION] iff the doc carries photo refs (#122). */
    const val FORMAT_VERSION_PHOTOS = "1.4"

    /** Stamped iff the doc carries scale-composition rows. Supersedes 1.4: a doc with
     *  both photos and composition rows is a 1.5. */
    const val FORMAT_VERSION_COMPOSITION = "1.5"
    private val SUPPORTED_IMPORT_VERSIONS = setOf("1.0", "1.1", "1.2", "1.3", "1.4", "1.5")

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = true
    }

    data class Revision(val updatedAt: String, val deletedAt: String? = null, val kind: String = "food")

    data class SingletonEnvelope(val updatedAt: String, val deletedAt: String? = null, val payload: JsonObject)

    data class Parsed(
        val foodEntries: List<FoodWire>,
        val favorites: List<FoodWire>,
        val weights: List<WeightWire>,
        val bodyFats: List<BodyFatWire>,
        val measurements: List<MeasurementWire>,
        val compositions: List<CompositionWire>,
        val water: List<WaterWire>,
        val dailyNotes: List<DailyNoteWire>,
        val nicotine: List<NicotineWire>,
        val caffeine: List<CaffeineWire>,
        val recipes: List<RecipeWire>,
        val goalJournal: List<GoalJournalWire>,
        val profile: SingletonEnvelope?,
        val prefs: SingletonEnvelope?,
        val raw: JsonObject,
    )

    data class FoodWire(
        val id: String,
        val updatedAt: String,
        val deletedAt: String?,
        val entry: FoodEntry?,
        /** Null when the writer predates the field and so says nothing about it. */
        val planned: Boolean? = null,
        /** False when the writer predates `barcode` and so says nothing about it. */
        val hasBarcode: Boolean = false,
    )

    data class WeightWire(
        val id: String,
        val updatedAt: String,
        val deletedAt: String?,
        val entry: WeightEntry?,
    )

    data class BodyFatWire(
        val id: String,
        val updatedAt: String,
        val deletedAt: String?,
        val entry: BodyFatEntry?,
    )

    data class MeasurementWire(
        val id: String,
        val updatedAt: String,
        val deletedAt: String?,
        val entry: BodyMeasurement?,
    )

    data class CompositionWire(
        val id: String,
        val updatedAt: String,
        val deletedAt: String?,
        val entry: BodyCompositionEntry?,
    )

    data class WaterWire(
        val id: String,
        val updatedAt: String,
        val deletedAt: String?,
        val entry: WaterEntry?,
    )

    data class DailyNoteWire(
        val id: String,
        val updatedAt: String,
        val deletedAt: String?,
        val entry: DailyNote?,
    )

    data class NicotineWire(
        val id: String,
        val updatedAt: String,
        val deletedAt: String?,
        val entry: NicotineEntry?,
    )

    data class CaffeineWire(
        val id: String,
        val updatedAt: String,
        val deletedAt: String?,
        val entry: CaffeineEntry?,
    )

    data class RecipeWire(
        val id: String,
        val updatedAt: String,
        val deletedAt: String?,
        val entry: Recipe?,
    )

    data class GoalJournalWire(
        val id: String,
        val updatedAt: String,
        val deletedAt: String?,
        val entry: GoalJournalEntry?,
    )

    sealed class ParseResult {
        data class Success(val parsed: Parsed) : ParseResult()
        object UnsupportedFormat : ParseResult()
        data class Malformed(val reason: String) : ParseResult()
    }

    fun parse(jsonText: String, zone: ZoneId = ZoneId.systemDefault()): ParseResult {
        val root = try {
            json.parseToJsonElement(jsonText.withoutByteOrderMark()).jsonObject
        } catch (t: Throwable) {
            return ParseResult.Malformed(t.localizedMessage ?: "Invalid JSON")
        }
        val export = root["export"]?.asObjectOrNull() ?: return ParseResult.UnsupportedFormat
        val app = export["app"]?.asString().orEmpty().trim().lowercase()
        if (app != "chompass" && app != "nofud" && app != "fud ai") return ParseResult.UnsupportedFormat
        if (export["kind"]?.asString() != KIND) return ParseResult.UnsupportedFormat
        val version = export["format_version"]?.asString()
        if (version == null || version !in SUPPORTED_IMPORT_VERSIONS) return ParseResult.UnsupportedFormat

        fun arr(key: String): JsonArray =
            root[key]?.asArrayOrNull() ?: JsonArray(emptyList())

        return try {
            ParseResult.Success(
                Parsed(
                    foodEntries = arr("food_entries").mapNotNull { parseFoodWire(it, zone) },
                    favorites = arr("favorites").mapNotNull { parseFoodWire(it, zone) },
                    weights = arr("weights").mapNotNull { parseWeightWire(it) },
                    bodyFats = arr("body_fat").mapNotNull { parseBodyFatWire(it) },
                    measurements = arr("measurements").mapNotNull { parseMeasurementWire(it) },
                    compositions = arr("body_composition").mapNotNull { parseCompositionWire(it) },
                    water = arr("water").mapNotNull { parseWaterWire(it, zone) },
                    dailyNotes = arr("daily_notes").mapNotNull { parseDailyNoteWire(it) },
                    nicotine = arr("nicotine_entries").mapNotNull { parseNicotineWire(it, zone) },
                    caffeine = arr("caffeine_entries").mapNotNull { parseCaffeineWire(it, zone) },
                    recipes = arr("recipes").mapNotNull { parseRecipeWire(it) },
                    goalJournal = arr("goal_journal").mapNotNull { parseGoalJournalWire(it) },
                    profile = parseSingleton(root["profile"]),
                    prefs = parseSingleton(root["prefs"]),
                    raw = root,
                ),
            )
        } catch (t: Throwable) {
            ParseResult.Malformed(t.localizedMessage ?: "Malformed sync document")
        }
    }

    fun buildJson(
        foodEntries: List<FoodEntry>,
        favorites: List<FoodEntry>,
        weights: List<WeightEntry>,
        bodyFats: List<BodyFatEntry>,
        measurements: List<BodyMeasurement>,
        compositions: List<BodyCompositionEntry> = emptyList(),
        water: List<WaterEntry>,
        dailyNotes: List<DailyNote> = emptyList(),
        nicotine: List<NicotineEntry> = emptyList(),
        caffeine: List<CaffeineEntry> = emptyList(),
        recipes: List<Recipe>,
        goalJournal: List<GoalJournalEntry> = emptyList(),
        revisions: Map<String, Revision> = emptyMap(),
        profile: SingletonEnvelope? = null,
        prefs: SingletonEnvelope? = null,
        generatedAt: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        // 1.4 iff the doc actually carries photo refs; photo-less docs stay
        // 1.3 so clients that accept at most 1.3 keep working (#122). A doc with
        // scale-composition rows stamps 1.5, which supersedes 1.4.
        val anyPhotos = foodEntries.any { it.photoFilenames.isNotEmpty() } ||
            favorites.any { it.photoFilenames.isNotEmpty() }
        val version = when {
            compositions.isNotEmpty() -> FORMAT_VERSION_COMPOSITION
            anyPhotos -> FORMAT_VERSION_PHOTOS
            else -> FORMAT_VERSION
        }
        val root = buildJsonObject {
            put(
                "export",
                buildJsonObject {
                    put("app", APP_NAME)
                    put("kind", KIND)
                    put("format_version", version)
                    put("generated_at", generatedAt.toString())
                },
            )
            put("food_entries", foodArray(foodEntries, revisions, zone))
            put("favorites", foodArray(favorites, revisions, zone, kind = "favorite"))
            put(
                "weights",
                buildJsonArray {
                    for (w in weights) {
                        val meta = metaFor(w.id.toString(), revisions, w.date.toString())
                        add(
                            buildJsonObject {
                                put("id", w.id.toString())
                                put("updated_at", meta.updatedAt)
                                putNullable("deleted_at", meta.deletedAt)
                                put("date", w.date.toString())
                                put("weight_kg", w.weightKg)
                            },
                        )
                    }
                    appendTombstones(revisions, "weight", weights.map { it.id.toString() }.toSet())
                },
            )
            put(
                "body_fat",
                buildJsonArray {
                    for (b in bodyFats) {
                        val meta = metaFor(b.id.toString(), revisions, b.date.toString())
                        add(
                            buildJsonObject {
                                put("id", b.id.toString())
                                put("updated_at", meta.updatedAt)
                                putNullable("deleted_at", meta.deletedAt)
                                put("date", b.date.toString())
                                put("body_fat_percent", b.bodyFatPercent)
                            },
                        )
                    }
                    appendTombstones(revisions, "bodyfat", bodyFats.map { it.id.toString() }.toSet())
                },
            )
            put(
                "measurements",
                buildJsonArray {
                    for (m in measurements) {
                        val meta = metaFor(m.id.toString(), revisions, m.date.toString())
                        add(
                            buildJsonObject {
                                put("id", m.id.toString())
                                put("updated_at", meta.updatedAt)
                                putNullable("deleted_at", meta.deletedAt)
                                put("date", m.date.toString())
                                putNullableNumber("neck_cm", m.neckCm)
                                putNullableNumber("waist_cm", m.waistCm)
                                putNullableNumber("hips_cm", m.hipsCm)
                                putNullableNumber("chest_cm", m.chestCm)
                                putNullableNumber("upper_arm_cm", m.upperArmCm)
                                putNullableNumber("thigh_cm", m.thighCm)
                                putNullableNumber("calf_cm", m.calfCm)
                                putNullableNumber("wrist_cm", m.wristCm)
                            },
                        )
                    }
                    appendTombstones(revisions, "measure", measurements.map { it.id.toString() }.toSet())
                },
            )
            put(
                "body_composition",
                buildJsonArray {
                    for (c in compositions) {
                        val meta = metaFor(c.id.toString(), revisions, c.date.toString())
                        add(
                            buildJsonObject {
                                put("id", c.id.toString())
                                put("updated_at", meta.updatedAt)
                                putNullable("deleted_at", meta.deletedAt)
                                put("date", c.date.toString())
                                putNullableNumber("bone_mass_kg", c.boneMassKg)
                                putNullableNumber("total_body_water_kg", c.totalBodyWaterKg)
                                putNullableNumber("muscle_mass_kg", c.muscleMassKg)
                                putNullableNumber("lean_mass_kg", c.leanMassKg)
                                putNullableNumber("visceral_fat_rating", c.visceralFatRating)
                            },
                        )
                    }
                    appendTombstones(revisions, "composition", compositions.map { it.id.toString() }.toSet())
                },
            )
            put(
                "water",
                buildJsonArray {
                    for (w in water) {
                        val day = w.date.atZone(zone).toLocalDate().toString()
                        val meta = metaFor(w.id.toString(), revisions, "${day}T00:00:00Z")
                        add(
                            buildJsonObject {
                                put("id", w.id.toString())
                                put("updated_at", meta.updatedAt)
                                putNullable("deleted_at", meta.deletedAt)
                                put("date", day)
                                put("amount_ml", w.milliliters)
                            },
                        )
                    }
                    appendTombstones(revisions, "water", water.map { it.id.toString() }.toSet())
                },
            )
            put(
                "daily_notes",
                buildJsonArray {
                    for (n in dailyNotes) {
                        val meta = metaFor(n.id.toString(), revisions, "${n.date}T00:00:00Z")
                        add(
                            buildJsonObject {
                                put("id", n.id.toString())
                                put("updated_at", meta.updatedAt)
                                putNullable("deleted_at", meta.deletedAt)
                                put("date", n.date.toString())
                                put("text", n.text)
                            },
                        )
                    }
                    appendTombstones(revisions, "daily_note", dailyNotes.map { it.id.toString() }.toSet())
                },
            )
            put(
                "nicotine_entries",
                buildJsonArray {
                    for (n in nicotine) {
                        val day = n.date.atZone(zone).toLocalDate().toString()
                        val meta = metaFor(n.id.toString(), revisions, "${day}T00:00:00Z")
                        add(
                            buildJsonObject {
                                put("id", n.id.toString())
                                put("updated_at", meta.updatedAt)
                                putNullable("deleted_at", meta.deletedAt)
                                put("date", day)
                                put("kind", n.kind)
                                put("count", n.count)
                                putNullableNumber("mg", n.mg)
                            },
                        )
                    }
                    appendTombstones(revisions, "nicotine", nicotine.map { it.id.toString() }.toSet())
                },
            )
            put(
                "caffeine_entries",
                buildJsonArray {
                    for (c in caffeine) {
                        val day = c.date.atZone(zone).toLocalDate().toString()
                        val meta = metaFor(c.id.toString(), revisions, "${day}T00:00:00Z")
                        add(
                            buildJsonObject {
                                put("id", c.id.toString())
                                put("updated_at", meta.updatedAt)
                                putNullable("deleted_at", meta.deletedAt)
                                put("date", day)
                                put("kind", c.kind)
                                put("mg", c.mg)
                                c.linkedFoodEntryId?.let { put("food_entry_id", it.toString()) }
                            },
                        )
                    }
                    appendTombstones(revisions, "caffeine", caffeine.map { it.id.toString() }.toSet())
                },
            )
            put(
                "recipes",
                buildJsonArray {
                    for (r in recipes) {
                        val meta = metaFor(r.id.toString(), revisions, r.createdAt.toString())
                        add(
                            buildJsonObject {
                                put("id", r.id.toString())
                                put("updated_at", meta.updatedAt)
                                putNullable("deleted_at", meta.deletedAt)
                                put("name", r.name)
                                put("meal_type", r.mealType)
                                put("created_at", r.createdAt.toString())
                                putNullable("source", r.source)
                                putNullableNumber("nutrition_calories", r.nutritionCalories?.toDouble())
                                putNullableNumber("nutrition_protein_g", r.nutritionProtein)
                                putNullableNumber("nutrition_carbs_g", r.nutritionCarbs)
                                putNullableNumber("nutrition_fat_g", r.nutritionFat)
                                putNullableNumber("nutrition_fiber_g", r.nutritionFiber)
                                putNullableNumber("nutrition_sugar_g", r.nutritionSugar)
                                putNullableNumber("nutrition_sodium_mg", r.nutritionSodium)
                                putNullable("notes", r.notes)
                                put(
                                    "ingredients",
                                    buildJsonArray {
                                        for (ing in r.ingredients) {
                                            add(
                                                buildJsonObject {
                                                    put("id", ing.id.toString())
                                                    put("name", ing.name)
                                                    put("base_calories", ing.baseCalories)
                                                    put("base_protein_g", ing.baseProtein)
                                                    put("base_carbs_g", ing.baseCarbs)
                                                    put("base_fat_g", ing.baseFat)
                                                    put("quantity_scale", ing.quantityScale)
                                                    putNullableNumber("base_fiber_g", ing.baseFiber)
                                                    putNullableNumber("base_sugar_g", ing.baseSugar)
                                                    putNullableNumber("base_sodium_mg", ing.baseSodium)
                                                },
                                            )
                                        }
                                    },
                                )
                            },
                        )
                    }
                    appendTombstones(revisions, "recipe", recipes.map { it.id.toString() }.toSet())
                },
            )
            put(
                "goal_journal",
                buildJsonArray {
                    for (e in goalJournal) {
                        val date = runCatching { LocalDate.parse(e.date) }.getOrNull()
                        val id = date?.let { GoalJournal.idFor(it).toString() } ?: e.date
                        val fallback = Instant.ofEpochMilli(e.updatedAtMillis).toString()
                        // Journal writers never touch the revision map, so an entry
                        // changed after the last sync carries the newer stamp itself.
                        val meta = metaFor(id, revisions, fallback).let { rev ->
                            val revMillis = parseInstant(rev.updatedAt)?.toEpochMilli() ?: 0L
                            if (e.updatedAtMillis > revMillis) Revision(updatedAt = fallback) else rev
                        }
                        add(
                            buildJsonObject {
                                put("id", id)
                                put("updated_at", meta.updatedAt)
                                putNullable("deleted_at", meta.deletedAt)
                                put("date", e.date)
                                put("calories", e.calories)
                                put("protein_g", e.proteinG)
                                put("carbs_g", e.carbsG)
                                put("fat_g", e.fatG)
                                putNullable("profile_id", e.profileId)
                                putNullable("profile_name", e.profileName)
                                put("source", e.source.name.lowercase())
                            },
                        )
                    }
                    appendTombstones(revisions, "goal_journal", goalJournal.mapNotNull { g ->
                        runCatching { GoalJournal.idFor(LocalDate.parse(g.date)).toString() }.getOrNull()
                    }.toSet())
                },
            )
            if (profile != null) {
                put(
                    "profile",
                    buildJsonObject {
                        put("updated_at", profile.updatedAt)
                        putNullable("deleted_at", profile.deletedAt)
                        put("payload", profile.payload)
                    },
                )
            } else {
                put("profile", JsonNull)
            }
            if (prefs != null) {
                put(
                    "prefs",
                    buildJsonObject {
                        put("updated_at", prefs.updatedAt)
                        putNullable("deleted_at", prefs.deletedAt)
                        put("payload", prefs.payload)
                    },
                )
            } else {
                put("prefs", JsonNull)
            }
        }
        // Also emit food/favorite tombstones not already present
        val withFoodTombs = injectListTombstones(root, revisions, "food", "food_entries")
        val withFavTombs = injectListTombstones(withFoodTombs, revisions, "favorite", "favorites")
        return json.encodeToString(JsonObject.serializer(), withFavTombs)
    }

    /**
     * Live rows of [file] that a merge would drop, because [deletedAt] (deletion
     * times by [revisionKey]) holds the same or a newer time for them.
     */
    fun countRowsDeletedSince(file: JsonObject, deletedAt: Map<String, String>): Int =
        file.keys.sumOf { key ->
            file[key]?.asArrayOrNull().orEmpty().count { isDeletedSince(key, it, deletedAt) }
        }

    /** [file] with those rows stamped [now], so that they win the merge. */
    fun reviveDeletedRows(file: JsonObject, deletedAt: Map<String, String>, now: String): JsonObject =
        JsonObject(
            file.mapValues { (key, value) ->
                val rows = value.asArrayOrNull() ?: return@mapValues value
                JsonArray(
                    rows.map { row ->
                        if (row is JsonObject && isDeletedSince(key, row, deletedAt)) {
                            JsonObject(row + ("updated_at" to JsonPrimitive(now)))
                        } else {
                            row
                        }
                    },
                )
            },
        )

    private fun isDeletedSince(listKey: String, element: JsonElement, deletedAt: Map<String, String>): Boolean {
        val row = element.asObjectOrNull() ?: return false
        if (!row["deleted_at"]?.asString().isNullOrBlank()) return false
        val id = row["id"]?.asString()?.takeIf { it.isNotBlank() } ?: return false
        // Only favorites have a key of their own; other ids are unique across lists.
        val deleted = deletedAt[if (listKey == "favorites") revisionKey(id, "favorite") else id] ?: return false
        return SyncMerge.compareUpdatedAt(row["updated_at"]?.asString().orEmpty(), deleted) <= 0
    }

    fun mergeRawDocuments(local: JsonObject, remote: JsonObject): JsonObject {
        fun mergeList(key: String): JsonArray {
            val localRows = local[key]?.asArrayOrNull()?.mapNotNull { it.asObjectOrNull() }.orEmpty()
            val remoteRows = remote[key]?.asArrayOrNull()?.mapNotNull { it.asObjectOrNull() }.orEmpty()
            val merged = SyncMerge.mergeRecordLists(
                local = localRows,
                remote = remoteRows,
                idOf = { it["id"]?.asString().orEmpty() },
                updatedAt = { it["updated_at"]?.asString().orEmpty() },
                deletedAt = { it["deleted_at"]?.asString() },
            )
            return JsonArray(merged)
        }

        // Weights merge by id AND collapse identical (date, weight_kg) rows that
        // were written under different ids (#39): id-divergent duplicates would
        // otherwise survive the merge and ride into the local store and back up
        // to WebDAV on every sync.
        fun mergeWeights(): JsonArray {
            val localRows = local["weights"]?.asArrayOrNull()?.mapNotNull { it.asObjectOrNull() }.orEmpty()
            val remoteRows = remote["weights"]?.asArrayOrNull()?.mapNotNull { it.asObjectOrNull() }.orEmpty()
            val merged = SyncMerge.dedupeRecordLists(
                local = localRows,
                remote = remoteRows,
                idOf = { it["id"]?.asString().orEmpty() },
                keyOf = { weightDedupeKey(it) },
                updatedAt = { it["updated_at"]?.asString().orEmpty() },
                deletedAt = { it["deleted_at"]?.asString() },
            )
            return JsonArray(merged)
        }

        fun mergeSingle(key: String): JsonElement {
            val l = local[key]?.asObjectOrNull()
            val r = remote[key]?.asObjectOrNull()
            if (l == null) return r ?: JsonNull
            if (r == null) return l
            val winner = SyncMerge.pickNewer(
                local = l,
                remote = r,
                updatedAt = { it["updated_at"]?.asString().orEmpty() },
                deletedAt = { it["deleted_at"]?.asString() },
            )
            return winner ?: JsonNull
        }

        val mergedFood = keepPlans(
            mergeList("food_entries"),
            listOf(local, remote).flatMap { it["food_entries"]?.asArrayOrNull().orEmpty() },
        )
        val mergedFavorites = mergeList("favorites")
        val mergedCompositions = mergeList("body_composition")
        // Same rule as buildJson (#122): 1.4 iff the merged doc carries refs; 1.5
        // iff it carries scale-composition rows (which supersedes 1.4).
        val anyPhotos = (mergedFood + mergedFavorites).any { row ->
            (row as? JsonObject)?.get("photos")?.let { it is JsonArray && it.isNotEmpty() } == true
        }
        val mergedVersion = when {
            mergedCompositions.isNotEmpty() -> FORMAT_VERSION_COMPOSITION
            anyPhotos -> FORMAT_VERSION_PHOTOS
            else -> FORMAT_VERSION
        }
        return buildJsonObject {
            put(
                "export",
                buildJsonObject {
                    put("app", APP_NAME)
                    put("kind", KIND)
                    put("format_version", mergedVersion)
                    val generated = remote["export"]?.asObjectOrNull()?.get("generated_at")?.asString()
                        ?: local["export"]?.asObjectOrNull()?.get("generated_at")?.asString()
                        ?: Instant.now().toString()
                    put("generated_at", generated)
                },
            )
            put("food_entries", mergedFood)
            put("favorites", mergedFavorites)
            for (key in listOf(
                "body_fat", "measurements", "water", "daily_notes",
                "nicotine_entries", "caffeine_entries", "recipes", "goal_journal",
            )) {
                put(key, mergeList(key))
            }
            put("body_composition", mergedCompositions)
            put("weights", mergeWeights())
            put("profile", mergeSingle("profile"))
            put("prefs", mergeSingle("prefs"))
        }
    }

    /**
     * Versions up to 6.6.4 left `planned` out, so other devices hold the same
     * revision of a plan as eaten food. When two copies of one revision disagree,
     * the plan is right: logging it makes a newer revision.
     */
    private fun keepPlans(merged: JsonArray, sources: List<JsonElement>): JsonArray {
        val plans = sources.mapNotNull { it.asObjectOrNull() }
            .filter { it["planned"]?.asBoolean() == true && it["deleted_at"]?.asString().isNullOrBlank() }
            .mapTo(HashSet()) { it["id"]?.asString() to it["updated_at"]?.asString() }
        if (plans.isEmpty()) return merged
        return JsonArray(
            merged.map { el ->
                val row = el.asObjectOrNull() ?: return@map el
                val isPlan = (row["id"]?.asString() to row["updated_at"]?.asString()) in plans &&
                    row["deleted_at"]?.asString().isNullOrBlank()
                if (isPlan) JsonObject(row + ("planned" to JsonPrimitive(true))) else el
            },
        )
    }

    // --- helpers ---

    private fun foodArray(
        entries: List<FoodEntry>,
        revisions: Map<String, Revision>,
        zone: ZoneId,
        kind: String = "food",
    ): JsonArray = buildJsonArray {
        for (e in entries) {
            val localDate = e.timestamp.atZone(zone).toLocalDate()
            val localTime = e.timestamp.atZone(zone).toLocalTime()
            val fallback = "${localDate}T${localTime.withSecond(0).withNano(0)}Z"
            val meta = metaFor(revisionKey(e.id.toString(), kind), revisions, fallback)
            add(foodToWire(e, meta.updatedAt, meta.deletedAt, zone))
        }
    }

    private fun foodToWire(
        e: FoodEntry,
        updatedAt: String,
        deletedAt: String?,
        zone: ZoneId,
    ): JsonObject {
        val localDate = e.timestamp.atZone(zone).toLocalDate()
        val localTime = e.timestamp.atZone(zone).toLocalTime()
        return buildJsonObject {
            put("id", e.id.toString())
            put("updated_at", updatedAt)
            putNullable("deleted_at", deletedAt)
            put("name", e.name)
            putNullable("emoji", e.emoji)
            put("date", localDate.toString())
            put("time", String.format("%02d:%02d", localTime.hour, localTime.minute))
            // #122: additive UTC instant, authoritative for entry time; date/time
            // are its rendering in the writing device's zone. Older readers that
            // only know date/time keep working unchanged.
            put("timestamp", e.timestamp.toString())
            put("meal_type", e.mealType)
            putNullableNumber("quantity_g", e.servingSizeGrams)
            put("calories", e.calories)
            put("protein_g", e.protein)
            put("carbs_g", e.carbs)
            put("fat_g", e.fat)
            put("source", sourceToWire(e.source))
            putNullable("note", e.customNote)
            putNullable("recipe_log_id", e.recipeLogId?.toString())
            // Additive like `timestamp`, no version bump. Always written: only an
            // explicit false tells other devices that a plan was logged.
            put("planned", e.planned)
            // Additive and always written too: an explicit null clears the code.
            putNullable("barcode", e.barcode)
            putNullableNumber("sugar_g", e.sugar)
            putNullableNumber("added_sugar_g", e.addedSugar)
            putNullableNumber("fiber_g", e.fiber)
            putNullableNumber("saturated_fat_g", e.saturatedFat)
            putNullableNumber("monounsaturated_fat_g", e.monounsaturatedFat)
            putNullableNumber("polyunsaturated_fat_g", e.polyunsaturatedFat)
            putNullableNumber("cholesterol_mg", e.cholesterol)
            putNullableNumber("sodium_mg", e.sodium)
            putNullableNumber("potassium_mg", e.potassium)
            putNullableNumber("trans_fat_g", e.transFat)
            putNullableNumber("calcium_mg", e.calcium)
            putNullableNumber("iron_mg", e.iron)
            putNullableNumber("magnesium_mg", e.magnesium)
            putNullableNumber("zinc_mg", e.zinc)
            putNullableNumber("vitamin_a_mcg", e.vitaminA)
            putNullableNumber("vitamin_c_mg", e.vitaminC)
            putNullableNumber("vitamin_d_mcg", e.vitaminD)
            putNullableNumber("vitamin_b12_mcg", e.vitaminB12)
            putNullableNumber("vitamin_e_mg", e.vitaminE)
            putNullableNumber("vitamin_k_mcg", e.vitaminK)
            putNullableNumber("folate_mcg", e.folate)
            putNullableNumber("omega3_g", e.omega3)
            putNullableNumber("caffeine_mg", e.caffeine)
            put(
                "serving_unit_options",
                buildJsonArray {
                    for (o in e.servingUnitOptions) {
                        add(
                            buildJsonObject {
                                put("unit", o.unit)
                                put("grams_per_unit", o.gramsPerUnit)
                                putNullableNumber("quantity", o.quantity)
                            },
                        )
                    }
                },
            )
            putNullable("selected_serving_unit", e.selectedServingUnit)
            putNullableNumber("selected_serving_quantity", e.selectedServingQuantity)
            put(
                "constituents",
                buildJsonArray {
                    for (c in e.constituents) {
                        add(constituentToWire(c))
                    }
                },
            )
            val g = e.grounding
            if (g == null) put("grounding", JsonNull)
            else put("grounding", groundingToWire(g))
            // Sync 1.4 (#122): omitted when empty — photo-less rows stay
            // byte-compatible with 1.3 emission.
            if (e.photoFilenames.isNotEmpty()) {
                put("photos", buildJsonArray { for (ref in e.photoFilenames) add(JsonPrimitive(ref)) })
            }
        }
    }

    private fun constituentToWire(c: FoodConstituent): JsonObject = buildJsonObject {
        put("name", c.name)
        put("calories", c.calories)
        put("protein_g", c.protein)
        put("carbs_g", c.carbs)
        put("fat_g", c.fat)
        put("quantity_g", c.servingSizeGrams)
        putNullable("emoji", c.emoji)
        put(
            "serving_unit_options",
            buildJsonArray {
                for (o in c.servingUnitOptions) {
                    add(
                        buildJsonObject {
                            put("unit", o.unit)
                            put("grams_per_unit", o.gramsPerUnit)
                            putNullableNumber("quantity", o.quantity)
                        },
                    )
                }
            },
        )
        putNullable("selected_serving_unit", c.selectedServingUnit)
        putNullableNumber("selected_serving_quantity", c.selectedServingQuantity)
        putNullableNumber("sugar_g", c.sugar)
        putNullableNumber("added_sugar_g", c.addedSugar)
        putNullableNumber("fiber_g", c.fiber)
        putNullableNumber("saturated_fat_g", c.saturatedFat)
        putNullableNumber("monounsaturated_fat_g", c.monounsaturatedFat)
        putNullableNumber("polyunsaturated_fat_g", c.polyunsaturatedFat)
        putNullableNumber("cholesterol_mg", c.cholesterol)
        putNullableNumber("sodium_mg", c.sodium)
        putNullableNumber("potassium_mg", c.potassium)
        putNullableNumber("trans_fat_g", c.transFat)
        putNullableNumber("calcium_mg", c.calcium)
        putNullableNumber("iron_mg", c.iron)
        putNullableNumber("magnesium_mg", c.magnesium)
        putNullableNumber("zinc_mg", c.zinc)
        putNullableNumber("vitamin_a_mcg", c.vitaminA)
        putNullableNumber("vitamin_c_mg", c.vitaminC)
        putNullableNumber("vitamin_d_mcg", c.vitaminD)
        putNullableNumber("vitamin_b12_mcg", c.vitaminB12)
        putNullableNumber("vitamin_e_mg", c.vitaminE)
        putNullableNumber("vitamin_k_mcg", c.vitaminK)
        putNullableNumber("folate_mcg", c.folate)
        putNullableNumber("omega3_g", c.omega3)
        putNullableNumber("caffeine_mg", c.caffeine)
    }

    private fun parseFoodWire(el: JsonElement, zone: ZoneId): FoodWire? {
        val o = el.asObjectOrNull() ?: return null
        val id = o["id"]?.asString()?.takeIf { it.isNotBlank() } ?: return null
        val updatedAt = o["updated_at"]?.asString()?.takeIf { it.isNotBlank() } ?: return null
        val deletedAt = o["deleted_at"]?.asString()
        if (!deletedAt.isNullOrBlank()) {
            return FoodWire(id, updatedAt, deletedAt, entry = null)
        }
        val name = o["name"]?.asString()?.trim().orEmpty()
        if (name.isEmpty()) return FoodWire(id, updatedAt, null, null)
        // #122: the additive timestamp instant wins; date/time are a legacy
        // fallback interpreted in the reading device's zone, so rows written
        // by 1.4-and-older writers keep their wall-clock placement.
        val wireTimestamp = parseInstant(o["timestamp"]?.asString())
        val date = o["date"]?.asString()?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (wireTimestamp == null && date == null) return FoodWire(id, updatedAt, null, null)
        val time = o["time"]?.asString()?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            ?: LocalTime.NOON
        val planned = o["planned"]?.asString()?.toBooleanStrictOrNull()
        val entry = FoodEntry(
            id = runCatching { UUID.fromString(id) }.getOrElse { UUID.nameUUIDFromBytes(id.toByteArray()) },
            name = name,
            emoji = o["emoji"]?.asString()?.takeIf { it.isNotBlank() },
            planned = planned ?: false,
            barcode = o["barcode"]?.asString()?.trim()?.takeIf { it.isNotEmpty() },
            calories = o["calories"]?.asInt() ?: 0,
            protein = o["protein_g"]?.asDouble() ?: 0.0,
            carbs = o["carbs_g"]?.asDouble() ?: 0.0,
            fat = o["fat_g"]?.asDouble() ?: 0.0,
            timestamp = wireTimestamp ?: date!!.atTime(time).atZone(zone).toInstant(),
            source = parseSource(o["source"]?.asString()),
            mealType = parseMealType(o["meal_type"]?.asString()),
            sugar = o["sugar_g"]?.asDouble(),
            addedSugar = o["added_sugar_g"]?.asDouble(),
            fiber = o["fiber_g"]?.asDouble(),
            saturatedFat = o["saturated_fat_g"]?.asDouble(),
            monounsaturatedFat = o["monounsaturated_fat_g"]?.asDouble(),
            polyunsaturatedFat = o["polyunsaturated_fat_g"]?.asDouble(),
            cholesterol = o["cholesterol_mg"]?.asDouble(),
            sodium = o["sodium_mg"]?.asDouble(),
            potassium = o["potassium_mg"]?.asDouble(),
            transFat = o["trans_fat_g"]?.asDouble(),
            calcium = o["calcium_mg"]?.asDouble(),
            iron = o["iron_mg"]?.asDouble(),
            magnesium = o["magnesium_mg"]?.asDouble(),
            zinc = o["zinc_mg"]?.asDouble(),
            vitaminA = o["vitamin_a_mcg"]?.asDouble(),
            vitaminC = o["vitamin_c_mg"]?.asDouble(),
            vitaminD = o["vitamin_d_mcg"]?.asDouble(),
            vitaminB12 = o["vitamin_b12_mcg"]?.asDouble(),
            vitaminE = o["vitamin_e_mg"]?.asDouble(),
            vitaminK = o["vitamin_k_mcg"]?.asDouble(),
            folate = o["folate_mcg"]?.asDouble(),
            omega3 = o["omega3_g"]?.asDouble(),
            caffeine = o["caffeine_mg"]?.asDouble(),
            servingSizeGrams = o["quantity_g"]?.asDouble(),
            servingUnitOptions = parseServingUnitOptions(o["serving_unit_options"]?.asArrayOrNull()),
            selectedServingUnit = o["selected_serving_unit"]?.asString()?.takeIf { it.isNotBlank() },
            selectedServingQuantity = o["selected_serving_quantity"]?.asDouble(),
            customNote = o["note"]?.asString()?.takeIf { it.isNotBlank() },
            recipeLogId = o["recipe_log_id"]?.asString()?.let {
                runCatching { UUID.fromString(it) }.getOrNull()
            },
            grounding = parseGrounding(o["grounding"]?.asObjectOrNull()),
            constituents = parseConstituents(o["constituents"]?.asArrayOrNull()),
            photoFilenames = o["photos"]?.asArrayOrNull()?.mapNotNull { el ->
                el.asString()?.trim()?.takeIf { it.startsWith("photos/") && it.length > "photos/".length }
            }.orEmpty(),
        )
        return FoodWire(id, updatedAt, null, entry, planned, hasBarcode = "barcode" in o)
    }

    private fun parseServingUnitOptions(arr: JsonArray?): List<ServingUnitOption> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { el ->
            val row = el.asObjectOrNull() ?: return@mapNotNull null
            val unit = row["unit"]?.asString()?.trim().orEmpty()
            val grams = row["grams_per_unit"]?.asDouble()
            if (unit.isEmpty() || grams == null || grams <= 0) return@mapNotNull null
            ServingUnitOption(
                unit = unit,
                gramsPerUnit = grams,
                quantity = row["quantity"]?.asDouble(),
            )
        }
    }

    private fun parseConstituents(arr: JsonArray?): List<FoodConstituent> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { el ->
            val row = el.asObjectOrNull() ?: return@mapNotNull null
            val name = row["name"]?.asString()?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            FoodConstituent(
                name = name,
                calories = row["calories"]?.asInt() ?: 0,
                protein = row["protein_g"]?.asDouble() ?: 0.0,
                carbs = row["carbs_g"]?.asDouble() ?: 0.0,
                fat = row["fat_g"]?.asDouble() ?: 0.0,
                servingSizeGrams = row["quantity_g"]?.asDouble() ?: 0.0,
                emoji = row["emoji"]?.asString()?.takeIf { it.isNotBlank() },
                servingUnitOptions = parseServingUnitOptions(row["serving_unit_options"]?.asArrayOrNull()),
                selectedServingUnit = row["selected_serving_unit"]?.asString()?.takeIf { it.isNotBlank() },
                selectedServingQuantity = row["selected_serving_quantity"]?.asDouble(),
                // Constituent micros sanitize like the AI parse and meal-share
                // decode (InputSanitizer.micro); entry-level fields keep the
                // pre-existing raw policy.
                sugar = InputSanitizer.micro(row["sugar_g"]?.asDouble()), addedSugar = InputSanitizer.micro(row["added_sugar_g"]?.asDouble()),
                fiber = InputSanitizer.micro(row["fiber_g"]?.asDouble()), saturatedFat = InputSanitizer.micro(row["saturated_fat_g"]?.asDouble()),
                monounsaturatedFat = InputSanitizer.micro(row["monounsaturated_fat_g"]?.asDouble()),
                polyunsaturatedFat = InputSanitizer.micro(row["polyunsaturated_fat_g"]?.asDouble()),
                cholesterol = InputSanitizer.micro(row["cholesterol_mg"]?.asDouble()), sodium = InputSanitizer.micro(row["sodium_mg"]?.asDouble()),
                potassium = InputSanitizer.micro(row["potassium_mg"]?.asDouble()), transFat = InputSanitizer.micro(row["trans_fat_g"]?.asDouble()),
                calcium = InputSanitizer.micro(row["calcium_mg"]?.asDouble()), iron = InputSanitizer.micro(row["iron_mg"]?.asDouble()),
                magnesium = InputSanitizer.micro(row["magnesium_mg"]?.asDouble()), zinc = InputSanitizer.micro(row["zinc_mg"]?.asDouble()),
                vitaminA = InputSanitizer.micro(row["vitamin_a_mcg"]?.asDouble()), vitaminC = InputSanitizer.micro(row["vitamin_c_mg"]?.asDouble()),
                vitaminD = InputSanitizer.micro(row["vitamin_d_mcg"]?.asDouble()), vitaminB12 = InputSanitizer.micro(row["vitamin_b12_mcg"]?.asDouble()),
                vitaminE = InputSanitizer.micro(row["vitamin_e_mg"]?.asDouble()), vitaminK = InputSanitizer.micro(row["vitamin_k_mcg"]?.asDouble()),
                folate = InputSanitizer.micro(row["folate_mcg"]?.asDouble()), omega3 = InputSanitizer.micro(row["omega3_g"]?.asDouble()),
                caffeine = InputSanitizer.micro(row["caffeine_mg"]?.asDouble()),
            )
        }
    }

    /**
     * Dedupe key for weight rows: date + canonical weight value. The value is
     * parsed to a double and re-stringified without trailing zeros so the
     * Android wire form ("80.0") and the PWA form ("80") collapse to the same
     * key. Blank when the row has no usable date/value (tombstones are skipped
     * by the caller anyway).
     */
    private fun weightDedupeKey(row: JsonObject): String {
        val date = row["date"]?.asString() ?: return ""
        val weight = row["weight_kg"]?.asDouble() ?: return ""
        return "$date|${java.math.BigDecimal.valueOf(weight).stripTrailingZeros().toPlainString()}"
    }

    private fun parseWeightWire(el: JsonElement): WeightWire? {
        val o = el.asObjectOrNull() ?: return null
        val id = o["id"]?.asString()?.takeIf { it.isNotBlank() } ?: return null
        val updatedAt = o["updated_at"]?.asString() ?: return null
        val deletedAt = o["deleted_at"]?.asString()
        if (!deletedAt.isNullOrBlank()) return WeightWire(id, updatedAt, deletedAt, null)
        val date = parseInstant(o["date"]?.asString()) ?: return WeightWire(id, updatedAt, null, null)
        val entry = WeightEntry(
            id = runCatching { UUID.fromString(id) }.getOrElse { UUID.nameUUIDFromBytes(id.toByteArray()) },
            date = date,
            weightKg = o["weight_kg"]?.asDouble() ?: 0.0,
        )
        return WeightWire(id, updatedAt, null, entry)
    }

    private fun parseBodyFatWire(el: JsonElement): BodyFatWire? {
        val o = el.asObjectOrNull() ?: return null
        val id = o["id"]?.asString()?.takeIf { it.isNotBlank() } ?: return null
        val updatedAt = o["updated_at"]?.asString() ?: return null
        val deletedAt = o["deleted_at"]?.asString()
        if (!deletedAt.isNullOrBlank()) return BodyFatWire(id, updatedAt, deletedAt, null)
        val date = parseInstant(o["date"]?.asString()) ?: return BodyFatWire(id, updatedAt, null, null)
        val percent = o["body_fat_percent"]?.asDouble() ?: 0.0
        val entry = BodyFatEntry(
            id = runCatching { UUID.fromString(id) }.getOrElse { UUID.nameUUIDFromBytes(id.toByteArray()) },
            date = date,
            bodyFatFraction = percent / 100.0,
        )
        return BodyFatWire(id, updatedAt, null, entry)
    }

    private fun parseMeasurementWire(el: JsonElement): MeasurementWire? {
        val o = el.asObjectOrNull() ?: return null
        val id = o["id"]?.asString()?.takeIf { it.isNotBlank() } ?: return null
        val updatedAt = o["updated_at"]?.asString() ?: return null
        val deletedAt = o["deleted_at"]?.asString()
        if (!deletedAt.isNullOrBlank()) return MeasurementWire(id, updatedAt, deletedAt, null)
        val date = parseInstant(o["date"]?.asString()) ?: return MeasurementWire(id, updatedAt, null, null)
        val entry = BodyMeasurement(
            id = runCatching { UUID.fromString(id) }.getOrElse { UUID.nameUUIDFromBytes(id.toByteArray()) },
            date = date,
            neckCm = o["neck_cm"]?.asDouble(),
            waistCm = o["waist_cm"]?.asDouble(),
            hipsCm = o["hips_cm"]?.asDouble(),
            chestCm = o["chest_cm"]?.asDouble(),
            upperArmCm = o["upper_arm_cm"]?.asDouble(),
            thighCm = o["thigh_cm"]?.asDouble(),
            calfCm = o["calf_cm"]?.asDouble(),
            wristCm = o["wrist_cm"]?.asDouble(),
        )
        return MeasurementWire(id, updatedAt, null, entry)
    }

    private fun parseCompositionWire(el: JsonElement): CompositionWire? {
        val o = el.asObjectOrNull() ?: return null
        val id = o["id"]?.asString()?.takeIf { it.isNotBlank() } ?: return null
        val updatedAt = o["updated_at"]?.asString() ?: return null
        val deletedAt = o["deleted_at"]?.asString()
        if (!deletedAt.isNullOrBlank()) return CompositionWire(id, updatedAt, deletedAt, null)
        val date = parseInstant(o["date"]?.asString()) ?: return CompositionWire(id, updatedAt, null, null)
        val entry = BodyCompositionEntry(
            id = runCatching { UUID.fromString(id) }.getOrElse { UUID.nameUUIDFromBytes(id.toByteArray()) },
            date = date,
            boneMassKg = o["bone_mass_kg"]?.asDouble(),
            totalBodyWaterKg = o["total_body_water_kg"]?.asDouble(),
            muscleMassKg = o["muscle_mass_kg"]?.asDouble(),
            leanMassKg = o["lean_mass_kg"]?.asDouble(),
            visceralFatRating = o["visceral_fat_rating"]?.asDouble(),
        )
        return CompositionWire(id, updatedAt, null, entry)
    }

    private fun parseWaterWire(el: JsonElement, zone: ZoneId): WaterWire? {
        val o = el.asObjectOrNull() ?: return null
        val id = o["id"]?.asString()?.takeIf { it.isNotBlank() } ?: return null
        val updatedAt = o["updated_at"]?.asString() ?: return null
        val deletedAt = o["deleted_at"]?.asString()
        if (!deletedAt.isNullOrBlank()) return WaterWire(id, updatedAt, deletedAt, null)
        val dateRaw = o["date"]?.asString() ?: return WaterWire(id, updatedAt, null, null)
        val instant = parseInstant(dateRaw)
            ?: runCatching { LocalDate.parse(dateRaw.take(10)).atStartOfDay(zone).toInstant() }.getOrNull()
            ?: return WaterWire(id, updatedAt, null, null)
        val entry = WaterEntry(
            id = runCatching { UUID.fromString(id) }.getOrElse { UUID.nameUUIDFromBytes(id.toByteArray()) },
            date = instant,
            milliliters = o["amount_ml"]?.asInt() ?: 0,
        )
        return WaterWire(id, updatedAt, null, entry)
    }

    private fun parseDailyNoteWire(el: JsonElement): DailyNoteWire? {
        val o = el.asObjectOrNull() ?: return null
        val id = o["id"]?.asString()?.takeIf { it.isNotBlank() } ?: return null
        val updatedAt = o["updated_at"]?.asString() ?: return null
        val deletedAt = o["deleted_at"]?.asString()
        if (!deletedAt.isNullOrBlank()) return DailyNoteWire(id, updatedAt, deletedAt, null)
        val date = o["date"]?.asString()?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return DailyNoteWire(id, updatedAt, null, null)
        val text = o["text"]?.asString()?.trim().orEmpty()
        if (text.isEmpty()) return DailyNoteWire(id, updatedAt, null, null)
        val entry = DailyNote(
            id = runCatching { UUID.fromString(id) }.getOrElse { DailyNote.idFor(date) },
            date = date,
            text = text.take(DailyNote.MAX_TEXT_LENGTH),
        )
        return DailyNoteWire(id, updatedAt, null, entry)
    }

    private fun parseNicotineWire(el: JsonElement, zone: ZoneId): NicotineWire? {
        val o = el.asObjectOrNull() ?: return null
        val id = o["id"]?.asString()?.takeIf { it.isNotBlank() } ?: return null
        val updatedAt = o["updated_at"]?.asString() ?: return null
        val deletedAt = o["deleted_at"]?.asString()
        if (!deletedAt.isNullOrBlank()) return NicotineWire(id, updatedAt, deletedAt, null)
        val dateRaw = o["date"]?.asString() ?: return NicotineWire(id, updatedAt, null, null)
        val instant = parseInstant(dateRaw)
            ?: runCatching { LocalDate.parse(dateRaw.take(10)).atStartOfDay(zone).toInstant() }.getOrNull()
            ?: return NicotineWire(id, updatedAt, null, null)
        val entry = NicotineEntry(
            id = runCatching { UUID.fromString(id) }.getOrElse { UUID.nameUUIDFromBytes(id.toByteArray()) },
            date = instant,
            // Custom preset ids round-trip verbatim (sync-1.2 kind is a free
            // string); old clients degrade them to "other" on their side.
            kind = normalizeKindId(o["kind"]?.asString() ?: "cigarette"),
            count = (o["count"]?.asInt() ?: 1).coerceAtLeast(1),
            mg = o["mg"]?.takeIf { it !is JsonNull }?.asDouble(),
        )
        return NicotineWire(id, updatedAt, null, entry)
    }

    private fun parseCaffeineWire(el: JsonElement, zone: ZoneId): CaffeineWire? {
        val o = el.asObjectOrNull() ?: return null
        val id = o["id"]?.asString()?.takeIf { it.isNotBlank() } ?: return null
        val updatedAt = o["updated_at"]?.asString() ?: return null
        val deletedAt = o["deleted_at"]?.asString()
        if (!deletedAt.isNullOrBlank()) return CaffeineWire(id, updatedAt, deletedAt, null)
        val dateRaw = o["date"]?.asString() ?: return CaffeineWire(id, updatedAt, null, null)
        val instant = parseInstant(dateRaw)
            ?: runCatching { LocalDate.parse(dateRaw.take(10)).atStartOfDay(zone).toInstant() }.getOrNull()
            ?: return CaffeineWire(id, updatedAt, null, null)
        val mg = o["mg"]?.takeIf { it !is JsonNull }?.asDouble()
        if (mg == null || mg <= 0) return CaffeineWire(id, updatedAt, null, null)
        val entry = CaffeineEntry(
            id = runCatching { UUID.fromString(id) }.getOrElse { UUID.nameUUIDFromBytes(id.toByteArray()) },
            date = instant,
            // Custom preset ids round-trip verbatim (sync-1.2 kind is a free
            // string); old clients degrade them to "other" on their side.
            kind = normalizeKindId(o["kind"]?.asString() ?: "coffee"),
            mg = mg,
            linkedFoodEntryId = o["food_entry_id"]?.asString()?.takeIf { it.isNotBlank() }?.let {
                runCatching { UUID.fromString(it) }.getOrNull()
            },
        )
        return CaffeineWire(id, updatedAt, null, entry)
    }

    private fun parseRecipeWire(el: JsonElement): RecipeWire? {
        val o = el.asObjectOrNull() ?: return null
        val id = o["id"]?.asString()?.takeIf { it.isNotBlank() } ?: return null
        val updatedAt = o["updated_at"]?.asString() ?: return null
        val deletedAt = o["deleted_at"]?.asString()
        if (!deletedAt.isNullOrBlank()) return RecipeWire(id, updatedAt, deletedAt, null)
        val createdAt = parseInstant(o["created_at"]?.asString()) ?: Instant.parse(updatedAt)
        val ingredients = o["ingredients"]?.asArrayOrNull()?.mapNotNull { ingEl ->
            val ing = ingEl.asObjectOrNull() ?: return@mapNotNull null
            RecipeIngredient(
                id = runCatching { UUID.fromString(ing["id"]?.asString()) }.getOrElse { UUID.randomUUID() },
                name = ing["name"]?.asString().orEmpty(),
                baseCalories = ing["base_calories"]?.asInt() ?: 0,
                baseProtein = ing["base_protein_g"]?.asDouble() ?: 0.0,
                baseCarbs = ing["base_carbs_g"]?.asDouble() ?: 0.0,
                baseFat = ing["base_fat_g"]?.asDouble() ?: 0.0,
                quantityScale = ing["quantity_scale"]?.asDouble() ?: 1.0,
                baseFiber = ing["base_fiber_g"]?.asDouble(),
                baseSugar = ing["base_sugar_g"]?.asDouble(),
                baseSodium = ing["base_sodium_mg"]?.asDouble(),
            )
        }.orEmpty()
        val entry = Recipe(
            id = runCatching { UUID.fromString(id) }.getOrElse { UUID.nameUUIDFromBytes(id.toByteArray()) },
            name = o["name"]?.asString().orEmpty(),
            mealType = parseMealType(o["meal_type"]?.asString()),
            ingredients = ingredients,
            createdAt = createdAt,
            source = o["source"]?.asString(),
            nutritionCalories = o["nutrition_calories"]?.asInt(),
            nutritionProtein = o["nutrition_protein_g"]?.asDouble(),
            nutritionCarbs = o["nutrition_carbs_g"]?.asDouble(),
            nutritionFat = o["nutrition_fat_g"]?.asDouble(),
            nutritionFiber = o["nutrition_fiber_g"]?.asDouble(),
            nutritionSugar = o["nutrition_sugar_g"]?.asDouble(),
            nutritionSodium = o["nutrition_sodium_mg"]?.asDouble(),
            notes = o["notes"]?.asString(),
        )
        return RecipeWire(id, updatedAt, null, entry)
    }

    /**
     * Goal-journal rows (#60): id is the deterministic per-day record id
     * (GoalJournal.idFor), so merge-by-id is per-day LWW. `updated_at` carries
     * updatedAtMillis; `source` is the provenance enum, lowercase.
     */
    private fun parseGoalJournalWire(el: JsonElement): GoalJournalWire? {
        val o = el.asObjectOrNull() ?: return null
        val id = o["id"]?.asString()?.takeIf { it.isNotBlank() } ?: return null
        val updatedAt = o["updated_at"]?.asString() ?: return null
        val deletedAt = o["deleted_at"]?.asString()
        if (!deletedAt.isNullOrBlank()) return GoalJournalWire(id, updatedAt, deletedAt, null)
        val date = o["date"]?.asString()?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return GoalJournalWire(id, updatedAt, null, null)
        val entry = GoalJournalEntry(
            date = date.toString(),
            calories = o["calories"]?.asInt() ?: 0,
            proteinG = o["protein_g"]?.asInt() ?: 0,
            carbsG = o["carbs_g"]?.asInt() ?: 0,
            fatG = o["fat_g"]?.asInt() ?: 0,
            profileId = o["profile_id"]?.asString()?.takeIf { it.isNotBlank() },
            profileName = o["profile_name"]?.asString()?.takeIf { it.isNotBlank() },
            updatedAtMillis = parseInstant(updatedAt)?.toEpochMilli() ?: 0L,
            source = when (o["source"]?.asString()?.trim()?.uppercase()) {
                "MANUAL_SWITCH" -> GoalJournalSource.MANUAL_SWITCH
                "OVERRIDE" -> GoalJournalSource.OVERRIDE
                "GAP_FILL" -> GoalJournalSource.GAP_FILL
                else -> GoalJournalSource.PLAN
            },
        )
        return GoalJournalWire(id, updatedAt, null, entry)
    }

    private fun parseSingleton(el: JsonElement?): SingletonEnvelope? {
        val o = el?.asObjectOrNull() ?: return null
        val updatedAt = o["updated_at"]?.asString() ?: return null
        val payload = o["payload"]?.asObjectOrNull() ?: buildJsonObject { }
        return SingletonEnvelope(
            updatedAt = updatedAt,
            deletedAt = o["deleted_at"]?.asString(),
            payload = payload,
        )
    }

    /**
     * Key of a row in the revision map. A favorite keeps the id of the diary
     * row it was starred from, so it needs its own key: with a shared one,
     * deleting the diary row also deleted the favorite on every device.
     */
    fun revisionKey(id: String, kind: String): String =
        if (kind == "favorite") FAVORITE_KEY_PREFIX + id else id

    private const val FAVORITE_KEY_PREFIX = "favorite:"

    private fun metaFor(id: String, revisions: Map<String, Revision>, fallback: String): Revision {
        return revisions[id] ?: Revision(updatedAt = fallback)
    }

    private fun kotlinx.serialization.json.JsonArrayBuilder.appendTombstones(
        revisions: Map<String, Revision>,
        kind: String,
        presentIds: Set<String>,
    ) {
        for ((id, rev) in revisions) {
            if (rev.kind != kind || rev.deletedAt.isNullOrBlank()) continue
            if (id in presentIds) continue
            add(
                buildJsonObject {
                    put("id", id)
                    put("updated_at", rev.updatedAt)
                    put("deleted_at", rev.deletedAt)
                },
            )
        }
    }

    private fun injectListTombstones(
        root: JsonObject,
        revisions: Map<String, Revision>,
        kind: String,
        key: String,
    ): JsonObject {
        val existing = root[key]?.asArrayOrNull()?.mapNotNull { it.asObjectOrNull() }.orEmpty().toMutableList()
        val present = existing.mapNotNull { it["id"]?.asString() }.toHashSet()
        // First index per id, matching the old indexOfFirst scan without the
        // O(live x deleted) cost on large sync documents.
        val indexById = HashMap<String, Int>(existing.size)
        existing.forEachIndexed { idx, row ->
            val id = row["id"]?.asString()
            if (id != null && id !in indexById) indexById[id] = idx
        }
        var changed = false
        for ((revisionKey, rev) in revisions) {
            if (rev.kind != kind || rev.deletedAt.isNullOrBlank()) continue
            val id = revisionKey.removePrefix(FAVORITE_KEY_PREFIX)
            if (id in present) {
                val idx = indexById[id] ?: -1
                if (idx >= 0) {
                    existing[idx] = buildJsonObject {
                        existing[idx].forEach { (k, v) -> put(k, v) }
                        put("updated_at", rev.updatedAt)
                        put("deleted_at", rev.deletedAt)
                    }
                    changed = true
                }
                continue
            }
            indexById[id] = existing.size
            present += id
            existing += buildJsonObject {
                put("id", id)
                put("updated_at", rev.updatedAt)
                put("deleted_at", rev.deletedAt)
            }
            changed = true
        }
        if (!changed) return root
        return buildJsonObject {
            root.forEach { (k, v) ->
                if (k == key) put(k, JsonArray(existing))
                else put(k, v)
            }
        }
    }

    private fun sourceToWire(source: FoodSource): String = when (source) {
        FoodSource.MANUAL -> "manually_edited"
        FoodSource.BARCODE -> "barcode"
        FoodSource.GROUNDED -> "grounded"
        FoodSource.SEARCH -> "search"
        else -> "ai_estimated"
    }

    private fun parseSource(raw: String?): FoodSource = when (raw?.trim()?.lowercase()) {
        "manually_edited", "manual" -> FoodSource.MANUAL
        "barcode" -> FoodSource.BARCODE
        "grounded" -> FoodSource.GROUNDED
        "search" -> FoodSource.SEARCH
        else -> FoodSource.TEXT_INPUT
    }

    private fun parseMealType(raw: String?): String {
        val id = raw?.trim().orEmpty()
        return id.ifEmpty { MealType.OTHER.id }
    }

    private fun parseInstant(raw: String?): Instant? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        return runCatching { Instant.parse(cleaned) }.getOrNull()
            ?: runCatching { Instant.parse(cleaned.replace(" ", "T")) }.getOrNull()
    }

    private fun groundingToWire(g: FoodGroundingProvenance): JsonObject = buildJsonObject {
        put("source_kind", g.sourceKind.name.lowercase().replaceFirstChar { it.lowercase() }.let {
            when (g.sourceKind) {
                NutrientSourceKind.USDA -> "usda"
                NutrientSourceKind.OPEN_FOOD_FACTS -> "openFoodFacts"
                NutrientSourceKind.SWISS -> "swiss"
                NutrientSourceKind.HISTORY -> "history"
                NutrientSourceKind.NUTRITION_LABEL -> "nutritionLabel"
                NutrientSourceKind.MODEL_ESTIMATE -> "modelEstimate"
            }
        })
        putNullable("source_id", g.sourceId)
        putNullable("source_name", g.sourceName)
        putNullable("dataset_version", g.datasetVersion)
        put("identity_confirmed", g.identityConfirmed)
        put("portion_confirmed", g.portionConfirmed)
        put("user_corrected", g.userCorrected)
        putNullable("identity_evidence", g.identityEvidence)
        putNullable("portion_evidence", g.portionEvidence)
        // Keep notes/components light; importer is best-effort.
    }

    private fun parseGrounding(o: JsonObject?): FoodGroundingProvenance? {
        if (o == null) return null
        val kind = when (o["source_kind"]?.asString()) {
            "usda" -> NutrientSourceKind.USDA
            "openFoodFacts" -> NutrientSourceKind.OPEN_FOOD_FACTS
            "swiss" -> NutrientSourceKind.SWISS
            "history" -> NutrientSourceKind.HISTORY
            "nutritionLabel" -> NutrientSourceKind.NUTRITION_LABEL
            else -> NutrientSourceKind.MODEL_ESTIMATE
        }
        return FoodGroundingProvenance(
            sourceKind = kind,
            sourceId = o["source_id"]?.asString(),
            sourceName = o["source_name"]?.asString(),
            datasetVersion = o["dataset_version"]?.asString(),
            identityConfirmed = o["identity_confirmed"]?.asBoolean() ?: false,
            portionConfirmed = o["portion_confirmed"]?.asBoolean() ?: false,
            userCorrected = o["user_corrected"]?.asBoolean() ?: false,
            identityEvidence = o["identity_evidence"]?.asString(),
            portionEvidence = o["portion_evidence"]?.asString(),
        )
    }

    private fun JsonObjectBuilder.putNullable(key: String, value: String?) {
        if (value == null) put(key, JsonNull) else put(key, value)
    }

    private fun JsonObjectBuilder.putNullableNumber(key: String, value: Double?) {
        if (value == null) put(key, JsonNull) else put(key, value)
    }

    private fun JsonObjectBuilder.put(key: String, value: Boolean) {
        put(key, JsonPrimitive(value))
    }

    private fun JsonElement.asObjectOrNull(): JsonObject? = this as? JsonObject
    private fun JsonElement.asArrayOrNull(): JsonArray? = this as? JsonArray
    private fun JsonElement.asString(): String? = (this as? JsonPrimitive)?.contentOrNull
    private fun JsonElement.asDouble(): Double? = (this as? JsonPrimitive)?.doubleOrNull
    private fun JsonElement.asInt(): Int? = asDouble()?.toInt()
    private fun JsonElement.asBoolean(): Boolean? =
        (this as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()
            ?: (this as? JsonPrimitive)?.let { runCatching { it.content.toBoolean() }.getOrNull() }
}

private typealias JsonObjectBuilder = kotlinx.serialization.json.JsonObjectBuilder
