package app.chompass.ui.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraEntryTest {
    @Test
    fun expressModeAnalyzesOnlyAFreshPhoto() {
        assertTrue(shouldAnalyzeOnCapture(expressMode = true, addsToStaged = false))
        assertFalse(shouldAnalyzeOnCapture(expressMode = false, addsToStaged = false))
        assertFalse(shouldAnalyzeOnCapture(expressMode = true, addsToStaged = true))
    }
}
