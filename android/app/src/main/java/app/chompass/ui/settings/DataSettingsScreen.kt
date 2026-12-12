package app.chompass.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.chompass.AppContainer
import app.chompass.R
import app.chompass.export.BodyMetricsImportResult
import app.chompass.export.BodyMetricsImporter
import app.chompass.export.DiaryArchiveReader
import app.chompass.export.DiaryImportResult
import app.chompass.export.DiaryImporter
import app.chompass.ui.components.ChompassDialog
import app.chompass.ui.components.ChompassDialogActions
import app.chompass.ui.navigation.ChompassRoutes
import app.chompass.models.CurrentMealCatalog
import app.chompass.models.LocaleFormat
import app.chompass.sync.SettingsExportFile
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataSettingsScreen(
    container: AppContainer,
    nav: NavHostController,
    onBack: () -> Unit,
) {
    val vm: SettingsViewModel = rememberSettingsViewModel(container, nav)
    val ui by vm.ui.collectAsState()
    val profile = ui.profile

    var showDeleteDialog by remember { mutableStateOf(false) }
    var showClearFoodDialog by remember { mutableStateOf(false) }
    var showResetDiaryDialog by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showBodyMetricsExportSheet by remember { mutableStateOf(false) }
    var importDiaryMessage by remember { mutableStateOf<String?>(null) }
    var importBodyMetricsMessage by remember { mutableStateOf<String?>(null) }
    var settingsExportMessage by remember { mutableStateOf<String?>(null) }
    var lastSyncAt by remember { mutableStateOf<String?>(null) }
    val activityContext = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        lastSyncAt = container.prefs.lastSyncAt.first()
    }

    val importDiaryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                // File read, ZIP sniff, archive decode and parse are all IO; the
                // message updates and repository writes below stay on the caller.
                val loaded: Pair<Pair<String, Map<String, ByteArray>>?, DiaryImportResult?> =
                    withContext(Dispatchers.IO) {
                        val bytes = activityContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        if (bytes == null || bytes.isEmpty()) {
                            return@withContext null to null
                        }
                        // Photo ZIP exports (1.7) are sniffed by magic; everything else is plain JSON text.
                        val archive = if (bytes.size >= 4 && bytes.copyOfRange(0, 4)
                                .contentEquals(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
                        ) {
                            DiaryArchiveReader.read(bytes)
                                ?: throw IllegalStateException("Not a Chompass diary ZIP")
                        } else null
                        val text = archive?.first ?: bytes.toString(Charsets.UTF_8)
                        if (text.isBlank()) {
                            return@withContext null to null
                        }
                        archive to DiaryImporter.parse(text)
                    }
                val (archive, parseResult) = loaded
                when (val result = parseResult) {
                    null -> importDiaryMessage = activityContext.getString(R.string.import_diary_empty)
                    is DiaryImportResult.Success -> {
                        val currentCatalog = container.prefs.mealCatalog.first()
                        val merged = currentCatalog.unionImported(result.mealCatalog)
                        if (merged != currentCatalog) {
                            container.prefs.setMealCatalog(merged)
                            CurrentMealCatalog.value = merged
                        }
                        // Restore archived photo bytes before persisting; refs missing
                        // from the ZIP import without a photo.
                        val entriesToImport = if (archive != null && result.photosByEntryId.isNotEmpty()) {
                            val photoBytes = archive.second
                            result.entries.map { entry ->
                                val bytesForRef = result.photosByEntryId[entry.id.toString()]
                                    ?.firstNotNullOfOrNull { ref -> photoBytes[ref] }
                                if (bytesForRef == null) entry
                                else container.imageStore.storeBytes(bytesForRef, entry.id)
                                    ?.let { fn -> entry.copy(imageFilename = fn) }
                                    ?: entry
                            }
                        } else result.entries
                        val imported = if (entriesToImport.isEmpty()) 0
                            else container.foodRepository.importEntries(entriesToImport)
                        if (result.untrackedDates.isNotEmpty()) {
                            val existing = container.prefs.untrackedDays.first().toMutableSet()
                            val kcal = container.prefs.untrackedKcalByDay.first().toMutableMap()
                            result.untrackedDates.forEach { existing += it.toString() }
                            result.untrackedKcalByDay.forEach { (d, v) -> kcal[d.toString()] = v }
                            container.prefs.setUntrackedDays(existing)
                            container.prefs.setUntrackedKcalByDay(kcal)
                        }
                        for ((date, noteText) in result.notesByDay) {
                            container.notesRepository.setNote(date, noteText)
                        }
                        if (imported <= 0 && result.untrackedDates.isEmpty() && result.notesByDay.isEmpty()) {
                            importDiaryMessage = activityContext.getString(R.string.import_diary_empty)
                            return@runCatching
                        }
                        importDiaryMessage = activityContext.getString(
                            R.string.import_diary_success_count,
                            imported
                        )
                    }
                    DiaryImportResult.EmptyPayload -> {
                        importDiaryMessage = activityContext.getString(R.string.import_diary_empty)
                    }
                    is DiaryImportResult.UnsupportedFormat -> {
                        importDiaryMessage = activityContext.getString(
                            R.string.import_diary_unsupported,
                            result.reason,
                        )
                    }
                    is DiaryImportResult.Malformed -> {
                        importDiaryMessage = activityContext.getString(
                            R.string.import_diary_malformed,
                            result.reason
                        )
                    }
                }
            }.onFailure { t ->
                importDiaryMessage = activityContext.getString(
                    R.string.import_diary_failed,
                    t.localizedMessage ?: activityContext.getString(R.string.error_unknown)
                )
            }
        }
    }

    val importBodyMetricsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val parseResult = withContext(Dispatchers.IO) {
                    val text = activityContext.contentResolver.openInputStream(uri)
                        ?.bufferedReader()?.use { it.readText() }
                    if (text.isNullOrBlank()) null else BodyMetricsImporter.parse(text)
                }
                when (val result = parseResult) {
                    null -> importBodyMetricsMessage = activityContext.getString(R.string.import_body_metrics_empty)
                    is BodyMetricsImportResult.Success -> {
                        val w = container.weightRepository.importFromFile(result.weights)
                        val f = container.bodyFatRepository.importFromFile(result.bodyFats)
                        val m = container.bodyMeasurementRepository.importFromFile(result.measurements)
                        val c = container.bodyCompositionRepository.importFromFile(result.compositions)
                        if (w + f + m + c <= 0) {
                            importBodyMetricsMessage = activityContext.getString(R.string.import_body_metrics_empty)
                            return@runCatching
                        }
                        val base = activityContext.getString(
                            R.string.import_body_metrics_success, w, f, m
                        )
                        importBodyMetricsMessage = if (c > 0) {
                            base + " " + activityContext.getString(
                                R.string.import_body_metrics_success_composition, c
                            )
                        } else {
                            base
                        }
                    }
                    BodyMetricsImportResult.EmptyPayload -> {
                        importBodyMetricsMessage = activityContext.getString(R.string.import_body_metrics_empty)
                    }
                    BodyMetricsImportResult.UnsupportedFormat -> {
                        importBodyMetricsMessage = activityContext.getString(R.string.import_body_metrics_unsupported)
                    }
                    is BodyMetricsImportResult.Malformed -> {
                        importBodyMetricsMessage = activityContext.getString(
                            R.string.import_body_metrics_malformed, result.reason
                        )
                    }
                }
            }.onFailure { t ->
                importBodyMetricsMessage = activityContext.getString(
                    R.string.import_diary_failed,
                    t.localizedMessage ?: activityContext.getString(R.string.error_unknown)
                )
            }
        }
    }

    // Codeberg #117: export the raw preferences to a user-picked JSON document.
    val exportSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val buckets = SettingsExportFile.split(container.prefs.rawSnapshot().asMap())
                val json = SettingsExportFile.buildSettingsExportJson(
                    buckets.strings,
                    buckets.booleans,
                    buckets.ints,
                    buckets.floats,
                    exportedAt = Instant.now().toString(),
                )
                SettingsExportFile.write(activityContext, uri, json)
            }.onSuccess {
                settingsExportMessage = activityContext.getString(R.string.export_settings_success)
            }.onFailure { t ->
                settingsExportMessage = activityContext.getString(
                    R.string.export_settings_failed,
                    t.localizedMessage ?: activityContext.getString(R.string.error_unknown)
                )
            }
        }
    }

    SettingsSubScreen(
        title = stringResource(R.string.settings_group_data),
        onBack = onBack,
    ) {
        SettingsDataTransferSection(
            onOpenFoodLibrary = { nav.navigate(ChompassRoutes.SETTINGS_FOOD_LIBRARY) },
            onShowExportDiary = { showExportSheet = true },
            onShowExportBodyMetrics = { showBodyMetricsExportSheet = true },
            onImportDiary = { importDiaryLauncher.launch(arrayOf("application/json", "text/plain", "application/zip")) },
            onImportBodyMetrics = {
                importBodyMetricsLauncher.launch(
                    arrayOf(
                        "application/json", "text/csv", "text/comma-separated-values",
                        "text/plain", "application/octet-stream"
                    )
                )
            },
            onShowClearFoodDialog = { showClearFoodDialog = true },
            onShowResetDiaryDialog = { showResetDiaryDialog = true },
            onShowDeleteDialog = { showDeleteDialog = true },
            onOpenSync = { nav.navigate(ChompassRoutes.syncRoute("data")) },
            syncSummary = lastSyncAt?.let { raw ->
                val formatted = runCatching {
                    LocaleFormat.mediumDateTimeZoned().format(Instant.parse(raw))
                }.getOrNull() ?: raw
                activityContext.getString(R.string.settings_last_sync, formatted)
            },
        )

        // Codeberg #117: document a setup as JSON — export-only, no restore path.
        SectionCard(title = stringResource(R.string.export_settings_section)) {
            SettingRow(
                stringResource(R.string.export_settings_row),
                stringResource(R.string.export_settings_summary),
            ) { exportSettingsLauncher.launch(SettingsExportFile.SUGGESTED_FILE_NAME) }
        }
    }

    if (showExportSheet) {
        ExportDiarySheet(
            container = container,
            profile = profile,
            onDismiss = { showExportSheet = false },
        )
    }
    if (showBodyMetricsExportSheet) {
        ExportBodyMetricsSheet(
            container = container,
            onDismiss = { showBodyMetricsExportSheet = false },
        )
    }

    if (showClearFoodDialog) {
        ChompassDialog(onDismissRequest = { showClearFoodDialog = false }) {
            Text(stringResource(R.string.settings_clear_food_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.settings_clear_food_message),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ChompassDialogActions(
                primaryText = stringResource(R.string.action_clear),
                onPrimary = {
                    vm.clearFoodLog()
                    showClearFoodDialog = false
                },
                dismissText = stringResource(R.string.action_cancel),
                onDismiss = { showClearFoodDialog = false },
                destructive = true
            )
        }
    }
    if (showResetDiaryDialog) {
        ChompassDialog(onDismissRequest = { showResetDiaryDialog = false }) {
            Text(stringResource(R.string.settings_reset_diary_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.settings_reset_diary_message),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ChompassDialogActions(
                primaryText = stringResource(R.string.action_clear),
                onPrimary = {
                    vm.resetDiary { showResetDiaryDialog = false }
                },
                dismissText = stringResource(R.string.action_cancel),
                onDismiss = { showResetDiaryDialog = false },
                destructive = true
            )
        }
    }

    if (showDeleteDialog) {
        val context = LocalContext.current
        ChompassDialog(onDismissRequest = { showDeleteDialog = false }) {
            Text(stringResource(R.string.settings_delete_all_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.settings_delete_all_message),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ChompassDialogActions(
                primaryText = stringResource(R.string.action_delete),
                onPrimary = {
                    vm.deleteAllData {
                        showDeleteDialog = false
                        (context as? android.app.Activity)?.recreate()
                    }
                },
                dismissText = stringResource(R.string.action_cancel),
                onDismiss = { showDeleteDialog = false },
                destructive = true
            )
        }
    }

    importDiaryMessage?.let { msg ->
        ChompassDialog(onDismissRequest = { importDiaryMessage = null }) {
            Text(stringResource(R.string.import_diary_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(msg, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ChompassDialogActions(
                primaryText = stringResource(R.string.action_ok),
                onPrimary = { importDiaryMessage = null }
            )
        }
    }

    importBodyMetricsMessage?.let { msg ->
        ChompassDialog(onDismissRequest = { importBodyMetricsMessage = null }) {
            Text(stringResource(R.string.import_body_metrics_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(msg, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ChompassDialogActions(
                primaryText = stringResource(R.string.action_ok),
                onPrimary = { importBodyMetricsMessage = null }
            )
        }
    }

    settingsExportMessage?.let { msg ->
        ChompassDialog(onDismissRequest = { settingsExportMessage = null }) {
            Text(stringResource(R.string.export_settings_row), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(msg, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ChompassDialogActions(
                primaryText = stringResource(R.string.action_ok),
                onPrimary = { settingsExportMessage = null }
            )
        }
    }
}
