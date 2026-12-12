package app.chompass.data

import app.chompass.models.BodyCompositionEntry
import app.chompass.models.BodyFatEntry
import app.chompass.models.BodyMeasurement
import app.chompass.models.CaffeineEntry
import app.chompass.models.DailyNote
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.GoalJournalEntry
import app.chompass.models.ManualActiveEntry
import app.chompass.models.MealType
import app.chompass.models.NicotineEntry
import app.chompass.models.Recipe
import app.chompass.models.UserProfile
import app.chompass.models.WaterEntry
import app.chompass.models.WeightEntry
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Diary reset (#207): clears food, body metrics, tracker buckets, notes,
 * untracked days, the goal journal, and manual active entries, while the
 * profile, favorites, and recipes stay. The saved-food snapshot promotes
 * diary-only foods into favorites before the clear.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ResetDiaryTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()

    private fun food(name: String, id: UUID = UUID.randomUUID(), ts: String = "2026-08-01T12:00:00Z") =
        FoodEntry(
            id = id,
            name = name,
            calories = 100,
            protein = 10.0,
            carbs = 10.0,
            fat = 5.0,
            timestamp = Instant.parse(ts),
            source = FoodSource.MANUAL,
            mealType = MealType.LUNCH.id,
        )

    @Test
    fun `resetDiary clears diary stores and keeps profile favorites and recipes`() = runBlocking {
        val prefs = PreferencesStore(RuntimeEnvironment.getApplication())
        val day = LocalDate.of(2026, 8, 1)
        val now = Instant.parse("2026-08-01T08:00:00Z")
        val favorite = food("Soup")
        val recipe = Recipe(name = "Stew", createdAt = Instant.parse("2026-08-01T12:00:00Z"))

        prefs.setUserProfile(UserProfile(weightKg = 80.0))
        prefs.replaceAllFoodEntries(listOf(food("Apple"), food("My Stew")))
        prefs.setFavoriteFoodEntries(listOf(favorite))
        prefs.setRecipes(listOf(recipe))
        prefs.setWeightEntries(listOf(WeightEntry(date = now, weightKg = 80.0)))
        prefs.setBodyFatEntries(listOf(BodyFatEntry(date = now, bodyFatFraction = 0.2)))
        prefs.setBodyMeasurements(listOf(BodyMeasurement(date = now, waistCm = 85.0)))
        prefs.setBodyCompositions(listOf(BodyCompositionEntry(date = now, leanMassKg = 64.0)))
        prefs.setWaterEntries(listOf(WaterEntry(date = now, milliliters = 250)))
        prefs.setNicotineEntries(listOf(NicotineEntry(date = now, count = 2)))
        prefs.setCaffeineEntries(listOf(CaffeineEntry(date = now, mg = 95.0)))
        prefs.setNoteEntries(listOf(DailyNote(date = day, text = "note")))
        prefs.setUntrackedDays(setOf(day.toString()))
        prefs.setUntrackedKcalByDay(mapOf(day.toString() to 1600))
        prefs.setManualActiveEntries(listOf(ManualActiveEntry(date = day.toString(), name = "Walk", calories = 120)))
        prefs.setGoalJournal(
            listOf(GoalJournalEntry(date = day.toString(), calories = 2000, proteinG = 100, carbsG = 200, fatG = 70))
        )

        prefs.resetDiary()

        assertTrue(prefs.foodEntries.first().isEmpty())
        assertTrue(prefs.weightEntries.first().isEmpty())
        assertTrue(prefs.bodyFatEntries.first().isEmpty())
        assertTrue(prefs.bodyMeasurements.first().isEmpty())
        assertTrue(prefs.bodyCompositions.first().isEmpty())
        assertTrue(prefs.waterEntries.first().isEmpty())
        assertTrue(prefs.nicotineEntries.first().isEmpty())
        assertTrue(prefs.caffeineEntries.first().isEmpty())
        assertTrue(prefs.noteEntries.first().isEmpty())
        assertTrue(prefs.untrackedDays.first().isEmpty())
        assertTrue(prefs.untrackedKcalByDay.first().isEmpty())
        assertTrue(prefs.manualActiveEntries.first().isEmpty())
        assertTrue(prefs.goalJournal.first().isEmpty())
        assertTrue(prefs.dailyFoodTotalsForMonths(listOf(java.time.YearMonth.of(2026, 8))).first().isEmpty())

        assertEquals(80.0, prefs.userProfile.first()?.weightKg)
        assertEquals(listOf(favorite), prefs.favoriteFoodEntries.first())
        assertEquals(listOf(recipe), prefs.recipes.first())
    }

    @Test
    fun `snapshot promotes diary-only foods into favorites with fresh ids`() = runBlocking {
        val prefs = PreferencesStore(RuntimeEnvironment.getApplication())
        val older = food("Apple", ts = "2026-08-01T12:00:00Z")
        val newest = food("Apple", ts = "2026-08-05T12:00:00Z")
        val stew = food("My Stew")
        val soup = food("Soup")
        val hidden = food("Secret Sauce")
        prefs.replaceAllFoodEntries(listOf(older, newest, stew, hidden))
        prefs.setFavoriteFoodEntries(listOf(soup))
        prefs.setFoodHidden(hidden.favoriteKey, true)

        FoodRepository(prefs).snapshotSavedFoodsIntoFavorites()

        val favorites = prefs.favoriteFoodEntries.first()
        assertEquals(3, favorites.size)
        assertEquals(soup, favorites.first())
        val promoted = favorites.drop(1)
        assertEquals(setOf("Apple", "My Stew"), promoted.map { it.name }.toSet())
        // Newest diary row wins as the Apple template, under a fresh id.
        assertEquals(newest.timestamp, promoted.first { it.name == "Apple" }.timestamp)
        assertTrue(promoted.none { it.id == older.id || it.id == newest.id || it.id == stew.id })
    }
}
