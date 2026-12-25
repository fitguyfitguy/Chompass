// @ts-check
/**
 * Verbatim port of the deterministic formula register in
 * docs/CALCULATION_METHODS.md. Do not re-derive these from a generic
 * nutrition reference — several constants are deliberately non-obvious
 * (PAL "moderate" = 1.465, not 1.55; KCAL_PER_KG_BODY_MASS = 7700, not 7000)
 * and are called out as such in the source doc.
 *
 * If Android's formula register changes, this file must be manually
 * mirrored — there is no shared source of truth between the Kotlin and
 * JS implementations. See docs/CALCULATION_METHODS.md's
 * "Calculation change checklist" before touching either side.
 */

/** @typedef {import('./models.js').UserProfile} UserProfile */

export const KCAL_PER_KG_BODY_MASS = 7700;

/**
 * Body-fat readings older than this many days no longer feed Katch-McArdle;
 * bmr() falls back to Mifflin-St Jeor. Undated (legacy) readings count as fresh.
 * @type {number}
 */
export const BODY_FAT_RECENCY_DAYS = 90;

/**
 * Measured lean-mass readings older than this many days no longer feed
 * Katch-McArdle; bmr() falls back to the body-fat path, then Mifflin-St Jeor.
 * Undated readings count as fresh (same convention as body fat).
 * @type {number}
 */
export const LEAN_MASS_RECENCY_DAYS = 90;

/** Plausible lean-mass window in kg — mirrors NutritionConstants. */
export const LEAN_MASS_MIN_KG = 20;
export const LEAN_MASS_MAX_KG = 250;

/** @type {Record<import('./models.js').ActivityLevel, number>} */
export const PAL_MULTIPLIERS = {
  sedentary: 1.2,
  light: 1.375,
  moderate: 1.465,
  active: 1.55,
  very_active: 1.725,
  extra_active: 1.9,
};

/** @type {Record<import('./models.js').ActivityLevel, number>} */
export const PROTEIN_G_PER_KG = {
  sedentary: 0.8,
  light: 1.2,
  moderate: 1.6,
  active: 1.8,
  very_active: 2.0,
  extra_active: 2.2,
};

const DEFAULT_WEEKLY_CHANGE_KG = 0.5;

/** CAL-SAFE: never auto-set below BMR or 1200 kcal. */
export const CALORIE_ABSOLUTE_FLOOR_KCAL = 1200;
export const CALORIE_PARSER_CEILING_KCAL = 6000;
const AUTO_TDEE_CEILING_MULT = 1.5;

/**
 * BMR-MSJ: Mifflin-St Jeor. Used when bodyFatPercentage is not set.
 * @param {UserProfile} profile
 */
export function bmrMifflinStJeor(profile) {
  const base = 10 * profile.weightKg + 6.25 * profile.heightCm - 5 * profile.age;
  if (profile.sex === "male") return base + 5;
  return base - 161; // female and other share the same term
}

/**
 * BMR-KM: Katch-McArdle. Used when bodyFatPercentage (fraction 0-1) is set.
 * goalBodyFatPercentage is display-only and never used here.
 * @param {UserProfile} profile
 */
export function bmrKatchMcArdle(profile) {
  const bodyFat = profile.bodyFatPercentage ?? 0;
  const lbmKg = profile.weightKg * (1 - bodyFat);
  return 370 + 21.6 * lbmKg;
}

/** Known accuracy (pp) and freshness (days) per method — Android BodyFatMethod.
 *  accuracyPoints = validity (stated to the AI prompt); repeatabilityPoints =
 *  day-to-day noise (scales the Android-side spike guard). */
export const BODY_FAT_METHODS = {
  dexa: { accuracyPoints: 1.5, repeatabilityPoints: 1.0, recencyDays: 365 },
  bia8: { accuracyPoints: 3.2, repeatabilityPoints: 2.0, recencyDays: 90 },
  bia4: { accuracyPoints: 5, repeatabilityPoints: 3.0, recencyDays: 90 },
  tape: { accuracyPoints: 3.5, repeatabilityPoints: 2.5, recencyDays: 90 },
};

/**
 * Trust width for body-fat readings, in percentage points: the user's custom
 * override, else the method's known accuracy, else the historical ±5 pp guard.
 * @param {UserProfile} profile
 */
export function effectiveBodyFatAccuracyPoints(profile) {
  if (profile.bodyFatAccuracyPoints != null) return profile.bodyFatAccuracyPoints;
  const method = profile.bodyFatMethod != null ? BODY_FAT_METHODS[profile.bodyFatMethod] : null;
  return method != null ? method.accuracyPoints : 5;
}

/**
 * Day-to-day noise of the reading source (Android spike-guard width): the same
 * override, else the method's repeatability, else the historical ±5 pp.
 * @param {UserProfile} profile
 */
export function effectiveBodyFatRepeatabilityPoints(profile) {
  if (profile.bodyFatAccuracyPoints != null) return profile.bodyFatAccuracyPoints;
  const method = profile.bodyFatMethod != null ? BODY_FAT_METHODS[profile.bodyFatMethod] : null;
  return method != null ? method.repeatabilityPoints : 5;
}

/** Freshness window in days: the method's, else the legacy 90. */
export function bodyFatRecencyDays(profile) {
  const method = profile.bodyFatMethod != null ? BODY_FAT_METHODS[profile.bodyFatMethod] : null;
  return method != null ? method.recencyDays : BODY_FAT_RECENCY_DAYS;
}

/**
 * True when the body-fat reading is dated and older than its freshness window
 * (method-driven; Android UserProfile.isBodyFatStale). Null/undefined = legacy
 * reading = fresh.
 * @param {UserProfile} profile
 * @param {Date} [now]
 * @returns {boolean}
 */
export function bodyFatStale(profile, now = new Date()) {
  if (profile.bodyFatUpdatedAt == null) return false;
  const ageDays = (now.getTime() - Date.parse(profile.bodyFatUpdatedAt)) / 86_400_000;
  return ageDays > bodyFatRecencyDays(profile);
}

/**
 * True when the lean-mass reading is dated and older than
 * LEAN_MASS_RECENCY_DAYS. Null/undefined = undated = fresh.
 * @param {UserProfile} profile
 * @param {Date} [now]
 * @returns {boolean}
 */
export function leanMassStale(profile, now = new Date()) {
  if (profile.leanMassUpdatedAt == null) return false;
  const ageDays = (now.getTime() - Date.parse(profile.leanMassUpdatedAt)) / 86_400_000;
  return ageDays > LEAN_MASS_RECENCY_DAYS;
}

/**
 * Fresh, plausible measured lean mass (kg) or null. Mirrors
 * UserProfile.validMeasuredLeanMassKg.
 * @param {UserProfile} profile
 * @param {Date} [now]
 * @returns {number|null}
 */
export function validMeasuredLeanMassKg(profile, now = new Date()) {
  const lean = profile.measuredLeanMassKg;
  if (lean == null) return null;
  const value = Number(lean);
  if (!Number.isFinite(value) || value < LEAN_MASS_MIN_KG || value > LEAN_MASS_MAX_KG) return null;
  return leanMassStale(profile, now) ? null : value;
}

/**
 * True when BMR runs Katch-McArdle on a MEASURED lean mass. Rides the same
 * useBodyFatInBMR toggle as the body-fat path.
 * @param {UserProfile} profile
 * @param {Date} [now]
 */
export function usesMeasuredLeanMassForBMR(profile, now = new Date()) {
  return validMeasuredLeanMassKg(profile, now) != null && profile.useBodyFatInBMR !== false;
}

/**
 * Lean mass for the protein cap and g/kg-LBM basis: a fresh measured reading
 * wins over the body-fat-derived estimate (UserProfile.leanMassForMacrosKg).
 * @param {UserProfile} profile
 * @param {Date} [now]
 * @returns {number|null}
 */
export function leanMassForMacrosKg(profile, now = new Date()) {
  const measured = validMeasuredLeanMassKg(profile, now);
  if (measured != null) return measured;
  const frac = leanMassFraction(profile);
  return frac != null ? profile.weightKg * frac : null;
}

/**
 * BMR dispatcher: Katch-McArdle on a fresh measured lean mass, then
 * Katch-McArdle on body-fat-derived lean mass (when set, opted in, and fresh),
 * then Mifflin-St Jeor.
 * @param {UserProfile} profile
 * @param {Date} [now]
 */
export function bmr(profile, now = new Date()) {
  const measured = validMeasuredLeanMassKg(profile, now);
  if (measured != null && profile.useBodyFatInBMR !== false) {
    return 370 + 21.6 * measured;
  }
  const useKatch =
    profile.bodyFatPercentage != null &&
    profile.useBodyFatInBMR !== false &&
    !bodyFatStale(profile, now);
  return useKatch ? bmrKatchMcArdle(profile) : bmrMifflinStJeor(profile);
}

/** TDEE: BMR × activity multiplier. @param {UserProfile} profile */
export function tdee(profile) {
  return bmr(profile) * PAL_MULTIPLIERS[profile.activityLevel];
}

/**
 * ACT-EST: estimated daily active burn, and the sedentary budget derived
 * from it (used by the home calorie gauge's Add Active / Dual modes).
 * @param {UserProfile} profile
 * @param {number} effectiveCalories
 */
export function estimatedDailyActiveCalories(profile, effectiveCalories) {
  const estimatedDailyActive = Math.round(tdee(profile) - bmr(profile));
  return {
    estimatedDailyActive,
    sedentaryBudget: effectiveCalories - estimatedDailyActive,
  };
}

/**
 * profile.weeklyChangeKg is an unsigned magnitude (defaults to 0.5 kg/week
 * when unset); the sign is derived from `goal` at calculation time, not
 * stored on the profile (UserProfile.kt dailyCalorieAdjustment).
 * @param {UserProfile} profile
 */
function signedWeeklyChangeKg(profile) {
  const magnitude = profile.weeklyChangeKg ?? DEFAULT_WEEKLY_CHANGE_KG;
  if (profile.goal === "lose") return -magnitude;
  if (profile.goal === "gain") return magnitude;
  return 0;
}

/**
 * CAL-ADJ: signed daily calorie adjustment for the profile's goal pace.
 * Raw (unclamped). Mirrors Kotlin Int truncation.
 * @param {UserProfile} profile
 */
export function calorieAdjustment(profile) {
  return Math.trunc((signedWeeklyChangeKg(profile) * KCAL_PER_KG_BODY_MASS) / 7);
}

/** @param {UserProfile} profile */
export function safetyFloorKcal(profile) {
  return Math.max(Math.round(bmr(profile)), CALORIE_ABSOLUTE_FLOOR_KCAL);
}

/** @param {UserProfile} profile @param {number} floor */
export function safetyCeilingKcal(profile, floor) {
  // CAL-SAFE ceiling: the 1.5×TDEE proportional cap bounded by the 6000 parser
  // ceiling (only a TDEE above 4000 reaches 6000); the outer floor max keeps
  // coerceIn(floor, ceiling) valid when BMR exceeds 6000. Mirrors CalorieSafety.
  return Math.max(floor, Math.min(CALORIE_PARSER_CEILING_KCAL, Math.max(floor, Math.round(tdee(profile) * AUTO_TDEE_CEILING_MULT))));
}

/**
 * CAL-SAFE clamp for auto-set targets (formula / Recalculate / Adaptive).
 * @param {number} raw
 * @param {UserProfile} profile
 */
export function clampAutoCalories(raw, profile) {
  const floor = safetyFloorKcal(profile);
  const ceiling = safetyCeilingKcal(profile, floor);
  return Math.min(ceiling, Math.max(floor, Math.trunc(raw)));
}

/** AI-RECALC empirical-gate minimums; mirror the ones in Android GoalRecalcReport.kt. */
const EMPIRICAL_MIN_WEIGH_INS = 4;
const EMPIRICAL_MIN_SPAN_DAYS = 14;
const EMPIRICAL_MIN_FOOD_DAYS = 4;

/** AI-RECALC thin-logs band: with logs too thin to trust, an AI calorie target stays within
 *  this share of the app's own target. Mirrors Kotlin CalorieSafety.THIN_LOGS_BAND. */
export const THIN_LOGS_BAND = 0.12;

/**
 * AI-RECALC thin-logs band. Mirrors Kotlin CalorieSafety.thinLogsBandCalories; pinned by
 * the `thinLogsBand` goldens in testdata/parity/formulas-expected.json.
 * @param {number} modelCalories
 * @param {number} anchorCalories
 */
export function thinLogsBandCalories(modelCalories, anchorCalories) {
  const margin = Math.round(anchorCalories * THIN_LOGS_BAND);
  return Math.min(anchorCalories + margin, Math.max(anchorCalories - margin, modelCalories));
}

/**
 * Can the model's own maintenance judgment stand? Mirrors Kotlin `trustEmpiricalLogs`
 * (GoalRecalcReport.kt); pinned by the `empiricalGate` goldens. Thin logs, or an implied
 * maintenance below the CAL-SAFE floor, say no.
 * @param {ReturnType<import('./forecast.js').computeWeightForecast>|null|undefined} forecast absent when there is no forecast yet
 * @param {number} safetyFloor CAL-SAFE floor in kcal
 * @returns {boolean}
 */
export function trustEmpiricalLogs(forecast, safetyFloor) {
  const usable =
    (forecast?.weightEntriesUsed ?? 0) >= EMPIRICAL_MIN_WEIGH_INS &&
    (forecast?.weightSpanDays ?? 0) >= EMPIRICAL_MIN_SPAN_DAYS &&
    (forecast?.daysOfFoodData ?? 0) >= EMPIRICAL_MIN_FOOD_DAYS;
  if (!usable) return false;
  const observed = forecast?.observedWeeklyChangeKg ?? null;
  if (observed == null) return true;
  const loggedDayAvg = forecast?.loggedDayAvgCalories ?? null;
  const loggedAvg = loggedDayAvg != null && loggedDayAvg > 0 ? loggedDayAvg : (forecast?.avgDailyCalories ?? 0);
  return loggedAvg - Math.trunc((observed * KCAL_PER_KG_BODY_MASS) / 7) >= safetyFloor;
}

/**
 * CAL-ADJ + CAL-SAFE: daily calorie target.
 * Custom pins are returned as-is (manual override). Formula path is clamped.
 * Mirrors Kotlin: tdee and adjustment truncated, then CalorieSafety.clampAuto.
 * @param {UserProfile} profile
 */
export function dailyCalories(profile) {
  if (profile.customCalories != null) return Math.trunc(profile.customCalories);
  const raw = Math.trunc(tdee(profile)) + calorieAdjustment(profile);
  return clampAutoCalories(raw, profile);
}

/**
 * Lean-mass fraction used as the protein calculation basis when a VALID body
 * fat % (3–65%, NutritionConstants.BODY_FAT_MIN/MAX_FRACTION) is known; null
 * otherwise (UserProfile.kt validBodyFatFraction). A percent-vs-fraction typo
 * like 28.0 must not become a 99% lean fraction.
 * @param {UserProfile} profile
 */
function leanMassFraction(profile) {
  if (profile.bodyFatPercentage == null) return null;
  const bf = Number(profile.bodyFatPercentage);
  if (!Number.isFinite(bf) || bf < 0.03 || bf > 0.65) return null;
  return 1 - bf;
}

/**
 * MACRO-P: protein target (g/day), mirroring UserProfile.kt standardProteinGoal:
 * the activity rate (+0.2 cutting) on full bodyweight, capped at 2.2 g/kg lean
 * mass (2.4 while losing) when a lean-mass basis exists (fresh measured reading
 * first, then a valid body-fat reading).
 * @param {UserProfile} profile
 */
export function proteinGoal(profile) {
  const cuttingBoost = profile.goal === "lose" ? 0.2 : 0;
  const perKg = PROTEIN_G_PER_KG[profile.activityLevel] + cuttingBoost;
  const total = perKg * profile.weightKg;
  const lbm = leanMassForMacrosKg(profile);
  const standard = lbm != null
    ? Math.trunc(Math.min(total, (profile.goal === "lose" ? 2.4 : 2.2) * lbm))
    : Math.trunc(total);

  if (!profile.ketoMode) return standard;
  const basisWeight = lbm != null ? lbm : profile.weightKg;
  const ketoFloor = Math.max(Math.trunc(1.6 * basisWeight), 60);
  return Math.max(standard, ketoFloor);
}

/**
 * SMM-LEE: skeletal muscle mass estimate (Lee et al. 2000, AJCN 72:796-803, the
 * limb-circumference model). Mirrors BodyMeasurement.estimatedSkeletalMuscleMassKg.
 *
 *   SM = Ht(m) × (0.00744·arm² + 0.00088·thigh² + 0.00441·calf²)
 *        + 2.4·sex − 0.048·age + 7.8
 *
 * Height in METRES (the published coefficients need that scale), girths in cm.
 * Skinfold correction is skipped (bias < 0.1 kg against a ~2.9 kg SEE); `race` is
 * 0; sex "other" uses the female coefficient. Display-only — never feeds BMR or
 * macros.
 * @param {{upperArmCm?: number|null, thighCm?: number|null, calfCm?: number|null, sex?: string, age?: number|null, heightCm?: number|null}} input
 * @returns {number|null} null when a site is missing or the result is implausible
 */
export function estimatedSkeletalMuscleMassKg(input) {
  const { upperArmCm, thighCm, calfCm, sex, age, heightCm } = input ?? {};
  for (const v of [upperArmCm, thighCm, calfCm, age, heightCm]) {
    if (v == null || !Number.isFinite(Number(v))) return null;
  }
  if (upperArmCm <= 0 || thighCm <= 0 || calfCm <= 0 || heightCm <= 0 || age < 0) return null;
  const sexTerm = sex === "male" ? 1 : 0;
  const kg = (heightCm / 100) * (0.00744 * upperArmCm ** 2 + 0.00088 * thighCm ** 2 + 0.00441 * calfCm ** 2) +
    2.4 * sexTerm - 0.048 * age + 7.8;
  if (!Number.isFinite(kg) || kg < 10 || kg > 80) return null;
  return kg;
}

/**
 * SMM-LEE-BODY: skeletal muscle mass estimate from body weight — Lee et al. 2000
 * model 2 (AJCN 72:796-803). Mirrors UserProfile.estimatedSkeletalMuscleMassKg.
 *
 *   SM = 0.244·weight(kg) + 7.80·height(m) + 6.6·sex − 0.098·age − 3.3
 *
 * R² 0.86, SEE 2.8 kg. Needs no tape girths, so a scale-only user still gets a
 * muscle trend; `estimatedSkeletalMuscleMassKg` is the girth model (SEE 2.2 kg).
 * Height in METRES, `race` is 0, sex "other" uses the female coefficient.
 * Display-only — never feeds BMR or macros.
 * @param {{weightKg?: number|null, heightCm?: number|null, age?: number|null, sex?: string}} input
 * @returns {number|null} null when an input is unusable or the result is implausible
 */
export function estimatedSkeletalMuscleMassKgFromBody(input) {
  const { weightKg, heightCm, age, sex } = input ?? {};
  for (const v of [weightKg, heightCm, age]) {
    if (v == null || !Number.isFinite(Number(v))) return null;
  }
  if (weightKg <= 0 || heightCm <= 0 || age < 0) return null;
  const sexTerm = sex === "male" ? 1 : 0;
  const kg = 0.244 * weightKg + 7.8 * (heightCm / 100) + 6.6 * sexTerm - 0.098 * age - 3.3;
  if (!Number.isFinite(kg) || kg < 10 || kg > 80) return null;
  return kg;
}

/**
 * MACRO-F standard fat target (g/day): at least max(0.6 g/kg bodyweight,
 * 20% of calories) (UserProfile.kt standardFatGoal).
 * @param {UserProfile} profile
 * @param {number} [calories] daily calorie target; defaults to the formula target
 */
export function fatGoalStandard(profile, calories = dailyCalories(profile)) {
  return Math.max(Math.trunc(0.6 * profile.weightKg), Math.round((0.2 * calories) / 9));
}

/**
 * Macro-balance fat floor (UserProfile.macroBalanceFatFloor): max(0.6 g/kg,
 * 20% of calories), or max(0.6 g/kg, 45 g) in keto — the 20% leg would push
 * keto carbs up, not fat. Passed into rebalanceGoalMacros as `fatFloorG`.
 * @param {UserProfile} profile
 * @param {number} calories the calorie target being balanced
 */
export function fatFloorGrams(profile, calories) {
  return profile.ketoMode
    ? Math.max(Math.trunc(0.6 * profile.weightKg), 45)
    : Math.max(Math.trunc(0.6 * profile.weightKg), Math.round((0.2 * calories) / 9));
}

/**
 * MACRO-C carb target (g/day), standard mode.
 * (dailyCalories - protein*4 - fat*9) / 4, integer-divided (Kotlin Int/Int
 * truncates toward zero), floored at 0.
 * @param {number} calories
 * @param {number} proteinG
 * @param {number} fatG
 */
export function carbGoalStandard(calories, proteinG, fatG) {
  return Math.max(0, Math.trunc((calories - proteinG * 4 - fatG * 9) / 4));
}

/**
 * MACRO-F keto fat target: fills calories remaining after carbs (fixed
 * input, not adjusted) and protein, floored at max(standardFat, 45g).
 * Protein yields (is capped down) to preserve the fat floor when calories
 * are tight, matching UserProfile.kt's `fatGoal` KETO branch exactly.
 * @param {UserProfile} profile
 * @param {number} calories
 * @param {number} proteinG   pre-computed proteinGoal(profile)
 * @param {number} carbsG     pre-computed ketoNetCarbGoal(profile)
 */
export function fatGoalKeto(profile, calories, proteinG, carbsG) {
  const minFat = Math.max(fatGoalStandard(profile, calories), 45);
  const caloriesAfterCarbs = Math.max(0, calories - carbsG * 4);
  const maxProteinForFloorRaw = Math.trunc((caloriesAfterCarbs - minFat * 9) / 4);
  const maxProteinForFloor = Math.max(0, maxProteinForFloorRaw);
  const adjustedProtein = Math.min(proteinG, maxProteinForFloor > 0 ? maxProteinForFloor : proteinG);
  const remainingAfterProtein = Math.max(0, caloriesAfterCarbs - adjustedProtein * 4);
  return Math.max(minFat, Math.trunc(remainingAfterProtein / 9));
}

/**
 * KETO-C: net carb heuristic (g/day), clamped 20-50g.
 * @param {UserProfile} profile
 */
export function ketoNetCarbGoal(profile) {
  const baseline = { lose: 25, maintain: 30, gain: 40 }[profile.goal];

  /** @type {Record<import('./models.js').ActivityLevel, number>} */
  const activityOffset = {
    sedentary: -2,
    light: 0,
    moderate: 2,
    active: 4,
    very_active: 6,
    extra_active: 8,
  };

  let value = baseline + activityOffset[profile.activityLevel];

  const magnitude = profile.weeklyChangeKg ?? DEFAULT_WEEKLY_CHANGE_KG;
  if (profile.goal === "lose" && magnitude >= 0.75) value -= 5;

  // Only a valid (3–65%) reading counts — a 28.0 typo must not trigger it.
  const validBodyFat =
    profile.bodyFatPercentage != null &&
    Number.isFinite(profile.bodyFatPercentage) &&
    profile.bodyFatPercentage >= 0.03 &&
    profile.bodyFatPercentage <= 0.65;
  if ((validBodyFat ? profile.bodyFatPercentage : 0) >= 0.3) value -= 3;

  return Math.trunc(Math.min(50, Math.max(20, value)));
}

/**
 * Body-mass basis for a g/kg protein pin (Android UserProfile.proteinTargetBasisKg).
 * @param {UserProfile} profile
 */
export function proteinTargetBasisKg(profile) {
  const mode = profile.proteinTargetMode || "gramsPerDay";
  const leanFrac = leanMassFraction(profile);
  if (mode === "gPerKgLbm" && leanFrac != null) {
    return Math.max(0.1, profile.weightKg * leanFrac);
  }
  return Math.max(0.1, profile.weightKg);
}

/**
 * Effective protein g/day including custom pin / g/kg rate (Android effectiveProtein).
 * @param {UserProfile} profile
 */
export function effectiveProteinG(profile) {
  const mode = profile.proteinTargetMode || "gramsPerDay";
  if ((mode === "gPerKgTotal" || mode === "gPerKgLbm") && profile.proteinGramsPerKg != null) {
    return Math.trunc(Number(profile.proteinGramsPerKg) * proteinTargetBasisKg(profile));
  }
  if (profile.customProtein != null) return Math.trunc(profile.customProtein);
  return proteinGoal(profile);
}

/**
 * Full macro/calorie target bundle for a profile, matching the app's
 * standard vs keto branching (UserProfile.kt dailyCalories/proteinGoal/
 * fatGoal/carbsGoal).
 * @param {UserProfile} profile
 * @returns {{calories: number, proteinG: number, fatG: number, carbsG: number}}
 */
export function dailyTargets(profile) {
  const calories = dailyCalories(profile);
  const proteinG = effectiveProteinG(profile);

  if (profile.ketoMode) {
    const carbsG =
      profile.customCarbs != null ? Math.trunc(profile.customCarbs) : ketoNetCarbGoal(profile);
    const fatG =
      profile.customFat != null
        ? Math.trunc(profile.customFat)
        : fatGoalKeto(profile, calories, proteinG, carbsG);
    return { calories, proteinG, fatG, carbsG };
  }

  const fatG = profile.customFat != null ? Math.trunc(profile.customFat) : fatGoalStandard(profile, calories);
  const carbsG =
    profile.customCarbs != null
      ? Math.trunc(profile.customCarbs)
      : carbGoalStandard(calories, proteinG, fatG);
  return { calories, proteinG, fatG, carbsG };
}

/**
 * USNAVY: US Navy body fat % (metric coefficients). Returns null when the
 * result falls outside [2, 65]% or the log domain is invalid (matches the
 * Android rejection rule).
 * @param {{sex: import('./models.js').Sex, waistCm: number, neckCm: number, heightCm: number, hipsCm?: number}} m
 */
export function usNavyBodyFatPercent(m) {
  const log10 = Math.log10;
  let denom;
  if (m.sex === "female") {
    const waistPlusHipsMinusNeck = m.waistCm + (m.hipsCm ?? 0) - m.neckCm;
    if (waistPlusHipsMinusNeck <= 0) return null;
    denom = 1.29579 - 0.35004 * log10(waistPlusHipsMinusNeck) + 0.221 * log10(m.heightCm);
  } else {
    const waistMinusNeck = m.waistCm - m.neckCm;
    if (waistMinusNeck <= 0) return null;
    denom = 1.0324 - 0.19077 * log10(waistMinusNeck) + 0.15456 * log10(m.heightCm);
  }
  if (!Number.isFinite(denom) || denom === 0) return null;
  const percent = 495 / denom - 450;
  if (percent < 2 || percent > 65) return null;
  return percent;
}

/**
 * RFM: Relative fat mass % (Woolcott & Bergman 2018). Same units for height and
 * waist (cm). sex 0 male / 1 female; non-female (including other) uses male.
 * Returns null when inputs are missing or the result is outside [2, 65]%.
 * @param {{sex: import('./models.js').Sex, heightCm: number, waistCm: number}} m
 */
export function relativeFatMassPercent(m) {
  const heightCm = m.heightCm;
  const waistCm = m.waistCm;
  if (!(heightCm > 0) || !(waistCm > 0)) return null;
  const sexTerm = m.sex === "female" ? 1 : 0;
  const percent = 64 - 20 * (heightCm / waistCm) + 12 * sexTerm;
  if (!Number.isFinite(percent) || percent < 2 || percent > 65) return null;
  return percent;
}

/** WHR: waist-to-hip ratio. @param {number} waistCm @param {number} hipsCm */
export function waistToHipRatio(waistCm, hipsCm) {
  return waistCm / hipsCm;
}

/** WTH: waist-to-height ratio. @param {number} waistCm @param {number} heightCm */
export function waistToHeightRatio(waistCm, heightCm) {
  return waistCm / heightCm;
}
