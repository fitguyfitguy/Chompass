package app.chompass.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import app.chompass.ui.components.glassDialogColor
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import app.chompass.R
import app.chompass.models.AIProvider
import app.chompass.models.AiFeature
import app.chompass.services.ai.ProviderDirectory.Companion.matchedName
import app.chompass.models.LocaleFormat
import app.chompass.services.FillGapsFeature
import app.chompass.services.ai.OpenAICompatibleClient
import app.chompass.services.ondevice.OnDeviceDownloadState
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private fun leftoverGb(bytes: Long): String =
    "${LocaleFormat.decimal(bytes / 1_073_741_824.0, 1)} GB"

/**
 * AI provider wiring: which service, model, key and endpoint are used.
 * Entry-flow behavior (serving sizes, photo note, constituents) lives in
 * Food & Entry — linked from the AI screen footer.
 */
@Composable
internal fun SettingsAiSection(
    ui: SettingsUiState,
    vm: SettingsViewModel,
    onOpenSheet: (SettingsSheet) -> Unit,
) {
    var confirmDeleteProfile by remember { mutableStateOf(false) }
    val providerName = vm.container.providerDirectory.matchedName(
        ui.activeProvider,
        ui.activeProfile?.baseUrl,
    ) ?: stringResource(ui.activeProvider.displayNameRes)
    SectionCard(title = stringResource(R.string.settings_section_ai_profile)) {
                // Phase 2 of Codeberg #20: the master AI-features switch. When
                // off, nothing is sent to any LLM provider (gated at the service
                // choke points) and every AI entry point is hidden.
                ToggleRow(
                    stringResource(R.string.settings_ai_features_master),
                    ui.aiFeaturesEnabled,
                    icon = Icons.Outlined.SmartToy,
                    onChange = { vm.setAiFeaturesEnabled(it) }
                )
                SettingFootnote(stringResource(R.string.settings_ai_features_master_footer))
                HorizontalDivider()
                // Named AI profile: everything below edits the active profile; other
                // profiles keep their own provider, model, endpoint and key.
                SettingRow(
                    stringResource(R.string.settings_ai_profile),
                    "${ui.activeProfile?.name.orEmpty()} · $providerName",
                    icon = Icons.Outlined.AccountCircle
                ) { onOpenSheet(SettingsSheet.AI_PROFILE) }
                // Privacy disclosure per provider: cloud providers receive food/chat/
                // profile data; only on-device Gemma 4 keeps everything local.
                SettingFootnote(
                    when (ui.activeProvider) {
                        AIProvider.ON_DEVICE -> stringResource(R.string.settings_ai_privacy_ondevice)
                        AIProvider.OLLAMA -> stringResource(R.string.settings_ai_privacy_ollama)
                        else -> stringResource(R.string.settings_ai_privacy_cloud)
                    }
                )
                HorizontalDivider()
                // Profile management: add / rename / delete. Delete needs a second
                // profile to switch to, so it hides on the last one.
                SettingRow(stringResource(R.string.settings_profile_add), "", icon = Icons.Outlined.Add) { onOpenSheet(SettingsSheet.ADD_PROFILE_NAME) }
                SettingRow(stringResource(R.string.settings_profile_rename), ui.activeProfile?.name.orEmpty(), icon = Icons.Outlined.Edit) { onOpenSheet(SettingsSheet.PROFILE_RENAME) }
                if (ui.profiles.size > 1) {
                    HorizontalDivider()
                    SettingRow(stringResource(R.string.settings_profile_delete), "", icon = Icons.Outlined.Delete) { confirmDeleteProfile = true }
                }
                HorizontalDivider()
                // Failure fallback (#644 slice): row into the existing fallback sheet;
                // subtitle names the fallback profile and its provider, or None.
                val fallback = ui.profiles.firstOrNull { it.id.toString() == ui.fallbackProfileId }
                val fallbackSubtitle = fallback?.let { p ->
                    val name = vm.container.providerDirectory.matchedName(p.provider, p.baseUrl)
                        ?: stringResource(p.provider.displayNameRes)
                    "${p.name} · $name"
                } ?: stringResource(R.string.settings_profile_fallback_none)
                SettingRow(
                    stringResource(R.string.settings_profile_fallback),
                    fallbackSubtitle,
                    icon = Icons.Outlined.Person,
                ) { onOpenSheet(SettingsSheet.FALLBACK_PROFILE) }
                HorizontalDivider()
                // Per-feature routing: each AI feature can run on its own profile
                // (provider + model + endpoint + key), e.g. Gemini for photos and
                // DeepSeek for the Coach. Unset features follow the active profile.
                val routedCount = ui.routedFeatureCount
                SettingRow(
                    stringResource(R.string.settings_ai_feature_routing),
                    if (routedCount == 0) {
                        stringResource(R.string.ai_feature_follow_active)
                    } else {
                        "$routedCount / ${AiFeature.entries.size}"
                    },
                    icon = Icons.Outlined.Tune,
                ) { onOpenSheet(SettingsSheet.AI_FEATURE_ROUTING) }
                SettingFootnote(stringResource(R.string.settings_ai_feature_routing_footer))
                val downloadManager = vm.container.onDeviceModelDownloadManager
                val storageEpoch by downloadManager.storageEpoch.collectAsStateWithLifecycle()
                val leftoverBytes = remember(storageEpoch) { downloadManager.occupiedBytes() }
                if (ui.activeProvider == AIProvider.ON_DEVICE) {
                    HorizontalDivider()
                    val downloadState by downloadManager.state(ui.activeModel)
                        .collectAsStateWithLifecycle(initialValue = OnDeviceDownloadState.NotDownloaded)
                    val subtitle = when (val s = downloadState) {
                        is OnDeviceDownloadState.Downloaded ->
                            stringResource(R.string.settings_on_device_model_ready)
                        is OnDeviceDownloadState.Downloading ->
                            stringResource(R.string.on_device_model_downloading, s.progressPercent)
                        is OnDeviceDownloadState.Verifying ->
                            stringResource(R.string.on_device_model_verifying)
                        is OnDeviceDownloadState.Failed ->
                            stringResource(R.string.on_device_download_failed)
                        is OnDeviceDownloadState.NotDownloaded ->
                            if (leftoverBytes > 0L) leftoverGb(leftoverBytes)
                            else stringResource(R.string.settings_on_device_model_not_downloaded)
                    }
                    SettingRow(
                        stringResource(R.string.settings_on_device_model),
                        subtitle,
                        icon = Icons.Outlined.Download
                    ) { onOpenSheet(SettingsSheet.ON_DEVICE_MODEL) }
                    SettingFootnote(stringResource(R.string.settings_on_device_accuracy_footer))
                } else if (leftoverBytes > 0L) {
                    // Upgraders who tried a download on an older build, then
                    // switched back to a cloud provider, still need a path to
                    // the leftover `.part` / old-named files.
                    HorizontalDivider()
                    SettingRow(
                        stringResource(R.string.settings_on_device_model),
                        leftoverGb(leftoverBytes),
                        icon = Icons.Outlined.Download
                    ) { onOpenSheet(SettingsSheet.ON_DEVICE_MODEL) }
                    SettingFootnote(
                        stringResource(R.string.on_device_model_leftover_footer, leftoverGb(leftoverBytes))
                    )
                }
    }
    SectionCard(title = stringResource(R.string.settings_section_ai_connection)) {
                val directoryMatch = ui.directoryEntry
                SettingRow(
                    stringResource(R.string.settings_ai_provider),
                    providerName,
                    icon = Icons.Outlined.SmartToy
                ) { onOpenSheet(SettingsSheet.AI_PROVIDER) }
                if (directoryMatch != null) {
                    SettingFootnote(ui.activeProfile?.baseUrl.orEmpty())
                    val context = LocalContext.current
                    val docsUrl = directoryMatch.docsUrl
                    TextButton(onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(docsUrl)))
                    }) { Text(stringResource(R.string.settings_custom_directory_docs)) }
                }
                HorizontalDivider()
                SettingRow(stringResource(R.string.settings_ai_model), ui.activeModel.ifEmpty { stringResource(R.string.settings_ai_model_unset) }, icon = Icons.Outlined.Tune) { onOpenSheet(SettingsSheet.AI_MODEL) }
                if (ui.activeProvider.requiresApiKey) {
                    HorizontalDivider()
                    // ✓/✗ mirrors the fresh key-test result from the key sheet.
                    val keySubtitle = ui.apiKeyMasked.ifEmpty { stringResource(R.string.settings_not_set) } +
                        when (ui.apiKeyTestOk) {
                            true -> "  ✓"
                            false -> "  ✗"
                            null -> ""
                        }
                    SettingRow(stringResource(R.string.settings_api_key), keySubtitle, icon = Icons.Outlined.Key) { onOpenSheet(SettingsSheet.API_KEY) }
                }
                if (directoryMatch == null && (ui.activeProvider.requiresCustomEndpoint || ui.activeProvider == AIProvider.OLLAMA)) {
                    HorizontalDivider()
                    SettingRow(
                        if (ui.activeProvider.requiresCustomEndpoint) stringResource(R.string.settings_base_url) else stringResource(R.string.settings_server_url),
                        ui.activeProfile?.baseUrl.orEmpty().ifEmpty { stringResource(R.string.settings_not_set) },
                        icon = Icons.Outlined.Link
                    ) { onOpenSheet(SettingsSheet.CUSTOM_BASE_URL) }
                    // Issue #8 follow-up: release builds allow cleartext only via this
                    // opt-in; the AI layer rejects http:// URLs while it is off.
                    HorizontalDivider()
                    ToggleRow(
                        stringResource(R.string.settings_ai_allow_insecure_http),
                        ui.allowInsecureHttp,
                        icon = Icons.Outlined.Warning,
                        onChange = { vm.setAllowInsecureHttp(it) }
                    )
                    SettingFootnote(stringResource(R.string.settings_ai_allow_insecure_http_footer))
                }
    }
    // The overrides card only carries per-provider slots and knobs; on-device
    // (and any provider with none of them) it would render as an empty titled
    // card, so it hides entirely there.
    if (ui.activeProvider != AIProvider.ON_DEVICE
        || OpenAICompatibleClient.usesReasoningEffort(ui.activeProvider)
        || (ui.activeProvider.usesConfigurableRequestTimeout && ui.directoryEntry == null)
    ) {
    SectionCard(title = stringResource(R.string.settings_section_ai_model_overrides)) {
                // Per-provider model slots and knobs, stored on the profile;
                // subtitles show the effective value. Max response length is not
                // a setting: every provider gets the built-in 4096 cap (a low cap
                // truncates JSON replies and reads like a model bug), and the
                // read timeout only applies to self-hosted endpoints — cloud
                // budgets are fixed cold-start windows
                // (AiHttp.effectiveReadTimeoutSeconds).
                val showVisionModel = ui.activeProvider != AIProvider.ON_DEVICE
                val showReasoningEffort = OpenAICompatibleClient.usesReasoningEffort(ui.activeProvider)
                val showReadTimeout = ui.activeProvider.usesConfigurableRequestTimeout && ui.directoryEntry == null
                // Per-feature model slots: routing is provider-generic
                // (resolveModelForRequest / coachSelectedModel), so any
                // non-on-device provider can pin a vision, a Coach, and a
                // meal-analysis model.
                if (showVisionModel) {
                    SettingRow(
                        stringResource(R.string.settings_ai_vision_model),
                        ui.activeProfile?.visionModel.orEmpty().ifEmpty { stringResource(R.string.settings_ai_vision_model_unset) },
                        icon = Icons.Outlined.Tune,
                    ) { onOpenSheet(SettingsSheet.VISION_MODEL) }
                    // Coach slot: same routing freedom, scoped to chat so a
                    // cheap model can log food while Coach stays on the good one.
                    HorizontalDivider()
                    SettingRow(
                        stringResource(R.string.settings_ai_coach_model),
                        ui.activeProfile?.coachModel.orEmpty().ifEmpty { stringResource(R.string.settings_ai_coach_model_unset) },
                        icon = Icons.Outlined.Tune,
                    ) { onOpenSheet(SettingsSheet.COACH_MODEL) }
                    // Meal-analysis slot (#148): the other half of the same
                    // trade — pin a cheap model for high-volume logging while
                    // Coach keeps the strong one.
                    HorizontalDivider()
                    SettingRow(
                        stringResource(R.string.settings_ai_analysis_model),
                        ui.activeProfile?.analysisModel.orEmpty().ifEmpty { stringResource(R.string.settings_ai_analysis_model_unset) },
                        icon = Icons.Outlined.Tune,
                    ) { onOpenSheet(SettingsSheet.ANALYSIS_MODEL) }
                }
                if (showReasoningEffort) {
                    if (showVisionModel) HorizontalDivider()
                    SettingRow(
                        stringResource(R.string.settings_ai_reasoning_effort),
                        stringResource(ui.openRouterReasoningEffort.displayNameRes),
                        icon = Icons.Outlined.Tune,
                    ) { onOpenSheet(SettingsSheet.AI_REASONING_EFFORT) }
                }
                if (showReadTimeout) {
                    if (showVisionModel || showReasoningEffort) HorizontalDivider()
                    val profileTimeout = ui.activeProfile?.readTimeoutSeconds
                    SettingRow(
                        stringResource(R.string.settings_ai_read_timeout),
                        if (profileTimeout == null) {
                            stringResource(R.string.settings_ai_timeout_default, ui.aiReadTimeoutSeconds)
                        } else {
                            stringResource(R.string.settings_ai_timeout_override, profileTimeout)
                        },
                        icon = Icons.Outlined.Speed
                    ) { onOpenSheet(SettingsSheet.AI_READ_TIMEOUT) }
                }
    }
    }
    SectionCard(title = stringResource(R.string.settings_section_ai_features)) {
                val showGoalTier = ui.activeProvider.usesConfigurableRequestTimeout
                val showGeminiSearch = ui.activeProvider == AIProvider.GEMINI
                val showFillMissing = FillGapsFeature.ENABLED && ui.aiFeaturesEnabled
                // #123: only the user-entered endpoints (Ollama / Custom
                // OpenAI-compatible) host models the AUTO tier rules can't
                // classify by name, so the manual override row shows there.
                if (showGoalTier) {
                    SettingRow(
                        stringResource(R.string.settings_goal_tier),
                        stringResource(ui.goalRecalcTier.displayNameRes),
                        icon = Icons.Outlined.Tune,
                    ) { onOpenSheet(SettingsSheet.GOAL_RECALC_TIER) }
                }
                if (showGeminiSearch) {
                    if (showGoalTier) HorizontalDivider()
                    ToggleRow(
                        stringResource(R.string.settings_gemini_google_search),
                        ui.geminiGoogleSearchEnabled,
                        icon = Icons.Outlined.Search,
                        onChange = { vm.setGeminiGoogleSearchEnabled(it) }
                    )
                    SettingFootnote(stringResource(R.string.settings_gemini_google_search_footer))
                }
                // AI fill-missing: reminders toggle (the forever opt-out) and
                // a stable entry point into the gaps sheet — always visible
                // while the feature is on, count shown as-is (incl. 0).
                if (showFillMissing) {
                    val gapScan by vm.container.fillGapsEngine.scan.collectAsStateWithLifecycle(initialValue = null)
                    val gapCount = gapScan?.count ?: 0
                    if (showGoalTier || showGeminiSearch) HorizontalDivider()
                    ToggleRow(
                        stringResource(R.string.settings_fill_missing_reminders),
                        ui.fillMissingRemindersEnabled,
                        icon = Icons.Outlined.Notifications,
                        onChange = { vm.setFillMissingRemindersEnabled(it) }
                    )
                    SettingFootnote(stringResource(R.string.settings_fill_missing_reminders_footer))
                    HorizontalDivider()
                    SettingRow(
                        stringResource(R.string.settings_fill_missing_row),
                        gapCount.toString(),
                        icon = Icons.Outlined.Tune
                    ) { onOpenSheet(SettingsSheet.FILL_GAPS) }
                }
    }
    if (confirmDeleteProfile) {
        AlertDialog(
            onDismissRequest = { confirmDeleteProfile = false },
            containerColor = glassDialogColor(MaterialTheme.colorScheme.surfaceContainerHigh),
            title = { Text(stringResource(R.string.settings_profile_delete)) },
            text = { Text(stringResource(R.string.settings_profile_delete_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteProfile = false
                    vm.deleteActiveProfile()
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteProfile = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
