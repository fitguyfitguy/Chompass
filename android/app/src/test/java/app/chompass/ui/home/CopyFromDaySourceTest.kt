package app.chompass.ui.home

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.chompass.AppContainer
import app.chompass.ChompassApp
import app.chompass.data.FreshDataStoreRule
import app.chompass.models.LocaleFormat
import app.chompass.ui.theme.AppThemeColor
import app.chompass.ui.theme.ChompassTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** Copy from Day: a source day the user picked stays when the destination changes. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h941dp")
class CopyFromDaySourceTest {
    @get:Rule(order = 0) val freshDataStore = FreshDataStoreRule()

    @get:Rule(order = 1) val composeRule = createComposeRule()

    private val today = LocalDate.now()

    private fun shown(day: LocalDate) = day.format(LocaleFormat.shortDate())

    private fun pick(row: String, day: LocalDate) {
        composeRule.onNodeWithText(row).performClick()
        composeRule.waitForIdle()
        // Tapping the centre row of a wheel switches the picker to typing.
        composeRule.onAllNodes(hasContentDescription(", selected", substring = true) and hasClickAction()).onFirst()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).performTextReplacement(day.format(DateTimeFormatter.ofPattern("MMddyyyy")))
        // An empty source day gives the sheet a Done too; the dialog button comes last.
        composeRule.onAllNodesWithText("Done").onLast().performClick()
        composeRule.waitForIdle()
    }

    private fun openSheet() {
        val app = ChompassApp()
        ReflectionHelpers.callInstanceMethod<Unit>(
            app,
            "attachBaseContext",
            ReflectionHelpers.ClassParameter.from(Context::class.java, RuntimeEnvironment.getApplication()),
        )
        val container = AppContainer(app)
        composeRule.setContent {
            ChompassTheme(darkTheme = false, themeColor = AppThemeColor.TEAL) {
                CopyFromDaySheet(container, targetDate = today, onCopy = { _, _ -> }, onDismiss = {})
            }
        }
    }

    @Test
    fun pickedSourceStays() {
        openSheet()
        pick("Copy From", today.minusDays(9))
        pick("Copy To", today.minusDays(3))
        composeRule.onNodeWithText(shown(today.minusDays(9))).assertExists()
        composeRule.onNodeWithText(shown(today.minusDays(3))).assertExists()
    }

    @Test
    fun unpickedSourceIsTheDayBefore() {
        openSheet()
        pick("Copy To", today.minusDays(3))
        composeRule.onNodeWithText(shown(today.minusDays(4))).assertExists()
    }
}
