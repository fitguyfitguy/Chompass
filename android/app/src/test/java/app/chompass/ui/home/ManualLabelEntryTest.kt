package app.chompass.ui.home

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/** Codeberg #236: a label typed per 100 g is saved as the amount eaten. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ManualLabelEntryTest {
    @get:Rule
    val composeRule = createComposeRule()

    private data class Saved(
        val calories: Int,
        val fiber: Double?,
        val grams: Double,
        val units: List<String>,
        val unit: String?,
        val quantity: Double?,
        val protein: Double = 0.0,
    )

    private var saved: Saved? = null

    private fun show(barcode: String?) = StateRestorationTester(composeRule).apply {
        setContent {
            ManualEntryDialog(
                barcode = barcode,
                onDismiss = {},
                onSave = { _, kcal, protein, _, _, micros, _, grams, options, unit, quantity, _, _ ->
                    saved = Saved(kcal, micros.fiber, grams, options.map { it.id }, unit, quantity, protein)
                },
            )
        }
    }

    private fun type(text: String, into: SemanticsMatcher) {
        composeRule.onNode(into and hasSetTextAction()).performScrollTo().performTextReplacement(text)
        composeRule.waitForIdle()
    }

    private fun typeCalories(kcal: String) {
        val field = openTyping("Calories")
        type(kcal, field)
        composeRule.onNode(field).performImeAction()
        composeRule.waitForIdle()
    }

    /** Opens the row of [label] and switches its wheel to typing. */
    private fun openTyping(label: String): SemanticsMatcher {
        composeRule.onNodeWithText(label).performScrollTo().performClick()
        composeRule.waitForIdle()
        // Tapping the centre row of the wheel switches it to typing.
        composeRule.onAllNodes(hasContentDescription("wheel value", substring = true)).onFirst().performScrollTo()
        composeRule.onAllNodes(hasContentDescription(", selected", substring = true) and hasClickAction()).onFirst()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        return hasSetTextAction() and
            (hasAnyAncestor(hasContentDescription("Type value")) or hasContentDescription("Type value"))
    }

    private fun save() {
        composeRule.onNodeWithText("Save").performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun scannedProduct_startsPer100gAndSavesTheAmountEaten() {
        val restoration = show(barcode = "4006381333931")
        composeRule.onNodeWithText("Per 100 g").assertIsSelected()
        type("Spread", hasText("e.g. Homemade salad"))
        typeCalories("552")
        type("6", hasText("Fiber (g)"))
        type("12.5", hasContentDescription("Serving weight (g)"))
        type("200", hasContentDescription("Package weight (g)"))
        restoration.emulateSavedInstanceStateRestore()
        composeRule.onNodeWithText("Per 100 g").assertIsSelected()
        composeRule.onNodeWithText("552 kcal for 100 g").assertExists()
        save()
        assertEquals(Saved(552, 6.0, 100.0, listOf("serving", "package"), "g", 100.0), saved)
    }

    @Test
    fun choosingServing_savesOneServing() {
        show(barcode = "4006381333931")
        type("Spread", hasText("e.g. Homemade salad"))
        typeCalories("552")
        type("12.5", hasContentDescription("Serving weight (g)"))
        composeRule.onNodeWithText("Quantity").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollToIndexAction() and hasAnyAncestor(hasContentDescription("wheel value: g")))
            .performScrollToIndex(1)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("69 kcal for 12.5 g").assertExists()
        save()
        assertEquals(Saved(69, null, 12.5, listOf("serving"), "serving", 1.0), saved)
    }

    @Test
    fun retypingTheServingWeight_keepsOneServing() {
        show(barcode = "4006381333931")
        type("Spread", hasText("e.g. Homemade salad"))
        typeCalories("500")
        type("12.5", hasContentDescription("Serving weight (g)"))
        composeRule.onNodeWithText("Quantity").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollToIndexAction() and hasAnyAncestor(hasContentDescription("wheel value: g")))
            .performScrollToIndex(1)
        composeRule.waitForIdle()
        // Deleting the old weight and typing the new one, digit by digit.
        listOf("1", "", "2", "20").forEach { type(it, hasContentDescription("Serving weight (g)")) }
        composeRule.onNodeWithText("100 kcal for 20 g").assertExists()
        save()
        assertEquals(Saved(100, null, 20.0, listOf("serving"), "serving", 1.0), saved)
    }

    @Test
    fun suggestedUnit_doesNotTurn100GramsInto100Slices() {
        show(barcode = "4006381333931")
        type("Bread", hasText("e.g. Homemade salad"))
        typeCalories("250")
        composeRule.onNodeWithText("250 kcal for 100 g").assertExists()
        save()
        assertEquals(100.0, saved?.grams)
    }

    @Test
    fun plainManualEntry_staysTheAmountEaten() {
        show(barcode = null)
        composeRule.onNodeWithText("Per 100 g").assertIsNotSelected()
        type("Spread", hasText("e.g. Homemade salad"))
        typeCalories("300")
        save()
        assertEquals(Saved(300, null, 0.0, emptyList(), null, null), saved)

        composeRule.onNodeWithText("Per 100 g").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("300 kcal for 100 g").assertExists()

        // Switching back must not leave the prefilled 100 g behind.
        amountEaten()
        save()
        assertEquals(Saved(300, null, 0.0, emptyList(), null, null), saved)
    }

    private fun amountEaten() {
        composeRule.onNodeWithText("Amount eaten").performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun scannedProduct_switchedToAmountEaten_logsNoWeight() {
        show(barcode = "4006381333931")
        type("Spread", hasText("e.g. Homemade salad"))
        typeCalories("300")
        amountEaten()
        save()
        assertEquals(Saved(300, null, 0.0, emptyList(), null, null), saved)
    }

    @Test
    fun suggestedUnit_isSelectedWhenSwitchedToAmountEaten() {
        show(barcode = "4006381333931")
        type("Bread", hasText("e.g. Homemade salad"))
        typeCalories("250")
        amountEaten()
        save()
        assertEquals(1.0, saved?.quantity)
        assertEquals(saved?.units?.single(), saved?.unit)
    }

    @Test
    fun typedWeights_keepTheAmountWhenSwitchedToAmountEaten() {
        show(barcode = "4006381333931")
        type("Spread", hasText("e.g. Homemade salad"))
        typeCalories("300")
        type("12.5", hasContentDescription("Serving weight (g)"))
        amountEaten()
        save()
        assertEquals(Saved(300, null, 100.0, listOf("serving"), "g", 100.0), saved)
    }

    @Test
    @Config(qualifiers = "de")
    fun result_usesTheDecimalCommaInGerman() {
        val before = Locale.getDefault()
        Locale.setDefault(Locale.GERMANY)
        try {
            show(barcode = "4006381333931")
            type("12,5", hasContentDescription("Portionsgewicht (g)"))
            composeRule.onNodeWithText("Menge").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNode(hasScrollToIndexAction() and hasAnyAncestor(hasContentDescription("wheel value: g")))
                .performScrollToIndex(1)
            composeRule.waitForIdle()
            composeRule.onNodeWithText("für 12,5 g", substring = true).assertExists()
        } finally {
            Locale.setDefault(before)
        }
    }

    /** A keyboard sends one character at a time, so the field must keep "2." until the next digit. */
    private fun typeKeys(keys: String, into: SemanticsMatcher) {
        composeRule.onNode(into and hasSetTextAction()).performScrollTo().performClick()
        typeKeys(keys)
    }

    /** Types into the field that has the focus. */
    private fun typeKeys(keys: String) {
        keys.forEach { key ->
            composeRule.onNode(hasSetTextAction() and SemanticsMatcher.expectValue(SemanticsProperties.Focused, true))
                .performTextInput(key.toString())
            composeRule.waitForIdle()
        }
    }

    @Test
    fun fiberDecimals_typedKeyByKey_areKept() {
        show(barcode = null)
        type("Spread", hasText("e.g. Homemade salad"))
        typeCalories("300")
        typeKeys("2.5", hasText("Fiber (g)"))
        save()
        assertEquals(2.5, saved?.fiber)
    }

    @Test
    fun fiberDecimals_withALeadingZeroAndComma_areKept() {
        show(barcode = "4006381333931")
        type("Spread", hasText("e.g. Homemade salad"))
        typeCalories("300")
        typeKeys("0,5", hasText("Fiber (g)"))
        save()
        assertEquals(0.5, saved?.fiber)
    }

    @Test
    fun entryLeftWithBack_isKeptWithTheCurrentTime() {
        var open by mutableStateOf(true)
        var opening by mutableStateOf(0)
        var time = LocalTime.of(8, 5)
        var savedTime: LocalTime? = null
        var savedMeal: String? = null
        composeRule.setContent {
            val holder = rememberSaveableStateHolder()
            if (open) {
                holder.SaveableStateProvider("manual:") {
                    ManualEntryDialog(
                        initialMealType = if (opening == 0) "breakfast" else "lunch",
                        initialTime = time,
                        opening = opening,
                        onDismiss = {},
                        onSave = { _, _, _, _, _, _, meal, _, _, _, _, at, _ ->
                            savedMeal = meal
                            savedTime = at
                        },
                    )
                }
            }
        }
        type("Spread", hasText("e.g. Homemade salad"))
        typeCalories("300")
        open = false
        composeRule.waitForIdle()

        time = LocalTime.of(13, 10)
        opening = 1
        open = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Spread").assertExists()
        save()
        assertEquals(LocalTime.of(13, 10), savedTime)
        assertEquals("lunch", savedMeal)
    }

    @Test
    fun calories_typedWithoutDone_canBeSaved() {
        show(barcode = null)
        type("Spread", hasText("e.g. Homemade salad"))
        openTyping("Calories")
        typeKeys("552")
        composeRule.onNodeWithText("Save").assertIsEnabled()
        save()
        assertEquals(552, saved?.calories)
    }

    @Test
    fun calories_typedThenCollapsed_areKept() {
        show(barcode = null)
        type("Spread", hasText("e.g. Homemade salad"))
        openTyping("Calories")
        typeKeys("552")
        composeRule.onNodeWithText("Calories").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("552 kcal").assertExists()
        save()
        assertEquals(552, saved?.calories)
    }

    @Test
    fun clearedCalories_cannotBeSaved() {
        show(barcode = null)
        type("Spread", hasText("e.g. Homemade salad"))
        val field = openTyping("Calories")
        typeKeys("552")
        type("", field)
        composeRule.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun proteinDecimals_typedKeyByKey_areKept() {
        show(barcode = null)
        type("Spread", hasText("e.g. Homemade salad"))
        typeCalories("300")
        composeRule.onNodeWithText("Calories").performScrollTo().performClick()
        composeRule.waitForIdle()
        openTyping("Protein (g)")
        typeKeys("12.5")
        composeRule.onNodeWithText("Protein (g)").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("12.5 g").assertExists()
        save()
        assertEquals(12.5, saved?.protein)
    }
}
