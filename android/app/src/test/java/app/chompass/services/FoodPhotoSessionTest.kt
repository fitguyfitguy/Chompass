package app.chompass.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Only the photo picked for an armed re-analysis may skip the staging sheet. */
class FoodPhotoSessionTest {
    private val session = FoodPhotoSession()
    private val photo = byteArrayOf(1)

    private fun assertStaged(count: Int) {
        assertNull(session.reanalysisPhotos.value)
        assertEquals(count, session.stagedImages.value.size)
        assertTrue(session.reviewOpen.value)
    }

    @Test
    fun aPickedPhotoGoesToTheReanalysisWithItsTip() {
        session.armReanalysis("no sauce", 250.0)
        session.stageFromImport(listOf(photo))
        val picked = session.takeReanalysisPhotos()!!
        assertEquals(1, picked.images.size)
        assertEquals("no sauce", picked.note)
        assertEquals(250.0, picked.grams!!, 0.0)
        assertTrue(session.stagedImages.value.isEmpty())
        // One pick only.
        session.stageFromImport(listOf(photo))
        assertStaged(1)
    }

    @Test
    fun aCancelledPickDisarms() {
        session.armReanalysis("tip", 250.0)
        session.signalPickCancelled()
        assertFalse(session.isReanalysisArmed)
        session.stageFromImport(listOf(photo))
        assertStaged(1)
    }

    @Test
    fun aFailedPickDisarms() {
        session.armReanalysis("tip", null)
        session.signalImportFailed()
        session.stageFromImport(listOf(photo))
        assertStaged(1)
    }

    @Test
    fun aShareIsStagedEvenWhileArmedAndSoIsTheLatePick() {
        session.armReanalysis("tip", null)
        session.mergeExternalShare(listOf(photo))
        assertStaged(1)
        session.stageFromImport(listOf(photo))
        assertStaged(2)
    }

    @Test
    fun theCameraTakesTheReanalysisOnce() {
        session.armReanalysis("tip", null)
        session.prepareFreshCameraCapture()
        assertEquals("tip", session.takeReanalysis()?.note)
        assertNull(session.takeReanalysis())
    }
}
