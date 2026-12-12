package app.chompass.models

import org.junit.Assert.assertEquals
import org.junit.Test

class ServingWheelStepTest {
    @Test
    fun defaultIsOneGram() {
        assertEquals(ServingWheelStep.G1, ServingWheelStep.Default)
        assertEquals(1, ServingWheelStep.Default.grams)
    }

    @Test
    fun fromGramsAcceptsKnownSteps() {
        assertEquals(ServingWheelStep.G1, ServingWheelStep.fromGrams(1))
        assertEquals(ServingWheelStep.G5, ServingWheelStep.fromGrams(5))
        assertEquals(ServingWheelStep.G10, ServingWheelStep.fromGrams(10))
        assertEquals(ServingWheelStep.G25, ServingWheelStep.fromGrams(25))
    }

    @Test
    fun fromGramsFallsBackOnUnknown() {
        assertEquals(ServingWheelStep.G1, ServingWheelStep.fromGrams(null))
        assertEquals(ServingWheelStep.G1, ServingWheelStep.fromGrams(0))
        assertEquals(ServingWheelStep.G1, ServingWheelStep.fromGrams(7))
        assertEquals(ServingWheelStep.G1, ServingWheelStep.fromGrams(-5))
    }
}
