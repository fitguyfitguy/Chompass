package app.chompass.models

import app.chompass.parity.ParityFixtures
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.roundToInt

/** Codeberg #236. Shared cases with the PWA `entry-form-constituents` test. */
class LabelEntryTest {
    @Test
    fun sharedFixture_casesMatchPwa() {
        val fixture = ParityFixtures.readJson("label-entry.json")
        val label = fixture.getJSONObject("per_100g")
        val units = LabelEntry.withWeights(
            emptyList(),
            fixture.getDouble("serving_weight_g"),
            fixture.getDouble("package_weight_g"),
        )
        val cases = fixture.getJSONArray("cases")
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            val unit = case.getString("unit")
            val grams = case.getDouble("quantity") * ServingUnitOption.optionMatching(unit, units).gramsPerUnit
            val scale = LabelEntry.scale(per100g = true, grams = grams)
            assertEquals(unit, case.getDouble("grams"), grams, 1e-9)
            assertEquals(unit, case.getInt("calories"), (label.getInt("calories") * scale).roundToInt())
            assertEquals(unit, case.getDouble("protein_g"), label.getDouble("protein_g") * scale, 1e-9)
            assertEquals(unit, case.getDouble("sugar_g"), label.getDouble("sugar_g") * scale, 1e-9)
        }
    }

    @Test
    fun amountEaten_isNotScaled() {
        assertEquals(1.0, LabelEntry.scale(per100g = false, grams = 12.5), 0.0)
    }

    @Test
    fun weights_replaceTheirOwnUnitAndKeepOthers() {
        val old = listOf(ServingUnitOption("serving", 30.0), ServingUnitOption("slice", 25.0))
        assertEquals(
            listOf("serving" to 12.5, "slice" to 25.0),
            LabelEntry.withWeights(old, 12.5, null).map { it.id to it.gramsPerUnit },
        )
        assertEquals(old, LabelEntry.withWeights(old, null, 0.0))
    }
}
