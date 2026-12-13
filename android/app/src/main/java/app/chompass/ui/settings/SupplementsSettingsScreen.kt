package app.chompass.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import app.chompass.AppContainer
import app.chompass.R
import app.chompass.models.SupplementReminder
import app.chompass.ui.components.ChompassBottomSheet
import app.chompass.ui.components.ChompassTextField
import app.chompass.ui.components.WheelPicker
import app.chompass.ui.components.glassDialogColor
import app.chompass.ui.components.rememberChompassSheetState
import app.chompass.ui.navigation.ChompassRoutes
import app.chompass.ui.util.formatMinutesOfDay
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Supplement reminders (Codeberg #201): optional dated nudges to take a
 * supplement. Reminder-only. There is no intake logging, dose, or streak.
 * Each supplement has a free-text name, its own on/off toggle, and one or
 * more daily times. Local-only, never synced or exported.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupplementsSettingsScreen(
    container: AppContainer,
    nav: NavHostController,
    onBack: () -> Unit,
    from: String,
) {
    val vm: SettingsViewModel = rememberSettingsViewModel(container, nav)
    val ui by vm.ui.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<SupplementReminder?>(null) }
    var adding by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val timeFormatter = remember(context) {
        DateTimeFormatter.ofPattern(app.chompass.ui.util.clockTimePattern(context), Locale.getDefault())
    }

    SettingsSubScreen(
        title = stringResource(R.string.settings_supplements_title),
        onBack = onBack,
        backLabel = settingsBackLabel(from),
    ) {
        Text(
            stringResource(R.string.settings_supplements_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!ui.notificationsEnabled || !container.notifications.canPostNotifications()) {
            Text(
                stringResource(R.string.settings_supplements_needs_notifications),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clickable { nav.navigate(ChompassRoutes.notificationsRoute("supplements")) },
            )
        }

        SectionCard(title = stringResource(R.string.settings_supplements_section)) {
            if (ui.supplementReminders.isEmpty()) {
                SettingFootnote(stringResource(R.string.settings_supplements_empty))
            }
            ui.supplementReminders.forEachIndexed { index, reminder ->
                if (index > 0) HorizontalDivider()
                ToggleRow(
                    reminder.name,
                    reminder.enabled,
                    icon = Icons.Outlined.Medication,
                    onChange = { enabled ->
                        vm.setSupplementReminders(
                            ui.supplementReminders.map {
                                if (it.id == reminder.id) it.copy(enabled = enabled) else it
                            },
                        )
                    },
                )
                HorizontalDivider()
                SettingRow(
                    stringResource(R.string.settings_supplements_times),
                    reminder.timesMinutes.joinToString(", ") { minutes ->
                        LocalTime.of(minutes / 60, minutes % 60).format(timeFormatter)
                    },
                    icon = Icons.Outlined.Schedule,
                ) { editing = reminder }
            }
            if (ui.supplementReminders.size < SupplementReminder.MAX_PER_USER) {
                if (ui.supplementReminders.isNotEmpty()) HorizontalDivider()
                SettingRow(
                    stringResource(R.string.settings_supplements_add),
                    "",
                    icon = Icons.Outlined.Add,
                ) { adding = true }
            }
        }

        SettingFootnote(stringResource(R.string.settings_supplements_privacy_note))
    }

    if (adding || editing != null) {
        SupplementReminderEditorSheet(
            existing = editing,
            onDismiss = { adding = false; editing = null },
            onSave = { saved ->
                val current = ui.supplementReminders
                val next = if (editing == null) {
                    current + saved
                } else {
                    current.map { if (it.id == saved.id) saved else it }
                }
                vm.setSupplementReminders(next)
            },
            onDelete = editing?.let { target ->
                {
                    vm.setSupplementReminders(ui.supplementReminders.filterNot { it.id == target.id })
                }
            },
        )
    }
}

/**
 * Add/edit one supplement: free-text name plus its daily times. Tapping a
 * time or "Add time" swaps the sheet body to the time wheel and back. Nothing
 * persists until Save.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SupplementReminderEditorSheet(
    existing: SupplementReminder?,
    onDismiss: () -> Unit,
    onSave: (SupplementReminder) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val sheetState = rememberChompassSheetState()
    val isAdd = existing == null
    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var times by remember(existing?.id) {
        mutableStateOf(existing?.timesMinutes?.sorted() ?: listOf(SupplementReminder.DEFAULT_TIME_MINUTES))
    }
    // -1 = adding a new time, >= 0 = editing that index in [times], null = list mode.
    var pickingIndex by remember(existing?.id) { mutableStateOf<Int?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val context = LocalContext.current

    ChompassBottomSheet(onDismiss = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val picking = pickingIndex
            if (picking != null) {
                val initial = if (picking >= 0) times.getOrElse(picking) { SupplementReminder.DEFAULT_TIME_MINUTES }
                    else SupplementReminder.DEFAULT_TIME_MINUTES
                val options = remember(initial) {
                    val grid = (0 until 24 * 60 step 15).toList()
                    if (initial in grid) grid else (grid + initial).sorted()
                }
                var selected by remember(initial) { mutableStateOf(initial) }
                Text(
                    stringResource(R.string.settings_supplements_time),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                WheelPicker(
                    items = options,
                    selected = selected,
                    onSelect = { selected = it },
                    label = { formatMinutesOfDay(context, it) },
                )
                CancelSaveRow(onDismiss = { pickingIndex = null }) {
                    times = if (picking >= 0) {
                        times.mapIndexed { i, v -> if (i == picking) selected else v }
                    } else {
                        times + selected
                    }.distinct().sorted()
                    pickingIndex = null
                }
            } else {
                Text(
                    stringResource(
                        if (isAdd) R.string.settings_supplements_editor_title_add
                        else R.string.settings_supplements_editor_title_edit,
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    stringResource(R.string.settings_tracker_preset_name),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                )
                ChompassTextField(
                    value = name,
                    onValueChange = { name = it.take(SupplementReminder.MAX_NAME_LENGTH) },
                    placeholder = stringResource(R.string.settings_supplements_name_hint),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.settings_supplements_times),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                )
                times.forEachIndexed { index, minutes ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { pickingIndex = index }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            formatMinutesOfDay(context, minutes),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        if (times.size > 1) {
                            TextButton(onClick = {
                                times = times.filterIndexed { i, _ -> i != index }
                            }) { Text(stringResource(R.string.action_remove)) }
                        }
                    }
                }
                TextButton(onClick = { pickingIndex = -1 }) {
                    Text(stringResource(R.string.settings_supplements_add_time))
                }
                CancelSaveRow(
                    onDismiss = onDismiss,
                    enabled = name.isNotBlank() && times.isNotEmpty(),
                ) {
                    val saved = SupplementReminder(
                        id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                        name = name.trim(),
                        enabled = existing?.enabled ?: true,
                        timesMinutes = times,
                    ).normalized()
                    if (saved != null) {
                        onSave(saved)
                        onDismiss()
                    }
                }
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(
                            stringResource(R.string.settings_supplements_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = glassDialogColor(MaterialTheme.colorScheme.surfaceContainerHigh),
            title = { Text(stringResource(R.string.settings_supplements_delete_title)) },
            text = { Text(stringResource(R.string.settings_supplements_delete_named, existing?.name.orEmpty())) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                    onDismiss()
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
