// @ts-check
/**
 * Shared data shapes for the PWA, mirrored field-for-field against the
 * Android Kotlin models so the IndexedDB layer and the diary/body-metrics
 * export layer agree on one source of truth.
 *
 * Kotlin references:
 *   android/app/src/main/java/app/chompass/export/DiaryExporter.kt
 *   android/app/src/main/java/app/chompass/export/BodyMetricsExporter.kt
 */

/**
 * @typedef {"manual" | "ai_estimated" | "barcode" | "grounded"} FoodSource
 * Wire values on export are "manually_edited" | "ai_estimated" | "barcode" | "grounded";
 * `"manual"` here is the internal/model-level id, translated by diary-format.js.
 */

/**
 * @typedef {Object} GroundingComponent
 * @property {string} name
 * @property {number} grams
 * @property {"usda"|"openFoodFacts"|"swiss"|"history"|"nutritionLabel"|"modelEstimate"} sourceKind
 * @property {string|null} [sourceId]
 * @property {string|null} [sourceName]
 * @property {string|null} [matchedBy]
 */

/**
 * @typedef {Object} Grounding
 * @property {"usda"|"openFoodFacts"|"swiss"|"history"|"nutritionLabel"|"modelEstimate"} sourceKind
 * @property {string|null} [sourceId]
 * @property {string|null} [sourceName]
 * @property {string|null} [datasetVersion]
 * @property {boolean} identityConfirmed
 * @property {boolean} portionConfirmed
 * @property {boolean} userCorrected
 * @property {string|null} [identityEvidence]
 * @property {string|null} [portionEvidence]
 * @property {string[]|null} [validationNotes]
 * @property {GroundingComponent[]|null} [components]
 */

/**
 * @typedef {Object} Macro
 * @property {number} calories
 * @property {number} proteinG
 * @property {number} carbsG
 * @property {number} fatG
 */

/**
 * All optional micronutrient fields, mirrored 1:1 against ItemDto in
 * DiaryExporter.kt (24 fields, all nullable numbers, rounded to 1dp on export).
 * @typedef {Object} Micronutrients
 * @property {number|null} [sugarG]
 * @property {number|null} [addedSugarG]
 * @property {number|null} [fiberG]
 * @property {number|null} [saturatedFatG]
 * @property {number|null} [monounsaturatedFatG]
 * @property {number|null} [polyunsaturatedFatG]
 * @property {number|null} [cholesterolMg]
 * @property {number|null} [sodiumMg]
 * @property {number|null} [potassiumMg]
 * @property {number|null} [transFatG]
 * @property {number|null} [calciumMg]
 * @property {number|null} [ironMg]
 * @property {number|null} [magnesiumMg]
 * @property {number|null} [zincMg]
 * @property {number|null} [vitaminAMcg]
 * @property {number|null} [vitaminCMg]
 * @property {number|null} [vitaminDMcg]
 * @property {number|null} [vitaminB12Mcg]
 * @property {number|null} [vitaminEMg]
 * @property {number|null} [vitaminKMcg]
 * @property {number|null} [folateMcg]
 * @property {number|null} [omega3G]
 * @property {number|null} [caffeineMg]
 */

/**
 * Local-only serving unit historically; included in diary 1.2+ / sync 1.1+ / meal-share v2.
 * @typedef {Object} ServingUnitOption
 * @property {string} unit
 * @property {number} gramsPerUnit
 * @property {number|null} [quantity]
 */

/**
 * One edible row inside a composite meal. Empty list = indivisible food.
 * Optional micros (diary 1.5 / sync 1.3 / meal-share v3) mirror the FoodEntry
 * micronutrient set 1:1 against ConstituentDto in DiaryExporter.kt; all nullable.
 * @typedef {Object} FoodConstituent
 * @property {string} name
 * @property {number} calories
 * @property {number} proteinG
 * @property {number} carbsG
 * @property {number} fatG
 * @property {number} servingSizeGrams
 * @property {string|null} [emoji]
 * @property {ServingUnitOption[]} [servingUnitOptions]
 * @property {string|null} [selectedServingUnit]
 * @property {number|null} [selectedServingQuantity]
 * @property {number|null} [sugarG]
 * @property {number|null} [addedSugarG]
 * @property {number|null} [fiberG]
 * @property {number|null} [saturatedFatG]
 * @property {number|null} [monounsaturatedFatG]
 * @property {number|null} [polyunsaturatedFatG]
 * @property {number|null} [cholesterolMg]
 * @property {number|null} [sodiumMg]
 * @property {number|null} [potassiumMg]
 * @property {number|null} [transFatG]
 * @property {number|null} [calciumMg]
 * @property {number|null} [ironMg]
 * @property {number|null} [magnesiumMg]
 * @property {number|null} [zincMg]
 * @property {number|null} [vitaminAMcg]
 * @property {number|null} [vitaminCMg]
 * @property {number|null} [vitaminDMcg]
 * @property {number|null} [vitaminB12Mcg]
 * @property {number|null} [vitaminEMg]
 * @property {number|null} [vitaminKMcg]
 * @property {number|null} [folateMcg]
 * @property {number|null} [omega3G]
 * @property {number|null} [caffeineMg]
 */

/**
 * @typedef {Macro & Micronutrients & Object} FoodEntry
 * @property {string} id
 * @property {string} name
 * @property {number|null} [quantityG]
 * @property {ServingUnitOption[]} [servingUnitOptions]
 * @property {string|null} [selectedServingUnit]
 * @property {number|null} [selectedServingQuantity]
 * @property {FoodConstituent[]} [constituents]
 * @property {"breakfast"|"lunch"|"dinner"|"snack"} mealType
 * @property {string} date        ISO date "YYYY-MM-DD"
 * @property {string} time        "HH:mm"
 * @property {FoodSource} source
 * @property {string|null} [note]
 * @property {Grounding|null} [grounding]
 * @property {string|null} [recipeLogId]  shared id across rows from one Recipe log
 * @property {boolean} [planned]  planned meal, not eaten yet; only arrives by sync, the web app creates none
 * @property {string|null} [barcode]  product code the user tied to this food; a scan opens the food without a lookup
 * @property {string[]} [photos]  content-addressed photo refs (`photos/<16hex>.jpg`); round-tripped through diary/sync wire, web stores no bytes
 * @property {string|null} [microsCompositionSignature]  local-only stale-micros fingerprint; never on wire
 * @property {string[]} [gapAnsweredFields]  local-only fill-missing answers (entry-gaps.js tokens); never on wire
 * @property {string[]} [gapAnsweredConstituentNames]  local-only fill-once marker for all-zero ingredient rows (normalized names); never on wire
 */

/**
 * @typedef {Object} RecipeIngredient
 * @property {string} id
 * @property {string} name
 * @property {number} baseCalories
 * @property {number} baseProteinG
 * @property {number} baseCarbsG
 * @property {number} baseFatG
 * @property {number} [quantityScale]
 * @property {number|null} [baseFiberG]
 * @property {number|null} [baseSugarG]
 * @property {number|null} [baseSodiumMg]
 * @property {number|null} [baseQuantityG]
 */

/**
 * @typedef {Object} Recipe
 * @property {string} id
 * @property {string} name
 * @property {"breakfast"|"lunch"|"dinner"|"snack"} mealType
 * @property {RecipeIngredient[]} ingredients
 * @property {string} createdAt
 * @property {string|null} [source]
 * @property {number|null} [nutritionCalories]
 * @property {number|null} [nutritionProtein]
 * @property {number|null} [nutritionCarbs]
 * @property {number|null} [nutritionFat]
 * @property {number|null} [nutritionFiber]
 * @property {number|null} [nutritionSugar]
 * @property {number|null} [nutritionSodium]
 * @property {string|null} [notes]
 */

/**
 * @typedef {Object} WeightEntry
 * @property {string} id
 * @property {string} date        ISO-8601 instant string
 * @property {number} weightKg
 */

/**
 * @typedef {Object} BodyFatEntry
 * @property {string} id
 * @property {string} date        ISO-8601 instant string
 * @property {number} bodyFatPercent   0-100 scale (wire); stored as fraction internally, see body-metrics-format.js
 */

/**
 * @typedef {Object} BodyMeasurement
 * @property {string} id
 * @property {string} date        ISO-8601 instant string
 * @property {number|null} [neckCm]
 * @property {number|null} [waistCm]
 * @property {number|null} [hipsCm]
 * @property {number|null} [chestCm]
 * @property {number|null} [upperArmCm]
 * @property {number|null} [thighCm]
 * @property {number|null} [calfCm]
 * @property {number|null} [wristCm]
 */

/**
 * @typedef {Object} BodyCompositionEntry
 * @property {string} id
 * @property {string} date        ISO-8601 instant string
 * @property {number|null} [boneMassKg]
 * @property {number|null} [totalBodyWaterKg]
 * @property {number|null} [muscleMassKg]
 * @property {number|null} [leanMassKg]        fresh readings feed Katch-McArdle BMR
 * @property {number|null} [visceralFatRating]  vendor rating (typically 1-59), display-only
 */

/**
 * @typedef {Object} WaterEntry
 * @property {string} id
 * @property {string} date        ISO date "YYYY-MM-DD"
 * @property {number} amountMl
 */

/**
/**
 * @typedef {Object} NicotineEntry
 * @property {string} id
 * @property {string} date        ISO date "YYYY-MM-DD"
 * @property {string} kind        cigarette | vape | pouch | gum | patch | other
 * @property {number} count
 * @property {number|null} [mg]   optional per-dose nicotine
 */

/**
 * @typedef {"cigarette"|"vape"|"pouch"|"gum"|"patch"|"other"} NicotineKind
 */

/**
 * @typedef {Object} CaffeineEntry
 * @property {string} id
 * @property {string} date        ISO date "YYYY-MM-DD"
 * @property {string} kind        coffee | tea | energy | other
 * @property {number} mg          per-dose caffeine
 */

/**
 * @typedef {"coffee"|"tea"|"energy"|"other"} CaffeineKind
 */

/** Default diary quick-chip kinds (mirror Android DefaultQuickKinds);
 *  prefs caffeineQuickKinds / nicotineQuickKinds override per install. */
export const NICOTINE_QUICK_KINDS = ["cigarette", "vape", "pouch"];
export const CAFFEINE_QUICK_KINDS = ["coffee", "tea", "energy"];

/** Default mg per caffeine quick chip (mirror Android CaffeineKind.defaultMg). */
export const CAFFEINE_KIND_MG = { coffee: 95, tea: 28, energy: 80, other: 0 };

/**
 * One per-day free-text note (Codeberg #58a). The id is deterministic from the
 * date (day count since 1970-01-01 in the low 48 bits), so both apps merge by
 * id and a note written for the same day on two devices collapses to
 * last-write-wins.
 * @typedef {Object} DailyNote
 * @property {string} id
 * @property {string} date        ISO date "YYYY-MM-DD"
 * @property {string} text
 */

/**
 * Mirrors DailyNote.idFor in Android: `00000000-0000-0000-0000-<12 hex>` where
 * the hex is the day count since 1970-01-01 masked to 48 bits. Plain arithmetic
 * (no MD5) so the two implementations stay trivially in lockstep.
 * @param {string} date ISO date "YYYY-MM-DD"
 */
export function dailyNoteIdFor(date) {
  const days = Math.floor(Date.parse(`${date}T00:00:00Z`) / 86400000);
  const masked = ((days % 0x1000000000000) + 0x1000000000000) % 0x1000000000000;
  return `00000000-0000-0000-0000-${masked.toString(16).padStart(12, "0")}`;
}


/**
 * Entries that count as eaten. Mirrors Android `List<FoodEntry>.eaten()`: a
 * planned row stays out of every total until it is logged.
 * @param {FoodEntry[]} entries
 * @returns {FoodEntry[]}
 */
export function eaten(entries) {
  return entries.filter((e) => !e.planned);
}

/**
 * @typedef {"male"|"female"|"other"} Sex
 * @typedef {"sedentary"|"light"|"moderate"|"active"|"very_active"|"extra_active"} ActivityLevel
 * @typedef {"lose"|"maintain"|"gain"} Goal
 */

/**
 * @typedef {Object} UserProfile
 * @property {Sex} sex
 * @property {number} age
 * @property {number} heightCm
 * @property {number} weightKg
 * @property {number|null} [bodyFatPercentage]  fraction 0-1, null when unknown
 * @property {string|null} [bodyFatUpdatedAt]   ISO-8601 instant of the reading; null/undefined = legacy = treated as fresh (90-day Katch gate)
 * @property {boolean} [useBodyFatInBMR]         when false, BMR stays Mifflin-St Jeor even if BF% is set; default/undefined = true
 * @property {ActivityLevel} activityLevel
 * @property {Goal} goal
 * @property {number|null} [weeklyChangeKg]      unsigned magnitude; sign derived from `goal` at calc time; default 0.5 when unset
 * @property {boolean} [ketoMode]
 * @property {number|null} [goalWeightKg]
 * @property {number|null} [customCalories]      when set, overrides formula dailyCalories (adaptive / manual pin)
 * @property {boolean} [caloriesLocked]          when true, Recalculate/Adaptive do not overwrite customCalories
 * @property {Array<"protein"|"carbs"|"fat">} [lockedMacros]
 * @property {number|null} [customProtein]       g/day pin (Android effectiveProtein)
 * @property {number|null} [customCarbs]         g/day pin
 * @property {number|null} [customFat]           g/day pin
 * @property {"gramsPerDay"|"gPerKgTotal"|"gPerKgLbm"} [proteinTargetMode]
 * @property {number|null} [proteinGramsPerKg]   when mode is g/kg, rate is source of truth
 * @property {string|null} [birthday]            ISO date YYYY-MM-DD; when set, age is derived at save time
 * @property {number|null} [goalBodyFatPercentage] fraction 0-1 optional goal
 * @property {import("./macro-plan.js").MacroPlan|null} [macroPlan] day-type plan (Codeberg #60); null = feature off
 * @property {import("./goal-phase-edit.js").GoalPhase[]} [goalPhases] dated cut/maintain/bulk phases (Progress v2); rides the profile payload like macroPlan
 * @property {"unknown"|"formula"|"ai"|"adaptive"|"manual"} [goalSource] target provenance; auto sources may be re-clamped on weight/body-fat sync (mirrors Android GoalSource)
 * @property {"dexa"|"bia8"|"bia4"|"tape"} [bodyFatMethod] how readings are measured; drives spike-guard width and reading freshness (mirrors Android BodyFatMethod)
 * @property {number} [bodyFatAccuracyPoints] user override of the method's known accuracy, in percentage points
 * @property {number|null} [measuredLeanMassKg]  measured lean mass (kg) from a scale reading; fresh = feeds Katch-McArdle first
 * @property {string|null} [leanMassUpdatedAt]   ISO-8601 instant of that reading; null/undefined = legacy = treated as fresh
 */

export {};
