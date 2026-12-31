package app.chompass.ui.home

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import app.chompass.ui.theme.AppMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.R
import app.chompass.models.CurrentMealCatalog
import app.chompass.models.EnergyFormat
import app.chompass.models.LabelEntry
import app.chompass.models.LocaleFormat
import app.chompass.models.MacroValueFormatter
import app.chompass.models.MealType
import app.chompass.models.MicronutrientField
import app.chompass.models.MicronutrientValues
import app.chompass.models.ServingUnitHeuristics
import app.chompass.models.ServingUnitOption
import app.chompass.ui.theme.AppColors
import app.chompass.services.ai.FoodAnalysis
import app.chompass.services.ai.PartialFoodAnalysis
import app.chompass.ui.components.ChompassDialog
import app.chompass.ui.components.ChompassDialogActions
import app.chompass.ui.components.ChompassPrimaryButton
import app.chompass.ui.components.ChompassSegmentedTabs
import app.chompass.ui.components.ChompassSurface
import app.chompass.ui.components.ChompassTextField
import app.chompass.ui.components.MagnitudeDrafts
import app.chompass.ui.components.rememberDecodedBitmap
import app.chompass.ui.components.ExpandableMacroPicker
import app.chompass.ui.components.ExpandableDecimalMacroPicker
import app.chompass.ui.components.energyText
import app.chompass.ui.components.energyUnitLabel
import app.chompass.ui.navigation.LocalEnergyUnit
import app.chompass.ui.util.clockTimePattern
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

// ── Dialogs (unchanged styling polish) ──────────────────────────────

@Composable
internal fun EntryAnalysisOverlay(
    phase: EntryAnalysisPhase,
    preview: FoodAnalysis? = null,
    partial: PartialFoodAnalysis? = null,
    imageBytes: ByteArray? = null,
) {
    val bitmap = rememberDecodedBitmap(imageBytes)
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
        ) {
            if (bitmap != null) {
                androidx.compose.foundation.Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier
                        .size(220.dp)
                        .clip(MaterialTheme.shapes.large)
                )
            } else {
                Icon(
                    Icons.Filled.ImageSearch,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(64.dp)
                )
            }

            EntryAnalysisStepRow(currentPhase = phase)

            val phaseLabel = entryAnalysisPhaseLabel(phase, fillingFields = partial?.hasAnyField == true)
            Text(
                text = phaseLabel,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )

            when {
                partial != null && partial.hasAnyField -> {
                    ProgressiveAnalysisCard(partial = partial)
                }
                preview != null -> {
                    AnalysisPreviewCard(analysis = preview)
                }
                else -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 4.dp,
                            modifier = Modifier.size(40.dp)
                        )
                        if (phase == EntryAnalysisPhase.CallingAi) {
                            Text(
                                stringResource(R.string.entry_analysis_waiting_response),
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EntryAnalysisStepRow(currentPhase: EntryAnalysisPhase) {
    val phases = phasesForOverlay(currentPhase)
    val currentIndex = phases.indexOf(currentPhase).coerceAtLeast(0)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        phases.forEachIndexed { index, step ->
            val done = index < currentIndex
            val active = index == currentIndex
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            done -> MaterialTheme.colorScheme.primary
                            active -> MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (done) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                } else if (active) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            if (index < phases.lastIndex) {
                Box(
                    Modifier
                        .size(width = 12.dp, height = 2.dp)
                        .background(
                            if (index < currentIndex) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                        )
                )
            }
        }
    }
}

@Composable
internal fun entryAnalysisPhaseLabel(
    phase: EntryAnalysisPhase,
    fillingFields: Boolean = false,
): String = when (phase) {
    EntryAnalysisPhase.Preparing -> stringResource(R.string.entry_analysis_phase_preparing)
    EntryAnalysisPhase.LookingUpBarcode -> stringResource(R.string.entry_analysis_phase_looking_up_barcode)
    EntryAnalysisPhase.CallingAi -> {
        if (fillingFields) {
            stringResource(R.string.entry_analysis_phase_filling_fields)
        } else {
            stringResource(R.string.entry_analysis_phase_calling_ai)
        }
    }
    EntryAnalysisPhase.Parsing -> stringResource(R.string.entry_analysis_phase_parsing)
    EntryAnalysisPhase.Recognizing -> stringResource(R.string.entry_analysis_phase_recognizing)
    EntryAnalysisPhase.SearchingHistory -> stringResource(R.string.entry_analysis_phase_searching_history)
    EntryAnalysisPhase.SearchingUsda -> stringResource(R.string.entry_analysis_phase_searching_usda)
    EntryAnalysisPhase.Resolving -> stringResource(R.string.entry_analysis_phase_resolving)
}

private fun phasesForOverlay(current: EntryAnalysisPhase): List<EntryAnalysisPhase> =
    when (current) {
        EntryAnalysisPhase.Recognizing,
        EntryAnalysisPhase.SearchingHistory,
        EntryAnalysisPhase.SearchingUsda,
        EntryAnalysisPhase.Resolving -> listOf(
            EntryAnalysisPhase.Recognizing,
            EntryAnalysisPhase.SearchingHistory,
            EntryAnalysisPhase.SearchingUsda,
            EntryAnalysisPhase.Resolving,
        )
        else -> listOf(
            EntryAnalysisPhase.Preparing,
            EntryAnalysisPhase.LookingUpBarcode,
            EntryAnalysisPhase.CallingAi,
            EntryAnalysisPhase.Parsing,
        )
    }

@Composable
internal fun ProgressiveAnalysisCard(
    partial: PartialFoodAnalysis,
    animate: Boolean = true,
) {
    ChompassSurface(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val nameFilled = partial.name != null
            val nameAlpha by animateFloatAsState(
                targetValue = if (nameFilled) 1f else 0.7f,
                animationSpec = spring(stiffness = if (animate) Spring.StiffnessMediumLow else Spring.StiffnessHigh),
                label = "nameAlpha",
            )
            Text(
                text = "${partial.emoji ?: "🍽"}  ${partial.name ?: "····"}",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.graphicsLayer { alpha = nameAlpha },
            )
            ProgressiveNutritionRow(
                label = stringResource(R.string.nutrition_label_calories),
                displayValue = partial.calories?.let { LocaleFormat.integer(EnergyFormat.quantity(it, LocalEnergyUnit.current)) },
                unit = energyUnitLabel(),
                accentColor = MaterialTheme.colorScheme.primary,
                animate = animate,
            )
            ProgressiveNutritionRow(
                label = stringResource(R.string.nutrition_label_protein),
                displayValue = partial.protein?.let { MacroValueFormatter.string(it) },
                unit = stringResource(R.string.unit_g),
                accentColor = AppColors.Protein,
                animate = animate,
            )
            ProgressiveNutritionRow(
                label = stringResource(R.string.nutrition_label_carbs),
                displayValue = partial.carbs?.let { MacroValueFormatter.string(it) },
                unit = stringResource(R.string.unit_g),
                accentColor = AppColors.Carbs,
                animate = animate,
            )
            ProgressiveNutritionRow(
                label = stringResource(R.string.nutrition_label_fat),
                displayValue = partial.fat?.let { MacroValueFormatter.string(it) },
                unit = stringResource(R.string.unit_g),
                accentColor = AppColors.Fat,
                animate = animate,
            )
            Text(
                partial.servingSizeGrams?.let {
                    stringResource(R.string.home_serving_format, it.toInt())
                } ?: stringResource(R.string.entry_analysis_field_pending),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(
                    alpha = if (partial.servingSizeGrams != null) 0.55f else 0.4f
                ),
            )
            if (partial.micronutrientCount > 0) {
                Text(
                    stringResource(R.string.entry_analysis_micros_found, partial.micronutrientCount),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (partial.hasUnitOptions) {
                Text(
                    stringResource(R.string.entry_analysis_units_found),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (partial.streaming) {
                Text(
                    stringResource(R.string.entry_analysis_streaming_hint),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

@Composable
private fun ProgressiveNutritionRow(
    label: String,
    displayValue: String?,
    unit: String,
    accentColor: Color,
    animate: Boolean,
) {
    val filled = displayValue != null
    val rowAlpha by animateFloatAsState(
        targetValue = if (filled) 1f else 0.7f,
        animationSpec = spring(stiffness = if (animate) Spring.StiffnessMediumLow else Spring.StiffnessHigh),
        label = "nutritionRowAlpha-$label",
    )
    val pendingWash = accentColor.copy(alpha = 0.08f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (!filled) {
                    Modifier
                        .clip(MaterialTheme.shapes.small)
                        .background(pendingWash)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                } else {
                    Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                },
            )
            .graphicsLayer { alpha = rowAlpha },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = accentColor,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = displayValue ?: "···",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (filled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = unit,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(36.dp),
        )
    }
}

@Composable
internal fun AnalysisPreviewCard(analysis: FoodAnalysis) {
    ProgressiveAnalysisCard(
        partial = PartialFoodAnalysis.fromComplete(analysis, streaming = false),
        animate = true,
    )
}

@Composable
internal fun AnalyzingOverlay(imageBytes: ByteArray? = null) {
    // Verbatim port of ios/calorietracker/Views/AnalyzingView.swift:
    //   VStack { (image | text.magnifyingglass) → ProgressView(.large) → "Analyzing your food..." }
    //   filling the screen, opaque background, calorie-pink accents.
    val bitmap = rememberDecodedBitmap(imageBytes)
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            if (bitmap != null) {
                androidx.compose.foundation.Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier
                        .size(250.dp)
                        .clip(MaterialTheme.shapes.large)
                )
            } else {
                Icon(
                    Icons.Filled.ImageSearch,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(64.dp)
                )
            }
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 4.dp,
                modifier = Modifier.size(40.dp)
            )
            // iOS uses two different copies depending on the input mode — photo flows
            // say "Analyzing your food..." while text/voice flows say
            // "Looking up nutrition..." (see ContentView.swift cases .analyzing /
            // .analyzingText). pendingImageBytes is the discriminator.
            Text(
                if (bitmap != null) stringResource(R.string.home_analyzing_food) else stringResource(R.string.home_looking_up_nutrition),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
internal fun CameraPairTransitionOverlay() {
    var entered by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.86f,
        animationSpec = AppMotion.spatialSpring(),
        label = "cameraPairTransitionScale"
    )

    LaunchedEffect(Unit) {
        entered = true
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center
    ) {
        ChompassSurface(
            modifier = Modifier
                .width(250.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            cornerRadius = 28.dp,
            padding = 22.dp,
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.AddAPhoto,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    stringResource(R.string.home_first_photo_saved),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    stringResource(R.string.home_take_second_shot),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun AnalysisResultDialog(
    analysis: app.chompass.services.ai.FoodAnalysis,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    ChompassDialog(onDismissRequest = onDismiss) {
        AnalysisPreviewCard(analysis = analysis)
        ChompassDialogActions(
            primaryText = stringResource(R.string.action_save),
            onPrimary = onSave,
            dismissText = stringResource(R.string.action_discard),
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun ManualEntryDialog(
    isSaving: Boolean = false,
    initialMealType: String = MealType.currentMealId,
    initialTime: LocalTime = LocalTime.now(),
    useSystemDateTimePickers: Boolean = false,
    mealTimesEnabled: Boolean = true,
    planningMode: Boolean = false,
    /** Scanned code the caller stores with the food; shown so the user knows. */
    barcode: String? = null,
    /**
     * Counts the openings of a host that keeps an unfinished entry. A kept entry
     * takes the current time and meal again, unless the user picked them.
     */
    opening: Int = 0,
    /** Cancel, as opposed to Back or a tap outside: the host drops the entry. */
    onCancel: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        calories: Int,
        protein: Double,
        carbs: Double,
        fat: Double,
        micronutrients: MicronutrientValues,
        mealType: String,
        servingSizeGrams: Double,
        servingUnitOptions: List<ServingUnitOption>,
        selectedServingUnit: String?,
        selectedServingQuantity: Double?,
        logTime: LocalTime,
        mealPrep: Boolean,
    ) -> Unit
) {
    // Upstream #190: drafts are rememberSaveable so rotation keeps typed input
    // and the serving selection; servingUnitOptions rides the Serializable
    // ServingUnitOption list, MicronutrientValues is Serializable too.
    var name by rememberSaveable { mutableStateOf("") }
    var calories by rememberSaveable { mutableStateOf(0) }
    var protein by rememberSaveable { mutableStateOf(0.0) }
    var carbs by rememberSaveable { mutableStateOf(0.0) }
    var fat by rememberSaveable { mutableStateOf(0.0) }
    var micros by rememberSaveable { mutableStateOf(MicronutrientValues()) }
    // The text as typed: rebuilt from the number, "2." turned into "2" and "2.5" into 25.
    var fiberText by rememberSaveable { mutableStateOf("") }
    var mealType by rememberSaveable {
        mutableStateOf(
            initialMealType.ifBlank {
                if (mealTimesEnabled) MealType.currentMealId else MealType.OTHER.id
            },
        )
    }
    var mealMenuExpanded by remember { mutableStateOf(false) }
    // Time-of-day for the entry: defaults to the caller's effective log time;
    // confirming the picker re-slots the meal when the user has not picked one
    // manually (same rule as FoodResultSheet).
    var logTime by rememberSaveable { mutableStateOf(initialTime) }
    var mealPrep by rememberSaveable { mutableStateOf(false) }
    var mealTypeTouched by rememberSaveable { mutableStateOf(false) }
    var logTimeTouched by rememberSaveable { mutableStateOf(false) }
    var seenOpening by rememberSaveable { mutableStateOf(opening) }
    LaunchedEffect(opening) {
        if (seenOpening != opening) {
            seenOpening = opening
            if (!logTimeTouched) {
                logTime = initialTime
                if (!mealTypeTouched && initialMealType.isNotBlank()) mealType = initialMealType
            }
        }
    }
    var showTimePicker by remember { mutableStateOf(false) }
    val pickerContext = LocalContext.current
    val timeFormatter = remember(pickerContext) {
        DateTimeFormatter.ofPattern(clockTimePattern(pickerContext), Locale.getDefault())
    }

    // Serving: unit options suggested from the entered name (same heuristics as
    // the AI paths) + a quantity field. Macros stay “what I ate” — the serving
    // info is stamped on the entry so the edit sheet later shows the right
    // quantity/grams and any subsequent quantity change scales from the logged
    // base serving (app-wide convention: stored macros == the logged serving).
    var servingQuantityText by rememberSaveable { mutableStateOf(if (barcode != null) "100" else "1") }
    var servingUnitOptions by rememberSaveable { mutableStateOf(emptyList<ServingUnitOption>()) }
    var selectedServingUnitId by rememberSaveable { mutableStateOf(ServingUnitOption.grams.id) }
    var servingMenuExpanded by remember { mutableStateOf(false) }
    var moreNutritionExpanded by remember { mutableStateOf(false) }
    var servingCustomized by rememberSaveable { mutableStateOf(false) }

    // #236: values typed as on the label. A scanned product comes with its label at hand.
    var per100g by rememberSaveable { mutableStateOf(barcode != null) }
    var servingWeightText by rememberSaveable { mutableStateOf("") }
    var packageWeightText by rememberSaveable { mutableStateOf("") }
    // True while the "100" was filled in here and not chosen by the user.
    var amountPrefilled by rememberSaveable { mutableStateOf(barcode != null) }
    // Read from state on every call: Save commits a typed draft first and needs the result.
    fun unitOptions(): List<ServingUnitOption> = LabelEntry.withWeights(
        servingUnitOptions,
        ServingUnitOption.parseQuantity(servingWeightText),
        ServingUnitOption.parseQuantity(packageWeightText),
    )
    fun unitOption() = ServingUnitOption.optionMatching(selectedServingUnitId, unitOptions())
    fun quantity(): Double? = ServingUnitOption.parseQuantity(servingQuantityText)?.takeIf { it > 0 }
    fun grams(): Double = quantity()?.let { it * unitOption().gramsPerUnit } ?: 0.0

    // Unit and amount that a change below took away, until the user sets either one.
    var droppedServing by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) }

    /**
     * Runs [change]; when it removes the selected unit, the amount stays as grams.
     * Clearing a weight to type a new one removes its unit only for a moment, so
     * the unit comes back selected with the next digit.
     */
    fun changeUnits(change: () -> Unit) {
        val gramsBefore = grams()
        change()
        val dropped = droppedServing
        if (selectedServingUnitId != unitOption().id) {
            droppedServing = selectedServingUnitId to servingQuantityText
            selectedServingUnitId = ServingUnitOption.grams.id
            servingQuantityText = ServingUnitOption.formatQuantity(gramsBefore)
        } else if (dropped != null && unitOptions().any { it.id == dropped.first }) {
            selectedServingUnitId = dropped.first
            servingQuantityText = dropped.second
            droppedServing = null
        }
    }

    fun selectPer100g(on: Boolean) {
        per100g = on
        droppedServing = null
        // The untouched "1" would mean one gram.
        if (on && unitOption().isGramUnit && servingQuantityText.trim() == "1") {
            servingQuantityText = "100"
            amountPrefilled = true
        } else if (!on && amountPrefilled && servingWeightText.isBlank() && packageWeightText.isBlank()) {
            // Nobody chose the 100 g, so it must not be logged as the amount eaten.
            servingQuantityText = "1"
            amountPrefilled = false
            servingUnitOptions.firstOrNull()?.let { selectedServingUnitId = it.id }
        }
    }

    val suggestServingUnit: (String) -> Unit = { foodName ->
        // A pencil-customized serving (name/weight) wins over heuristics: name
        // changes no longer override the user's choice.
        if (!servingCustomized) {
            val rule = ServingUnitHeuristics.matchingRule(foodName)
            if (rule != null) {
                val suggested = ServingUnitOption(unit = rule.unit, gramsPerUnit = rule.defaultGramsPerUnit)
                if (servingUnitOptions.none { it.id == suggested.id }) {
                    if (per100g) {
                        // Offered only: selecting it would turn 100 g into 100 slices.
                        changeUnits { servingUnitOptions = listOf(suggested) }
                    } else {
                        servingUnitOptions = listOf(suggested)
                        selectedServingUnitId = suggested.id
                    }
                }
            } else if (servingUnitOptions.isNotEmpty() && per100g) {
                changeUnits { servingUnitOptions = emptyList() }
            } else if (servingUnitOptions.isNotEmpty()) {
                // Name no longer matches any rule -> back to plain grams.
                servingUnitOptions = emptyList()
                selectedServingUnitId = ServingUnitOption.grams.id
            }
        }
    }
    val servingGrams = grams()
    // Stamp serving info only when the user engaged with it (unit suggestion
    // or a non-default quantity) — untouched manual entries keep today's shape.
    fun servingEngaged() = per100g || unitOptions().isNotEmpty() || servingQuantityText.trim() != "1"

    val canSave = name.isNotBlank() && calories > 0 && !isSaving && (!per100g || servingGrams > 0)

    ChompassDialog(
        onDismissRequest = onDismiss,
        // #159: with the keyboard open the fields sat under the IME. Same fix
        // as the scale-metrics dialog (device pass 2026-10-29): stop
        // decor-fitting so imePadding sees the inset, and lift the dialog.
        modifier = Modifier.imePadding(),
        decorFitsSystemWindows = false,
        scrollable = true,
    ) {
                Text(stringResource(R.string.manual_title), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                if (barcode != null) {
                    Text(
                        stringResource(R.string.barcode_saved_with_food, barcode),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                ChompassTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        suggestServingUnit(it)
                    },
                    placeholder = stringResource(R.string.manual_name_placeholder),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                // Meal Type — the canonical SheetSectionHeader + SheetPillRow
                // arrangement used by the result/edit sheets (icon + label,
                // calorie pink, anchored to the right cluster).
                SheetSectionHeader(stringResource(R.string.sheet_meal))
                SheetPillRow(onClick = { mealMenuExpanded = true }) {
                    Text(stringResource(R.string.sheet_meal_type), fontSize = 16.sp, modifier = Modifier.weight(1f))
                    // Wrap only the right cluster in a Box so the DropdownMenu
                    // anchors on the right side of the row (under the value),
                    // not at the row's left edge.
                    Box {
                        Row(verticalAlignment = Alignment.CenterVertically) {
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
                                        mealTypeTouched = true
                                        mealMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Time — clock-time chooser for this entry. The target date
                // stays the selected Home day; only the clock moves.
                SheetPillRow(onClick = { showTimePicker = true }) {
                    Text(stringResource(R.string.label_time), fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text(
                        logTime.format(timeFormatter),
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (planningMode) {
                    MealPrepToggleRow(checked = mealPrep, onCheckedChange = { mealPrep = it })
                }

                ChompassSegmentedTabs(
                    options = listOf(false, true),
                    selected = per100g,
                    onSelect = { selectPer100g(it) },
                    label = { stringResource(if (it) R.string.manual_values_per_100g else R.string.manual_values_amount) },
                )

                // Expandable macro pickers — tap to open wheel
                var caloriesExpanded by remember { mutableStateOf(false) }
                var proteinExpanded by remember { mutableStateOf(false) }
                var carbsExpanded by remember { mutableStateOf(false) }
                var fatExpanded by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val unit = LocalEnergyUnit.current
                    ExpandableMacroPicker(
                        label = stringResource(R.string.manual_calories),
                        value = EnergyFormat.quantity(calories, unit),
                        onValueChange = { calories = EnergyFormat.toKcal(it, unit) },
                        min = EnergyFormat.quantity(0, unit),
                        max = EnergyFormat.quantity(5000, unit),
                        step = EnergyFormat.wheelStep(2, unit),
                        unit = energyUnitLabel(),
                        accentColor = MaterialTheme.colorScheme.primary,
                        expanded = caloriesExpanded,
                        onExpandChange = { caloriesExpanded = it }
                    )
                    ExpandableDecimalMacroPicker(
                        label = stringResource(R.string.manual_protein),
                        value = protein,
                        onValueChange = { protein = it },
                        min = 0.0,
                        max = 999.9,
                        step = 0.1,
                        unit = stringResource(R.string.unit_g),
                        accentColor = AppColors.Protein,
                        expanded = proteinExpanded,
                        onExpandChange = { proteinExpanded = it }
                    )
                    ExpandableDecimalMacroPicker(
                        label = stringResource(R.string.manual_carbs),
                        value = carbs,
                        onValueChange = { carbs = it },
                        min = 0.0,
                        max = 999.9,
                        step = 0.1,
                        unit = stringResource(R.string.unit_g),
                        accentColor = AppColors.Carbs,
                        expanded = carbsExpanded,
                        onExpandChange = { carbsExpanded = it }
                    )
                    ExpandableDecimalMacroPicker(
                        label = stringResource(R.string.manual_fat),
                        value = fat,
                        onValueChange = { fat = it },
                        min = 0.0,
                        max = 999.9,
                        step = 0.1,
                        unit = stringResource(R.string.unit_g),
                        accentColor = AppColors.Fat,
                        expanded = fatExpanded,
                        onExpandChange = { fatExpanded = it }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField(
                        stringResource(R.string.manual_fiber),
                        fiberText,
                        {
                            fiberText = filterDecimalInput(it)
                            micros = micros.with(MicronutrientField.FIBER, parseDecimalValue(fiberText))
                        },
                        Modifier.weight(1f), decimal = true, accentColor = AppColors.Fiber,
                    )
                }

                // "More Nutrition" — the same expandable micro editor the edit
                // sheet uses, kept inside its own scroll so the dialog stays
                // compact on small screens (Codeberg #17 lesson).
                SheetPillRow(onClick = { moreNutritionExpanded = !moreNutritionExpanded }) {
                    Text(stringResource(R.string.sheet_more_nutrition), fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Icon(
                        if (moreNutritionExpanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (moreNutritionExpanded) {
                    SheetPillCard {
                        MicronutrientField.MoreNutrition.forEachIndexed { idx, field ->
                            if (idx > 0) SheetHairline()
                            val value = micros[field]
                            ReviewNutritionValueRow(
                                label = stringResource(field.labelRes),
                                displayValue = value?.let { String.format("%.1f", it) } ?: "",
                                editValue = value?.let { String.format("%.1f", it) }.orEmpty(),
                                unit = stringResource(field.unitRes),
                                unlocked = true,
                                dim = true,
                                onEdit = { micros = micros.with(field, parseDecimalValue(it)) }
                            )
                        }
                    }
                }

                // Serving — quantity + unit suggested from the name (heuristics),
                // same card the result/edit sheets use (incl. +/−/×/÷ calc row).
                SheetSectionHeader(stringResource(R.string.sheet_serving))
                if (per100g) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LabelWeightField(
                            stringResource(R.string.manual_serving_weight),
                            servingWeightText,
                            { changeUnits { servingWeightText = filterDecimalInput(it) } },
                            Modifier.weight(1f),
                        )
                        LabelWeightField(
                            stringResource(R.string.manual_package_weight),
                            packageWeightText,
                            { changeUnits { packageWeightText = filterDecimalInput(it) } },
                            Modifier.weight(1f),
                        )
                    }
                }
                ServingQuantityCard(
                    quantityText = servingQuantityText,
                    onQuantityChange = {
                        servingQuantityText = it
                        amountPrefilled = false
                        droppedServing = null
                    },
                    selectedUnitId = selectedServingUnitId,
                    onSelectedUnitChange = { id ->
                        if (id != selectedServingUnitId) amountPrefilled = false
                        // From "100 g" to servings means one serving, not 100.
                        if (per100g && id != selectedServingUnitId) {
                            if (unitOption().isGramUnit) {
                                servingQuantityText = "1"
                            } else if (id == ServingUnitOption.grams.id) {
                                servingQuantityText = ServingUnitOption.formatQuantity(grams())
                            }
                        }
                        selectedServingUnitId = id
                        droppedServing = null
                    },
                    servingSizeGrams = servingGrams,
                    unitOptions = unitOptions(),
                    menuExpanded = servingMenuExpanded,
                    onMenuExpandedChange = { servingMenuExpanded = it },
                    gramUnit = stringResource(R.string.unit_g),
                    onUnitOptionsChange = { options, newId ->
                        val gramsBefore = servingGrams
                        // The weight fields own their units, so an edit here goes back into them.
                        fun weight(unit: String) = options.firstOrNull { it.id == unit }
                            ?.let { ServingUnitOption.formatQuantity(it.gramsPerUnit) }.orEmpty()
                        servingWeightText = weight(LabelEntry.SERVING)
                        packageWeightText = weight(LabelEntry.PACKAGE)
                        servingUnitOptions = options.filter { it.id != LabelEntry.SERVING && it.id != LabelEntry.PACKAGE }
                        selectedServingUnitId = newId
                        servingCustomized = true
                        amountPrefilled = false
                        droppedServing = null
                        val option = ServingUnitOption.optionMatching(newId, options)
                        val quantity = if (option.gramsPerUnit > 0) {
                            gramsBefore / option.gramsPerUnit
                        } else {
                            gramsBefore
                        }
                        servingQuantityText = ServingUnitOption.formatQuantity(quantity)
                    },
                )

                if (per100g && servingGrams > 0) {
                    Text(
                        stringResource(
                            R.string.manual_label_result,
                            energyText((calories * LabelEntry.scale(true, servingGrams)).roundToInt()),
                            ServingUnitOption.formatQuantity(servingGrams)
                                .replace('.', LocaleFormat.decimalSeparator()),
                        ),
                        // What gets logged, so it must not read as a footnote above Save.
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                ChompassPrimaryButton(
                    text = if (isSaving) {
                        stringResource(R.string.action_logging)
                    } else {
                        stringResource(R.string.action_save)
                    },
                    onClick = {
                        if (!isSaving) {
                            // Typed mode keeps the wheel draft until Done / flip-to-wheel;
                            // Save must flush it before reading host state (#63 family).
                            MagnitudeDrafts.commitAll()
                            val engaged = servingEngaged()
                            val scale = LabelEntry.scale(per100g, grams())
                            onSave(
                                name.trim(),
                                if (per100g) (calories * scale).roundToInt() else calories,
                                protein * scale,
                                carbs * scale,
                                fat * scale,
                                if (per100g) micros.scaled(scale, round1 = false) else micros,
                                mealType,
                                if (engaged) grams() else 0.0,
                                if (engaged) unitOptions() else emptyList(),
                                if (engaged) unitOption().unit else null,
                                if (engaged) quantity() else null,
                                logTime,
                                mealPrep,
                            )
                        }
                    },
                    enabled = canSave,
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = onCancel ?: onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
    }

    if (showTimePicker) {
        FoodLogTimePicker(
            initialTime = logTime,
            useSystem = useSystemDateTimePickers,
            onConfirm = { time ->
                logTime = time
                logTimeTouched = true
                showTimePicker = false
                if (mealTimesEnabled && !mealTypeTouched) {
                    mealType = CurrentMealCatalog.value.mealIdAt(time)
                }
            },
            onDismiss = { showTimePicker = false },
        )
    }
}

/** Decimal field with a label that stays visible while the value is filled in. */
@Composable
private fun LabelWeightField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        NumberField("", value, onValueChange, Modifier.fillMaxWidth().semantics { contentDescription = label }, decimal = true)
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    ChompassTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = label,
        singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = if (decimal) androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Number
        ),
        accentColor = accentColor,
        modifier = modifier
    )
}

private fun filterDecimalInput(value: String): String =
    value.filter { it.isDigit() || it == '.' || it == ',' }

@Composable
private fun MacroLine(text: String, color: Color, fontSize: androidx.compose.ui.unit.TextUnit = 16.sp) {
    Text(text, fontSize = fontSize, color = color, fontWeight = FontWeight.Medium)
}
