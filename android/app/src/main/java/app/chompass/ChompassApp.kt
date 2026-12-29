package app.chompass

import android.app.Application
import android.os.Build
import android.util.Log
import app.chompass.data.AnalysisQueueStore
import app.chompass.data.BodyFatRepository
import app.chompass.data.BodyCompositionRepository
import app.chompass.data.BodyMeasurementRepository
import app.chompass.data.ChatRepository
import app.chompass.data.FastingRepository
import app.chompass.data.FoodRepository
import app.chompass.data.KeyStore
import app.chompass.data.ManualActiveRepository
import app.chompass.data.CaffeineRepository
import app.chompass.scale.ScaleSyncController
import app.chompass.data.NicotineRepository
import app.chompass.data.NotesRepository
import app.chompass.data.PreferencesStore
import app.chompass.data.ProfileRepository
import app.chompass.data.RecipeRepository
import app.chompass.data.WaterRepository
import app.chompass.data.WeatherRepository
import app.chompass.data.WeightRepository
import app.chompass.models.AIProvider
import app.chompass.models.CurrentMealCatalog
import app.chompass.models.CurrentMealSchedule
import app.chompass.models.UserProfile
import app.chompass.services.AdaptiveGoalResult
import app.chompass.services.AdaptiveGoalsService
import app.chompass.services.BarcodePhotoStore
import app.chompass.services.FastingAutoPlanner
import app.chompass.services.FastingGoalPlanner
import app.chompass.services.FastingReminderPlanner
import app.chompass.services.SupplementReminderPlanner
import app.chompass.services.FillGapsEngine
import app.chompass.services.FoodImageStore
import app.chompass.services.FoodPhotoSession
import app.chompass.services.GoalJournalService
import app.chompass.services.LauncherShortcuts
import app.chompass.services.NotificationService
import app.chompass.services.PerfLog
import app.chompass.services.ShortcutEntryAction
import app.chompass.services.TestDataSeeder
import app.chompass.services.WaterReminderPlanner
import app.chompass.services.WidgetSnapshotWriter
import app.chompass.services.ai.ChatService
import app.chompass.services.ai.FoodAnalysisService
import app.chompass.services.ai.ProviderDirectory
import app.chompass.services.grounding.FoodDatabaseSearch
import app.chompass.services.grounding.GroundedFoodEntryService
import app.chompass.services.grounding.GroundedEntryFeature
import app.chompass.services.grounding.PackResolver
import app.chompass.services.grounding.SwissFoodIndex
import app.chompass.services.grounding.UsdaFoodIndex
import app.chompass.services.health.HealthConnectManager
import app.chompass.services.health.HealthConnectReadSync
import app.chompass.services.health.HealthSyncWorker
import app.chompass.services.health.HomeActivityReader
import app.chompass.services.offline.InstalledPackResolver
import app.chompass.services.offline.OfflineIndexManager
import app.chompass.sync.SyncRepository
import app.chompass.utils.LocaleHelper
import app.chompass.services.ondevice.ModelCatalog
import app.chompass.services.ondevice.ModelDownloadManager
import app.chompass.services.ondevice.OnDeviceLlmGateway
import app.chompass.services.speech.SpeechService
import app.chompass.services.weather.OpenMeteoClient
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Application-scoped singleton wiring. Manual DI (no Hilt) — repositories and
 * services are instantiated once and handed to ViewModels via [container].
 */
class ChompassApp : Application() {
    lateinit var container: AppContainer
        private set

    /**
     * Process-lifetime scope for work that must outlive a disposed Compose tree.
     * Startup work (migrations, observers, reminder re-arming) must never take
     * the process down: an uncaught exception here would otherwise crash on
     * every launch until the user clears app data — and their diary with it
     * (upstream fud-ai c278c64d).
     */
    val applicationScope: CoroutineScope =
        CoroutineScope(
            SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, throwable ->
                Log.e("ChompassApp", "Background task failed", throwable)
            }
        )

    private val appScope get() = applicationScope

    override fun onCreate() {
        super.onCreate()
        // Vendored openScale drivers log through LogManager (third_party/openscale/
        // SNAPSHOT.md); logcat only — file logging stays a vendored-app feature.
        com.health.openscale.core.utils.LogManager.init(this, enableLoggingToFile = false)
        container = AppContainer(this)
        // API < 33: notification/widget/receiver contexts localize through the
        // cached legacy tag. The SharedPreferences mirror answers it without
        // touching the DataStore; only the first launch after the upgrade
        // blocks on one read, then the cache carries it (A21).
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            LocaleHelper.legacyTag = if (LocaleHelper.hasCachedLegacyTag(this)) {
                LocaleHelper.cachedLegacyTag(this)
            } else {
                runBlocking { container.prefs.appLanguage.first() }
                    .takeIf { it.isNotBlank() }
                    .also { LocaleHelper.cacheLegacyTag(this, it) }
            }
        }
        seedDebugGeminiKeyIfNeeded()
        container.notifications.createChannels()
        appScope.launch { LauncherShortcuts.publish(this@ChompassApp) }
        appScope.launch { container.prefs.migrateHomeDisplayLayoutIfNeeded() }
        appScope.launch { container.prefs.migrateCaffeineDailyLimitIfNeeded() }
        appScope.launch { container.prefs.ensureAiProfilesMigrated(container.keyStore, this@ChompassApp) }
        container.prefs.mealCatalog
            .onEach {
                CurrentMealCatalog.value = it
                CurrentMealSchedule.value = it.toLegacySchedule()
            }
            .launchIn(appScope)
        // Widget snapshot writes the same DataStore file Home is reading on
        // first paint — wait until the first frame is out before observing.
        container.widgetSnapshotWriter.observe()
            .onStart { delay(WIDGET_OBSERVE_DELAY_MS) }
            .launchIn(appScope)
        // Goal journal (#60): gap-fill + record today's resolved targets on
        // every plan edit and at app start (first profile emission). Writes
        // only while the day-type plan is enabled.
        container.goalJournalService.observe()
            .launchIn(appScope)
        scheduleDeferredStartupWork()
    }

    /**
     * Prune / weather / reminder re-arm / midnight widget alarm. None of this
     * is needed for the first Home frame; running it in onCreate contended
     * with splash DataStore reads on a full diary.
     */
    private fun scheduleDeferredStartupWork() {
        appScope.launch {
            delay(DEFERRED_STARTUP_DELAY_MS)
            container.notifications.scheduleWidgetMidnightRefresh()
            if (container.prefs.weatherSource.first() == WeatherRepository.SOURCE_OPEN_METEO) {
                container.weatherRepository.refreshOpenMeteo()
            }
            container.foodRepository.pruneOrphanedImages()
            if (container.prefs.healthBackgroundSyncEnabled.first() &&
                container.health.isAvailable() &&
                container.health.isBackgroundReadAvailable() &&
                container.health.hasBackgroundRead()
            ) {
                HealthSyncWorker.schedule(this@ChompassApp)
            } else if (container.prefs.healthBackgroundSyncEnabled.first()) {
                container.prefs.setHealthBackgroundSyncEnabled(false)
                HealthSyncWorker.cancel(this@ChompassApp)
            }
            if (container.prefs.notificationsEnabled.first() &&
                container.notifications.canPostNotifications()
            ) {
                if (container.prefs.streakReminderEnabled.first()) {
                    container.notifications.scheduleStreakReminder(
                        container.prefs.streakReminderHour.first(),
                        container.prefs.streakReminderMinute.first()
                    )
                } else {
                    container.notifications.cancelStreakReminder()
                }
                if (container.prefs.dailySummaryEnabled.first()) {
                    container.notifications.scheduleDailySummary(
                        container.prefs.dailySummaryHour.first(),
                        container.prefs.dailySummaryMinute.first()
                    )
                } else {
                    container.notifications.cancelDailySummary()
                }
                if (container.prefs.weightReminderEnabled.first()) {
                    container.notifications.scheduleWeightReminder(
                        container.prefs.weightReminderHour.first(),
                        container.prefs.weightReminderMinute.first(),
                    )
                } else {
                    container.notifications.cancelWeightReminder()
                }
                val profile = container.profileRepository.current()
                if (container.prefs.bodyFatReminderEnabled.first() && profile?.bodyFatPercentage != null) {
                    container.notifications.scheduleBodyFatReminder(
                        container.prefs.bodyFatReminderHour.first(),
                        container.prefs.bodyFatReminderMinute.first(),
                    )
                } else {
                    container.notifications.cancelBodyFatReminder()
                }
                if (container.prefs.waterTrackingEnabled.first() && container.prefs.waterReminderEnabled.first()) {
                    WaterReminderPlanner.rearm(container)
                } else {
                    container.notifications.cancelWaterReminder()
                }
            }
            // Fasting goal alarm: cheap idempotent re-arm from the same session
            // fields (reboots drop alarms; app start re-arms like the water chain).
            FastingGoalPlanner.rearm(container)
            // Optional daily start-fast nudge (off by default) — same arm-or-cancel.
            FastingReminderPlanner.rearmStartReminder(container)
            // Auto-cycle transition alarms (off by default).
            FastingAutoPlanner.rearm(container)
            // Catch up any auto transition whose boundary passed while the app
            // was closed (missed alarm) so the cycle stays on schedule.
            FastingAutoPlanner.heal(container)
            SupplementReminderPlanner.rearm(container)
            // Re-publish launcher shortcuts with the real fasting pref (the
            // onCreate publish ran before DataStore was readable).
            LauncherShortcuts.publish(this@ChompassApp, container.prefs.fastingEnabled.first())
        }
    }

    private companion object {
        const val WIDGET_OBSERVE_DELAY_MS = 2_000L
        const val DEFERRED_STARTUP_DELAY_MS = 2_500L
    }

    /**
     * Debug-only: if android/local.properties carries a GEMINI_API_KEY, seed it
     * into the encrypted KeyStore once so testing survives reinstalls without
     * re-typing the key in Settings. Only fills an empty slot — a key you set or
     * change in Settings always wins and is never overwritten on later launches.
     * Release builds compile GEMINI_API_KEY to "" so this is a no-op there.
     */
    private fun seedDebugGeminiKeyIfNeeded() {
        if (!BuildConfig.DEBUG) return
        val key = BuildConfig.GEMINI_API_KEY
        if (key.isBlank()) return
        if (!container.keyStore.apiKey(AIProvider.GEMINI).isNullOrBlank()) return
        container.keyStore.setApiKey(AIProvider.GEMINI, key)
    }
}

class AppContainer(app: ChompassApp) {
    val appContext = app.applicationContext
    /** For work that must finish after its screen is gone. */
    val applicationScope: CoroutineScope = app.applicationScope
    val prefs = PreferencesStore(app)
    val keyStore: KeyStore by lazy {
        // KeyStore init still runs at every start: ensureAiProfilesMigrated
        // in onCreate reads container.keyStore on the app scope, so the win
        // is thread placement (overlapping the splash), not deferral to
        // first use. The four ctor consumers take keyStoreProvider so
        // nothing else forces it on the main thread during startup.
        PerfLog.measure("coldStart", "keyStoreInit") { KeyStore(app) }
    }
    val imageStore = FoodImageStore(app)
    /** Analysis queue + prompt history (Codeberg #53): run failed/staged prompts later. */
    val analysisQueue = AnalysisQueueStore(app)

    /** Queue entries an open Home is running or holds in line; other waiting ones were interrupted. */
    val liveAnalyses: MutableSet<java.util.UUID> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    val notifications = NotificationService(app)
    val health = HealthConnectManager(app)
    val homeActivityReader = HomeActivityReader(health, prefs)

    val syncRepository = SyncRepository(prefs, appContext = appContext, imageStore = imageStore, scope = app.applicationScope, keyStoreProvider = { keyStore })
    val profileRepository = ProfileRepository(prefs)
    val goalJournalService = GoalJournalService(prefs, profileRepository)
    val foodRepository = FoodRepository(prefs, health, imageStore, syncRepository)
    val recipeRepository = RecipeRepository(prefs, foodRepository, syncRepository)
    val weightRepository = WeightRepository(prefs, profileRepository, health, syncRepository)
    val bodyFatRepository = BodyFatRepository(prefs, profileRepository, health, syncRepository)
    val bodyMeasurementRepository = BodyMeasurementRepository(prefs, syncRepository)
    val bodyCompositionRepository = BodyCompositionRepository(prefs, profileRepository, health, syncRepository)
    // Native BLE scale sync (vendored openScale drivers, third_party/openscale/SNAPSHOT.md).
    val scaleSyncController = ScaleSyncController(
        appContext,
        profileRepository,
        weightRepository,
        bodyFatRepository,
        bodyCompositionRepository,
    )
    val chatRepository = ChatRepository(prefs)
    val waterRepository = WaterRepository(prefs, health, syncRepository).apply {
        // Re-arm the adaptive reminder chain after every water entry so the next
        // reminder reflects the new pace immediately (issue #3). `app.container`
        // is lateinit but always assigned before any entry can be added.
        onEntriesChanged = { WaterReminderPlanner.rearm(app.container) }
    }
    val manualActiveRepository = ManualActiveRepository(prefs)
    val nicotineRepository = NicotineRepository(prefs, syncRepository)
    val caffeineRepository = CaffeineRepository(prefs, syncRepository)
    val notesRepository = NotesRepository(prefs, syncRepository)
    val fastingRepository = FastingRepository(prefs).apply {
        // Re-arm the one-shot goal alarm after every session change so the
        // armed fire time always matches the running fast + goal (start → arm,
        // stop/cancel → cancel). `app.container` is lateinit but always
        // assigned before any session change can happen.
        onSessionChanged = {
            FastingGoalPlanner.rearm(app.container)
            FastingReminderPlanner.rearmStartReminder(app.container)
            FastingAutoPlanner.rearm(app.container)
            FastingAutoPlanner.heal(app.container)
        }
    }

    // Weather input for the dynamic water goal (issue #3 Phase 5): shared
    // weather-app broadcast cache + Open-Meteo city forecast, with the manual
    // °C as fallback. Uses the shared OkHttp client (no extra dependencies).
    val openMeteo = OpenMeteoClient(FoodAnalysisService.defaultClient)
    val weatherRepository = WeatherRepository(prefs, openMeteo)

    /** Disk cache of OFF product photos (Codeberg #160): repeat scans render from disk. */
    val barcodePhotoStore by lazy(LazyThreadSafetyMode.NONE) { BarcodePhotoStore(appContext) }

    /**
     * Downloadable offline barcode packs (USDA GTIN + Open Food Facts
     * Germany): installer/state plus open read-only handles for the barcode
     * lookup chain.
     */
    val offlineIndexManager by lazy(LazyThreadSafetyMode.NONE) { OfflineIndexManager(appContext, prefs) }
    val packResolver: PackResolver by lazy(LazyThreadSafetyMode.NONE) { InstalledPackResolver(offlineIndexManager) }

    val onDeviceLlmGateway = OnDeviceLlmGateway(appContext, prefs)
    val onDeviceModelDownloadManager = ModelDownloadManager(appContext)
    val foodAnalysis = FoodAnalysisService(
        prefs,
        keyStoreProvider = { keyStore },
        onDeviceGateway = onDeviceLlmGateway,
        onDeviceModelDownloaded = { modelId ->
            onDeviceModelDownloadManager.isDownloaded(ModelCatalog.forModelId(modelId))
        },
        providerDirectory = { providerDirectory },
    )
    /** AI fill-missing scan / banner / mass-fill session (Batch 2). */
    val fillGapsEngine = FillGapsEngine(foodRepository, prefs, foodAnalysis, appContext)
    /**
     * Offline food-database indexes + the gated grounded orchestrator.
     * USDA (CC0) and Swiss (federal open data) SQLite assets ship in all build
     * types and power the Add Food "Search food" sheet. [groundedFoodEntry]
     * stays gated behind [GroundedEntryFeature.ENABLED] (false in shipping builds).
     */
    val usdaFoodIndex: UsdaFoodIndex by lazy(LazyThreadSafetyMode.NONE) {
        check(UsdaFoodIndex.assetAvailable(appContext)) {
            "USDA SQLite missing from APK assets"
        }
        UsdaFoodIndex(appContext)
    }
    val swissFoodIndex: SwissFoodIndex by lazy(LazyThreadSafetyMode.NONE) {
        check(SwissFoodIndex.assetAvailable(appContext)) {
            "Swiss food SQLite missing from APK assets"
        }
        SwissFoodIndex(appContext)
    }
    val foodDatabaseSearch: FoodDatabaseSearch by lazy(LazyThreadSafetyMode.NONE) {
        FoodDatabaseSearch(prefs, usdaFoodIndex, swissFoodIndex)
    }
    val groundedFoodEntry: GroundedFoodEntryService by lazy(LazyThreadSafetyMode.NONE) {
        check(GroundedEntryFeature.ENABLED) {
            "GroundedFoodEntryService is disabled (GroundedEntryFeature.ENABLED=false)"
        }
        GroundedFoodEntryService(
            foodAnalysis = foodAnalysis,
            foodRepository = foodRepository,
            prefs = prefs,
            usdaIndex = usdaFoodIndex,
        )
    }
    val chatService = ChatService(
        prefs,
        keyStoreProvider = { keyStore },
        foodAnalysisService = foodAnalysis,
        fastingRepository = fastingRepository,
        providerDirectory = { providerDirectory },
    )
    val speechService = SpeechService(prefs, keyStoreProvider = { keyStore })

    /**
     * Bundled OpenAI-compatible endpoint directory (Codeberg #143); null when
     * the asset is missing or corrupt. The picker then has no directory rows,
     * and every custom host stays on the user-entered timeout and user-CA path.
     */
    val providerDirectory: ProviderDirectory? by lazy(LazyThreadSafetyMode.NONE) {
        ProviderDirectory.load(appContext)
    }

    val widgetSnapshotWriter = WidgetSnapshotWriter(app, prefs, foodRepository, profileRepository, homeActivityReader, waterRepository, weatherRepository, caffeineRepository, notifications)
    val testDataSeeder = TestDataSeeder(this)

    private val healthConnectReadSync = HealthConnectReadSync(
        prefs = prefs,
        health = health,
        foodRepository = foodRepository,
        weightRepository = weightRepository,
        bodyFatRepository = bodyFatRepository,
        bodyCompositionRepository = bodyCompositionRepository,
        waterRepository = waterRepository,
    )
    private val adaptiveGoals = AdaptiveGoalsService(
        prefs = prefs,
        health = health,
        profileRepository = profileRepository,
        foodRepository = foodRepository,
        weightRepository = weightRepository,
        strings = appContext::getString,
    )

    /**
     * App-scoped flag set by [HomeViewModel] while the Log sheet shows a food
     * analysis request in flight. The bottom nav reads this so the bar can hide during the
     * AnalyzingOverlay (matches iOS, where the analyzing sheet covers the
     * tab bar).
     */
    val analyzingFood: MutableStateFlow<Boolean> = MutableStateFlow(false)

    /**
     * Photos from the system share sheet only (ACTION_SEND / ACTION_SEND_MULTIPLE).
     * [MainActivity] fills it; a resumed Home merges into [foodPhotoSession].
     * Do **not** write in-app gallery picks here — that caused NavHost/Home races
     * and “gallery returns to bare Home” bugs.
     */
    val sharedImageInbox: MutableStateFlow<List<ByteArray>> = MutableStateFlow(emptyList())

    /**
     * In-app camera / gallery staging + multi-photo review sheet state.
     * Activity-registered Photo Picker writes here; share-ins merge via Home.
     */
    val foodPhotoSession: FoodPhotoSession = FoodPhotoSession()

    /**
     * Launcher shortcut destination for Home (Camera / Voice / Barcode).
     * [MainActivity] fills it; Home opens the matching entry UI and clears it
     * only when that UI dismisses. Sticky like [sharedImageInbox] so delivery
     * survives onboarding and Compose remounts (theme / palette refresh).
     */
    val shortcutEntryInbox: MutableStateFlow<ShortcutEntryAction?> = MutableStateFlow(null)

    /**
     * Notification open destination (Codeberg #27): set by [MainActivity] when a
     * `chompass://go/<dest>` tap lands; the nav host navigates and clears it.
     * Single-slot is enough — the newest tap wins.
     */
    val launchDestinationInbox: MutableStateFlow<String?> = MutableStateFlow(null)

    /**
     * Plan week canvas → Home handoff (meal planning mode): the day whose chip
     * was tapped. Home consumes it by selecting that day, then clears it.
     */
    val planWeekReturnDay: MutableStateFlow<java.time.LocalDate?> = MutableStateFlow(null)

    /** Debug-only: HomeViewModel runs flippidity benches through the real UI path. */
    val perfBenchInbox: MutableStateFlow<app.chompass.services.PerfBenchRequest?> =
        MutableStateFlow(null)

    /** Debug-only: HomeViewModel seeds the meal-builder sheet (Codeberg #84 repro). */
    val progressiveSeedInbox: MutableStateFlow<Int?> = MutableStateFlow(null)

    /** Debug-only: barcode injected by `debug_barcode`, consumed by HomeViewModel. */
    val barcodeLookupInbox: MutableStateFlow<String?> = MutableStateFlow(null)

    /** Debug-only: extend the saved-to-favorites snackbar to Indefinite. */
    @Volatile var debugPersistentSnackbars: Boolean = false

    /** See [HealthConnectReadSync.sync]. */
    suspend fun syncHealthConnectReads() = healthConnectReadSync.sync()

    /** See [AdaptiveGoalsService.measuredEnergyTdeeIfEnabled]. */
    suspend fun measuredEnergyTdeeIfEnabled(profile: UserProfile) =
        adaptiveGoals.measuredEnergyTdeeIfEnabled(profile)

    /** See [AdaptiveGoalsService.refreshIfNeeded]. */
    suspend fun refreshAdaptiveGoalsIfNeeded(force: Boolean = false): AdaptiveGoalResult? =
        adaptiveGoals.refreshIfNeeded(force)
}
