package app.chompass.ui.home

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AddFoodAnalyzeRowTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun visibleOnlyWithTextAndAiOn() {
        assertTrue(shouldShowAnalyzeRow("2 eggs", aiFeaturesEnabled = true))
        assertFalse(shouldShowAnalyzeRow("2 eggs", aiFeaturesEnabled = false))
        assertFalse(shouldShowAnalyzeRow("", aiFeaturesEnabled = true))
        assertFalse(shouldShowAnalyzeRow("  \n", aiFeaturesEnabled = true))
    }

    @Test
    fun longQueryIsCutWithoutSplittingAnEmoji() {
        assertEquals("2 eggs and toast", analyzeRowQuery(" 2 eggs\nand  toast "))
        assertEquals("abcd…", analyzeRowQuery("abcdefgh", maxChars = 4))
        assertEquals("abc…", analyzeRowQuery("abc\uD83E\uDD63 soup", maxChars = 4))
    }

    @Test
    fun tapSendsTheWholeTrimmedText() {
        var sent: String? = null
        composeRule.setContent { AddFoodAnalyzeRow(" 2 eggs and toast ", true, onAnalyze = { sent = it }) }
        composeRule.onNodeWithText("Analyze \"2 eggs and toast\" with AI").performClick()
        assertEquals("2 eggs and toast", sent)
    }

    @Test
    fun nothingToTapWithAiOff() {
        composeRule.setContent { AddFoodAnalyzeRow("2 eggs", false, onAnalyze = { error("must not send") }) }
        composeRule.onNodeWithText("with AI", substring = true).assertDoesNotExist()
    }
}
