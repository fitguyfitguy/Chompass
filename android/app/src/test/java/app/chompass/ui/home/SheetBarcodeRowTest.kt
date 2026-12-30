package app.chompass.ui.home

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/** Codeberg #237: add, change and remove the barcode of a saved food. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SheetBarcodeRowTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var code by mutableStateOf<String?>(null)
    private val rice = FoodEntry(
        name = "Rice",
        calories = 100,
        protein = 1.0,
        carbs = 1.0,
        fat = 1.0,
        timestamp = Instant.EPOCH,
        source = FoodSource.MANUAL,
    )

    private fun show() = composeRule.setContent {
        SheetBarcodeRow(code, foodKey = "beans", findOwner = { rice }) { code = it }
    }

    @Test
    fun typedCode_isCheckedThenStored() {
        show()
        composeRule.onNodeWithText("Add").performClick()
        composeRule.onNodeWithText("Done").assertIsNotEnabled()
        composeRule.onNode(hasSetTextAction()).performTextReplacement("4006381333932")
        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNodeWithText("This is not a valid barcode. Check the digits.").assertExists()
        assertNull(code)

        composeRule.onNode(hasSetTextAction()).performTextReplacement("4006381333931")
        composeRule.onNodeWithText("Done").performClick()
        composeRule.waitForIdle()
        assertEquals("4006381333931", code)
        composeRule.onNodeWithText("Rice has this barcode now. Saving moves it here.").assertExists()
    }

    @Test
    fun remove_clearsTheCode() {
        code = "4006381333931"
        show()
        composeRule.onNodeWithContentDescription("Remove barcode").performClick()
        composeRule.waitForIdle()
        assertNull(code)
        composeRule.onNodeWithText("Add").assertExists()
    }
}
