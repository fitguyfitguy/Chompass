package app.chompass.ui.theme

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The accent changes in place: the app does not rebuild its screens for it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class ThemeColorSwitchTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun accentColors_areObservable() {
        var theme by mutableStateOf(AppThemeColor.PLUM)
        val seen = mutableListOf<Pair<Color, Color>>()
        composeRule.setContent {
            ChompassTheme(themeColor = theme) { Box {} }
        }
        composeRule.waitForIdle()
        val job = Job()
        CoroutineScope(Dispatchers.Main.immediate + job).launch {
            snapshotFlow { AppColors.Calorie to AppColors.Protein }.collect { seen += it }
        }
        composeRule.waitForIdle()
        theme = AppThemeColor.TEAL
        composeRule.waitForIdle()
        job.cancel()
        assertEquals(AppThemeColor.TEAL.primary to AppThemeColor.TEAL.macroPalette.protein, seen.last())
    }
}
