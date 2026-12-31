package app.chompass.ui.home

import app.chompass.ui.components.ChompassSheetLazyColumn
import app.chompass.ui.components.ChompassBottomSheet
import app.chompass.ui.components.rememberChompassSheetState
import app.chompass.ui.components.FoodReviewPositionalThreshold
import app.chompass.ui.components.FoodReviewVelocityThreshold
import app.chompass.ui.components.MagnitudeDrafts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import app.chompass.services.FillGapsFeature
import app.chompass.services.ai.FoodAnalysis
import app.chompass.services.ai.toMicronutrients
import app.chompass.services.ai.AiError
import app.chompass.services.ai.userMessage
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import android.app.DatePickerDialog
import android.app.TimePickerDialog

import android.graphics.Typeface
import android.text.TextPaint
import android.text.format.DateFormat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import app.chompass.ui.util.clockTimePattern
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.R
import app.chompass.models.LocaleFormat
import app.chompass.models.EnergyFormat
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.fillMissingFrom
import app.chompass.models.gapReport
import app.chompass.models.microsStaleFor
import app.chompass.services.MealShare
import app.chompass.models.MacroValueFormatter
import app.chompass.models.MicronutrientField
import app.chompass.models.MicronutrientValues
import app.chompass.models.ServingUnitOption
import app.chompass.models.OptionalNutrientGoals
import app.chompass.ui.components.ClockTimeWheelPicker
import app.chompass.ui.components.parseClockDigits
import app.chompass.ui.components.DateWheelPicker
import app.chompass.ui.components.parseTypedDate

import app.chompass.ui.components.ChompassDialog
import app.chompass.ui.components.ChompassDialogActions
import app.chompass.ui.components.ChompassPrimaryButton
import app.chompass.ui.components.ChompassSegmentedTabs
import app.chompass.ui.components.isDarkTheme
import app.chompass.ui.components.PhotoRemoveBadgeScrimAlpha
import app.chompass.ui.theme.AppColors
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import app.chompass.ui.components.rememberFoodImage
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.WindowInsets

import app.chompass.ui.components.energyUnitLabel
import app.chompass.ui.navigation.LocalEnergyUnit

/** 0-based flat index of the ServingQuantityCard item in the edit sheet list (see #159 scroll). */
private const val SERVING_QUANTITY_ITEM_INDEX = 8

/**
 * Edit page for an existing FoodEntry. Visually identical to [FoodResultSheet]
 * (the first-time review page), so the edit experience matches the logging
 * experience. Differences from FoodResultSheet:
 *   - Sticky primary action says "Save" instead of "Log".
 *   - Initial values come from the existing entry; save mutates it via onSave.
 * Duplicate, Copy to day and Delete live in the toolbar's overflow menu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditFoodEntrySheet(
    entry: FoodEntry,
    /** #86: user's optional micro goals, shown as "(N%)" on ingredient micros. */
    optionalGoals: OptionalNutrientGoals? = null,
    preferGramsByDefault: Boolean = false,
    /** Codeberg #20 phase 2: with the master AI switch off, the Ask-AI-to-correct
     *  section is hidden and the stored note is a plain editable field (Save
     *  only — never Reprocess). */
    aiFeaturesEnabled: Boolean = true,
    useSystemDateTimePickers: Boolean = false,
    dayEntries: List<FoodEntry> = emptyList(),
    mealTimesEnabled: Boolean = true,
    /** Meal planning mode: shows the "Mark as meal prep" toggle (#204). */
    planningMode: Boolean = false,
    /** #159: one-shot from a saved-food tap: open with the amount ready to type. */
    focusServingAmountOnOpen: Boolean = false,
    onReprocess: suspend (
        updatedNote: String,
        request: ReprocessRequest,
        onProgress: (FoodAnalysisProgress) -> Unit,
    ) -> FoodAnalysis,
    /** Fill-missing analysis: text-only, no photo, no note; result merges into empty fields only. */
    onFill: suspend (
        onProgress: (FoodAnalysisProgress) -> Unit,
    ) -> FoodAnalysis,
    onSave: (FoodEntry, applyTimeToMeal: Boolean) -> Unit,
    onLogNow: ((FoodEntry) -> Unit)? = null,
    /**
     * Toolbar menu. Duplicate and Copy to day receive the values on screen,
     * unsaved edits included, and leave the stored entry as it was. Delete
     * drops unsaved edits; its Undo brings back the stored entry.
     */
    onDuplicate: ((FoodEntry) -> Unit)? = null,
    onCopyToDay: ((FoodEntry) -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    /** The food a barcode belongs to now, for the notice that saving moves it. */
    findBarcodeOwner: suspend (String) -> FoodEntry? = { null },
    onDismiss: () -> Unit
) {
    var currentBaseEntry by remember(entry) { mutableStateOf(entry) }
    var noteText by remember(entry) { mutableStateOf(entry.customNote ?: "") }
    var ownBarcode by remember(entry) { mutableStateOf(entry.barcode) }
    var isReprocessing by remember { mutableStateOf(false) }
    var reprocessPhase by remember { mutableStateOf<EntryAnalysisPhase?>(null) }
    var reprocessPartial by remember { mutableStateOf<app.chompass.services.ai.PartialFoodAnalysis?>(null) }
    var changedFields by remember { mutableStateOf<List<ReprocessDiffRow>>(emptyList()) }
    // Dismissible by downward drag; only block while reprocessing (matches the
    // touch-consuming overlay below). Never permanently reject Hidden.
    var errorText by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // Hoisted out of the reprocess coroutine so the diff labels come from
    // stringResource, not context.getString (lint LocalContextGetResourceValueCall).
    val reprocessLabels = ReprocessDiffLabels(
        name = stringResource(R.string.manual_name),
        calories = stringResource(R.string.macro_calories),
        protein = stringResource(R.string.macro_protein),
        carbs = stringResource(R.string.macro_carbs),
        fat = stringResource(R.string.macro_fat),
        serving = stringResource(R.string.sheet_serving),
    )
    val reprocessGUnit = stringResource(R.string.unit_g)
    val reprocessEnergyUnit = LocalEnergyUnit.current
    val reprocessEnergyLabel = energyUnitLabel()
    // Long list: block overscroll at the BOTTOM edge always (the bottom edge
    // must not fight the sheet's drag-to-dismiss, visible as a shake when
    // scrolled to the bottom). The top edge is gated (Codeberg #30): blocked
    // while typing, else drag-from-content dismissal stays — but with raised
    // sheet thresholds (maintainer decision 2026-08-18) so a read-only scroll
    // gesture cannot dismiss; only a decisive pull/flick can.
    val listState = rememberLazyListState()
    // #159: consume focus when the serving item first composes, which can be
    // after the scroll-to-serving effect when the card starts below the fold.
    var servingFocusConsumed by remember(entry.id) { mutableStateOf(false) }
    val focusServingOnOpen = focusServingAmountOnOpen && !servingFocusConsumed

    // #159: with the compact hero + name + meal/date rows the serving card can
    // open below the fold, leaving the amount — the field the user tapped the
    // entry to reach — out of view. One-shot on open: if neither the Serving
    // header nor the card is in the first viewport, scroll the header in.
    // SERVING_QUANTITY_ITEM_INDEX ties to the fixed items above the card
    // (0 hero · 1 Food details header · 2 name row · 3 Meal header · 4 meal
    // row · 5 Date/time header · 6 date/time card · 7 Serving header) —
    // update both when inserting items above the serving card.
    LaunchedEffect(currentBaseEntry.id) {
        withFrameNanos { }
        val info = listState.layoutInfo
        if (info.viewportEndOffset <= info.viewportStartOffset) return@LaunchedEffect
        val visible = info.visibleItemsInfo.any {
            it.index in (SERVING_QUANTITY_ITEM_INDEX - 1)..SERVING_QUANTITY_ITEM_INDEX
        }
        if (!visible) {
            runCatching { listState.animateScrollToItem(SERVING_QUANTITY_ITEM_INDEX - 1) }
        }
    }

    // Serving-less entries with a unit quantity carry an honest portion base
    // (Codeberg #89); pure-gram entries keep null (Codeberg #10 follow-up).
    val recordedServing = ServingUnitOption.recordedPortionGrams(
        recordedServingGrams = currentBaseEntry.servingSizeGrams,
        selectedUnit = currentBaseEntry.selectedServingUnit,
        selectedQuantity = currentBaseEntry.selectedServingQuantity,
        options = currentBaseEntry.servingUnitOptions,
    )
    val entryBaseServing = recordedServing ?: 100.0
    // var so per-entry serving edits (custom unit name / grams) persist to save.
    var servingUnitOptions by remember(currentBaseEntry.servingUnitOptions, entryBaseServing) {
        mutableStateOf(ServingUnitOption.normalizedOptions(currentBaseEntry.servingUnitOptions, entryBaseServing))
    }
    var name by remember(currentBaseEntry) { mutableStateOf(currentBaseEntry.name) }
    val initialServingUnit = if (preferGramsByDefault) {
        ServingUnitOption.grams.unit
    } else {
        currentBaseEntry.selectedServingUnit
    }
    var selectedServingUnitId by remember(currentBaseEntry, preferGramsByDefault) {
        mutableStateOf(ServingUnitOption.initialUnitId(initialServingUnit, servingUnitOptions))
    }
    var servingGrams by remember(currentBaseEntry, entryBaseServing) { mutableStateOf(entryBaseServing) }
    var baseServingGrams by remember(currentBaseEntry, entryBaseServing) { mutableStateOf(entryBaseServing) }
    // True once the user changed the serving (weight/quantity) on an entry that
    // had no recorded serving: the corrected weight then records as the new
    // serving without scaling macros (Codeberg #10 follow-up).
    var servingTouched by remember(currentBaseEntry, entryBaseServing) { mutableStateOf(false) }
    var editableConstituents by remember(currentBaseEntry) { mutableStateOf(currentBaseEntry.constituents) }
    var constituentsExpanded by remember(currentBaseEntry) {
        mutableStateOf(currentBaseEntry.constituents.isNotEmpty())
    }
    // Not keyed on servingUnitOptions: a unit edit sets the matching amount itself,
    // and a fresh state here would bring back the amount from before the edit.
    var servingQuantityText by remember(currentBaseEntry, preferGramsByDefault) {
        mutableStateOf(
            ServingUnitOption.initialQuantityText(
                totalGrams = entryBaseServing,
                selectedUnitId = selectedServingUnitId,
                selectedQuantity = currentBaseEntry.selectedServingQuantity,
                options = servingUnitOptions
            )
        )
    }
    val selectedServingOption = ServingUnitOption.optionMatching(selectedServingUnitId, servingUnitOptions)
    // Quantity changes resolve live: each picker value rewrites the draft and
    // immediately converts it to grams, so the Total row and locked macros
    // track the wheel while scrolling. Typed mode still commits only on Done,
    // so intermediate digits never reach the draft; the MagnitudeDrafts
    // registration and the collapse / unit-switch flushes remain as safety
    // nets for anything that lands unresolved.
    val resolveServingDraft = {
        val option = ServingUnitOption.optionMatching(selectedServingUnitId, servingUnitOptions)
        val currentQuantity = if (option.gramsPerUnit > 0) servingGrams / option.gramsPerUnit else servingGrams
        val parsed = ServingUnitOption.applyDeltaInput(servingQuantityText, currentQuantity)
        if (parsed != null && parsed > 0) {
            servingGrams = parsed * option.gramsPerUnit
            servingTouched = true
            if (servingQuantityText.trim().startsWith("+") || servingQuantityText.trim().startsWith("-")) {
                servingQuantityText = ServingUnitOption.formatQuantity(parsed)
            }
        }
        Unit
    }
    // The current lambda, not the first one, so Save flushes the state on screen.
    val latestServingDraft by rememberUpdatedState(resolveServingDraft)
    DisposableEffect(Unit) {
        val unregister = MagnitudeDrafts.register { latestServingDraft() }
        onDispose { unregister() }
    }
    var nutritionUnlocked by remember { mutableStateOf(false) }
    val scale = ServingUnitOption.servingScale(
        servingGrams = servingGrams,
        baseServingGrams = baseServingGrams,
        scaleWithAmount = !nutritionUnlocked,
    )
    var mealType by remember(entry) { mutableStateOf(currentBaseEntry.mealType) }
    var moreNutritionExpanded by remember { mutableStateOf(false) }
    var aiCorrectExpanded by remember { mutableStateOf(false) }
    // WP2 fill-missing: which Ask-AI action the section runs. Null = the smart
    // default (gaps → Fill, photo → Reanalyze, constituents edited this
    // session → Recalculate); a pill tap pins the user's choice.
    val entryGapReport = remember(currentBaseEntry) { currentBaseEntry.gapReport() }
    var aiModeOverride by remember(entry) { mutableStateOf<AiActionMode?>(null) }
    val constituentsEdited = editableConstituents != currentBaseEntry.constituents
    val aiActionMode = aiModeOverride ?: when {
        FillGapsFeature.ENABLED && entryGapReport.hasGaps -> AiActionMode.FILL
        currentBaseEntry.imageFilename != null -> AiActionMode.REANALYZE
        constituentsEdited -> AiActionMode.RECALCULATE
        else -> AiActionMode.REANALYZE
    }
    var editableCalories by remember(currentBaseEntry) { mutableStateOf(currentBaseEntry.calories) }
    var editableProtein by remember(currentBaseEntry) { mutableStateOf(currentBaseEntry.protein) }
    var editableCarbs by remember(currentBaseEntry) { mutableStateOf(currentBaseEntry.carbs) }
    var editableFat by remember(currentBaseEntry) { mutableStateOf(currentBaseEntry.fat) }
    var editableMicros by remember(currentBaseEntry) { mutableStateOf(MicronutrientValues.from(currentBaseEntry)) }
    var mealMenuExpanded by remember { mutableStateOf(false) }
    var servingMenuExpanded by remember { mutableStateOf(false) }
    val zone = remember { ZoneId.systemDefault() }
    val initialLoggedAt = remember(entry.id, entry.timestamp) { entry.timestamp.atZone(zone) }
    var loggedDate by remember(entry.id, entry.timestamp) { mutableStateOf(initialLoggedAt.toLocalDate()) }
    var loggedTime by remember(entry.id, entry.timestamp) { mutableStateOf(initialLoggedAt.toLocalTime().withSecond(0).withNano(0)) }
    var mealPrep by remember(entry.id, entry.planned) { mutableStateOf(entry.planned) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var applyTimeToMeal by remember(entry.id) { mutableStateOf(false) }
    val siblingCount = remember(entry.id, entry.mealType, entry.timestamp, dayEntries) {
        siblingEntriesForTimeApply(dayEntries, entry, zone).size
    }
    val timeChanged = loggedDate != initialLoggedAt.toLocalDate() ||
        loggedTime != initialLoggedAt.toLocalTime().withSecond(0).withNano(0)
    // Entry icon: pickable emoji and/or photo (see EditFoodIconDialog).
    var editableEmoji by remember(currentBaseEntry) { mutableStateOf(currentBaseEntry.emoji) }
    var editableImageFilename by remember(currentBaseEntry) { mutableStateOf(currentBaseEntry.imageFilename) }
    val photoCurrent = photoMatchesIngredients(currentBaseEntry, editableConstituents, editableImageFilename)
    val photoOutdated = editableImageFilename != null && !photoCurrent
    var showIconPicker by remember { mutableStateOf(false) }
    var iconPickError by remember { mutableStateOf<String?>(null) }
    val isDark = isDarkTheme()
    val sheetSurface = MaterialTheme.colorScheme.surfaceContainerLow
    val context = LocalContext.current
    val dateFormatter = remember { LocaleFormat.mediumDate() }
    val timeFormatter = remember(context) { DateTimeFormatter.ofPattern(clockTimePattern(context), Locale.getDefault()) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val dismissKeyboard = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    // Photo-picker → storeBytes (sampled decode + JPEG + 320px thumbnail). The
    // file is `${entry.id}.jpg`, so re-picking overwrites in place — no orphans.
    // Safe cast: previews and Robolectric tests run without ChompassApp; the
    // picker then reports the failure instead of crashing the sheet.
    val imageStore = remember { (context.applicationContext as? app.chompass.ChompassApp)?.container?.imageStore }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
                val filename = if (bytes == null || bytes.isEmpty() || imageStore == null) {
                    null
                } else {
                    imageStore.storeBytes(bytes, entry.id)
                }
                if (filename != null) {
                    editableImageFilename = filename
                    iconPickError = null
                } else {
                    iconPickError = context.getString(R.string.edit_icon_photo_failed)
                }
            }
        }
    }

    val emDashText = stringResource(R.string.nutrition_em_dash)
    val math = remember(scale, emDashText) { FoodEntryEditMath(scale, emDashText) }

    // Commit paths recompute the scale derivatives from the live grams: the
    // sticky bar flushes a pending serving draft (MagnitudeDrafts.commitAll)
    // in the same frame, after the last composition computed `scale`/`math`.
    fun saveScale(): Double = ServingUnitOption.servingScale(
        servingGrams = servingGrams,
        baseServingGrams = baseServingGrams,
        scaleWithAmount = !nutritionUnlocked,
    )
    fun buildUpdated(): FoodEntry {
        val saveMath = FoodEntryEditMath(saveScale(), emDashText)
        val newStamp = loggedDate.atTime(loggedTime).atZone(zone).toInstant()
        // Planning on: the shipped rule decides (toggle or future stamp), so a
        // future row can never save as eaten. Planning off: keep the row's state.
        val newPlanned = if (planningMode) {
            plannedFor(true, mealPrep, newStamp, Instant.now())
        } else {
            currentBaseEntry.planned
        }
        val saveQuantity = ServingUnitOption.parseQuantity(servingQuantityText)?.takeIf { it > 0 }
        return editableMicros
            .scaled(saveScale())
            .applyTo(
                currentBaseEntry.copy(
                    name = name.trim().ifEmpty { currentBaseEntry.name },
                    calories = saveMath.scaledInt(editableCalories),
                    protein = saveMath.scaledMacro(editableProtein),
                    carbs = saveMath.scaledMacro(editableCarbs),
                    fat = saveMath.scaledMacro(editableFat),
                    timestamp = newStamp,
                    mealType = mealType,
                    planned = newPlanned,
                    customNote = noteText.trim().takeIf { it.isNotEmpty() },
                    servingSizeGrams = ServingUnitOption.persistedServingGrams(recordedServing, servingTouched, servingGrams),
                    servingUnitOptions = servingUnitOptions,
                    selectedServingUnit = if (servingUnitOptions.isEmpty()) null else selectedServingOption.unit,
                    selectedServingQuantity = if (servingUnitOptions.isEmpty()) null else saveQuantity,
                    constituents = app.chompass.services.ai.ConstituentReconcile.scaleAll(
                        editableConstituents,
                        saveScale(),
                    ),
                    emoji = editableEmoji,
                    imageFilename = editableImageFilename,
                    photoOutdated = photoOutdated,
                    barcode = ownBarcode,
                )
            )
    }

    // Re-run the AI on this entry with the edited note and overwrite the fields in
    // place; marking customNote as the current note hides "Correct with AI" again.
    fun reprocess() {
        // Unreachable via UI when the master switch is off (no button, section
        // is hidden); belt-and-braces against a stale callback.
        if (!aiFeaturesEnabled) return
        scope.launch {
            isReprocessing = true
            errorText = null
            changedFields = emptyList()
            reprocessPhase = EntryAnalysisPhase.Preparing
            reprocessPartial = null
            val before = currentBaseEntry
            try {
                val request = if (aiActionMode == AiActionMode.RECALCULATE) {
                    ReprocessRequest.Recalculate(buildUpdated())
                } else {
                    ReprocessRequest.Reanalyze(buildUpdated(), usePhoto = photoCurrent)
                }
                val newAnalysis = onReprocess(noteText, request) { progress ->
                    when (progress) {
                        is FoodAnalysisProgress.Phase -> reprocessPhase = progress.phase
                        is FoodAnalysisProgress.Partial -> {
                            reprocessPartial = progress.partial
                        }
                        is FoodAnalysisProgress.Parsed -> {
                            reprocessPartial = app.chompass.services.ai.PartialFoodAnalysis.fromComplete(
                                progress.analysis,
                                streaming = false,
                            )
                        }
                        is FoodAnalysisProgress.Complete -> {
                            reprocessPartial = app.chompass.services.ai.PartialFoodAnalysis.fromComplete(
                                progress.analysis,
                                streaming = false,
                            )
                        }
                    }
                }
                currentBaseEntry = if (aiActionMode == AiActionMode.RECALCULATE) {
                    // Totals-only overwrite over the EDITED snapshot the
                    // estimate ran from. Building on the stored base would
                    // reset every edited field (name, constituents, serving,
                    // emoji) — each is remember(currentBaseEntry)-keyed.
                    buildUpdated().copy(
                        calories = newAnalysis.calories,
                        protein = newAnalysis.protein,
                        carbs = newAnalysis.carbs,
                        fat = newAnalysis.fat,
                        customNote = noteText.trim().takeIf { it.isNotEmpty() },
                    ).let { newAnalysis.toMicronutrients().applyTo(it) }
                } else {
                    currentBaseEntry.copy(
                        name = newAnalysis.name,
                        calories = newAnalysis.calories,
                        protein = newAnalysis.protein,
                        carbs = newAnalysis.carbs,
                        fat = newAnalysis.fat,
                        servingSizeGrams = newAnalysis.servingSizeGrams,
                        servingUnitOptions = newAnalysis.servingUnitOptions,
                        selectedServingUnit = newAnalysis.selectedServingUnit,
                        selectedServingQuantity = newAnalysis.selectedServingQuantity,
                        customNote = noteText.trim().takeIf { it.isNotEmpty() },
                        emoji = newAnalysis.emoji,
                        constituents = newAnalysis.constituents,
                        microsCompositionSignature = app.chompass.models.microsCompositionSignature(newAnalysis.constituents),
                        imageFilename = request.entry.imageFilename,
                        photoOutdated = request.entry.photoOutdated,
                    ).let { newAnalysis.toMicronutrients().applyTo(it) }
                }
                editableCalories = newAnalysis.calories
                editableProtein = newAnalysis.protein
                editableCarbs = newAnalysis.carbs
                editableFat = newAnalysis.fat
                editableMicros = newAnalysis.toMicronutrients()
                if (aiActionMode != AiActionMode.RECALCULATE) {
                    name = newAnalysis.name
                    servingGrams = newAnalysis.servingSizeGrams ?: 100.0
                    baseServingGrams = newAnalysis.servingSizeGrams ?: 100.0
                    editableConstituents = newAnalysis.constituents
                    constituentsExpanded = newAnalysis.constituents.isNotEmpty()
                    editableEmoji = newAnalysis.emoji
                }
                val structuralDiff = buildReprocessDiff(
                    before,
                    currentBaseEntry,
                    reprocessLabels,
                    reprocessEnergyLabel,
                    reprocessGUnit,
                ) { EnergyFormat.quantity(it, reprocessEnergyUnit) }
                changedFields = if (aiActionMode == AiActionMode.RECALCULATE) {
                    // The re-estimate rewrites every micro; show those rows too
                    // or a micro-only change looks like a no-op.
                    structuralDiff + buildMicroChangeDiff(
                        before,
                        currentBaseEntry,
                        labelFor = { context.getString(it.labelRes) },
                        unitFor = { context.getString(it.unitRes) },
                    )
                } else {
                    structuralDiff
                }
            } catch (e: Exception) {
                errorText = (e as? AiError)?.userMessage(context) ?: context.getString(R.string.edit_reprocessing_failed)
            } finally {
                isReprocessing = false
                reprocessPhase = null
                reprocessPartial = null
            }
        }
    }

    // Fill-missing run: text-only analysis whose result merges into EMPTY
    // fields only (entry-level zero macros, null micros, all-zero ingredient
    // rows). Name, serving, note, emoji, photo are untouched; the diff card
    // shows exactly what the fill wrote.
    fun fill() {
        // Unreachable via UI when the master switch is off; belt-and-braces.
        if (!aiFeaturesEnabled) return
        scope.launch {
            isReprocessing = true
            errorText = null
            changedFields = emptyList()
            reprocessPhase = EntryAnalysisPhase.Preparing
            reprocessPartial = null
            val before = currentBaseEntry
            try {
                val newAnalysis = onFill { progress ->
                    when (progress) {
                        is FoodAnalysisProgress.Phase -> reprocessPhase = progress.phase
                        is FoodAnalysisProgress.Partial -> {
                            reprocessPartial = progress.partial
                        }
                        is FoodAnalysisProgress.Parsed -> {
                            reprocessPartial = app.chompass.services.ai.PartialFoodAnalysis.fromComplete(
                                progress.analysis,
                                streaming = false,
                            )
                        }
                        is FoodAnalysisProgress.Complete -> {
                            reprocessPartial = app.chompass.services.ai.PartialFoodAnalysis.fromComplete(
                                progress.analysis,
                                streaming = false,
                            )
                        }
                    }
                }
                val merged = before.fillMissingFrom(newAnalysis)
                if (merged != before) {
                    currentBaseEntry = merged
                    editableCalories = merged.calories
                    editableProtein = merged.protein
                    editableCarbs = merged.carbs
                    editableFat = merged.fat
                    editableMicros = MicronutrientValues.from(merged)
                    editableConstituents = merged.constituents
                    constituentsExpanded = merged.constituents.isNotEmpty()
                    changedFields = buildReprocessDiff(
                        before,
                        currentBaseEntry,
                        reprocessLabels,
                        reprocessEnergyLabel,
                        reprocessGUnit,
                    ) { EnergyFormat.quantity(it, reprocessEnergyUnit) }
                }
            } catch (e: Exception) {
                errorText = (e as? AiError)?.userMessage(context) ?: context.getString(R.string.edit_reprocessing_failed)
            } finally {
                isReprocessing = false
                reprocessPhase = null
                reprocessPartial = null
            }
        }
    }

    // Codeberg #30: block top-edge drag dismissal only while the user is
    // editing typed input. Focus covers active typing; the content diff
    // covers typed-but-blurred fields (name/note). Read-only scrolls keep
    // drag-from-content dismissal, but the sheet's raised thresholds
    // (maintainer decision 2026-08-18) make that a deliberate pull/flick,
    // not a scroll gesture.
    var inputFocused by remember { mutableStateOf(false) }
    val typedContentChanged = name.trim() != currentBaseEntry.name.trim() ||
        noteText != (currentBaseEntry.customNote ?: "")

    ChompassBottomSheet(
        onDismiss = { if (!isReprocessing) onDismiss() },
        sheetState = rememberChompassSheetState(
            busy = isReprocessing,
            // Maintainer decision 2026-08-18: stock m3 1.4 thresholds dismiss
            // on a gentle swipe (velocity 125 dp/s). Raised twice on device:
            // a read-only scroll gesture must spring back; dismissal needs a
            // ~65% pull or a firm flick. Typing is still fully protected by
            // the gate.
            positionalThreshold = FoodReviewPositionalThreshold,
            velocityThreshold = FoodReviewVelocityThreshold,
        ),
        containerColor = sheetSurface,
        // Codeberg #6: zero the chrome insets — the default contentWindowInsets
        // feeds a layout feedback loop with the footer's navigationBarsPadding/
        // imePadding (M3 consumeWindowInsets(0,0,0,max(0,offset)) changes the
        // consumed insets as the sheet moves -> footer padding -> content
        // re-measure -> anchors move -> offset re-based). Removing it kills the
        // coupling; the footer still pads itself from the raw insets.
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        // The primary button is always Save and stores the note as typed. While
        // the note differs from what's saved, "Correct with AI" sits beside it.
        // Reanalyze mode only: Fill and Recalculate do not read the note
        // (WP2 UX-1), and with the master AI switch off no AI path exists.
        val offerCorrection = shouldOfferReprocess(aiFeaturesEnabled, noteText, currentBaseEntry.customNote) &&
            aiActionMode == AiActionMode.REANALYZE
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
        ) {
            SheetReviewToolbar(
                title = stringResource(R.string.sheet_edit_food),
                onCancel = { if (!isReprocessing) onDismiss() },
                trailing = {
                    // Same flush the Save bar does, so a serving still being
                    // typed is part of the copy.
                    fun onScreen(): FoodEntry {
                        MagnitudeDrafts.commitAll()
                        return buildUpdated()
                    }
                    EditEntryOverflowMenu(
                        enabled = !isReprocessing,
                        onDuplicate = onDuplicate?.let { duplicate -> { duplicate(onScreen()) } },
                        onCopyToDay = onCopyToDay?.let { copy -> { copy(onScreen()) } },
                        onDelete = onDelete,
                    )
                },
            )

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                WithoutOverscroll {
                    ChompassSheetLazyColumn(
                        listState = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .onFocusChanged { inputFocused = it.isFocused },
                        blockTopEdge = inputFocused || typedContentChanged,
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
            // Compact hero so name / serving / macros fit the first viewport.
            // Tap it to change the emoji or photo shown for this entry.
            item {
                EditFoodEntryHero(
                    emoji = editableEmoji,
                    imageFilename = editableImageFilename,
                    packShot = entry.source == FoodSource.BARCODE,
                    enabled = !isReprocessing,
                    onClick = {
                        dismissKeyboard()
                        showIconPicker = true
                    },
                    onRemovePhoto = { editableImageFilename = null; iconPickError = null },
                )
            }

            item { SheetSectionHeader(stringResource(R.string.sheet_food_details)) }
            item {
                SheetPillRow {
                    Text(stringResource(R.string.sheet_name), fontSize = 16.sp, modifier = Modifier.padding(end = 8.dp))
                    Spacer(Modifier.weight(1f))
                    androidx.compose.foundation.text.BasicTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 16.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.weight(2f)
                    )
                }
            }

            item { SheetSectionHeader(stringResource(R.string.sheet_meal)) }
            item {
                SheetPillRow(
                    onClick = { mealMenuExpanded = true },
                    onClickLabel = stringResource(R.string.cd_change_meal_type),
                    stateDescription = stringResource(
                        if (mealMenuExpanded) R.string.cd_expanded else R.string.cd_collapsed
                    ),
                ) {
                    Text(stringResource(R.string.sheet_meal_type), fontSize = 16.sp, modifier = Modifier.weight(1f))
                    // Wrap only the right cluster in a Box so the DropdownMenu
                    // anchors on the right side of the row (under the value),
                    // not at the row's left edge.
                    Box {
                        androidx.compose.foundation.layout.Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                sheetMealIcon(mealType),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                mealLabel(mealType),
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Filled.UnfoldMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        SheetGlassDropdownMenu(
                            expanded = mealMenuExpanded,
                            onDismissRequest = { mealMenuExpanded = false },
                            menuWidth = 184.dp
                        ) {
                            for (m in pickerMealIds(includeOther = !mealTimesEnabled)) {
                                SheetGlassDropdownMenuItem(
                                    label = mealLabel(m),
                                    leadingIcon = sheetMealIcon(m),
                                    selected = m == mealType,
                                    onClick = {
                                        mealType = m
                                        mealMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            item { SheetSectionHeader(stringResource(R.string.section_date_time)) }
            item {
                SheetPillCard {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                dismissKeyboard()
                                showDatePicker = true
                            }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.label_date), fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Text(
                            loggedDate.format(dateFormatter),
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    SheetHairline()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                dismissKeyboard()
                                showTimePicker = true
                            }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.label_time), fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Text(
                            loggedTime.format(timeFormatter),
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (planningMode) {
                        SheetHairline()
                        MealPrepToggleRow(checked = mealPrep, onCheckedChange = { mealPrep = it })
                    }
                    if (siblingCount > 0 && timeChanged) {
                        SheetHairline()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { applyTimeToMeal = !applyTimeToMeal }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = applyTimeToMeal,
                                onCheckedChange = { applyTimeToMeal = it },
                            )
                            Text(
                                stringResource(R.string.edit_food_apply_time, mealLabel(entry.mealType)),
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(end = 8.dp),
                            )
                        }
                    }
                }
            }

            item { SheetSectionHeader(stringResource(R.string.sheet_serving)) }
            item(key = "serving-quantity") {
                ServingQuantityCard(
                    focusAmountOnOpen = focusServingOnOpen,
                    quantityText = servingQuantityText,
                    onQuantityChange = { newValue ->
                        servingQuantityText = newValue
                        resolveServingDraft()
                    },
                    selectedUnitId = selectedServingUnitId,
                    onSelectedUnitChange = { optionId ->
                        resolveServingDraft()
                        selectedServingUnitId = optionId
                        val option = ServingUnitOption.optionMatching(optionId, servingUnitOptions)
                        val quantity = ServingUnitOption.quantityForGrams(servingGrams, option)
                        servingQuantityText = ServingUnitOption.formatQuantity(quantity)
                    },
                    servingSizeGrams = servingGrams,
                    unitOptions = servingUnitOptions,
                    menuExpanded = servingMenuExpanded,
                    onMenuExpandedChange = { servingMenuExpanded = it },
                    gramUnit = stringResource(R.string.unit_g),
                    onUnitOptionsChange = { options, newId ->
                        resolveServingDraft()
                        val gramsBefore = servingGrams
                        servingUnitOptions = options
                        selectedServingUnitId = newId
                        val option = ServingUnitOption.optionMatching(newId, options)
                        val quantity = ServingUnitOption.quantityForGrams(gramsBefore, option)
                        servingQuantityText = ServingUnitOption.formatQuantity(quantity)
                    },
                    onQuantityEditingDone = resolveServingDraft,
                )
                LaunchedEffect(Unit) { servingFocusConsumed = true }
            }
            if (nutritionUnlocked) {
                item {
                    Text(
                        stringResource(R.string.sheet_serving_unlocked_hint),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(horizontal = 18.dp),
                    )
                }
                if (recordedServing == null) {
                    item {
                        Text(
                            stringResource(R.string.sheet_serving_baseless_hint),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(horizontal = 18.dp),
                        )
                    }
                }
            }

            item {
                SheetSectionHeaderWithLock(
                    title = stringResource(R.string.sheet_nutrition),
                    unlocked = nutritionUnlocked,
                    onToggle = {
                        resolveServingDraft()
                        if (!nutritionUnlocked) {
                            val baked = FoodEntryEditMath(saveScale(), emDashText).bakeScale(
                                editableCalories,
                                editableProtein,
                                editableCarbs,
                                editableFat,
                                editableMicros,
                                editableConstituents,
                                servingGrams,
                            )
                            editableCalories = baked.calories
                            editableProtein = baked.protein
                            editableCarbs = baked.carbs
                            editableFat = baked.fat
                            editableMicros = baked.micros
                            editableConstituents = baked.constituents
                            baseServingGrams = baked.baseServingGrams
                            nutritionUnlocked = true
                        } else {
                            baseServingGrams = servingGrams
                            nutritionUnlocked = false
                            dismissKeyboard()
                        }
                    }
                )
            }
            item {
                SheetPillCard {
                    val unit = LocalEnergyUnit.current
                    ReviewNutritionValueRow(
                        label = stringResource(R.string.nutrition_label_calories),
                        displayValue = "${math.scaledInt(EnergyFormat.quantity(editableCalories, unit))}",
                        editValue = "${math.scaledInt(EnergyFormat.quantity(editableCalories, unit))}",
                        unit = energyUnitLabel(),
                        unlocked = nutritionUnlocked,
                        accentColor = MaterialTheme.colorScheme.primary,
                        onEdit = { editableCalories = EnergyFormat.toKcal(math.baseDoubleFromText(it).roundToInt(), unit) }
                    )
                    SheetHairline()
                    ReviewNutritionValueRow(
                        label = stringResource(R.string.nutrition_label_protein),
                        displayValue = MacroValueFormatter.string(math.scaledMacro(editableProtein)),
                        editValue = MacroValueFormatter.string(math.scaledMacro(editableProtein)),
                        unit = stringResource(R.string.unit_g),
                        unlocked = nutritionUnlocked,
                        accentColor = AppColors.Protein,
                        onEdit = { editableProtein = math.baseDoubleFromText(it) }
                    )
                    SheetHairline()
                    ReviewNutritionValueRow(
                        label = stringResource(R.string.nutrition_label_carbs),
                        displayValue = MacroValueFormatter.string(math.scaledMacro(editableCarbs)),
                        editValue = MacroValueFormatter.string(math.scaledMacro(editableCarbs)),
                        unit = stringResource(R.string.unit_g),
                        unlocked = nutritionUnlocked,
                        accentColor = AppColors.Carbs,
                        onEdit = { editableCarbs = math.baseDoubleFromText(it) }
                    )
                    SheetHairline()
                    ReviewNutritionValueRow(
                        label = stringResource(R.string.nutrition_label_fat),
                        displayValue = MacroValueFormatter.string(math.scaledMacro(editableFat)),
                        editValue = MacroValueFormatter.string(math.scaledMacro(editableFat)),
                        unit = stringResource(R.string.unit_g),
                        unlocked = nutritionUnlocked,
                        accentColor = AppColors.Fat,
                        onEdit = { editableFat = math.baseDoubleFromText(it) }
                    )
                    SheetHairline()
                    ReviewNutritionValueRow(
                        label = stringResource(R.string.nutrition_label_fiber),
                        displayValue = math.displayD(math.scaledD(editableMicros.fiber)),
                        editValue = math.editD(math.scaledD(editableMicros.fiber)),
                        unit = stringResource(R.string.unit_g),
                        unlocked = nutritionUnlocked,
                        accentColor = AppColors.Fiber,
                        onEdit = {
                            editableMicros = editableMicros.with(
                                MicronutrientField.FIBER,
                                math.baseOptionalFromText(it),
                            )
                        }
                    )
                }
                // WP2 fill-missing: unconditional slot right after the macros
                // card (NOT inside More Nutrition — an all-null Mealie entry
                // renders no More Nutrition card at all).
                if (FillGapsFeature.ENABLED && aiFeaturesEnabled && entryGapReport.hasGaps) {
                    MissingValuesNote(
                        missingCount = entryGapReport.missingMacros.size +
                            entryGapReport.missingMicros.size +
                            entryGapReport.zeroMacroConstituents.size,
                        onFill = {
                            aiModeOverride = AiActionMode.FILL
                            aiCorrectExpanded = true
                        },
                    )
                }
            }

            // "More Nutrition" — own pill row with chevron-right that flips to
            // chevron-down when expanded.
            if (MicronutrientField.MoreNutrition.any { editableMicros[it] != null }) {
                item {
                    SheetPillRow(onClick = { moreNutritionExpanded = !moreNutritionExpanded }) {
                        Text(stringResource(R.string.sheet_more_nutrition), fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Icon(
                            if (moreNutritionExpanded) Icons.Filled.KeyboardArrowDown
                            else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (moreNutritionExpanded) {
                    item {
                        SheetPillCard {
                            val stale = microsStaleFor(
                                currentBaseEntry.microsCompositionSignature,
                                editableConstituents,
                            )
                            if (stale) {
                                StaleCompositionNote(onReestimate = {
                                    // Re-estimate IS Recalculate (WP2 UX-2):
                                    // keep the segmented pills in sync.
                                    aiModeOverride = AiActionMode.RECALCULATE
                                    reprocess()
                                })
                            }
                            MicronutrientField.MoreNutrition.forEachIndexed { idx, field ->
                                if (idx > 0 || stale) SheetHairline()
                                val value = math.scaledD(editableMicros[field])
                                ReviewNutritionValueRow(
                                    label = stringResource(field.labelRes),
                                    displayValue = math.displayD(value),
                                    editValue = math.editD(value),
                                    unit = stringResource(field.unitRes),
                                    unlocked = nutritionUnlocked,
                                    dim = true,
                                    onEdit = {
                                        editableMicros = editableMicros.with(field, math.baseOptionalFromText(it))
                                    }
                                )
                            }
                        }
                    }
                }
            }

            item {
                ConstituentsSection(
                    rows = app.chompass.services.ai.ConstituentReconcile.scaleAll(
                        editableConstituents,
                        scale,
                    ),
                    optionalGoals = optionalGoals,
                    mealForBaseRow = ::buildUpdated,
                    expanded = constituentsExpanded,
                    onExpandedChange = { constituentsExpanded = it },
                    onRowsChange = { displayRows ->
                        val commit = commitConstituentDisplayEdit(displayRows, scale)
                        editableConstituents = commit.bases
                        if (commit.baseAggregate != null) {
                            editableCalories = commit.baseAggregate.calories
                            editableProtein = commit.baseAggregate.protein
                            editableCarbs = commit.baseAggregate.carbs
                            editableFat = commit.baseAggregate.fat
                        }
                        if (commit.baseSum > 0) {
                            baseServingGrams = commit.baseSum
                            servingGrams = commit.displaySum
                            servingTouched = true
                            servingQuantityText = ServingUnitOption.formatQuantity(
                                if (selectedServingOption.gramsPerUnit > 0) {
                                    commit.displaySum / selectedServingOption.gramsPerUnit
                                } else {
                                    commit.displaySum
                                },
                            )
                        }
                    },
                )
            }
            if (ownBarcode != null || currentBaseEntry.productMetadata?.barcode == null) {
                item {
                    SheetBarcodeRow(ownBarcode, entry.favoriteKey, findBarcodeOwner) { ownBarcode = it }
                }
            }
            currentBaseEntry.productMetadata?.takeIf { it.hasDisplayDetails }?.let { metadata ->
                item { SheetSectionHeader(stringResource(R.string.product_information)) }
                item { FoodProductMetadataCard(metadata) }
            }

            if (aiFeaturesEnabled) {
                val showAiCorrectBody = aiCorrectExpanded ||
                    isReprocessing ||
                    changedFields.isNotEmpty() ||
                    errorText != null
                // Cost guard (settled decision 6): the Fill pill only exists
                // while the scan found gaps; Reanalyze / Recalculate are
                // always available. Fill falls back to Reanalyze if gaps got
                // filled while the override still points at Fill.
                val aiModes = buildList {
                    if (FillGapsFeature.ENABLED && entryGapReport.hasGaps) add(AiActionMode.FILL)
                    add(AiActionMode.REANALYZE)
                    add(AiActionMode.RECALCULATE)
                }
                val selectedAiMode = if (aiActionMode in aiModes) aiActionMode else AiActionMode.REANALYZE
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ChompassSegmentedTabs(
                            options = aiModes,
                            selected = selectedAiMode,
                            onSelect = { mode ->
                                aiModeOverride = mode
                                if (!showAiCorrectBody) aiCorrectExpanded = true
                            },
                            onReselect = { if (!showAiCorrectBody) aiCorrectExpanded = true },
                            label = { mode ->
                                stringResource(
                                    when (mode) {
                                        AiActionMode.FILL -> R.string.edit_ai_mode_fill
                                        AiActionMode.REANALYZE -> R.string.edit_ai_mode_reanalyze
                                        AiActionMode.RECALCULATE -> R.string.edit_ai_mode_recalculate
                                    },
                                )
                            },
                        )
                        if (FillGapsFeature.ENABLED && entryGapReport.hasGaps) {
                            val missing = entryGapReport.missingMacros.map { stringResource(it.labelRes) } +
                                entryGapReport.missingMicros.map { stringResource(it.labelRes) }
                            // Five names is the most that fits two lines; the
                            // rest collapse into a count.
                            val shown = missing.take(5).joinToString(", ")
                            val missingLabels = if (missing.size > 5) {
                                stringResource(R.string.edit_ai_missing_more, shown, missing.size - 5)
                            } else {
                                shown
                            }
                            Text(
                                stringResource(R.string.edit_ai_missing_line, missingLabels),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(horizontal = 18.dp),
                            )
                        }
                    }
                }
                if (showAiCorrectBody) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // The note steers only the full Reanalyze; Fill and
                            // Recalculate run on the entry as-is (settled UX-1).
                            if (aiActionMode == AiActionMode.REANALYZE) {
                                Text(
                                    stringResource(R.string.edit_reprocess_explain),
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 18.sp,
                                )
                                if (photoOutdated) {
                                    Text(
                                        stringResource(R.string.edit_reprocess_photo_outdated),
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        lineHeight = 18.sp,
                                    )
                                }
                                OutlinedTextField(
                                    value = noteText,
                                    onValueChange = {
                                        noteText = it
                                        changedFields = emptyList()
                                    },
                                    enabled = !isReprocessing,
                                    placeholder = {
                                        Text(
                                            stringResource(R.string.edit_reprocess_hint),
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                    },
                                    // Fixed radius: percent=50 corners scale with the box and clip once the note grows (FoodSheetPrimitives SheetPillCard precedent).
                                    shape = MaterialTheme.shapes.large,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp)
                                )
                            } else if (!isReprocessing) {
                                Text(
                                    stringResource(
                                        if (aiActionMode == AiActionMode.FILL) {
                                            R.string.edit_ai_mode_fill
                                        } else {
                                            R.string.edit_ai_mode_recalculate
                                        },
                                    ),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable {
                                        if (aiActionMode == AiActionMode.FILL) fill() else reprocess()
                                    },
                                )
                            }

                            if (isReprocessing) {
                                val phase = reprocessPhase
                                if (phase != null && reprocessPartial?.hasAnyField == true) {
                                    ProgressiveAnalysisCard(partial = reprocessPartial!!)
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        androidx.compose.material3.CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            when (phase) {
                                                EntryAnalysisPhase.Preparing ->
                                                    stringResource(R.string.entry_analysis_phase_preparing)
                                                EntryAnalysisPhase.LookingUpBarcode ->
                                                    stringResource(R.string.entry_analysis_phase_looking_up_barcode)
                                                EntryAnalysisPhase.CallingAi ->
                                                    stringResource(R.string.entry_analysis_phase_calling_ai)
                                                EntryAnalysisPhase.Parsing ->
                                                    stringResource(R.string.entry_analysis_phase_parsing)
                                                else -> stringResource(R.string.edit_reprocessing)
                                            },
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            if (!isReprocessing && changedFields.isNotEmpty()) {
                                SheetPillCard {
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            stringResource(R.string.edit_reprocess_diff_title),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        changedFields.forEach { row ->
                                            Text(
                                                stringResource(
                                                    R.string.edit_reprocess_diff_row,
                                                    row.label,
                                                    row.before,
                                                    row.after,
                                                ),
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                        Text(
                                            stringResource(R.string.edit_reprocess_review_hint),
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            errorText?.let {
                                Text(it, color = Color.Red, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            } else {
                // Master AI switch off (Codeberg #20): no Ask-AI-to-correct section.
                // The stored note stays editable as a plain field so notes on
                // logged entries remain visible/editable without any AI.
                item { SheetSectionHeader(stringResource(R.string.edit_note_section)) }
                item {
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        placeholder = {
                            Text(
                                stringResource(R.string.edit_note_placeholder),
                                color = MaterialTheme.colorScheme.outline
                            )
                        },
                        // Fixed radius: percent=50 corners scale with the box and clip once the note grows (FoodSheetPrimitives SheetPillCard precedent).
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp)
                    )
                }
            }

            // Share this meal as a fudai://add-meal link (issue #107)
            item { SheetSectionHeader(stringResource(R.string.section_share)) }
            item {
                SheetPillCard {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { MealShare.share(context, listOf(currentBaseEntry)) }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Share,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.share_meal), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        }  // WithoutOverscroll
                if (isReprocessing) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .pointerInput(Unit) {
                                detectTapGestures { /* Consume touches while reprocessing */ }
                            }
                    )
                }
            }

            SheetStickyPrimaryBar(
                primaryLabel = when {
                    isReprocessing -> stringResource(R.string.edit_reprocessing)
                    else -> stringResource(R.string.action_save)
                },
                primaryEnabled = !isReprocessing,
                onPrimary = {
                    if (!isReprocessing) {
                        onSave(buildUpdated(), applyTimeToMeal && timeChanged)
                    }
                },
                textActionLabel = if (entry.planned && onLogNow != null && !isReprocessing) {
                    stringResource(R.string.entry_log_now)
                } else {
                    null
                },
                onTextAction = if (entry.planned && onLogNow != null) {
                    {
                        onLogNow(buildUpdated().copy(planned = true))
                    }
                } else {
                    null
                },
                secondaryLabel = if (offerCorrection && !isReprocessing) {
                    stringResource(R.string.edit_reprocess)
                } else {
                    null
                },
                onSecondary = { reprocess() },
            )
        }
    }

    if (showDatePicker) {
        if (useSystemDateTimePickers) {
            val ctx = LocalContext.current
            LaunchedEffect(Unit) {
                val theme = if (isDark) {
                    android.R.style.Theme_DeviceDefault_Dialog
                } else {
                    android.R.style.Theme_DeviceDefault_Light_Dialog
                }
                DatePickerDialog(
                    ctx,
                    theme,
                    { _, y, m, d ->
                        loggedDate = LocalDate.of(y, m + 1, d)
                        showDatePicker = false
                    },
                    loggedDate.year,
                    loggedDate.monthValue - 1,
                    loggedDate.dayOfMonth,
                ).apply {
                    datePicker.maxDate = maxOf(maxDiaryNavDate(LocalDate.now()), loggedDate)
                        .atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    setOnCancelListener { showDatePicker = false }
                    setOnDismissListener { showDatePicker = false }
                    show()
                }
            }

        } else {

            val maxDate = maxDiaryNavDate(LocalDate.now())
            var pickedDate by remember(loggedDate) { mutableStateOf(loggedDate) }
            var typedDateDigits by remember { mutableStateOf<String?>(null) }
            ChompassDialog(onDismissRequest = { showDatePicker = false }) {
                Text(stringResource(R.string.label_date), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                DateWheelPicker(
                    selected = pickedDate,
                    onSelect = { pickedDate = it },
                    minYear = LocalDate.now().year - 10,
                    maxYear = maxDate.year,
                    onTypedDraftChange = { typedDateDigits = it },
                    modifier = Modifier.fillMaxWidth()
                )
                ChompassDialogActions(
                    primaryText = stringResource(R.string.action_done),
                    onPrimary = {
                        loggedDate = (parseTypedDate(typedDateDigits, LocalDate.now().year - 10, maxDate.year) ?: pickedDate)
                            .coerceAtMost(maxDate)
                        showDatePicker = false
                    },
                    dismissText = stringResource(R.string.action_cancel),
                    onDismiss = { showDatePicker = false }
                )
            }
        }
    }

    if (showTimePicker) {
        FoodLogTimePicker(
            initialTime = loggedTime,
            useSystem = useSystemDateTimePickers,
            onConfirm = {
                loggedTime = it
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false },
        )
    }

    if (showIconPicker) {
        EditFoodIconDialog(
            hasPhoto = editableImageFilename != null,
            errorMessage = iconPickError,
            onPickEmoji = { emoji ->
                editableEmoji = emoji
                iconPickError = null
                showIconPicker = false
            },
            onSetPhoto = {
                showIconPicker = false
                photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onRemovePhoto = {
                editableImageFilename = null
                iconPickError = null
            },
            onDismiss = { showIconPicker = false },
        )
    }
}

/**
 * Which Ask-AI action the edit sheet's segmented pills run (WP2 fill-missing):
 * FILL asks the AI only for the entry's empty values; REANALYZE is the full
 * re-read (note + photo); RECALCULATE re-estimates over the current fields /
 * edited ingredient mix.
 */
internal enum class AiActionMode { FILL, REANALYZE, RECALCULATE }

/**
 * Whether the edit sheet offers "Correct with AI" beside Save: the note was
 * edited and AI features are on. With the master switch off (Codeberg #20) the
 * note is a plain stored field, so the AI path is unreachable from this sheet.
 */
internal fun shouldOfferReprocess(
    aiFeaturesEnabled: Boolean,
    noteText: String,
    savedNote: String?,
): Boolean = aiFeaturesEnabled && noteText.trim() != (savedNote ?: "")

@Composable
internal fun FoodLogTimePicker(
    initialTime: LocalTime,
    useSystem: Boolean,
    onConfirm: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    if (useSystem) {
        // The Activity context is required for the dialog window token; a
        // createConfigurationContext wrapper has no token and crashes (BadTokenException).
        val ctx = LocalContext.current
        val dark = isDarkTheme()
        LaunchedEffect(Unit) {
            val theme = if (dark) {
                android.R.style.Theme_DeviceDefault_Dialog
            } else {
                android.R.style.Theme_DeviceDefault_Light_Dialog
            }
            TimePickerDialog(
                ctx,
                theme,
                { _, h, min -> onConfirm(LocalTime.of(h, min)) },
                initialTime.hour,
                initialTime.minute,
                DateFormat.is24HourFormat(ctx),
            ).apply {
                setOnCancelListener { onDismiss() }
                show()
            }
        }
    } else {
        EditFoodTimeDialog(
            initialTime = initialTime,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun EditFoodTimeDialog(
    initialTime: LocalTime,
    onConfirm: (LocalTime) -> Unit,
    onDismiss: () -> Unit
) {
    var picked by remember(initialTime) { mutableStateOf(initialTime) }
    var typedDigits by remember { mutableStateOf<String?>(null) }
    ChompassDialog(onDismissRequest = onDismiss) {
        Text(stringResource(R.string.label_time), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        ClockTimeWheelPicker(
            time = picked,
            onChange = { picked = it },
            onTypedDraftChange = { typedDigits = it },
            modifier = Modifier.fillMaxWidth(),
        )
        ChompassDialogActions(
            primaryText = stringResource(R.string.action_done),
            onPrimary = {
                val digits = typedDigits?.filter { it.isDigit() }
                val time = if (digits != null && digits.length == 4) {
                    parseClockDigits(digits) ?: picked
                } else {
                    picked
                }
                onConfirm(time)
            },
            dismissText = stringResource(R.string.action_cancel),
            onDismiss = onDismiss
        )
    }
}

/**
 * Pickable food emojis for the entry icon. Single-codepoint so they render
 * uniformly across platforms. The dialog shows only glyphs the device can
 * draw; see [foodEntryEmojisSupported].
 */
internal val FOOD_ENTRY_EMOJIS: List<String> = listOf(
    "🍽", "🍎", "🍏", "🍐", "🍊", "🍋",
    "🍌", "🍉", "🍇", "🍓", "🍒", "🍑",
    "🥭", "🍍", "🥝", "🍈", "🥥", "🫐",
    "🍅", "🥑", "🥦", "🥬", "🥒", "🥕",
    "🌽", "🥔", "🍠", "🧄", "🧅", "🍆",
    "🫑", "🫒", "🍄", "🥜", "🫘", "🫛",
    "🫚", "🧀", "🧈", "🍞", "🥐", "🥖",
    "🥨", "🥯", "🫓", "🥞", "🧇", "🥣",
    "🍳", "🥚", "🥓", "🍗", "🍖", "🥩",
    "🍔", "🍟", "🍕", "🌭", "🥪", "🌮",
    "🌯", "🥙", "🧆", "🫔", "🥗", "🍜",
    "🍝", "🍲", "🥘", "🫕", "🍛", "🍱",
    "🍙", "🍚", "🍣", "🍤", "🥟", "🐟",
    "🦐", "🦀", "🦞", "🦪", "🍦", "🍪",
    "🍩", "🍫", "🍰", "🧁", "🥧", "🍿",
    "🍯", "🥛", "☕", "🍵", "🫖", "🧋",
    "🧃", "🥤", "🍺", "🍷", "🥃", "🍶",
)

/**
 * Device-supported subset of [FOOD_ENTRY_EMOJIS]. If [hasGlyph] rejects most
 * of the catalog (broken paint / missing emoji fallback), return the full
 * list rather than an empty grid.
 */
internal fun foodEntryEmojisSupported(hasGlyph: (String) -> Boolean): List<String> {
    val supported = FOOD_ENTRY_EMOJIS.filter(hasGlyph)
    return if (supported.size >= FOOD_ENTRY_EMOJIS.size / 2) supported else FOOD_ENTRY_EMOJIS
}

/** Hero shown at the top of the edit sheet; tap to change the emoji / photo.
 *  Pass [onRemovePhoto] to render a direct × on the photo (#220) — it only
 *  clears the pending edit state; Save persists, Cancel keeps the photo. */
@Composable
internal fun EditFoodEntryHero(
    emoji: String?,
    imageFilename: String?,
    onClick: () -> Unit,
    enabled: Boolean = true,
    packShot: Boolean = false,
    onRemovePhoto: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    // Safe-cast so previews (no ChompassApp application) render the emoji fallback.
    val container = (ctx.applicationContext as? app.chompass.ChompassApp)?.container
    val bitmap = if (container != null) {
        rememberFoodImage(imageFilename, container.imageStore)
    } else {
        null
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Box {
                androidx.compose.foundation.Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = if (packShot) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier
                        .then(
                            if (packShot) Modifier.fillMaxWidth().height(160.dp)
                            else Modifier.size(96.dp),
                        )
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                )
                // #220: analysis-queue-style direct remove; pending state only.
                if (onRemovePhoto != null) {
                    IconButton(
                        onClick = onRemovePhoto,
                        enabled = enabled,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(28.dp)
                            .background(Color.Black.copy(alpha = PhotoRemoveBadgeScrimAlpha), CircleShape),
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_remove),
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        } else {
            Text(emoji ?: "🍽", fontSize = 40.sp)
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun EditFoodIconDialog(
    hasPhoto: Boolean,
    errorMessage: String? = null,
    onPickEmoji: (String) -> Unit,
    onSetPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onDismiss: () -> Unit,
) {
    ChompassDialog(onDismissRequest = onDismiss) {
        Text(stringResource(R.string.edit_icon_picker_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Column(
            Modifier
                .heightIn(max = 240.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val emojis = remember {
                val paint = TextPaint().apply { typeface = Typeface.DEFAULT }
                foodEntryEmojisSupported(paint::hasGlyph)
            }
            emojis.chunked(6).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    row.forEach { emoji ->
                        Text(
                            emoji,
                            fontSize = 24.sp,
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onPickEmoji(emoji) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ChompassPrimaryButton(
                text = stringResource(R.string.edit_icon_set_photo),
                onClick = onSetPhoto,
                modifier = Modifier.weight(1f),
                height = 44.dp,
            )
            if (hasPhoto) {
                ChompassPrimaryButton(
                    text = stringResource(R.string.edit_icon_remove_photo),
                    onClick = onRemovePhoto,
                    modifier = Modifier.weight(1f),
                    height = 44.dp,
                )
            }
        }
        errorMessage?.let {
            Text(it, color = Color.Red, fontSize = 13.sp)
        }
        ChompassDialogActions(
            primaryText = stringResource(R.string.action_done),
            onPrimary = onDismiss,
            dismissText = stringResource(R.string.action_cancel),
            onDismiss = onDismiss,
        )
    }
}

internal data class ReprocessDiffLabels(
    val name: String,
    val calories: String,
    val protein: String,
    val carbs: String,
    val fat: String,
    val serving: String,
)

internal data class ReprocessDiffRow(
    val label: String,
    val before: String,
    val after: String,
)

internal fun buildReprocessDiff(
    before: FoodEntry,
    after: FoodEntry,
    labels: ReprocessDiffLabels,
    kcalUnit: String,
    gUnit: String,
    kcalToDisplay: (Int) -> Int = { it },
): List<ReprocessDiffRow> {
    val rows = mutableListOf<ReprocessDiffRow>()
    fun add(label: String, a: String, b: String) {
        if (a != b) rows += ReprocessDiffRow(label, a, b)
    }
    fun macro(v: Double) = "${MacroValueFormatter.string(v)}$gUnit"
    add(labels.name, before.name, after.name)
    add(labels.calories, "${LocaleFormat.integer(kcalToDisplay(before.calories))} $kcalUnit", "${LocaleFormat.integer(kcalToDisplay(after.calories))} $kcalUnit")
    add(labels.protein, macro(before.protein), macro(after.protein))
    add(labels.carbs, macro(before.carbs), macro(after.carbs))
    add(labels.fat, macro(before.fat), macro(after.fat))
    val beforeG = before.servingSizeGrams?.let { "${LocaleFormat.integer(it.toInt())} $gUnit" } ?: "—"
    val afterG = after.servingSizeGrams?.let { "${LocaleFormat.integer(it.toInt())} $gUnit" } ?: "—"
    add(labels.serving, beforeG, afterG)
    return rows
}

/**
 * Recalculate diff add-on: micro rows [buildReprocessDiff] cannot see (it
 * covers name/kcal/macros/serving only). Every changed field renders
 * before → after like the diary — the em dash for absent, one-decimal +
 * unit otherwise. Rows appear only for values that actually changed.
 */
internal fun buildMicroChangeDiff(
    before: FoodEntry,
    after: FoodEntry,
    labelFor: (MicronutrientField) -> String,
    unitFor: (MicronutrientField) -> String,
): List<ReprocessDiffRow> {
    val beforeMicros = MicronutrientValues.from(before)
    val afterMicros = MicronutrientValues.from(after)
    val rows = mutableListOf<ReprocessDiffRow>()
    for (field in MicronutrientField.entries) {
        val b = beforeMicros[field]
        val a = afterMicros[field]
        if (b != a) {
            fun fmt(v: Double?) = v?.let { "${MacroValueFormatter.string(it)} ${unitFor(field)}" } ?: "—"
            rows += ReprocessDiffRow(labelFor(field), fmt(b), fmt(a))
        }
    }
    return rows
}
