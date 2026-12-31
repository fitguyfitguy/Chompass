package app.chompass.sync

import app.chompass.data.FreshDataStoreRule
import app.chompass.data.PreferencesStore
import app.chompass.data.SyncRevision
import app.chompass.export.SyncDocument
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.Recipe
import app.chompass.models.RecipeIngredient
import app.chompass.models.WeightEntry
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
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
    private val flushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val zone: ZoneId = ZoneId.of("UTC")

    @Before
    fun setUp() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        prefs = PreferencesStore(app)
        prefs.setWebDavUrl("https://dav.example/chompass.json")
        repo = SyncRepository(
            prefs = prefs,
            appContext = app,
            scope = flushScope,
            keyStoreProvider = { throw AssertionError("KeyStore must not be resolved here") },
        )
    }

    /** A debounced flush left running would write into the next test's DataStore. */
    @After
    fun stopPendingFlush() = runBlocking { flushScope.coroutineContext.job.cancelAndJoin() }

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

    /** Diary, weight and a favorite, exported and then wiped like Settings does it. */
    private suspend fun backupThenWipe(): String {
        save(food("A"), food("B"))
        prefs.setFavoriteFoodEntries(listOf(food("Fav")))
        prefs.setWeightEntries(listOf(WeightEntry(date = Instant.parse("2026-08-01T07:00:00Z"), weightKg = 74.0)))
        val backup = repo.exportDocumentJson(zone)
        val tombstones = repo.tombstonesForWipe()
        prefs.replaceAllFoodEntries(emptyList())
        prefs.setFavoriteFoodEntries(emptyList())
        prefs.setWeightEntries(emptyList())
        repo.applyWipeTombstones(tombstones)
        return backup
    }

    @Test
    fun `restoring a backup after a wipe brings every row back`() = runBlocking {
        val backup = backupThenWipe()
        assertEquals(4, repo.countDeletedSince(backup, zone))

        repo.importDocumentJson(backup, zone, restoreDeleted = true)

        assertEquals(setOf("A", "B"), prefs.foodEntries.first().map { it.name }.toSet())
        assertEquals(listOf("Fav"), prefs.favoriteFoodEntries.first().map { it.name })
        assertEquals(listOf(74.0), prefs.weightEntries.first().map { it.weightKg })
        // Nothing may still count as deleted, or the next sync removes it again.
        assertEquals(0, repo.countDeletedSince(repo.exportDocumentJson(zone), zone))
        assertTrue(repo.currentRevisions().values.none { it.deletedAt != null })
    }

    @Test
    fun `a plain import leaves rows deleted here deleted`() = runBlocking {
        val backup = backupThenWipe()
        repo.importDocumentJson(backup, zone)
        assertTrue(prefs.foodEntries.first().isEmpty())
        assertTrue(prefs.weightEntries.first().isEmpty())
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

        repo.tombstoneFoodLog()
        prefs.replaceAllFoodEntries(emptyList())
        val revisions = repo.currentRevisions()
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

    @Test
    fun `a plan from another device arrives planned and is eaten once logged there`() = runBlocking {
        val plan = food("A").copy(planned = true)
        save(plan)
        repo.touch(plan.id, "food")
        val planned = parse(repo.exportDocumentJson(zone))
        Thread.sleep(5)
        save(plan.copy(planned = false))
        repo.touch(plan.id, "food")
        val logged = parse(repo.exportDocumentJson(zone))
        prefs.replaceAllFoodEntries(emptyList())

        repo.applyMergedDocument(planned.raw.toString(), zone, null)
        assertTrue(prefs.foodEntries.first().single().planned)

        repo.applyMergedDocument(SyncDocument.mergeRawDocuments(planned.raw, logged.raw).toString(), zone, null)
        assertEquals(false, prefs.foodEntries.first().single().planned)
    }

    private suspend fun mergeAndApply(remote: SyncDocument.Parsed) {
        val local = parse(repo.exportDocumentJson(zone))
        repo.applyMergedDocument(SyncDocument.mergeRawDocuments(local.raw, remote.raw).toString(), zone, local)
    }

    @Test
    fun `clearing the food log keeps a favorite that shares its id`() = runBlocking {
        val a = food("A")
        save(a)
        repo.touch(a.id, "food")
        prefs.setFavoriteFoodEntries(listOf(a))
        repo.touch(a.id, "favorite")
        val server = parse(repo.exportDocumentJson(zone))
        Thread.sleep(5)

        repo.tombstoneFoodLog()
        prefs.replaceAllFoodEntries(emptyList())
        val doc = parse(repo.exportDocumentJson(zone))
        assertNotNull(doc.foodEntries.single().deletedAt)
        assertEquals(null, doc.favorites.single().deletedAt)
        mergeAndApply(server)

        assertTrue(prefs.foodEntries.first().isEmpty())
        assertEquals(listOf(a.id), prefs.favoriteFoodEntries.first().map { it.id })
        prefs.setFavoriteFoodEntries(emptyList())
    }

    @Test
    fun `removing a favorite keeps the diary row that shares its id`() = runBlocking {
        val a = food("A")
        save(a)
        repo.touch(a.id, "food")
        repo.tombstone(a.id, "favorite")

        val doc = parse(repo.exportDocumentJson(zone))

        assertEquals(null, doc.foodEntries.single().deletedAt)
        assertEquals(a.id.toString(), doc.favorites.single().id)
        assertNotNull(doc.favorites.single().deletedAt)
    }

    @Test
    fun `stored favorite revisions move to their own key`() {
        val live = SyncRevision("2026-08-01T00:00:00Z", null, "favorite")
        val deleted = SyncRevision("2026-08-01T00:00:00Z", "2026-08-01T00:00:00Z", "favorite")

        val moved = separateFavoriteRevisions(mapOf("a" to live, "b" to deleted, "c" to live.copy(kind = "food")))

        assertEquals(
            mapOf(
                "favorite:a" to live,
                "a" to live.copy(kind = "food"),
                "favorite:b" to deleted,
                "c" to live.copy(kind = "food"),
            ),
            moved,
        )
        assertEquals(moved, separateFavoriteRevisions(moved))
    }

    @Test
    fun `a food moved to another month on another device is not duplicated`() = runBlocking {
        val a = food("A").copy(timestamp = Instant.parse("2026-07-15T12:00:00Z"))
        save(a)
        repo.touch(a.id, "food")
        val moved = a.copy(timestamp = Instant.parse("2026-08-15T12:00:00Z"))
        val remote = SyncDocument.buildJson(
            foodEntries = listOf(moved), favorites = emptyList(), weights = emptyList(), bodyFats = emptyList(),
            measurements = emptyList(), water = emptyList(), recipes = emptyList(), zone = zone,
            revisions = mapOf(a.id.toString() to SyncDocument.Revision("2099-01-01T00:00:00Z", null, "food")),
        )

        mergeAndApply(parse(remote))

        assertEquals(listOf(moved.timestamp), prefs.foodEntries.first().map { it.timestamp })
    }

    @Test
    fun `clearing without WebDAV lets a sync file restore the log`() = runBlocking {
        prefs.setWebDavUrl("")
        val a = food("A")
        save(a)
        val file = repo.exportDocumentJson(zone)

        repo.tombstoneFoodLog()
        prefs.replaceAllFoodEntries(emptyList())
        repo.importDocumentJson(file, zone)

        assertEquals(listOf("A"), prefs.foodEntries.first().map { it.name })
    }

    @Test
    fun `a goal day changed after the last sync is exported with its new stamp`() = runBlocking {
        val day = java.time.LocalDate.now()
        val id = app.chompass.models.GoalJournal.idFor(day)
        repo.touch(id, "goal_journal")
        val changedAt = Instant.now().plusSeconds(60).toEpochMilli()
        prefs.setGoalJournal(
            listOf(
                app.chompass.models.GoalJournalEntry(
                    date = day.toString(), calories = 1800, proteinG = 100, carbsG = 180, fatG = 60,
                    updatedAtMillis = changedAt, source = app.chompass.models.GoalJournalSource.PLAN,
                ),
            ),
        )

        val row = parse(repo.exportDocumentJson(zone)).goalJournal.single()

        assertEquals(changedAt, Instant.parse(row.updatedAt).toEpochMilli())
        prefs.setGoalJournal(emptyList())
    }

    @Test
    fun `a sync keeps recipe nutrients the wire does not carry`() = runBlocking {
        val oats = RecipeIngredient(
            name = "Oats", emoji = "🌾", amountText = "50", unitText = "g",
            baseCalories = 180, baseProtein = 6.0, baseCarbs = 30.0, baseFat = 3.0,
            baseFiber = 5.0, baseIron = 2.1, baseMagnesium = 60.0,
        )
        val recipe = Recipe(
            name = "Porridge", emoji = "🥣", servingsPerRecipe = 2.0, ingredients = listOf(oats),
            createdAt = Instant.parse("2026-12-01T08:00:00Z"),
        )
        prefs.setRecipes(listOf(recipe))
        val snapshot = repo.exportDocumentJson(zone)
        // Another device changed the amount and the fiber value.
        val remote = snapshot
            .replace(Regex("\"quantity_scale\":\\s*1(\\.0)?"), "\"quantity_scale\": 1.5")
            .replace(Regex("\"base_fiber_g\":\\s*5(\\.0)?"), "\"base_fiber_g\": 7")

        repo.applyMergedDocument(remote, zone, parse(snapshot))

        val expected = recipe.copy(ingredients = listOf(oats.copy(quantityScale = 1.5, baseFiber = 7.0)))
        assertEquals(listOf(expected), prefs.recipes.first())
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
