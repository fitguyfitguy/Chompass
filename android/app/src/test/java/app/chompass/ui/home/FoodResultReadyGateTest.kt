package app.chompass.ui.home

import app.chompass.services.ai.FoodAnalysis
import app.chompass.services.ai.PartialFoodAnalysis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ready-gate rules for the progressive Log sheet (no Android instrumentation).
 * Asserts [HomeUiState.showFoodResultSheet] / [HomeUiState.analysisReadyForEdit]
 * directly.
 */
class FoodResultReadyGateTest {
    @Test
    fun showSheet_whileBusyEvenWithoutAnalysis() {
        assertTrue(HomeUiState(analyzing = true).showFoodResultSheet)
        assertFalse(HomeUiState().showFoodResultSheet)
        assertTrue(HomeUiState(pendingAnalysis = sampleAnalysis()).showFoodResultSheet)
    }

    @Test
    fun analysisReady_requiresPendingAndNotBusy() {
        assertFalse(HomeUiState(analyzing = true).analysisReadyForEdit)
        assertFalse(HomeUiState(pendingAnalysis = sampleAnalysis(), analyzing = true).analysisReadyForEdit)
        assertFalse(HomeUiState().analysisReadyForEdit)
        assertTrue(HomeUiState(pendingAnalysis = sampleAnalysis()).analysisReadyForEdit)
    }

    @Test
    fun partialPreview_requiresName() {
        val preview = PartialFoodAnalysis(name = "Oatmeal", calories = 200).toPreviewAnalysis()
        assertEquals("Oatmeal", preview?.name)
        assertEquals(200, preview?.calories)
        assertNull(PartialFoodAnalysis(calories = 200).toPreviewAnalysis())
    }

    private fun sampleAnalysis() = FoodAnalysis(
        name = "Test meal",
        calories = 400,
        protein = 20.0,
        carbs = 40.0,
        fat = 10.0,
        servingSizeGrams = 250.0,
    )
}
