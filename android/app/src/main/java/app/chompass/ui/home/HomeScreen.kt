package app.chompass.ui.home

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import app.chompass.AppContainer
import app.chompass.MainActivity
import app.chompass.R
import app.chompass.models.FoodEntry
import app.chompass.models.LocaleFormat
import app.chompass.models.MacroPlanResolver
import app.chompass.services.grounding.FoodSuggestion
import app.chompass.models.CurrentMealCatalog
import app.chompass.models.FoodSource
import app.chompass.models.toConstituent
import app.chompass.models.offersFavoriteSave
import app.chompass.models.CaffeineEntry
import app.chompass.models.NicotineEntry
import app.chompass.models.builtinCaffeineDefaultMg
import app.chompass.models.HomeCalorieHeroLayout
import app.chompass.models.HomeFoodLogLayout
import app.chompass.models.HomeTrackerPosition
import app.chompass.models.HomeTopNutrient
import app.chompass.models.MilkKind
import app.chompass.models.WaterAmountFormat
import app.chompass.models.WaterEntry
import app.chompass.models.WaterQuickPresets
import app.chompass.models.eaten
import app.chompass.services.FillGapsFeature
import app.chompass.services.FoodPhotoSession
import app.chompass.services.MealShare
import app.chompass.services.OpenFoodFactsService
import app.chompass.services.PerfLog
import app.chompass.services.ShortcutEntryAction
import app.chompass.services.grounding.GroundedEntryFeature
import app.chompass.ui.components.ChompassBottomSheet
import app.chompass.ui.components.ChompassDialog
import app.chompass.ui.components.ChompassDialogActions
import app.chompass.ui.components.ChompassSnackbarHost
import app.chompass.ui.components.contentMaxWidth
import app.chompass.ui.components.rememberChompassSheetState
import app.chompass.ui.components.showUndoSnackbar
import app.chompass.ui.settings.RecalcResultSheet
import app.chompass.ui.components.ChompassSurface
import app.chompass.ui.components.InAppCameraCaptureDialog
import app.chompass.ui.components.MacroCard
import app.chompass.ui.components.StepsCard
import app.chompass.ui.components.WeekEnergyStrip
import app.chompass.ui.components.isDarkTheme
import app.chompass.ui.util.formatClockMillis
import app.chompass.ui.util.formatMinutesOfDay
import app.chompass.ui.navigation.BottomNavScrollPadding
import app.chompass.ui.navigation.BottomFabScrollClearance
import app.chompass.ui.navigation.BottomOverlayPadding
import app.chompass.ui.theme.AppMotion
import app.chompass.ui.theme.CapsuleShape
import app.chompass.ui.theme.dayTypeColor
import app.chompass.ui.theme.nutrientAccentColor
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    container: AppContainer,
    onOpenSettings: (() -> Unit)? = null,
    onOpenDayTypes: (() -> Unit)? = null,
    onOpenFoodSettings: (() -> Unit)? = null,
    /** Plan week canvas (meal planning mode). Null where the canvas is not reachable. */
    onPlanWeek: (() -> Unit)? = null,
) {
    val vm: HomeViewModel = viewModel(factory = HomeViewModel.Factory(container))
    val ui by vm.ui.collectAsStateWithLifecycle()
    val hasTrackers = ui.fastingEnabled || ui.waterTrackingEnabled ||
        ui.nicotineTrackingEnabled || ui.caffeineTrackingEnabled
    val trackersAboveDiary = ui.homeDisplay.trackerPosition == HomeTrackerPosition.ABOVE_DIARY
    val ctx = LocalContext.current
    val textInputDraft by vm.textInputDraft.collectAsStateWithLifecycle()
    val foodSelection by vm.foodSelection.collectAsStateWithLifecycle()
    val seedingSampleData by container.testDataSeeder.seeding.collectAsStateWithLifecycle()
    val weekStartDay by container.prefs.weekStartDay.collectAsStateWithLifecycle(initialValue = app.chompass.models.WeekStartDay.MONDAY)
    // Codeberg #20 phase 2: master AI-features switch — hides the AI entry tiles
    // and the What-if row, and ignores the camera/voice launcher shortcuts.
    val aiFeaturesEnabled by container.prefs.aiFeaturesEnabled.collectAsStateWithLifecycle(initialValue = true)
    val useSystemDateTimePickers by container.prefs.useSystemDateTimePickers.collectAsStateWithLifecycle(initialValue = false)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    vm.setForeground(true)
                    vm.refreshActivitySnapshot()
                }
                Lifecycle.Event.ON_STOP -> vm.setForeground(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Codeberg #53 prompt history: distinct saved analysis prompts (queue
    // entries, newest first), capped, for the note-input sheets' auto-fill.
    val recentPrompts = remember(ui.queueEntries) {
        ui.queueEntries
            .asSequence()
            .mapNotNull { it.note?.trim()?.takeIf(String::isNotEmpty) }
            .distinct()
            .take(10)
            .toList()
    }

    // Upstream #190: sheet-open flags are rememberSaveable so Activity recreation
    // (rotation, theme change) keeps the open dialog/sheet instead of dropping
    // the user back to the diary. Complex values (entries, recipes, recent list)
    // are not Bundle-saveable and stay plain remember; photo bytes already live
    // app-scoped in FoodPhotoSession, never in saveable state.
    var showText by rememberSaveable { mutableStateOf(false) }
    var showVoiceLocal by rememberSaveable { mutableStateOf(false) }
    var showManual by rememberSaveable { mutableStateOf(false) }
    // Quick Paste Nutrition Entry: pasted text parsed on-device into a food row.
    var showQuickPaste by rememberSaveable { mutableStateOf(false) }
    var savedMealsTab by rememberSaveable { mutableStateOf<SavedTab?>(null) }
    var showBarcodeScannerLocal by rememberSaveable { mutableStateOf(false) }
    var showCopyFromDay by rememberSaveable { mutableStateOf(false) }
    var showPasteActions by rememberSaveable { mutableStateOf(false) }
    var completingPasteAction by remember { mutableStateOf<String?>(null) }
    var showAddFoodSheet by rememberSaveable { mutableStateOf(false) }
    // AI fill-missing gaps sheet (Batch 2); session state lives in the engine singleton.
    var showFillGapsSheet by rememberSaveable { mutableStateOf(false) }
    var hubOpenedAtNs by remember { mutableLongStateOf(0L) }
    var showCustomWaterLog by rememberSaveable { mutableStateOf(false) }
    var showWaterHistory by rememberSaveable { mutableStateOf(false) }
    var editingWaterEntry by remember { mutableStateOf<WaterEntry?>(null) }
    var showDailyNoteEditor by rememberSaveable { mutableStateOf(false) }
    var showNicotineCustom by rememberSaveable { mutableStateOf(false) }
    var showNicotineHistory by rememberSaveable { mutableStateOf(false) }
    var editingNicotineEntry by remember { mutableStateOf<NicotineEntry?>(null) }
    var showCaffeineCustom by rememberSaveable { mutableStateOf(false) }
    var showCaffeineHistory by rememberSaveable { mutableStateOf(false) }
    var editingCaffeineEntry by remember { mutableStateOf<CaffeineEntry?>(null) }
    var showManualActive by rememberSaveable { mutableStateOf(false) }
    var editingManualActive by remember { mutableStateOf<app.chompass.models.ManualActiveEntry?>(null) }
    var showGroundedEntry by rememberSaveable { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<FoodEntry?>(null) }
    /** #159: only a saved-food tap focuses the amount when its edit sheet opens. */
    var focusServingOnEdit by remember { mutableStateOf(false) }
    var editingRecipe by remember { mutableStateOf<app.chompass.models.Recipe?>(null) }
    var editingRecipeIsNew by remember { mutableStateOf(false) }
    /** A new recipe left with Back, as JSON. "Create recipe" continues it until saved or cancelled. */
    var newRecipeDraft by rememberSaveable { mutableStateOf<String?>(null) }
    // Saved food or recipe open in the Change sheet; logged only from there.
    var changingMeal by remember { mutableStateOf<FoodEntry?>(null) }
    // Codeberg #66: favorite currently open in the saved-food editor.
    var editingFavorite by remember { mutableStateOf<FoodEntry?>(null) }
    var nutritionDetailScope by rememberSaveable { mutableStateOf<String?>(null) }
    // #60: day-type quick-switch sheet (hero chip).
    var showDayTypeSheet by rememberSaveable { mutableStateOf(false) }
    var showUntrackedSheet by rememberSaveable { mutableStateOf(false) }
    // Codeberg #30: add-food flow. Tapping a tile (or the "+" FAB) marks the
    // flow active; backing out of a flow-launched destination reopens the grid
    // instead of closing the whole flow. Shortcut/share/gallery-launched sheets
    // never enter the flow, so their dismissals close normally. (A "+" that
    // restores the last tool was tried and removed on the maintainer device
    // pass 2026-08-18 — "+" always opens the grid.)
    var addFoodFlowActive by rememberSaveable { mutableStateOf(false) }
    // The flow was opened with Add another: what it picks goes into the meal being
    // built. Cleared after the flow ends, so the callback that ends it still sees it.
    var addingToMeal by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(addFoodFlowActive) {
        if (!addFoodFlowActive) addingToMeal = false
    }

    var showCameraCapture by rememberSaveable { mutableStateOf(false) }
    /** Photo review's initial note, refreshed before adding another image. */
    var initialPhotoNote by rememberSaveable { mutableStateOf("") }
    var initialPhotoWeight by rememberSaveable { mutableStateOf("") }
    /** Scanned code no database knew, kept for the label photo or the manual entry that follows. */
    var labelBarcode by rememberSaveable { mutableStateOf<String?>(null) }
    var manualBarcode by rememberSaveable { mutableStateOf<String?>(null) }
    // Back keeps what was typed, per scanned code; Cancel and Save clear it.
    val manualDrafts = rememberSaveableStateHolder()
    var manualOpening by rememberSaveable { mutableIntStateOf(0) }
    var cameraDeniedFor by rememberSaveable { mutableStateOf<CameraUse?>(null) }
    /** Tip and grams of the Log sheet while its "Add photo" chooser is open. */
    var appendReanalyzeNote by rememberSaveable { mutableStateOf<String?>(null) }
    var appendReanalyzeGrams by rememberSaveable { mutableStateOf<Double?>(null) }
    var showAppendPhotoChooser by rememberSaveable { mutableStateOf(false) }
    /** When true, camera opens without clearing staged photos (Add label / Add photo). */
    var appendToStagedPhotos by rememberSaveable { mutableStateOf(false) }
    val photoSession = container.foodPhotoSession
    fun closeAppendPhotoChooser() {
        showAppendPhotoChooser = false
        appendReanalyzeNote = null
        appendReanalyzeGrams = null
    }
    fun armReanalysis() {
        photoSession.armReanalysis(appendReanalyzeNote, appendReanalyzeGrams)
        closeAppendPhotoChooser()
    }
    val stagedPhotoBytes by photoSession.stagedImages.collectAsStateWithLifecycle()
    val showMultiPhotoCapture by photoSession.reviewOpen.collectAsStateWithLifecycle()
    val isImportingPhotos by photoSession.importFromLibrary.collectAsStateWithLifecycle()
    val importFailedTick by photoSession.importFailedTick.collectAsStateWithLifecycle()
    var showDiscardPhotosConfirm by rememberSaveable { mutableStateOf(false) }
    // Staged photos do not survive process death; drop a restored confirm then.
    LaunchedEffect(Unit) {
        if (photoSession.stagedImages.value.isEmpty()) showDiscardPhotosConfirm = false
    }
    fun clearPhotoInputs() {
        initialPhotoNote = ""
        initialPhotoWeight = ""
        labelBarcode = null
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val photoImportFailedMessage = stringResource(R.string.photo_import_failed)
    // Meal planning: suggestion-row Plan action parks the pick here; the
    // day-picker dialog below turns it into a planned entry.
    var planForDayTarget by remember { mutableStateOf<FoodSuggestion?>(null) }

    fun openGalleryPicker() {
        val activity = ctx.findComponentActivity() as? MainActivity ?: return
        if (showCameraCapture) {
            showCameraCapture = false
            // A cancelled pick must not leave staged photos hidden.
            photoSession.openReviewIfStaged()
            // Post after Dialog window teardown so the Activity Result is not lost.
            activity.window.decorView.post {
                activity.launchFoodGalleryPick()
            }
        } else {
            activity.launchFoodGalleryPick()
        }
    }

    LaunchedEffect(importFailedTick) {
        if (importFailedTick == 0) return@LaunchedEffect
        if (photoSession.stagedImages.value.isEmpty()) clearPhotoInputs()
        snackbarHostState.showSnackbar(photoImportFailedMessage)
    }

    // One-shot "planned for <day>" confirmation after a plan action.
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
        val plannedForPattern = stringResource(R.string.home_planned_for)
    val plannedDateFormat = remember { LocaleFormat.shortDate() }
    LaunchedEffect(ui.plannedAck) {
        val ack = ui.plannedAck ?: return@LaunchedEffect
        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                snackbarHostState.showSnackbar(plannedForPattern.format(ack.second.format(plannedDateFormat)))
        vm.clearPlannedAck()
    }

    // One-time-per-session nudge when a Health Connect mirror write stayed queued.
    val healthSyncFailedMessage = stringResource(R.string.health_sync_failed)
    LaunchedEffect(ui.healthSyncFailed) {
        if (!ui.healthSyncFailed) return@LaunchedEffect
        snackbarHostState.showSnackbar(healthSyncFailedMessage)
        vm.ackHealthSyncFailed()
    }

    AnalysisNoticeEffect(
        notice = ui.analysisNotice,
        snackbarHostState = snackbarHostState,
        onReview = vm::reviewAnalysis,
        onDelete = vm::deleteQueued,
        onShown = vm::clearAnalysisNotice,
    )

    // Plan week canvas handoff: open Home on the tapped chip's day.
    LaunchedEffect(Unit) {
        container.planWeekReturnDay.collect { day ->
            if (day != null) {
                vm.setSelectedDate(day)
                container.planWeekReturnDay.value = null
            }
        }
    }

    // Mid-flight "Add photo" from the Log sheet only — never auto-start LLM on staging.
    val reanalysisPhotos by photoSession.reanalysisPhotos.collectAsStateWithLifecycle()
    LaunchedEffect(reanalysisPhotos) {
        val picked = photoSession.takeReanalysisPhotos() ?: return@LaunchedEffect
        vm.appendPhotosAndReanalyze(picked.images, picked.note, picked.grams)
    }

    // Share-sheet photos only. Merge into FoodPhotoSession while RESUMED so a
    // stopped duplicate MainActivity cannot clear the inbox first.
    val sharedImages by container.sharedImageInbox.collectAsStateWithLifecycle()
    // A lookup holds the Log sheet; an AI analysis just moves to the background
    // once the photos are staged. Read busy through the updated state and wait it
    // out instead of restarting repeatOnLifecycle per flip.
    val analysisBusy by rememberUpdatedState(ui.isLookupBusy)
    LaunchedEffect(sharedImages, lifecycleOwner) {
        if (sharedImages.isEmpty()) return@LaunchedEffect
        snapshotFlow { analysisBusy }.first { !it }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val images = container.sharedImageInbox.value
            if (images.isEmpty() || analysisBusy) return@repeatOnLifecycle
            container.sharedImageInbox.value = emptyList()
            if (photoSession.stagedImages.value.isEmpty()) clearPhotoInputs()
            closeAppendPhotoChooser()
            photoSession.mergeExternalShare(images)
        }
    }

    // Launcher long-press shortcuts (Camera / Voice / Barcode). Keep the action
    // in the app-scoped inbox until the destination UI dismisses — clearing into
    // ephemeral Compose flags alone lost Voice/Barcode after a NavHost remount
    // (e.g. System theme palette refresh on resume), same class of bug as share-ins.
    val shortcutEntry by container.shortcutEntryInbox.collectAsStateWithLifecycle()
    fun clearShortcut(action: ShortcutEntryAction) {
        if (container.shortcutEntryInbox.value == action) {
            container.shortcutEntryInbox.value = null
        }
    }
    val showVoice = aiFeaturesEnabled &&
        (showVoiceLocal ||
            (shortcutEntry == ShortcutEntryAction.VOICE && !ui.isEntryAnalysisBusy))
    // Barcode needs CAMERA permission before the sheet is useful — drive visibility
    // from the local flag only; the sticky inbox re-triggers openBarcodeScanner
    // after a remount until dismiss clears it.
    val showBarcodeScanner = showBarcodeScannerLocal

    fun showCamera() {
        if (appendToStagedPhotos) {
            photoSession.hideReviewKeepStaged()
        } else {
            photoSession.prepareFreshCameraCapture()
            initialPhotoWeight = ""
        }
        showCameraCapture = true
    }

    val cameraPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showCamera()
        } else {
            clearShortcut(ShortcutEntryAction.CAMERA)
            cameraDeniedFor = CameraUse.PHOTO
        }
    }

    fun openCamera(forReanalysis: Boolean = false) {
        if (!forReanalysis) photoSession.cancelReanalysis()
        appendToStagedPhotos = false
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            showCamera()
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    /** Add another photo/label without wiping the staging sheet. */
    fun openCameraAppendStaged() {
        photoSession.cancelReanalysis()
        appendToStagedPhotos = true
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            showCamera()
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(ui.resumeProgressiveCapture) {
        if (ui.resumeProgressiveCapture) {
            vm.consumeResumeProgressiveCapture()
            // Codeberg #78: Add another / Add next ingredient open the full
            // Add Food hub (barcode, frequent, note, photo), not only camera.
            vm.prefetchAddFoodIndex()
            addFoodFlowActive = true
            addingToMeal = true
            showAddFoodSheet = true
        }
    }

    val barcodePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showBarcodeScannerLocal = true
        } else {
            clearShortcut(ShortcutEntryAction.BARCODE)
            cameraDeniedFor = CameraUse.BARCODE
        }
    }

    fun openBarcodeScanner() {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            showBarcodeScannerLocal = true
        } else {
            barcodePermission.launch(Manifest.permission.CAMERA)
        }
    }

    // Drive Camera / Barcode openers from the sticky inbox. Voice is derived
    // above (no opener needed). Do not clear here — clear on dismiss/submit.
    LaunchedEffect(shortcutEntry, ui.isLookupBusy, aiFeaturesEnabled, lifecycleOwner) {
        if (shortcutEntry == null) return@LaunchedEffect
        if (ui.isLookupBusy) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (container.shortcutEntryInbox.value != ShortcutEntryAction.FASTING) vm.sendAnalysisToBackground()
            when (container.shortcutEntryInbox.value) {
                // AI logging is off: camera/voice shortcuts are no-ops (cleared so
                // they cannot re-fire after a remount); barcode stays (OFF lookup).
                ShortcutEntryAction.CAMERA ->
                    if (aiFeaturesEnabled) {
                        initialPhotoNote = ""
                        labelBarcode = null
                        openCamera()
                    } else {
                        clearShortcut(ShortcutEntryAction.CAMERA)
                    }
                ShortcutEntryAction.BARCODE -> openBarcodeScanner()
                ShortcutEntryAction.VOICE ->
                    if (aiFeaturesEnabled) return@repeatOnLifecycle else clearShortcut(ShortcutEntryAction.VOICE)
                // #182: launcher long-press toggles the fast and clears immediately —
                // there is no destination UI, so the sticky-inbox rule doesn't apply.
                ShortcutEntryAction.FASTING -> {
                    vm.toggleFast()
                    clearShortcut(ShortcutEntryAction.FASTING)
                }
                null -> return@repeatOnLifecycle
            }
        }
    }

    val today = ui.today
    val selectedDate = ui.date
    val isToday = selectedDate == today
    val isDark = isDarkTheme()
    val mealGroups = remember(ui.todayEntries, ui.foodLogSortOrder) {
        foodLogMealGroups(ui.todayEntries, ui.foodLogSortOrder)
    }
    // Derived hero state: resolvedDayTargets walks the goal journal +
    // MacroPlanResolver on EVERY getter access, dayTypeActiveStats merges
    // two maps and computes per profile. Remember them per state change
    // instead of paying that per composable frame.
    val resolvedTargets = remember(ui.profile, ui.date, ui.goalJournal, ui.today) { ui.resolvedDayTargets }
    val dayTypeStats = remember(ui.goalJournal, ui.healthEnergyActiveByDay, ui.manualActiveByDay, ui.date) {
        ui.dayTypeActiveStats
    }
    // Codeberg #56 repro instrumentation (TEMP, debug-only): log the rendered
    // meal-group view (ids per section) to separate a state drop from a render
    // drop when comparing against op=homeList phase=emission in logcat.
    // Guarded by PerfLog.enabled: release builds paid the string build per
    // group change for nothing (PerfLog.event is a no-op there).
    if (PerfLog.enabled) {
        LaunchedEffect(mealGroups) {
            val groupsView = mealGroups.joinToString("|") { g ->
                "${g.id}:${g.entries.size}[${g.entries.joinToString(",") { it.id.toString().take(8) }}]"
            }
            PerfLog.event("op=homeList phase=renderGroups n=${mealGroups.size} groups=[$groupsView]")
        }
    }
    var selectedEntryIds by remember(ui.date) { mutableStateOf<Set<UUID>>(emptySet()) }
    var pasteTargetDate by remember { mutableStateOf(today) }
    /** The paste sheet was opened by the edit sheet, not by the user's own selection. */
    var pasteFromEditSheet by remember { mutableStateOf(false) }
    fun resetPasteTargets() {
        pasteTargetDate = today
        if (pasteFromEditSheet) {
            pasteFromEditSheet = false
            selectedEntryIds = emptySet()
        }
    }
    val selectedEntries = remember(ui.todayEntries, selectedEntryIds) {
        ui.todayEntries.filter { it.id in selectedEntryIds }
    }
    val inSelectionMode = selectedEntryIds.isNotEmpty()

    // #159: a freshly logged row can land off-screen (standard sort appends at
    // the bottom), so the entry the user just saved is invisible. Scroll it
    // into view once — single additions only (batch imports must not yank the
    // list), and only when the row is not already composed (a top-side
    // insertion under "latest meals first" must not move the scroll position).
    val foodLogListState = rememberLazyListState()
    var seenEntryIds by remember { mutableStateOf<Set<UUID>?>(null) }
    LaunchedEffect(ui.todayEntries, mealGroups) {
        val ids = ui.todayEntries.mapTo(mutableSetOf()) { it.id }
        val previous = seenEntryIds
        seenEntryIds = ids
        if (previous == null || inSelectionMode) return@LaunchedEffect
        val added = ids - previous
        if (added.size != 1) return@LaunchedEffect
        // Flat item index mirrors the fixed items above the food log: week
        // strip, hero block, spacer, plus the optional seeding notice and the
        // optional daily-note pair; each meal group then contributes its
        // header + rows. Keep in sync with the item list below.
        var index = 3 + (if (seedingSampleData) 1 else 0) + (if (ui.dailyNotesEnabled) 2 else 0)
        var target: Int? = null
        for (group in mealGroups) {
            val position = group.entries.indexOfFirst { it.id in added }
            if (position >= 0) {
                target = index + 1 + position
                break
            }
            index += 1 + group.entries.size
        }
        val flat = target ?: return@LaunchedEffect
        if (foodLogListState.layoutInfo.visibleItemsInfo.any { it.index == flat }) return@LaunchedEffect
        runCatching { foodLogListState.animateScrollToItem(flat) }
    }

    val copied = ui.copiedEntries
    val scope = rememberCoroutineScope()
    val foodRemovedMessage = stringResource(R.string.home_food_removed)
    val undoLabel = stringResource(R.string.action_undo)
    val savedMealLoggedMessage = stringResource(R.string.saved_meal_logged)
    val dayTypeSwitchedMessage = stringResource(R.string.home_day_type_switched)
    val entryDuplicatedMessage = stringResource(R.string.entry_duplicated)
    val recipeDeletedMessage = stringResource(R.string.recipe_deleted)
    val trackerDeletedMessage = stringResource(R.string.history_entry_deleted)
    val waterLoggedPattern = stringResource(R.string.water_logged)
    val waterAmountPattern = stringResource(
        if (ui.weightMetric) R.string.water_amount_ml else R.string.water_amount_fl_oz,
    )

    fun offerUndo(message: String, onUndo: suspend () -> Unit) {
        scope.launch {
            if (snackbarHostState.showUndoSnackbar(message, undoLabel)) {
                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                onUndo()
            }
        }
    }

    val selectionFailedMessage = stringResource(R.string.add_food_select_failed)
    fun logFoodSelectionWithUndo() {
        vm.logFoodSelection(
            onLogged = { entries ->
                val message = ctx.resources.getQuantityString(R.plurals.foods_logged, entries.size, entries.size)
                offerUndo(message) { vm.deleteEntries(entries) }
            },
            onFailed = { scope.launch { snackbarHostState.showSnackbar(selectionFailedMessage) } },
        )
    }

    fun offerRecipeUndo(entries: List<FoodEntry>) {
        offerUndo(savedMealLoggedMessage) { vm.deleteEntries(entries) }
    }

    fun logWaterWithUndo(ml: Int) {
        val shown = if (ui.weightMetric) ml else WaterAmountFormat.flOzFromMl(ml)
        vm.addWater(ml) { sip ->
            offerUndo(waterLoggedPattern.format(waterAmountPattern.format(shown))) { vm.deleteWater(sip.id) }
        }
    }

    // The edit sheet's Delete: the same steps as the row swipe.
    fun deleteEntryWithUndo(entry: FoodEntry) {
        vm.deleteEntry(entry)
        offerUndo(foodRemovedMessage) { vm.restoreEntry(entry) }
    }

    fun deleteRecipeWithUndo(recipe: app.chompass.models.Recipe) {
        val position = scope.async { container.recipeRepository.deleteRecipe(recipe) }
        offerUndo(recipeDeletedMessage) {
            container.recipeRepository.restoreRecipe(recipe, position.await())
        }
    }

    // One-shot "saved to favorites" confirmation after a barcode favorites
    // save. Undo removes the favorite again; a replace (same name) is
    // not undoable — the previous copy was not kept.
    val savedToFavoritesMessage = stringResource(R.string.saved_to_favorites)
    LaunchedEffect(ui.savedFavoriteAck) {
        val ack = ui.savedFavoriteAck ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = savedToFavoritesMessage,
            actionLabel = if (ack.inserted) undoLabel else null,
            // Debug-only: `debug_snackbar_persistent` keeps the Undo action
            // dumpable for a device pass instead of auto-dismissing.
            duration = if (container.debugPersistentSnackbars) {
                SnackbarDuration.Indefinite
            } else {
                SnackbarDuration.Short
            },
        )
        if (result == SnackbarResult.ActionPerformed) {
            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            vm.toggleFavorite(ack.entry)
        }
        vm.clearSavedFavoriteAck()
    }

    // Codeberg #30: add-food flow helper. Backing out of a flow-launched
    // destination reopens the grid instead of closing the whole flow. No-op
    // when the destination came from outside the flow (shortcut, share,
    // gallery).
    fun returnToAddFoodGrid() {
        if (addFoodFlowActive) showAddFoodSheet = true
    }

    /** After the first ingredient is in the draft, dismiss camera/note/review
     *  back to the meal sheet, not the Add Food hub (chip would sit behind it). */
    fun returnToDraftOrAddFoodGrid() {
        val draft = ui.progressiveMeal
        if (draft != null && draft.items.isNotEmpty()) {
            vm.showProgressiveMealSheet(true)
        } else {
            returnToAddFoodGrid()
        }
    }

    fun openAddFoodHub() {
        // Warm the hub recents while the sheet animates open.
        if (PerfLog.enabled) hubOpenedAtNs = System.nanoTime()
        vm.prefetchAddFoodIndex()
        // Codeberg #30: "+" always opens the grid (a last-tool restore
        // was tried and removed on the maintainer device pass
        // 2026-08-18); backing out of a destination returns here.
        addFoodFlowActive = true
        showAddFoodSheet = true
    }

    // Height of the status rows floating above the nav bar: the list scrolls past
    // them and the snackbar sits above them.
    var homeRowsHeight by remember { mutableStateOf(0.dp) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    // No topBar: the empty TopAppBar used to act as the status-bar spacer, but the
    // ad strip above this screen (TabWithBanner) now owns that inset.
    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = {
            // Custom docked bottom nav overlays the Scaffold; lift the host so
            // snackbars (delete-undo, paste confirmation) are not hidden behind
            // the pill — and the docked Add FAB (audit R2, device 2026-11-10:
            // the delete-undo action's tap zone sat under the FAB, so an Undo
            // tap opened the hub). BottomFabScrollClearance is the same FAB
            // footprint the food-log list already scrolls past (#156).
            // These sheets draw the same snackbar over themselves.
            val sheetHasSnackbar = showWaterHistory || showNicotineHistory || showCaffeineHistory ||
                showManualActive || savedMealsTab != null
            if (!sheetHasSnackbar) {
                ChompassSnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = BottomOverlayPadding + BottomFabScrollClearance + homeRowsHeight),
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
        LazyColumn(
            state = foodLogListState,
            modifier = Modifier
                .contentMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                top = 8.dp,
                // #156: the Add FAB docks above the pill, so the list must
                // scroll past it — BottomNavScrollPadding alone left the last
                // row's trailing chips behind the button at max scroll.
                bottom = BottomNavScrollPadding + BottomFabScrollClearance + homeRowsHeight
            )
        ) {

            // Week strip — 52 past weeks + current + 8 future (Codeberg #96).
            item {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    // Type dots + untracked dashes for the whole strip window (UI-UX §10).
                    val stripDates = remember(weekStartDay) { weekStripDates(weekStartDay) }
                    val stripMarkers = remember(ui.profile, stripDates) {
                        dayTypeMarkerMaps(ui.profile, vm.weekDayTypes(stripDates))
                    }
                    val stripUntracked = remember(ui.untrackedDays) { isoToLocalDates(ui.untrackedDays) }
                    WeekEnergyStrip(
                        selectedDate = selectedDate,
                        onSelect = { vm.setSelectedDate(it) },
                        weekStartDay = weekStartDay,
                        typeColorsByDate = stripMarkers.first,
                        typeNamesByDate = stripMarkers.second,
                        untrackedDates = stripUntracked,
                    )
                }
            }
            if (seedingSampleData) {
                item {
                    Text(
                        text = stringResource(R.string.home_loading_sample_data),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }

            // Calorie hero + macros + View More — grouped so the day-swipe gesture covers only
            // this top region, not the food log below "View More". Swipe left/right to change day;
            // the horizontal-only detector lets the LazyColumn keep scrolling vertically.
            item {
                val canSwipeForward = canAdvanceDiaryDay(selectedDate, today)
                val prevDayLabel = stringResource(R.string.home_a11y_prev_day)
                val nextDayLabel = stringResource(R.string.home_a11y_next_day)
                Column(
                    modifier = Modifier
                        .pointerInput(selectedDate) {
                            var accum = 0f
                            var horizontalLocked = false
                            val threshold = 120.dp.toPx()
                            val deadZone = 16.dp.toPx()
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    accum = 0f
                                    horizontalLocked = false
                                },
                                onDragCancel = {
                                    accum = 0f
                                    horizontalLocked = false
                                },
                                onHorizontalDrag = { change, amount ->
                                    accum += amount
                                    if (!horizontalLocked && kotlin.math.abs(accum) > deadZone) {
                                        horizontalLocked = true
                                    }
                                    if (horizontalLocked) {
                                        change.consume()
                                    }
                                },
                                onDragEnd = {
                                    if (accum > threshold) {
                                        vm.setSelectedDate(selectedDate.minusDays(1))
                                    } else if (accum < -threshold) {
                                        val next = selectedDate.plusDays(1)
                                        if (canAdvanceDiaryDay(selectedDate, today)) vm.setSelectedDate(next)
                                    }
                                    accum = 0f
                                    horizontalLocked = false
                                }
                            )
                        }
                        .semantics {
                            customActions = buildList {
                                add(
                                    CustomAccessibilityAction(prevDayLabel) {
                                        vm.setSelectedDate(selectedDate.minusDays(1))
                                        true
                                    },
                                )
                                if (canSwipeForward) {
                                    add(
                                        CustomAccessibilityAction(nextDayLabel) {
                                            vm.setSelectedDate(selectedDate.plusDays(1))
                                            true
                                        },
                                    )
                                }
                            }
                        }
                ) {
                    // Decorative day-swipe affordance: the chevrons fade with the
                    // hero drag handler's reachability (backward is always allowed;
                    // forward stops at the diary's today limit). Decorative only —
                    // TalkBack prev/next-day actions live on the hero region.
                    Row(
                        Modifier.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DaySwipeChevron(backward = true, visible = true)
                        Spacer(Modifier.width(2.dp))
                        AnimatedContent(
                            targetState = selectedDate,
                            transitionSpec = {
                                val dir = if (targetState > initialState) 1 else -1
                                (fadeIn(animationSpec = AppMotion.spatialSpring()) +
                                    slideInHorizontally(animationSpec = AppMotion.spatialSpring()) { dir * it / 8 })
                                    .togetherWith(
                                        fadeOut(animationSpec = AppMotion.spatialSpring()) +
                                            slideOutHorizontally(animationSpec = AppMotion.spatialSpring()) { -dir * it / 8 },
                                    )
                            },
                            label = "dayCaption",
                            contentAlignment = Alignment.CenterStart,
                        ) { date ->
                            if (date == today) {
                                Text(
                                    stringResource(R.string.home_today),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                val jumpCd = stringResource(R.string.home_jump_to_today)
                                // Date plus a Today pill: the whole strip jumps back,
                                // not just the date text.
                                Row(
                                    Modifier
                                        .clickable { vm.setSelectedDate(LocalDate.now()) }
                                        .semantics { contentDescription = jumpCd },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        date.format(LocaleFormat.mediumDate()),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        shape = CapsuleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                    ) {
                                        Row(
                                            Modifier.padding(start = 8.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                stringResource(R.string.home_today),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                            Icon(
                                                Icons.AutoMirrored.Outlined.Reply,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.width(2.dp))
                        DaySwipeChevron(backward = false, visible = canSwipeForward)
                    }
                    val baseGoal = ui.gaugeBaseCalorieGoal
                    val activeCalories = ui.displayActiveCalories
                    val calorieMode = ui.effectiveCalorieMode
                    if (ui.homeDisplay.calorieHeroLayout != HomeCalorieHeroLayout.HIDDEN) {
                        CalorieHero(
                            current = ui.loggedCaloriesToday,
                            baseGoal = baseGoal,
                            planned = ui.plannedCaloriesToday,
                        activeCalories = activeCalories,
                        displayMode = calorieMode,
                        dayTypeLabel = ui.dayTypeLabel,
                        dayTypeColor = ui.resolvedDayTargets.profileId?.let { id ->
                            ui.profile?.macroPlan?.profileById(id)
                                ?.let { p -> dayTypeColor(p.colorKey, id) }
                        },
                        onDayTypeClick = { showDayTypeSheet = true },
                        untracked = ui.viewedDayUntracked,
                        onUntrackedClick = { showUntrackedSheet = true },
                        activeCalorieSource = ui.resolvedActiveBurn?.source,
                        showActiveCalories = ui.homeDisplay.showActiveCalories,
                        liveActiveBurn = ui.liveActiveBurn,
                        burnShade = ui.activeBurnShade,
                        restingBurn = ui.restingBurnToday,
                        recalcDetailsAvailable = ui.lastRecalcSheet != null,
                        onShowRecalcDetails = { vm.openRecalcDetails() },
                            goalDerivation = ui.goalDerivation,
                            layout = ui.homeDisplay.calorieHeroLayout,
                            displayTarget = ui.heroCalorieGoal,
                            budgetClass = ui.budgetClassCue,
                        )
                    }
                    if (ui.homeDisplay.showSteps) {
                        Spacer(Modifier.height(4.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            StepsCard(
                                steps = ui.activitySnapshot.steps,
                                goal = ui.homeDisplay.stepGoal,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                    } else {
                        Spacer(Modifier.height(4.dp))
                    }
                    // Current/goal resolved once per state change instead of
                    // per card per recomposition (current() scans the day's
                    // entries; goal() re-derives from the resolved targets).
                    val loggedEntries = remember(ui.todayEntries) {
                        ui.todayEntries.filter { !it.planned }
                    }
                    val plannedEntries = remember(ui.todayEntries) {
                        ui.todayEntries.filter { it.planned }
                    }
                    val macroCardValues = remember(
                        ui.homeTopNutrients, loggedEntries, plannedEntries, resolvedTargets,
                        ui.profile, ui.optionalNutrientGoals, ui.macroGoalScale, ui.caffeineTodayMg,
                    ) {
                        ui.homeTopNutrients.associateWith { nutrient ->
                            val logged = when (nutrient) {
                                HomeTopNutrient.CALORIES -> ui.loggedCaloriesToday.toDouble()
                                HomeTopNutrient.CAFFEINE -> ui.caffeineTodayMg
                                else -> nutrient.current(loggedEntries)
                            }
                            val planned = when (nutrient) {
                                HomeTopNutrient.CALORIES -> ui.plannedCaloriesToday.toDouble()
                                HomeTopNutrient.CAFFEINE -> 0.0
                                else -> nutrient.current(plannedEntries)
                            }
                            val goal = if (nutrient == HomeTopNutrient.CALORIES) {
                                ui.heroCalorieGoal
                            } else {
                                nutrient.goal(resolvedTargets, ui.profile, ui.optionalNutrientGoals, ui.macroGoalScale)
                            }
                            Triple(logged, planned, goal)
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ui.homeTopNutrients.forEach { nutrient ->
                            val (current, planned, goal) = macroCardValues.getValue(nutrient)
                            MacroCard(
                                label = stringResource(nutrient.displayNameRes),
                                shortLabel = stringResource(
                                    ui.homeDisplay.cardLabelRes(nutrient)
                                ),
                                current = current,
                                goal = goal,
                                fatFloor = nutrient == HomeTopNutrient.FAT ||
                                    nutrient == HomeTopNutrient.FIBER,
                                isEnergy = nutrient == HomeTopNutrient.CALORIES,
                                unit = stringResource(nutrient.unitRes),
                                accentColor = nutrientAccentColor(nutrient),
                                modifier = Modifier.weight(1f),
                                planned = planned,
                                layout = ui.homeDisplay.macroCardLayout,
                            )
                        }
                    }
                    // Legend for the +/− status glyphs on the macro cards;
                    // only meaningful when at least one macro has a goal.
                    if (ui.homeTopNutrients.any { macroCardValues.getValue(it).third > 0 }) {
                        Text(
                            stringResource(R.string.home_macro_status_legend),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp),
                        )
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Box(modifier = Modifier.clickable { nutritionDetailScope = "day" }) {
                            ViewMoreButton()
                        }
                    }
                }
            }

            if (hasTrackers && trackersAboveDiary) {
                item(key = "trackers") {
                    HomeTrackerBlock(
                        ui = ui,
                        onStartFast = vm::startFast,
                        onStopFast = vm::stopFast,
                        onOpenSettings = onOpenSettings,
                        onOpenWaterHistory = { showWaterHistory = true },
                        onLogWater = ::logWaterWithUndo,
                        onOpenNicotineHistory = { showNicotineHistory = true },
                        onOpenCaffeineHistory = { showCaffeineHistory = true },
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }

            // Food log
            item { Spacer(Modifier.height(4.dp)) }
            // Daily note (Codeberg #58a): day-scoped like the water card, so it
            // follows the selected day (today, past, or planned future). Only when the
            // optional tracker is enabled (Settings → Trackers & Reminders).
            if (ui.dailyNotesEnabled) {
                item(key = "daily-note-${selectedDate}") {
                    DailyNoteCard(
                        note = ui.dailyNote,
                        onClick = { showDailyNoteEditor = true },
                    )
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
            if (ui.diaryLoaded && mealGroups.isEmpty()) {
                item { SectionHeader(if (isToday) stringResource(R.string.home_todays_food) else stringResource(R.string.home_food_log)) }
                item {
                    SectionCardWrapper(isFirst = true, isLast = true) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
                            Text(
                                stringResource(
                                    if (selectedDate.isAfter(today)) R.string.home_no_foods_planned
                                    else R.string.home_no_foods_logged,
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = { openAddFoodHub() }) {
                                Text(stringResource(R.string.home_add_food))
                            }
                        }
                    }
                }
            } else {
                for ((groupIndex, group) in mealGroups.withIndex()) {
                    item(key = "header-${group.id}") {
                        MealSectionHeader(
                            meal = group.meal,
                            totalCalories = group.totalCalories,
                            totalProtein = group.totalProtein,
                            totalCarbs = group.totalCarbs,
                            totalFat = group.totalFat,
                            totalFiber = group.totalFiber,
                            totalSugar = group.totalSugar,
                            macroChips = ui.foodLogMacroChips,
                            onClick = { nutritionDetailScope = group.id },
                        )
                    }
                    // Group-scoped row keys (#56): an entry moving between meal
                    // groups (Meal Type edit) must dispose its old row and compose
                    // a fresh one under the destination group instead of relying
                    // on LazyColumn move-in-place layout, which on slow devices
                    // left the moved row composed but drawn at a stale offset
                    // (card vanished until restart; state/groups stayed correct).
                    // Membership is part of the key too: the *unmoved* sibling in
                    // the destination group kept a stable key after 3.24.1/4.0.0
                    // and still vanished ~1/10 times (self-heals on date switch).
                    val groupMembership = group.entries.joinToString(",") { it.id.toString() }
                    itemsIndexed(
                        group.entries,
                        key = { _, entry -> "${group.id}:$groupMembership:${entry.id}" },
                        contentType = { _, _ -> "food-row" },
                    ) { index, entry ->
                        // Codeberg #56 repro instrumentation (TEMP, debug-only):
                        // log every row entering/leaving composition so logcat
                        // can catch a render drop — a row present in the groups
                        // (op=homeList phase=renderGroups) but never composed
                        // here, or composed then disposed, is the composition
                        // drop the state/group logs cannot see.
                        DisposableEffect(entry.id) {
                            PerfLog.event(
                                "op=homeList phase=rowComposed id=${entry.id.toString().take(8)} " +
                                    "meal=${entry.mealType} group=${group.id}",
                            )
                            onDispose {
                                PerfLog.event(
                                    "op=homeList phase=rowDisposed id=${entry.id.toString().take(8)} " +
                                        "meal=${entry.mealType} group=${group.id}",
                                )
                            }
                        }
                        val isFirst = index == 0
                        val isLast = index == group.entries.lastIndex
                        val rowShape = sectionCardShape(isFirst, isLast)
                        SectionCardWrapper(isFirst = isFirst, isLast = isLast, transparent = true) {
                            // Tap row -> open EditFoodEntrySheet (matches iOS .onTapGesture).
                            // Swipe trailing edge -> delete; swipe leading edge -> toggle favorite.
                            // Mirrors iOS ContentView.swift .swipeActions(edge: .trailing) on the row,
                            // which exposes Delete (destructive) + Favorite/Unfavorite buttons.
                            val isSelected = selectedEntryIds.contains(entry.id)
                            val onSelectToggle = {
                                selectedEntryIds = if (selectedEntryIds.contains(entry.id)) {
                                    selectedEntryIds - entry.id
                                } else {
                                    selectedEntryIds + entry.id
                                }
                            }
                            if (inSelectionMode) {
                                Box(
                                    modifier = Modifier.combinedClickable(
                                        onClick = onSelectToggle,
                                        onLongClick = onSelectToggle
                                    )
                                ) {
                                    FoodRow(
                                        entry = entry,
                                        isFavorite = ui.isFavorite(entry),
                                        rowShape = rowShape,
                                        isSelected = isSelected,
                                        macroChips = ui.foodLogMacroChips,
                                        compact = ui.homeDisplay.foodLogLayout != HomeFoodLogLayout.CLASSIC,
                                    )
                                }
                            } else {
                                val isFav = ui.isFavorite(entry)
                                SwipeableFoodRow(
                                    entry = entry,
                                    isFavorite = isFav,
                                    rowShape = rowShape,
                                    macroChips = ui.foodLogMacroChips,
                                    compact = ui.homeDisplay.foodLogLayout != HomeFoodLogLayout.CLASSIC,
                                    onTap = { editingEntry = entry },
                                    onLongPress = { selectedEntryIds = setOf(entry.id) },
                                    onDelete = {
                                        vm.deleteEntry(entry)
                                        scope.launch {
                                            val result = snackbarHostState.showSnackbar(
                                                message = foodRemovedMessage,
                                                actionLabel = undoLabel,
                                                // Audit R2: Short expired before a
                                                // user could react on-device.
                                                duration = SnackbarDuration.Long,
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                vm.restoreEntry(entry)
                                            }
                                        }
                                    },
                                    onToggleFavorite = { vm.toggleFavorite(entry) },
                                    onLogNow = { scope.launch { vm.logPlannedEntryNow(it) } },
                                )
                            }
                            if (index != group.entries.lastIndex) Divider()
                        }
                    }
                }
            }

            // Trackers sit below the diary by default: the food log is the
            // primary surface, and four tracker rows above it pushed the day's
            // meals off the first screen. Customize Home can move them above.
            if (hasTrackers && !trackersAboveDiary) {
                item(key = "trackers") {
                    HomeTrackerBlock(
                        ui = ui,
                        onStartFast = vm::startFast,
                        onStopFast = vm::stopFast,
                        onOpenSettings = onOpenSettings,
                        onOpenWaterHistory = { showWaterHistory = true },
                        onLogWater = ::logWaterWithUndo,
                        onOpenNicotineHistory = { showNicotineHistory = true },
                        onOpenCaffeineHistory = { showCaffeineHistory = true },
                    )
                }
            }
        }

        // The docked FAB becomes a contextual action stack while diary rows are selected.
        if (inSelectionMode) {
            val pasteBusy = ui.saving
            val originalTimes = remember(copied, ctx) {
                copied.map { it.timestamp.toEpochMilli() }
                    .sorted()
                    .map { formatClockMillis(ctx, it) }
                    .distinct()
                    .joinToString(", ")
            }
            val loggingTime = ui.logTimeOverride ?: LocalTime.now()
            val loggingTimeText = formatMinutesOfDay(
                ctx,
                loggingTime.hour * 60 + loggingTime.minute,
            )
            val pasteStripDates = remember(weekStartDay) { weekStripDates(weekStartDay) }
            val pasteStripMarkers = remember(ui.profile, pasteStripDates) {
                dayTypeMarkerMaps(ui.profile, vm.weekDayTypes(pasteStripDates))
            }
            val pasteStripUntracked = remember(ui.untrackedDays) { isoToLocalDates(ui.untrackedDays) }
            val pasteDateFormat = remember {
                java.time.format.DateTimeFormatter.ofPattern("d MMM", LocaleFormat.displayLocale())
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 24.dp, bottom = BottomOverlayPadding),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {

                FloatingActionButton(
                    onClick = {
                        MealShare.share(ctx, selectedEntries)
                        selectedEntryIds = emptySet()
                        resetPasteTargets()
                        showPasteActions = false
                    }
                ) {
                    Icon(
                        Icons.Filled.Share,
                        contentDescription = stringResource(R.string.cd_share_meal),
                    )
                }
                FloatingActionButton(
                    onClick = {
                        completingPasteAction = null
                        vm.setCopiedEntries(selectedEntries)
                        pasteTargetDate = today
                        showPasteActions = true
                    },
                ) {
                    Icon(
                        Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_entries),
                    )
                }
                FloatingActionButton(
                    onClick = {
                        editingRecipe = app.chompass.models.Recipe.fromDiaryEntries(selectedEntries)
                        editingRecipeIsNew = true
                        selectedEntryIds = emptySet()
                    },
                ) {
                    Icon(
                        Icons.Filled.Restaurant,
                        contentDescription = stringResource(R.string.cd_make_recipe),
                    )
                }
                FloatingActionButton(
                    onClick = {
                        val entries = selectedEntries
                        selectedEntryIds = emptySet()
                        vm.deleteEntries(entries)
                        scope.launch {
                            val result = snackbarHostState.showSnackbar(
                                message = foodRemovedMessage,
                                actionLabel = undoLabel,
                                duration = SnackbarDuration.Long,
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                vm.restoreEntries(entries)
                            }
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.action_delete),
                    )
                }
                FloatingActionButton(
                    onClick = {
                        vm.clearCopiedEntries()
                        selectedEntryIds = emptySet()
                        resetPasteTargets()
                        showPasteActions = false
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                    )
                }
                FloatingActionButton(
                    onClick = {
                        if (PerfLog.enabled) hubOpenedAtNs = System.nanoTime()
                        vm.prefetchAddFoodIndex()
                        addFoodFlowActive = true
                        showAddFoodSheet = true
                    },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = stringResource(R.string.cd_add_food),
                    )
                }
            }
            if (showPasteActions && copied.isNotEmpty()) {
                val selectedDatesText = remember(pasteTargetDate) {
                    pasteTargetDate.format(pasteDateFormat)
                }
                val pasteSheetState = rememberChompassSheetState()
                fun finishPaste(actionId: String, action: () -> Unit) {
                    if (completingPasteAction != null) return
                    completingPasteAction = actionId
                    scope.launch {
                        delay(400)
                        action()
                        vm.clearCopiedEntries()
                        selectedEntryIds = emptySet()
                        resetPasteTargets()
                        completingPasteAction = null
                        // Wait for the sheet to finish hiding.
                        pasteSheetState.hide()
                        showPasteActions = false
                        val result = snackbarHostState.showSnackbar(
                            message = ctx.resources.getQuantityString(
                                R.plurals.paste_complete_n, copied.size, copied.size,
                            ),
                            actionLabel = undoLabel,
                            // Batch actions undo a whole day's worth of rows;
                            // Short expired before a user could react.
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            vm.undoPaste()
                        }
                    }
                }
                ChompassBottomSheet(sheetState = pasteSheetState, onDismiss = {
                    // Clear the clipboard when the sheet closes or is minimised.
                    vm.clearCopiedEntries()
                    resetPasteTargets()
                    showPasteActions = false
                }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (pasteFromEditSheet) stringResource(R.string.edit_copy_to_day)
                                else pluralStringResource(R.plurals.paste_n_entries, copied.size, copied.size),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            IconButton(onClick = {
                                vm.clearCopiedEntries()
                                selectedEntryIds = emptySet()
                                resetPasteTargets()
                                showPasteActions = false
                            }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_dismiss_paste),
                                )
                            }
                        }
                        WeekEnergyStrip(
                            selectedDate = pasteTargetDate,
                            onSelect = { pasteTargetDate = it },
                            weekStartDay = weekStartDay,
                            typeColorsByDate = pasteStripMarkers.first,
                            typeNamesByDate = pasteStripMarkers.second,
                            untrackedDates = pasteStripUntracked,
                            showMonth = true,
                        )
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PasteQuickActionButton(
                                destination = stringResource(R.string.paste_at_original_times),
                                targetDate = selectedDatesText,
                                times = originalTimes,
                                icon = Icons.Filled.AddCircle,
                                enabled = !pasteBusy && completingPasteAction == null,
                                completed = completingPasteAction == "original",
                                onClick = {
                                    val target = pasteTargetDate
                                    val rows = copied
                                    finishPaste("original") {
                                        vm.pasteEntriesAtOriginalTimes(rows, target)
                                    }
                                },
                            )
                            PasteQuickActionButton(
                                destination = stringResource(R.string.paste_at_current_time),
                                targetDate = selectedDatesText,
                                times = loggingTimeText,
                                icon = Icons.Filled.Today,
                                enabled = !pasteBusy && completingPasteAction == null,
                                completed = completingPasteAction == "current",
                                onClick = {
                                    val target = pasteTargetDate
                                    val rows = copied
                                    finishPaste("current") {
                                        vm.copyEntriesToDate(rows, target)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        } else {
            // Normal add-food action.
            FloatingActionButton(
                onClick = {
                    if (PerfLog.enabled) hubOpenedAtNs = System.nanoTime()
                    vm.prefetchAddFoodIndex()
                    addFoodFlowActive = true
                    showAddFoodSheet = true
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 24.dp, bottom = BottomOverlayPadding),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = stringResource(R.string.cd_add_food),
                )
            }
        }
        val draftForChip = ui.progressiveMeal
        val showProgressiveChip = !ui.showProgressiveMealSheet &&
            draftForChip != null &&
            draftForChip.items.isNotEmpty() &&
            !ui.showFoodResultSheet &&
            !ui.resumeProgressiveCapture &&
            !showAddFoodSheet &&
            !showCameraCapture &&
            !showMultiPhotoCapture
        if (showProgressiveChip) {
            FloatingActionButton(
                onClick = { vm.showProgressiveMealSheet(true) },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 24.dp, bottom = BottomOverlayPadding),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Text(
                    stringResource(R.string.progressive_meal_continue, draftForChip.items.size),
                    modifier = Modifier.padding(horizontal = 12.dp),
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        // Recovered review chip: a dismissed completed AI review, kept so the
        // analysis is not wasted. Tap reopens the review sheet; X discards.
        val recoveredReview = ui.recoveredReview
        val showRecoveredChip = recoveredReview != null &&
            !ui.showFoodResultSheet &&
            !ui.showProgressiveMealSheet &&
            !ui.showAnalysisQueue &&
            !showAddFoodSheet &&
            !showCameraCapture &&
            !showMultiPhotoCapture &&
            !inSelectionMode
        // AI fill-missing banner (Batch 2): same guard family; the engine's
        // once-per-day + sticky-dismissal gate already nulls it after first show.
        val fillGapsBanner = ui.fillGapsBanner
        val showFillGapsChip = FillGapsFeature.ENABLED && fillGapsBanner != null &&
            !ui.showFoodResultSheet &&
            !ui.showProgressiveMealSheet &&
            !ui.showAnalysisQueue &&
            !showAddFoodSheet &&
            !showCameraCapture &&
            !showMultiPhotoCapture &&
            !inSelectionMode
        val dayTypePrompt = ui.dayTypePrompt
        val showDayTypePrompt = dayTypePrompt != null &&
            !showDayTypeSheet &&
            !ui.showFoodResultSheet &&
            !ui.showProgressiveMealSheet &&
            !ui.showAnalysisQueue &&
            !showAddFoodSheet &&
            !showCameraCapture &&
            !showMultiPhotoCapture &&
            !inSelectionMode
        val analysisRows = remember(ui.queueEntries, ui.activeRun) {
            analysisStatusRows(ui.queueEntries, ui.activeRun)
        }
        val showAnalysisRows = analysisRows.isNotEmpty() &&
            !ui.showFoodResultSheet &&
            !ui.showProgressiveMealSheet &&
            !ui.showAnalysisQueue &&
            !showAddFoodSheet &&
            !showCameraCapture &&
            !showMultiPhotoCapture &&
            !inSelectionMode
        LaunchedEffect(fillGapsBanner != null) {
            if (FillGapsFeature.ENABLED && fillGapsBanner != null) vm.onFillGapsBannerShown()
        }
        val showHomeRows = showAnalysisRows || showRecoveredChip || showFillGapsChip || showDayTypePrompt
        LaunchedEffect(showHomeRows) { if (!showHomeRows) homeRowsHeight = 0.dp }
        if (showHomeRows) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = BottomOverlayPadding + 64.dp)
                    .onSizeChanged { homeRowsHeight = with(density) { it.height.toDp() + 8.dp } }
                    .zIndex(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (showDayTypePrompt && dayTypePrompt != null) {
                    val promptText = if (dayTypePrompt.suggestedName != null) {
                        stringResource(
                            R.string.home_day_type_diverge_named,
                            dayTypePrompt.suggestedName,
                            dayTypePrompt.currentName,
                        )
                    } else {
                        stringResource(R.string.home_day_type_diverge_unnamed, dayTypePrompt.currentName)
                    }
                    ChompassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDayTypeSheet = true },
                        cornerRadius = 16.dp,
                        padding = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                promptText,
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = vm::dismissDayTypePrompt,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_dismiss_day_type_prompt),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
                if (showFillGapsChip && fillGapsBanner != null) {
                    ChompassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showFillGapsSheet = true
                            },
                        cornerRadius = 16.dp,
                        padding = 0.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                pluralStringResource(R.plurals.home_fill_gaps_banner, fillGapsBanner.count, fillGapsBanner.count),
                                modifier = Modifier.weight(1f, fill = false),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = { vm.onFillGapsBannerDismissed() },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_dismiss_fill_gaps_banner),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                if (showAnalysisRows) {
                    AnalysisStatusRows(
                        rows = analysisRows,
                        store = container.analysisQueue,
                        onReopen = vm::reopenAnalysis,
                        onCancel = vm::cancelAnalysis,
                        onReview = vm::reviewAnalysis,
                        onRetry = vm::retryAnalysis,
                        onOpenQueue = vm::openQueue,
                        onDismiss = vm::dismissAnalysisRow,
                    )
                }
                if (showRecoveredChip && recoveredReview != null) {
                    ChompassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = vm::restoreRecoveredReview),
                        cornerRadius = 16.dp,
                        padding = 0.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                stringResource(
                                    R.string.recovered_review_chip,
                                    recoveredReview.analysis.name
                                ),
                                modifier = Modifier.weight(1f, fill = false),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = vm::discardRecoveredReview,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_discard_recovered_review),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }

    LaunchedEffect(showAddFoodSheet) {
        if (showAddFoodSheet) {
            if (PerfLog.enabled && hubOpenedAtNs != 0L) {
                val ms = (System.nanoTime() - hubOpenedAtNs) / 1_000_000
                PerfLog.event("op=hubOpen phase=sheetVisible ms=$ms")
            }
            vm.prefetchAddFoodSavedRows()
        }
    }

    if (showAddFoodSheet) {
        AddFoodSheet(
            aiFeaturesEnabled = aiFeaturesEnabled,
            waterTrackingEnabled = ui.waterTrackingEnabled,
            waterQuickPresetsMl = ui.waterQuickPresetsMl,
            waterUseMetric = ui.weightMetric,
            savedTab = ui.addFoodSavedTab,
            savedRows = ui.addFoodSavedRows,
            onSavedTabChange = vm::selectAddFoodSavedTab,
            onPhoto = { query ->
                addFoodFlowActive = true
                initialPhotoNote = query
                labelBarcode = null
                openCamera()
            },
            onNote = {
                addFoodFlowActive = true
                showText = true
            },
            onSavedMeals = {
                addFoodFlowActive = true
                savedMealsTab = SavedTab.RECENTS
            },
            onVoice = {
                addFoodFlowActive = true
                showVoiceLocal = true
            },
            onBarcode = {
                addFoodFlowActive = true
                openBarcodeScanner()
            },
            onManual = {
                addFoodFlowActive = true
                showManual = true
            },
            onQuickPaste = {
                addFoodFlowActive = true
                showQuickPaste = true
            },
            onCopyFromDay = {
                addFoodFlowActive = true
                showCopyFromDay = true
            },
            onManualActive = {
                addFoodFlowActive = true
                showManualActive = true
            },
            onGrounded = {
                if (GroundedEntryFeature.ENABLED) {
                    addFoodFlowActive = true
                    showGroundedEntry = true
                }
            },
            onQueue = {
                addFoodFlowActive = false
                vm.openQueue()
            },
            queuePendingCount = ui.queuePendingCount,
            onWater = ::logWaterWithUndo,
            onWaterCustom = { showCustomWaterLog = true },
            nicotineTrackingEnabled = ui.nicotineTrackingEnabled,
            nicotineQuickKinds = ui.nicotineQuickKinds,
            nicotinePresets = ui.nicotinePresets,
            onNicotine = { kind -> vm.addNicotine(kind) },
            onNicotineCustom = { showNicotineCustom = true },
            caffeineTrackingEnabled = ui.caffeineTrackingEnabled,
            caffeineQuickKinds = ui.caffeineQuickKinds,
            caffeinePresets = ui.caffeinePresets,
            onCaffeine = { kind ->
                // A chip without an effective default (e.g. the bare "Other"
                // builtin) opens the custom sheet instead of logging 0 mg.
                val preset = ui.caffeinePresets.firstOrNull { it.id == kind }
                val presetMg = preset?.defaultMg ?: builtinCaffeineDefaultMg(kind)
                if (presetMg != null && presetMg > 0) {
                    vm.addCaffeine(
                        kind,
                        milkKind = MilkKind.fromStorage(preset?.milkKind),
                        milkMl = preset?.milkMl ?: 0,
                    )
                } else {
                    showCaffeineCustom = true
                }
            },
            onCaffeineCustom = { showCaffeineCustom = true },
            fastingEnabled = ui.fastingEnabled,
            fastingPhase = ui.fastingPhase,
            fastingElapsedMillis = ui.fastingElapsedMillis,
            fastingEatingElapsedMillis = ui.fastingEatingElapsedMillis,
            fastingGoalHours = ui.fastingGoalHours,
            fastingEatHours = ui.fastingEatHours,
            fastingGoalReached = ui.fastingGoalReached,
            fastingAutoStarted = ui.fastingAutoStarted,
            fastingNextFastStartMillis = ui.fastingNextFastStartMillis,
            fastingNowMillis = ui.fastingNowMillis,
            fastingAutoWindows = ui.fastingAutoWindows,
            onStartFast = vm::startFast,
            onStopFast = vm::stopFast,
            query = ui.addFoodQuery,
            onQueryChange = vm::onAddFoodQueryChange,
            suggestions = ui.addFoodSuggestions,
            suggestionsNetworkPending = ui.addFoodSuggestNetworkPending,
            suggestionsNetworkUnreachable = ui.addFoodSuggestNetworkUnreachable,
            suggestionsNetworkEmpty = ui.addFoodSuggestNetworkEmpty,
            packagedSearchEnabled = ui.addFoodPackagedSearchEnabled,
            onPackagedSearchChange = vm::setAddFoodPackagedSearch,
            onOpenFoodSettings = { onOpenFoodSettings?.invoke() },
            onPickSuggestion = {
                addFoodFlowActive = false
                val forMeal = if (addingToMeal) it.toMeal(Instant.now()) else null
                if (forMeal != null) {
                    vm.addEntriesToMeal(listOf(forMeal))
                } else {
                    vm.pickSuggestion(
                        it,
                        onSavedFoodLogged = { entry ->
                            focusServingOnEdit = true
                            editingEntry = entry
                        },
                        onRecipeLogged = ::offerRecipeUndo,
                    )
                }
                vm.clearAddFoodQuery()
            },
            onReviewSuggestion = { suggestion ->
                addFoodFlowActive = false
                // Long-press reviews, never logs: a recipe opens its builder
                // instead of silently adding the whole recipe to the diary.
                when (suggestion) {
                    is FoodSuggestion.SavedRecipe -> {
                        editingRecipe = suggestion.recipe
                        editingRecipeIsNew = false
                    }
                    else -> vm.reviewSuggestion(suggestion)
                }
                vm.clearAddFoodQuery()
            },
            onChangeSuggestion = { suggestion ->
                // Cancelling Change returns here, so the flow stays active.
                addFoodFlowActive = true
                changingMeal = suggestion.toMeal(Instant.now())
            },
            planningMode = ui.mealPlanningEnabled,
            onPlanSuggestion = {
                addFoodFlowActive = false
                planForDayTarget = it
            },
            onPlanWeek = { onPlanWeek?.invoke() },
            onAnalyzeQuery = { text ->
                if (!ui.isEntryAnalysisBusy) {
                    addFoodFlowActive = false
                    vm.analyzeText(text)
                    vm.clearAddFoodQuery()
                }
            },
            selection = foodSelection,
            onSelectionChange = vm::updateFoodSelection,
            addingToMeal = addingToMeal,
            onLogSelection = { if (addingToMeal) vm.addFoodSelectionToMeal() else logFoodSelectionWithUndo() },
            onCombineSelection = {
                // Cancelling Change returns here with the picks, so the flow stays active.
                addFoodFlowActive = true
                vm.updateFoodSelection { it.copy(combining = true) }
                showAddFoodSheet = false
            },
            onDismiss = {
                showAddFoodSheet = false
                addFoodFlowActive = false
                vm.updateFoodSelection { FoodSelection() }
                // Closing the flow drops the search; backing out of a
                // sub-destination (returnToAddFoodGrid) deliberately does not,
                // so a typed query survives a detour through Copy-from-day.
                vm.clearAddFoodQuery()
            }
        )
    }

    if (GroundedEntryFeature.ENABLED && showGroundedEntry) {
        GroundedEntrySheet(
            onDismiss = {
                showGroundedEntry = false
                returnToAddFoodGrid()
            },
            isSubmitting = ui.isEntryAnalysisBusy,
            onSubmit = { description, imageBytes ->
                if (!ui.isEntryAnalysisBusy) {
                    showGroundedEntry = false
                    addFoodFlowActive = false
                    vm.analyzeGrounded(description, imageBytes)
                }
            },
        )
    }

    if (GroundedEntryFeature.ENABLED) {
        ui.pendingGroundedReview?.let { review ->
            GroundedCandidateSheet(
                review = review,
                onDismiss = vm::dismissGroundedReview,
                isSubmitting = ui.isEntryAnalysisBusy,
                onConfirm = { selected, grams ->
                    vm.resolveGroundedChoices(selected, grams)
                },
            )
        }
    }

    if (showCustomWaterLog) {
        WaterCustomAmountSheet(
            useMetric = ui.weightMetric,
            onDismiss = { showCustomWaterLog = false },
            onAdd = ::logWaterWithUndo,
        )
    }

    if (showWaterHistory) {
        WaterHistorySheet(
            day = ui.date,
            entries = ui.waterTodayEntries,
            useMetric = ui.weightMetric,
            onDismiss = { showWaterHistory = false },
            onEdit = { editingWaterEntry = it },
            onDelete = { sip ->
                vm.deleteWater(sip.id)
                offerUndo(trackerDeletedMessage) { vm.restoreWater(sip) }
            },
            quickAmountMl = WaterQuickPresets(ui.waterQuickPresetsMl).defaultAmountMl,
            onLog = ::logWaterWithUndo,
            // Dismiss-then-open keeps one sheet on screen (AddFoodSheet custom path).
            onCustom = {
                showWaterHistory = false
                showCustomWaterLog = true
            },
            snackbarHostState = snackbarHostState,
        )
    }

    if (showDailyNoteEditor) {
        DailyNoteSheet(
            day = ui.date,
            initialText = ui.dailyNote.orEmpty(),
            onDismiss = { showDailyNoteEditor = false },
            onSave = vm::setDailyNote,
            onClear = vm::clearDailyNote,
        )
    }

    editingWaterEntry?.let { entry ->
        WaterEditAmountSheet(
            entry = entry,
            useMetric = ui.weightMetric,
            onDismiss = { editingWaterEntry = null },
            onSave = { ml -> vm.updateWater(entry.id, ml) },
        )
    }

    if (showNicotineCustom) {
        NicotineCustomCountSheet(
            presets = ui.nicotinePresets,
            onDismiss = { showNicotineCustom = false },
            onAdd = { kind, count, mg -> vm.addNicotine(kind, count, mg) },
        )
    }

    if (showNicotineHistory) {
        NicotineHistorySheet(
            day = ui.date,
            entries = ui.nicotineTodayEntries,
            presets = ui.nicotinePresets,
            onDismiss = { showNicotineHistory = false },
            onEdit = { editingNicotineEntry = it },
            onDelete = { entry ->
                vm.deleteNicotine(entry.id)
                offerUndo(trackerDeletedMessage) { vm.restoreNicotine(entry) }
            },
            snackbarHostState = snackbarHostState,
            // Dismiss-then-open keeps one sheet on screen (AddFoodSheet custom path).
            onCustom = {
                showNicotineHistory = false
                showNicotineCustom = true
            },
        )
    }

    editingNicotineEntry?.let { entry ->
        NicotineEditSheet(
            entry = entry,
            presets = ui.nicotinePresets,
            onDismiss = { editingNicotineEntry = null },
            onSave = { kind, count, mg -> vm.updateNicotine(entry.id, kind, count, mg) },
        )
    }

    if (showCaffeineCustom) {
        CaffeineCustomSheet(
            presets = ui.caffeinePresets,
            onDismiss = { showCaffeineCustom = false },
            onAdd = { kind, mg, milkKind, milkMl -> vm.addCaffeine(kind, mg, milkKind, milkMl) },
        )
    }

    if (showCaffeineHistory) {
        CaffeineHistorySheet(
            day = ui.date,
            entries = ui.caffeineTodayEntries,
            presets = ui.caffeinePresets,
            onDismiss = { showCaffeineHistory = false },
            onEdit = { editingCaffeineEntry = it },
            onDelete = { entry ->
                vm.deleteCaffeine(entry) { milk ->
                    offerUndo(trackerDeletedMessage) { vm.restoreCaffeine(entry, milk) }
                }
            },
            snackbarHostState = snackbarHostState,
            // Dismiss-then-open keeps one sheet on screen (AddFoodSheet custom path).
            onCustom = {
                showCaffeineHistory = false
                showCaffeineCustom = true
            },
        )
    }

    editingCaffeineEntry?.let { entry ->
        CaffeineEditSheet(
            entry = entry,
            presets = ui.caffeinePresets,
            onDismiss = { editingCaffeineEntry = null },
            onSave = { kind, mg -> vm.updateCaffeine(entry.id, kind, mg) },
        )
    }

    if (showManualActive) {
        ManualActiveSheet(
            onSave = { name, kcal ->
                vm.addManualActive(name, kcal)
                addFoodFlowActive = false
            },
            onDismiss = {
                showManualActive = false
                returnToAddFoodGrid()
            },
            todayEntries = ui.manualActiveTodayEntries,
            day = ui.date,
            onEdit = { editingManualActive = it },
            onDelete = { entry ->
                vm.deleteManualActive(entry.id)
                offerUndo(trackerDeletedMessage) { vm.restoreManualActive(entry) }
            },
            snackbarHostState = snackbarHostState,
        )
    }

    editingManualActive?.let { entry ->
        ManualActiveSheet(
            initial = entry,
            onSave = { name, kcal -> vm.updateManualActive(entry.id, name, kcal) },
            onDismiss = { editingManualActive = null },
        )
    }

    if (showText) {
        TextInputSheet(
            onDismiss = {
                showText = false
                returnToAddFoodGrid()
            },
            isSubmitting = ui.isEntryAnalysisBusy,
            recentPrompts = recentPrompts,
            initialText = textInputDraft,
            onTextChange = vm::onTextInputDraftChange,
            onSubmit = {
                if (!ui.isEntryAnalysisBusy) {
                    showText = false
                    addFoodFlowActive = false
                    vm.analyzeText(it)
                    vm.clearTextInputDraft()
                }
            }
        )
    }

    if (showVoice) {
        VoiceInputSheet(
            container = container,
            onDismiss = {
                showVoiceLocal = false
                clearShortcut(ShortcutEntryAction.VOICE)
                returnToAddFoodGrid()
            },
            isSubmitting = ui.isEntryAnalysisBusy,
            onSubmit = {
                if (!ui.isEntryAnalysisBusy) {
                    showVoiceLocal = false
                    clearShortcut(ShortcutEntryAction.VOICE)
                    addFoodFlowActive = false
                    vm.analyzeText(it)
                }
            }
        )
    }

    if (showManual) {
        // Pinned with the dialog's log time: Home can move to the next day
        // while it is open.
        val manualDay = rememberSaveable { ui.date }
        val draftKey = "manual:${manualBarcode.orEmpty()}"
        fun closeManual() {
            showManual = false
            manualBarcode = null
            manualOpening++
        }
        manualDrafts.SaveableStateProvider(draftKey) {
            ManualEntryDialog(
                isSaving = ui.saving,
                initialMealType = suggestedSlotFor(
                    ui.mealTimesEnabled,
                    CurrentMealCatalog.value,
                    ui.logTimeOverride ?: LocalTime.now(),
                ),
                initialTime = ui.logTimeOverride ?: LocalTime.now(),
                useSystemDateTimePickers = useSystemDateTimePickers,
                mealTimesEnabled = ui.mealTimesEnabled,
                planningMode = ui.mealPlanningEnabled,
                barcode = manualBarcode,
                opening = manualOpening,
                onCancel = {
                    closeManual()
                    manualDrafts.removeState(draftKey)
                    returnToAddFoodGrid()
                },
                onDismiss = {
                    closeManual()
                    returnToAddFoodGrid()
                },
                onSave = { name, kcal, p, c, f, micros, meal, servingGrams, unitOptions, selUnit, selQty, logTime, mealPrep ->
                    if (!ui.saving) {
                        addFoodFlowActive = false
                        vm.saveManualEntry(
                            name, kcal, p, c, f, micros, meal,
                            servingGrams, unitOptions, selUnit, selQty,
                            logTime,
                            mealPrep = mealPrep,
                            day = manualDay,
                            barcode = manualBarcode,
                            toMeal = addingToMeal,
                        )
                        closeManual()
                        manualDrafts.removeState(draftKey)
                    }
                }
            )
        }
    }

    if (showQuickPaste) {
        QuickPasteSheet(
            isSaving = ui.saving,
            planningMode = ui.mealPlanningEnabled,
            onDismiss = {
                showQuickPaste = false
                returnToAddFoodGrid()
            },
            onSave = { drafts, mealPrep ->
                // Saving is explicit: diary rows are created only from this
                // callback, never from the parse itself, and only once per
                // opened sheet (QuickPasteState.requestSave gates the repeat).
                // Each draft goes through the manual save flow as one batched save.
                if (!ui.saving) {
                    showQuickPaste = false
                    addFoodFlowActive = false
                    vm.saveQuickPasteEntries(
                        drafts = drafts,
                        mealType = suggestedSlotFor(
                            ui.mealTimesEnabled,
                            CurrentMealCatalog.value,
                            ui.logTimeOverride ?: LocalTime.now(),
                        ),
                        logTime = ui.logTimeOverride ?: LocalTime.now(),
                        mealPrep = mealPrep,
                        toMeal = addingToMeal,
                    )
                }
            },
        )
    }

    fun logSavedMeal(entry: FoodEntry) {
        if (addingToMeal) {
            vm.addEntriesToMeal(listOf(entry))
            return
        }
        vm.relogMeal(entry) { newEntry ->
            scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = savedMealLoggedMessage,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    vm.deleteEntry(newEntry)
                }
            }
        }
    }

    changingMeal?.let { meal ->
        ChangeMealSheet(
            container = container,
            source = meal,
            aiFeaturesEnabled = aiFeaturesEnabled,
            onLog = { changed ->
                changingMeal = null
                addFoodFlowActive = false
                vm.clearAddFoodQuery()
                logSavedMeal(changed)
            },
            onDismiss = {
                changingMeal = null
                returnToAddFoodGrid()
            },
        )
    }

    if (foodSelection.combining) {
        val meals = remember(foodSelection.items) { foodSelection.toMeals(Instant.now()) }
        ChangeMealSheet(
            container = container,
            source = meals.first(),
            added = remember(meals) { meals.drop(1).map { it.toConstituent() } },
            aiFeaturesEnabled = aiFeaturesEnabled,
            onLog = { combined ->
                vm.updateFoodSelection { FoodSelection() }
                addFoodFlowActive = false
                vm.clearAddFoodQuery()
                logSavedMeal(combined)
            },
            onDismiss = {
                vm.updateFoodSelection { it.copy(combining = false) }
                returnToAddFoodGrid()
            },
        )
    }

    savedMealsTab?.let { tab ->
        SavedMealsSheet(
            container = container,
            initialTab = tab,
            logTime = ui.logTimeOverride,
            onDismiss = {
                savedMealsTab = null
                returnToAddFoodGrid()
            },
            // Row tap quick-logs (same path as the + icon); long-press opens
            // the FoodResultSheet for review. The sheet dismisses itself after
            // every action, so each one ends the flow: only a plain back
            // (no action) returns to the grid.
            onRelogEntry = { entry ->
                addFoodFlowActive = false
                vm.reviewSavedMeal(entry)
            },
            onLogEntry = { entry ->
                addFoodFlowActive = false
                // Quick-log is one tap with no review step, so it needs the
                // same undo window the delete path already has.
                logSavedMeal(entry)
            },
            onLogRecipe = { recipe ->
                addFoodFlowActive = false
                if (addingToMeal) {
                    vm.addEntriesToMeal(listOf(recipe.toNamedMealEntry(Instant.now())))
                } else {
                    vm.logRecipe(recipe, ::offerRecipeUndo)
                }
            },
            onChangeEntry = { entry ->
                savedMealsTab = null
                changingMeal = entry
            },
            onChangeRecipe = { recipe ->
                savedMealsTab = null
                changingMeal = recipe.toNamedMealEntry(Instant.now())
            },
            onEditRecipe = { recipe ->
                savedMealsTab = null
                addFoodFlowActive = false
                editingRecipe = recipe
                editingRecipeIsNew = false
            },
            onCreateRecipe = {
                savedMealsTab = null
                addFoodFlowActive = false
                editingRecipe = newRecipeDraft?.let(::decodeRecipeDraft) ?: app.chompass.models.Recipe(name = "")
                editingRecipeIsNew = true
            },
            // Codeberg #66: close the sheet first (same pattern as recipe
            // editing) so the favorite editor renders as its own modal.
            onEditFavorite = { favorite ->
                savedMealsTab = null
                addFoodFlowActive = false
                editingFavorite = favorite
            },
            onDeleteRecipe = ::deleteRecipeWithUndo,
            snackbarHostState = snackbarHostState,
        )
    }

    editingFavorite?.let { favorite ->
        EditFavoriteSheet(
            container = container,
            entry = favorite,
            optionalGoals = ui.optionalNutrientGoals,
            aiFeaturesEnabled = aiFeaturesEnabled,
            onReprocess = { updatedNote, request, onProgress ->
                vm.reprocessFoodEntry(request, updatedNote, onProgress)
            },
            onFill = { onProgress ->
                vm.fillFoodEntry(favorite, onProgress)
            },
            onSave = { updated ->
                vm.updateFavorite(favorite, updated)
                editingFavorite = null
            },
            onDismiss = { editingFavorite = null }
        )
    }

    editingRecipe?.let { recipe ->
        // Set only by Back or a swipe, so Cancel leaves no draft.
        var keptRecipe by remember(recipe.id) { mutableStateOf<app.chompass.models.Recipe?>(null) }
        fun dropDraft() {
            if (newRecipeDraft?.let(::decodeRecipeDraft)?.id == recipe.id) newRecipeDraft = null
        }
        RecipeBuilderSheet(
            container = container,
            recipe = recipe,
            aiFeaturesEnabled = aiFeaturesEnabled,
            isNew = editingRecipeIsNew,
            onKeepDraft = if (editingRecipeIsNew) {
                { draft -> keptRecipe = draft }
            } else {
                null
            },
            onDismiss = {
                dropDraft()
                keptRecipe?.let(::encodeRecipeDraft)?.let { newRecipeDraft = it }
                editingRecipe = null
            },
            onSave = { updated ->
                dropDraft()
                vm.saveRecipe(updated)
                editingRecipe = null
            },
            onLogNow = { updated ->
                dropDraft()
                vm.saveRecipe(updated)
                vm.logRecipe(updated, ::offerRecipeUndo)
                editingRecipe = null
            }
        )
    }

    if (showCopyFromDay) {
        CopyFromDaySheet(
            container = container,
            targetDate = ui.date,
            isSaving = ui.saving,
            onCopy = { entries, target ->
                if (!ui.saving) {
                    vm.copyEntriesToDate(entries, target)
                    showCopyFromDay = false
                    addFoodFlowActive = false
                    scope.launch {
                        val result = snackbarHostState.showSnackbar(
                            message = ctx.resources.getQuantityString(
                                R.plurals.paste_complete_n, entries.size, entries.size,
                            ),
                            actionLabel = undoLabel,
                            // Batch actions undo a whole day's worth of rows;
                            // Short expired before a user could react.
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            vm.undoPaste()
                        }
                    }
                }
            },
            onDismiss = {
                showCopyFromDay = false
                returnToAddFoodGrid()
            }
        )
    }

    if (ui.mealPlanningEnabled && planForDayTarget != null) {
        PlanForDayDialog(
            onConfirm = { date ->
                planForDayTarget?.let { vm.planSuggestion(it, date) }
                planForDayTarget = null
                vm.clearAddFoodQuery()
            },
            onDismiss = { planForDayTarget = null },
        )
    }

    if (showBarcodeScanner) {
        BarcodeScannerSheet(
            onBarcode = { barcode ->
                showBarcodeScannerLocal = false
                clearShortcut(ShortcutEntryAction.BARCODE)
                addFoodFlowActive = false
                vm.lookupBarcode(barcode)
            },
            onDismiss = {
                showBarcodeScannerLocal = false
                clearShortcut(ShortcutEntryAction.BARCODE)
                returnToAddFoodGrid()
            }
        )
    }

    if (showAppendPhotoChooser) {
        ChompassDialog(
            onDismissRequest = { closeAppendPhotoChooser() },
        ) {
            Text(
                stringResource(R.string.add_food_photo_source_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            ChompassDialogActions(
                primaryText = stringResource(R.string.add_food_photo_camera),
                onPrimary = {
                    armReanalysis()
                    openCamera(forReanalysis = true)
                },
                dismissText = stringResource(R.string.add_food_photo_gallery),
                onDismiss = {
                    armReanalysis()
                    openGalleryPicker()
                },
            )
            TextButton(
                onClick = { closeAppendPhotoChooser() },
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    }

    cameraDeniedFor?.let { use ->
        fun leave() {
            cameraDeniedFor = null
            if (use == CameraUse.PHOTO && (stagedPhotoBytes.isNotEmpty() || photoSession.isReanalysisArmed)) {
                // The staging or Log sheet is still open underneath.
                photoSession.cancelReanalysis()
                appendToStagedPhotos = false
            } else {
                clearPhotoInputs()
                returnToDraftOrAddFoodGrid()
            }
        }
        CameraPermissionDeniedDialog(
            use = use,
            onPickFromGallery = {
                cameraDeniedFor = null
                if (!appendToStagedPhotos) photoSession.prepareFreshCameraCapture()
                openGalleryPicker()
            },
            onOpenSettings = {
                leave()
                ctx.openAppDetailsSettings()
            },
            onDismiss = { leave() },
        )
    }

    if (showCameraCapture) {
        InAppCameraCaptureDialog(
            showScaleTip = !ui.hasSeenCameraScaleTip,
            onScaleTipDismissed = vm::dismissCameraScaleTip,
            onCapture = { bytes ->
                showCameraCapture = false
                clearShortcut(ShortcutEntryAction.CAMERA)
                val reanalysis = photoSession.takeReanalysis()
                when {
                    reanalysis != null -> {
                        appendToStagedPhotos = false
                        vm.appendPhotosAndReanalyze(listOf(bytes), reanalysis.note, reanalysis.grams)
                    }
                    shouldAnalyzeOnCapture(
                        expressMode = ui.photoExpressAnalyze,
                        addsToStaged = appendToStagedPhotos || stagedPhotoBytes.isNotEmpty(),
                    ) -> {
                        val note = initialPhotoNote.trim()
                        val barcode = labelBarcode
                        clearPhotoInputs()
                        addFoodFlowActive = false
                        if (ui.showFoodResultSheet) vm.dismissPending()
                        vm.analyzePhotos(listOf(bytes), note, barcode = barcode)
                    }
                    else -> {
                        // Stage into pre-Analyze sheet (do not call the LLM yet).
                        appendToStagedPhotos = false
                        photoSession.stageFromCamera(bytes)
                    }
                }
            },
            onOpenGallery = { openGalleryPicker() },
            onDismiss = {
                showCameraCapture = false
                clearShortcut(ShortcutEntryAction.CAMERA)
                photoSession.cancelReanalysis()
                appendToStagedPhotos = false
                photoSession.openReviewIfStaged()
                if (stagedPhotoBytes.isEmpty()) {
                    clearPhotoInputs()
                    returnToDraftOrAddFoodGrid()
                }
            }
        )
    }

    if (showMultiPhotoCapture && stagedPhotoBytes.isNotEmpty()) {
        // Staging always wins over a leftover Log sheet so the LLM never runs
        // under the note/add-photo UI.
        LaunchedEffect(Unit) {
            if (ui.showFoodResultSheet) vm.dismissPending()
        }
        MultiPhotoCaptureSheet(
            imageBytesList = stagedPhotoBytes,
            addsFromLibrary = isImportingPhotos,
            initialNote = initialPhotoNote,
            initialWeightText = initialPhotoWeight,
            showScaleTip = ui.progressiveMeal?.items?.isNotEmpty() == true,
            recentPrompts = recentPrompts,
            onAddPhoto = { note, weightText ->
                if (stagedPhotoBytes.size < FoodPhotoSession.MAX_IMAGES) {
                    initialPhotoNote = note
                    initialPhotoWeight = weightText
                    if (isImportingPhotos) {
                        openGalleryPicker()
                    } else {
                        openCameraAppendStaged()
                    }
                }
            },
            onRemove = { index ->
                photoSession.removeAt(index)
            },
            onAnalyze = { note, grams ->
                val images = photoSession.stagedImages.value
                val barcode = labelBarcode
                photoSession.clear()
                clearPhotoInputs()
                addFoodFlowActive = false
                vm.analyzePhotos(images, note, grams, barcode)
            },
            onQueueForLater = { note, grams ->
                // Codeberg #53: store time + photos + description WITHOUT an AI
                // call; the queue sheet opens so it can be run later.
                val images = photoSession.stagedImages.value
                val barcode = labelBarcode
                photoSession.clear()
                clearPhotoInputs()
                addFoodFlowActive = false
                vm.queueStaged(images, note, grams, barcode)
            },
            onDismiss = { note, weightText ->
                if (stagedPhotoBytes.isNotEmpty()) {
                    initialPhotoNote = note
                    initialPhotoWeight = weightText
                    // Close the sheet first so the confirm is not stacked
                    // under it; Keep re-opens the same staged photos.
                    photoSession.hideReviewKeepStaged()
                    showDiscardPhotosConfirm = true
                } else {
                    photoSession.clear()
                    clearPhotoInputs()
                    returnToDraftOrAddFoodGrid()
                }
            },
        )
    }

    if (showDiscardPhotosConfirm) {
        val keepPhotos = {
            showDiscardPhotosConfirm = false
            photoSession.openReviewIfStaged()
        }
        ChompassDialog(onDismissRequest = keepPhotos) {
            Text(
                stringResource(R.string.photo_discard_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            ChompassDialogActions(
                primaryText = stringResource(R.string.action_discard),
                onPrimary = {
                    showDiscardPhotosConfirm = false
                    photoSession.clear()
                    clearPhotoInputs()
                    returnToDraftOrAddFoodGrid()
                },
                dismissText = stringResource(R.string.photo_discard_keep),
                onDismiss = keepPhotos,
                destructive = true,
            )
        }
    }

    if (ui.showAnalysisQueue) {
        AnalysisQueueSheet(
            container = container,
            entries = ui.queueEntries,
            runningId = ui.queueRunningId,
            onRun = vm::runQueuedItem,
            onRunWith = vm::runQueuedItemWith,
            onRunAll = vm::runAllQueued,
            onKeepForLater = vm::keepQueuedForLater,
            onUpdate = vm::updateQueued,
            onAddPhotos = vm::addQueuedPhotos,
            onRemovePhoto = vm::removeQueuedPhoto,
            onDelete = vm::deleteQueued,
            onClearHistory = vm::clearQueueHistory,
            onDismiss = {
                vm.dismissQueue()
                returnToAddFoodGrid()
            },
            providerDirectory = container.providerDirectory,
        )
    }
    if (showFillGapsSheet) {
        FillGapsSheet(
            container = container,
            onDismiss = { showFillGapsSheet = false },
        )
    }
    // Apply→undo bridge: the engine is a singleton, so an apply made from the
    // Settings-hosted gaps sheet surfaces the same snackbar back on Home. The
    // snackbar waits for the Home-hosted sheet to close so its action window
    // doesn't burn behind the modal.
    val fillGapsUndo by container.fillGapsEngine.lastUndo.collectAsStateWithLifecycle()
    LaunchedEffect(fillGapsUndo, showFillGapsSheet) {
        val snapshot = fillGapsUndo ?: return@LaunchedEffect
        if (showFillGapsSheet) return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = ctx.resources.getQuantityString(R.plurals.fill_gaps_snackbar, snapshot.count, snapshot.count),
            actionLabel = undoLabel,
            // Debug-only: `debug_snackbar_persistent` keeps the Undo action
            // dumpable for a device pass instead of auto-dismissing.
            duration = if (container.debugPersistentSnackbars) {
                SnackbarDuration.Indefinite
            } else {
                SnackbarDuration.Short
            },
        )
        if (result == SnackbarResult.ActionPerformed) {
            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            vm.undoFillGaps()
        } else {
            vm.consumeFillGapsUndo()
        }
    }
    editingEntry?.let { entry ->
        // Hoisted out of the save lambdas: a LocalContext resource query inside
        // a coroutine is a lint error (LocalContextGetResourceValueCall).
        val saveFailedMessage = stringResource(R.string.error_title)
        EditFoodEntrySheet(
            entry = entry,
            optionalGoals = ui.optionalNutrientGoals,
            preferGramsByDefault = ui.preferGramsByDefault,
            aiFeaturesEnabled = aiFeaturesEnabled,
            useSystemDateTimePickers = useSystemDateTimePickers,
            dayEntries = ui.todayEntries,
            mealTimesEnabled = ui.mealTimesEnabled,
            planningMode = ui.mealPlanningEnabled,
            focusServingAmountOnOpen = focusServingOnEdit,
            findBarcodeOwner = container.foodRepository::ownFoodForBarcode,
            onReprocess = { updatedNote, request, onProgress ->
                vm.reprocessFoodEntry(request, updatedNote, onProgress)
            },
            onFill = { onProgress ->
                vm.fillFoodEntry(entry, onProgress)
            },
            onSave = { updated, applyTimeToMeal ->
                scope.launch {
                    runCatching { vm.updateEntry(entry, updated, applyTimeToMeal) }
                        .onSuccess {
                            editingEntry = null
                            focusServingOnEdit = false
                        }
                        .onFailure {
                            snackbarHostState.showSnackbar(saveFailedMessage)
                        }
                }
            },
            onLogNow = { updated ->
                scope.launch {
                    runCatching { vm.logPlannedEntryNow(updated) }
                        .onSuccess {
                            editingEntry = null
                            focusServingOnEdit = false
                        }
                        .onFailure {
                            snackbarHostState.showSnackbar(saveFailedMessage)
                        }
                }
            },
            onDuplicate = { onScreen ->
                editingEntry = null
                focusServingOnEdit = false
                vm.duplicateAsEatenNow(onScreen) { copy ->
                    offerUndo(entryDuplicatedMessage) { vm.deleteEntry(copy) }
                }
            },
            // The selection bar's Copy, with this row as the selection.
            onCopyToDay = { onScreen ->
                editingEntry = null
                focusServingOnEdit = false
                pasteFromEditSheet = true
                selectedEntryIds = setOf(entry.id)
                completingPasteAction = null
                vm.setCopiedEntries(listOf(onScreen))
                pasteTargetDate = today
                showPasteActions = true
            },
            onDelete = {
                editingEntry = null
                focusServingOnEdit = false
                deleteEntryWithUndo(entry)
            },
            onDismiss = { editingEntry = null; focusServingOnEdit = false }
        )
    }

    if (nutritionDetailScope != null) {
        val mealGroup = if (nutritionDetailScope != "day") {
            mealGroups.find { it.id == nutritionDetailScope }
        } else {
            null
        }
        NutritionDetailSheet(
            entries = if (nutritionDetailScope == "day") ui.todayEntries.eaten() else mealGroup?.entries.orEmpty(),
            profile = ui.profile,
            resolved = resolvedTargets,
            homeTopNutrients = ui.homeTopNutrients,
            optionalGoals = ui.optionalNutrientGoals,
            macroScale = ui.macroGoalScale,
            title = mealGroup?.let { mealLabel(it.meal) },
            showHomeCards = nutritionDetailScope == "day",
            trackerCaffeineMg = if (nutritionDetailScope == "day") ui.caffeineTodayEntries.sumOf { it.mg } else 0.0,
            onHomeTopNutrientsChange = vm::setHomeTopNutrients,
            onDismiss = { nutritionDetailScope = null },
        )
    }

    if (showUntrackedSheet) {
        UntrackedDaySheet(
            date = ui.date,
            untracked = ui.viewedDayUntracked,
            kcal = ui.viewedDayUntrackedKcal,
            onSave = { flagged, kcal -> vm.setViewedDayUntracked(flagged, kcal) },
            onDismiss = { showUntrackedSheet = false },
        )
    }

    if (showDayTypeSheet) {
        DayTypeSwitchSheet(
            profile = ui.profile,
            today = LocalDate.now(),
            typicalActiveByProfileId = dayTypeStats.byProfileId
                .filter { it.value.sampleCount >= app.chompass.models.DayTypeActiveStats.MIN_SAMPLES }
                .mapValues { it.value.averageKcal },
            onSwitch = { profileId ->
                vm.switchTodayDayType(profileId)
                // Tapping the type already in effect is a VM-side no-op; skip
                // the undo chip for it too (D3).
                if (profileId == null || profileId != resolvedTargets.profileId) {
                    scope.launch {
                        val result = snackbarHostState.showSnackbar(
                            message = dayTypeSwitchedMessage,
                            actionLabel = undoLabel,
                            // Batch actions undo a whole day's worth of rows;
                            // Short expired before a user could react.
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            vm.undoTodayDayTypeSwitch()
                        }
                    }
                }
            },
            onDismiss = { showDayTypeSheet = false },
            // "Edit day types" deep-links straight into the editor when the
            // nav host provides the route; the Settings hub stays the fallback.
            onOpenSettings = onOpenDayTypes ?: onOpenSettings,
        )
    }

    ui.unsavedAnalysis?.let { id ->
        UnsavedAnalysisDialog(
            onRetry = { vm.retryUnsavedAnalysis(id) },
            onDiscard = { vm.discardUnsavedAnalysis(id) },
        )
    }

    ui.error?.let { err ->
        val hasRetryableInput = ui.pendingQueueEntryId != null
        val uriHandler = LocalUriHandler.current
        val barcodeFailure = ui.barcodeFailure
        if (barcodeFailure != null && !hasRetryableInput) {
            val code = barcodeFailure.barcode
            BarcodeFailureDialog(
                failure = barcodeFailure,
                onTryAgain = { vm.clearError(); code?.let(vm::lookupBarcode) },
                onScanAgain = { vm.clearError(); openBarcodeScanner() },
                onPhotographLabel = if (aiFeaturesEnabled) {
                    {
                        vm.clearError()
                        initialPhotoNote = ""
                        labelBarcode = code
                        openCamera()
                    }
                } else {
                    null
                },
                onEnterManually = {
                    vm.clearError()
                    manualBarcode = code
                    showManual = true
                    // Like a successful scan: with a meal being built, it goes in there.
                    if (ui.progressiveMeal?.items?.isNotEmpty() == true) {
                        addFoodFlowActive = true
                        addingToMeal = true
                    }
                },
                // The user types or scans the code into OFF's form (the URL
                // param does not prefill it). No account needed.
                onAddToOpenFoodFacts = { code?.let { uriHandler.openUri(OpenFoodFactsService.addProductUrl(it)) } },
                onDismiss = { vm.clearError() },
            )
        } else ChompassDialog(onDismissRequest = { vm.clearError() }) {
            Text(stringResource(R.string.error_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(err, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ui.errorDetail?.let { detail ->
                SelectionContainer {
                    Text(
                        detail,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            ui.barcodeFailure?.notFoundCode?.let { barcode ->
                SelectionContainer {
                    Text(
                        barcode,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            if (hasRetryableInput) {
                ChompassDialogActions(
                    primaryText = stringResource(R.string.action_retry),
                    onPrimary = { vm.retryFailedInput() },
                    primaryEnabled = !ui.isEntryAnalysisBusy,
                    dismissText = stringResource(R.string.analysis_keep_for_later),
                    onDismiss = { vm.clearError() }
                )
            } else {
                ChompassDialogActions(
                    primaryText = stringResource(R.string.action_ok),
                    onPrimary = { vm.clearError() }
                )
            }
            ui.barcodeFailure?.notFoundCode?.let { barcode ->
                // The barcode is not in OFF yet: offer to add the product
                // there. No account needed; the user types or scans the code
                // into OFF's form (the URL param does not prefill it).
                TextButton(
                    onClick = {
                        uriHandler.openUri(OpenFoodFactsService.addProductUrl(barcode))
                    },
                ) {
                    Text(stringResource(R.string.barcode_add_to_off))
                }
            }
            if (hasRetryableInput) {
                // Codeberg #53: the failed photos + description are already in
                // the analysis queue — nothing is lost, and it can run later.
                Text(
                    stringResource(R.string.analysis_queue_saved_note),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = {
                        vm.clearError()
                        vm.openQueue()
                    },
                ) {
                    Text(stringResource(R.string.analysis_queue_open))
                }
            }
        }
    }

    if (ui.showFoodResultSheet && !showMultiPhotoCapture) {
        FoodResultSheet(
            analysis = ui.pendingAnalysis,
            imageBytes = ui.pendingImageBytes,
            preferGramsByDefault = ui.preferGramsByDefault,
            profile = ui.profile,
            resolved = resolvedTargets,
            optionalGoals = ui.optionalNutrientGoals,
            dayEntries = ui.todayEntries.eaten(),
            isSaving = ui.saving,
            inferringUnits = ui.inferringUnits,
            analysisPhase = ui.analysisPhase,
            partial = ui.analysisPartial,
            analysisReady = ui.analysisReadyForEdit,
            imageCount = ui.pendingAnalysisImages.size.coerceAtLeast(
                if (ui.pendingImageBytes != null) 1 else 0,
            ),
            source = ui.pendingReviewSource?.source
                ?: ui.pendingFoodSource
                ?: if (ui.pendingImageBytes != null) FoodSource.SNAP_FOOD else FoodSource.TEXT_INPUT,
            portionPreConfirmed = ui.pendingPortionPreConfirmed,
            progressiveMealActive = ui.progressiveMeal?.items?.isNotEmpty() == true,
            // Codeberg #102: Saved Meals review follows the log-time slot when
            // suggestions are on; the stored slot is kept only when they are
            // off (#88 / #66). Fresh analyses still use the time-of-day guess.
            initialMealType = ui.pendingTarget?.mealType ?: reviewSlotFor(
                ui.pendingReviewSource?.mealType,
                ui.mealTimesEnabled,
                CurrentMealCatalog.value,
                ui.logTimeOverride,
                LocalTime.now(),
            ),
            mealTimesEnabled = ui.mealTimesEnabled,
            planningMode = ui.mealPlanningEnabled,
            initialMealPrep = ui.progressiveMeal?.mealPrep == true,
            logTimeOverride = ui.pendingTarget?.time ?: ui.logTimeOverride,
            useSystemDateTimePickers = useSystemDateTimePickers,
            onLogTimeOverride = vm::setReviewLogTime,
            mealTypeFromSavedMeal = ui.pendingReviewSource != null,
            onWhatIfSuggestion = if (aiFeaturesEnabled) vm::suggestMealWhatIf else null,
            onReanalyzeWithTip = if (
                aiFeaturesEnabled &&
                (ui.pendingImageBytes != null || ui.pendingAnalysisImages.isNotEmpty())
            ) {
                { note, grams -> vm.reanalyzeWithTip(note, grams) }
            } else {
                null
            },
            onAddPhoto = if (
                aiFeaturesEnabled &&
                (ui.pendingImageBytes != null || ui.pendingAnalysisImages.isNotEmpty()) &&
                ui.pendingAnalysisImages.size < FoodPhotoSession.MAX_IMAGES
            ) {
                { note, grams ->
                    appendReanalyzeNote = note
                    appendReanalyzeGrams = grams
                    showAppendPhotoChooser = true
                }
            } else {
                null
            },
            onSave = { name, grams, scale, mealType, selectedServingUnit, selectedServingQuantity, editedAnalysis, logTime, mealPrep ->
                vm.saveAnalysis(
                    name = name,
                    servingGrams = grams,
                    scale = scale,
                    mealType = mealType,
                    selectedServingUnit = selectedServingUnit,
                    selectedServingQuantity = selectedServingQuantity,
                    editedAnalysis = editedAnalysis,
                    logTime = logTime,
                    mealPrep = mealPrep,
                )
            },
            // Fresh barcode or photo reviews only — a saved-meals relog
            // review or an in-progress progressive meal keeps its own flows.
            onSaveFavorite = if (
                ui.pendingFoodSource?.offersFavoriteSave() == true &&
                ui.pendingReviewSource == null
            ) {
                { name, grams, scale, mealType, selectedServingUnit, selectedServingQuantity, editedAnalysis, logTime ->
                    vm.saveScannedFavorite(
                        name = name,
                        servingGrams = grams,
                        scale = scale,
                        mealType = mealType,
                        selectedServingUnit = selectedServingUnit,
                        selectedServingQuantity = selectedServingQuantity,
                        editedAnalysis = editedAnalysis,
                        logTime = logTime,
                    )
                }
            } else {
                null
            },
            // Codeberg #142: a reviewed saved template can fix the library
            // copy in place instead of logging a row; hide drops it from
            // suggestions (reversible in Settings → Saved foods).
            onSaveToLibrary = ui.pendingReviewSource?.let { template ->
                { name, grams, scale, mealType, selectedServingUnit, selectedServingQuantity, editedAnalysis, logTime ->
                    vm.saveAnalysisToLibrary(
                        template = template,
                        name = name,
                        servingGrams = grams,
                        scale = scale,
                        mealType = mealType,
                        selectedServingUnit = selectedServingUnit,
                        selectedServingQuantity = selectedServingQuantity,
                        editedAnalysis = editedAnalysis,
                        logTime = logTime,
                    )
                }
            },
            onHideFromSuggestions = ui.pendingReviewSource?.let { template ->
                { vm.hideSavedFood(template.favoriteKey); vm.dismissPending() }
            },
            // Fresh barcode and photo reviews give the text slot to Save to
            // favorites; with a progressive draft in progress "add next" keeps
            // the slot. A saved-template review without an open draft gives
            // the slot to Save to library instead (Codeberg #142).
            onAddToProgressiveMeal = if (
                ui.pendingFoodSource?.offersFavoriteSave() == true &&
                ui.pendingReviewSource == null &&
                ui.progressiveMeal?.items?.isNotEmpty() != true
            ) {
                null
            } else if (
                ui.pendingReviewSource != null &&
                ui.progressiveMeal?.items?.isNotEmpty() != true
            ) {
                null
            } else {
                { name, grams, _, mealType, selectedServingUnit, selectedServingQuantity, editedAnalysis, resumeCapture, logTime, mealPrep ->
                    vm.addToProgressiveMeal(
                        name = name,
                        servingGrams = grams,
                        mealType = mealType,
                        selectedServingUnit = selectedServingUnit,
                        selectedServingQuantity = selectedServingQuantity,
                        editedAnalysis = editedAnalysis,
                        resumeCapture = resumeCapture,
                        logTime = logTime,
                        mealPrep = mealPrep,
                    )
                }
            },
            onDismiss = {
                val hasDraft = ui.progressiveMeal?.items?.isNotEmpty() == true
                vm.dismissPending()
                if (hasDraft) vm.showProgressiveMealSheet(true)
            },
            onBackground = if (ui.activeRun?.foreground == true) vm::sendAnalysisToBackground else null,
            onCancelAnalysis = vm::cancelAnalysis,
        )
    }

    val progressiveDraft = ui.progressiveMeal
    if (ui.showProgressiveMealSheet && progressiveDraft != null &&
        !ui.showFoodResultSheet
    ) {
        ProgressiveMealSheet(
            draft = progressiveDraft,
            isSaving = ui.saving,
            onNameChange = { vm.updateProgressiveMealMeta(it, progressiveDraft.mealType) },
            onMealTypeChange = { vm.updateProgressiveMealMeta(progressiveDraft.name, it) },
            onRemoveItem = { vm.removeProgressiveMealItem(it) },
            onAddAnother = { vm.continueProgressiveCapture() },
            onLogMeal = { vm.logProgressiveMeal() },
            onDiscard = { vm.discardProgressiveMeal() },
            onDismiss = { vm.showProgressiveMealSheet(false) },
        )
    }
    // Hero ⓘ → recalc details: reopen the persisted goal-change explanation.
    ui.recalcSheet?.let { sheet ->
        RecalcResultSheet(data = sheet, onDismiss = { vm.dismissRecalcSheet() })
    }
}

@Composable
private fun PasteQuickActionButton(
    destination: String,
    targetDate: String,
    times: String,
    icon: ImageVector,
    enabled: Boolean,
    completed: Boolean,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(
            if (completed) Icons.Filled.Check else icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                destination,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(targetDate, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                times,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Strip window in lockstep with WeekStrip's PAST_WEEKS (52) / FUTURE_WEEKS (8):
 * 61 week starts × 7 days around the current week.
 */
internal fun weekStripDates(weekStartDay: app.chompass.models.WeekStartDay): List<LocalDate> {
    val today = LocalDate.now()
    val firstDow = weekStartDay.javaDay
    val curStart = today.minusDays(((today.dayOfWeek.value - firstDow.value) + 7) % 7L)
    return generateSequence(curStart.minusWeeks(52)) { it.plusWeeks(1) }
        .take(61)
        .flatMap { start -> (0L..6L).map { start.plusDays(it) } }
        .toList()
}

/** ISO date -> resolved day-type profile id; empty while the plan is off. */
internal fun resolveDayTypeIds(
    profile: app.chompass.models.UserProfile?,
    dates: List<LocalDate>,
): Map<String, String> {
    if (profile?.macroPlan?.enabled != true) return emptyMap()
    return dates.mapNotNull { date ->
        MacroPlanResolver.targetsFor(profile, date).profileId
            ?.let { date.toString() to it }
    }.toMap()
}

/** Splits resolved ids into the strip's color and TalkBack-name maps. */
internal fun dayTypeMarkerMaps(
    profile: app.chompass.models.UserProfile?,
    idsByDate: Map<String, String>,
): Pair<Map<LocalDate, Color>, Map<LocalDate, String>> {
    val plan = profile?.macroPlan
    val colors = mutableMapOf<LocalDate, Color>()
    val names = mutableMapOf<LocalDate, String>()
    for ((iso, id) in idsByDate) {
        val p = plan?.profileById(id) ?: continue
        val date = LocalDate.parse(iso)
        colors[date] = dayTypeColor(p.colorKey, id)
        names[date] = p.name
    }
    return colors to names
}

internal fun isoToLocalDates(isoDates: Set<String>): Set<LocalDate> =
    isoDates.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()

/** Static home layout for release screenshot previews (no ViewModel / permissions). */
@Composable
internal fun HomeScreenPreviewContent(
    ui: HomeUiState,
    weekStartDay: app.chompass.models.WeekStartDay = app.chompass.models.WeekStartDay.MONDAY,
    weekStartsOnMonday: Boolean = true,
    freezeAnimations: Boolean = true,
) {
    val selectedDate = ui.date
    val isToday = true
    val mealGroups = remember(ui.todayEntries, ui.foodLogSortOrder) {
        foodLogMealGroups(ui.todayEntries, ui.foodLogSortOrder)
    }

    Scaffold(containerColor = Color.Transparent) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    top = 8.dp,
                    bottom = BottomNavScrollPadding + BottomFabScrollClearance,
                ),
            ) {
                item {
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        val previewWeekStart =
                            if (weekStartsOnMonday) weekStartDay else app.chompass.models.WeekStartDay.SUNDAY
                        val stripDates = remember(previewWeekStart) { weekStripDates(previewWeekStart) }
                        val stripMarkers = remember(ui.profile, stripDates) {
                            dayTypeMarkerMaps(ui.profile, resolveDayTypeIds(ui.profile, stripDates))
                        }
                        val stripUntracked = remember(ui.untrackedDays) { isoToLocalDates(ui.untrackedDays) }
                        WeekEnergyStrip(
                            selectedDate = selectedDate,
                            onSelect = {},
                            weekStartDay = previewWeekStart,
                            typeColorsByDate = stripMarkers.first,
                            typeNamesByDate = stripMarkers.second,
                            untrackedDates = stripUntracked,
                        )
                    }
                }
                item {
                    Column {
                        Text(
                            stringResource(R.string.home_today),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        if (ui.homeDisplay.calorieHeroLayout != HomeCalorieHeroLayout.HIDDEN) {
                            CalorieHero(
                                current = ui.loggedCaloriesToday,
                                baseGoal = ui.gaugeBaseCalorieGoal,
                                planned = ui.plannedCaloriesToday,
                            activeCalories = ui.displayActiveCalories,
                            displayMode = ui.effectiveCalorieMode,
                            untracked = ui.viewedDayUntracked,
                            onUntrackedClick = {},
                            activeCalorieSource = ui.resolvedActiveBurn?.source,
                            showActiveCalories = ui.homeDisplay.showActiveCalories,
                            liveActiveBurn = ui.liveActiveBurn,
                            burnShade = ui.activeBurnShade,
                            restingBurn = ui.restingBurnToday,
                            freezeProgress = freezeAnimations,
                                goalDerivation = ui.goalDerivation,
                                layout = ui.homeDisplay.calorieHeroLayout,
                                displayTarget = ui.heroCalorieGoal,
                                budgetClass = ui.budgetClassCue,
                            )
                        }
                        val previewResolvedTargets = remember(ui.profile, ui.date, ui.goalJournal) { ui.resolvedDayTargets }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (ui.homeDisplay.showSteps) {
                                StepsCard(
                                    steps = ui.activitySnapshot.steps,
                                    goal = ui.homeDisplay.stepGoal,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            ui.homeTopNutrients.forEach { nutrient ->
                                MacroCard(
                                    label = stringResource(nutrient.displayNameRes),
                                    shortLabel = stringResource(
                                        ui.homeDisplay.cardLabelRes(nutrient)
                                    ),
                                    current = when (nutrient) {
                                        HomeTopNutrient.CALORIES -> ui.loggedCaloriesToday.toDouble()
                                        HomeTopNutrient.CAFFEINE -> ui.caffeineTodayMg
                                        else -> nutrient.current(ui.todayEntries)
                                    },
                                    goal = if (nutrient == HomeTopNutrient.CALORIES) {
                                        ui.heroCalorieGoal
                                    } else {
                                        nutrient.goal(previewResolvedTargets, ui.profile, ui.optionalNutrientGoals, ui.macroGoalScale)
                                    },
                                    fatFloor = nutrient == HomeTopNutrient.FAT || nutrient == HomeTopNutrient.FIBER,
                                    isEnergy = nutrient == HomeTopNutrient.CALORIES,
                                    unit = stringResource(nutrient.unitRes),
                                    accentColor = nutrientAccentColor(nutrient),
                                    modifier = Modifier.weight(1f),
                                    freezeProgress = freezeAnimations,
                                    layout = ui.homeDisplay.macroCardLayout,
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            ViewMoreButton()
                        }
                    }
                }
                item { Spacer(Modifier.height(4.dp)) }
                if (ui.diaryLoaded && mealGroups.isEmpty()) {
                    item { SectionHeader(if (isToday) stringResource(R.string.home_todays_food) else stringResource(R.string.home_food_log)) }
                    item {
                        SectionCardWrapper(isFirst = true, isLast = true) {
                            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
                                Text(
                                    stringResource(R.string.home_no_foods_logged),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    for (group in mealGroups) {
                        item(key = "header-${group.id}") {
                            MealSectionHeader(
                                meal = group.meal,
                                totalCalories = group.totalCalories,
                                totalProtein = group.totalProtein,
                                totalCarbs = group.totalCarbs,
                                totalFat = group.totalFat,
                                totalFiber = group.totalFiber,
                                totalSugar = group.totalSugar,
                                macroChips = ui.foodLogMacroChips,
                            )
                        }
                        // Group-scoped keys, see main list above (#56).
                        itemsIndexed(
                            group.entries,
                            key = { _, entry -> "${group.id}:${entry.id}" },
                            contentType = { _, _ -> "food-row" },
                        ) { index, entry ->
                            val isFirst = index == 0
                            val isLast = index == group.entries.lastIndex
                            val rowShape = sectionCardShape(isFirst, isLast)
                            SectionCardWrapper(isFirst = isFirst, isLast = isLast, transparent = true) {
                                FoodRow(
                                    entry = entry,
                                    isFavorite = ui.isFavorite(entry),
                                    rowShape = rowShape,
                                    macroChips = ui.foodLogMacroChips,
                                    compact = ui.homeDisplay.foodLogLayout != HomeFoodLogLayout.CLASSIC,
                                )
                                if (index != group.entries.lastIndex) Divider()
                            }
                        }
                    }
                }
            }

            FloatingActionButton(
                onClick = {},
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 24.dp, bottom = BottomOverlayPadding),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = stringResource(R.string.cd_add_food),
                )
            }
        }
    }
}

/** Unwrap LocalContext through ContextWrappers to the hosting ComponentActivity. */
private fun Context.findComponentActivity(): ComponentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is ComponentActivity) return current
        current = current.baseContext
    }
    return current as? ComponentActivity
}

/**
 * Decorative day-swipe affordance beside the date caption: fades in only when
 * the adjacent day is reachable by the hero drag handler. Decorative only —
 * no semantics; the horizontal swipe path is unchanged.
 */
@Composable
private fun DaySwipeChevron(backward: Boolean, visible: Boolean) {
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        label = "daySwipeChevron",
    )
    Icon(
        if (backward) Icons.AutoMirrored.Filled.KeyboardArrowLeft else Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .size(16.dp)
            .alpha(alpha),
    )
}

private fun encodeRecipeDraft(recipe: app.chompass.models.Recipe): String? =
    recipe.takeIf { it.name.isNotBlank() || it.notes != null || it.ingredients.isNotEmpty() }
        ?.let { kotlinx.serialization.json.Json.encodeToString(app.chompass.models.Recipe.serializer(), it) }

private fun decodeRecipeDraft(json: String): app.chompass.models.Recipe? = runCatching {
    kotlinx.serialization.json.Json.decodeFromString(app.chompass.models.Recipe.serializer(), json)
}.getOrNull()
