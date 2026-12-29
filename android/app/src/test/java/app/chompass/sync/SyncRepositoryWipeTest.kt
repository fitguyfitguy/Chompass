package app.chompass.sync

import app.chompass.data.FreshDataStoreRule
import app.chompass.data.PreferencesStore
import app.chompass.data.SyncRevision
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Regression for the revision cache vs delete-all-data: a touch schedules a
 * debounced flush of the in-memory map. The wipe used to write tombstones
 * straight to prefs, so that pending flush (and any later touch) wrote the
 * pre-wipe live map back over them and a later sync resurrected wiped rows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class SyncRepositoryWipeTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()
    private lateinit var prefs: PreferencesStore
    private lateinit var repo: SyncRepository
    private val flushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Before
    fun setUp() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        prefs = PreferencesStore(app)
        // Revision tracking only runs when a WebDAV URL is set.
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
    fun `wipe tombstones survive the pending flush and later touches`() = runBlocking {
        val wipedId = UUID.randomUUID()
        repo.touch(wipedId, "food")

        val tombstones = mapOf(
            wipedId.toString() to SyncRevision(
                updatedAt = "2026-12-11T10:00:00Z",
                deletedAt = "2026-12-11T10:00:00Z",
                kind = "food",
            ),
        )
        repo.applyWipeTombstones(tombstones)

        // Past the 250 ms debounce: the cancelled flush must not fire.
        Thread.sleep(400)
        assertEquals(tombstones, prefs.syncRevisions.first())
        assertEquals(tombstones, repo.currentRevisions())

        // A later touch builds on the tombstone map, never the pre-wipe one.
        val newId = UUID.randomUUID()
        repo.touch(newId, "food")
        repo.flushRevisions()

        val stored = prefs.syncRevisions.first()
        assertNotNull(stored[wipedId.toString()]?.deletedAt)
        assertNull(stored[newId.toString()]?.deletedAt)
        assertEquals(2, stored.size)
    }

    @Test
    fun `a single tombstone reaches prefs without waiting for the debounce`() = runBlocking {
        val id = UUID.randomUUID()
        repo.touch(id, "food")
        repo.tombstone(id, "food")
        // No flush call and no sleep: tombstone() flushes before returning,
        // so a kill right after a delete cannot lose it.
        val stored = prefs.syncRevisions.first()
        assertNotNull(stored[id.toString()]?.deletedAt)
    }
    @Test
    fun `diary reset revisions tombstone diary rows and keep favorites and recipes live`() = runBlocking {
        val foodId = UUID.randomUUID()
        val favoriteId = UUID.randomUUID()
        val recipeId = UUID.randomUUID()
        prefs.replaceAllFoodEntries(
            listOf(
                app.chompass.models.FoodEntry(
                    id = foodId, name = "Apple", calories = 100, protein = 10.0, carbs = 10.0, fat = 5.0,
                    timestamp = java.time.Instant.parse("2026-08-01T12:00:00Z"),
                    source = app.chompass.models.FoodSource.MANUAL,
                    mealType = app.chompass.models.MealType.LUNCH.id,
                )
            )
        )
        prefs.setFavoriteFoodEntries(
            listOf(
                app.chompass.models.FoodEntry(
                    id = favoriteId, name = "Soup", calories = 100, protein = 10.0, carbs = 10.0, fat = 5.0,
                    timestamp = java.time.Instant.parse("2026-08-01T12:00:00Z"),
                    source = app.chompass.models.FoodSource.MANUAL,
                    mealType = app.chompass.models.MealType.LUNCH.id,
                )
            )
        )
        prefs.setRecipes(listOf(app.chompass.models.Recipe(id = recipeId, name = "Stew")))
        repo.touch(foodId, "food")
        repo.touch(favoriteId, "favorite")
        repo.touch(recipeId, "recipe")
        val deadId = UUID.randomUUID()
        repo.tombstone(deadId, "food")

        val revisions = repo.diaryResetRevisions(java.time.Instant.parse("2026-12-12T10:00:00Z"))

        assertNotNull(revisions[foodId.toString()]?.deletedAt)
        assertEquals("food", revisions[foodId.toString()]?.kind)
        assertNull(revisions["favorite:$favoriteId"]?.deletedAt)
        assertEquals("favorite", revisions["favorite:$favoriteId"]?.kind)
        assertNull(revisions[recipeId.toString()]?.deletedAt)
        assertNotNull(revisions[deadId.toString()]?.deletedAt)

        prefs.replaceAllFoodEntries(emptyList())
        prefs.setFavoriteFoodEntries(emptyList())
        prefs.setRecipes(emptyList())
    }

    @Test
    fun `reset then importing the pre-reset doc keeps diary deleted and favorites live`() = runBlocking {
        val foodId = UUID.randomUUID()
        val favoriteId = UUID.randomUUID()
        val recipeId = UUID.randomUUID()
        val weightId = UUID.randomUUID()
        val recipe = app.chompass.models.Recipe(
            id = recipeId, name = "Stew", createdAt = java.time.Instant.parse("2026-08-01T12:00:00.000Z"),
        )
        prefs.replaceAllFoodEntries(
            listOf(
                app.chompass.models.FoodEntry(
                    id = foodId, name = "Apple", calories = 100, protein = 10.0, carbs = 10.0, fat = 5.0,
                    timestamp = java.time.Instant.parse("2026-08-01T12:00:00Z"),
                    source = app.chompass.models.FoodSource.MANUAL,
                    mealType = app.chompass.models.MealType.LUNCH.id,
                )
            )
        )
        prefs.setFavoriteFoodEntries(
            listOf(
                app.chompass.models.FoodEntry(
                    id = favoriteId, name = "Soup", calories = 100, protein = 10.0, carbs = 10.0, fat = 5.0,
                    timestamp = java.time.Instant.parse("2026-08-01T12:00:00Z"),
                    source = app.chompass.models.FoodSource.MANUAL,
                    mealType = app.chompass.models.MealType.LUNCH.id,
                )
            )
        )
        prefs.setRecipes(listOf(recipe))
        prefs.setWeightEntries(
            listOf(
                app.chompass.models.WeightEntry(
                    id = weightId, date = java.time.Instant.parse("2026-08-01T08:00:00Z"), weightKg = 80.0,
                )
            )
        )
        prefs.setGoalJournal(
            listOf(
                app.chompass.models.GoalJournalEntry(
                    date = "2026-08-01", calories = 2000, proteinG = 100, carbsG = 200, fatG = 70,
                )
            )
        )
        repo.touch(foodId, "food")
        repo.touch(favoriteId, "favorite")
        repo.touch(weightId, "weight")
        repo.touch(recipeId, "recipe")
        val preResetDoc = repo.exportDocumentJson()

        // The SettingsViewModel.resetDiary sequence, in order.
        val foodRepo = app.chompass.data.FoodRepository(prefs, null, null, repo)
        foodRepo.snapshotSavedFoodsIntoFavorites()
        val revisions = repo.diaryResetRevisions(java.time.Instant.parse("2099-01-01T00:00:00Z"))
        prefs.resetDiary()
        foodRepo.clear()
        repo.applyWipeTombstones(revisions)

        // A peer's pre-reset document arriving after the reset must not
        // resurrect diary rows, and favorites (kept + promoted) stay live.
        val result = repo.importDocumentJson(preResetDoc)
        org.junit.Assert.assertTrue(result is SyncRepository.SyncResult.Success)
        org.junit.Assert.assertTrue(prefs.foodEntries.first().isEmpty())
        org.junit.Assert.assertTrue(prefs.weightEntries.first().isEmpty())
        org.junit.Assert.assertTrue(prefs.goalJournal.first().isEmpty())
        val favorites = prefs.favoriteFoodEntries.first()
        assertEquals(setOf("Soup", "Apple"), favorites.map { it.name }.toSet())
        assertEquals(listOf(recipe), prefs.recipes.first())

        prefs.replaceAllFoodEntries(emptyList())
        prefs.setFavoriteFoodEntries(emptyList())
        prefs.setRecipes(emptyList())
        prefs.setWeightEntries(emptyList())
        prefs.setGoalJournal(emptyList())
    }
}
