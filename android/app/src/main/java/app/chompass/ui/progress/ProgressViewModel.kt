package app.chompass.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.chompass.data.DeletedBodyFat
import app.chompass.data.DeletedWeight
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import android.util.Log
import app.chompass.AppContainer
import app.chompass.data.aggregateFoodEntriesByDay
import app.chompass.models.BodyFatEntry
import app.chompass.models.BodyCompositionEntry
import app.chompass.models.BodyMeasurement
import app.chompass.models.DailyFoodTotals
import app.chompass.models.HomeTopNutrient
import app.chompass.models.FoodEntry
import app.chompass.scale.ScaleSyncState
import app.chompass.models.CaffeineEntry
import app.chompass.models.NicotineEntry
import app.chompass.models.WaterEntry
import app.chompass.models.GoalJournalEntry
import app.chompass.models.MacroPlanResolver
import app.chompass.models.UserProfile
import app.chompass.models.OptionalNutrientGoals
import app.chompass.models.UnitFormat
import app.chompass.models.WeightEntry
import app.chompass.ui.components.splitDecimalParts
import app.chompass.services.health.DailyActivity
import app.chompass.services.health.DailyWellness
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

data class WeightSummaryStats(
    val currentKg: Double? = null,
    val netChangeKg: Double = 0.0,
    val averageKg: Double = 0.0
)

data class BodyFatSummaryStats(
    val currentFraction: Double? = null,
    val netChangePercent: Double = 0.0,
    val averagePercent: Double = 0.0
)

/** #75: one Progress averages row — range mean of a selected non-macro nutrient. */
data class NutrientAverage(
    val nutrient: HomeTopNutrient,
    val avg: Double,
    val goal: Int,
)

enum class TrackedItemType(val storageId: String) {
    WATER("water"),
    NICOTINE("nicotine"),
    CAFFEINE("caffeine");

}

data class TrackedItemAverage(
    val type: TrackedItemType,
    val average: Double,
    val loggedDays: Int,
)

data class ProgressUiState(
    /** True after the first full combine emission delivered repository data. */
    val dataLoaded: Boolean = false,
    val weightCount: Int = 0,
    val bodyFatCount: Int = 0,
    val latestWeightKg: Double? = null,
    val latestBodyFatFraction: Double? = null,
    val profile: UserProfile? = null,
    val weightUnit: String = "kg",
    val timeRange: TimeRange = TimeRange.WEEK,
    val filteredWeights: List<WeightEntry> = emptyList(),
    val filteredBodyFats: List<BodyFatEntry> = emptyList(),
    /** Body-measurement snapshots inside the selected range, date-sorted (for the plot cards). */
    val filteredMeasurements: List<BodyMeasurement> = emptyList(),
    /** Scale composition rows inside the selected range, date-sorted (for the plot cards). */
    val filteredCompositions: List<BodyCompositionEntry> = emptyList(),
    /** True when any composition row ever carried muscle mass (any date, not just the
     *  selected range) — the weight-based muscle estimate stays hidden in that case. */
    val hasMeasuredMuscle: Boolean = false,
    /** Sites with a Progress-tab trend plot enabled in Customize Progress; empty = plots off. */
    val measurementSites: Set<BodyMeasurement.Site> = emptySet(),
    /** One [CalorieSlot] per calendar day in range — logged kcal, untracked
     *  dash, or an honest gap; the calorie chart's axis. */
    val calorieSlots: List<CalorieSlot> = emptyList(),
    /** Mean over complete logged days with a positive total (today excluded). Null if none. */
    val calorieAverage: Int? = null,
    /**
     * Calorie goal rule for the selected range (#60 phase 3): the journaled
     * range average (MACRO-CYCLE-D) when journal days exist, else the current
     * profile target (plan-off behavior, unchanged). 2000 mirrors the old
     * profile-null fallback.
     */
    val calorieGoal: Int = 2000,
    /** Range macro goals (journal average, current-target fallback) for the % rows. */
    val proteinGoal: Int = 0,
    val carbsGoal: Int = 0,
    val fatGoal: Int = 0,
    /** Per-day calorie targets for the logged bars (journal-first; live-resolve fallback). */
    val dailyCalorieGoals: Map<LocalDate, Int> = emptyMap(),
    val macroAverages: Triple<Double, Double, Double> = Triple(0.0, 0.0, 0.0),
    /**
     * #75: one row per nutrient selected in Customize Progress, canonical
     * HomeTopNutrient order; empty when nothing is selected (card hidden).
     */
    val nutrientAverages: List<NutrientAverage> = emptyList(),
    val showNutrientAverages: Boolean = false,
    /** Codeberg #190: show the goal line in the weight chart; default on. */
    val showGoalRule: Boolean = true,
    /** Daily averages for available trackers in the selected range, empty when all are hidden. */
    val trackerAverages: List<TrackedItemAverage> = emptyList(),

    val weightStats: WeightSummaryStats = WeightSummaryStats(),
    val bodyFatStats: BodyFatSummaryStats = BodyFatSummaryStats(),
    /** ISO dates marked not tracked (#106) inside the range — lane dashes + bar filter. */
    val untrackedDays: Set<String> = emptySet(),
    /** ISO date -> resolved day-type profile id for the marker lanes (UI-UX §10). */
    val dayTypeByDay: Map<String, String> = emptyMap(),
    /** Unified body overlay: series keys currently shown ("weight", "bodyfat", site ids). */
    val selectedBodySeries: Set<String> = setOf(OVERLAY_KEY_WEIGHT),
    /** Calorie-card metric overlay: "off" | "weight" | "bodyfat". */
    val calorieOverlay: String = "off",
    /** Range adherence rollup; null when the range has no complete logged days. */
    val adherence: AdherenceSummary? = null,
    val goalReached: Boolean = false
)

private data class BaseProgressData(
    val profile: UserProfile?,
    val entries: List<WeightEntry>,
    val bodyFatEntries: List<BodyFatEntry>,
    val bodyMeasurements: List<BodyMeasurement>,
    /** Scale composition rows (bone / water / muscle / lean / visceral), all dates. */
    val compositions: List<BodyCompositionEntry> = emptyList(),
    /** Site storage ids with a Progress-tab plot enabled (empty = off). */
    val measurementSites: Set<String> = emptySet(),
    /** Per-day goal journal (#60): frozen actual targets behind the range goals + bars. */
    val goalJournal: List<GoalJournalEntry> = emptyList(),
    val optionalGoals: OptionalNutrientGoals = OptionalNutrientGoals.Default,
    val showNutrientAverages: Boolean = false,
    /** #75: nutrients the averages card shows, canonical order (macros excluded). */
    val averagesSelection: List<HomeTopNutrient> =
        HomeTopNutrient.averagesSelectionFromStorage(HomeTopNutrient.DefaultAveragesStorage),
    val waterTrackingEnabled: Boolean = false,
    val nicotineTrackingEnabled: Boolean = false,
    val caffeineTrackingEnabled: Boolean = false,
    val waterEntries: List<WaterEntry> = emptyList(),
    val nicotineEntries: List<NicotineEntry> = emptyList(),
    val caffeineEntries: List<CaffeineEntry> = emptyList(),
    val hiddenTrackedItems: Set<String> = emptySet(),
)

class ProgressViewModel(private val container: AppContainer) : ViewModel() {
    private val _ui = MutableStateFlow(ProgressUiState())
    val ui: StateFlow<ProgressUiState> = _ui.asStateFlow()
    private val timeRange = MutableStateFlow(TimeRange.WEEK)
    private val goalReached = MutableStateFlow(false)

    /** Last 7 days of Health Connect steps + exercise (today included). Kept
     *  outside [ui] — it's a one-shot suspend read against Health Connect, not
     *  part of the reactive DataStore combine. Empty when Health Connect is off,
     *  unavailable, or activity read permissions weren't granted. */
    private val _activity = MutableStateFlow<List<DailyActivity>>(emptyList())
    val activity: StateFlow<List<DailyActivity>> = _activity.asStateFlow()

    /** Last 7 days of Health Connect sleep / resting HR / hydration (today included).
     *  Same one-shot suspend read as [activity]; empty when Health Connect is off,
     *  unavailable, or no wellness read permission was granted. */
    private val _wellness = MutableStateFlow<List<DailyWellness>>(emptyList())
    val wellness: StateFlow<List<DailyWellness>> = _wellness.asStateFlow()

    /** Native BLE scale sync (vendored openScale drivers). One run at a time;
     *  entries land through the normal repository Flows, so no extra refresh.
     *  The run itself is hosted by [app.chompass.scale.ScaleSyncService] (a
     *  connectedDevice foreground service), so it survives the sheet and the
     *  screen turning off; this method only starts that host. */
    val scaleSyncState: StateFlow<ScaleSyncState> = container.scaleSyncController.state

    fun startScaleSync(context: android.content.Context) {
        app.chompass.scale.ScaleSyncService.start(context)
    }

    fun cancelScaleSync() {
        container.scaleSyncController.cancel()
    }

    fun onScaleUserSelected(scaleIndex: Int) {
        container.scaleSyncController.onUserSelected(scaleIndex)
    }

    fun onScaleConsentEntered(consent: Int) {
        container.scaleSyncController.onConsentEntered(consent)
    }

    init {
        viewModelScope.launch {
            val lastViewed = container.prefs.progressLastRangeId.first()
            val defaultId = container.prefs.progressDefaultRangeId.first()
            timeRange.value = TimeRange.resolve(lastViewed, defaultId)
        }
        viewModelScope.launch {
            if (container.prefs.healthConnectEnabled.first() &&
                container.health.isAvailable()
            ) {
                if (container.health.hasActivityRead()) {
                    _activity.value = container.health.readDailyActivity(days = 7)
                }
                if (container.health.hasWellnessRead()) {
                    _wellness.value = container.health.readDailyWellness(days = 7)
                }
            }
        }
        combine(
            container.profileRepository.profile,
            container.weightRepository.entries,
            container.bodyFatRepository.entries,
            combine(
                container.bodyMeasurementRepository.entries,
                container.bodyCompositionRepository.entries,
                container.prefs.progressMeasurementSites,
            ) { measures, compositions, sites -> Triple(measures, compositions, sites) },
            combine(
                combine(
                    container.prefs.waterTrackingEnabled,
                    container.prefs.nicotineTrackingEnabled,
                    container.prefs.caffeineTrackingEnabled,
                ) { water, nicotine, caffeine -> Triple(water, nicotine, caffeine) },
                combine(
                    container.waterRepository.entries,
                    container.nicotineRepository.entries,
                    container.caffeineRepository.entries,
                ) { water, nicotine, caffeine -> Triple(water, nicotine, caffeine) },
                container.prefs.progressHiddenTrackedItems,
            ) { enabled, entries, hidden -> Triple(enabled, entries, hidden) },
        ) { profile, weights, bodyFats, bodyExtras, trackerExtras ->
            val (measures, compositions, measurementSites) = bodyExtras
            val (enabled, entries, hiddenTrackedItems) = trackerExtras
            BaseProgressData(
                profile = profile,
                entries = weights,
                bodyFatEntries = bodyFats,
                bodyMeasurements = measures,
                compositions = compositions,
                measurementSites = measurementSites,
                waterTrackingEnabled = enabled.first,
                nicotineTrackingEnabled = enabled.second,
                caffeineTrackingEnabled = enabled.third,
                waterEntries = entries.first,
                nicotineEntries = entries.second,
                caffeineEntries = entries.third,
                hiddenTrackedItems = hiddenTrackedItems,
            )
        }.let { base ->
            combine(
                base,
                container.prefs.goalJournal,
                container.prefs.optionalNutrientGoals,
                container.prefs.progressNutrientAverages,
                container.prefs.progressNutrientAveragesSelection,
            ) { b, journal, goals, showMicros, averagesSelection ->
                b.copy(
                    goalJournal = journal,
                    optionalGoals = goals,
                    showNutrientAverages = showMicros,
                    averagesSelection =
                        HomeTopNutrient.averagesSelectionFromStorage(averagesSelection),
                )
            }

        }.let { baseData ->
            combine(
                baseData,
                container.prefs.weightUnit,
                timeRange,
                goalReached,
                combine(
                    container.prefs.progressOverlaySeries,
                    container.prefs.progressCalorieOverlay,
                    container.prefs.progressShowGoalRule,
                ) { series, calorie, showGoalRule ->
                    Triple(series, calorie, showGoalRule)
                },
            ) { base, weightUnit, selectedRange, showGoalReached, overlayPrefs ->
                ProgressRangeInputs(
                    base = base,
                    weightUnit = weightUnit,
                    selectedRange = selectedRange,
                    showGoalReached = showGoalReached,
                    overlaySeriesPref = overlayPrefs.first,
                    calorieOverlayPref = overlayPrefs.second,
                    showGoalRule = overlayPrefs.third,
                )
            }.flatMapLatest { inputs ->
                val (start, end) = inputs.selectedRange.dateRange()
                // Daily aggregates (flippidity C.1): one small row per logged
                // day from the aggregate cache instead of the year of FoodEntry
                // rows — All-range compute never holds the full diary in memory.
                combine(
                    container.foodRepository.dailyTotalsBetween(start, end),
                    container.prefs.untrackedDays,
                ) { totals, untracked ->
                    ProgressSnapshot(
                        base = inputs.base,
                        dailyTotals = totals,
                        weightUnit = inputs.weightUnit,
                        selectedRange = inputs.selectedRange,
                        showGoalReached = inputs.showGoalReached,
                        untrackedDays = untracked,
                        overlaySeriesPref = inputs.overlaySeriesPref,
                        calorieOverlayPref = inputs.calorieOverlayPref,
                        showGoalRule = inputs.showGoalRule,
                    )
                }
            }.mapLatest { snapshot ->
                withContext(Dispatchers.Default) {
                    app.chompass.services.PerfLog.measure(
                        "progress",
                        "rangeChange",
                        "range=${snapshot.selectedRange.storageId} foods=${snapshot.dailyTotals.size} weights=${snapshot.base.entries.size}",
                    ) { snapshot.toUiState() }
                }
            }.onEach { _ui.value = it }.launchIn(viewModelScope)
        }
    }

    fun addWeight(kg: Double) {
        addWeightAt(kg, Instant.now())
    }

    fun addWeightAt(kg: Double, at: Instant) {
        viewModelScope.launch {
            val parts = splitDecimalParts(kg, 30, 250)
            Log.i(
                "ChompassWeight",
                "save raw=$kg bits=${kg.toBits()} stored=${UnitFormat.roundKgToHundredths(kg)} wheel=${parts.first}.${parts.second} at=$at",
            )
            val event = container.weightRepository.addEntry(WeightEntry(weightKg = kg, date = at))
            if (event != null) {
                goalReached.value = true
                if (container.prefs.notificationsEnabled.first() &&
                    container.prefs.goalReachedNotificationsEnabled.first()
                ) {
                    container.notifications.showGoalReached()
                }
            }
        }
    }

    /** Deletes of this session by entry id: what their Undo needs to restore exactly. */
    private val weightDeletes = mutableMapOf<UUID, Deferred<DeletedWeight?>>()
    private val bodyFatDeletes = mutableMapOf<UUID, Deferred<DeletedBodyFat?>>()

    fun deleteWeight(id: UUID) {
        weightDeletes[id] = viewModelScope.async { container.weightRepository.deleteEntry(id) }
    }

    /** Undo of [deleteWeight]. Waits for the delete, so the two never interleave. */
    fun restoreWeight(id: UUID) {
        val delete = weightDeletes.remove(id) ?: return
        viewModelScope.launch { delete.await()?.let { container.weightRepository.restoreEntry(it) } }
    }

    fun addBodyFat(fraction: Double) {
        addBodyFatAt(fraction, Instant.now())
    }

    fun addBodyFatAt(fraction: Double, at: Instant) {
        viewModelScope.launch {
            // Explicit user entry: bypasses the import spike guard for the profile.
            container.bodyFatRepository.addEntry(
                BodyFatEntry(bodyFatFraction = fraction, date = at),
                forceProfile = true,
            )
        }
    }

    fun deleteBodyFat(id: UUID) {
        bodyFatDeletes[id] = viewModelScope.async { container.bodyFatRepository.deleteEntry(id) }
    }

    /** Undo of [deleteBodyFat]. */
    fun restoreBodyFat(id: UUID) {
        val delete = bodyFatDeletes.remove(id) ?: return
        viewModelScope.launch { delete.await()?.let { container.bodyFatRepository.restoreEntry(it) } }
    }

    fun addBodyMeasurement(entry: BodyMeasurement) {
        viewModelScope.launch { container.bodyMeasurementRepository.addEntry(entry) }
    }

    /** One-site edit from the Progress body card's `+` action (today's snapshot). */
    fun setBodyMeasurement(site: BodyMeasurement.Site, cm: Double?) {
        viewModelScope.launch { container.bodyMeasurementRepository.setValue(site, cm) }
    }

    fun deleteBodyMeasurement(id: UUID) {
        viewModelScope.launch { container.bodyMeasurementRepository.deleteEntry(id) }
    }

    /** Scale-metrics log from the Progress composition card (per-day upsert). */
    fun addBodyComposition(entry: BodyCompositionEntry) {
        viewModelScope.launch { container.bodyCompositionRepository.upsert(entry) }
    }

    fun deleteBodyComposition(id: UUID) {
        viewModelScope.launch { container.bodyCompositionRepository.deleteEntry(id) }
    }

    fun dismissGoalReached() {
        goalReached.value = false
    }

    fun setTimeRange(range: TimeRange) {
        timeRange.value = range
        viewModelScope.launch {
            container.prefs.setProgressLastRangeId(range.storageId)
        }
    }

    /**
     * Toggles one series on the unified body overlay chart — weight included,
     * every chip is a symmetric on/off — persisted as a single atomic edit
     * (no read-modify-write race between rapid taps).
     */
    fun toggleBodySeries(key: String) {
        viewModelScope.launch {
            container.prefs.toggleProgressOverlaySeriesKey(key)
        }
    }

    /** Calorie-card metric overlay: "off" | "weight" | "bodyfat". */
    fun setCalorieOverlay(value: String) {
        viewModelScope.launch { container.prefs.setProgressCalorieOverlay(value) }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ProgressViewModel(container) as T
    }
}

private data class ProgressRangeInputs(
    val base: BaseProgressData,
    val weightUnit: String,
    val selectedRange: TimeRange,
    val showGoalReached: Boolean,
    val overlaySeriesPref: Set<String>?,
    val calorieOverlayPref: String?,
    val showGoalRule: Boolean,
)

private data class ProgressSnapshot(
    val base: BaseProgressData,
    /** Per-day totals from the aggregates cache (flippidity C.1), range-filtered. */
    val dailyTotals: List<DailyFoodTotals>,
    val weightUnit: String,
    val selectedRange: TimeRange,
    val showGoalReached: Boolean,
    val untrackedDays: Set<String> = emptySet(),
    /** Unified body overlay selection; null = apply the data-dependent default. */
    val overlaySeriesPref: Set<String>? = null,
    /** Calorie-card metric overlay; null = apply the data-dependent default. */
    val calorieOverlayPref: String? = null,
    /** Codeberg #190: show the goal line in the weight chart; default on. */
    val showGoalRule: Boolean = true,
)

private fun ProgressSnapshot.toUiState(anchorDate: LocalDate = LocalDate.now()): ProgressUiState {
    val zone = ZoneId.systemDefault()
    val (rangeStart, rangeEnd) = selectedRange.instantRange(zone, today = anchorDate)
    val filteredWeights = base.entries
        .asSequence()
        .filter { it.date in rangeStart..rangeEnd }
        .sortedBy { it.date }
        .toList()
    val filteredBodyFats = base.bodyFatEntries
        .asSequence()
        .filter { it.date in rangeStart..rangeEnd }
        .sortedBy { it.date }
        .toList()
    val filteredMeasurements = base.bodyMeasurements
        .asSequence()
        .filter { it.date in rangeStart..rangeEnd }
        .sortedBy { it.date }
        .toList()
    val filteredCompositions = base.compositions
        .asSequence()
        .filter { it.date in rangeStart..rangeEnd }
        .sortedBy { it.date }
        .toList()
    val foodByDay = dailyTotals
        .filter { it.date.toString() !in untrackedDays }
        .associate { it.date to it }
    val (rangeStartDay, rangeEndDay) = selectedRange.dateRange(anchorDate)
    val waterByDay = mutableMapOf<LocalDate, Double>()
    val nicotineByDay = mutableMapOf<LocalDate, Double>()
    val caffeineByDay = mutableMapOf<LocalDate, Double>()
    fun MutableMap<LocalDate, Double>.add(day: LocalDate, amount: Double) {
        if (amount > 0 && day in rangeStartDay..rangeEndDay && day.toString() !in untrackedDays) {
            this[day] = getOrDefault(day, 0.0) + amount
        }
    }
    base.waterEntries.forEach { waterByDay.add(it.date.atZone(zone).toLocalDate(), it.milliliters.toDouble()) }
    base.nicotineEntries.forEach { nicotineByDay.add(it.date.atZone(zone).toLocalDate(), it.count.toDouble()) }
    base.caffeineEntries.forEach { caffeineByDay.add(it.date.atZone(zone).toLocalDate(), it.mg) }
    foodByDay.forEach { (day, totals) -> caffeineByDay.add(day, totals.caffeine) }
    fun dailyAverage(byDay: Map<LocalDate, Double>): Pair<Double, Int> {
        val amounts = byDay.values.filter { it > 0 }
        return if (amounts.isEmpty()) 0.0 to 0 else amounts.average() to amounts.size
    }
    val availableTrackers = buildList {
        if (base.waterTrackingEnabled || base.waterEntries.isNotEmpty()) add(TrackedItemType.WATER)
        if (base.nicotineTrackingEnabled || base.nicotineEntries.isNotEmpty()) add(TrackedItemType.NICOTINE)
        if (base.caffeineTrackingEnabled || base.caffeineEntries.isNotEmpty()) add(TrackedItemType.CAFFEINE)
    }.filter { it.storageId !in base.hiddenTrackedItems }
    val trackerAverages = buildList {
        fun addAverage(type: TrackedItemType, byDay: Map<LocalDate, Double>) {
            val (average, days) = dailyAverage(byDay)
            add(TrackedItemAverage(type, average, days))
        }
        if (TrackedItemType.WATER in availableTrackers) addAverage(TrackedItemType.WATER, waterByDay)
        if (TrackedItemType.NICOTINE in availableTrackers) addAverage(TrackedItemType.NICOTINE, nicotineByDay)
        if (TrackedItemType.CAFFEINE in availableTrackers) addAverage(TrackedItemType.CAFFEINE, caffeineByDay)
    }
    // "All" spans from the first logged day to today, not the fixed 10-year
    // window — an axis padded with years of empty slots read as a broken
    // range. Fixed ranges keep their windows.
    val chartStartDay = if (selectedRange == TimeRange.ALL_TIME) {
        foodByDay.keys.minOrNull() ?: rangeStartDay
    } else {
        rangeStartDay
    }
    val calorieSlots = buildCalorieSlots(
        start = chartStartDay,
        end = rangeEndDay,
        logged = foodByDay.mapValues { (_, aggregate) -> aggregate.calories },
        untracked = untrackedDays,
    )
    // Average stays on the same complete logged days the old dropped-zero
    // series used (today excluded; untracked days never reach [foodByDay]).
    val completeCalorieDays = calorieSlots.filter { it.day < anchorDate && (it.kcal ?: 0) > 0 }
    val calorieAverage = if (completeCalorieDays.isEmpty()) {
        null
    } else {
        completeCalorieDays.sumOf { it.kcal ?: 0 } / completeCalorieDays.size
    }
    val completeFoodByDay = foodByDay.filterKeys { it < anchorDate }
    val macroAverages: Triple<Double, Double, Double>
    if (completeFoodByDay.isEmpty()) {
        macroAverages = Triple(0.0, 0.0, 0.0)
    } else {
        val days = completeFoodByDay.size.toDouble()
        val protein = completeFoodByDay.values.sumOf { it.protein } / days
        val carbs = completeFoodByDay.values.sumOf { it.carbs } / days
        val fat = completeFoodByDay.values.sumOf { it.fat } / days
        macroAverages = Triple(protein, carbs, fat)
    }
    // #75: per-nutrient range means over the same complete days the macro
    // card uses, from the aggregate cache (never the per-entry diary).
    val nutrientAverages = base.averagesSelection.map { nutrient ->
        val avg = if (completeFoodByDay.isEmpty()) {
            0.0
        } else {
            completeFoodByDay.values.sumOf { it.amountOf(nutrient) } / completeFoodByDay.size
        }
        NutrientAverage(nutrient, avg, nutrient.goal(null, base.profile, base.optionalGoals))
    }
    // #60 phase 3: range goals = journaled average (MACRO-CYCLE-D, gaps
    // skipped) with the current profile target as fallback — no more "current
    // target painted over all history" once day types exist. Per-bar goals are
    // journal-first per day (resolver fallback for gaps), so a logged rest day
    // under a training-day rule line still colors correctly.
    val baseTargets = base.profile?.let { MacroPlanResolver.baseTargets(it) }
    val rangeTargets = MacroPlanResolver.journalAverage(base.goalJournal, rangeStartDay, rangeEndDay)
        ?: baseTargets
    val journalByDate = MacroPlanResolver.journalByDate(base.goalJournal)
    val dailyCalorieGoals = calorieSlots
        .filter { it.kcal != null }
        .associate { slot ->
            slot.day to MacroPlanResolver
                .targetsForJournaled(journalByDate, base.profile, slot.day, anchorDate)
                .targets.calories
        }
    // Marker-lane inputs: one resolver pass per day in range (pure math).
    val dayTypeByDay = mutableMapOf<String, String>()
    val dayTypeNameByDay = mutableMapOf<String, String>()
    var dayTypeDay = chartStartDay
    while (!dayTypeDay.isAfter(rangeEndDay)) {
        val resolved = MacroPlanResolver
            .targetsForJournaled(journalByDate, base.profile, dayTypeDay, anchorDate)
        resolved.profileId?.let { id ->
            val key = dayTypeDay.toString()
            dayTypeByDay[key] = id
            resolved.profileName?.let { name -> dayTypeNameByDay[key] = name }
        }
        dayTypeDay = dayTypeDay.plusDays(1)
    }
    return ProgressUiState(
        dataLoaded = true,
        profile = base.profile,
        weightCount = base.entries.size,
        bodyFatCount = base.bodyFatEntries.size,
        latestWeightKg = base.entries.maxByOrNull { it.date }?.weightKg,
        latestBodyFatFraction = base.bodyFatEntries.maxByOrNull { it.date }?.bodyFatFraction,
        weightUnit = weightUnit,
        timeRange = selectedRange,
        filteredWeights = filteredWeights,
        filteredBodyFats = filteredBodyFats,
        filteredMeasurements = filteredMeasurements,
        filteredCompositions = filteredCompositions,
        hasMeasuredMuscle = base.compositions.any { it.muscleMassKg != null },
        measurementSites = base.measurementSites.mapNotNull { BodyMeasurement.Site.fromStorageId(it) }.toSet(),
        calorieSlots = calorieSlots,
        calorieAverage = calorieAverage,
        calorieGoal = rangeTargets?.calories ?: 2000,
        proteinGoal = rangeTargets?.proteinG ?: 0,
        carbsGoal = rangeTargets?.carbsG ?: 0,
        fatGoal = rangeTargets?.fatG ?: 0,
        dailyCalorieGoals = dailyCalorieGoals,
        macroAverages = macroAverages,
        nutrientAverages = nutrientAverages,
        showNutrientAverages = base.showNutrientAverages,
        showGoalRule = showGoalRule,
        trackerAverages = trackerAverages,
        untrackedDays = untrackedDays,
        dayTypeByDay = dayTypeByDay,

        weightStats = filteredWeights.toWeightStats(),
        bodyFatStats = filteredBodyFats.toBodyFatStats(),
        selectedBodySeries = overlaySeriesPref
            ?: buildSet {
                add(OVERLAY_KEY_WEIGHT)
                if (filteredBodyFats.isNotEmpty()) add(OVERLAY_KEY_BODY_FAT)
            },
        calorieOverlay = calorieOverlayPref
            ?: if (filteredWeights.isNotEmpty()) "weight" else "off",
        adherence = ProgressAdherence
            .computeAdherence(
                slots = calorieSlots,
                goals = dailyCalorieGoals,
                dayTypeByDay = dayTypeByDay,
                dayTypeNameByDay = dayTypeNameByDay,
                untrackedDays = untrackedDays,
                phases = base.profile?.goalPhases.orEmpty(),
                range = chartStartDay..rangeEndDay,
                today = anchorDate,
            )
            .takeIf { it.loggedDays > 0 },
        goalReached = showGoalReached
    )
}

private fun TimeRange.instantRange(zone: ZoneId, today: LocalDate = LocalDate.now()): Pair<Instant, Instant> {
    val (startDate, endDate) = dateRange(today)
    val start = startDate.atStartOfDay(zone).toInstant()
    val end = endDate.atTime(23, 59, 59).atZone(zone).toInstant()
    return start to end
}

private fun List<WeightEntry>.toWeightStats(): WeightSummaryStats {
    if (isEmpty()) return WeightSummaryStats()
    val first = first()
    val last = last()
    return WeightSummaryStats(
        currentKg = last.weightKg,
        netChangeKg = last.weightKg - first.weightKg,
        averageKg = map { it.weightKg }.average()
    )
}

private fun List<BodyFatEntry>.toBodyFatStats(): BodyFatSummaryStats {
    if (isEmpty()) return BodyFatSummaryStats()
    val first = first()
    val last = last()
    return BodyFatSummaryStats(
        currentFraction = last.bodyFatFraction,
        netChangePercent = last.bodyFatPercent - first.bodyFatPercent,
        averagePercent = map { it.bodyFatPercent }.average()
    )
}

/** Builds Progress UI state for screenshot previews with a fixed anchor date. */
internal fun buildProgressPreviewUiState(
    profile: UserProfile?,
    weights: List<WeightEntry>,
    bodyFatEntries: List<BodyFatEntry>,
    foods: List<FoodEntry>,
    timeRange: TimeRange,
    anchorDate: LocalDate,
    weightUnit: String = "kg",
    bodyMeasurements: List<BodyMeasurement> = emptyList(),
    measurementSites: Set<BodyMeasurement.Site> = emptySet(),
    goalJournal: List<GoalJournalEntry> = emptyList(),
    /** #75: which nutrients the averages card shows; default = the original trio. */
    averagesSelection: Collection<String> = HomeTopNutrient.DefaultAveragesStorage,
    /** Tracker inputs for preview parity with the live snapshot. */
    waterTrackingEnabled: Boolean = false,
    nicotineTrackingEnabled: Boolean = false,
    caffeineTrackingEnabled: Boolean = false,
    waterEntries: List<WaterEntry> = emptyList(),
    nicotineEntries: List<NicotineEntry> = emptyList(),
    caffeineEntries: List<CaffeineEntry> = emptyList(),
    hiddenTrackedItems: Set<String> = emptySet(),
    /** Sample untracked days for preview parity with the live snapshot. */
    untrackedDays: Set<String> = emptySet(),
): ProgressUiState {
    // Same range filter the old per-entry grouping applied inside toUiState:
    // previews receive full-history lists and must not count days outside
    // the selected range, so scope before aggregating.
    val (rangeStart, rangeEnd) = timeRange.instantRange(ZoneId.systemDefault(), today = anchorDate)
    return ProgressSnapshot(
        base = BaseProgressData(
            profile = profile,
            entries = weights,
            bodyFatEntries = bodyFatEntries,
            bodyMeasurements = bodyMeasurements,
            measurementSites = measurementSites.map { it.storageId }.toSet(),
            goalJournal = goalJournal,
            averagesSelection = HomeTopNutrient.averagesSelectionFromStorage(averagesSelection),
            waterTrackingEnabled = waterTrackingEnabled,
            nicotineTrackingEnabled = nicotineTrackingEnabled,
            caffeineTrackingEnabled = caffeineTrackingEnabled,
            waterEntries = waterEntries,
            nicotineEntries = nicotineEntries,
            caffeineEntries = caffeineEntries,
            hiddenTrackedItems = hiddenTrackedItems,
        ),
        dailyTotals = aggregateFoodEntriesByDay(
            foods.filter { it.timestamp in rangeStart..rangeEnd }
        ),
        weightUnit = weightUnit,
        selectedRange = timeRange,
        showGoalReached = false,
        untrackedDays = untrackedDays,
    ).toUiState(anchorDate)
}
