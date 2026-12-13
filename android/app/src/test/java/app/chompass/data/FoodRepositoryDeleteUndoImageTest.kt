package app.chompass.data

import android.graphics.Bitmap
import app.chompass.models.CaffeineEntry
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.MealType
import app.chompass.services.FoodImageStore
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A3: deleting a diary row must not delete its JPEG immediately — the 10 s
 * undo snackbar restores the row, and the restored entry still points at the
 * file. Orphans are cleaned by the app-start prune and by later pruning writes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FoodRepositoryDeleteUndoImageTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()

    private fun onePixelJpeg(): ByteArray = ByteArrayOutputStream().use { out ->
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            .compress(Bitmap.CompressFormat.JPEG, 100, out)
        out.toByteArray()
    }

    @Test
    fun `delete then undo keeps the image until the next prune`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val prefs = PreferencesStore(context)
        val store = FoodImageStore(context)
        store.clearAll()
        val repo = FoodRepository(prefs, imageStore = store)

        val id = UUID.randomUUID()
        val stored = store.storeBytes(onePixelJpeg(), id)
        assertNotNull("test fixture must persist a JPEG", stored)
        val filename = stored!!

        val entry = FoodEntry(
            id = id,
            name = "Photo meal",
            calories = 100,
            protein = 1.0,
            carbs = 1.0,
            fat = 1.0,
            timestamp = Instant.parse("2026-08-01T12:00:00Z"),
            imageFilename = filename,
            source = FoodSource.MANUAL,
            mealType = MealType.LUNCH.id,
        )

        repo.addEntry(entry)
        repo.deleteEntry(entry)
        // Undo snackbar: the row comes back and must still find its JPEG.
        repo.addEntry(entry)
        assertNotNull("undo must keep the JPEG on disk", store.load(filename))

        // A later delete without undo leaves an orphan; the next prune removes it.
        repo.deleteEntry(entry)
        repo.pruneOrphanedImages()
        assertNull("prune must remove the orphaned JPEG", store.load(filename))
    }

    /**
     * A16: deleting a food row clears the caffeine sidecar's link; the undo
     * must put it back, or the milk log loses its food row for good.
     */
    @Test
    fun `undo restores the linked caffeine sidecar`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val prefs = PreferencesStore(context)
        val caffeine = CaffeineRepository(prefs)
        val foodId = UUID.randomUUID()
        val log = CaffeineEntry(
            date = Instant.parse("2026-08-01T12:00:00Z"),
            mg = 95.0,
            linkedFoodEntryId = foodId,
        )
        caffeine.add(log)
        assertEquals(foodId, caffeine.entries.first().single().linkedFoodEntryId)

        val cleared = caffeine.clearLinkedFood(foodId)
        assertEquals(listOf(log.id), cleared)
        assertNull(caffeine.entries.first().single().linkedFoodEntryId)

        caffeine.relinkFood(cleared, foodId)
        assertEquals(foodId, caffeine.entries.first().single().linkedFoodEntryId)
    }
}
