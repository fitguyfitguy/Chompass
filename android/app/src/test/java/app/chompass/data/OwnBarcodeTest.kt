package app.chompass.data

import app.chompass.export.SyncDocument
import app.chompass.models.FoodEntry
import app.chompass.models.FoodProductMetadata
import app.chompass.models.FoodSource
import app.chompass.services.BarcodeCodeNormalizer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant

/** Codeberg #237: a scan opens the user's own food for that code. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class OwnBarcodeTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()
    private val code = "4006381333931"
    private lateinit var prefs: PreferencesStore
    private lateinit var repo: FoodRepository

    private fun food(name: String, barcode: String? = code, day: Int = 1, calories: Int = 100) = FoodEntry(
        name = name,
        calories = calories,
        protein = 1.0,
        carbs = 2.0,
        fat = 3.0,
        timestamp = Instant.parse("2026-08-0${day}T12:00:00Z"),
        source = FoodSource.MANUAL,
        barcode = barcode,
    )

    @Before
    fun setUp() = runBlocking {
        prefs = PreferencesStore(RuntimeEnvironment.getApplication())
        prefs.setFavoriteFoodEntries(emptyList())
        prefs.replaceAllFoodEntries(emptyList())
        repo = FoodRepository(prefs)
    }

    @Test
    fun `the newest food tied to the code is opened`() = runBlocking {
        prefs.replaceAllFoodEntries(listOf(food("Old rice", day = 1), food("Rice", day = 2), food("Soup", null, 3)))
        assertEquals("Rice", repo.ownFoodForBarcode(code)?.name)
        assertEquals("GS1 form", "Rice", repo.ownFoodForBarcode("(01)0$code")?.name)
        assertNull(repo.ownFoodForBarcode("96385074"))
        assertNull("not a product code", repo.ownFoodForBarcode("hello"))
    }

    @Test
    fun `a favorite of the food supplies the serving`() = runBlocking {
        prefs.replaceAllFoodEntries(listOf(food("Rice", day = 2, calories = 300)))
        prefs.setFavoriteFoodEntries(listOf(food("Rice", barcode = null, day = 1, calories = 120)))
        val own = repo.ownFoodForBarcode(code)
        assertEquals(120, own?.calories)
        assertEquals(code, own?.barcode)
    }

    @Test
    fun `a hidden food is still found`() = runBlocking {
        prefs.replaceAllFoodEntries(listOf(food("Rice")))
        repo.hideFood("rice")
        assertEquals("Rice", repo.ownFoodForBarcode(code)?.name)
    }

    @Test
    fun `a database product is not an own food`() = runBlocking {
        val product = food("Bar", barcode = null).copy(productMetadata = FoodProductMetadata(barcode = code))
        prefs.replaceAllFoodEntries(listOf(product))
        assertNull(repo.ownFoodForBarcode(code))
    }

    @Test
    fun `removing the code from one log removes it from the food`() = runBlocking {
        val first = food("Rice", day = 1)
        val second = food("Rice", day = 2)
        val other = food("Beans", barcode = "96385074")
        prefs.replaceAllFoodEntries(listOf(first, second, other))
        prefs.setFavoriteFoodEntries(listOf(food("Rice")))

        repo.updateEntry(second, second.copy(barcode = null))

        assertNull(repo.ownFoodForBarcode(code))
        assertEquals(3, prefs.foodEntries.first().size)
        assertEquals("Beans", repo.ownFoodForBarcode("96385074")?.name)
    }

    @Test
    fun `changing the code retires the old one on every log`() = runBlocking {
        val second = food("Rice", day = 2)
        prefs.replaceAllFoodEntries(listOf(food("Rice", day = 1), second))
        prefs.setFavoriteFoodEntries(listOf(food("Rice")))

        repo.updateEntry(second, second.copy(barcode = "96385074"))

        assertNull(repo.ownFoodForBarcode(code))
        assertEquals("Rice", repo.ownFoodForBarcode("96385074")?.name)
    }

    @Test
    fun `a code moves from the food that had it`() = runBlocking {
        val beans = food("Beans", barcode = null, day = 1)
        prefs.replaceAllFoodEntries(listOf(beans, food("Rice", day = 2)))
        prefs.setFavoriteFoodEntries(listOf(food("Rice", day = 3)))

        repo.updateEntry(beans, beans.copy(barcode = code))

        assertEquals("Beans", repo.ownFoodForBarcode(code)?.name)
        assertEquals(listOf("Beans"), prefs.foodEntries.first().filter { it.barcode != null }.map { it.name })
        assertNull(prefs.favoriteFoodEntries.first().single().barcode)
    }

    @Test
    fun `a favorite can get a code too`() = runBlocking {
        val favorite = food("Beans", barcode = null)
        prefs.replaceAllFoodEntries(listOf(food("Rice", day = 2)))
        prefs.setFavoriteFoodEntries(listOf(favorite))

        repo.updateFavorite(favorite, favorite.copy(barcode = code))

        assertEquals("Beans", repo.ownFoodForBarcode(code)?.name)
    }

    @Test
    fun `logging again keeps the code`() {
        assertEquals(code, food("Rice").duplicatedForLogging(Instant.now()).barcode)
    }

    @Test
    fun `UPC-A and its EAN-13 form are one product`() {
        assertTrue(BarcodeCodeNormalizer.sameProduct("036000291452", "0036000291452"))
        assertFalse(BarcodeCodeNormalizer.sameProduct("036000291452", code))
        assertFalse(BarcodeCodeNormalizer.sameProduct("", ""))
    }

    @Test
    fun `sync tells a missing code from a removed one`() {
        fun wire(field: String) = SyncDocument.parse(
            """{"export":{"app":"Chompass","kind":"sync","format_version":"1.3"},"food_entries":[
            {"id":"11111111-1111-4111-8111-111111111111","updated_at":"2026-08-01T12:00:00Z",
            "name":"Rice","date":"2026-08-01","time":"12:00"$field}]}""",
        )
        fun row(field: String) = (wire(field) as SyncDocument.ParseResult.Success).parsed.foodEntries.single()
        assertFalse(row("").hasBarcode)
        assertTrue(row(""","barcode":null""").hasBarcode)
        assertNull(row(""","barcode":null""").entry?.barcode)
        assertEquals(code, row(""","barcode":"$code"""").entry?.barcode)
    }
}
