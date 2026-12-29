package app.chompass.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.ChompassApp
import app.chompass.R
import app.chompass.models.EnergyFormat
import app.chompass.models.FoodConstituent
import app.chompass.models.FoodEntry
import app.chompass.models.MacroValueFormatter
import app.chompass.models.MicronutrientField
import app.chompass.models.MicronutrientValues
import app.chompass.models.OptionalNutrient
import app.chompass.models.ServingUnitOption
import app.chompass.models.OptionalNutrientGoals
import app.chompass.models.hasNutrition
import app.chompass.models.seedBaseRow
import app.chompass.models.toConstituent
import app.chompass.services.ai.ConstituentReconcile
import app.chompass.ui.components.ChompassDialog
import app.chompass.ui.components.ChompassDialogActions
import app.chompass.ui.components.ChompassTextField
import app.chompass.ui.components.energyText
import app.chompass.ui.components.energyUnitLabel
import app.chompass.ui.navigation.LocalEnergyUnit
import app.chompass.ui.util.displayLocale
import app.chompass.ui.theme.MacroKind
import kotlin.math.roundToInt

/**
 * Grouped editable constituent rows for a composite meal review sheet.
 * [rows] are display-space values (already scaled to the current serving).
 */
@Composable
internal fun ConstituentsSection(
    rows: List<FoodConstituent>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onRowsChange: (List<FoodConstituent>) -> Unit,
    /** User's optional daily goals for the "(N%)" suffixes; null hides percents. */
    optionalGoals: OptionalNutrientGoals? = null,
    modifier: Modifier = Modifier,
    /**
     * The meal as shown now. A food without a breakdown turns into the first
     * row when an ingredient is added, so the ingredient adds to the totals
     * instead of replacing them.
     */
    mealForBaseRow: (() -> FoodEntry)? = null,
) {
    val container = (LocalContext.current.applicationContext as? ChompassApp)?.container
    var pickerOpen by remember { mutableStateOf(false) }

    fun add(row: FoodConstituent) {
        onRowsChange((mealForBaseRow?.let { seedBaseRow(rows, it()) } ?: rows) + row)
    }

    fun addManually() = add(
        FoodConstituent(name = "", calories = 0, protein = 0.0, carbs = 0.0, fat = 0.0, servingSizeGrams = 50.0),
    )

    if (pickerOpen && container != null) {
        IngredientPickerSheet(
            container = container,
            onPick = { food ->
                pickerOpen = false
                add(food.toConstituent())
            },
            onDismiss = { pickerOpen = false },
            onManual = {
                pickerOpen = false
                addManually()
            },
        )
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = { onExpandedChange(!expanded) }) {
            Icon(
                imageVector = if (expanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
            )
            Text(
                text = stringResource(R.string.sheet_constituents_count, rows.size),
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (!expanded) return
        rows.forEachIndexed { index, row ->
            ConstituentRowCard(
                row = row,
                optionalGoals = optionalGoals,
                onChange = { updated ->
                    onRowsChange(rows.toMutableList().also { it[index] = updated })
                },
                onRemove = {
                    onRowsChange(rows.toMutableList().also { it.removeAt(index) })
                },
            )
        }
        TextButton(
            onClick = { if (container != null) pickerOpen = true else addManually() },
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text(stringResource(R.string.sheet_constituents_add))
        }
    }
}

@Composable
private fun ConstituentRowCard(
    row: FoodConstituent,
    optionalGoals: OptionalNutrientGoals?,
    onChange: (FoodConstituent) -> Unit,
    onRemove: () -> Unit,
) {
    var unitId by remember(row) {
        mutableStateOf(ServingUnitOption.initialUnitId(row.selectedServingUnit, row.servingUnitOptions))
    }
    var quantityText by remember(row, unitId) {
        mutableStateOf(
            ServingUnitOption.initialQuantityText(
                totalGrams = row.servingSizeGrams,
                selectedUnitId = unitId,
                selectedQuantity = row.selectedServingQuantity,
                options = row.servingUnitOptions,
            ),
        )
    }
    var unitMenuExpanded by remember { mutableStateOf(false) }
    var macroEditorOpen by rememberSaveable { mutableStateOf(false) }
    val selected = ServingUnitOption.optionMatching(unitId, row.servingUnitOptions)
    // Name of the row whose unknown weight is being entered. The wheel passes
    // through 1 and 12 on its way to 120; none of those may scale the nutrition
    // of the row. Once the weight is in (typed, or the card closed), it counts.
    var weighing by remember { mutableStateOf<String?>(null) }

    fun applyQuantity(text: String) {
        quantityText = text
        val qty = ServingUnitOption.parseQuantity(text)?.takeIf { it > 0 } ?: return
        if (row.servingSizeGrams <= 0) weighing = row.name
        val known = if (weighing == row.name) row.copy(servingSizeGrams = 0.0) else row
        onChange(applyConstituentQuantity(known, qty, selected))
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val nameLabel = stringResource(R.string.sheet_name)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!row.emoji.isNullOrBlank()) {
                    Text(row.emoji!!, fontSize = 20.sp, modifier = Modifier.padding(end = 8.dp))
                }
                BasicTextField(
                    value = row.name,
                    onValueChange = { onChange(row.copy(name = it)) },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = nameLabel },
                    decorationBox = { inner ->
                        Box {
                            if (row.name.isEmpty()) {
                                Text(
                                    nameLabel,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 16.sp,
                                )
                            }
                            inner()
                        }
                    },
                )
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.sheet_constituents_remove),
                    )
                }
            }
            ServingQuantityCard(
                quantityText = quantityText,
                onQuantityChange = { applyQuantity(it) },
                onQuantityEditingDone = { weighing = null },
                onQuantityTyped = { weighing = null },
                showQuantityCalc = false,
                summaryPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                selectedUnitId = unitId,
                onSelectedUnitChange = { id ->
                    unitId = id
                    val option = ServingUnitOption.optionMatching(id, row.servingUnitOptions)
                    val qty = ServingUnitOption.quantityForGrams(row.servingSizeGrams, option)
                    quantityText = ServingUnitOption.formatQuantity(qty)
                    onChange(
                        row.copy(
                            selectedServingUnit = option.unit,
                            selectedServingQuantity = qty,
                        ),
                    )
                },
                servingSizeGrams = row.servingSizeGrams,
                unitOptions = row.servingUnitOptions,
                menuExpanded = unitMenuExpanded,
                onMenuExpandedChange = { unitMenuExpanded = it },
                gramUnit = stringResource(R.string.unit_g),
                onUnitOptionsChange = { options, newId ->
                    val gramsBefore = row.servingSizeGrams
                    val option = ServingUnitOption.optionMatching(newId, options)
                    val qty = ServingUnitOption.quantityForGrams(gramsBefore, option)
                    unitId = newId
                    quantityText = ServingUnitOption.formatQuantity(qty)
                    onChange(
                        row.copy(
                            servingUnitOptions = options,
                            selectedServingUnit = option.unit,
                            selectedServingQuantity = qty,
                        ),
                    )
                },
            )
            // Tap the macro line to edit kcal/P/C/F in place; the line itself
            // stays the read-only summary (shared with the ingredient row).
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { macroEditorOpen = true },
            ) {
                ConstituentMacroLine(row, modifier = Modifier.weight(1f))
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = stringResource(R.string.analysis_queue_edit),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
            }
            ConstituentMicrosDisclosure(row, optionalGoals)
        }
    }
    if (macroEditorOpen) {
        ConstituentMacroEditorDialog(
            row = row,
            onDismiss = { macroEditorOpen = false },
            onSave = { updated ->
                macroEditorOpen = false
                onChange(updated)
            },
        )
    }
}

/**
 * Compact kcal/P/C/F editor for one constituent row. Values are display-space
 * (the row is already scaled to the current serving), so the write-back is a
 * plain [FoodConstituent.copy] and the host's row-change path rebases totals.
 * Energy follows the user's kcal/kJ preference like every other energy field.
 */
@Composable
private fun ConstituentMacroEditorDialog(
    row: FoodConstituent,
    onDismiss: () -> Unit,
    onSave: (FoodConstituent) -> Unit,
) {
    val energyUnit = LocalEnergyUnit.current
    var caloriesText by rememberSaveable { mutableStateOf(EnergyFormat.quantity(row.calories, energyUnit).toString()) }
    var proteinText by rememberSaveable { mutableStateOf(MacroValueFormatter.string(row.protein)) }
    var carbsText by rememberSaveable { mutableStateOf(MacroValueFormatter.string(row.carbs)) }
    var fatText by rememberSaveable { mutableStateOf(MacroValueFormatter.string(row.fat)) }
    val canSave = parseDecimalValue(caloriesText) != null &&
        parseDecimalValue(proteinText) != null &&
        parseDecimalValue(carbsText) != null &&
        parseDecimalValue(fatText) != null

    ChompassDialog(onDismissRequest = onDismiss, scrollable = true) {
        if (row.name.isNotBlank()) {
            Text(row.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        MacroEditField(
            label = stringResource(R.string.macro_calories),
            unit = energyUnitLabel(),
            value = caloriesText,
            onValueChange = { caloriesText = it },
            keyboardType = KeyboardType.Number,
        )
        MacroEditField(
            label = stringResource(R.string.macro_protein),
            unit = stringResource(R.string.unit_g),
            value = proteinText,
            onValueChange = { proteinText = it },
            keyboardType = KeyboardType.Decimal,
        )
        MacroEditField(
            label = stringResource(R.string.macro_carbs),
            unit = stringResource(R.string.unit_g),
            value = carbsText,
            onValueChange = { carbsText = it },
            keyboardType = KeyboardType.Decimal,
        )
        MacroEditField(
            label = stringResource(R.string.macro_fat),
            unit = stringResource(R.string.unit_g),
            value = fatText,
            onValueChange = { fatText = it },
            keyboardType = KeyboardType.Decimal,
        )
        ChompassDialogActions(
            primaryText = stringResource(R.string.action_save),
            onPrimary = {
                val kcal = parseDecimalValue(caloriesText)?.roundToInt()
                val protein = parseDecimalValue(proteinText)
                val carbs = parseDecimalValue(carbsText)
                val fat = parseDecimalValue(fatText)
                if (kcal != null && protein != null && carbs != null && fat != null) {
                    onSave(
                        row.copy(
                            calories = EnergyFormat.toKcal(kcal, energyUnit),
                            protein = protein,
                            carbs = carbs,
                            fat = fat,
                        ),
                    )
                }
            },
            primaryEnabled = canSave,
            dismissText = stringResource(R.string.action_cancel),
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun MacroEditField(
    label: String,
    unit: String,
    value: String,
    onValueChange: (String) -> Unit,
    keyboardType: KeyboardType,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 16.sp, modifier = Modifier.weight(1f))
        ChompassTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier
                .width(96.dp)
                .semantics { contentDescription = label },
        )
        Text(
            unit,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

/** kcal · P · C · F summary line shared by the editable row and the read-only ingredient row. */
@Composable
private fun ConstituentMacroLine(row: FoodConstituent, modifier: Modifier = Modifier) {
    val separatorColor = MaterialTheme.colorScheme.onSurfaceVariant
    val proteinGlyph = stringResource(R.string.macro_glyph_protein)
    val carbsGlyph = stringResource(R.string.macro_glyph_carbs)
    val fatGlyph = stringResource(R.string.macro_glyph_fat)
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)) {
                append(energyText(row.calories))
            }
            withStyle(SpanStyle(color = separatorColor)) { append(" · ") }
            withStyle(SpanStyle(color = MacroKind.PROTEIN.color(), fontWeight = FontWeight.Medium)) {
                append("$proteinGlyph ${MacroValueFormatter.string(row.protein)}")
            }
            withStyle(SpanStyle(color = separatorColor)) { append(" · ") }
            withStyle(SpanStyle(color = MacroKind.CARBS.color(), fontWeight = FontWeight.Medium)) {
                append("$carbsGlyph ${MacroValueFormatter.string(row.carbs)}")
            }
            withStyle(SpanStyle(color = separatorColor)) { append(" · ") }
            withStyle(SpanStyle(color = MacroKind.FAT.color(), fontWeight = FontWeight.Medium)) {
                append("$fatGlyph ${MacroValueFormatter.string(row.fat)}")
            }
        },
        style = MaterialTheme.typography.bodySmall,
        modifier = modifier,
    )
}

/**
 * Expandable read-only "Detailed Nutrition" block for a constituent row (#86):
 * one line per present micro — "Label value unit (N%)" — with the percent
 * against the user's optional daily goal. Zeroed / absent goal → no percent.
 */
@Composable
internal fun ConstituentMicrosDisclosure(
    row: FoodConstituent,
    optionalGoals: OptionalNutrientGoals?,
    modifier: Modifier = Modifier,
) {
    val present = constituentMicros(row)
    if (present.isEmpty()) return
    // Deliberately not keyed on [row]: quantity/name edits rebuild the row
    // object on every keystroke and must not collapse an open disclosure
    // (rows never reorder in place, so slot identity is stable).
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        TextButton(onClick = { expanded = !expanded }) {
            Icon(
                imageVector = if (expanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
            )
            Text(
                text = stringResource(R.string.nutrition_section_detailed),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (expanded) {
            present.forEach { (field, value) ->
                val label = stringResource(field.labelRes)
                val unit = stringResource(field.unitRes)
                val percent = microGoal(field, optionalGoals)
                    ?.let { nutritionGoalPercent(value, it.toDouble()) }
                Text(
                    text = buildString {
                        append(label)
                        append(' ')
                        append(String.format(displayLocale(), "%.1f", value))
                        append(' ')
                        append(unit)
                        if (percent != null) append(" ($percent%)")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

/**
 * Read-only ingredient summary for NutritionDetailSheet's Ingredients section:
 * emoji + name + kcal, the shared macro line, then the micros block when the
 * row carries any.
 */
@Composable
internal fun ConstituentSummaryRow(
    row: FoodConstituent,
    optionalGoals: OptionalNutrientGoals?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!row.emoji.isNullOrBlank()) {
                Text(row.emoji!!, fontSize = 20.sp, modifier = Modifier.padding(end = 8.dp))
            }
            Text(row.name, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text(
                text = energyText(row.calories),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        ConstituentMacroLine(row, modifier = Modifier.padding(top = 4.dp))
        ConstituentMicrosDisclosure(row, optionalGoals)
    }
}

/** Present (non-null) micros on a constituent row, in catalog order. */
private fun constituentMicros(row: FoodConstituent): List<Pair<MicronutrientField, Double>> {
    val values = MicronutrientValues.from(row)
    return MicronutrientField.entries.mapNotNull { field -> values[field]?.let { field to it } }
}

/** Daily goal for a constituent micro; mono/poly fats have no optional goal → no percent. */
private fun microGoal(field: MicronutrientField, goals: OptionalNutrientGoals?): Int? {
    val nutrient = when (field) {
        MicronutrientField.MONOUNSATURATED_FAT, MicronutrientField.POLYUNSATURATED_FAT -> return null
        MicronutrientField.SUGAR -> OptionalNutrient.SUGAR
        MicronutrientField.ADDED_SUGAR -> OptionalNutrient.ADDED_SUGAR
        MicronutrientField.FIBER -> OptionalNutrient.FIBER
        MicronutrientField.SATURATED_FAT -> OptionalNutrient.SATURATED_FAT
        MicronutrientField.CHOLESTEROL -> OptionalNutrient.CHOLESTEROL
        MicronutrientField.SODIUM -> OptionalNutrient.SODIUM
        MicronutrientField.POTASSIUM -> OptionalNutrient.POTASSIUM
        MicronutrientField.TRANS_FAT -> OptionalNutrient.TRANS_FAT
        MicronutrientField.CALCIUM -> OptionalNutrient.CALCIUM
        MicronutrientField.IRON -> OptionalNutrient.IRON
        MicronutrientField.MAGNESIUM -> OptionalNutrient.MAGNESIUM
        MicronutrientField.ZINC -> OptionalNutrient.ZINC
        MicronutrientField.VITAMIN_A -> OptionalNutrient.VITAMIN_A
        MicronutrientField.VITAMIN_C -> OptionalNutrient.VITAMIN_C
        MicronutrientField.VITAMIN_D -> OptionalNutrient.VITAMIN_D
        MicronutrientField.VITAMIN_B12 -> OptionalNutrient.VITAMIN_B12
        MicronutrientField.VITAMIN_E -> OptionalNutrient.VITAMIN_E
        MicronutrientField.VITAMIN_K -> OptionalNutrient.VITAMIN_K
        MicronutrientField.FOLATE -> OptionalNutrient.FOLATE
        MicronutrientField.OMEGA3 -> OptionalNutrient.OMEGA3
        MicronutrientField.CAFFEINE -> OptionalNutrient.CAFFEINE
    }
    return goals?.valueFor(nutrient)
}

/**
 * Quantity-edit scaling for a constituent row: grams, macros, AND micros all
 * follow the grams factor ([FoodConstituent.microsScaled]) — the same mass
 * semantics as every other scaling path (#86 review fix: micros used to stay
 * stale here while macros scaled).
 */
internal fun applyConstituentQuantity(
    row: FoodConstituent,
    qty: Double,
    option: ServingUnitOption,
): FoodConstituent {
    val grams = qty * option.gramsPerUnit
    val factor = if (row.servingSizeGrams > 0) grams / row.servingSizeGrams else 1.0
    return row.copy(
        servingSizeGrams = grams,
        calories = (row.calories * factor).roundToInt().coerceAtLeast(0),
        protein = row.protein * factor,
        carbs = row.carbs * factor,
        fat = row.fat * factor,
        selectedServingUnit = option.unit,
        selectedServingQuantity = qty,
    ).microsScaled(factor)
}

/**
 * Apply display-space constituent edits: recompute meal totals and weight.
 *
 * A named row with 0 g has an unknown weight, not no weight (recipe
 * ingredients, older entries): it counts in the totals. The weight is then
 * unknown for the meal too, reported as 0 so the caller keeps the serving it
 * has. The totals are null, meaning "keep them", when no row carries any
 * nutrition while weights are missing: imported recipes know their nutrition
 * only for the whole meal, and renaming a row must not erase it.
 */
internal fun applyConstituentDisplayEdit(
    displayRows: List<FoodConstituent>,
): Triple<List<FoodConstituent>, ConstituentReconcile.Aggregate?, Double> {
    val cleaned = displayRows.filter { it.name.isNotBlank() || it.servingSizeGrams > 0 || it.hasNutrition() }
    val named = cleaned.filter { it.name.isNotBlank() }
    val weightUnknown = named.any { it.servingSizeGrams <= 0 }
    val agg = ConstituentReconcile.aggregatesFrom(named)
        ?.takeUnless { weightUnknown && named.none { row -> row.hasNutrition() } }
    val serving = when {
        weightUnknown -> 0.0
        agg != null -> agg.servingSizeGrams
        else -> cleaned.sumOf { it.servingSizeGrams }
    }
    return Triple(cleaned, agg, serving)
}

internal data class ConstituentEditCommit(
    val bases: List<FoodConstituent>,
    val baseAggregate: ConstituentReconcile.Aggregate?,
    /** Meal weight as shown / unscaled; 0 when unknown, so the serving stays as it is. */
    val displaySum: Double,
    val baseSum: Double,
)

internal fun commitConstituentDisplayEdit(
    displayRows: List<FoodConstituent>,
    scale: Double,
): ConstituentEditCommit {
    val (cleaned, _, displaySum) = applyConstituentDisplayEdit(displayRows)
    val scaled = if (scale == 0.0 || kotlin.math.abs(scale - 1.0) < 1e-9) {
        cleaned
    } else {
        ConstituentReconcile.scaleAll(cleaned, 1.0 / scale)
    }
    val (bases, baseAgg, baseSum) = applyConstituentDisplayEdit(scaled)
    return ConstituentEditCommit(bases, baseAgg, displaySum, baseSum)
}
