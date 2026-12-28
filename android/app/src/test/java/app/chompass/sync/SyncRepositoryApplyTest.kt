package app.chompass.sync

import app.chompass.data.FreshDataStoreRule
import app.chompass.data.PreferencesStore
import app.chompass.export.SyncDocument
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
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
    @get:Rule val freshDataStore = FreshDataStoreRule()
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

    private suspend fun save(vararg entries: FoodEntry) =
        prefs.applyFoodEntryBucketChanges(upsertsByMonth = entries.toList().groupBy { monthOf(it) })

    private suspend fun remove(entry: FoodEntry) {
        prefs.applyFoodEntryBucketChanges(removalIdsByMonth = mapOf(monthOf(entry) to setOf(entry.id)))
        repo.tombstone(entry.id, "food")
    }

    private fun parse(json: String) = (SyncDocument.parse(json, zone) as SyncDocument.ParseResult.Success).parsed

    @Test
    fun `a food deleted during the round-trip stays deleted and keeps its tombstone`() = runBlocking {
        val a = food("A")
        save(a)
        repo.touch(a.id, "food")
        val snapshot = repo.exportDocumentJson(zone)
        Thread.sleep(5)
        remove(a)

        repo.applyMergedDocument(snapshot, zone, parse(snapshot))

        assertTrue(prefs.foodEntries.first().none { it.id == a.id })
        assertNotNull(repo.currentRevisions()[a.id.toString()]?.deletedAt)
    }

    @Test
    fun `a food edited during the round-trip keeps the edit`() = runBlocking {
        val a = food("A")
        save(a)
        repo.touch(a.id, "food")
        val snapshot = repo.exportDocumentJson(zone)
        Thread.sleep(5)
        save(a.copy(name = "A edited"))
        repo.touch(a.id, "food")

        repo.applyMergedDocument(snapshot, zone, parse(snapshot))

        assertEquals("A edited", prefs.foodEntries.first().single { it.id == a.id }.name)
    }

    @Test
    fun `downloaded photos keep rows added edited and deleted meanwhile`() = runBlocking {
        val ref = "photos/abc.jpg"
        val edited = food("Edited").copy(photoFilenames = listOf(ref))
        val deleted = food("Deleted").copy(photoFilenames = listOf(ref))
        save(edited, deleted)
        // While the bytes were loading:
        save(edited.copy(calories = 555), food("Added"))
        remove(deleted)

        val photo = SyncRepository.DownloadedPhoto(ref, "local.jpg")
        repo.attachDownloadedFoodPhotos(mapOf(edited.id to photo, deleted.id to photo))

        val rows = prefs.foodEntries.first()
        assertEquals(setOf("Edited", "Added"), rows.map { it.name }.toSet())
        val row = rows.single { it.id == edited.id }
        assertEquals(555, row.calories)
        assertEquals("local.jpg", row.imageFilename)
    }

    @Test
    fun `an uploaded photo ref does not revive a deleted food`() = runBlocking {
        val a = food("A").copy(imageFilename = "a.jpg")
        save(a)
        remove(a)

        repo.stampUploadedFoodRefs(mapOf(a.id to SyncRepository.UploadedPhoto("a.jpg", "photos/a.jpg")))

        assertTrue(prefs.foodEntries.first().isEmpty())
        assertNotNull(repo.currentRevisions()[a.id.toString()]?.deletedAt)
    }

    @Test
    fun `a cleared food log is not restored by the next merge`() = runBlocking {
        val a = food("A")
        save(a)
        repo.touch(a.id, "food")
        val weightId = UUID.randomUUID()
        repo.touch(weightId, "weight")
        val server = repo.exportDocumentJson(zone)
        Thread.sleep(5)

        val revisions = repo.foodLogClearRevisions()
        prefs.replaceAllFoodEntries(emptyList())
        repo.applyWipeTombstones(revisions)
        val local = parse(repo.exportDocumentJson(zone))
        repo.applyMergedDocument(SyncDocument.mergeRawDocuments(local.raw, parse(server).raw).toString(), zone, local)

        assertTrue(prefs.foodEntries.first().isEmpty())
        assertEquals(null, revisions[weightId.toString()]?.deletedAt)
    }

    @Test
    fun `a planned meal stays planned after a sync`() = runBlocking {
        val a = food("A").copy(planned = true)
        save(a)
        val snapshot = repo.exportDocumentJson(zone)

        repo.applyMergedDocument(snapshot, zone, parse(snapshot))

        assertTrue(prefs.foodEntries.first().single().planned)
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
