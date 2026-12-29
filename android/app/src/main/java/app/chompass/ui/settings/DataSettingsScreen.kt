package app.chompass.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import app.chompass.export.FoodYouImportResult
import app.chompass.export.FoodYouImporter
import app.chompass.ui.components.ChompassDialog
import app.chompass.ui.components.ChompassDialogActions
import app.chompass.ui.navigation.ChompassRoutes
import app.chompass.models.CurrentMealCatalog
import app.chompass.models.LocaleFormat
import app.chompass.sync.SettingsExportFile
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataSettingsScreen(
    container: AppContainer,
    nav: NavHostController,
    onBack: () -> Unit,
) {
    val vm: SettingsViewModel = rememberSettingsViewModel(container, nav)
    val ui by vm.ui.collectAsStateWithLifecycle()
    val profile = ui.profile

    var showDeleteDialog by remember { mutableStateOf(false) }
    var showClearFoodDialog by remember { mutableStateOf(false) }
    var showResetDiaryDialog by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showBodyMetricsExportSheet by remember { mutableStateOf(false) }
    var importDiaryMessage by remember { mutableStateOf<String?>(null) }
    var importBodyMetricsMessage by remember { mutableStateOf<String?>(null) }
    var importFoodYouMessage by remember { mutableStateOf<String?>(null) }
    var settingsExportMessage by remember { mutableStateOf<String?>(null) }
    var lastSyncAt by remember { mutableStateOf<String?>(null) }
    val activityContext = LocalContext.current
    val scope = rememberCoroutineScope()

    // Parsed-but-unwritten imports: the file is read and validated first, then
    // the user confirms the count and date range before anything is persisted.
    var pendingDiaryImport by remember {
        mutableStateOf<Pair<DiaryImportResult.Success, Pair<String, Map<String, ByteArray>>?>?>(null)
    }
    var pendingBodyMetricsImport by remember { mutableStateOf<BodyMetricsImportResult.Success?>(null) }
    var pendingFoodYouImport by remember { mutableStateOf<FoodYouImportResult.Success?>(null) }
    var foodYouReplaceCount by remember { mutableIntStateOf(0) }

    suspend fun commitDiaryImport(
        result: DiaryImportResult.Success,
        archive: Pair<String, Map<String, ByteArray>>?,
    ) {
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
        importDiaryMessage = if (imported <= 0 && result.untrackedDates.isEmpty() && result.notesByDay.isEmpty()) {
            activityContext.getString(R.string.import_diary_empty)
        } else {
            activityContext.getString(R.string.import_diary_success_count, imported)
        }
    }

    suspend fun commitFoodYouImport(result: FoodYouImportResult.Success) {
        val importedEntries = container.foodRepository.importReplacing(result.entries, result.skippedIds)
        container.foodRepository.importFavorites(result.favorites, result.unbrandedKeys)
        val imported = importedEntries + result.favorites.size
        importFoodYouMessage = if (imported <= 0) {
            activityContext.getString(R.string.import_diary_empty)
        } else {
            activityContext.getString(R.string.import_diary_success_count, imported)
        }
    }

    suspend fun commitBodyMetricsImport(result: BodyMetricsImportResult.Success) {
        val w = container.weightRepository.importFromFile(result.weights)
        val f = container.bodyFatRepository.importFromFile(result.bodyFats)
        val m = container.bodyMeasurementRepository.importFromFile(result.measurements)
        val c = container.bodyCompositionRepository.importFromFile(result.compositions)
        if (w + f + m + c <= 0) {
            importBodyMetricsMessage = activityContext.getString(R.string.import_body_metrics_empty)
            return
        }
        val base = activityContext.getString(R.string.import_body_metrics_success, w, f, m)
        importBodyMetricsMessage = if (c > 0) {
            base + " " + activityContext.getString(
                R.string.import_body_metrics_success_composition, c
            )
        } else {
            base
        }
    }

    /** "N entries from X to Y." — the range is what the user is agreeing to. */
    fun importConfirmMessage(count: Int, dates: List<LocalDate>): String {
        val from = dates.minOrNull()
        val to = dates.maxOrNull()
        if (from == null || to == null) {
            return activityContext.getString(R.string.import_confirm_message_no_range, count)
        }
        val fmt = LocaleFormat.mediumDate()
        return activityContext.getString(
            R.string.import_confirm_message, count, fmt.format(from), fmt.format(to)
        )
    }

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
                    is DiaryImportResult.Success -> pendingDiaryImport = result to archive
                    DiaryImportResult.EmptyPayload -> {
                        importDiaryMessage = activityContext.getString(R.string.import_diary_empty)
                    }
                    is DiaryImportResult.UnsupportedFormat -> {
                        importDiaryMessage = activityContext.getString(R.string.import_diary_unsupported)
                    }
                    is DiaryImportResult.Malformed -> {
                        importDiaryMessage = activityContext.getString(R.string.import_diary_malformed)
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
                    is BodyMetricsImportResult.Success -> pendingBodyMetricsImport = result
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

    val importFoodYouLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val parseResult = withContext(Dispatchers.IO) {
                    val cacheFile = File(activityContext.cacheDir, "foodyou-import.db")
                    try {
                        val input = activityContext.contentResolver.openInputStream(uri)
                            ?: return@withContext FoodYouImportResult.Malformed("could not open file")
                        input.use { stream ->
                            cacheFile.outputStream().use { out -> stream.copyTo(out) }
                        }
                        if (cacheFile.length() == 0L) {
                            return@withContext FoodYouImportResult.EmptyPayload
                        }
                        FoodYouImporter.readDatabase(cacheFile, ZoneId.systemDefault())
                    } finally {
                        cacheFile.delete()
                    }
                }
                when (val result = parseResult) {
                    is FoodYouImportResult.Success -> {
                        foodYouReplaceCount =
                            container.foodRepository.countReplacedByImport(result.entries, result.skippedIds)
                        pendingFoodYouImport = result
                    }
                    FoodYouImportResult.EmptyPayload -> {
                        importFoodYouMessage = activityContext.getString(R.string.import_diary_empty)
                    }
                    FoodYouImportResult.UnsupportedFormat -> {
                        importFoodYouMessage = activityContext.getString(R.string.import_food_you_unsupported)
                    }
                    is FoodYouImportResult.Malformed -> {
                        importFoodYouMessage = activityContext.getString(
                            R.string.import_body_metrics_malformed, result.reason
                        )
                    }
                }
            }.onFailure { t ->
                importFoodYouMessage = activityContext.getString(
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

    pendingDiaryImport?.let { (result, archive) ->
        val dates = remember(result) {
            result.entries.map { it.timestamp.atZone(ZoneId.systemDefault()).toLocalDate() } +
                result.untrackedDates + result.notesByDay.keys
        }
        ChompassDialog(onDismissRequest = { pendingDiaryImport = null }) {
            Text(
                stringResource(R.string.import_confirm_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                importConfirmMessage(result.entries.size, dates),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChompassDialogActions(
                primaryText = stringResource(R.string.import_confirm_action),
                onPrimary = {
                    pendingDiaryImport = null
                    scope.launch { commitDiaryImport(result, archive) }
                },
                dismissText = stringResource(R.string.action_cancel),
                onDismiss = { pendingDiaryImport = null },
            )
        }
    }

    pendingFoodYouImport?.let { result ->
        val dates = remember(result) {
            result.entries.map { it.timestamp.atZone(ZoneId.systemDefault()).toLocalDate() }
        }
        val count = result.entries.size + result.favorites.size
        ChompassDialog(onDismissRequest = { pendingFoodYouImport = null }) {
            Text(
                stringResource(R.string.import_confirm_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                importConfirmMessage(count, dates),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (foodYouReplaceCount > 0) {
                Text(
                    stringResource(R.string.import_food_you_replaces, foodYouReplaceCount),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ChompassDialogActions(
                primaryText = stringResource(R.string.import_confirm_action),
                onPrimary = {
                    pendingFoodYouImport = null
                    scope.launch { commitFoodYouImport(result) }
                },
                dismissText = stringResource(R.string.action_cancel),
                onDismiss = { pendingFoodYouImport = null },
            )
        }
    }

    pendingBodyMetricsImport?.let { result ->
        val dates = remember(result) {
            result.weights.map { it.date.atZone(ZoneId.systemDefault()).toLocalDate() } +
                result.bodyFats.map { it.date.atZone(ZoneId.systemDefault()).toLocalDate() } +
                result.measurements.map { it.date.atZone(ZoneId.systemDefault()).toLocalDate() } +
                result.compositions.map { it.date.atZone(ZoneId.systemDefault()).toLocalDate() }
        }
        val count = result.weights.size + result.bodyFats.size +
            result.measurements.size + result.compositions.size
        ChompassDialog(onDismissRequest = { pendingBodyMetricsImport = null }) {
            Text(
                stringResource(R.string.import_confirm_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                importConfirmMessage(count, dates),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChompassDialogActions(
                primaryText = stringResource(R.string.import_confirm_action),
                onPrimary = {
                    pendingBodyMetricsImport = null
                    scope.launch { commitBodyMetricsImport(result) }
                },
                dismissText = stringResource(R.string.action_cancel),
                onDismiss = { pendingBodyMetricsImport = null },
            )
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
            onImportFoodYou = {
                importFoodYouLauncher.launch(
                    arrayOf(
                        "application/octet-stream", "application/x-sqlite3",
                        "application/vnd.sqlite3", "*/*"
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
                showChevron = false,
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

    importFoodYouMessage?.let { msg ->
        ChompassDialog(onDismissRequest = { importFoodYouMessage = null }) {
            Text(stringResource(R.string.import_food_you_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(msg, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ChompassDialogActions(
                primaryText = stringResource(R.string.action_ok),
                onPrimary = { importFoodYouMessage = null }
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
