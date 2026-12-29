package app.chompass.data

import app.chompass.models.BodyFatEntry
import app.chompass.models.BodyMeasurement
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.GoalSource
import app.chompass.models.Recipe
import app.chompass.models.UserProfile
import app.chompass.models.WaterEntry
import app.chompass.models.WeightEntry
import app.chompass.sync.SyncRepository
import java.time.Instant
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Deletes that offer Undo instead of a confirmation: Undo must leave no trace of the delete. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DeleteUndoRestoreTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()
    private lateinit var prefs: PreferencesStore
    private lateinit var profiles: ProfileRepository
    private lateinit var sync: SyncRepository
    private lateinit var weights: WeightRepository
    private lateinit var bodyFats: BodyFatRepository
    private val flushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val day1: Instant = Instant.parse("2026-08-01T07:15:00Z")
    private val day5: Instant = Instant.parse("2026-08-05T07:15:00Z")

    @Before
    fun setUp() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        prefs = PreferencesStore(app)
        prefs.setWebDavUrl("https://dav.example/chompass.json")
        profiles = ProfileRepository(prefs)
        sync = SyncRepository(
            prefs = prefs,
            appContext = app,
            scope = flushScope,
            keyStoreProvider = { throw AssertionError("KeyStore must not be resolved here") },
        )
        weights = WeightRepository(prefs, profiles, health = null, sync = sync)
        bodyFats = BodyFatRepository(prefs, profiles, health = null, sync = sync)
    }

    @After
    fun stopPendingFlush() = runBlocking { flushScope.coroutineContext.job.cancelAndJoin() }

    private suspend fun assertLive(id: UUID) {
        val revision = sync.currentRevisions()[id.toString()]
        assertNotNull(revision)
        assertNull("sync tombstone survived the Undo", revision?.deletedAt)
    }

    @Test
    fun `weight undo restores entry, tombstones and a re-clamped target`() = runBlocking {
        profiles.save(UserProfile(weightKg = 60.0, customCalories = 1300, goalSource = GoalSource.FORMULA))
        val older = WeightEntry(date = day1, weightKg = 160.0)
        val newest = WeightEntry(date = day5, weightKg = 60.0)
        prefs.setWeightEntries(listOf(older, newest))
        val profileBefore = profiles.current()

        val deleted = weights.deleteEntry(newest.id)
        assertEquals(160.0, profiles.current()!!.weightKg, 0.001)
        assertNotEquals(profileBefore!!.customCalories, profiles.current()!!.customCalories)
        assertNotNull(sync.currentRevisions()[newest.id.toString()]?.deletedAt)

        weights.restoreEntry(deleted!!)

        assertEquals(listOf(older, newest), weights.entries.first())
        assertEquals(profileBefore, profiles.current())
        assertTrue(prefs.healthDeletedWeightIds.first().isEmpty())
        assertLive(newest.id)
    }

    @Test
    fun `weight undo keeps a profile change made after the delete`() = runBlocking {
        profiles.save(UserProfile(weightKg = 80.0))
        val older = WeightEntry(date = day1, weightKg = 82.0)
        val newest = WeightEntry(date = day5, weightKg = 80.0)
        prefs.setWeightEntries(listOf(older, newest))

        val deleted = weights.deleteEntry(newest.id)!!
        profiles.save(profiles.current()!!.copy(goalWeightKg = 75.0))
        weights.restoreEntry(deleted)

        assertEquals(75.0, profiles.current()!!.goalWeightKg!!, 0.001)
        assertEquals(80.0, profiles.current()!!.weightKg, 0.001)
    }

    @Test
    fun `deleting an unknown weight leaves nothing to undo`() = runBlocking {
        assertNull(weights.deleteEntry(UUID.randomUUID()))
        assertTrue(prefs.healthDeletedWeightIds.first().isEmpty())
    }

    @Test
    fun `body fat undo restores a reading the spike guard would ignore`() = runBlocking {
        profiles.save(UserProfile())
        bodyFats.addEntry(BodyFatEntry(date = day1, bodyFatFraction = 0.20), forceProfile = true)
        val manual = BodyFatEntry(date = day5, bodyFatFraction = 0.35)
        bodyFats.addEntry(manual, forceProfile = true)
        val profileBefore = profiles.current()
        assertEquals(0.35, profileBefore!!.bodyFatPercentage!!, 0.0001)

        val deleted = bodyFats.deleteEntry(manual.id)!!
        assertEquals(0.20, profiles.current()!!.bodyFatPercentage!!, 0.0001)
        bodyFats.restoreEntry(deleted)

        assertEquals(manual, bodyFats.entries.first().last())
        assertEquals(profileBefore, profiles.current())
        assertTrue(prefs.healthDeletedBodyFatIds.first().isEmpty())
        assertLive(manual.id)
    }

    @Test
    fun `health record is rewritten only when one existed`() {
        val logged = UUID.randomUUID()
        val imported = UUID.nameUUIDFromBytes("scale".toByteArray())
        assertTrue(hadHealthRecord(foundOwnRecord = true, syncEnabled = false, id = imported))
        assertTrue(hadHealthRecord(foundOwnRecord = false, syncEnabled = true, id = logged))
        assertFalse(hadHealthRecord(foundOwnRecord = false, syncEnabled = true, id = imported))
        assertFalse(hadHealthRecord(foundOwnRecord = false, syncEnabled = false, id = logged))
    }

    @Test
    fun `measurement undo restores every site at its old place`() = runBlocking {
        val repo = BodyMeasurementRepository(prefs, sync)
        var first = BodyMeasurement(date = day1)
        BodyMeasurement.Site.values().forEachIndexed { i, site -> first = first.setting(site, 30.0 + i) }
        val second = BodyMeasurement(date = day5).setting(BodyMeasurement.Site.WAIST, 80.0)
        repo.addEntry(first)
        repo.addEntry(second)

        repo.deleteEntry(first.id)
        assertEquals(listOf(second), repo.entries.first())
        repo.addEntry(first)

        assertEquals(listOf(first, second), repo.entries.first())
        assertLive(first.id)
    }

    @Test
    fun `recipe undo restores the recipe at its old position`() = runBlocking {
        val repo = RecipeRepository(prefs, FoodRepository(prefs), sync)
        val recipes = listOf("A", "B", "C").map { Recipe(name = it, createdAt = day1) }
        recipes.forEach { repo.saveRecipe(it) }

        val position = repo.deleteRecipe(recipes[1])
        assertEquals(1, position)
        repo.restoreRecipe(recipes[1], position)
        assertEquals(recipes, repo.recipes.first())
        assertLive(recipes[1].id)

        // A second restore must not add a copy; an unknown recipe restores nothing.
        repo.restoreRecipe(recipes[1], position)
        val stranger = Recipe(name = "X")
        repo.restoreRecipe(stranger, repo.deleteRecipe(stranger))
        assertEquals(recipes, repo.recipes.first())
    }

    @Test
    fun `food undo restores the planned flag unchanged`() = runBlocking {
        val repo = FoodRepository(prefs)
        val rows = listOf(true, false).map {
            FoodEntry(
                name = "Curry", calories = 400, protein = 20.0, carbs = 40.0, fat = 10.0,
                timestamp = day5, source = FoodSource.MANUAL, planned = it,
            )
        }
        repo.addEntries(rows)
        repo.deleteEntries(rows)
        assertTrue(prefs.foodEntries.first().isEmpty())
        repo.addEntries(rows)
        assertEquals(rows.toSet(), prefs.foodEntries.first().toSet())
    }

    @Test
    fun `water delete undo puts the same sip back`() = runBlocking {
        val repo = WaterRepository(prefs, sync = sync)
        val sip = WaterEntry(date = day1, milliliters = 250)
        repo.add(sip)
        repo.delete(sip.id)
        assertTrue(repo.entries.first().isEmpty())

        repo.restore(sip)

        assertEquals(listOf(sip), repo.entries.first())
        assertNull(sync.currentRevisions()[sip.id.toString()]?.deletedAt)
    }

    @Test
    fun `water undo removes only the sip it added`() = runBlocking {
        val repo = WaterRepository(prefs, sync = sync)
        val earlier = WaterEntry(date = day1, milliliters = 250)
        val added = WaterEntry(date = day1, milliliters = 250)
        val later = WaterEntry(date = day1, milliliters = 250)
        listOf(earlier, added, later).forEach { repo.add(it) }

        repo.delete(added.id)

        assertEquals(setOf(earlier.id, later.id), repo.entries.first().map { it.id }.toSet())
    }
}
