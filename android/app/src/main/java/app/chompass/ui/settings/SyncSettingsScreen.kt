package app.chompass.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.chompass.ui.components.ChompassDialog
import app.chompass.ui.components.ChompassDialogActions
import app.chompass.AppContainer
import app.chompass.R
import app.chompass.sync.LocalBackupFile
import app.chompass.sync.SyncRepository
import app.chompass.sync.normalizeWebDavUrl
import app.chompass.ui.navigation.ChompassRoutes

/**
 * Sync settings: WebDAV endpoint form, auto-sync, one-off export/import and
 * Sync Now. Extracted from Health & Data so the data screen stays short.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncSettingsScreen(
    container: AppContainer,
    nav: NavHostController,
    onBack: () -> Unit,
    from: String,
) {
    var webDavUrl by remember { mutableStateOf("") }
    var webDavUsername by remember { mutableStateOf("") }
    var webDavPassword by remember { mutableStateOf("") }
    var webDavAutoSync by remember { mutableStateOf(false) }
    var webDavPhotosEnabled by remember { mutableStateOf(false) }
    var webDavPhotosWifiOnly by remember { mutableStateOf(true) }
    var lastSyncAt by remember { mutableStateOf<String?>(null) }
    var localFolderName by remember { mutableStateOf("") }
    var localBackupEnabled by remember { mutableStateOf(false) }
    var localAutoBackup by remember { mutableStateOf(false) }
    var lastLocalBackupAt by remember { mutableStateOf<String?>(null) }
    var syncMessage by remember { mutableStateOf<String?>(null) }
    var localBackupMessage by remember { mutableStateOf<String?>(null) }
    val activityContext = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        webDavUrl = container.prefs.webDavUrl.first()
        webDavUsername = container.prefs.webDavUsername.first()
        webDavPassword = container.keyStore.webDavPassword().orEmpty()
        webDavAutoSync = container.prefs.webDavEnabled.first()
        webDavPhotosEnabled = container.prefs.webDavPhotosEnabled.first()
        webDavPhotosWifiOnly = container.prefs.webDavPhotosWifiOnly.first()
        lastSyncAt = container.prefs.lastSyncAt.first()
        localFolderName = if (container.prefs.localBackupTreeUri.first().isNotBlank()) {
            container.prefs.localBackupFolderName.first()
        } else {
            ""
        }
        localBackupEnabled = container.prefs.localBackupEnabled.first()
        localAutoBackup = container.prefs.localBackupAutoEnabled.first()
        lastLocalBackupAt = container.prefs.lastLocalBackupAt.first()
    }

    val localFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val granted = runCatching {
            activityContext.contentResolver.takePersistableUriPermission(uri, flags)
        }.isSuccess
        if (!granted) {
            localBackupMessage = activityContext.getString(R.string.settings_local_backup_folder_failed)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val previous = container.prefs.localBackupTreeUri.first()
            val name = LocalBackupFile.folderName(activityContext, uri) ?: uri.lastPathSegment.orEmpty()
            container.prefs.setLocalBackupFolder(uri.toString(), name)
            container.prefs.setLocalBackupEnabled(true)
            localBackupEnabled = true
            if (previous.isNotBlank() && previous != uri.toString()) {
                runCatching {
                    activityContext.contentResolver.releasePersistableUriPermission(Uri.parse(previous), flags)
                }
            }
            localFolderName = name
            localBackupMessage = activityContext.getString(R.string.settings_local_backup_saved)
        }
    }

    // A picked file with entries deleted on this phone, and how many there are.
    var pendingRestore by remember { mutableStateOf<Pair<String, Int>?>(null) }

    suspend fun importSync(text: String, restoreDeleted: Boolean) {
        syncMessage = when (val result = container.syncRepository.importDocumentJson(text, restoreDeleted = restoreDeleted)) {
            is SyncRepository.SyncResult.Success -> activityContext.getString(R.string.import_sync_success)
            is SyncRepository.SyncResult.Failed ->
                activityContext.getString(R.string.import_sync_failed, result.message)
        }
    }

    fun showImportFailure(t: Throwable) {
        syncMessage = activityContext.getString(
            R.string.import_sync_failed,
            t.localizedMessage ?: activityContext.getString(R.string.error_unknown),
        )
    }

    val importSyncLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val text = withContext(Dispatchers.IO) {
                    activityContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                } ?: ""
                val deleted = container.syncRepository.countDeletedSince(text)
                if (deleted > 0) pendingRestore = text to deleted else importSync(text, restoreDeleted = false)
            }.onFailure(::showImportFailure)
        }
    }

    pendingRestore?.let { (text, count) ->
        fun choose(restoreDeleted: Boolean) {
            pendingRestore = null
            scope.launch { runCatching { importSync(text, restoreDeleted) }.onFailure(::showImportFailure) }
        }
        ChompassDialog(onDismissRequest = { pendingRestore = null }) {
            Text(
                stringResource(R.string.import_sync_restore_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                pluralStringResource(R.plurals.import_sync_restore_message, count, count),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChompassDialogActions(
                primaryText = stringResource(R.string.import_sync_restore_action),
                onPrimary = { choose(restoreDeleted = true) },
                dismissText = stringResource(R.string.import_sync_keep_deleted_action),
                onDismiss = { choose(restoreDeleted = false) },
            )
        }
    }

    SettingsSubScreen(
        title = stringResource(R.string.settings_sync_section),
        onBack = onBack,
        backLabel = settingsBackLabel(from),
    ) {
        SettingsSyncSection(
            webDavUrl = webDavUrl,
            webDavUsername = webDavUsername,
            webDavPassword = webDavPassword,
            webDavAutoSync = webDavAutoSync,
            webDavPhotosEnabled = webDavPhotosEnabled,
            webDavPhotosWifiOnly = webDavPhotosWifiOnly,
            lastSyncAt = lastSyncAt,
            syncStatus = syncMessage,
            onWebDavUrlChange = { webDavUrl = it },
            onWebDavUsernameChange = { webDavUsername = it },
            onWebDavPasswordChange = { webDavPassword = it },
            onSaveWebDav = {
                scope.launch {
                    val normalized = normalizeWebDavUrl(webDavUrl)
                    webDavUrl = normalized
                    container.prefs.setWebDavUrl(normalized)
                    container.prefs.setWebDavUsername(webDavUsername)
                    container.keyStore.setWebDavPassword(webDavPassword)
                    syncMessage = activityContext.getString(R.string.settings_webdav_saved)
                }
            },
            onWebDavAutoSyncChange = { enabled ->
                webDavAutoSync = enabled
                scope.launch { container.prefs.setWebDavEnabled(enabled) }
            },
            onWebDavPhotosEnabledChange = { enabled ->
                webDavPhotosEnabled = enabled
                scope.launch { container.prefs.setWebDavPhotosEnabled(enabled) }
            },
            onWebDavPhotosWifiOnlyChange = { wifiOnly ->
                webDavPhotosWifiOnly = wifiOnly
                scope.launch { container.prefs.setWebDavPhotosWifiOnly(wifiOnly) }
            },
            onExportSync = {
                scope.launch {
                    runCatching {
                        val content = container.syncRepository.exportDocumentJson()
                        shareExportedFile(
                            context = activityContext,
                            fileName = "Chompass-sync.json",
                            content = content,
                            mimeType = "application/json",
                            chooserTitle = activityContext.getString(R.string.export_sync_title),
                        )
                    }.onFailure { t ->
                        syncMessage = activityContext.getString(
                            R.string.export_sync_failed,
                            t.localizedMessage ?: activityContext.getString(R.string.error_unknown),
                        )
                    }
                }
            },
            onImportSync = { importSyncLauncher.launch(arrayOf("application/json", "text/plain")) },
            onSyncNow = {
                scope.launch {
                    syncMessage = "…"
                    when (val result = container.syncRepository.syncNow(onStatus = { syncMessage = it })) {
                        is SyncRepository.SyncResult.Success -> {
                            syncMessage = result.message
                            lastSyncAt = container.prefs.lastSyncAt.first()
                        }
                        is SyncRepository.SyncResult.Failed -> {
                            syncMessage = result.message
                        }
                    }
                }
            },
        )

        SettingsLocalBackupSection(
            enabled = localBackupEnabled,
            folderName = localFolderName,
            autoBackup = localAutoBackup,
            lastBackupAt = lastLocalBackupAt,
            backupStatus = localBackupMessage,
            onEnabledChange = { enabled ->
                localBackupEnabled = enabled
                scope.launch { container.prefs.setLocalBackupEnabled(enabled) }
            },
            onChooseFolder = { localFolderLauncher.launch(null) },
            onAutoBackupChange = { enabled ->
                localAutoBackup = enabled
                scope.launch { container.prefs.setLocalBackupAutoEnabled(enabled) }
            },
            onBackupNow = {
                scope.launch {
                    localBackupMessage = "…"
                    when (val result = container.syncRepository.backupLocalFileNow()) {
                        is SyncRepository.SyncResult.Success -> {
                            localBackupMessage = result.message
                            lastLocalBackupAt = container.prefs.lastLocalBackupAt.first()
                        }
                        is SyncRepository.SyncResult.Failed -> {
                            localBackupMessage = result.message
                        }
                    }
                }
            },
        )

        RelatedLinks(
            rows = listOf(
                RelatedLink(label = stringResource(R.string.settings_group_data)) {
                    nav.navigate(ChompassRoutes.SETTINGS_DATA)
                },
            ),
        )
    }
}
