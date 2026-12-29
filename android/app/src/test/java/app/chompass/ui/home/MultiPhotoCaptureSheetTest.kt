package app.chompass.ui.home

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MultiPhotoCaptureSheetTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var analyzed: Pair<String?, Double?>? = null
    private var dismissed: Pair<String, String>? = null

    private fun show(note: String, weight: String) = composeRule.setContent {
        MaterialTheme {
            MultiPhotoCaptureSheet(
                imageBytesList = listOf(byteArrayOf(1)),
                addsFromLibrary = false,
                initialNote = note,
                initialWeightText = weight,
                onAddPhoto = { _, _ -> },
                onRemove = {},
                onAnalyze = { n, g -> analyzed = n to g },
                onQueueForLater = { _, _ -> },
                onDismiss = { n, w -> dismissed = n to w },
            )
        }
    }

    @Test
    fun analyzeWithoutNoteRunsDirectly() {
        show(note = "", weight = "")
        composeRule.onNodeWithText("Analyze").performClick()
        composeRule.runOnIdle { assertEquals(null to null, analyzed) }
    }

    @Test
    fun cancelHandsBackNoteAndWeight() {
        show(note = "2 eggs", weight = "280")
        composeRule.onNodeWithText("2 eggs").assertExists()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle { assertEquals("2 eggs" to "280", dismissed) }
    }
}
