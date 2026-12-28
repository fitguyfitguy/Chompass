package app.chompass.scale

import java.util.UUID
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FailedMeasurementFrameTest {
    private val weight = UUID.fromString("00002a9d-0000-1000-8000-00805f9b34fb")
    private val composition = UUID.fromString("00002a9c-0000-1000-8000-00805f9b34fb")

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun failedFramesAreDetected() {
        assertTrue(isFailedMeasurementFrame(weight, bytes(0x00, 0xFF, 0xFF)))
        assertTrue(isFailedMeasurementFrame(weight, bytes(0x01, 0xFF, 0xFF)))
        assertTrue(isFailedMeasurementFrame(composition, bytes(0x00, 0x00, 0xFF, 0xFF)))
    }

    @Test
    fun validShortAndForeignFramesPass() {
        assertFalse(isFailedMeasurementFrame(weight, bytes(0x00, 0x80, 0x3E)))
        assertFalse(isFailedMeasurementFrame(weight, bytes(0x00, 0xFF)))
        assertFalse(isFailedMeasurementFrame(composition, bytes(0xFF, 0xFF, 0x10, 0x01)))
        assertFalse(isFailedMeasurementFrame(UUID.randomUUID(), bytes(0x00, 0xFF, 0xFF)))
    }
}
