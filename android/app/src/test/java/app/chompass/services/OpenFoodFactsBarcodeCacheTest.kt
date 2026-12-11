package app.chompass.services

import androidx.datastore.preferences.core.edit
import app.chompass.data.BARCODE_CACHE_MAX_AGE_MS
import app.chompass.data.BARCODE_CACHE_SCHEMA
import app.chompass.data.FreshDataStoreRule
import app.chompass.data.Keys
import app.chompass.data.PreferencesStore
import app.chompass.data.setBarcodeCacheImpl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The barcode cache must not pin stale portion bases: entries written before
 * [BARCODE_CACHE_SCHEMA] (pre-#168 analyses at the 100 g guess) re-lookup
 * online, serve offline rather than failing the scan, and get rewritten at
 * the current schema on the next successful lookup.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class OpenFoodFactsBarcodeCacheTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()
    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient
    private lateinit var prefs: PreferencesStore

    private val code = "3017620422003"

    // Distinct names prove which side of the cache a lookup served.
    private val staleJson =
        """{"code":"$code","status":1,"product":{"product_name":"Nutella Stale","quantity":"400 g","nutriments":{"energy-kcal_100g":539,"proteins_100g":6.3,"carbohydrates_100g":57.5,"fat_100g":30.9}}}"""
    private val freshJson =
        """{"code":"$code","status":1,"product":{"product_name":"Nutella Fresh","quantity":"400 g e","nutriments":{"energy-kcal_100g":539,"proteins_100g":6.3,"carbohydrates_100g":57.5,"fat_100g":30.9}}}"""

    // No serving and no package on OFF: the mapper's 100 g is a placeholder,
    // and a completed record for the same code.
    private val thinJson =
        """{"code":"$code","status":1,"product":{"product_name":"Apple Sauce","nutriments":{"energy-kcal_100g":64,"carbohydrates_100g":15.7}}}"""
    private val completedJson =
        """{"code":"$code","status":1,"product":{"product_name":"Apple Sauce","quantity":"397 g","nutriments":{"energy-kcal_100g":64,"carbohydrates_100g":15.7}}}"""

    @Before
    fun setUp() = runBlocking {
        server = MockWebServer()
        server.start()
        client = OkHttpClient.Builder().build()
        prefs = PreferencesStore(RuntimeEnvironment.getApplication())
        // DataStore is a process-wide singleton: start every test clean.
        prefs.dataStore.edit { it.remove(Keys.BARCODE_CACHE) }
        OpenFoodFactsService.resetRateLimitForTest()
    }

    @After
    fun tearDown() {
        server.shutdown()
        OpenFoodFactsService.resetRateLimitForTest()
    }

    /** Caches a real analysis, then downgrades it to the pre-schema shape. */
    private fun seedStale() = runBlocking {
        // analysis() takes the product object, like parseLookupResponse unwraps it.
        val analysis = OpenFoodFactsService.analysis(JSONObject(staleJson).getJSONObject("product"), code)
        prefs.cacheBarcodeLookup(code, analysis)
        val downgraded = prefs.barcodeCache.first().mapValues { entry ->
            entry.value.copy(schemaVersion = 0)
        }
        prefs.setBarcodeCacheImpl(downgraded)
    }

    /** Caches a real analysis, then backdates it past the cache's age limit. */
    private fun seedAged(json: String) = runBlocking {
        val analysis = OpenFoodFactsService.analysis(JSONObject(json).getJSONObject("product"), code)
        prefs.cacheBarcodeLookup(code, analysis)
        val aged = prefs.barcodeCache.first().mapValues { entry ->
            entry.value.copy(cachedAtEpochMs = entry.value.cachedAtEpochMs - BARCODE_CACHE_MAX_AGE_MS - 1_000L)
        }
        prefs.setBarcodeCacheImpl(aged)
    }

    private fun lookupByCode() = runBlocking {
        OpenFoodFactsService.lookupByCode(
            code,
            prefs,
            client = client,
            baseUrl = server.url("/").toString(),
            retryDelay = {},
        )
    }

    @Test
    fun lookup_staleEntry_relookupsOnline_andRewritesAtCurrentSchema() = runBlocking {
        seedStale()
        server.enqueue(MockResponse().setResponseCode(200).setBody(freshJson))

        val analysis = lookupByCode()

        assertEquals("Nutella Fresh", analysis.name)
        assertEquals(1, server.requestCount)
        val stored = prefs.barcodeCache.first()[code]!!
        assertEquals(BARCODE_CACHE_SCHEMA, stored.schemaVersion)
        assertEquals("Nutella Fresh", stored.analysis.name)
    }

    @Test
    fun lookup_staleEntry_servesOffline_insteadOfFailingTheScan() = runBlocking {
        seedStale()
        repeat(3) { server.enqueue(MockResponse().setResponseCode(503)) }

        val analysis = lookupByCode()

        // Network exhausted: the stale entry still answers (offline rescan),
        // and it stays at the old schema until an online scan rewrites it.
        assertEquals("Nutella Stale", analysis.name)
        assertEquals(3, server.requestCount)
        assertEquals(0, prefs.barcodeCache.first()[code]!!.schemaVersion)
    }

    @Test
    fun lookup_freshEntry_shortCircuitsWithoutNetwork() = runBlocking {
        val analysis = OpenFoodFactsService.analysis(JSONObject(freshJson).getJSONObject("product"), code)
        prefs.cacheBarcodeLookup(code, analysis)
        server.enqueue(MockResponse().setResponseCode(200).setBody(freshJson))

        val served = lookupByCode()

        assertEquals("Nutella Fresh", served.name)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun lookup_agedEntry_relookupsOnline_andServesTheFreshRecord() = runBlocking {
        seedAged(staleJson)
        server.enqueue(MockResponse().setResponseCode(200).setBody(freshJson))

        val analysis = lookupByCode()

        assertEquals("Nutella Fresh", analysis.name)
        assertEquals(1, server.requestCount)
        val stored = prefs.barcodeCache.first()[code]!!
        assertEquals("Nutella Fresh", stored.analysis.name)
        assertTrue(System.currentTimeMillis() - stored.cachedAtEpochMs < BARCODE_CACHE_MAX_AGE_MS)
    }

    @Test
    fun lookup_agedEntry_servesTheCache_whenTheRefreshFails() = runBlocking {
        seedAged(freshJson)
        repeat(3) { server.enqueue(MockResponse().setResponseCode(503)) }

        val analysis = lookupByCode()

        // One attempt only: a scan that already holds a result must not sit
        // out the retry ladder.
        assertEquals("Nutella Fresh", analysis.name)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun lookup_thinEntry_relookupsWhileFresh_untilTheRecordHasAWeight() = runBlocking {
        OpenFoodFactsService.analysis(JSONObject(thinJson).getJSONObject("product"), code)
            .let { prefs.cacheBarcodeLookup(code, it) }
        server.enqueue(MockResponse().setResponseCode(200).setBody(completedJson))

        val analysis = lookupByCode()

        assertEquals(listOf("package"), analysis.servingUnitOptions.map { it.unit })
        assertEquals(1, server.requestCount)
        // Complete now: the next scan is instant again.
        assertEquals(listOf("package"), lookupByCode().servingUnitOptions.map { it.unit })
        assertEquals(1, server.requestCount)
    }

    @Test
    fun lookup_packEntry_staysInstantUntilTheAgeLimit() = runBlocking {
        val pack = OpenFoodFactsService.analysis(JSONObject(thinJson).getJSONObject("product"), code)
            .let { it.copy(grounding = it.grounding!!.copy(datasetVersion = "off-de:2026.11")) }
        prefs.cacheBarcodeLookup(code, pack)
        server.enqueue(MockResponse().setResponseCode(200).setBody(completedJson))

        assertEquals("Apple Sauce", lookupByCode().name)
        assertEquals(0, server.requestCount)
    }
}
