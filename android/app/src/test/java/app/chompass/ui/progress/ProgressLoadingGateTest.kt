package app.chompass.ui.progress

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.chompass.ui.theme.AppThemeColor
import app.chompass.ui.theme.ChompassTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Cold-start gate (device 2026-11-26): before the first repository emission the
 * Progress cards must render no empty-state copy, because it reads as "you have
 * no data" while the real rows are still loading. Both cards keep their chart
 * paths untouched; only the "nothing here yet" text waits for the loaded flag.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "de-w411dp-h941dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProgressLoadingGateTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun bodyCardDefersItsEmptyStateUntilLoaded() {
        val loaded = mutableStateOf(false)
        composeRule.setContent {
            ChompassTheme(darkTheme = true, themeColor = AppThemeColor.TEAL) {
                BodySection(
                    weights = emptyList(),
                    bodyFats = emptyList(),
                    measurements = emptyList(),
                    sites = emptyList(),
                    selectedKeys = setOf(OVERLAY_KEY_WEIGHT),
                    onToggleSeries = {},
                    weightStats = WeightSummaryStats(),
                    bodyFatStats = BodyFatSummaryStats(),
                    profileBodyFatFraction = null,
                    goalWeightKg = null,
                    goalBodyFatFraction = null,
                    useMetricWeight = true,
                    useMetricLength = true,
                    bodyFatAvailable = false,
                    dataLoaded = loaded.value,
                )
            }
        }

        val emptyText = "Trage dein erstes Gewicht ein, um Trends zu erkennen"
        composeRule.onNodeWithText(emptyText).assertDoesNotExist()

        composeRule.runOnIdle { loaded.value = true }

        composeRule.onNodeWithText(emptyText).assertIsDisplayed()
    }

    @Test
    fun calorieCardDefersItsEmptyStateUntilLoaded() {
        val loaded = mutableStateOf(false)
        composeRule.setContent {
            ChompassTheme(darkTheme = true, themeColor = AppThemeColor.TEAL) {
                CalorieSection(
                    calorieSlots = emptyList(),
                    calorieGoal = 2000,
                    dataLoaded = loaded.value,
                )
            }
        }

        val emptyText = "Noch keine Mahlzeiten erfasst"
        composeRule.onNodeWithText(emptyText).assertDoesNotExist()

        composeRule.runOnIdle { loaded.value = true }

        composeRule.onNodeWithText(emptyText).assertIsDisplayed()
    }
}
