package app.chompass.data

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import app.chompass.debug.DebugTrace
import app.chompass.models.FoodLogMacroChip
import app.chompass.models.GoalJournalEntry
import app.chompass.models.HomeCalorieDisplayMode
import app.chompass.models.HomeCalorieHeroLayout
import app.chompass.models.HomeMacroCardLayout
import app.chompass.models.HomeFoodLogLayout
import app.chompass.models.HomeTrackerPosition
import app.chompass.models.HomeDisplayPreferences
import app.chompass.models.HomeTopNutrient
import app.chompass.models.OptionalNutrientGoals
import app.chompass.models.UserProfile
import app.chompass.ui.onboarding.OnboardingDraft
import app.chompass.ui.theme.AppThemeColor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer

private const val HOME_DISPLAY_LAYOUT_VERSION = 2

// -- User profile -----------------------------------------------------
internal val PreferencesStore.userProfileImpl: Flow<UserProfile?>
    get() = objectPref(Keys.USER_PROFILE, UserProfile.serializer())

internal suspend fun PreferencesStore.setUserProfileImpl(profile: UserProfile) =
    setObjectPref(Keys.USER_PROFILE, UserProfile.serializer(), profile)

// -- Goal journal (Codeberg #60) -----------------------------------------------

internal val PreferencesStore.goalJournalImpl: Flow<List<GoalJournalEntry>>
    get() = objectPref(Keys.GOAL_JOURNAL, ListSerializer(GoalJournalEntry.serializer()))
        .map { it ?: emptyList() }

/** Full replace — callers go through GoalJournal's pure helpers (freeze/merge/prune/gapFill). */
internal suspend fun PreferencesStore.setGoalJournalImpl(entries: List<GoalJournalEntry>) =
    setObjectPref(Keys.GOAL_JOURNAL, ListSerializer(GoalJournalEntry.serializer()), entries)

// -- Onboarding -------------------------------------------------------
internal val PreferencesStore.hasCompletedOnboardingImpl: Flow<Boolean>
    get() = boolPref(Keys.ONBOARDING_COMPLETED, false)

internal suspend fun PreferencesStore.setOnboardingCompletedImpl(value: Boolean) =
    setBoolPref(Keys.ONBOARDING_COMPLETED, value)

internal val PreferencesStore.onboardingDraftImpl: Flow<OnboardingDraft?>
    get() = objectPref(Keys.ONBOARDING_DRAFT, OnboardingDraft.serializer())

internal suspend fun PreferencesStore.setOnboardingDraftImpl(draft: OnboardingDraft?) =
    setObjectPrefOrRemove(Keys.ONBOARDING_DRAFT, OnboardingDraft.serializer(), draft)

internal val PreferencesStore.hasSeenCameraScaleTipImpl: Flow<Boolean> get() = dataStore.data.map { it[Keys.HAS_SEEN_CAMERA_SCALE_TIP] ?: false }
internal suspend fun PreferencesStore.setHasSeenCameraScaleTipImpl(value: Boolean) {
        dataStore.edit { it[Keys.HAS_SEEN_CAMERA_SCALE_TIP] = value }
    }
internal val PreferencesStore.restoredBackupNoticeShownImpl: Flow<Boolean> get() = dataStore.data.map { it[Keys.RESTORED_BACKUP_NOTICE_SHOWN] ?: false }
internal suspend fun PreferencesStore.setRestoredBackupNoticeShownImpl(v: Boolean) { dataStore.edit { it[Keys.RESTORED_BACKUP_NOTICE_SHOWN] = v } }

    // -- Units ------------------------------------------------------------
internal val PreferencesStore.useMetricImpl: Flow<Boolean> get() = dataStore.data.map { it[Keys.USE_METRIC] ?: true }
internal suspend fun PreferencesStore.setUseMetricImpl(v: Boolean) { dataStore.edit { it[Keys.USE_METRIC] = v } }

    /** "cm" | "ftin". Falls back to the legacy useMetric flag when unset. */
internal val PreferencesStore.heightUnitImpl: Flow<String> get() = dataStore.data.map {
        it[Keys.HEIGHT_UNIT] ?: (if (it[Keys.USE_METRIC] ?: true) "cm" else "ftin")
    }
internal suspend fun PreferencesStore.setHeightUnitImpl(v: String) { dataStore.edit { it[Keys.HEIGHT_UNIT] = v } }

    /** "kg" | "lbs". Falls back to the legacy useMetric flag when unset. */
internal val PreferencesStore.weightUnitImpl: Flow<String> get() = dataStore.data.map {
        it[Keys.WEIGHT_UNIT] ?: (if (it[Keys.USE_METRIC] ?: true) "kg" else "lbs")
    }
internal suspend fun PreferencesStore.setWeightUnitImpl(v: String) { dataStore.edit { it[Keys.WEIGHT_UNIT] = v } }

    /** "kcal" | "kj". Display-only; storage and formulas stay in kcal. Default kcal. */
internal val PreferencesStore.energyUnitImpl: Flow<String> get() = dataStore.data.map {
        it[Keys.ENERGY_UNIT] ?: "kcal"
    }
internal suspend fun PreferencesStore.setEnergyUnitImpl(v: String) { dataStore.edit { it[Keys.ENERGY_UNIT] = v } }

internal val PreferencesStore.preferGramsByDefaultImpl: Flow<Boolean> get() = dataStore.data.map { it[Keys.PREFER_GRAMS_BY_DEFAULT] ?: false }
internal suspend fun PreferencesStore.setPreferGramsByDefaultImpl(v: Boolean) { dataStore.edit { it[Keys.PREFER_GRAMS_BY_DEFAULT] = v } }

    /** "system" | "light" | "dark". */
internal val PreferencesStore.appearanceModeImpl: Flow<String> get() = dataStore.data.map { it[Keys.APPEARANCE_MODE] ?: "system" }
internal suspend fun PreferencesStore.setAppearanceModeImpl(v: String) { dataStore.edit { it[Keys.APPEARANCE_MODE] = v } }

    /** "" = system default, or locale tag (e.g. "de", "zh-CN"). */
internal val PreferencesStore.appLanguageImpl: Flow<String> get() = dataStore.data.map { it[Keys.APP_LANGUAGE] ?: "" }
internal suspend fun PreferencesStore.setAppLanguageImpl(v: String) { dataStore.edit { it[Keys.APP_LANGUAGE] = v } }

    /** Codeberg #20 (phase 1): show the coach tab in the bottom bar; default ON. */
internal val PreferencesStore.coachTabEnabledImpl: Flow<Boolean> get() = dataStore.data.map { it[Keys.COACH_TAB_ENABLED] ?: true }
internal suspend fun PreferencesStore.setCoachTabEnabledImpl(v: Boolean) { dataStore.edit { it[Keys.COACH_TAB_ENABLED] = v } }

    /** User-selected accent; legacy keys are migrated to the curated 8-color set. */
internal val PreferencesStore.appThemeColorImpl: Flow<String> get() = dataStore.data.map {
        AppThemeColor.migrateKey(it[Keys.APP_THEME_COLOR] ?: AppThemeColor.DEFAULT_KEY)
    }
internal suspend fun PreferencesStore.setAppThemeColorImpl(v: String) { dataStore.edit { it[Keys.APP_THEME_COLOR] = v } }

/** Codeberg #158: bottom navigation style — pill (default) or classic docked Material bar. */
internal val PreferencesStore.navBarStyleImpl: Flow<String> get() = dataStore.data.map { it[Keys.NAV_BAR_STYLE] ?: NAV_BAR_STYLE_PILL }
internal suspend fun PreferencesStore.setNavBarStyleImpl(v: String) { dataStore.edit { it[Keys.NAV_BAR_STYLE] = v } }

    /** When ON the launcher icon stays the brand icon and never swaps activity aliases (launcher workaround, #21). */
internal val PreferencesStore.fixedLauncherIconImpl: Flow<Boolean> get() = dataStore.data.map { it[Keys.FIXED_LAUNCHER_ICON] ?: false }
internal suspend fun PreferencesStore.setFixedLauncherIconImpl(v: Boolean) { dataStore.edit { it[Keys.FIXED_LAUNCHER_ICON] = v } }

internal val PreferencesStore.useSystemDateTimePickersImpl: Flow<Boolean>
    get() = dataStore.data.map { it[Keys.USE_SYSTEM_DATE_TIME_PICKERS] ?: false }
internal suspend fun PreferencesStore.setUseSystemDateTimePickersImpl(v: Boolean) {
    dataStore.edit { it[Keys.USE_SYSTEM_DATE_TIME_PICKERS] = v }
}

    /** Frosted glass behind floating panels (Morphe traits); default ON. */
internal val PreferencesStore.glassBlurEnabledImpl: Flow<Boolean>
    get() = dataStore.data.map { it[Keys.GLASS_BLUR_ENABLED] ?: true }
internal suspend fun PreferencesStore.setGlassBlurEnabledImpl(v: Boolean) {
    dataStore.edit { it[Keys.GLASS_BLUR_ENABLED] = v }
}

    /** Ambient animated background behind every screen (Morphe traits); default ON. */
internal val PreferencesStore.ambientMotionEnabledImpl: Flow<Boolean>
    get() = dataStore.data.map { it[Keys.AMBIENT_MOTION_ENABLED] ?: true }
internal suspend fun PreferencesStore.setAmbientMotionEnabledImpl(v: Boolean) {
    dataStore.edit { it[Keys.AMBIENT_MOTION_ENABLED] = v }
}

internal val PreferencesStore.ambientIntensityImpl: Flow<String>
    get() = dataStore.data.map { it[Keys.AMBIENT_INTENSITY] ?: "" }
internal suspend fun PreferencesStore.setAmbientIntensityImpl(v: String) {
    dataStore.edit { it[Keys.AMBIENT_INTENSITY] = v }
}

internal val PreferencesStore.ambientContrastImpl: Flow<String>
    get() = dataStore.data.map { it[Keys.AMBIENT_CONTRAST] ?: "" }
internal suspend fun PreferencesStore.setAmbientContrastImpl(v: String) {
    dataStore.edit { it[Keys.AMBIENT_CONTRAST] = v }
}

internal val PreferencesStore.ambientSaturationImpl: Flow<String>
    get() = dataStore.data.map { it[Keys.AMBIENT_SATURATION] ?: "" }
internal suspend fun PreferencesStore.setAmbientSaturationImpl(v: String) {
    dataStore.edit { it[Keys.AMBIENT_SATURATION] = v }
}

internal val PreferencesStore.ambientSpeedImpl: Flow<String>
    get() = dataStore.data.map { it[Keys.AMBIENT_SPEED] ?: "" }
internal suspend fun PreferencesStore.setAmbientSpeedImpl(v: String) {
    dataStore.edit { it[Keys.AMBIENT_SPEED] = v }
}

internal val PreferencesStore.ambientPaletteImpl: Flow<String>
    get() = dataStore.data.map { it[Keys.AMBIENT_PALETTE] ?: "" }
internal suspend fun PreferencesStore.setAmbientPaletteImpl(v: String) {
    dataStore.edit { it[Keys.AMBIENT_PALETTE] = v }
}

internal val PreferencesStore.ambientTiltEnabledImpl: Flow<Boolean>
    get() = dataStore.data.map { it[Keys.AMBIENT_TILT_ENABLED] ?: true }
internal suspend fun PreferencesStore.setAmbientTiltEnabledImpl(v: Boolean) {
    dataStore.edit { it[Keys.AMBIENT_TILT_ENABLED] = v }
}

internal val PreferencesStore.glassStrengthImpl: Flow<String>
    get() = dataStore.data.map { it[Keys.GLASS_STRENGTH] ?: "" }
internal suspend fun PreferencesStore.setGlassStrengthImpl(v: String) {
    dataStore.edit { it[Keys.GLASS_STRENGTH] = v }
}

    /** false = Sunday, true = Monday (default). Kept for backup/legacy; prefer [weekStartDayImpl]. */
internal val PreferencesStore.weekStartsOnMondayImpl: Flow<Boolean> get() =
    weekStartDayImpl.map { it == app.chompass.models.WeekStartDay.MONDAY }
internal suspend fun PreferencesStore.setWeekStartsOnMondayImpl(v: Boolean) {
    setWeekStartDayImpl(
        if (v) app.chompass.models.WeekStartDay.MONDAY else app.chompass.models.WeekStartDay.SUNDAY,
    )
}

internal val PreferencesStore.weekStartDayImpl: Flow<app.chompass.models.WeekStartDay> get() =
    dataStore.data.map {
        app.chompass.models.WeekStartDay.fromStorage(
            it[Keys.WEEK_START_DAY],
            it[Keys.WEEK_STARTS_MONDAY],
        )
    }
internal suspend fun PreferencesStore.setWeekStartDayImpl(v: app.chompass.models.WeekStartDay) {
    dataStore.edit {
        it[Keys.WEEK_START_DAY] = v.storageValue
        it[Keys.WEEK_STARTS_MONDAY] = v == app.chompass.models.WeekStartDay.MONDAY
    }
}

/** Settings default for Progress time range. Factory default: `1W`. */
internal val PreferencesStore.progressDefaultRangeIdImpl: Flow<String> get() =
    dataStore.data.map { it[Keys.PROGRESS_DEFAULT_RANGE_ID] ?: "1W" }
internal suspend fun PreferencesStore.setProgressDefaultRangeIdImpl(v: String) {
    dataStore.edit { it[Keys.PROGRESS_DEFAULT_RANGE_ID] = v }
}

/** Last Progress chip selection; null until the user picks a range. */
internal val PreferencesStore.progressLastRangeIdImpl: Flow<String?> get() =
    dataStore.data.map { it[Keys.PROGRESS_LAST_RANGE_ID] }
internal suspend fun PreferencesStore.setProgressLastRangeIdImpl(v: String) {
    dataStore.edit { it[Keys.PROGRESS_LAST_RANGE_ID] = v }
}

/** Body-measurement sites with a Progress-tab trend plot; empty set = plots off. */
internal val PreferencesStore.progressMeasurementSitesImpl: Flow<Set<String>> get() =
    dataStore.data.map { it[Keys.PROGRESS_MEASUREMENT_SITES] ?: emptySet() }
internal suspend fun PreferencesStore.setProgressMeasurementSitesImpl(sites: Set<String>) {
    dataStore.edit { it[Keys.PROGRESS_MEASUREMENT_SITES] = sites }
}

/** Valid calorie-overlay storage values; anything else reads/writes as "off". */
private val CalorieOverlayValues = setOf("off", "weight", "bodyfat")

/**
 * Unified body overlay chart series: "weight", "bodyfat", and measurement-site
 * storage ids. Null = never set — the caller applies the data-dependent
 * default (weight + body fat when body-fat data exists).
 */
internal val PreferencesStore.progressOverlaySeriesImpl: Flow<Set<String>?> get() =
    dataStore.data.map { it[Keys.PROGRESS_OVERLAY_SERIES] }

/** Atomic flip of one series in the selection — no read-modify-write race
 *  between two rapid chip taps (each edit sees the freshest stored set). */
internal suspend fun PreferencesStore.toggleProgressOverlaySeriesKeyImpl(key: String) {
    val updated = dataStore.edit { prefs ->
        val cur = prefs[Keys.PROGRESS_OVERLAY_SERIES] ?: emptySet()
        prefs[Keys.PROGRESS_OVERLAY_SERIES] = if (key in cur) cur - key else cur + key
    }
    DebugTrace.event(
        "op=progressOverlay phase=set key=$key " +
            "series=${updated[Keys.PROGRESS_OVERLAY_SERIES]?.sorted()?.joinToString(",") ?: ""}",
    )
}

/** Calorie-card metric overlay ("off" | "weight" | "bodyfat"); null = unset. */
internal val PreferencesStore.progressCalorieOverlayImpl: Flow<String?> get() =
    dataStore.data.map { prefs -> prefs[Keys.PROGRESS_CALORIE_OVERLAY]?.takeIf { it in CalorieOverlayValues } }
internal suspend fun PreferencesStore.setProgressCalorieOverlayImpl(v: String) {
    val updated = dataStore.edit {
        it[Keys.PROGRESS_CALORIE_OVERLAY] = if (v in CalorieOverlayValues) v else "off"
    }
    DebugTrace.event(
        "op=progressCalorieOverlay phase=set value=${updated[Keys.PROGRESS_CALORIE_OVERLAY]}",
    )
}

/** Progress fiber/sugar/sodium averages; default off (incomplete barcode/photo micros). */
internal val PreferencesStore.progressNutrientAveragesImpl: Flow<Boolean> get() =
    dataStore.data.map { it[Keys.PROGRESS_NUTRIENT_AVERAGES] ?: false }
internal suspend fun PreferencesStore.setProgressNutrientAveragesImpl(v: Boolean) {
    dataStore.edit { it[Keys.PROGRESS_NUTRIENT_AVERAGES] = v }
}

internal val PreferencesStore.progressShowGoalRuleImpl: Flow<Boolean> get() =
    dataStore.data.map { it[Keys.PROGRESS_SHOW_GOAL_RULE] ?: true }
internal suspend fun PreferencesStore.setProgressShowGoalRuleImpl(v: Boolean) {
    dataStore.edit { it[Keys.PROGRESS_SHOW_GOAL_RULE] = v }
}

/**
 * #75: which nutrients Progress averages — [HomeTopNutrient] storage keys,
 * macros excluded. Unset = the original trio so existing toggle users see no
 * change; an explicitly empty set is meaningful (master on, nothing shown).
 */
internal val PreferencesStore.progressNutrientAveragesSelectionImpl: Flow<Set<String>> get() =
    dataStore.data.map { prefs ->
        prefs[Keys.PROGRESS_NUTRIENT_AVERAGES_SELECTION]
            ?.let(HomeTopNutrient::normalizeAveragesSelectionStorage)
            ?: HomeTopNutrient.DefaultAveragesStorage
    }
internal suspend fun PreferencesStore.setProgressNutrientAveragesSelectionImpl(keys: Set<String>) {
    dataStore.edit {
        it[Keys.PROGRESS_NUTRIENT_AVERAGES_SELECTION] =
            HomeTopNutrient.normalizeAveragesSelectionStorage(keys)
    }
}

/** #154: tracker rows the user hid on Progress; empty = show every available tracker. */
internal val PreferencesStore.progressHiddenTrackedItemsImpl: Flow<Set<String>> get() =
    dataStore.data.map { it[Keys.PROGRESS_HIDDEN_TRACKED_ITEMS] ?: emptySet() }
internal suspend fun PreferencesStore.setProgressHiddenTrackedItemsImpl(keys: Set<String>) {
    dataStore.edit { it[Keys.PROGRESS_HIDDEN_TRACKED_ITEMS] = keys }
}

    /** "RECENTS" | "FREQUENT" | "FAVORITES". */
internal val PreferencesStore.lastSavedMealsSegmentImpl: Flow<String> get() = dataStore.data.map { it[Keys.LAST_SAVED_MEALS_SEGMENT] ?: "RECENTS" }
internal suspend fun PreferencesStore.setLastSavedMealsSegmentImpl(v: String) { dataStore.edit { it[Keys.LAST_SAVED_MEALS_SEGMENT] = v } }

    /** "recent" | "name" | "size". Recents-tab sort; local only. */
internal val PreferencesStore.lastSavedMealsSortImpl: Flow<String> get() = dataStore.data.map { it[Keys.LAST_SAVED_MEALS_SORT] ?: "recent" }
internal suspend fun PreferencesStore.setLastSavedMealsSortImpl(v: String) { dataStore.edit { it[Keys.LAST_SAVED_MEALS_SORT] = v } }

    /** "standard" | "latestMealsFirst". */
internal val PreferencesStore.foodLogSortOrderImpl: Flow<String> get() = dataStore.data.map { it[Keys.FOOD_LOG_SORT_ORDER] ?: "standard" }
internal suspend fun PreferencesStore.setFoodLogSortOrderImpl(v: String) { dataStore.edit { it[Keys.FOOD_LOG_SORT_ORDER] = v } }

    /** Comma-separated [HomeTopNutrient.storageKey] values for the home nutrient cards. */
internal val PreferencesStore.homeTopNutrientsImpl: Flow<String> get() = dataStore.data.map {
        it[Keys.HOME_TOP_NUTRIENTS] ?: HomeTopNutrient.DefaultStorageValue
    }
internal suspend fun PreferencesStore.setHomeTopNutrientsImpl(v: String) {
        val shown = HomeTopNutrient.fromStorage(v)
        dataStore.edit {
            it[Keys.HOME_TOP_NUTRIENTS] = HomeTopNutrient.toStorage(shown)
            it[Keys.HOME_NUTRIENT_CARD_COUNT] = shown.size
        }
    }

internal val PreferencesStore.homeNutrientCardCountImpl: Flow<Int> get() = dataStore.data.map {
        it[Keys.HOME_NUTRIENT_CARD_COUNT] ?: HomeDisplayPreferences.DEFAULT_NUTRIENT_CARD_COUNT
    }
internal suspend fun PreferencesStore.setHomeNutrientCardCountImpl(v: Int) {
        val safe = v.coerceIn(
            HomeDisplayPreferences.MIN_NUTRIENT_CARD_COUNT,
            HomeDisplayPreferences.MAX_NUTRIENT_CARD_COUNT
        )
        dataStore.edit { it[Keys.HOME_NUTRIENT_CARD_COUNT] = safe }
    }

internal val PreferencesStore.homeShowStepsImpl: Flow<Boolean> get() = dataStore.data.map { it[Keys.HOME_SHOW_STEPS] ?: false }
internal suspend fun PreferencesStore.setHomeShowStepsImpl(v: Boolean) { dataStore.edit { it[Keys.HOME_SHOW_STEPS] = v } }

internal val PreferencesStore.fullNutrientNamesImpl: Flow<Boolean> get() = dataStore.data.map { it[Keys.HOME_SLIM_FULL_NAMES] ?: false }
internal suspend fun PreferencesStore.setHomeFullNutrientNamesImpl(v: Boolean) { dataStore.edit { it[Keys.HOME_SLIM_FULL_NAMES] = v } }

internal val PreferencesStore.homeShowActiveCaloriesImpl: Flow<Boolean> get() = dataStore.data.map { it[Keys.HOME_SHOW_ACTIVE_CALORIES] ?: false }
internal suspend fun PreferencesStore.setHomeShowActiveCaloriesImpl(v: Boolean) { dataStore.edit { it[Keys.HOME_SHOW_ACTIVE_CALORIES] = v } }

internal val PreferencesStore.homeStepGoalImpl: Flow<Int> get() = dataStore.data.map {
        it[Keys.HOME_STEP_GOAL] ?: HomeDisplayPreferences.DEFAULT_STEP_GOAL
    }
internal suspend fun PreferencesStore.setHomeStepGoalImpl(v: Int) {
        val safe = v.coerceIn(HomeDisplayPreferences.MIN_STEP_GOAL, HomeDisplayPreferences.MAX_STEP_GOAL)
        dataStore.edit { it[Keys.HOME_STEP_GOAL] = safe }
    }

internal val PreferencesStore.homeCalorieDisplayModeImpl: Flow<String> get() = dataStore.data.map {
        it[Keys.HOME_CALORIE_DISPLAY_MODE] ?: HomeCalorieDisplayMode.Default.storageKey
    }
internal suspend fun PreferencesStore.setHomeCalorieDisplayModeImpl(v: String) {
        dataStore.edit { it[Keys.HOME_CALORIE_DISPLAY_MODE] = v }
    }

internal val PreferencesStore.homeCalorieFullCreditImpl: Flow<Boolean> get() = dataStore.data.map {
        it[Keys.HOME_CALORIE_FULL_CREDIT] ?: false
    }
internal suspend fun PreferencesStore.setHomeCalorieFullCreditImpl(v: Boolean) {
        dataStore.edit { it[Keys.HOME_CALORIE_FULL_CREDIT] = v }
    }

internal suspend fun PreferencesStore.setHomeCalorieHeroLayoutImpl(v: String?) {
        dataStore.edit { prefs ->
            if (v == null) prefs.remove(Keys.HOME_CALORIE_HERO_LAYOUT)
            else prefs[Keys.HOME_CALORIE_HERO_LAYOUT] = v
        }
    }

internal suspend fun PreferencesStore.setHomeMacroCardLayoutImpl(v: String?) {
        dataStore.edit { prefs ->
            if (v == null) prefs.remove(Keys.HOME_MACRO_CARD_LAYOUT)
            else prefs[Keys.HOME_MACRO_CARD_LAYOUT] = v
        }
    }

internal suspend fun PreferencesStore.setHomeFoodLogLayoutImpl(v: String?) {
        dataStore.edit { prefs ->
            if (v == null) prefs.remove(Keys.HOME_FOOD_LOG_LAYOUT)
            else prefs[Keys.HOME_FOOD_LOG_LAYOUT] = v
        }
    }

internal val PreferencesStore.homeTrackerPositionImpl: Flow<String> get() = dataStore.data.map {
        it[Keys.HOME_TRACKER_POSITION] ?: HomeTrackerPosition.Default.storageKey
    }
internal suspend fun PreferencesStore.setHomeTrackerPositionImpl(v: String) {
        dataStore.edit { it[Keys.HOME_TRACKER_POSITION] = v }
    }

internal val PreferencesStore.foodLogMacroChipsImpl: Flow<String> get() = dataStore.data.map {
        it[Keys.FOOD_LOG_MACRO_CHIPS] ?: FoodLogMacroChip.DefaultStorageValue
    }
internal suspend fun PreferencesStore.setFoodLogMacroChipsImpl(v: String) {
        dataStore.edit { it[Keys.FOOD_LOG_MACRO_CHIPS] = v }
    }

    /**
     * One-shot migration from the first home-layout prototype (separate activity
     * cards on by default, settings gated on Health Connect). Resets activity
     * cards off; burn stays integrated in the calorie gauge via [HOME_CALORIE_DISPLAY_MODE].
     */
internal suspend fun PreferencesStore.migrateHomeDisplayLayoutIfNeededImpl() {
        dataStore.edit { prefs ->
            if ((prefs[Keys.HOME_DISPLAY_LAYOUT_VERSION] ?: 0) >= HOME_DISPLAY_LAYOUT_VERSION) return@edit
            prefs[Keys.HOME_SHOW_STEPS] = false
            prefs[Keys.HOME_SHOW_ACTIVE_CALORIES] = false
            if (prefs[Keys.HOME_CALORIE_DISPLAY_MODE] == null) {
                prefs[Keys.HOME_CALORIE_DISPLAY_MODE] = HomeCalorieDisplayMode.Default.storageKey
            }
            prefs[Keys.HOME_DISPLAY_LAYOUT_VERSION] = HOME_DISPLAY_LAYOUT_VERSION
        }
    }

internal val PreferencesStore.homeDisplayPreferencesImpl: Flow<HomeDisplayPreferences> get() = dataStore.data.map { prefs ->
        val nutrients = HomeTopNutrient.fromStorage(prefs[Keys.HOME_TOP_NUTRIENTS])
        HomeDisplayPreferences(
            nutrientCardCount = nutrients.size,
            homeTopNutrients = nutrients,
            showSteps = prefs[Keys.HOME_SHOW_STEPS] ?: false,
            showActiveCalories = prefs[Keys.HOME_SHOW_ACTIVE_CALORIES] ?: false,
            stepGoal = prefs[Keys.HOME_STEP_GOAL] ?: HomeDisplayPreferences.DEFAULT_STEP_GOAL,
            calorieDisplayMode = HomeCalorieDisplayMode.fromStorage(prefs[Keys.HOME_CALORIE_DISPLAY_MODE]),
            fullCreditActiveBurn = prefs[Keys.HOME_CALORIE_FULL_CREDIT] ?: false,
            calorieHeroLayout = HomeCalorieHeroLayout.fromStorage(prefs[Keys.HOME_CALORIE_HERO_LAYOUT]),
            macroCardLayout = HomeMacroCardLayout.fromStorage(prefs[Keys.HOME_MACRO_CARD_LAYOUT]),
            fullNutrientNames = prefs[Keys.HOME_SLIM_FULL_NAMES] ?: false,
            foodLogLayout = HomeFoodLogLayout.fromStorage(prefs[Keys.HOME_FOOD_LOG_LAYOUT]),
            foodLogMacroChips = FoodLogMacroChip.fromStorage(prefs[Keys.FOOD_LOG_MACRO_CHIPS]),
            trackerPosition = HomeTrackerPosition.fromStorage(prefs[Keys.HOME_TRACKER_POSITION]),
        )
    }

    /** Goals for nutrients outside the calorie/protein/carb/fat calculator. */
internal val PreferencesStore.optionalNutrientGoalsImpl: Flow<OptionalNutrientGoals>
    get() = objectPref(Keys.OPTIONAL_NUTRIENT_GOALS, OptionalNutrientGoals.serializer())
        .map { it ?: OptionalNutrientGoals.Default }

internal suspend fun PreferencesStore.setOptionalNutrientGoalsImpl(goals: OptionalNutrientGoals) =
    setObjectPref(Keys.OPTIONAL_NUTRIENT_GOALS, OptionalNutrientGoals.serializer(), goals)

// -- Recalculate nudge -----------------------------------------------
// Fingerprint of the goal inputs at the last Recalculate. When it differs from the current
// profile, Settings shows a soft "recalculate suggested" hint. null = no baseline yet.
internal val PreferencesStore.lastRecalcGoalSignatureImpl: Flow<String?> get() = dataStore.data.map { it[Keys.LAST_RECALC_GOAL_SIGNATURE] }
internal suspend fun PreferencesStore.setLastRecalcGoalSignatureImpl(value: String) {
    dataStore.edit { it[Keys.LAST_RECALC_GOAL_SIGNATURE] = value }
}

/** goalInputSignature format version the stored baseline was captured with; see
 *  [Keys.LAST_RECALC_SIGNATURE_VERSION]. */
internal val PreferencesStore.lastRecalcSignatureVersionImpl: Flow<Int> get() =
    dataStore.data.map { it[Keys.LAST_RECALC_SIGNATURE_VERSION] ?: 0 }
internal suspend fun PreferencesStore.setLastRecalcSignatureVersionImpl(value: Int) {
    dataStore.edit { it[Keys.LAST_RECALC_SIGNATURE_VERSION] = value }
}

/** Splash-path prefs from one DataStore read (onboarding + theme + language). */
data class ColdStartPrefs(
    val onboarded: Boolean,
    val appearanceMode: String,
    val appThemeColor: String,
    val fixedLauncherIcon: Boolean,
    val appLanguage: String,
)

internal fun Preferences.toColdStartPrefs(): ColdStartPrefs = ColdStartPrefs(
    onboarded = this[Keys.ONBOARDING_COMPLETED] ?: false,
    appearanceMode = this[Keys.APPEARANCE_MODE] ?: "system",
    appThemeColor = AppThemeColor.migrateKey(this[Keys.APP_THEME_COLOR] ?: AppThemeColor.DEFAULT_KEY),
    fixedLauncherIcon = this[Keys.FIXED_LAUNCHER_ICON] ?: false,
    appLanguage = this[Keys.APP_LANGUAGE] ?: "",
)

internal suspend fun PreferencesStore.readColdStartPrefsImpl(): ColdStartPrefs =
    dataStore.data.first().toColdStartPrefs()
