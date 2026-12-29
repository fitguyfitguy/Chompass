package app.chompass.models

import app.chompass.parity.ParityFixtures
import app.chompass.services.KetoCarbRecommendationService
import app.chompass.services.WeightForecastMath
import app.chompass.services.trustEmpiricalLogs
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Golden vectors from `testdata/parity/formulas-expected.json` — shared with the PWA
 * `nofud-core` formula tests. Update the JSON (and docs/CALCULATION_METHODS.md) when
 * formulas change; both runners assert against the same table.
 */
@RunWith(Parameterized::class)
class CalculationGoldenScenariosTest(
    private val scenarioId: String,
    private val scenario: JSONObject,
) {
    @Test
    fun matchesSharedParityFixture() {
        if (scenario.optString("kind") == "rfm") {
            val input = scenario.getJSONObject("input")
            val expect = scenario.getJSONObject("expect")
            val gender = when (input.optString("sex", "male")) {
                "female" -> Gender.FEMALE
                "male" -> Gender.MALE
                else -> Gender.OTHER
            }
            val m = BodyMeasurement(waistCm = input.getDouble("waistCm"))
            val actual = m.relativeFatMassPercent(gender, input.getDouble("heightCm"))
            if (expect.isNull("percent")) {
                assertEquals(scenarioId, null, actual)
            } else {
                requireNotNull(actual) { scenarioId }
                assertEquals(scenarioId, expect.getDouble("percent"), actual, expect.optDouble("tol", 1e-9))
            }
            return
        }
        if (scenario.optString("kind") == "leeSmm") {
            val input = scenario.getJSONObject("input")
            val expect = scenario.getJSONObject("expect")
            val gender = when (input.optString("sex", "male")) {
                "female" -> Gender.FEMALE
                "male" -> Gender.MALE
                else -> Gender.OTHER
            }
            val m = BodyMeasurement(
                upperArmCm = if (input.isNull("upperArmCm")) null else input.getDouble("upperArmCm"),
                thighCm = if (input.isNull("thighCm")) null else input.getDouble("thighCm"),
                calfCm = if (input.isNull("calfCm")) null else input.getDouble("calfCm"),
            )
            val actual = m.estimatedSkeletalMuscleMassKg(
                gender = gender,
                ageYears = input.getInt("age"),
                heightCm = input.getDouble("heightCm"),
            )
            if (expect.isNull("kg")) {
                assertEquals(scenarioId, null, actual)
            } else {
                requireNotNull(actual) { scenarioId }
                assertEquals(scenarioId, expect.getDouble("kg"), actual, expect.optDouble("tol", 1e-9))
            }
            return
        }
        if (scenario.optString("kind") == "leeSmmBody") {
            val input = scenario.getJSONObject("input")
            val expect = scenario.getJSONObject("expect")
            val gender = when (input.optString("sex", "male")) {
                "female" -> Gender.FEMALE
                "male" -> Gender.MALE
                else -> Gender.OTHER
            }
            // Profile age is derived from the birthday, so pin the birthday to
            // whole years before today to reproduce the fixture's `age`.
            val birthday = LocalDate.now()
                .minusYears(input.getInt("age").toLong())
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
            val profile = UserProfile(
                gender = gender,
                birthday = birthday,
                heightCm = input.getDouble("heightCm"),
                weightKg = input.getDouble("weightKg"),
            )
            val actual = profile.estimatedSkeletalMuscleMassKg
            if (expect.isNull("kg")) {
                assertEquals(scenarioId, null, actual)
            } else {
                requireNotNull(actual) { scenarioId }
                assertEquals(scenarioId, expect.getDouble("kg"), actual, expect.optDouble("tol", 1e-9))
            }
            return
        }
        if (scenario.optString("kind") == "averageDailyIntake") {
            val input = scenario.getJSONObject("input")
            val expect = scenario.getJSONObject("expect")
            val intake = WeightForecastMath.averageDailyIntake(
                totalCalories = input.getInt("totalCalories"),
                loggedDays = input.getInt("loggedDays"),
                calendarDaysInWindow = input.getInt("calendarDaysInWindow"),
            )
            assertEquals(scenarioId, expect.getInt("avgDailyCalories"), intake.avgDailyCalories)
            assertEquals(scenarioId, expect.getBoolean("usesCalendarDayAverage"), intake.usesCalendarDayAverage)
            return
        }

        if (scenario.optString("kind") == "thinLogsBand") {
            val input = scenario.getJSONObject("input")
            assertEquals(
                scenarioId,
                scenario.getJSONObject("expect").getInt("calories"),
                CalorieSafety.thinLogsBandCalories(input.getInt("modelCalories"), input.getInt("anchorCalories")),
            )
            return
        }
        if (scenario.optString("kind") == "empiricalGate") {
            val input = scenario.getJSONObject("input")
            assertEquals(
                scenarioId,
                scenario.getJSONObject("expect").getBoolean("trustEmpirical"),
                trustEmpiricalLogs(
                    weighIns = input.getInt("weightEntriesUsed"),
                    spanDays = input.getInt("weightSpanDays"),
                    foodDays = input.getInt("daysOfFoodData"),
                    loggedDayAvg = input.getInt("loggedDayAvgCalories"),
                    calendarAvg = input.getInt("avgDailyCalories"),
                    observedWeeklyChangeKg = if (input.isNull("observedWeeklyChangeKg")) null else input.getDouble("observedWeeklyChangeKg"),
                    safetyFloor = CalorieSafety.floorKcal(input.getDouble("bmr")),
                ),
            )
            return
        }
        val profile = profileFrom(scenario.getJSONObject("profile"))
        val expect = scenario.getJSONObject("expect")

        if (expect.has("bmr")) {
            assertEquals(scenarioId, expect.getDouble("bmr"), profile.bmr, expect.optDouble("bmrTol", 0.5))
        }
        if (expect.has("tdee")) {
            assertEquals(scenarioId, expect.getDouble("tdee"), profile.tdee, expect.optDouble("tdeeTol", 0.5))
        }
        if (expect.has("calorieAdjustment")) {
            assertEquals(scenarioId, expect.getInt("calorieAdjustment"), profile.calorieAdjustment)
        }
        if (expect.has("dailyCalories")) {
            assertEquals(scenarioId, expect.getInt("dailyCalories"), profile.dailyCalories)
        }
        if (expect.has("estimatedDailyActiveCalories")) {
            assertEquals(scenarioId, expect.getInt("estimatedDailyActiveCalories"), profile.estimatedDailyActiveCalories)
        }
        if (expect.has("sedentaryCalorieBudget")) {
            assertEquals(scenarioId, expect.getInt("sedentaryCalorieBudget"), profile.sedentaryCalorieBudget())
        }
        if (expect.has("proteinGoal")) {
            assertEquals(scenarioId, expect.getInt("proteinGoal"), profile.proteinGoal)
        }
        if (expect.has("fatGoal")) {
            assertEquals(scenarioId, expect.getInt("fatGoal"), profile.fatGoal)
        }
        if (expect.has("carbsGoal")) {
            assertEquals(scenarioId, expect.getInt("carbsGoal"), KetoCarbRecommendationService.recommendNetCarbs(profile))
            assertEquals(scenarioId, expect.getInt("carbsGoal"), profile.carbsGoal)
        }
        if (expect.has("fatGoalMin")) {
            assertTrue("$scenarioId fatGoal>=${expect.getInt("fatGoalMin")}", profile.fatGoal >= expect.getInt("fatGoalMin"))
        }
        if (expect.has("targets")) {
            val targets = expect.getJSONObject("targets")
            assertEquals("$scenarioId calories", targets.getInt("calories"), profile.effectiveCalories)
            assertEquals("$scenarioId protein", targets.getInt("proteinG"), profile.effectiveProtein)
            assertEquals("$scenarioId carbs", targets.getInt("carbsG"), profile.effectiveCarbs)
            assertEquals("$scenarioId fat", targets.getInt("fatG"), profile.effectiveFat)
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun data(): List<Array<Any>> {
            val root = ParityFixtures.readJson("formulas-expected.json")
            val scenarios = root.getJSONArray("scenarios")
            return (0 until scenarios.length()).map { i ->
                val s = scenarios.getJSONObject(i)
                arrayOf(s.getString("id"), s)
            }
        }

        private fun atAge(years: Int) =
            LocalDate.now().minusYears(years.toLong()).atStartOfDay(ZoneId.systemDefault()).toInstant()

        private fun activityLevel(raw: String): ActivityLevel = when (raw) {
            "sedentary" -> ActivityLevel.SEDENTARY
            "light" -> ActivityLevel.LIGHT
            "moderate" -> ActivityLevel.MODERATE
            "active" -> ActivityLevel.ACTIVE
            "very_active", "veryActive" -> ActivityLevel.VERY_ACTIVE
            "extra_active", "extraActive" -> ActivityLevel.EXTRA_ACTIVE
            else -> error("Unknown activityLevel: $raw")
        }

        private fun profileFrom(p: JSONObject): UserProfile {
            val sex = p.optString("sex", "male")
            val gender = when (sex) {
                "male" -> Gender.MALE
                "female" -> Gender.FEMALE
                else -> Gender.OTHER
            }
            val goal = when (p.getString("goal")) {
                "lose" -> WeightGoal.LOSE
                "gain" -> WeightGoal.GAIN
                else -> WeightGoal.MAINTAIN
            }
            val keto = p.optBoolean("ketoMode", false)
            return UserProfile(
                gender = gender,
                birthday = atAge(p.getInt("age")),
                heightCm = p.optDouble("heightCm", 170.0),
                weightKg = p.getDouble("weightKg"),
                bodyFatPercentage = if (p.isNull("bodyFatPercentage")) null else p.getDouble("bodyFatPercentage"),
                bodyFatUpdatedAt = if (p.isNull("bodyFatUpdatedAt")) null else Instant.parse(p.getString("bodyFatUpdatedAt")),
                activityLevel = activityLevel(p.getString("activityLevel")),
                goal = goal,
                weeklyChangeKg = if (p.isNull("weeklyChangeKg")) null else p.getDouble("weeklyChangeKg"),
                dietMode = if (keto) DietMode.KETO else DietMode.STANDARD,
                measuredLeanMassKg = if (p.isNull("measuredLeanMassKg")) null else p.getDouble("measuredLeanMassKg"),
                leanMassUpdatedAt = if (p.isNull("leanMassUpdatedAt")) null else Instant.parse(p.getString("leanMassUpdatedAt")),
                customCalories = optInt(p, "customCalories"),
                customProtein = optInt(p, "customProtein"),
                customCarbs = optInt(p, "customCarbs"),
                customFat = optInt(p, "customFat"),
                proteinTargetMode = when (p.optString("proteinTargetMode", "gramsPerDay")) {
                    "gPerKgTotal" -> ProteinTargetMode.G_PER_KG_TOTAL
                    "gPerKgLbm" -> ProteinTargetMode.G_PER_KG_LBM
                    else -> ProteinTargetMode.GRAMS_PER_DAY
                },
                proteinGramsPerKg = if (p.isNull("proteinGramsPerKg")) null else p.getDouble("proteinGramsPerKg"),
            )
        }

        private fun optInt(p: JSONObject, key: String): Int? = if (p.isNull(key)) null else p.getInt(key)
    }
}
