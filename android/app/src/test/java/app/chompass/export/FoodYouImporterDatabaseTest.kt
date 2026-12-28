package app.chompass.export

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.ZoneId

/**
 * Exercises the SQLite reader in [FoodYouImporter.readDatabase] against a
 * real (Robolectric) database with the Food You table and column names.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FoodYouImporterDatabaseTest {
    private fun createDb(file: File, withTables: Boolean = true) {
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            if (!withTables) return
            db.execSQL("CREATE TABLE Meal (id INTEGER PRIMARY KEY, name TEXT, fromHour INTEGER, fromMinute INTEGER)")
            db.execSQL(
                "CREATE TABLE Product (id INTEGER PRIMARY KEY, name TEXT, packageWeight REAL, servingWeight REAL, " +
                    "sourceType INTEGER, energy REAL, proteins REAL, fats REAL, saturatedFats REAL, transFats REAL, " +
                    "monounsaturatedFats REAL, polyunsaturatedFats REAL, omega3 REAL, carbohydrates REAL, sugars REAL, " +
                    "addedSugars REAL, dietaryFiber REAL, cholesterolMilli REAL, caffeineMilli REAL, vitaminAMicro REAL, " +
                    "vitaminB9Micro REAL, vitaminB12Micro REAL, vitaminCMilli REAL, vitaminDMicro REAL, vitaminEMilli REAL, " +
                    "vitaminKMicro REAL, magnesiumMilli REAL, potassiumMilli REAL, calciumMilli REAL, zincMilli REAL, " +
                    "sodiumMilli REAL, ironMilli REAL)",
            )
            db.execSQL(
                "CREATE TABLE Measurement (id INTEGER PRIMARY KEY, mealId INTEGER, epochDay INTEGER, " +
                    "productId INTEGER, recipeId INTEGER, measurement INTEGER, quantity REAL)",
            )
            db.execSQL("INSERT INTO Meal VALUES (1, 'Breakfast', 6, 30)")
            db.execSQL(
                "INSERT INTO Product VALUES (1, 'Oats', 500.0, 50.0, 0, 380.0, 13.0, 7.0, 1.2, 0.0, 2.5, 2.5, 0.1, " +
                    "60.0, 1.0, 0.0, 10.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 120.0, 350.0, 50.0, 3.0, 5.0, 4.0)",
            )
            db.execSQL("INSERT INTO Measurement VALUES (1, 1, 20613, 1, NULL, 0, 100.0)")
            db.execSQL("INSERT INTO Measurement VALUES (2, 1, 20613, 1, NULL, 2, 2.0)")
            db.execSQL("INSERT INTO Measurement VALUES (3, 1, 20613, NULL, 7, 0, 100.0)")
        } finally {
            db.close()
        }
    }

    @Test
    fun `readDatabase maps history and hand-added favorites`() {
        val file = File.createTempFile("foodyou", ".db")
        createDb(file)
        val result = FoodYouImporter.readDatabase(file, ZoneId.of("UTC"))
        assertTrue(result is FoodYouImportResult.Success)
        val success = result as FoodYouImportResult.Success
        assertEquals(2, success.entries.size)
        assertEquals(1, success.favorites.size)
        assertEquals("Oats", success.favorites.single().name)
        // 100 g gram row and 2 servings x 50 g both scale to 100 g -> 380 kcal.
        assertEquals(380, success.entries[0].calories)
        assertEquals(380, success.entries[1].calories)
    }

    @Test
    fun `readDatabase rejects a database without the Food You tables`() {
        val file = File.createTempFile("empty", ".db")
        createDb(file, withTables = false)
        assertEquals(FoodYouImportResult.UnsupportedFormat, FoodYouImporter.readDatabase(file, ZoneId.of("UTC")))
    }

    @Test
    fun `readDatabase reports a non-database file as malformed`() {
        val file = File.createTempFile("notdb", ".db")
        file.writeText("not a sqlite database")
        assertTrue(FoodYouImporter.readDatabase(file, ZoneId.of("UTC")) is FoodYouImportResult.Malformed)
    }
}
