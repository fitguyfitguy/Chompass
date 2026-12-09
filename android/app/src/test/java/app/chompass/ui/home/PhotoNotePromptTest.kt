package app.chompass.ui.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Legacy analyze-confirm gate (acknowledgment not set). */
class PhotoNotePromptTest {
    @Test
    fun analyzeConfirm_whenSparseInput() {
        assertTrue(needsAnalyzeConfirm(requireNote = true, noteBlank = true, imageCount = 1))
        assertTrue(needsAnalyzeConfirm(requireNote = true, noteBlank = true, imageCount = 2))
        assertTrue(needsAnalyzeConfirm(requireNote = true, noteBlank = false, imageCount = 1))
        assertFalse(needsAnalyzeConfirm(requireNote = true, noteBlank = false, imageCount = 2))
    }

    @Test
    fun analyzeConfirm_skippedWhenPhotoNotePromptOff() {
        assertFalse(needsAnalyzeConfirm(requireNote = false, noteBlank = true, imageCount = 1))
        assertFalse(needsAnalyzeConfirm(requireNote = false, noteBlank = true, imageCount = 2))
        assertFalse(needsAnalyzeConfirm(requireNote = false, noteBlank = false, imageCount = 1))
        assertFalse(needsAnalyzeConfirm(requireNote = false, noteBlank = false, imageCount = 2))
    }
}
