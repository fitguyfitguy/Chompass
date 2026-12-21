package app.chompass.ui.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.Alignment
import app.chompass.ui.theme.AppMotion
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.R
import app.chompass.ui.components.DateWheelPicker
import app.chompass.ui.components.DecimalWheelPicker
import app.chompass.ui.components.parseTypedDate
import app.chompass.ui.components.ChompassDialog
import app.chompass.ui.components.ChompassDialogActions
import app.chompass.ui.components.ChompassPrimaryButton
import app.chompass.ui.components.ChompassTextButton
import app.chompass.ui.components.ChompassTextField
import app.chompass.ui.components.MagnitudeDrafts
import app.chompass.ui.components.SplitDecimalWheelPicker
import app.chompass.ui.components.UnitToggle
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import app.chompass.models.UnitFormat
import app.chompass.models.BodyCompositionEntry

@Composable
internal fun AddWeightDialog(
    useMetric: Boolean,
    initialKg: Double,
    onUnitChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (Double, Instant) -> Unit
) {
    var pickerKg by remember { mutableStateOf(initialKg) }
    var metric by remember { mutableStateOf(useMetric) }
    var advanced by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf(LocalDate.now()) }
    var typedDateDigits by remember { mutableStateOf<String?>(null) }
    var hourText by remember { mutableStateOf(LocalTime.now().hour.toString().padStart(2, '0')) }
    var minuteText by remember { mutableStateOf(LocalTime.now().minute.toString().padStart(2, '0')) }
    ChompassDialog(onDismissRequest = onDismiss, scrollable = true) {
        Text(stringResource(R.string.progress_log_weight_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        UnitToggle(stringResource(R.string.unit_kg), stringResource(R.string.unit_lbs), metric, { metric = it; onUnitChange(it) }, Modifier.fillMaxWidth())
        if (metric) {
            SplitDecimalWheelPicker(
                value = pickerKg.coerceIn(30.0, 250.0),
                onValueChange = { pickerKg = it },
                min = 30,
                max = 250,
                unit = stringResource(R.string.unit_kg)
            )
        } else {
            val lbs = (UnitFormat.kgToLbs(pickerKg)).coerceIn(60.0, 500.0)
            SplitDecimalWheelPicker(
                value = lbs,
                onValueChange = { newLbs -> pickerKg = UnitFormat.lbsToKg(newLbs) },
                min = 60,
                max = 500,
                unit = stringResource(R.string.unit_lbs)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { advanced = !advanced }
                .padding(top = 8.dp, bottom = if (advanced) 6.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.action_advanced),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = if (advanced) stringResource(R.string.action_hide) else stringResource(R.string.action_show),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(
            visible = advanced,
            enter = expandVertically(expandFrom = Alignment.Top, animationSpec = AppMotion.spatialSpring()),
            exit = shrinkVertically(shrinkTowards = Alignment.Top, animationSpec = AppMotion.spatialSpring()),
        ) {
            // AnimatedVisibility stacks its children at the origin, so the two
            // blocks need one column: wheels above, time fields below (Codeberg #231).
            Column(Modifier.fillMaxWidth()) {
                DateWheelPicker(
                    selected = pickedDate,
                    onSelect = { pickedDate = it },
                    minYear = LocalDate.now().year - 10,
                    maxYear = LocalDate.now().year,
                    onTypedDraftChange = { typedDateDigits = it },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChompassTextField(
                        value = hourText,
                        onValueChange = { hourText = it.filter(Char::isDigit).take(2) },
                        placeholder = stringResource(R.string.placeholder_hour),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    ChompassTextField(
                        value = minuteText,
                        onValueChange = { minuteText = it.filter(Char::isDigit).take(2) },
                        placeholder = stringResource(R.string.placeholder_minute),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            ChompassTextButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(8.dp))
            ChompassPrimaryButton(
                text = stringResource(R.string.action_save),
                onClick = {
                    // Typed mode keeps the draft until Done / flip-to-wheel; Save must flush it
                    // or type-then-Save writes the previous kg (Codeberg #63).
                    MagnitudeDrafts.commitAll()
                    val hour = hourText.toIntOrNull()?.coerceIn(0, 23) ?: LocalTime.now().hour
                    val minute = minuteText.toIntOrNull()?.coerceIn(0, 59) ?: LocalTime.now().minute
                    val loggedAt = if (advanced) {
                        (parseTypedDate(typedDateDigits, LocalDate.now().year - 10, LocalDate.now().year)
                            ?: pickedDate)
                            .atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant()
                    } else {
                        Instant.now()
                    }
                    onSubmit(pickerKg, loggedAt)
                },
                modifier = Modifier.width(132.dp)
            )
        }
    }
}

@Composable
internal fun AddBodyFatDialog(
    initialFraction: Double,
    onDismiss: () -> Unit,
    onSubmit: (Double, Instant) -> Unit
) {
    var pct by remember { mutableStateOf(initialFraction * 100) }
    var advanced by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf(LocalDate.now()) }
    var typedDateDigits by remember { mutableStateOf<String?>(null) }
    var hourText by remember { mutableStateOf(LocalTime.now().hour.toString().padStart(2, '0')) }
    var minuteText by remember { mutableStateOf(LocalTime.now().minute.toString().padStart(2, '0')) }
    ChompassDialog(onDismissRequest = onDismiss, scrollable = true) {
        Text(stringResource(R.string.progress_log_body_fat_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        DecimalWheelPicker(
            value = pct.coerceIn(3.0, 60.0),
            onValueChange = { pct = it },
            min = 3.0,
            max = 60.0,
            step = 0.1,
            unit = stringResource(R.string.unit_percent)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { advanced = !advanced }
                .padding(top = 8.dp, bottom = if (advanced) 6.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.action_advanced),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = if (advanced) stringResource(R.string.action_hide) else stringResource(R.string.action_show),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(
            visible = advanced,
            enter = expandVertically(expandFrom = Alignment.Top, animationSpec = AppMotion.spatialSpring()),
            exit = shrinkVertically(shrinkTowards = Alignment.Top, animationSpec = AppMotion.spatialSpring()),
        ) {
            // AnimatedVisibility stacks its children at the origin, so the two
            // blocks need one column: wheels above, time fields below (Codeberg #231).
            Column(Modifier.fillMaxWidth()) {
                DateWheelPicker(
                    selected = pickedDate,
                    onSelect = { pickedDate = it },
                    minYear = LocalDate.now().year - 10,
                    maxYear = LocalDate.now().year,
                    onTypedDraftChange = { typedDateDigits = it },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChompassTextField(
                        value = hourText,
                        onValueChange = { hourText = it.filter(Char::isDigit).take(2) },
                        placeholder = stringResource(R.string.placeholder_hour),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    ChompassTextField(
                        value = minuteText,
                        onValueChange = { minuteText = it.filter(Char::isDigit).take(2) },
                        placeholder = stringResource(R.string.placeholder_minute),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            ChompassTextButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(8.dp))
            ChompassPrimaryButton(
                text = stringResource(R.string.action_save),
                onClick = {
                    MagnitudeDrafts.commitAll()
                    val hour = hourText.toIntOrNull()?.coerceIn(0, 23) ?: LocalTime.now().hour
                    val minute = minuteText.toIntOrNull()?.coerceIn(0, 59) ?: LocalTime.now().minute
                    val loggedAt = if (advanced) {
                        (parseTypedDate(typedDateDigits, LocalDate.now().year - 10, LocalDate.now().year)
                            ?: pickedDate)
                            .atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant()
                    } else {
                        Instant.now()
                    }
                    onSubmit(pct / 100.0, loggedAt)
                },
                modifier = Modifier.width(132.dp)
            )
        }
    }
}

/**
 * Manual scale-metrics entry: five optional fields (bone mass, total body water,
 * muscle mass, lean mass in kg/lb, plus the unitless visceral-fat rating). Saving
 * upserts the row for the day (the repository merges same-day metrics), and an
 * empty submit is a plain dismiss — no zero row is ever written.
 */
@Composable
internal fun AddBodyCompositionDialog(
    useMetric: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (BodyCompositionEntry) -> Unit,
) {
    var metric by remember { mutableStateOf(useMetric) }
    val drafts = remember {
        mutableStateMapOf<BodyCompositionEntry.CompositionMetric, String>().apply {
            BodyCompositionEntry.CompositionMetric.entries.forEach { put(it, "") }
        }
    }

    /** Draft text → kg (or the raw rating); null when blank or unparsable. */
    fun parsed(m: BodyCompositionEntry.CompositionMetric): Double? {
        val raw = drafts[m]?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: return null
        if (!raw.isFinite() || raw <= 0) return null
        return if (m.isMass && !metric) UnitFormat.lbsToKg(raw) else raw
    }

    ChompassDialog(
        onDismissRequest = onDismiss,
        // Device pass 2026-10-29: with the keyboard open the Save row sat
        // under the IME. Scrolling the content is not enough — lift the whole
        // dialog above the keyboard. imePadding only sees the inset when the
        // dialog window stops decor-fitting, hence decorFitsSystemWindows =
        // false; scoped to this dialog, not ChompassDialog's default.
        modifier = Modifier.imePadding(),
        decorFitsSystemWindows = false,
        scrollable = true,
    ) {
        Text(
            stringResource(R.string.progress_log_scale_metrics_title),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        UnitToggle(
            stringResource(R.string.unit_kg),
            stringResource(R.string.unit_lbs),
            metric,
            { metric = it },
            Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        for (m in BodyCompositionEntry.CompositionMetric.entries) {
            ChompassTextField(
                value = drafts[m].orEmpty(),
                onValueChange = { input ->
                    drafts[m] = input.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                },
                placeholder = stringResource(m.labelRes),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChompassTextButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            ChompassPrimaryButton(
                text = stringResource(R.string.action_save),
                onClick = {
                    val entry = BodyCompositionEntry.CompositionMetric.entries.fold(
                        BodyCompositionEntry()
                    ) { acc, m -> acc.setting(m, parsed(m)) }
                    // Empty submit is a no-op dismiss; the repo would reject it anyway.
                    if (!entry.hasAnyValue) onDismiss() else onSubmit(entry)
                },
                modifier = Modifier.width(132.dp),
            )
        }
    }
}

/**
 * Shared destructive confirmation for history rows. Deleting a weigh-in,
 * body-fat reading, or measurement used to be one unconfirmed tap on the
 * trash icon, with no undo.
 */
@Composable
internal fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ChompassDialog(onDismissRequest = onDismiss) {
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(message, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ChompassDialogActions(
            primaryText = stringResource(R.string.action_delete),
            onPrimary = onConfirm,
            dismissText = stringResource(R.string.action_cancel),
            onDismiss = onDismiss,
            destructive = true,
        )
    }
}
