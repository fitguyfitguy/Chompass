package app.chompass

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.IntentCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.health.connect.client.PermissionController
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import app.chompass.services.health.HealthConnectManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import app.chompass.ui.components.glassDialogColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.chompass.models.FoodEntry
import app.chompass.models.AIProvider
import app.chompass.models.AiProfile
import app.chompass.debug.DebugTrace
import app.chompass.services.AndroidAppIconManager
import app.chompass.services.BarcodeCodeNormalizer
import app.chompass.debug.OnDeviceLlmDebugConfig
import app.chompass.debug.OnDeviceLlmDebugLauncher
import app.chompass.debug.GoalCalcMatrixDebugLauncher
import app.chompass.debug.MealieImportDebugLauncher
import app.chompass.services.EntryPerfBenchmark
import app.chompass.services.PerfBenchRequest
import app.chompass.services.PerfLog
import app.chompass.services.FoodPhotoSession
import app.chompass.services.LauncherShortcuts
import app.chompass.services.MealShare
import app.chompass.services.ShortcutEntryAction
import app.chompass.services.InAppReview
import app.chompass.services.health.HealthConnectDiagnostics
import app.chompass.utils.LocaleHelper
import app.chompass.ui.home.ImportSharedMealSheet
import app.chompass.ui.navigation.ChompassNavHost
import app.chompass.ui.navigation.ChompassRoutes
import app.chompass.ui.theme.AppThemeColor
import app.chompass.ui.theme.AmbientContrast
import app.chompass.ui.theme.AmbientIntensity
import app.chompass.ui.theme.AmbientPalette
import app.chompass.ui.theme.AmbientSaturation
import app.chompass.ui.theme.AmbientSpeed
import app.chompass.ui.theme.ChompassTheme
import app.chompass.ui.theme.GlassStrength
import app.chompass.ui.theme.widgetAccentColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

open class MainActivity : ComponentActivity() {
    // Shared-meal deep link (issue #107). Non-empty -> the confirm sheet is shown over the app.
    private var pendingSharedMeals by mutableStateOf<List<FoodEntry>>(emptyList())
    // #60: one-time notice when an OS auto-backup restore replaced this install's data.
    private var pendingRestoredBackupNotice by mutableStateOf(false)
    private var foregroundSyncJob: Job? = null
    private var lastForegroundSyncAtMs: Long = 0L
    /** Bumped when Theme Color is System so Compose re-reads Material You schemes. */
    private var systemPaletteEpoch by mutableIntStateOf(0)
    private var lastSystemPrimaryArgb: Int? = null
    private var wallpaperColorsListener: WallpaperManager.OnColorsChangedListener? = null
    private var systemPaletteRefreshJob: Job? = null
    /** Last applied app-language tag ("" = system). Guards against recreate loops on locale change. */
    private var appliedAppLanguage: String = ""

    /**
     * Activity-owned Photo Picker for food entry. Registered here (not in Home
     * composition) so results survive Dialog dismiss / Compose dispose and never
     * need the share-sheet [AppContainer.sharedImageInbox] as a fallback.
     * Property initializer — must register before the Activity is CREATED.
     */
    private val foodGalleryPicker =
        registerForActivityResult(
            ActivityResultContracts.PickMultipleVisualMedia(maxItems = FoodPhotoSession.MAX_IMAGES)
        ) { uris ->
            val session = (application as ChompassApp).container.foodPhotoSession
            val remaining = session.remainingSlots()
            if (uris.isEmpty() || remaining == 0) {
                session.signalPickCancelled()
                return@registerForActivityResult
            }
            lifecycleScope.launch(Dispatchers.IO) {
                val imported = mutableListOf<ByteArray>()
                var batchBytes = 0L
                for (uri in uris.take(remaining)) {
                    if (batchBytes >= MAX_IMPORT_BATCH_BYTES) break
                    val bytes = runCatching {
                        contentResolver.openInputStream(uri)
                            ?.use { readBytesCapped(it, MAX_IMPORT_IMAGE_BYTES) }
                    }.getOrNull() ?: continue
                    if (bytes.isNotEmpty()) {
                        imported += bytes
                        batchBytes += bytes.size
                    }
                }
                withContext(Dispatchers.Main) {
                    if (imported.isEmpty()) {
                        Log.w(PHOTO_IMPORT_TAG, "gallery pick: ${uris.size} uri(s), 0 readable")
                        session.signalImportFailed()
                    } else {
                        session.stageFromImport(imported)
                    }
                }
            }
        }

    /**
     * One-shot re-ask when an update adds Health Connect record types. Registered
     * here, not in a composable, so the sheet survives a settings-screen dispose.
     * The callback stamps the types version even if the new reads are denied, so
     * a dismissed sheet does not return on every launch. A later grant from
     * Manage access still backfills: read sync drops its changes token when a
     * newly granted type is missing from it.
     */
    private val healthPermissionUpgrade =
        registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
            val container = (application as ChompassApp).container
            lifecycleScope.launch {
                if (granted.any { it in container.health.permissions }) {
                    container.prefs.setHealthConnectEnabled(true)
                    container.syncHealthConnectReads()
                }
                container.prefs.setHealthPermissionsVersion(HealthConnectManager.CURRENT_TYPES_VERSION)
            }
        }

    /**
     * Open the system Photo Picker for food photos. Call after dismissing any
     * camera Dialog (Home posts onto the decor view) so the Activity Result is not lost.
     */
    fun launchFoodGalleryPick() {
        foodGalleryPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    /**
     * Route whatever launched (or re-launched) us: a `fudai://add-meal` link into
     * pending meals, a system share-sheet image into the photo entry flow, or a
     * launcher long-press shortcut into Camera / Voice / Barcode.
     */
    private fun handleLaunchIntent(intent: Intent?) {
        intent ?: return
        handleShortcutIntent(intent)
        when (intent.action) {
            Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> handleSharedImages(intent)
            else -> {
                val uri = intent.data ?: return
                if (!MealShare.handles(uri)) {
                    handleLaunchDestination(uri, intent)
                    return
                }
                // Decode off the main thread: `d` is attacker-controlled (any app
                // can fire a VIEW intent), so a crafted link must not block
                // onCreate/onNewIntent. MealShare caps payload size + row counts.
                lifecycleScope.launch(Dispatchers.Default) {
                    MealShare.meals(uri)?.let { pendingSharedMeals = it }
                }
            }
        }
    }

    /**
     * Notification tap destination (Codeberg #27): `chompass://go/<dest>` set by
     * [ChompassLaunchIntents.openApp]. Consumed here so a later [Activity.recreate]
     * or resume does not re-navigate; the nav host routes it once.
     */
    private fun handleLaunchDestination(uri: android.net.Uri, intent: Intent) {
        if (uri.scheme != "chompass" || uri.host != "go") return
        val dest = uri.path?.removePrefix("/")?.takeIf { it.isNotBlank() } ?: return
        // Whitelist only known routes: `nav.navigate(dest)` throws for unknown
        // destinations and arg-routed subscreens can't be built from a path-only
        // link — an attacker firing `chompass://go/<garbage>` must not crash us.
        if (!ChompassRoutes.isGoDestination(dest)) return
        intent.data = null // consume: one navigation per tap
        (application as ChompassApp).container.launchDestinationInbox.value = dest
    }

    /**
     * Launcher shortcuts set a dedicated action (and a redundant extra). Consume
     * the extras so Activity.recreate() does not re-open the sheet.
     */
    private fun handleShortcutIntent(intent: Intent) {
        val action = ShortcutEntryAction.fromAction(intent.action)
            ?: ShortcutEntryAction.fromIntentExtra(intent.getStringExtra(LauncherShortcuts.EXTRA_SHORTCUT))
            ?: return
        intent.removeExtra(LauncherShortcuts.EXTRA_SHORTCUT)
        // Reset action so a later recreate does not re-fire via fromAction().
        if (intent.action?.startsWith("app.chompass.action.SHORTCUT_") == true) {
            intent.action = Intent.ACTION_MAIN
        }
        (application as ChompassApp).container.shortcutEntryInbox.value = action
    }

    /**
     * Photos shared from another app (camera, gallery). Up to 10 images enter
     * the multi-photo review sheet (same cap as in-app gallery pick).
     * Bytes are read off the main thread, then handed to Home via
     * [AppContainer.sharedImageInbox] (share-ins only — not in-app gallery).
     */
    private fun handleSharedImages(intent: Intent) {
        val type = intent.type
        val looksLikeImage = type == null || type == "*/*" || type.startsWith("image/")
        if (!looksLikeImage) return
        val uris = buildList {
            when (intent.action) {
                Intent.ACTION_SEND -> {
                    IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                        ?.let(::add)
                }
                Intent.ACTION_SEND_MULTIPLE -> {
                    IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                        ?.let(::addAll)
                }
            }
            // Some senders put the URI only in ClipData.
            intent.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) {
                    clip.getItemAt(i)?.uri?.let(::add)
                }
            }
        }.distinct().take(10)
        if (uris.isEmpty()) return
        lifecycleScope.launch(Dispatchers.IO) {
            val images = mutableListOf<ByteArray>()
            var batchBytes = 0L
            for (uri in uris) {
                if (batchBytes >= MAX_IMPORT_BATCH_BYTES) break
                val bytes = runCatching {
                    contentResolver.openInputStream(uri)
                        ?.use { readBytesCapped(it, MAX_IMPORT_IMAGE_BYTES) }
                }.getOrNull() ?: continue
                if (bytes.isNotEmpty()) {
                    images += bytes
                    batchBytes += bytes.size
                }
            }
            if (images.isNotEmpty()) {
                (application as ChompassApp).container.sharedImageInbox.value = images
            }
        }
    }

    /**
     * Reads up to [maxBytes] from [input]; null when the stream exceeds the cap.
     * Attacker-supplied image bytes (share sheet, any app) must not be read into
     * memory unbounded — 10 × multi-hundred-MB files would OOM the process.
     */
    private fun readBytesCapped(input: java.io.InputStream, maxBytes: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray().takeIf { it.isNotEmpty() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
        handleDebugIntentExtras(intent, (application as ChompassApp).container)
    }
    override fun onStart() {
        super.onStart()
        registerWallpaperColorsListener()
        maybeRequestHealthPermissionUpgrade()
        val now = SystemClock.elapsedRealtime()
        if (foregroundSyncJob?.isActive == true) return
        if (now - lastForegroundSyncAtMs < FOREGROUND_SYNC_MIN_INTERVAL_MS) return
        lastForegroundSyncAtMs = now
        foregroundSyncJob = lifecycleScope.launch(Dispatchers.IO) {
            // Adaptive Goals auto-runs the full goal calculation about once a week (Energy Burn,
            // when on, supplies the measured-burn anchor it consumes — separate toggle).
            val container = (application as ChompassApp).container
            container.refreshAdaptiveGoalsIfNeeded()
            // Pull any new external weight / body-fat readings (e.g. a Withings scale)
            // from Health Connect into the app on every foreground (issue #91).
            container.syncHealthConnectReads()
            // Opt-in WebDAV: at most once per local day on open (manual Sync now always available).
            container.syncRepository.maybeAutoSyncWebDav()
            // Opt-in local backup: same once-a-day cadence into the chosen folder.
            container.syncRepository.maybeAutoBackupLocalFile()
            foregroundSyncJob = null
        }
    }

    override fun onStop() {
        unregisterWallpaperColorsListener()
        // Launcher-icon alias swaps must not run while the task is in the foreground:
        // disabling the alias the current task was launched through makes some launchers
        // (MIUI, One UI) tear the task down or force-stop the app (#13, #21). Swap only
        // when leaving for real (skip config-change recreation) and off the main thread,
        // so the icon is already updated when the user looks at the launcher. If the
        // process dies before the swap lands, the next cold start applies it anyway.
        if (!isChangingConfigurations) {
            lifecycleScope.launch(Dispatchers.IO) {
                val container = (application as ChompassApp).container
                val themeColor = AppThemeColor.fromKey(container.prefs.appThemeColor.first())
                val fixedIcon = container.prefs.fixedLauncherIcon.first()
                // Re-check we are still backgrounded before touching any alias.
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@launch
                AndroidAppIconManager.apply(this@MainActivity, themeColor, fixedIcon)
            }
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refreshSystemPalette()
    }

    /**
     * When Theme Color is System, re-read Material You primary and refresh the Compose
     * theme (via [systemPaletteEpoch]) plus the widgets if the primary hex changed.
     * The launcher icon is not remapped here: alias swaps are deferred to [onStop]
     * (see there) so a running task is never torn down by launchers that react to
     * component changes (#13).
     */
    private fun refreshSystemPalette() {
        if (systemPaletteRefreshJob?.isActive == true) return
        systemPaletteRefreshJob = lifecycleScope.launch {
            try {
                val container = (application as ChompassApp).container
                val themeColor = AppThemeColor.fromKey(container.prefs.appThemeColor.first())
                if (!themeColor.usesSystemPalette) return@launch
                val primaryArgb = themeColor.widgetAccentColors(this@MainActivity).first.toArgb()
                val primaryChanged = lastSystemPrimaryArgb != null && lastSystemPrimaryArgb != primaryArgb
                lastSystemPrimaryArgb = primaryArgb
                // Only remount the Compose tree when Material You primary actually
                // changed. Bumping on every onResume was wiping Home sheet state
                // (Voice / Camera / Barcode shortcuts) right after delivery.
                if (primaryChanged) {
                    systemPaletteEpoch++
                    container.widgetSnapshotWriter.refresh()
                }
            } finally {
                systemPaletteRefreshJob = null
            }
        }
    }

    private fun registerWallpaperColorsListener() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (wallpaperColorsListener != null) return
        val listener = WallpaperManager.OnColorsChangedListener { _, _ ->
            refreshSystemPalette()
        }
        wallpaperColorsListener = listener
        WallpaperManager.getInstance(this).addOnColorsChangedListener(
            listener,
            Handler(Looper.getMainLooper()),
        )
    }

    private fun unregisterWallpaperColorsListener() {
        val listener = wallpaperColorsListener ?: return
        wallpaperColorsListener = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            WallpaperManager.getInstance(this).removeOnColorsChangedListener(listener)
        }
    }

    override fun attachBaseContext(base: Context) {
        // API < 33: re-attach with the cached legacy in-app language (identity
        // on API 33+ and when following the system).
        super.attachBaseContext(LocaleHelper.wrapIfLegacy(base))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Must run before super.onCreate so the system swaps the splash theme
        // back to Theme.Chompass before the first frame, preventing a white flash
        // on cold start. The splash uses a transparent foreground mark over
        // the app's light/dark splash background.
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        InAppReview.bind(this)

        val container = (application as ChompassApp).container
        val app = application as ChompassApp
        // Dev-only seeders / benchmarks — see handleDebugIntentExtras() for adb examples.
        // Extras are consumed there so Activity.recreate() doesn't re-fire them.
        val debugActions = consumeDebugIntentExtras(intent)
        // A fudai://add-meal link or launcher shortcut may have cold-launched us.
        handleLaunchIntent(intent)
        var startOnboarding by mutableStateOf<Boolean?>(null)
        var initialAppearance by mutableStateOf("system")
        var initialThemeColorKey by mutableStateOf(AppThemeColor.DEFAULT_KEY)

        // Hold the splash on screen until the saved profile has loaded from
        // DataStore so Home doesn't briefly render its 2000/150/220/70 fallback
        // goal numbers before snapping to the user's real targets. Onboarding
        // doesn't show those numbers, so we let the splash dismiss immediately
        // in that case.
        var contentReady by mutableStateOf(false)
        splashScreen.setKeepOnScreenCondition { !contentReady }
        lifecycleScope.launch {
            val splashAt = if (PerfLog.enabled) System.nanoTime() else 0L
            launchDebugIntentActions(debugActions, container, app)

            // Seed extras write onboarded + profile first, then the heavy replaceAll.
            // Wait only for that fast prefix so first-install --full skips onboarding
            // without holding the splash across a year of diary writes.
            if (debugActions.writesOnboarded) {
                container.prefs.hasCompletedOnboarding.first { it }
            }

            val snap = PerfLog.measure("coldStart", "prefsSnapshot") {
                container.prefs.readColdStartPrefs()
            }
            initialAppearance = snap.appearanceMode
            initialThemeColorKey = snap.appThemeColor
            // Binder work (WallpaperManager theme read + up to 8
            // PackageManager alias probes/writes) — keep it off the
            // splash-pinned Main thread. apply() touches no UI state.
            withContext(Dispatchers.Default) {
                AndroidAppIconManager.apply(
                    this@MainActivity,
                    AppThemeColor.fromKey(initialThemeColorKey),
                    snap.fixedLauncherIcon,
                )
            }
            appliedAppLanguage = snap.appLanguage
            // Blank pref = follow the system: do not touch setApplicationLocales here or a
            // per-app language chosen in system settings is wiped on every cold start.
            if (snap.appLanguage.isNotBlank()) LocaleHelper.apply(this@MainActivity, snap.appLanguage)
            startOnboarding = !snap.onboarded
            if (snap.onboarded) {
                container.profileRepository.profile.first { it != null }
            }
            contentReady = true
            if (PerfLog.enabled) {
                val ms = (System.nanoTime() - splashAt) / 1_000_000
                PerfLog.event("op=coldStart phase=splashReady ms=$ms")
            }
            // Write after splash dismiss so it does not contend with first paint.
            container.prefs.ensureFirstLaunchAt()
            // #60: an auto-backup restore landing after a fresh install reverts the
            // datastore wholesale; leave a logcat fingerprint when that happened.
            logRestoredDataFingerprint(container)
        }

        setContent {
            val resolvedStartOnboarding = startOnboarding ?: return@setContent
            val appearance by container.prefs.appearanceMode.collectAsStateWithLifecycle(initialValue = initialAppearance)
            val glassBlur by container.prefs.glassBlurEnabled.collectAsStateWithLifecycle(initialValue = true)
            val ambientMotion by container.prefs.ambientMotionEnabled.collectAsStateWithLifecycle(initialValue = true)
            val ambientIntensity by container.prefs.ambientIntensity.collectAsStateWithLifecycle(initialValue = "")
            val ambientContrast by container.prefs.ambientContrast.collectAsStateWithLifecycle(initialValue = "")
            val ambientSaturation by container.prefs.ambientSaturation.collectAsStateWithLifecycle(initialValue = "")
            val ambientSpeed by container.prefs.ambientSpeed.collectAsStateWithLifecycle(initialValue = "")
            val ambientPalette by container.prefs.ambientPalette.collectAsStateWithLifecycle(initialValue = "")
            val ambientTiltEnabled by container.prefs.ambientTiltEnabled.collectAsStateWithLifecycle(initialValue = true)
            val glassStrength by container.prefs.glassStrength.collectAsStateWithLifecycle(initialValue = "")
            val themeColorKey by container.prefs.appThemeColor.collectAsStateWithLifecycle(initialValue = initialThemeColorKey)
            val themeColor = AppThemeColor.fromKey(themeColorKey)
            val appLanguage by container.prefs.appLanguage.collectAsStateWithLifecycle(initialValue = appliedAppLanguage)
            // Apply per-app language when preference changes. The activity field
            // guard prevents an infinite recreate loop: after the system (or legacy
            // recreate) relaunches us, the flow re-emits the same tag which now
            // equals appliedAppLanguage, so nothing fires again.
            androidx.compose.runtime.LaunchedEffect(appLanguage) {
                if (appLanguage != appliedAppLanguage) {
                    appliedAppLanguage = appLanguage
                    LocaleHelper.apply(this@MainActivity, appLanguage)
                    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
                        this@MainActivity.recreate()
                    }
                }
            }
            val systemDark = isSystemInDarkTheme()
            val oledTheme = appearance == "oled"
            val darkTheme = when (appearance) {
                "light" -> false
                "dark", "oled" -> true
                else -> systemDark
            }
            // Codeberg #28: log the resolved theme inputs on every composition so
            // a device pass can tell a stale appearance value from a ROM that
            // delivers uiMode without recreating the activity.
            Log.d("ChompassTheme", "appearance=$appearance systemDark=$systemDark darkTheme=$darkTheme oledTheme=$oledTheme themeColor=$themeColorKey glassBlur=$glassBlur ambientMotion=$ambientMotion")
            // Edge-to-edge draws behind the system bars, so their icon color must
            // follow the resolved app theme (not the launch-time system theme):
            // dark icons on the light palette, light icons on dark/oled.
            val view = LocalView.current
            SideEffect {
                WindowCompat.getInsetsController(this@MainActivity.window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
            val paletteEpoch = systemPaletteEpoch
            key(themeColorKey, paletteEpoch) {
                ChompassTheme(
                    darkTheme = darkTheme,
                    oledTheme = oledTheme,
                    themeColor = themeColor,
                    glassBlur = glassBlur,
                    ambientMotion = ambientMotion,
                    glassStrength = GlassStrength.fromStorage(glassStrength),
                    ambientIntensity = AmbientIntensity.fromStorage(ambientIntensity),
                    ambientContrast = AmbientContrast.fromStorage(ambientContrast),
                    ambientSaturation = AmbientSaturation.fromStorage(ambientSaturation),
                    ambientSpeed = AmbientSpeed.fromStorage(ambientSpeed),
                    ambientPalette = AmbientPalette.fromStorage(ambientPalette),
                    ambientTilt = ambientTiltEnabled,
                ) {
                    Surface(
                        // Device passes (Maestro/uiautomator): expose Compose
                        // testTags as resource-ids so flows can select by id
                        // across locales. Debug builds only.
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (BuildConfig.DEBUG) {
                                    Modifier.semantics { testTagsAsResourceId = true }
                                } else {
                                    Modifier
                                }
                            ),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        ChompassNavHost(container = container, startOnboarding = resolvedStartOnboarding)

                        if (pendingSharedMeals.isNotEmpty()) {
                            ImportSharedMealSheet(
                                meals = pendingSharedMeals,
                                onAdd = { meals ->
                                    lifecycleScope.launch {
                                        meals.forEach { container.foodRepository.addEntry(it) }
                                    }
                                    pendingSharedMeals = emptyList()
                                },
                                onDismiss = { pendingSharedMeals = emptyList() }
                            )
                        }
                        if (pendingRestoredBackupNotice) {
                            AlertDialog(
                                onDismissRequest = { dismissRestoredBackupNotice(container) },
                                containerColor = glassDialogColor(MaterialTheme.colorScheme.surfaceContainerHigh),
                                title = { Text(stringResource(R.string.restore_notice_title)) },
                                text = { Text(stringResource(R.string.restore_notice_message)) },
                                confirmButton = {
                                    TextButton(onClick = { dismissRestoredBackupNotice(container) }) {
                                        Text(stringResource(R.string.action_ok))
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Codeberg #60 triage: an OS auto-backup restore can replace the whole datastore
     * after a fresh install, silently reverting the profile (macro day types vanish,
     * onboarding stays complete). Restored data carries the previous install's
     * firstLaunchAt, which then predates this install's firstInstallTime — log that
     * fingerprint so a report can be confirmed from a single logcat line.
     * Also raises the one-time "Backup restored" dialog when the user has not seen it yet.
     */
    private suspend fun logRestoredDataFingerprint(container: AppContainer) {
        val firstLaunchAt = container.prefs.firstLaunchAt.first()
        if (firstLaunchAt <= 0L) return
        val installedAt = packageManager.getPackageInfo(packageName, 0).firstInstallTime
        if (firstLaunchAt >= installedAt - RESTORE_FINGERPRINT_SLACK_MS) return
        val profile = container.profileRepository.current()
        Log.d(
            "Chompass",
            "restore-fingerprint: app data predates this install (firstLaunchAt=$firstLaunchAt " +
                "firstInstallTime=$installedAt onboarded=${profile != null} " +
                "macroPlan=${profile?.macroPlan != null})",
        )
        if (!container.prefs.restoredBackupNoticeShown.first()) {
            pendingRestoredBackupNotice = true
        }
    }

    private fun dismissRestoredBackupNotice(container: AppContainer) {
        pendingRestoredBackupNotice = false
        lifecycleScope.launch { container.prefs.setRestoredBackupNoticeShown(true) }
    }

    private companion object {
        const val FOREGROUND_SYNC_MIN_INTERVAL_MS = 60_000L
        const val RESTORE_FINGERPRINT_SLACK_MS = 60_000L
        const val PHOTO_IMPORT_TAG = "Chompass"
        /** Survives recreation so a sheet already up is not launched twice. */
        val healthUpgradePromptLaunched = java.util.concurrent.atomic.AtomicBoolean(false)
        /** Per-image ingest cap (bytes) for share-in / gallery photos. */
        const val MAX_IMPORT_IMAGE_BYTES = 25 * 1024 * 1024
        /** Total staging cap for one share/gallery batch (10 photos ÷ cap each). */
        const val MAX_IMPORT_BATCH_BYTES = 150 * 1024 * 1024
    }

    /**
     * Health Connect does not grant permissions added in an app update. Ask once
     * when a connected, onboarded install is behind [HealthConnectManager.CURRENT_TYPES_VERSION].
     */
    private fun maybeRequestHealthPermissionUpgrade() {
        if (healthUpgradePromptLaunched.get()) return
        lifecycleScope.launch {
            val container = (application as ChompassApp).container
            val shouldPrompt = container.prefs.hasCompletedOnboarding.first() &&
                container.prefs.healthConnectEnabled.first() &&
                container.health.isAvailable() &&
                container.health.hasAnyPermission() &&
                container.prefs.healthPermissionsVersion.first() <
                HealthConnectManager.CURRENT_TYPES_VERSION
            if (!shouldPrompt || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                return@launch
            }
            if (!healthUpgradePromptLaunched.compareAndSet(false, true)) return@launch
            val launched = runCatching {
                healthPermissionUpgrade.launch(container.health.permissions)
            }.isSuccess
            if (!launched) healthUpgradePromptLaunched.set(false)
        }
    }

    /** Handles debug extras from cold start ([onCreate]) or warm relaunch ([onNewIntent]). */
    private fun handleDebugIntentExtras(intent: Intent?, container: AppContainer) {
        val actions = consumeDebugIntentExtras(intent)
        launchDebugIntentActions(actions, container, application as ChompassApp)
    }

    private fun launchDebugIntentActions(
        actions: DebugIntentActions,
        container: AppContainer,
        app: ChompassApp,
    ) {
        if (actions == DebugIntentActions()) return
        Log.d(PHOTO_IMPORT_TAG, "Debug extras: $actions")
        lifecycleScope.launch {
            // keep_ai snapshot first: any seed below may wipe the profiles.
            val aiSnapshot = if (actions.keepAiProfiles) {
                AiProfileSnapshot(
                    profiles = container.prefs.aiProfiles.first(),
                    activeId = container.prefs.activeAiProfileId.first(),
                    fallbackId = container.prefs.fallbackAiProfileId.first(),
                )
            } else {
                null
            }
            container.debugPersistentSnackbars = actions.debugSnackbarPersistent
            // Release screenshot capture: pin appearance + brand palette before
            // the first frame so published PNGs never pick up wallpaper dynamic
            // color or the device's system theme.
            if (actions.screenshotAppearance.isNotEmpty()) {
                // Both pins must land: switching appearance can recreate the activity, and
                // this block runs in lifecycleScope, which dies with it. Order the accent
                // first and keep the pair non-cancellable, or captures keep a stale accent.
                withContext(NonCancellable) {
                    container.prefs.setAppThemeColor(AppThemeColor.PLUM.key)
                    container.prefs.setAppearanceMode(actions.screenshotAppearance)
                }
                DebugTrace.event("op=screenshot phase=appearance value=${actions.screenshotAppearance}")
            }
            if (actions.debugBarcode.isNotBlank()) {
                val normalized = BarcodeCodeNormalizer.normalize(actions.debugBarcode)
                if (normalized != null) {
                    container.barcodeLookupInbox.value = normalized
                    DebugTrace.event("op=barcode phase=inject code=$normalized")
                } else {
                    DebugTrace.event("op=barcode phase=reject raw=${actions.debugBarcode.take(32)}")
                }
            }
            if (actions.resetOnboarding) {
                app.container.prefs.setOnboardingCompleted(false)
                app.container.prefs.setOnboardingDraft(null)
            }
            if (actions.seedFull) {
                container.testDataSeeder.seedFullyUtilized(
                    keto = actions.seedKetoSettings,
                    busyHome = actions.seedBusyHome,
                    macroCycle = actions.seedFullMacroCycle,
                    goalPhases = actions.seedGoalPhases,
                )
            } else {
                if (actions.seedTestData) container.testDataSeeder.seedYear()
                if (actions.seedBodyMetrics) container.testDataSeeder.seedBodyMetrics()
                if (actions.seedBodyMetricsTwoYears) container.testDataSeeder.seedTwoYearsBodyMetrics()
                if (actions.seedKetoSettings) container.testDataSeeder.seedKetoSettings()
                if (actions.seedMacroCycle) {
                    runCatching { container.testDataSeeder.seedMacroCycle() }
                        .onFailure { Log.e(PHOTO_IMPORT_TAG, "seedMacroCycle failed", it) }
                }
                if (actions.seedGoalPhases) {
                    runCatching { container.testDataSeeder.seedGoalPhases() }
                        .onFailure { Log.e(PHOTO_IMPORT_TAG, "seedGoalPhases failed", it) }
                }
            }
            if (actions.seedAnalysisQueue) {
                runCatching { container.testDataSeeder.seedAnalysisQueue() }
                    .onFailure { Log.e(PHOTO_IMPORT_TAG, "seedAnalysisQueue failed", it) }
            }
            if (actions.seedGapFixture) {
                runCatching { container.testDataSeeder.seedGapFixture() }
                    .onFailure { Log.e(PHOTO_IMPORT_TAG, "seedGapFixture failed", it) }
            }
            if (actions.defectGroups.isNotEmpty()) {
                runCatching { container.testDataSeeder.seedDefects(actions.defectGroups) }
                    .onFailure { Log.e(PHOTO_IMPORT_TAG, "seedDefects failed", it) }
            }
            if (actions.seedProfileVariant.isNotEmpty()) {
                runCatching { container.testDataSeeder.seedProfileVariant(actions.seedProfileVariant) }
                    .onFailure { Log.e(PHOTO_IMPORT_TAG, "seedProfileVariant failed", it) }
            }
            if (actions.resetFillMissingBanner) {
                container.prefs.setFillMissingBannerShown(0L)
                container.prefs.setFillMissingBannerDisabled(false)
            }
            if (actions.seedActiveCalories) {
                runCatching { container.testDataSeeder.seedActiveCalories(actions.activeTodayOverride) }
                    .onFailure { Log.e(PHOTO_IMPORT_TAG, "seedActiveCalories failed", it) }
            }
            if (actions.setGaugeMode.isNotEmpty()) {
                runCatching { container.testDataSeeder.setGaugeMode(actions.setGaugeMode) }
                    .onFailure { Log.e(PHOTO_IMPORT_TAG, "setGaugeMode failed", it) }
            }
            if (actions.setShowSteps) container.testDataSeeder.setShowSteps(true)
            actions.setShowActiveCalories?.let {
                runCatching { container.testDataSeeder.setShowActiveCalories(it) }
                    .onFailure { Log.e(PHOTO_IMPORT_TAG, "setShowActiveCalories failed", it) }
            }
            if (actions.clearDebugActivity) {
                runCatching { container.testDataSeeder.clearDebugActivity() }
                    .onFailure { Log.e(PHOTO_IMPORT_TAG, "clearDebugActivity failed", it) }
            }
            actions.setShowRestingShade?.let { container.testDataSeeder.setShowRestingShade(it) }
            if (actions.seedOverGoal) container.testDataSeeder.seedOverGoal()
            if (actions.restoreRealData) container.testDataSeeder.restore()
            // Release screenshot capture: keep the published Home on the core
            // surfaces (after the seed, which enables these trackers).
            if (actions.screenshotLean) {
                container.prefs.setWaterTrackingEnabled(false)
                container.prefs.setNicotineTrackingEnabled(false)
                container.prefs.setCaffeineTrackingEnabled(false)
                container.prefs.setDailyNotesEnabled(false)
                // The seeded custom slot is fixture-named ("Seed Brunch"); the
                // published medical-review frame would show it as the meal type.
                val catalog = container.prefs.mealCatalog.first()
                val relabeled = catalog.copy(
                    meals = catalog.meals.map {
                        if (it.label == "Seed Brunch") it.copy(label = "Brunch") else it
                    },
                )
                if (relabeled != catalog) container.prefs.setMealCatalog(relabeled)
                DebugTrace.event("op=screenshot phase=lean")
            }
            if (actions.demoAi) {
                container.prefs.setDebugDemoAnalysis(true)
                container.prefs.setDebugDemoAnalysisHoldMs(actions.demoAiHoldMs)
            }
            if (actions.demoAiFail) {
                // demo_ai_fail implies the scripted response: the failure must
                // replay the demo progress stream, then throw. Without demo_ai
                // it would make a real (keyed) provider call.
                container.prefs.setDebugDemoAnalysis(true)
                container.prefs.setDebugDemoAnalysisFail(true)
            }
            if (actions.demoAiTruncate) {
                // Same implication as demo_ai_fail: the truncated first leg and
                // the macros retry are scripted, no real provider call (#97).
                container.prefs.setDebugDemoAnalysis(true)
                container.prefs.setDebugDemoAnalysisTruncate(true)
            }
            if (actions.demoAiOff) {
                // Disarm scripted demo responses without wiping DataStore
                // (capture teardown; returns the app to real provider calls).
                container.prefs.setDebugDemoAnalysis(false)
                container.prefs.setDebugDemoAnalysisFail(false)
                container.prefs.setDebugDemoAnalysisTruncate(false)
            }
            if (actions.clearPendingDraft) {
                container.prefs.setPendingFoodAnalysisDraft(null)
                container.prefs.setPendingFoodInputDraft(null)
            }

            // keep_ai: put the snapshot back after the seed wiped the list.
            // Empty snapshots are skipped — writing [] would suppress the
            // first-run ensureAiProfilesMigrated (AI_PROFILES_JSON != null).
            if (aiSnapshot != null) {
                if (aiSnapshot.profiles.isNotEmpty()) {
                    container.prefs.mutateProfiles { list ->
                        list.clear()
                        list.addAll(aiSnapshot.profiles)
                    }
                    aiSnapshot.activeId?.let { container.prefs.setActiveAiProfileId(it) }
                    container.prefs.setFallbackAiProfileId(aiSnapshot.fallbackId)
                }
                DebugTrace.event(
                    "op=seed phase=keepAi profiles=${aiSnapshot.profiles.size} " +
                        "active=${aiSnapshot.activeId != null}",
                )
            }

            // Reminder-chase extras: after the seeds so seed_full cannot
            // overwrite them, before the benchmarks.
            if (actions.weightReminderTime.isNotBlank()) {
                val (h, m) = actions.weightReminderTime.split(":").let { it[0].toInt() to it[1].toInt() }
                container.prefs.setWeightReminderEnabled(true)
                container.prefs.setWeightReminderHour(h)
                container.prefs.setWeightReminderMinute(m)
                val armed = container.prefs.notificationsEnabled.first() &&
                    container.notifications.canPostNotifications()
                if (armed) container.notifications.scheduleWeightReminder(h, m)
                else container.notifications.cancelWeightReminder()
                DebugTrace.event("op=seed phase=weightReminder hour=$h minute=$m armed=$armed")
            }
            if (actions.clearTodayWeight) {
                val zone = ZoneId.systemDefault()
                val today = LocalDate.now(zone)
                val removed = container.weightRepository
                    .entriesInRange(
                        today.atStartOfDay(zone).toInstant(),
                        today.plusDays(1).atStartOfDay(zone).toInstant(),
                    )
                    .filter { it.date.atZone(zone).toLocalDate() == today }
                removed.forEach { container.weightRepository.deleteEntry(it.id) }
                DebugTrace.event("op=seed phase=clearTodayWeight removed=${removed.size}")
            }

            // Flippidity benches go through HomeViewModel (chip cache, uiAck).
            // Gemini analyze+save stays on the repo path (no Home UI).
            val flipReq = when {
                actions.runFlipBenchmark -> PerfBenchRequest.Flip(
                    relog = actions.relogBenchmarkCount,
                    local = actions.localEntryBenchmarkCount,
                    sips = actions.waterSipBenchmarkCount,
                )
                actions.runRelogBenchmark -> PerfBenchRequest.Relog(actions.relogBenchmarkCount)
                actions.runLocalEntryBenchmark ->
                    PerfBenchRequest.LocalEntry(actions.localEntryBenchmarkCount)
                actions.runWaterSipBenchmark ->
                    PerfBenchRequest.WaterSip(actions.waterSipBenchmarkCount)
                actions.runHubBenchmark -> PerfBenchRequest.HubOpen()
                actions.runDaySwitchBenchmark -> PerfBenchRequest.DaySwitch()
                else -> null
            }
            if (flipReq != null) container.perfBenchInbox.value = flipReq
            if (actions.seedProgressiveMeal) container.progressiveSeedInbox.value = 6
            if (actions.runEntryBenchmark) {
                lifecycleScope.launch {
                    EntryPerfBenchmark(container).run(actions.entryBenchmarkCount)
                }
            }
            if (actions.runOnDeviceLlmTest) {
                OnDeviceLlmDebugLauncher.launchIfRequested(
                    scope = lifecycleScope,
                    container = container,
                    config = OnDeviceLlmDebugConfig(
                        enabled = true,
                        backendName = actions.onDeviceLlmBackend,
                        enableMtp = actions.onDeviceLlmMtp,
                        modelFilename = actions.onDeviceLlmModel,
                        tier = actions.onDeviceLlmTier,
                        promptMode = actions.onDeviceLlmPrompt,
                        repeatCount = actions.onDeviceLlmRepeat,
                        clearCache = actions.onDeviceLlmClearCache,
                    ),
                )
            }
            if (actions.runGoalMatrixTest) {
                GoalCalcMatrixDebugLauncher.launchIfRequested(
                    scope = lifecycleScope,
                    container = container,
                    scenarios = actions.goalMatrixScenarios,
                    repeatCount = actions.goalMatrixRepeat,
                    tier = actions.goalMatrixTier,
                    provider = actions.goalMatrixProvider,
                    model = actions.goalMatrixModel,
                )
            }
            if (actions.setOpenRouterKey.isNotBlank()) {
                // Debug-only key import (benchmark key for the goal matrix).
                // Stored in the encrypted KeyStore; never logged; the extra is
                // stripped right after parsing so it cannot re-fire.
                container.keyStore.setApiKey(AIProvider.OPENROUTER, actions.setOpenRouterKey.trim())
            }
            if (actions.seedDebugProfileKey) {
                // Debug-only. The baked key used to land in the legacy slot, which
                // the profile migration deletes. Copy it onto the Gemini profile
                // and make that profile active. Never log the key.
                val key = BuildConfig.GEMINI_API_KEY
                if (key.isNotBlank()) {
                    val gemini = container.prefs.aiProfiles.first()
                        .firstOrNull { it.provider == AIProvider.GEMINI }
                    if (gemini != null) {
                        container.keyStore.setProfileApiKey(gemini.id, key)
                        container.prefs.setActiveAiProfileId(gemini.id.toString())
                        container.prefs.setFallbackEnabled(false)
                    }
                }
            }
            if (actions.diagnoseHealthConnect) {
                HealthConnectDiagnostics.log(
                    this@MainActivity,
                    container.health,
                )
            }
            if (actions.previewDailySummary) {
                runCatching { container.notifications.postDailySummaryNow() }
                    .onFailure { Log.e(PHOTO_IMPORT_TAG, "previewDailySummary failed", it) }
            }
            if (actions.runMealieImportTest) {
                MealieImportDebugLauncher.launchIfRequested(
                    scope = lifecycleScope,
                    container = container,
                    url = actions.mealieTestUrl,
                    token = actions.mealieTestToken,
                )
            }
            Log.d(PHOTO_IMPORT_TAG, "debug actions complete")
        }
    }
}

/** `keep_ai` state captured before a seed launch wipes the AI profile list. */
private data class AiProfileSnapshot(
    val profiles: List<AiProfile>,
    val activeId: String?,
    val fallbackId: String?,
)
