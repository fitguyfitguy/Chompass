package app.chompass.export

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.MealType
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.math.roundToInt

/** One row of Food You's `Meal` table. */
data class FoodYouMealRow(
    val id: Long,
    val fromHour: Int,
    val fromMinute: Int,
)

/**
 * One row of Food You's `Product` table. Nutrients are per 100 g / 100 ml;
 * nullable columns stay null so the mapper can tell "absent" from zero.
 */
data class FoodYouProductRow(
    val id: Long,
    val name: String,
    val packageWeight: Double? = null,
    val servingWeight: Double? = null,
    val sourceType: Int = 0,
    val brand: String? = null,
    val energy: Double? = null,
    val proteins: Double? = null,
    val fats: Double? = null,
    val saturatedFats: Double? = null,
    val transFats: Double? = null,
    val monounsaturatedFats: Double? = null,
    val polyunsaturatedFats: Double? = null,
    val omega3: Double? = null,
    val carbohydrates: Double? = null,
    val sugars: Double? = null,
    val addedSugars: Double? = null,
    val dietaryFiber: Double? = null,
    val cholesterolMilli: Double? = null,
    val caffeineMilli: Double? = null,
    val vitaminAMicro: Double? = null,
    val vitaminB9Micro: Double? = null,
    val vitaminB12Micro: Double? = null,
    val vitaminCMilli: Double? = null,
    val vitaminDMicro: Double? = null,
    val vitaminEMilli: Double? = null,
    val vitaminKMicro: Double? = null,
    val magnesiumMilli: Double? = null,
    val potassiumMilli: Double? = null,
    val calciumMilli: Double? = null,
    val zincMilli: Double? = null,
    val sodiumMilli: Double? = null,
    val ironMilli: Double? = null,
)

/** One row of Food You's `Measurement` table (a logged diary item). */
data class FoodYouMeasurementRow(
    val id: Long,
    val mealId: Long,
    val epochDay: Long,
    val productId: Long? = null,
    val recipeId: Long? = null,
    val measurement: Int,
    val quantity: Double,
)

sealed class FoodYouImportResult {
    data class Success(
        val entries: List<FoodEntry>,
        val favorites: List<FoodEntry>,
        /** Diary rows of the file that cannot be imported; 6.6.4 may have stored a wrong food for them. */
        val skippedIds: Set<UUID> = emptySet(),
        /** Favorite keys 6.6.4 gave the foods that now carry their brand, by favorite id. */
        val unbrandedKeys: Map<UUID, String> = emptyMap(),
    ) : FoodYouImportResult()
    object EmptyPayload : FoodYouImportResult()
    object UnsupportedFormat : FoodYouImportResult()
    data class Malformed(val reason: String) : FoodYouImportResult()
}

/**
 * Imports history and hand-added foods from a Food You (Room/SQLite) database.
 *
 * Scope: `Measurement` rows that reference a product become diary entries;
 * `Product` rows with `sourceType = 0` (hand-added) become favorites. Recipe
 * rows (`recipeId`) and quick entries (`ManualDiaryEntry`) are skipped for now.
 *
 * Since schema 26 the diary has its own copy of each logged food:
 * `Measurement.productId` is a `DiaryProduct` id, not a `Product` id. The two
 * tables number their rows independently, so mixing them up yields a wrong
 * food for every entry (#234). Older databases have no `DiaryProduct`.
 *
 * Food You stores only an epoch day plus a meal slot, not a per-entry time, so
 * each imported entry is timestamped at the meal's `fromHour:fromMinute` on
 * that day in the device zone (midnight when the meal row is missing).
 *
 * The SQLite read is isolated in [readDatabase]; [mapRows] and the mapping
 * helpers are pure so JVM tests can exercise them without SQLite.
 */
object FoodYouImporter {
    private const val MEASUREMENT_GRAM = 0
    private const val MEASUREMENT_PACKAGE = 1
    private const val MEASUREMENT_SERVING = 2
    private const val MEASUREMENT_MILLILITER = 3
    private const val MEASUREMENT_OUNCE = 4
    private const val MEASUREMENT_FLUID_OUNCE = 5
    private const val OUNCE_GRAMS = 28.3495
    private const val FLUID_OUNCE_GRAMS = 29.5735
    private const val HAND_ADDED_SOURCE_TYPE = 0

    /**
     * Resolves a Food You measurement + quantity to grams. Milliliter counts
     * as 1 g; Package/Serving need the product's package/serving weight.
     * Returns null when the unit is unknown or the weight is missing/invalid.
     */
    fun measurementGrams(
        measurement: Int,
        quantity: Double,
        packageWeight: Double?,
        servingWeight: Double?,
    ): Double? {
        if (!quantity.isFinite() || quantity <= 0.0) return null
        val grams = when (measurement) {
            MEASUREMENT_GRAM -> quantity
            MEASUREMENT_PACKAGE -> packageWeight
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?.let { quantity * it }
            MEASUREMENT_SERVING -> servingWeight
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?.let { quantity * it }
            MEASUREMENT_MILLILITER -> quantity
            MEASUREMENT_OUNCE -> quantity * OUNCE_GRAMS
            MEASUREMENT_FLUID_OUNCE -> quantity * FLUID_OUNCE_GRAMS
            else -> null
        } ?: return null
        return grams.takeIf { it.isFinite() && it > 0.0 }
    }

    /** Food You meal ids: 1 Breakfast, 2 Lunch, 3 Dinner, 4 Snacks, 5 Others. */
    fun mealTypeFor(mealId: Long): MealType = when (mealId) {
        1L -> MealType.BREAKFAST
        2L -> MealType.LUNCH
        3L -> MealType.DINNER
        4L -> MealType.SNACK
        5L -> MealType.OTHER
        else -> MealType.OTHER
    }

    /**
     * Food You has no per-entry timestamp: place the entry at the meal's start
     * time on the epoch day in [zone]. Missing meals fall back to midnight.
     */
    fun timestampFor(epochDay: Long, meal: FoodYouMealRow?, zone: ZoneId): Instant {
        val date = LocalDate.ofEpochDay(epochDay)
        val time = meal?.let {
            LocalTime.of(it.fromHour.coerceIn(0, 23), it.fromMinute.coerceIn(0, 59))
        } ?: LocalTime.MIDNIGHT
        return date.atTime(time).atZone(zone).toInstant()
    }

    /** "Tofu (Brand)", the form Food You shows and stores in its diary. Null without a name. */
    fun displayName(product: FoodYouProductRow): String? {
        val name = product.name.trim().ifEmpty { return null }
        val brand = product.brand?.trim().orEmpty()
        return if (brand.isEmpty()) name else "$name ($brand)"
    }

    /** Maps one history row to a diary entry, or null when it must be skipped. */
    fun mapMeasurement(
        row: FoodYouMeasurementRow,
        product: FoodYouProductRow?,
        meal: FoodYouMealRow?,
        zone: ZoneId,
    ): FoodEntry? {
        if (row.recipeId != null) return null
        if (row.productId == null) return null
        if (product == null) return null
        val name = displayName(product) ?: return null
        val grams = measurementGrams(
            row.measurement,
            row.quantity,
            product.packageWeight,
            product.servingWeight,
        ) ?: return null
        return productEntry(
            product = product,
            name = name,
            id = measurementId(row.id),
            timestamp = timestampFor(row.epochDay, meal, zone),
            mealType = mealTypeFor(row.mealId).id,
            servingGrams = grams,
        )
    }

    /**
     * Maps a hand-added product (`sourceType = 0`) to a favorite template.
     * The template is scaled to the product's serving weight (100 g when the
     * product has none), matching how saved foods store one serving.
     */
    fun mapFavorite(product: FoodYouProductRow): FoodEntry? {
        if (product.sourceType != HAND_ADDED_SOURCE_TYPE) return null
        val name = displayName(product) ?: return null
        val servingGrams = product.servingWeight
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?: 100.0
        return productEntry(
            product = product,
            name = name,
            id = favoriteId(product.id),
            timestamp = Instant.EPOCH,
            mealType = MealType.OTHER.id,
            servingGrams = servingGrams,
        )
    }

    /**
     * Pure row-to-result mapping shared by the SQLite reader and JVM tests.
     * [diaryProducts] are the rows `Measurement.productId` refers to.
     */
    fun mapRows(
        meals: List<FoodYouMealRow>,
        products: List<FoodYouProductRow>,
        measurements: List<FoodYouMeasurementRow>,
        zone: ZoneId = ZoneId.systemDefault(),
        diaryProducts: List<FoodYouProductRow> = products,
    ): FoodYouImportResult {
        val mealsById = meals.associateBy { it.id }
        val productsById = diaryProducts.associateBy { it.id }
        val entries = measurements.mapNotNull { row ->
            val product = row.productId?.let { productsById[it] }
            mapMeasurement(row, product, mealsById[row.mealId], zone)
        }.sortedBy { it.timestamp }
        val handAdded = products.filter { it.sourceType == HAND_ADDED_SOURCE_TYPE }
        val favorites = handAdded
            .mapNotNull { mapFavorite(it) }
            .sortedBy { it.name.lowercase() }
        if (entries.isEmpty() && favorites.isEmpty()) return FoodYouImportResult.EmptyPayload
        val importedIds = entries.mapTo(HashSet()) { it.id }
        return FoodYouImportResult.Success(
            entries = entries,
            favorites = favorites,
            skippedIds = measurements.map { measurementId(it.id) }.filterTo(HashSet()) { it !in importedIds },
            unbrandedKeys = handAdded.filter { !it.brand.isNullOrBlank() }
                .mapNotNull { product -> mapFavorite(product.copy(brand = null))?.let { it.id to it.favoriteKey } }
                .toMap(),
        )
    }

    /**
     * Reads a copied Food You database file read-only. A file without the
     * Food You tables is [FoodYouImportResult.UnsupportedFormat]; an unreadable
     * or corrupt file is [FoodYouImportResult.Malformed].
     *
     * Limitation: the picker copies only the selected file. A database left in
     * WAL mode with an uncheckpointed `-wal` sidecar will miss its newest rows;
     * Food You checkpoints on close, so a clean export is complete.
     */
    fun readDatabase(file: File, zone: ZoneId = ZoneId.systemDefault()): FoodYouImportResult {
        val db = try {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        } catch (t: Throwable) {
            return FoodYouImportResult.Malformed(t.localizedMessage ?: "could not open database")
        }
        return try {
            if (!hasRequiredTables(db)) return FoodYouImportResult.UnsupportedFormat
            mapRows(
                meals = queryMeals(db),
                products = queryProducts(db, "Product"),
                measurements = queryMeasurements(db),
                zone = zone,
                diaryProducts = queryProducts(db, if (hasColumn(db, "DiaryProduct", "id")) "DiaryProduct" else "Product"),
            )
        } catch (t: Throwable) {
            FoodYouImportResult.Malformed(t.localizedMessage ?: "could not read database")
        } finally {
            db.close()
        }
    }

    private fun hasRequiredTables(db: SQLiteDatabase): Boolean {
        val required = setOf("Meal", "Measurement", "Product")
        val found = mutableSetOf<String>()
        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0)
                if (name in required) found += name
            }
        }
        return found.containsAll(required)
    }

    /** False when the table itself is missing. Both names are our own constants. */
    private fun hasColumn(db: SQLiteDatabase, table: String, column: String): Boolean =
        db.rawQuery("PRAGMA table_info($table)", null).use { c ->
            val name = c.getColumnIndexOrThrow("name")
            generateSequence { if (c.moveToNext()) c.getString(name) else null }.any { it == column }
        }

    private fun queryMeals(db: SQLiteDatabase): List<FoodYouMealRow> {
        val out = mutableListOf<FoodYouMealRow>()
        db.rawQuery("SELECT id, fromHour, fromMinute FROM Meal", null).use { c ->
            while (c.moveToNext()) {
                out += FoodYouMealRow(
                    id = c.getLong(0),
                    fromHour = c.getInt(1),
                    fromMinute = c.getInt(2),
                )
            }
        }
        return out
    }

    private fun queryProducts(db: SQLiteDatabase, table: String): List<FoodYouProductRow> {
        // The diary copy has no brand column: its name already includes the brand.
        val brand = if (hasColumn(db, table, "brand")) "brand" else "NULL"
        val sql = """
            SELECT id, name, packageWeight, servingWeight, sourceType,
                energy, proteins, fats, saturatedFats, transFats, monounsaturatedFats,
                polyunsaturatedFats, omega3, carbohydrates, sugars, addedSugars, dietaryFiber,
                cholesterolMilli, caffeineMilli, vitaminAMicro, vitaminB9Micro,
                vitaminB12Micro, vitaminCMilli, vitaminDMicro, vitaminEMilli, vitaminKMicro,
                magnesiumMilli, potassiumMilli, calciumMilli, zincMilli, sodiumMilli, ironMilli,
                $brand
            FROM $table
        """.trimIndent()
        val out = mutableListOf<FoodYouProductRow>()
        db.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                out += FoodYouProductRow(
                    id = c.getLong(0),
                    name = c.getStringOrEmpty(1),
                    packageWeight = c.getDoubleOrNull(2),
                    servingWeight = c.getDoubleOrNull(3),
                    sourceType = c.getInt(4),
                    energy = c.getDoubleOrNull(5),
                    proteins = c.getDoubleOrNull(6),
                    fats = c.getDoubleOrNull(7),
                    saturatedFats = c.getDoubleOrNull(8),
                    transFats = c.getDoubleOrNull(9),
                    monounsaturatedFats = c.getDoubleOrNull(10),
                    polyunsaturatedFats = c.getDoubleOrNull(11),
                    omega3 = c.getDoubleOrNull(12),
                    carbohydrates = c.getDoubleOrNull(13),
                    sugars = c.getDoubleOrNull(14),
                    addedSugars = c.getDoubleOrNull(15),
                    dietaryFiber = c.getDoubleOrNull(16),
                    cholesterolMilli = c.getDoubleOrNull(17),
                    caffeineMilli = c.getDoubleOrNull(18),
                    vitaminAMicro = c.getDoubleOrNull(19),
                    vitaminB9Micro = c.getDoubleOrNull(20),
                    vitaminB12Micro = c.getDoubleOrNull(21),
                    vitaminCMilli = c.getDoubleOrNull(22),
                    vitaminDMicro = c.getDoubleOrNull(23),
                    vitaminEMilli = c.getDoubleOrNull(24),
                    vitaminKMicro = c.getDoubleOrNull(25),
                    magnesiumMilli = c.getDoubleOrNull(26),
                    potassiumMilli = c.getDoubleOrNull(27),
                    calciumMilli = c.getDoubleOrNull(28),
                    zincMilli = c.getDoubleOrNull(29),
                    sodiumMilli = c.getDoubleOrNull(30),
                    ironMilli = c.getDoubleOrNull(31),
                    brand = c.getStringOrNull(32),
                )
            }
        }
        return out
    }

    private fun queryMeasurements(db: SQLiteDatabase): List<FoodYouMeasurementRow> {
        val out = mutableListOf<FoodYouMeasurementRow>()
        // Before schema 26 a deleted diary row stayed in the table, only marked.
        val deleted = if (hasColumn(db, "Measurement", "isDeleted")) " WHERE isDeleted = 0" else ""
        db.rawQuery(
            "SELECT id, mealId, epochDay, productId, recipeId, measurement, quantity FROM Measurement$deleted",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out += FoodYouMeasurementRow(
                    id = c.getLong(0),
                    mealId = c.getLong(1),
                    epochDay = c.getLong(2),
                    productId = c.getLongOrNull(3),
                    recipeId = c.getLongOrNull(4),
                    measurement = c.getInt(5),
                    quantity = c.getDouble(6),
                )
            }
        }
        return out
    }

    private fun productEntry(
        product: FoodYouProductRow,
        name: String,
        id: UUID,
        timestamp: Instant,
        mealType: String,
        servingGrams: Double,
    ): FoodEntry {
        val factor = servingGrams / 100.0
        return FoodEntry(
            id = id,
            name = name,
            calories = scaledCalories(product.energy, factor),
            protein = scaledMacro(product.proteins, factor),
            carbs = scaledMacro(product.carbohydrates, factor),
            fat = scaledMacro(product.fats, factor),
            timestamp = timestamp,
            source = FoodSource.MANUAL,
            mealType = mealType,
            sugar = scaledMicro(product.sugars, factor),
            addedSugar = scaledMicro(product.addedSugars, factor),
            fiber = scaledMicro(product.dietaryFiber, factor),
            saturatedFat = scaledMicro(product.saturatedFats, factor),
            monounsaturatedFat = scaledMicro(product.monounsaturatedFats, factor),
            polyunsaturatedFat = scaledMicro(product.polyunsaturatedFats, factor),
            cholesterol = scaledMicro(product.cholesterolMilli, factor),
            sodium = scaledMicro(product.sodiumMilli, factor),
            potassium = scaledMicro(product.potassiumMilli, factor),
            transFat = scaledMicro(product.transFats, factor),
            calcium = scaledMicro(product.calciumMilli, factor),
            iron = scaledMicro(product.ironMilli, factor),
            magnesium = scaledMicro(product.magnesiumMilli, factor),
            zinc = scaledMicro(product.zincMilli, factor),
            vitaminA = scaledMicro(product.vitaminAMicro, factor),
            vitaminC = scaledMicro(product.vitaminCMilli, factor),
            vitaminD = scaledMicro(product.vitaminDMicro, factor),
            vitaminB12 = scaledMicro(product.vitaminB12Micro, factor),
            vitaminE = scaledMicro(product.vitaminEMilli, factor),
            vitaminK = scaledMicro(product.vitaminKMicro, factor),
            folate = scaledMicro(product.vitaminB9Micro, factor),
            omega3 = scaledMicro(product.omega3, factor),
            caffeine = scaledMicro(product.caffeineMilli, factor),
            servingSizeGrams = servingGrams,
        )
    }

    private fun scaledCalories(energyPer100g: Double?, factor: Double): Int {
        if (energyPer100g == null || !energyPer100g.isFinite()) return 0
        return (energyPer100g * factor).coerceAtLeast(0.0).roundToInt()
    }

    private fun scaledMacro(valuePer100g: Double?, factor: Double): Double {
        if (valuePer100g == null || !valuePer100g.isFinite()) return 0.0
        return (valuePer100g * factor).coerceAtLeast(0.0)
    }

    private fun scaledMicro(valuePer100g: Double?, factor: Double): Double? {
        if (valuePer100g == null || !valuePer100g.isFinite()) return null
        return ((valuePer100g * factor).coerceAtLeast(0.0) * 10.0).roundToInt() / 10.0
    }

    private fun measurementId(rowId: Long): UUID =
        UUID.nameUUIDFromBytes("foodyou-measurement:$rowId".toByteArray())

    private fun favoriteId(productId: Long): UUID =
        UUID.nameUUIDFromBytes("foodyou-product:$productId".toByteArray())

    private fun Cursor.getStringOrEmpty(index: Int): String =
        if (isNull(index)) "" else getString(index).orEmpty()

    private fun Cursor.getStringOrNull(index: Int): String? =
        if (isNull(index)) null else getString(index)

    private fun Cursor.getDoubleOrNull(index: Int): Double? =
        if (isNull(index)) null else getDouble(index)

    private fun Cursor.getLongOrNull(index: Int): Long? =
        if (isNull(index)) null else getLong(index)
}
