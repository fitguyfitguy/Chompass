package app.chompass.ui.home

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.chompass.services.OpenFoodFactsService.LookupFailure
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A failed lookup keeps the scanned code and leaves a way to log the food. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class BarcodeFailureDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val taps = mutableListOf<String>()

    private fun show(reason: LookupFailure, barcode: String? = "4006381333931") {
        composeRule.setContent {
            BarcodeFailureDialog(
                failure = BarcodeFailure(reason, barcode),
                onTryAgain = { taps += "again" },
                onPhotographLabel = null,
                onScanAgain = { taps += "scan" },
                onEnterManually = { taps += "manual" },
                onAddToOpenFoodFacts = { taps += "add" },
                onDismiss = {},
            )
        }
    }

    @Test
    fun offline_keepsTheCodeAndTriesItAgain() {
        show(LookupFailure.OFFLINE)
        composeRule.onNodeWithText("4006381333931").assertExists()
        composeRule.onAllNodesWithText("Scan again").assertCountEquals(0)
        composeRule.onAllNodesWithText("Add to Open Food Facts").assertCountEquals(0)
        composeRule.onNodeWithText("Try again").performClick()
        composeRule.onNodeWithText("Enter manually").performClick()
        assertEquals(listOf("again", "manual"), taps)
    }

    @Test
    fun notFound_offersToAddTheProduct() {
        show(LookupFailure.NOT_FOUND)
        composeRule.onAllNodesWithText("Try again").assertCountEquals(0)
        composeRule.onNodeWithText("Scan again").performClick()
        composeRule.onNodeWithText("Add to Open Food Facts").performClick()
        assertEquals(listOf("scan", "add"), taps)
    }

    @Test
    fun unreadable_hasNoCodeToTryAgain() {
        show(LookupFailure.UNREADABLE, barcode = null)
        composeRule.onNodeWithText("Barcode could not be read").assertExists()
        composeRule.onAllNodesWithText("Try again").assertCountEquals(0)
        composeRule.onNodeWithText("Scan again").assertExists()
    }

    @Test
    @Config(qualifiers = "de")
    fun failures_areTranslated() {
        show(LookupFailure.TROUBLE)
        composeRule.onNodeWithText("Barcode-Suche fehlgeschlagen").assertExists()
        composeRule.onNodeWithText("Erneut versuchen").assertExists()
        composeRule.onAllNodesWithText("Open Food Facts is", substring = true).assertCountEquals(0)
    }
}
