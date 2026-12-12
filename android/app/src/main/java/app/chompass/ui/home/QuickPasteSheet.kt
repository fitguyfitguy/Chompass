package app.chompass.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.chompass.R
import app.chompass.services.quickpaste.NutrientField
import app.chompass.services.quickpaste.NutritionTextParser
import app.chompass.services.quickpaste.QuickPasteDraft
import app.chompass.services.quickpaste.QuickPasteIssue
import app.chompass.services.quickpaste.QuickPasteParseResult
import app.chompass.ui.components.ChompassBottomSheet
import app.chompass.ui.components.ChompassPrimaryButton
import app.chompass.ui.components.ChompassTextField
import app.chompass.ui.components.rememberChompassSheetState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Quick Paste Nutrition Entry.
 *
 * One text box, a deterministic local parse (see
 * [app.chompass.services.quickpaste.NutritionTextParser]), and one editable
 * preview row per pasted line (issue #165 bulk paste). Save goes through the
 * same manual-entry path as the existing "Manual entry" dialog, in one
 * batched write for every preview row, and only fires when every row is valid. Nothing is written to
 * the diary until the user taps Save, and nothing here touches an AI provider.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickPasteSheet(
    isSaving: Boolean,
    planningMode: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (List<QuickPasteDraft>, Boolean) -> Unit,
) {
    val state = rememberSaveable(saver = QuickPasteState.Saver) { QuickPasteState() }
    val scrollState = rememberScrollState()
    ChompassBottomSheet(
        onDismiss = { if (!isSaving) onDismiss() },
        sheetState = rememberChompassSheetState(busy = isSaving),
    ) {
        QuickPasteSheetContent(
            state = state,
            isSaving = isSaving,
            onDismiss = onDismiss,
            onSave = onSave,
            planningMode = planningMode,
            scrollState = scrollState,
        )
    }
}

/**
 * Sheet body without the modal host, so Robolectric UI tests can drive it the
 * way `HomeAddFoodScreenshotContent` is driven.
 */
@Composable
internal fun QuickPasteSheetContent(
    state: QuickPasteState,
    isSaving: Boolean,
    planningMode: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (List<QuickPasteDraft>, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: androidx.compose.foundation.ScrollState = rememberScrollState(),
) {
    var mealPrep by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().imePadding()) {
        SheetReviewToolbar(
            title = stringResource(R.string.quick_paste_title),
            onCancel = { if (!isSaving) onDismiss() },
        )
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ChompassTextField(
                value = state.text,
                onValueChange = state::onTextChange,
                placeholder = stringResource(R.string.quick_paste_input_placeholder),
                singleLine = false,
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(QuickPasteTestTags.INPUT),
            )

            Text(
                stringResource(R.string.quick_paste_language_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            state.rows.forEachIndexed { index, row ->
                if (index > 0) {
                    HorizontalDivider()
                }
                if (state.rows.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            stringResource(R.string.quick_paste_line_label, index + 1),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            row.rawLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                    }
                }
                QuickPasteRowFields(row = row, index = index)
            }

            if (planningMode) {
                MealPrepToggleRow(checked = mealPrep, onCheckedChange = { mealPrep = it })
            }
            ChompassPrimaryButton(
                text = stringResource(R.string.action_save),
                onClick = { state.requestSave(isSaving)?.let { drafts -> onSave(drafts, mealPrep) } },
                enabled = state.canSave && !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(QuickPasteTestTags.SAVE),
            )

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun QuickPasteRowFields(row: QuickPasteRowState, index: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (row.rawLine.isNotBlank()) {
            QuickPasteIssueLines(row)
        }

        Column {
            Text(
                stringResource(R.string.quick_paste_name_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            val nameLabel = stringResource(R.string.quick_paste_name_label)
            ChompassTextField(
                value = row.name,
                onValueChange = row::onNameChange,
                placeholder = stringResource(R.string.quick_paste_name_placeholder),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(QuickPasteTestTags.name(index))
                    .semantics { contentDescription = nameLabel },
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NumberField(
                label = stringResource(R.string.nutrition_label_calories),
                unit = stringResource(R.string.unit_kcal),
                value = row.kcalText,
                onValueChange = { row.onKcalChange(it) },
                tag = QuickPasteTestTags.kcal(index),
                modifier = Modifier.weight(1f),
            )
            NumberField(
                label = stringResource(R.string.nutrition_label_protein),
                unit = stringResource(R.string.unit_g),
                value = row.proteinText,
                onValueChange = { row.onProteinChange(it) },
                tag = QuickPasteTestTags.protein(index),
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NumberField(
                label = stringResource(R.string.nutrition_label_carbs),
                unit = stringResource(R.string.unit_g),
                value = row.carbsText,
                onValueChange = { row.onCarbsChange(it) },
                tag = QuickPasteTestTags.carbs(index),
                modifier = Modifier.weight(1f),
            )
            NumberField(
                label = stringResource(R.string.nutrition_label_fat),
                unit = stringResource(R.string.unit_g),
                value = row.fatText,
                onValueChange = { row.onFatChange(it) },
                tag = QuickPasteTestTags.fat(index),
                modifier = Modifier.weight(1f),
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(
                label = stringResource(R.string.nutrition_label_fiber),
                unit = stringResource(R.string.unit_g),
                value = row.fiberText,
                onValueChange = { row.onFiberChange(it) },
                tag = QuickPasteTestTags.fiber(index),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    unit: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            stringResource(R.string.quick_paste_field_label, label, unit),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        val accessibleName = stringResource(R.string.quick_paste_field_label, label, unit)
        ChompassTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = unit,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag)
                .semantics { contentDescription = accessibleName },
        )
    }
}

/**
 * Human-readable parse feedback for one preview row. Errors (conflict, bad
 * unit, missing required column) are painted in the error colour; the kJ
 * conversion and the untrusted P/C/F note are neutral.
 */
@Composable
private fun QuickPasteIssueLines(row: QuickPasteRowState) {
    val lines = mutableListOf<Pair<String, Boolean>>()
    // Both of these are computed from what the fields hold right now, because
    // the user can type something the parser never saw.
    for (field in row.invalidNumberFields) {
        lines += stringResource(R.string.quick_paste_invalid_number, fieldLabel(field)) to true
    }
    for (field in row.outOfRangeFields) {
        lines += stringResource(R.string.quick_paste_out_of_range, fieldLabel(field)) to true
    }
    if (row.zeroCalories) {
        lines += stringResource(R.string.quick_paste_zero_calories) to true
    }
    for (issue in row.visibleIssues()) {
        when (issue) {
            QuickPasteIssue.NoNutritionFound ->
                lines += stringResource(R.string.quick_paste_no_nutrition) to true

            QuickPasteIssue.NoFoodName ->
                lines += stringResource(R.string.quick_paste_no_name) to true

            is QuickPasteIssue.MissingFields -> if (issue.fields.isNotEmpty()) {
                // Composable labels, so build the list with a plain loop: a
                // lambda inside joinToString would not be a composable context.
                var labels = ""
                for ((i, field) in issue.fields.withIndex()) {
                    if (i > 0) labels += ", "
                    labels += fieldLabel(field)
                }
                lines += stringResource(R.string.quick_paste_missing, labels) to true
            }

            is QuickPasteIssue.ConflictingValues -> lines += stringResource(
                R.string.quick_paste_conflict,
                fieldLabel(issue.field),
                issue.values.joinToString(", ") { formatQuantity(it) },
            ) to true

            is QuickPasteIssue.UnsupportedUnit -> lines += stringResource(
                R.string.quick_paste_unit_error,
                fieldLabel(issue.field),
                issue.unit,
            ) to true

            is QuickPasteIssue.ConvertedFromKilojoules -> lines += stringResource(
                R.string.quick_paste_converted_kj,
                formatQuantity(issue.originalKj),
                formatQuantity(issue.kcal),
            ) to false

            is QuickPasteIssue.AmbiguousAbbreviation -> lines += stringResource(
                R.string.quick_paste_abbrev,
                issue.token,
            ) to false

            is QuickPasteIssue.NegativeValue -> lines += stringResource(
                R.string.quick_paste_negative,
                fieldLabel(issue.field),
            ) to true

            is QuickPasteIssue.ImplausibleValue -> lines += stringResource(
                R.string.quick_paste_implausible,
                fieldLabel(issue.field),
                formatQuantity(issue.value),
            ) to true
        }
    }
    if (lines.isEmpty()) return
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        for ((text, isError) in lines) {
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun fieldLabel(field: NutrientField): String = stringResource(
    when (field) {
        NutrientField.CALORIES -> R.string.nutrition_label_calories
        NutrientField.PROTEIN -> R.string.nutrition_label_protein
        NutrientField.CARBS -> R.string.nutrition_label_carbs
        NutrientField.FAT -> R.string.nutrition_label_fat
        NutrientField.FIBER -> R.string.nutrition_label_fiber
    },
)

/**
 * `350.0` reads as `350`, `12.5` stays `12.5`, and a kJ conversion shows
 * `358.51` instead of a 17-digit double. Dot decimals, `Locale.US` — the field
 * text has to re-parse with [String.toDoubleOrNull].
 */
internal fun formatQuantity(value: Double?): String {
    if (value == null) return ""
    val whole = value.roundToInt()
    if (abs(value - whole) < 1e-9) return whole.toString()
    return String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
}

/** Test tags for the Quick Paste sheet. Row 0 keeps the unindexed tag. */
internal object QuickPasteTestTags {
    const val INPUT = "quick-paste-input"
    const val NAME = "quick-paste-name"
    const val KCAL = "quick-paste-kcal"
    const val PROTEIN = "quick-paste-protein"
    const val CARBS = "quick-paste-carbs"
    const val FAT = "quick-paste-fat"
    const val FIBER = "quick-paste-fiber"
    const val SAVE = "quick-paste-save"

    fun name(index: Int): String = if (index == 0) NAME else "$NAME-$index"
    fun kcal(index: Int): String = if (index == 0) KCAL else "$KCAL-$index"
    fun protein(index: Int): String = if (index == 0) PROTEIN else "$PROTEIN-$index"
    fun carbs(index: Int): String = if (index == 0) CARBS else "$CARBS-$index"
    fun fat(index: Int): String = if (index == 0) FAT else "$FAT-$index"
    fun fiber(index: Int): String = if (index == 0) FIBER else "$FIBER-$index"
}

/**
 * Editable state behind the sheet. Parsing is pure; this class only splits
 * the pasted text into one row per line, holds the rows, and gates the save.
 */
@Stable
internal class QuickPasteState {
    var text by mutableStateOf("")
        private set

    var rows by mutableStateOf<List<QuickPasteRowState>>(emptyList())
        private set

    /** True once Save fired, so a double tap cannot create diary rows. */
    var saveRequested by mutableStateOf(false)
        private set

    fun onTextChange(value: String) {
        text = value
        saveRequested = false
        rows = NutritionTextParser.parseLines(value).map { line ->
            QuickPasteRowState(rawLine = line.rawLine, result = line.result)
        }
    }

    /**
     * Every row as a draft, in pasted order, or null while any row is not
     * saveable. An invalid line blocks the whole save until the user fixes
     * it in its preview fields or removes it from the pasted text. Nothing
     * is dropped or saved as a zero row.
     */
    val drafts: List<QuickPasteDraft>?
        get() {
            if (rows.isEmpty()) return null
            val result = rows.map { it.draft ?: return null }
            return result
        }

    val canSave: Boolean get() = drafts != null && !saveRequested

    /**
     * Claim the one save this sheet is allowed to perform. Returns the drafts
     * on the first call after a successful parse, null for every later call.
     */
    fun requestSave(isSaving: Boolean): List<QuickPasteDraft>? {
        if (isSaving || saveRequested) return null
        val result = drafts ?: return null
        saveRequested = true
        return result
    }

    companion object {
        val Saver: Saver<QuickPasteState, Any> = listSaver(
            save = { state ->
                val saved = mutableListOf(state.text, if (state.saveRequested) "1" else "0")
                saved += state.rows.size.toString()
                for (row in state.rows) {
                    saved += listOf(
                        row.name,
                        row.kcalText,
                        row.proteinText,
                        row.carbsText,
                        row.fatText,
                        row.fiberText,
                    )
                }
                saved.toList()
            },
            restore = { saved -> restore(saved) },
        )

        private fun restore(saved: List<String>): QuickPasteState = QuickPasteState().apply {
            text = saved.getOrElse(0) { "" }
            saveRequested = saved.getOrNull(1) == "1"
            // Re-derive the advice lines from the text; the field values the
            // user may have edited are restored verbatim per row below.
            val parsedRows = NutritionTextParser.parseLines(text).map { line ->
                QuickPasteRowState(rawLine = line.rawLine, result = line.result)
            }
            val rowCount = saved.getOrNull(2)?.toIntOrNull() ?: parsedRows.size
            rows = (0 until minOf(rowCount, parsedRows.size)).map { index ->
                val base = 3 + index * 6
                parsedRows[index].apply {
                    restoreFields(
                        name = saved.getOrElse(base) { name },
                        kcalText = saved.getOrElse(base + 1) { kcalText },
                        proteinText = saved.getOrElse(base + 2) { proteinText },
                        carbsText = saved.getOrElse(base + 3) { carbsText },
                        fatText = saved.getOrElse(base + 4) { fatText },
                        fiberText = saved.getOrElse(base + 5) { fiberText },
                    )
                }
            }
        }
    }
}

/**
 * One editable preview row, from one pasted line. The field logic is the
 * single-line Quick Paste logic applied per row.
 */
@Stable
internal class QuickPasteRowState(
    val rawLine: String,
    result: QuickPasteParseResult,
) {
    var name by mutableStateOf(result.foodName)
        private set
    var kcalText by mutableStateOf(formatQuantity(result.caloriesKcal))
        private set
    var proteinText by mutableStateOf(formatQuantity(result.proteinG))
        private set
    var carbsText by mutableStateOf(formatQuantity(result.carbsG))
        private set
    var fatText by mutableStateOf(formatQuantity(result.fatG))
        private set
    var fiberText by mutableStateOf(formatQuantity(result.fiberG))
        private set
    var issues by mutableStateOf(result.issues)
        private set

    /** Fields whose duplicate values made the parse ambiguous. */
    var conflictFields by mutableStateOf(result.conflicts.map { it.field }.toSet())
        private set

    fun onNameChange(value: String) {
        name = value
    }

    fun onKcalChange(value: String) {
        kcalText = value
        clearConflict(NutrientField.CALORIES)
        clearFieldIssues(NutrientField.CALORIES)
    }

    fun onProteinChange(value: String) {
        proteinText = value
        clearConflict(NutrientField.PROTEIN)
        clearFieldIssues(NutrientField.PROTEIN)
    }

    fun onCarbsChange(value: String) {
        carbsText = value
        clearConflict(NutrientField.CARBS)
        clearFieldIssues(NutrientField.CARBS)
    }

    fun onFatChange(value: String) {
        fatText = value
        clearConflict(NutrientField.FAT)
        clearFieldIssues(NutrientField.FAT)
    }

    fun onFiberChange(value: String) {
        fiberText = value
        clearConflict(NutrientField.FIBER)
        clearFieldIssues(NutrientField.FIBER)
    }

    internal fun restoreFields(
        name: String,
        kcalText: String,
        proteinText: String,
        carbsText: String,
        fatText: String,
        fiberText: String,
    ) {
        // The saver re-derives issues from a fresh parse, so a field the user
        // had already fixed before the restore would look broken again. Any
        // field whose restored text differs from the parsed text was edited.
        if (kcalText != this.kcalText) {
            clearConflict(NutrientField.CALORIES)
            clearFieldIssues(NutrientField.CALORIES)
        }
        if (proteinText != this.proteinText) {
            clearConflict(NutrientField.PROTEIN)
            clearFieldIssues(NutrientField.PROTEIN)
        }
        if (carbsText != this.carbsText) {
            clearConflict(NutrientField.CARBS)
            clearFieldIssues(NutrientField.CARBS)
        }
        if (fatText != this.fatText) {
            clearConflict(NutrientField.FAT)
            clearFieldIssues(NutrientField.FAT)
        }
        if (fiberText != this.fiberText) {
            clearConflict(NutrientField.FIBER)
            clearFieldIssues(NutrientField.FIBER)
        }
        this.name = name
        this.kcalText = kcalText
        this.proteinText = proteinText
        this.carbsText = carbsText
        this.fatText = fatText
        this.fiberText = fiberText
    }

    private fun textOf(field: NutrientField): String = when (field) {
        NutrientField.CALORIES -> kcalText
        NutrientField.PROTEIN -> proteinText
        NutrientField.CARBS -> carbsText
        NutrientField.FAT -> fatText
        NutrientField.FIBER -> fiberText
    }

    private fun valueOf(field: NutrientField): Double? = textOf(field).trim().toDoubleOrNull()

    private fun maxOf(field: NutrientField): Double =
        if (field == NutrientField.CALORIES) {
            NutritionTextParser.MAX_CALORIES_KCAL
        } else {
            NutritionTextParser.MAX_GRAMS
        }

    /**
     * Fields holding text that is not a number. Blank is "not provided" — only
     * a non-blank non-number counts here, so a stray `abc` in the optional
     * fiber column cannot be shrugged off as "absent" and saved.
     */
    val invalidNumberFields: List<NutrientField>
        get() = NutrientField.entries.filter { field ->
            val raw = textOf(field).trim()
            raw.isNotEmpty() && raw.toDoubleOrNull() == null
        }

    /** Required columns that are still blank right now. */
    val missingRequiredFields: List<NutrientField>
        get() = NutritionTextParser.REQUIRED_FIELDS.filter { textOf(it).isBlank() }

    /** Fields holding a number a single diary row cannot take. Save stays off. */
    val outOfRangeFields: List<NutrientField>
        get() = NutrientField.entries.filter { field ->
            val value = valueOf(field) ?: return@filter false
            !value.isFinite() || value < 0 || value > maxOf(field)
        }

    /**
     * Calories typed as zero. Manual entry refuses a 0 kcal row, so Quick
     * Paste holds every row to the same rule instead of saving a zero row
     * the fill-missing banner would flag as a gap.
     */
    val zeroCalories: Boolean
        get() {
            val value = valueOf(NutrientField.CALORIES) ?: return false
            return value >= 0 && value.roundToInt() <= 0
        }

    /**
     * What this row should say right now. Re-derived from the fields instead
     * of replaying the parse, so a message disappears as soon as the user fixes
     * the thing it complained about (typing the missing carb, resolving a
     * duplicate, naming the food).
     */
    fun visibleIssues(): List<QuickPasteIssue> {
        val visible = mutableListOf<QuickPasteIssue>()
        for (issue in issues) {
            when (issue) {
                is QuickPasteIssue.ConflictingValues -> if (issue.field in conflictFields) visible += issue
                // Recomputed below from the live fields.
                is QuickPasteIssue.MissingFields, QuickPasteIssue.NoFoodName -> Unit
                // A row the user filled in by hand is saveable, so the parse-time
                // "nothing found" no longer applies to it.
                QuickPasteIssue.NoNutritionFound -> if (draft == null) visible += issue
                else -> visible += issue
            }
        }
        val missing = missingRequiredFields
        val hasAnyNumber = NutrientField.entries.any { !textOf(it).isBlank() }
        if (hasAnyNumber && missing.isNotEmpty()) {
            visible += QuickPasteIssue.MissingFields(missing)
        }
        if (name.isBlank() && rawLine.isNotBlank()) {
            visible += QuickPasteIssue.NoFoodName
        }
        return visible
    }

    /** The row that would be saved, or null while a required number is unusable. */
    val draft: QuickPasteDraft?
        get() {
            if (name.isBlank()) return null
            // A duplicate the user has not resolved blocks save on every field,
            // fiber included: its field is blank, so nothing else would stop a
            // save that silently drops the contested value.
            if (conflictFields.isNotEmpty()) return null
            // Bad-unit, negative and implausible parse issues block until the
            // user edits that field, which clears them (see clearFieldIssues).
            if (issues.any {
                    it is QuickPasteIssue.UnsupportedUnit ||
                        it is QuickPasteIssue.NegativeValue ||
                        it is QuickPasteIssue.ImplausibleValue
                }) return null
            if (invalidNumberFields.isNotEmpty()) return null
            if (missingRequiredFields.isNotEmpty()) return null
            if (outOfRangeFields.isNotEmpty()) return null
            val kcal = valueOf(NutrientField.CALORIES) ?: return null
            if (kcal.roundToInt() <= 0) return null
            val protein = valueOf(NutrientField.PROTEIN) ?: return null
            val carbs = valueOf(NutrientField.CARBS) ?: return null
            val fat = valueOf(NutrientField.FAT) ?: return null
            // Blank fiber means "not provided" (the diary column is nullable);
            // an explicit 0 is kept as 0.
            val fiber = valueOf(NutrientField.FIBER)
            return QuickPasteDraft(
                name = name.trim(),
                caloriesKcal = kcal.roundToInt(),
                proteinG = protein,
                carbsG = carbs,
                fatG = fat,
                fiberG = fiber,
            )
        }

    private fun clearConflict(field: NutrientField) {
        if (field in conflictFields) conflictFields = conflictFields - field
    }

    /**
     * Drop the parse-time unit, negative and implausible issues for one field.
     * The field handlers call this on every edit, so fixing the field also
     * clears its red line and unblocks save. Live re-derivation covers the
     * rest: a still-bad typed value shows as invalid or out of range.
     */
    private fun clearFieldIssues(field: NutrientField) {
        issues = issues.filterNot { issue ->
            (issue is QuickPasteIssue.UnsupportedUnit && issue.field == field) ||
                (issue is QuickPasteIssue.NegativeValue && issue.field == field) ||
                (issue is QuickPasteIssue.ImplausibleValue && issue.field == field)
        }
    }
}
