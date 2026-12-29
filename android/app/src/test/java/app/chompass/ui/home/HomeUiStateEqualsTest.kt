package app.chompass.ui.home

import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.services.ai.FoodAnalysis
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * [HomeUiState] dedupes through a `MutableStateFlow`, so equality is the
 * emission gate: two states that differ only in a field the equals ignored
 * used to be silently dropped. Photo bytes compare by content, not identity.
 */
class HomeUiStateEqualsTest {
    private fun analysis(name: String = "Oats") = FoodAnalysis(
        name = name,
        calories = 150,
        protein = 5.0,
        carbs = 27.0,
        fat = 3.0,
        servingSizeGrams = 40.0,
    )

    @Test
    fun samePixelContentIsEqualRegardlessOfIdentity() {
        val pixels = byteArrayOf(1, 2, 3, 4)
        val a = HomeUiState(
            pendingImageBytes = pixels,
            pendingAnalysisImages = listOf(pixels),
            waterTodayMl = 250,
        )
        val b = a.copy(
            pendingImageBytes = byteArrayOf(1, 2, 3, 4),
            pendingAnalysisImages = listOf(byteArrayOf(1, 2, 3, 4)),
        )
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test
    fun differingPendingImageBytesAreUnequal() {
        val a = HomeUiState(pendingImageBytes = byteArrayOf(1, 2, 3, 4))
        val b = a.copy(pendingImageBytes = byteArrayOf(9, 9, 9, 9))
        assertNotEquals(a, b)
    }

    @Test
    fun differingPendingAnalysisImagesAreUnequal() {
        val a = HomeUiState(pendingAnalysisImages = listOf(byteArrayOf(1), byteArrayOf(2)))
        val b = a.copy(pendingAnalysisImages = listOf(byteArrayOf(1), byteArrayOf(3)))
        assertNotEquals(a, b)
    }

    @Test
    fun differingBackgroundAnalysisIsUnequal() {
        val run = AnalysisRun(java.util.UUID.randomUUID(), 1)
        val a = HomeUiState(activeRun = ActiveAnalysis(run, foreground = true))
        assertNotEquals(a, a.copy(activeRun = ActiveAnalysis(run, foreground = false)))
        assertNotEquals(a, a.copy(analysisNotice = AnalysisNotice.Cancelled(run.id)))
        val target = AnalysisTarget(java.time.LocalDate.of(2026, 5, 4), "dinner", java.time.LocalTime.NOON)
        assertNotEquals(a, a.copy(pendingTarget = target))
        assertNotEquals(a, a.copy(unsavedAnalysis = run.id))
    }

    @Test
    fun differingPendingAnalysisIsUnequal() {
        val a = HomeUiState(pendingAnalysis = analysis())
        val b = a.copy(pendingAnalysis = analysis(name = "Toast"))
        assertNotEquals(a, b)
    }

    @Test
    fun differingLogTimeOverrideIsUnequal() {
        val a = HomeUiState(logTimeOverride = LocalTime.of(8, 30))
        val b = a.copy(logTimeOverride = LocalTime.of(9, 0))
        assertNotEquals(a, b)
    }

    @Test
    fun differingSavedFavoriteAckIsUnequal() {
        val entry = FoodEntry(
            name = "Oats",
            calories = 150,
            protein = 5.0,
            carbs = 27.0,
            fat = 3.0,
            source = FoodSource.MANUAL,
        )
        val a = HomeUiState(savedFavoriteAck = SavedFavoriteAck(entry, inserted = true))
        val b = a.copy(savedFavoriteAck = SavedFavoriteAck(entry, inserted = false))
        assertNotEquals(a, b)
        assertNotEquals(a.hashCode(), b.hashCode())
    }

    @Test
    fun waterChangeStillComparesUnequal() {
        val a = HomeUiState(waterTodayMl = 250)
        val b = a.copy(waterTodayMl = 500)
        assertNotEquals(a, b)
    }
}
