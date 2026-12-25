package app.chompass.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.R
import app.chompass.AppContainer
import app.chompass.export.DiaryExporter
import app.chompass.export.DiaryFormat
import app.chompass.export.DiaryRange
import app.chompass.models.MealType
import app.chompass.models.UserProfile
import app.chompass.ui.components.rememberChompassSheetState
import app.chompass.ui.components.ChompassBottomSheet
import app.chompass.ui.components.glassDialogColor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExportDiarySheet(
    container: AppContainer,
    profile: UserProfile?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = rememberChompassSheetState()

    var range by remember { mutableStateOf(DiaryRange.THIS_WEEK) }
    var format by remember { mutableStateOf(DiaryFormat.JSON) }
    var includePhotos by remember { mutableStateOf(false) }
    var customStart by remember { mutableStateOf(LocalDate.now().minusDays(7)) }
    var customEnd by remember { mutableStateOf(LocalDate.now()) }
    var picking by remember { mutableStateOf<String?>(null) } // "start" | "end" | null
    var status by remember { mutableStateOf<String?>(null) }

    val mealNames: Map<String, String> = MealType.values().associate { it.id to stringResource(it.displayNameRes) }
    val niceDate = DateTimeFormatter.ofPattern("d MMM yyyy")

    ChompassBottomSheet(
        onDismiss = onDismiss,
        sheetState = state,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.export_diary_title), fontSize = 22.sp, fontWeight = FontWeight.Bold)

            Text(stringResource(R.string.export_range), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DiaryRange.values().forEach { r ->
                    FilterChip(
                        selected = range == r,
                        onClick = { range = r },
                        label = { Text(stringResource(r.labelRes)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }

            if (range == DiaryRange.CUSTOM) {
                DateRow(stringResource(R.string.export_from), customStart.format(niceDate)) { picking = "start" }
                DateRow(stringResource(R.string.export_to), customEnd.format(niceDate)) { picking = "end" }
            }

            Text(stringResource(R.string.export_format), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            ExportFormatChipRow(
                options = DiaryFormat.values(),
                selected = format,
                label = { it.label },
                onSelect = { format = it },
            )

            // Photos ride only in the JSON ZIP export; CSV/Markdown stay photo-free.
            if (format == DiaryFormat.JSON) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { includePhotos = !includePhotos }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.export_include_photos),
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = includePhotos, onCheckedChange = { includePhotos = it })
                }
            }

            status?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            ExportPrimaryButton {
                status = null
                scope.launch {
                    val entries = container.foodRepository.entries.first()
                    val notes = container.notesRepository.notes.first()
                    val goalJournal = container.prefs.goalJournal.first()
                    val untrackedIso = container.prefs.untrackedDays.first()
                    val untrackedKcalIso = container.prefs.untrackedKcalByDay.first()
                    val (lo, hi) = DiaryExporter.resolveRange(range, customStart, customEnd, entries, container.prefs.weekStartDay.first())
                    val untrackedDates = untrackedIso.mapNotNull { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }.toSet()
                    val untrackedKcalByDay = untrackedKcalIso.mapNotNull { (k, v) ->
                        runCatching { java.time.LocalDate.parse(k) to v }.getOrNull()
                    }.toMap()
                    val chooserTitle = context.getString(R.string.export_diary_title)
                    try {
                        if (includePhotos && format == DiaryFormat.JSON) {
                            val expLo = if (lo.isAfter(hi)) hi else lo
                            val expHi = if (lo.isAfter(hi)) lo else hi
                            val photoFilesByEntryId = entries.mapNotNull { e ->
                                val day = e.timestamp.atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                                if (day.isBefore(expLo) || day.isAfter(expHi)) return@mapNotNull null
                                val file = e.imageFilename
                                    ?.let { container.imageStore.file(it) }
                                    ?.takeIf { it.canRead() && it.length() > 0 }
                                if (file == null) null else e.id.toString() to file
                            }.toMap().mapValues { listOf(it.value) }
                            val captureDir = File(context.cacheDir, "capture").apply { mkdirs() }
                            val zipName = withContext(Dispatchers.IO) {
                                val tmp = File.createTempFile("diary-", ".zip", captureDir)
                                val name = DiaryExporter.buildZip(
                                    output = tmp,
                                    entries = entries, start = lo, end = hi, format = format,
                                    profile = profile, mealDisplay = { mealNames[it] ?: it },
                                    notes = notes, goalJournal = goalJournal,
                                    untrackedDates = untrackedDates, untrackedKcalByDay = untrackedKcalByDay,
                                    photoFilesByEntryId = photoFilesByEntryId,
                                )
                                if (name == null) {
                                    tmp.delete()
                                    null
                                } else {
                                    val final = File(captureDir, name)
                                    if (!tmp.renameTo(final)) tmp.copyTo(final, overwrite = true)
                                    name
                                }
                            }
                            if (zipName == null) {
                                status = context.getString(R.string.export_no_meals)
                                return@launch
                            }
                            shareExportedFile(
                                context = context,
                                file = File(captureDir, zipName),
                                mimeType = "application/zip",
                                chooserTitle = chooserTitle,
                            )
                        } else {
                            val result = withContext(Dispatchers.Default) {
                                DiaryExporter.build(
                                    entries = entries, start = lo, end = hi, format = format,
                                    profile = profile, mealDisplay = { mealNames[it] ?: it },
                                    notes = notes,
                                    goalJournal = goalJournal,
                                    untrackedDates = untrackedDates,
                                    untrackedKcalByDay = untrackedKcalByDay,
                                )
                            }
                            if (result == null) {
                                status = context.getString(R.string.export_no_meals)
                                return@launch
                            }
                            val (name, content) = result
                            shareExportedFile(
                                context = context,
                                fileName = name,
                                content = content,
                                mimeType = format.mime,
                                chooserTitle = chooserTitle,
                            )
                        }
                        onDismiss()
                    } catch (e: Exception) {
                        status = e.localizedMessage ?: context.getString(R.string.export_failed)
                    }
                }
            }
        }
    }

    if (picking != null) {
        val editingStart = picking == "start"
        val initial = (if (editingStart) customStart else customEnd)
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val dpState = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { picking = null },
            colors = DatePickerDefaults.colors(
                containerColor = glassDialogColor(MaterialTheme.colorScheme.surfaceContainerHigh),
            ),
            confirmButton = {
                TextButton(onClick = {
                    dpState.selectedDateMillis?.let { millis ->
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneId.of("UTC")).toLocalDate()
                        if (editingStart) customStart = picked else customEnd = picked
                    }
                    picking = null
                }) { Text(stringResource(R.string.action_ok), color = MaterialTheme.colorScheme.primary) }
            },
            dismissButton = { TextButton(onClick = { picking = null }) { Text(stringResource(R.string.action_cancel)) } },
        ) {
            DatePicker(state = dpState)
        }
    }
}

@Composable
private fun DateRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Text(label, fontSize = 14.sp, modifier = Modifier.padding(end = 8.dp))
        Spacer(Modifier.weight(1f))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
    }
}
