package app.chompass.services

import app.chompass.models.UserProfile
import app.chompass.services.ai.GoalCalculation
import app.chompass.services.ai.GoalCalculationProfile
import app.chompass.services.ai.GoalCalculationReport
import app.chompass.services.ai.ImpliedWithheldReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure empirical-gate semantics: the individual scale trend beats formula
 * disagreement, so only a below-floor implied maintenance or thin data
 * withhold the implied numbers ([GoalCalculationReport.impliedWithheld]);
 * `trendsDisagree` stays a display/diagnostic flag.
 */
class GoalRecalcReportTest {
    /** MSJ male 25y/178cm/76kg ≈ 1753 BMR → floor 1753. */
    private fun profile() = UserProfile(heightCm = 178.0, weightKg = 76.0)

    private fun forecast(
        weighIns: Int,
        spanDays: Int,
        foodDays: Int,
        loggedDayAvg: Int,
        observedWeekly: Double?,
        trendsDisagree: Boolean = false,
    ) = WeightForecast(
        avgDailyCalories = loggedDayAvg,
        tdee = 2568,
        dailyEnergyBalance = 0,
        predictedWeeklyChangeKg = 0.0,
        observedWeeklyChangeKg = observedWeekly,
        currentWeightKg = 76.0,
        predictedWeight30dKg = 76.0,
        predictedWeight60dKg = 76.0,
        predictedWeight90dKg = 76.0,
        daysToGoal = null,
        goalReachDate = null,
        hasEnoughData = weighIns >= 2 && foodDays >= 2,
        trendsDisagree = trendsDisagree,
        daysOfFoodData = foodDays,
        weightEntriesUsed = weighIns,
        weightSpanDays = spanDays,
        loggedDayAvgCalories = loggedDayAvg,
    )

    @Test
    fun disagreeingTrends_stillTrustTheIndividualTrend() {
        // 12/40/40 is usable; implied 3450 is above the floor; only the formula
        // disagrees — the individual trend wins.
        val f = forecast(12, 40, 40, loggedDayAvg = 2900, observedWeekly = -0.5, trendsDisagree = true)
        val signals = empiricalSignals(f, profile())
        assertTrue(signals.empiricalUsable)
        assertTrue(signals.trustEmpirical)
        assertFalse(signals.impliedBelowFloor)

        val report = buildGoalCalculationReport(profile(), f, null)
        assertTrue(report.trendsDisagree)
        assertNull("disagreement alone must not withhold", report.impliedWithheld)
        assertEquals(3450, report.impliedMaintenance)
    }

    @Test
    fun thinData_withholdsAsThin() {
        // Thin data, and the implied maintenance (2290 + 550) is above the floor,
        // so THIN is the only withholding reason.
        val f = forecast(2, 4, 2, 2290, -0.5)
        val signals = empiricalSignals(f, profile())
        assertFalse(signals.trustEmpirical)
        assertEquals(ImpliedWithheldReason.THIN, buildGoalCalculationReport(profile(), f, null).impliedWithheld)
    }

    @Test
    fun impliedBelowFloor_withholdsAsBelowFloor() {
        // 1200 kcal logged while gaining 1 kg/week → implied 1200 − 1100 = 100 < floor.
        val f = forecast(8, 30, 30, 1200, +1.0)
        val signals = empiricalSignals(f, profile())
        assertTrue(signals.impliedBelowFloor)
        assertFalse(signals.trustEmpirical)
        assertEquals(ImpliedWithheldReason.BELOW_FLOOR, buildGoalCalculationReport(profile(), f, null).impliedWithheld)
    }

    /** A model answer with its day-type row and report, as [calculateGoals] hands it to the guard. */
    private fun answer(calories: Int, clampedFrom: Int? = null) = GoalCalculation(
        calories = calories,
        protein = 136,
        carbs = 257,
        fat = 45,
        reason = "model reason",
        report = GoalCalculationReport(
            bmr = 1753, tdee = 2568, activityMultiplier = 1.4, calorieAdjustment = 0,
            formulaCalories = 2568, formulaProtein = 136, formulaCarbs = 257, formulaFat = 58,
            clampedFrom = clampedFrom,
        ),
        profiles = listOf(GoalCalculationProfile("rest", calories, 136, 257, 45)),
    )

    @Test
    fun smartGuard_thinLogsPullsIntoTheBand() {
        val pulled = smartThinLogsGuard(answer(1300), trustEmpirical = false, anchorCalories = 2500)
        assertEquals(2200, pulled.calories)
        assertEquals("macros stay the model's; Settings rebalances them", 136, pulled.protein)
        assertNull(pulled.reason)
        assertTrue(pulled.profiles.isEmpty())
        assertEquals(1300, pulled.report?.clampedFrom)
    }

    @Test
    fun smartGuard_keepsTheEarliestPreClampValue() {
        // CAL-SAFE already lifted the model's 1300 to the floor and recorded it.
        val pulled = smartThinLogsGuard(answer(1750, clampedFrom = 1300), trustEmpirical = false, anchorCalories = 2500)
        assertEquals(2200, pulled.calories)
        assertEquals(1300, pulled.report?.clampedFrom)
    }

    @Test
    fun smartGuard_insideTheBandLeavesTheAnswerAlone() {
        val inside = answer(2450)
        assertTrue(smartThinLogsGuard(inside, trustEmpirical = false, anchorCalories = 2500) === inside)
    }

    @Test
    fun smartGuard_trustedLogsKeepTheModelAnswer() {
        val trusted = answer(1300)
        assertTrue(smartThinLogsGuard(trusted, trustEmpirical = true, anchorCalories = 2500) === trusted)
    }
}
