package app.chompass.data

import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.MealType
import java.time.Instant
import java.time.LocalDate
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * A4: an entry is bucketed by the zone in force when it was written, so a
 * later zone change can put its local day in a neighbouring month bucket.
 * [FoodRepository.entriesForDate] must read the adjacent buckets, not just
 * the month of the requested date.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class FoodRepositoryMonthBucketTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()

    @Test
    fun `entry near midnight in another zone is found on its local day`() = runBlocking {
        val original = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val prefs = PreferencesStore(RuntimeEnvironment.getApplication())
            val repo = FoodRepository(prefs)
            val id = UUID.randomUUID()
            // 23:30 UTC on Jan 31 is 13:30 on Feb 1 in Kiritimati (UTC+14).
            val entry = FoodEntry(
                id = id,
                name = "Late snack",
                calories = 120,
                protein = 1.0,
                carbs = 2.0,
                fat = 3.0,
                timestamp = Instant.parse("2026-01-31T23:30:00Z"),
                source = FoodSource.MANUAL,
                mealType = MealType.SNACK.id,
            )
            repo.addEntry(entry)

            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"))
            val found = repo.entriesForDate(LocalDate.of(2026, 2, 1)).first()
            assertTrue("Feb 1 local must include the Jan bucket entry", found.any { it.id == id })
        } finally {
            TimeZone.setDefault(original)
        }
    }
}
