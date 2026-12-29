package app.chompass.ui.home

import app.chompass.models.FoodSource
import app.chompass.models.ServingUnitOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoPortionTest {
    private val grams = ServingUnitOption.grams
    private val slice = ServingUnitOption("slice", gramsPerUnit = 30.0)

    /** Same steps as the sheet: write the text, then resolve it to grams. */
    private fun press(reference: Double, step: PortionStep, unit: ServingUnitOption): Double =
        ServingUnitOption.parseQuantity(PhotoPortion.quantityText(reference, step, unit))!! * unit.gramsPerUnit

    @Test
    fun appliesToFreshPhotosWithoutExactWeightOnly() {
        assertTrue(PhotoPortion.appliesTo(FoodSource.SNAP_FOOD, fromSavedFood = false, portionPreConfirmed = false))
        assertFalse(PhotoPortion.appliesTo(FoodSource.SNAP_FOOD, fromSavedFood = true, portionPreConfirmed = false))
        assertFalse(PhotoPortion.appliesTo(FoodSource.SNAP_FOOD, fromSavedFood = false, portionPreConfirmed = true))
        FoodSource.entries.filter { it != FoodSource.SNAP_FOOD }.forEach {
            assertFalse("$it", PhotoPortion.appliesTo(it, fromSavedFood = false, portionPreConfirmed = false))
        }
    }

    @Test
    fun repeatedPressesDoNotAccumulate() {
        press(200.0, PortionStep.HALF, grams)
        assertEquals(100.0, press(200.0, PortionStep.HALF, grams), 1e-9)
        assertEquals(400.0, press(200.0, PortionStep.DOUBLE, grams), 1e-9)
        assertEquals(200.0, press(200.0, PortionStep.FULL, grams), 1e-9)
    }

    @Test
    fun everyPressedStepIsMarked_despiteRounding() {
        for (reference in listOf(3.0, 30.0, 187.33, 333.0, 1499.9)) {
            for (unit in listOf(grams, slice)) {
                for (step in PortionStep.entries) {
                    val served = press(reference, step, unit)
                    assertEquals("$reference ${unit.unit} $step", step, PhotoPortion.selected(reference, served, unit))
                }
            }
        }
    }

    @Test
    fun untouchedEstimateMarksFull() {
        assertEquals(PortionStep.FULL, PhotoPortion.selected(187.33, 187.33, grams))
        assertEquals("0.75", PhotoPortion.quantityText(30.0, PortionStep.THREE_QUARTERS, slice))
    }

    @Test
    fun handEditedAmountMarksNothing() {
        assertNull(PhotoPortion.selected(200.0, 130.0, grams))
        assertNull(PhotoPortion.selected(200.0, 201.0, grams))
        assertNull(PhotoPortion.selected(200.0, 199.9, grams))
        assertNull(PhotoPortion.selected(200.0, 0.0, grams))
    }

    @Test
    fun ingredientEditKeepsTheChosenShare() {
        // 200 g estimate at ½, then an ingredient removed: 100 g shown becomes 80 g.
        val reference = PhotoPortion.referenceAfterIngredientEdit(200.0, gramsBefore = 100.0, gramsAfter = 80.0)
        assertEquals(160.0, reference, 1e-9)
        assertEquals(PortionStep.HALF, PhotoPortion.selected(reference, 80.0, grams))
        assertEquals(200.0, PhotoPortion.referenceAfterIngredientEdit(200.0, 100.0, 0.0), 1e-9)
    }
}
