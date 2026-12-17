package app.chompass.data

import androidx.datastore.preferences.core.Preferences
import app.chompass.models.AIProvider
import app.chompass.models.FoodLogMacroChip
import app.chompass.models.HeuristicServingUnitSettings
import app.chompass.models.HomeCalorieDisplayMode
import app.chompass.models.HomeCalorieHeroLayout
import app.chompass.models.HomeMacroCardLayout
import app.chompass.models.HomeFoodLogLayout
import app.chompass.models.HomeTrackerPosition
import app.chompass.models.HomeDisplayPreferences
import app.chompass.models.HomeTopNutrient
import app.chompass.models.MealSchedule
import app.chompass.models.HabitPresetCatalog
import app.chompass.models.HabitPresetDomain
import app.chompass.models.parseHabitPresetCatalog
import app.chompass.models.OptionalNutrient
import app.chompass.models.OptionalNutrientGoals
import app.chompass.models.ServingUnitInferenceMode
import app.chompass.models.SpeechLanguage
import app.chompass.models.SpeechProvider
import app.chompass.models.WaterGoalCalculator
import app.chompass.models.WaterQuickPresets
import app.chompass.ui.theme.AppThemeColor
import kotlinx.coroutines.flow.first
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/** One-shot Settings hydration from a single DataStore snapshot. */
internal data class SettingsPrefsHydration(
    val selectedAI: AIProvider,
    val selectedModelRaw: String?,
    val visionModelRaw: String?,
    val customBaseUrl: String,
    val selectedSpeech: SpeechProvider,
    val selectedSpeechLanguage: SpeechLanguage,
    val heightUnit: String,
    val weightUnit: String,
    val energyUnit: String,
    val preferGramsByDefault: Boolean,
    val servingWheelStepGrams: Int = 1,
    val notificationsEnabled: Boolean,
    val streakReminderEnabled: Boolean,
    val streakReminderHour: Int,
    val streakReminderMinute: Int,
    val dailySummaryEnabled: Boolean,
    val dailySummaryHour: Int,
    val dailySummaryMinute: Int,
    val ongoingSummaryEnabled: Boolean,
    val weightReminderEnabled: Boolean,
    val weightReminderHour: Int,
    val weightReminderMinute: Int,
    val bodyFatReminderEnabled: Boolean,
    val bodyFatReminderHour: Int,
    val bodyFatReminderMinute: Int,
    val waterTrackingEnabled: Boolean,
    val waterDailyGoalMl: Int,
    val waterQuickPresetsMl: List<Int>,
    val nicotineTrackingEnabled: Boolean,
    val nicotineDailyLimit: Int,
    val nicotineQuickKinds: List<String>,
    val nicotinePresets: HabitPresetCatalog,
    val dailyNotesEnabled: Boolean,
    val mealTimesEnabled: Boolean,
    val mealPlanningEnabled: Boolean,
    val caffeineTrackingEnabled: Boolean,
    val caffeineQuickKinds: List<String>,
    val caffeinePresets: HabitPresetCatalog,
    val fastingEnabled: Boolean,
    val supplementReminders: List<app.chompass.models.SupplementReminder> = emptyList(),
    val fastingGoalHours: Int,
    val fastingEatHours: Int,
    val fastingGoalNotificationEnabled: Boolean,
    val fastingEndReminderLeadMinutes: Int,
    val fastingAutoWindows: Boolean,
    val fastingStartHour: Int,
    val fastingStartMinute: Int,
    val fastingStartReminderEnabled: Boolean,
    val fastingStartReminderLeadMinutes: Int,
    val waterReminderEnabled: Boolean,
    val waterDynamicEnabled: Boolean,
    val waterBaseSource: String,
    val waterManualTempC: Int,
    val waterUseProfileActivity: Boolean,
    val waterFoodWaterEnabled: Boolean,
    val waterAwakeStartMinutes: Int,
    val waterAwakeEndMinutes: Int,
    val waterCupSizeMl: Int,
    val goalReachedNotificationsEnabled: Boolean,
    val appUpdateNotificationsEnabled: Boolean,
    val healthEnergyGoalsEnabled: Boolean,
    val healthBackgroundSyncEnabled: Boolean,
    val adaptiveGoalsEnabled: Boolean,
    val onDeviceFeatureVisible: Boolean,
    val appearanceMode: String,
    val appLanguage: String,
    val coachTabEnabled: Boolean,
    val aiFeaturesEnabled: Boolean,
    val allowInsecureHttp: Boolean,
    val appThemeColorKey: String,
    val navBarStyleKey: String,
    val fixedLauncherIcon: Boolean,
    val useSystemDateTimePickers: Boolean,
    val glassBlurEnabled: Boolean,
    val ambientMotionEnabled: Boolean,
    val ambientIntensityRaw: String,
    val ambientContrastRaw: String,
    val ambientSaturationRaw: String,
    val ambientSpeedRaw: String,
    val ambientPaletteRaw: String,
    val ambientTiltEnabled: Boolean,
    val glassStrengthRaw: String,
    val foodLogSortOrderRaw: String,
    val weekStartsOnMonday: Boolean,
    val weekStartDay: app.chompass.models.WeekStartDay,
    val progressDefaultRangeId: String,
    val progressMeasurementSites: Set<String>,
    val progressNutrientAverages: Boolean,
    val progressNutrientAveragesSelection: Set<String>,
    val progressShowGoalRule: Boolean,
    val progressHiddenTrackedItems: Set<String> = emptySet(),

    val userContext: String,
    val aiReadTimeoutSeconds: Int,
    val servingUnitInferenceMode: ServingUnitInferenceMode,
    val heuristicServingUnitSettings: HeuristicServingUnitSettings,
    val fallbackEnabled: Boolean,
    val geminiGoogleSearchEnabled: Boolean,
    val openRouterReasoningEffort: OpenRouterReasoningEffort,
    val goalRecalcTier: GoalRecalcTierOverride,
    val mealConstituentsEnabled: Boolean,
    val fillMissingRemindersEnabled: Boolean,
    val foodSearchOpenFoodFactsEnabled: Boolean,
    val foodSearchUsdaEnabled: Boolean,
    val foodSearchSwissEnabled: Boolean,
    val offlineIndexWifiOnly: Boolean,
    val skipPhotoNotePrompt: Boolean,
    val optionalNutrientGoals: OptionalNutrientGoals,
    val homeDisplay: HomeDisplayPreferences,
    val mealSchedule: MealSchedule,
    val mealCatalog: app.chompass.models.MealCatalog,
    val lastRecalcGoalSignature: String?,
    val lastRecalcSignatureVersion: Int,
)

/**
 * The tracker + reminder slice of Settings, read from the store on its own so
 * the screen can follow writes that land after the one-shot hydration snapshot
 * (Codeberg #203). [SettingsPrefsHydration] embeds the same values through
 * [toTrackerPrefs], so the two reads cannot drift.
 */
internal data class TrackerPrefs(
    val notificationsEnabled: Boolean,
    val streakReminderEnabled: Boolean,
    val streakReminderHour: Int,
    val streakReminderMinute: Int,
    val dailySummaryEnabled: Boolean,
    val dailySummaryHour: Int,
    val dailySummaryMinute: Int,
    val ongoingSummaryEnabled: Boolean,
    val weightReminderEnabled: Boolean,
    val weightReminderHour: Int,
    val weightReminderMinute: Int,
    val bodyFatReminderEnabled: Boolean,
    val bodyFatReminderHour: Int,
    val bodyFatReminderMinute: Int,
    val waterTrackingEnabled: Boolean,
    val waterDailyGoalMl: Int,
    val waterQuickPresetsMl: List<Int>,
    val nicotineTrackingEnabled: Boolean,
    val nicotineDailyLimit: Int,
    val nicotineQuickKinds: List<String>,
    val nicotinePresets: HabitPresetCatalog,
    val dailyNotesEnabled: Boolean,
    val mealTimesEnabled: Boolean,
    val mealPlanningEnabled: Boolean,
    val caffeineTrackingEnabled: Boolean,
    val caffeineQuickKinds: List<String>,
    val caffeinePresets: HabitPresetCatalog,
    val fastingEnabled: Boolean,
    val supplementReminders: List<app.chompass.models.SupplementReminder>,
    val fastingGoalHours: Int,
    val fastingEatHours: Int,
    val fastingGoalNotificationEnabled: Boolean,
    val fastingEndReminderLeadMinutes: Int,
    val fastingAutoWindows: Boolean,
    val fastingStartHour: Int,
    val fastingStartMinute: Int,
    val fastingStartReminderEnabled: Boolean,
    val fastingStartReminderLeadMinutes: Int,
    val waterReminderEnabled: Boolean,
    val waterDynamicEnabled: Boolean,
    val waterBaseSource: String,
    val waterManualTempC: Int,
    val waterUseProfileActivity: Boolean,
    val waterFoodWaterEnabled: Boolean,
    val waterAwakeStartMinutes: Int,
    val waterAwakeEndMinutes: Int,
    val waterCupSizeMl: Int,
    val goalReachedNotificationsEnabled: Boolean,
    val appUpdateNotificationsEnabled: Boolean,
    val healthConnectEnabled: Boolean,
)

internal fun Preferences.toTrackerPrefs(json: Json): TrackerPrefs = TrackerPrefs(
    notificationsEnabled = this[Keys.NOTIFICATIONS_ENABLED] ?: false,
    streakReminderEnabled = this[Keys.STREAK_ENABLED] ?: false,
    streakReminderHour = this[Keys.STREAK_HOUR] ?: 19,
    streakReminderMinute = this[Keys.STREAK_MINUTE] ?: 0,
    dailySummaryEnabled = this[Keys.DAILY_ENABLED] ?: false,
    dailySummaryHour = this[Keys.DAILY_HOUR] ?: 21,
    dailySummaryMinute = this[Keys.DAILY_MINUTE] ?: 0,
    ongoingSummaryEnabled = this[Keys.ONGOING_SUMMARY_ENABLED] ?: false,
    weightReminderEnabled = this[Keys.WEIGHT_REMINDER_ENABLED] ?: true,
    weightReminderHour = this[Keys.WEIGHT_REMINDER_HOUR] ?: 8,
    weightReminderMinute = this[Keys.WEIGHT_REMINDER_MINUTE] ?: 0,
    bodyFatReminderEnabled = this[Keys.BODY_FAT_REMINDER_ENABLED] ?: true,
    bodyFatReminderHour = this[Keys.BODY_FAT_REMINDER_HOUR] ?: 8,
    bodyFatReminderMinute = this[Keys.BODY_FAT_REMINDER_MINUTE] ?: 0,
    waterTrackingEnabled = this[Keys.WATER_TRACKING_ENABLED] ?: false,
    waterDailyGoalMl = this[Keys.WATER_DAILY_GOAL_ML] ?: 2_000,
    waterQuickPresetsMl = WaterQuickPresets.fromStorage(this[Keys.WATER_QUICK_PRESETS_ML]).amountsMl,
    nicotineTrackingEnabled = this[Keys.NICOTINE_TRACKING_ENABLED] ?: false,
    nicotineDailyLimit = this[Keys.NICOTINE_DAILY_LIMIT] ?: 0,
    nicotineQuickKinds = HabitPresetDomain.NICOTINE.quickKindIdsFromStorage(this[Keys.NICOTINE_QUICK_KINDS]),
    nicotinePresets = parseHabitPresetCatalog(this[Keys.NICOTINE_PRESETS], HabitPresetDomain.NICOTINE, json),
    dailyNotesEnabled = this[Keys.DAILY_NOTES_ENABLED] ?: false,
    mealTimesEnabled = this[Keys.MEAL_TIMES_ENABLED] ?: true,
    mealPlanningEnabled = this[Keys.MEAL_PLANNING_ENABLED] ?: false,
    caffeineTrackingEnabled = this[Keys.CAFFEINE_TRACKING_ENABLED] ?: false,
    caffeineQuickKinds = HabitPresetDomain.CAFFEINE.quickKindIdsFromStorage(this[Keys.CAFFEINE_QUICK_KINDS]),
    caffeinePresets = parseHabitPresetCatalog(this[Keys.CAFFEINE_PRESETS], HabitPresetDomain.CAFFEINE, json),
    fastingEnabled = this[Keys.FASTING_ENABLED] ?: false,
    supplementReminders = app.chompass.models.parseSupplementReminders(this[Keys.SUPPLEMENT_REMINDERS], json),
    fastingGoalHours = (this[Keys.FASTING_GOAL_HOURS] ?: DEFAULT_FASTING_GOAL_HOURS).coerceIn(0, MAX_FASTING_GOAL_HOURS),
    fastingEatHours = (this[Keys.FASTING_EAT_HOURS] ?: DEFAULT_FASTING_EAT_HOURS).coerceIn(0, MAX_FASTING_EAT_HOURS),
    fastingGoalNotificationEnabled = this[Keys.FASTING_GOAL_NOTIFICATION_ENABLED] ?: true,
    fastingEndReminderLeadMinutes = (this[Keys.FASTING_END_REMINDER_LEAD_MINUTES]
        ?: DEFAULT_FASTING_END_REMINDER_LEAD_MINUTES).coerceIn(0, MAX_FASTING_REMINDER_LEAD_MINUTES),
    fastingAutoWindows = this[Keys.FASTING_AUTO_WINDOWS] ?: true,
    fastingStartHour = (this[Keys.FASTING_START_HOUR] ?: DEFAULT_FASTING_START_HOUR).coerceIn(0, 23),
    fastingStartMinute = (this[Keys.FASTING_START_MINUTE] ?: DEFAULT_FASTING_START_MINUTE).coerceIn(0, 59),
    fastingStartReminderEnabled = this[Keys.FASTING_START_REMINDER_ENABLED] ?: true,
    fastingStartReminderLeadMinutes = (this[Keys.FASTING_START_REMINDER_LEAD_MINUTES]
        ?: DEFAULT_FASTING_START_REMINDER_LEAD_MINUTES).coerceIn(0, MAX_FASTING_REMINDER_LEAD_MINUTES),
    waterReminderEnabled = this[Keys.WATER_REMINDER_ENABLED] ?: false,
    waterDynamicEnabled = this[Keys.WATER_DYNAMIC_ENABLED] ?: false,
    waterBaseSource = this[Keys.WATER_BASE_SOURCE] ?: WaterGoalCalculator.BASE_SOURCE_WEIGHT,
    waterManualTempC = this[Keys.WATER_MANUAL_TEMP_C] ?: 25,
    waterUseProfileActivity = this[Keys.WATER_USE_PROFILE_ACTIVITY] ?: true,
    waterFoodWaterEnabled = this[Keys.WATER_FOOD_WATER_ENABLED] ?: false,
    waterAwakeStartMinutes = (this[Keys.WATER_AWAKE_START_HOUR] ?: 8) * 60 +
        (this[Keys.WATER_AWAKE_START_MINUTE] ?: 0),
    waterAwakeEndMinutes = (this[Keys.WATER_AWAKE_END_HOUR] ?: 21) * 60 +
        (this[Keys.WATER_AWAKE_END_MINUTE] ?: 0),
    waterCupSizeMl = this[Keys.WATER_CUP_SIZE_ML] ?: WaterGoalCalculator.DEFAULT_CUP_SIZE_ML,
    goalReachedNotificationsEnabled = this[Keys.GOAL_REACHED_NOTIFICATIONS_ENABLED] ?: true,
    appUpdateNotificationsEnabled = this[Keys.APP_UPDATE_NOTIFICATIONS_ENABLED] ?: true,
    healthConnectEnabled = this[Keys.HEALTH_CONNECT_ENABLED] ?: false,
)

internal suspend fun PreferencesStore.readSettingsHydration(): SettingsPrefsHydration =
    dataStore.data.first().toSettingsHydration(json)

internal fun Preferences.toSettingsHydration(json: Json): SettingsPrefsHydration {
    val mealCatalog = run {
        val raw = this[Keys.MEAL_CATALOG]
        if (!raw.isNullOrBlank()) {
            runCatching { json.decodeFromString<app.chompass.models.MealCatalog>(raw) }
                .getOrNull()?.validatedOrDefault()
        } else null
    } ?: app.chompass.models.MealCatalog.fromLegacySchedule(
        MealSchedule(
            breakfastStartMinutes = this[Keys.MEAL_BREAKFAST_START] ?: MealSchedule.DEFAULT_BREAKFAST_START,
            lunchStartMinutes = this[Keys.MEAL_LUNCH_START] ?: MealSchedule.DEFAULT_LUNCH_START,
            dinnerStartMinutes = this[Keys.MEAL_DINNER_START] ?: MealSchedule.DEFAULT_DINNER_START,
            snackStartMinutes = this[Keys.MEAL_SNACK_START] ?: MealSchedule.DEFAULT_SNACK_START,
        ),
    ).validatedOrDefault()
    val metric = this[Keys.USE_METRIC] ?: true
    val profiles = decodeAiProfilesJson(json, this[Keys.AI_PROFILES_JSON])
    val activeProfile = profiles.firstOrNull { it.id.toString() == this[Keys.ACTIVE_AI_PROFILE_ID] }
        ?: profiles.firstOrNull()
    val provider = activeProfile?.provider ?: AIProvider.GEMINI
    val speech = SpeechProvider.entries.firstOrNull { it.name == this[Keys.SELECTED_SPEECH_PROVIDER] }
        ?: SpeechProvider.NATIVE
    val nutrients = HomeTopNutrient.fromStorage(this[Keys.HOME_TOP_NUTRIENTS])
    val trackers = toTrackerPrefs(json)
    return SettingsPrefsHydration(
        selectedAI = provider,
        selectedModelRaw = activeProfile?.model,
        visionModelRaw = activeProfile?.visionModel,
        customBaseUrl = activeProfile?.baseUrl.orEmpty(),
        selectedSpeech = speech,
        selectedSpeechLanguage = SpeechLanguage.entries.firstOrNull {
            it.name == this[Keys.selectedSpeechLanguage(speech)]
        } ?: SpeechLanguage.defaultFor(speech),
        heightUnit = this[Keys.HEIGHT_UNIT] ?: if (metric) "cm" else "ftin",
        weightUnit = this[Keys.WEIGHT_UNIT] ?: if (metric) "kg" else "lbs",
        energyUnit = this[Keys.ENERGY_UNIT] ?: "kcal",
        preferGramsByDefault = this[Keys.PREFER_GRAMS_BY_DEFAULT] ?: false,
        servingWheelStepGrams = app.chompass.models.ServingWheelStep.fromGrams(this[Keys.SERVING_WHEEL_STEP]).grams,
        notificationsEnabled = trackers.notificationsEnabled,
        streakReminderEnabled = trackers.streakReminderEnabled,
        streakReminderHour = trackers.streakReminderHour,
        streakReminderMinute = trackers.streakReminderMinute,
        dailySummaryEnabled = trackers.dailySummaryEnabled,
        dailySummaryHour = trackers.dailySummaryHour,
        dailySummaryMinute = trackers.dailySummaryMinute,
        ongoingSummaryEnabled = trackers.ongoingSummaryEnabled,
        weightReminderEnabled = trackers.weightReminderEnabled,
        weightReminderHour = trackers.weightReminderHour,
        weightReminderMinute = trackers.weightReminderMinute,
        bodyFatReminderEnabled = trackers.bodyFatReminderEnabled,
        bodyFatReminderHour = trackers.bodyFatReminderHour,
        bodyFatReminderMinute = trackers.bodyFatReminderMinute,
        waterTrackingEnabled = trackers.waterTrackingEnabled,
        waterDailyGoalMl = trackers.waterDailyGoalMl,
        waterQuickPresetsMl = trackers.waterQuickPresetsMl,
        nicotineTrackingEnabled = trackers.nicotineTrackingEnabled,
        nicotineDailyLimit = trackers.nicotineDailyLimit,
        nicotineQuickKinds = trackers.nicotineQuickKinds,
        nicotinePresets = trackers.nicotinePresets,
        dailyNotesEnabled = trackers.dailyNotesEnabled,
        mealTimesEnabled = trackers.mealTimesEnabled,
        mealPlanningEnabled = trackers.mealPlanningEnabled,
        caffeineTrackingEnabled = trackers.caffeineTrackingEnabled,
        caffeineQuickKinds = trackers.caffeineQuickKinds,
        caffeinePresets = trackers.caffeinePresets,
        fastingEnabled = trackers.fastingEnabled,
        supplementReminders = trackers.supplementReminders,
        fastingGoalHours = trackers.fastingGoalHours,
        fastingEatHours = trackers.fastingEatHours,
        fastingGoalNotificationEnabled = trackers.fastingGoalNotificationEnabled,
        fastingEndReminderLeadMinutes = trackers.fastingEndReminderLeadMinutes,
        fastingAutoWindows = trackers.fastingAutoWindows,
        fastingStartHour = trackers.fastingStartHour,
        fastingStartMinute = trackers.fastingStartMinute,
        fastingStartReminderEnabled = trackers.fastingStartReminderEnabled,
        fastingStartReminderLeadMinutes = trackers.fastingStartReminderLeadMinutes,
        waterReminderEnabled = trackers.waterReminderEnabled,
        waterDynamicEnabled = trackers.waterDynamicEnabled,
        waterBaseSource = trackers.waterBaseSource,
        waterManualTempC = trackers.waterManualTempC,
        waterUseProfileActivity = trackers.waterUseProfileActivity,
        waterFoodWaterEnabled = trackers.waterFoodWaterEnabled,
        waterAwakeStartMinutes = trackers.waterAwakeStartMinutes,
        waterAwakeEndMinutes = trackers.waterAwakeEndMinutes,
        waterCupSizeMl = trackers.waterCupSizeMl,
        goalReachedNotificationsEnabled = trackers.goalReachedNotificationsEnabled,
        appUpdateNotificationsEnabled = trackers.appUpdateNotificationsEnabled,
        healthEnergyGoalsEnabled = this[Keys.HEALTH_ENERGY_GOALS_ENABLED] ?: false,
        healthBackgroundSyncEnabled = this[Keys.HEALTH_BACKGROUND_SYNC_ENABLED] ?: false,
        adaptiveGoalsEnabled = this[Keys.ADAPTIVE_GOALS_ENABLED] ?: false,
        onDeviceFeatureVisible = this[Keys.ON_DEVICE_FEATURE_VISIBLE] ?: true,
        appearanceMode = this[Keys.APPEARANCE_MODE] ?: "system",
        appLanguage = this[Keys.APP_LANGUAGE] ?: "",
        coachTabEnabled = this[Keys.COACH_TAB_ENABLED] ?: true,
        aiFeaturesEnabled = this[Keys.AI_FEATURES_ENABLED] ?: true,
        allowInsecureHttp = this[Keys.ALLOW_INSECURE_HTTP] ?: false,
        appThemeColorKey = AppThemeColor.migrateKey(this[Keys.APP_THEME_COLOR] ?: AppThemeColor.DEFAULT_KEY),
        navBarStyleKey = this[Keys.NAV_BAR_STYLE] ?: NAV_BAR_STYLE_PILL,
        fixedLauncherIcon = this[Keys.FIXED_LAUNCHER_ICON] ?: false,
        useSystemDateTimePickers = this[Keys.USE_SYSTEM_DATE_TIME_PICKERS] ?: false,
        glassBlurEnabled = this[Keys.GLASS_BLUR_ENABLED] ?: true,
        ambientMotionEnabled = this[Keys.AMBIENT_MOTION_ENABLED] ?: true,
        ambientIntensityRaw = this[Keys.AMBIENT_INTENSITY] ?: "",
        ambientContrastRaw = this[Keys.AMBIENT_CONTRAST] ?: "",
        ambientSaturationRaw = this[Keys.AMBIENT_SATURATION] ?: "",
        ambientSpeedRaw = this[Keys.AMBIENT_SPEED] ?: "",
        ambientPaletteRaw = this[Keys.AMBIENT_PALETTE] ?: "",
        ambientTiltEnabled = this[Keys.AMBIENT_TILT_ENABLED] ?: true,
        glassStrengthRaw = this[Keys.GLASS_STRENGTH] ?: "",
        foodLogSortOrderRaw = this[Keys.FOOD_LOG_SORT_ORDER] ?: "standard",
        weekStartsOnMonday = this[Keys.WEEK_STARTS_MONDAY] ?: true,
        weekStartDay = app.chompass.models.WeekStartDay.fromStorage(
            this[Keys.WEEK_START_DAY],
            this[Keys.WEEK_STARTS_MONDAY],
        ),
        progressDefaultRangeId = this[Keys.PROGRESS_DEFAULT_RANGE_ID] ?: "1W",
        progressMeasurementSites = this[Keys.PROGRESS_MEASUREMENT_SITES] ?: emptySet(),
        progressNutrientAverages = this[Keys.PROGRESS_NUTRIENT_AVERAGES] ?: false,
        progressNutrientAveragesSelection =
            this[Keys.PROGRESS_NUTRIENT_AVERAGES_SELECTION]
                ?.let(HomeTopNutrient::normalizeAveragesSelectionStorage)
                ?: HomeTopNutrient.DefaultAveragesStorage,
        progressShowGoalRule = this[Keys.PROGRESS_SHOW_GOAL_RULE] ?: true,
        progressHiddenTrackedItems = this[Keys.PROGRESS_HIDDEN_TRACKED_ITEMS] ?: emptySet(),

        userContext = this[Keys.USER_CONTEXT].orEmpty(),
        aiReadTimeoutSeconds = clampAiReadTimeoutSeconds(
            this[Keys.AI_READ_TIMEOUT_SECONDS] ?: DEFAULT_AI_READ_TIMEOUT_SECONDS
        ),
        servingUnitInferenceMode = ServingUnitInferenceMode.fromStorage(this[Keys.SERVING_UNIT_INFERENCE_MODE]),
        heuristicServingUnitSettings = this[Keys.HEURISTIC_SERVING_UNIT_SETTINGS]?.let {
            runCatching { json.decodeFromString(HeuristicServingUnitSettings.serializer(), it) }.getOrNull()
        } ?: HeuristicServingUnitSettings.Default,
        fallbackEnabled = this[Keys.FALLBACK_ENABLED] ?: true,
        geminiGoogleSearchEnabled = this[Keys.GEMINI_GOOGLE_SEARCH_ENABLED] ?: false,
        openRouterReasoningEffort = OpenRouterReasoningEffort.fromStorage(this[Keys.OPENROUTER_REASONING_EFFORT]),
        goalRecalcTier = GoalRecalcTierOverride.fromStorage(this[Keys.GOAL_RECALC_TIER]),
        mealConstituentsEnabled = this[Keys.MEAL_CONSTITUENTS_ENABLED] ?: true,
        fillMissingRemindersEnabled = this[Keys.FILL_MISSING_BANNER_DISABLED] != true,
        foodSearchOpenFoodFactsEnabled = this[Keys.FOOD_SEARCH_OFF_ENABLED] ?: true,
        foodSearchUsdaEnabled = this[Keys.FOOD_SEARCH_USDA_ENABLED] ?: true,
        foodSearchSwissEnabled = this[Keys.FOOD_SEARCH_SWISS_ENABLED] ?: true,
        offlineIndexWifiOnly = this[Keys.OFFLINE_INDEX_WIFI_ONLY] ?: true,
        skipPhotoNotePrompt = this[Keys.SKIP_PHOTO_NOTE_PROMPT] ?: false,
        optionalNutrientGoals = run {
            // WS5: the legacy tracker daily limit (caffeineDailyLimitMg) was an
            // alias of the optional caffeine goal. A customized legacy value
            // wins once over the still-default goal; the persisted write+drop
            // happens in PreferencesStore.migrateCaffeineDailyLimitIfNeeded().
            val stored = this[Keys.OPTIONAL_NUTRIENT_GOALS]?.let {
                runCatching { json.decodeFromString(OptionalNutrientGoals.serializer(), it) }.getOrNull()
            } ?: OptionalNutrientGoals.Default
            val legacy = this[Keys.CAFFEINE_DAILY_LIMIT_MG]
            if (legacy != null && legacy != OptionalNutrient.CAFFEINE.defaultGoal &&
                stored.caffeine == OptionalNutrient.CAFFEINE.defaultGoal
            ) {
                stored.copy(caffeine = legacy)
            } else {
                stored
            }
        },
        homeDisplay = HomeDisplayPreferences(
            nutrientCardCount = nutrients.size,
            homeTopNutrients = nutrients,
            showSteps = this[Keys.HOME_SHOW_STEPS] ?: false,
            showActiveCalories = this[Keys.HOME_SHOW_ACTIVE_CALORIES] ?: false,
            stepGoal = this[Keys.HOME_STEP_GOAL] ?: HomeDisplayPreferences.DEFAULT_STEP_GOAL,
            calorieDisplayMode = HomeCalorieDisplayMode.fromStorage(this[Keys.HOME_CALORIE_DISPLAY_MODE]),
            fullCreditActiveBurn = this[Keys.HOME_CALORIE_FULL_CREDIT] ?: false,
            calorieHeroLayout = HomeCalorieHeroLayout.fromStorage(this[Keys.HOME_CALORIE_HERO_LAYOUT]),
            macroCardLayout = HomeMacroCardLayout.fromStorage(this[Keys.HOME_MACRO_CARD_LAYOUT]),
            fullNutrientNames = this[Keys.HOME_SLIM_FULL_NAMES] ?: false,
            foodLogLayout = HomeFoodLogLayout.fromStorage(this[Keys.HOME_FOOD_LOG_LAYOUT]),
            foodLogMacroChips = FoodLogMacroChip.fromStorage(this[Keys.FOOD_LOG_MACRO_CHIPS]),
            trackerPosition = HomeTrackerPosition.fromStorage(this[Keys.HOME_TRACKER_POSITION]),
        ),
        mealSchedule = mealCatalog.toLegacySchedule(),
        mealCatalog = mealCatalog,
        lastRecalcGoalSignature = this[Keys.LAST_RECALC_GOAL_SIGNATURE],
        lastRecalcSignatureVersion = this[Keys.LAST_RECALC_SIGNATURE_VERSION] ?: 0,
    )
}
