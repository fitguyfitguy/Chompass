package app.chompass.export

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import app.chompass.data.FoodRepository
import app.chompass.data.FreshDataStoreRule
import app.chompass.data.PreferencesStore
import app.chompass.models.FoodEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * Codeberg #234: the column layouts are those of Food You's Room schemas 25
 * (diary rows point at `Product`) and 26 to 32 (they point at `DiaryProduct`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FoodYouRealSchemaTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()
    private val prefs = PreferencesStore(RuntimeEnvironment.getApplication())
    private val repo = FoodRepository(prefs)
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 12, 28).toEpochDay()

    private val nutrients = (
        "energy proteins fats saturatedFats transFats monounsaturatedFats polyunsaturatedFats omega3 omega6 " +
            "carbohydrates sugars addedSugars dietaryFiber solubleFiber insolubleFiber salt cholesterolMilli " +
            "caffeineMilli vitaminAMicro vitaminB1Milli vitaminB2Milli vitaminB3Milli vitaminB5Milli vitaminB6Milli " +
            "vitaminB7Micro vitaminB9Micro vitaminB12Micro vitaminCMilli vitaminDMicro vitaminEMilli vitaminKMicro " +
            "manganeseMilli magnesiumMilli potassiumMilli calciumMilli copperMilli zincMilli sodiumMilli ironMilli " +
            "phosphorusMilli seleniumMicro iodineMicro chromiumMicro"
        ).split(" ").joinToString { "$it REAL" }

    @Before
    fun setUp() = runBlocking { prefs.replaceAllFoodEntries(emptyList()) }

    private fun database(current: Boolean, fill: SQLiteDatabase.() -> Unit): FoodYouImportResult.Success {
        val file = File.createTempFile("foodyou", ".db")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val food = "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, packageWeight REAL, " +
                "servingWeight REAL, isLiquid INTEGER NOT NULL DEFAULT 0, sourceType INTEGER NOT NULL, sourceUrl TEXT, note TEXT"
            db.execSQL("CREATE TABLE Product ($food, brand TEXT, barcode TEXT, $nutrients)")
            if (current) db.execSQL("CREATE TABLE DiaryProduct ($food, $nutrients)")
            db.execSQL(
                "CREATE TABLE Meal (id INTEGER PRIMARY KEY, name TEXT, fromHour INTEGER, fromMinute INTEGER, " +
                    "toHour INTEGER, toMinute INTEGER, rank INTEGER)",
            )
            db.execSQL(
                "CREATE TABLE Measurement (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, mealId INTEGER NOT NULL, " +
                    "epochDay INTEGER NOT NULL, productId INTEGER, recipeId INTEGER, measurement INTEGER NOT NULL, " +
                    "quantity REAL NOT NULL, createdAt INTEGER NOT NULL DEFAULT 0, " +
                    (if (current) "updatedAt INTEGER NOT NULL DEFAULT 0" else "isDeleted INTEGER NOT NULL DEFAULT 0") + ")",
            )
            db.execSQL("INSERT INTO Meal VALUES (1, 'Breakfast', 6, 30, 10, 0, 0)")
            db.fill()
        }
        return FoodYouImporter.readDatabase(file, zone).also { file.delete() } as FoodYouImportResult.Success
    }

    private fun SQLiteDatabase.product(id: Int, name: String, kcal: Double, brand: String?, serving: Double? = null) =
        execSQL(
            "INSERT INTO Product (id, name, brand, energy, servingWeight, sourceType) VALUES (?, ?, ?, ?, ?, 0)",
            arrayOf<Any?>(id, name, brand, kcal, serving),
        )

    private fun SQLiteDatabase.diaryProduct(id: Int, name: String, kcal: Double, pack: Double? = null) = execSQL(
        "INSERT INTO DiaryProduct (id, name, energy, packageWeight, sourceType) VALUES (?, ?, ?, ?, 0)",
        arrayOf<Any?>(id, name, kcal, pack),
    )

    private fun SQLiteDatabase.logged(id: Int, day: Long, product: Int?, unit: Int = 0, quantity: Double = 100.0) = execSQL(
        "INSERT INTO Measurement (id, mealId, epochDay, productId, recipeId, measurement, quantity) VALUES (?, 1, ?, ?, ?, ?, ?)",
        arrayOf<Any?>(id, day, product, if (product == null) 1 else null, unit, quantity),
    )

    private fun currentDatabase() = database(current = true) {
        product(1, "Butter", 700.0, brand = null)
        product(2, "Tofu", 120.0, brand = "Acme", serving = 80.0)
        diaryProduct(1, "Apple", 52.0)
        diaryProduct(2, "Tofu (Acme)", 120.0)
        diaryProduct(9, "Coconut cakes", 400.0, pack = 150.0)
        diaryProduct(10, "Rice", 130.0)
        logged(1, today - 200, 1)
        logged(2, today - 200, 2)
        logged(3, today, 9, unit = 1, quantity = 0.5)
        logged(4, today, 10, unit = 2)
        logged(5, today, null)
    }

    private fun List<FoodEntry>.summary() = map { it.name to it.calories }.toSet()

    @Test
    fun `current schema takes diary foods from DiaryProduct`() {
        val result = currentDatabase()
        // By `Product` id, row 1 would be Butter and row 3 would be missing.
        assertEquals(setOf("Apple" to 52, "Tofu (Acme)" to 120, "Coconut cakes" to 300), result.entries.summary())
        val last = result.entries.last()
        assertEquals(LocalDate.ofEpochDay(today), last.timestamp.atZone(zone).toLocalDate())
        assertEquals(75.0, last.servingSizeGrams!!, 0.001)
        assertEquals(listOf("Butter", "Tofu (Acme)"), result.favorites.map { it.name })
        // The serving without a weight, and the recipe.
        assertEquals(2, result.skippedIds.size)
    }

    @Test
    fun `schema before 26 uses Product and leaves out deleted rows`() {
        val result = database(current = false) {
            product(1, "Apple", 52.0, brand = "Farm")
            logged(1, today, 1)
            logged(2, today, 1)
            execSQL("UPDATE Measurement SET isDeleted = 1 WHERE id = 2")
        }
        assertEquals(listOf("Apple (Farm)"), result.entries.map { it.name })
    }

    @Test
    fun `importing again repairs what 6_6_4 stored`() = runBlocking {
        val fixed = currentDatabase()
        val ids = fixed.entries.associateBy { it.name }
        val own = ids.getValue("Apple").copy(id = java.util.UUID.randomUUID(), name = "My soup")
        val skipped = fixed.skippedIds.first()
        repo.importEntries(
            listOf(
                own,
                ids.getValue("Apple").copy(name = "Butter", calories = 700),
                // The user moved this one to another month.
                ids.getValue("Tofu (Acme)").copy(name = "Tofu", timestamp = own.timestamp.plusSeconds(60L * 86_400)),
                own.copy(id = skipped, name = "Wrong food"),
            ),
        )
        prefs.setFavoritesAtomic(fixed.favorites.map { it.copy(name = it.name.removeSuffix(" (Acme)")) })

        assertEquals(3, repo.countReplacedByImport(fixed.entries, fixed.skippedIds))
        assertEquals(3, repo.importReplacing(fixed.entries, fixed.skippedIds))
        repo.importFavorites(fixed.favorites, fixed.unbrandedKeys)

        assertEquals((fixed.entries + own).toSet(), prefs.foodEntries.first().toSet())
        assertEquals(4, prefs.foodEntries.first().size)
        assertEquals(listOf("Butter", "Tofu (Acme)"), prefs.favoriteFoodEntries.first().map { it.name })
        assertEquals(0, repo.countReplacedByImport(fixed.entries, fixed.skippedIds))
        assertEquals(0, repo.importReplacing(fixed.entries, fixed.skippedIds))
    }

    @Test
    fun `a favorite the user renamed is kept`() = runBlocking {
        val fixed = currentDatabase()
        prefs.setFavoritesAtomic(fixed.favorites.map { if (it.name == "Butter") it else it.copy(name = "Smoked tofu") })
        repo.importFavorites(fixed.favorites, fixed.unbrandedKeys)
        assertTrue(prefs.favoriteFoodEntries.first().map { it.name } == listOf("Butter", "Smoked tofu"))
    }
}
