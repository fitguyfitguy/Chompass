package app.chompass.sync

import app.chompass.data.PreferencesStore
import app.chompass.export.SyncDocument
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Regression for the sync apply data loss: the seven full-replace datasets
 * (food, favorites, water, notes, nicotine, caffeine, recipes) were written
 * with `replaceAll`/`set*Entries`, so a row logged while the WebDAV
 * round-trip was in flight — absent from the local export snapshot the merge
 * started from — was deleted by the apply. Apply must drop only ids that were
 * in that snapshot and did not survive the merge.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class SyncRepositoryApplyTest {
    private lateinit var prefs: PreferencesStore
    private lateinit var repo: SyncRepository
    private val zone: ZoneId = ZoneId.of("UTC")

    @Before
    fun setUp() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        prefs = PreferencesStore(app)
        prefs.setWebDavUrl("https://dav.example/chompass.json")
        repo = SyncRepository(
            prefs = prefs,
            appContext = app,
            keyStoreProvider = { throw AssertionError("KeyStore must not be resolved here") },
        )
    }

    @Test
    fun `a food logged during the sync round-trip survives apply`() = runBlocking {
        val a = food("A")
        prefs.applyFoodEntryBucketChanges(upsertsByMonth = mapOf(monthOf(a) to listOf(a)))
        val snapshot = repo.exportDocumentJson(zone)
        val local = (SyncDocument.parse(snapshot, zone) as SyncDocument.ParseResult.Success).parsed

        val b = food("B")
        prefs.applyFoodEntryBucketChanges(upsertsByMonth = mapOf(monthOf(b) to listOf(b)))

        repo.applyMergedDocument(snapshot, zone, local)

        assertEquals(setOf("A", "B"), prefs.foodEntries.first().map { it.name }.toSet())
    }

    @Test
    fun `a food deleted remotely is removed`() = runBlocking {
        val a = food("A")
        prefs.applyFoodEntryBucketChanges(upsertsByMonth = mapOf(monthOf(a) to listOf(a)))
        val snapshot = repo.exportDocumentJson(zone)
        val local = (SyncDocument.parse(snapshot, zone) as SyncDocument.ParseResult.Success).parsed

        val withoutA = SyncDocument.buildJson(
            foodEntries = emptyList(),
            favorites = emptyList(),
            weights = emptyList(),
            bodyFats = emptyList(),
            measurements = emptyList(),
            water = emptyList(),
            recipes = emptyList(),
            zone = zone,
        )
        repo.applyMergedDocument(withoutA, zone, local)

        assertTrue(prefs.foodEntries.first().isEmpty())
    }

    private fun monthOf(entry: FoodEntry): YearMonth =
        YearMonth.from(entry.timestamp.atZone(ZoneId.systemDefault()))

    private fun food(name: String) = FoodEntry(
        name = name,
        calories = 100,
        protein = 1.0,
        carbs = 1.0,
        fat = 1.0,
        timestamp = Instant.parse("2026-01-01T12:00:00Z"),
        source = FoodSource.MANUAL,
    )
}
