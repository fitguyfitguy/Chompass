package app.chompass.ui.settings

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.LocalDining
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.AppContainer
import app.chompass.R
import app.chompass.models.ServingUnitInferenceMode
import app.chompass.services.offline.OfflineIndexPacks
import app.chompass.services.offline.OfflineIndexState
import app.chompass.ui.components.ChompassDialog
import app.chompass.ui.components.ChompassDialogActions

/**
 * Food & Entry settings: how logging behaves (units, sort, meal times), which
 * food databases search looks in, and how photo analysis works (note prompt,
 * constituents, serving size detection). Provider wiring lives in AI & Speech.
 */
private fun packTitleRes(packId: String): Int = when (packId) {
    OfflineIndexPacks.USDA_GTINS.id -> R.string.settings_offline_pack_usda_name
    else -> R.string.settings_offline_pack_offde_name
}

private fun packDescRes(packId: String): Int = when (packId) {
    OfflineIndexPacks.USDA_GTINS.id -> R.string.settings_offline_pack_usda_desc
    else -> R.string.settings_offline_pack_offde_desc
}

@Composable
private fun offlinePackStateLine(state: OfflineIndexState): String = when (state) {
    is OfflineIndexState.Downloading ->
        stringResource(R.string.settings_offline_pack_downloading, (state.progress * 100).toInt())
    is OfflineIndexState.Installed ->
        stringResource(R.string.settings_offline_pack_installed, state.version, state.bytes / (1024 * 1024))
    is OfflineIndexState.Failed -> stringResource(R.string.settings_offline_pack_failed)
    OfflineIndexState.NotDownloaded -> stringResource(R.string.settings_offline_pack_download)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodEntrySettingsScreen(
    container: AppContainer,
    nav: NavHostController? = null,
    onBack: () -> Unit,
) {
    val vm: SettingsViewModel = rememberSettingsViewModel(container, nav)
    val ui by vm.ui.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf<SettingsSheet?>(null) }
    var showDefaultGramsInfo by remember { mutableStateOf(false) }
    var showMealPlanningInfo by remember { mutableStateOf(false) }

    SettingsSubScreen(
        title = stringResource(R.string.settings_group_food),
        onBack = onBack,
    ) {
        Text(
            stringResource(R.string.settings_food_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SectionCard(title = stringResource(R.string.settings_food_section_logging)) {
            ToggleRowWithInfo(
                label = stringResource(R.string.settings_default_to_grams),
                checked = ui.preferGramsByDefault,
                icon = Icons.Outlined.LocalDining,
                onInfo = { showDefaultGramsInfo = true },
                onChange = vm::setPreferGramsByDefault
            )
            HorizontalDivider()
            SettingRow(
                stringResource(R.string.settings_food_log_sort),
                stringResource(ui.foodLogSortOrder.displayNameRes),
                icon = Icons.Filled.UnfoldMore
            ) { sheet = SettingsSheet.FOOD_LOG_SORT }
            HorizontalDivider()
            ToggleRow(
                stringResource(R.string.settings_meal_times_enabled),
                checked = ui.mealTimesEnabled,
                icon = Icons.Outlined.Schedule,
                onChange = vm::setMealTimesEnabled,
            )
            HorizontalDivider()
            ToggleRowWithInfo(
                label = stringResource(R.string.settings_meal_planning),
                checked = ui.mealPlanningEnabled,
                icon = Icons.Outlined.EventAvailable,
                onInfo = { showMealPlanningInfo = true },
                onChange = vm::setMealPlanningEnabled,
            )
            if (ui.mealTimesEnabled) {
                HorizontalDivider()
                SettingRow(
                    stringResource(R.string.settings_meals),
                    stringResource(R.string.settings_meals_description),
                    icon = Icons.Outlined.Schedule,
                ) { sheet = SettingsSheet.MEAL_TIMES }
            }
        }

        SectionCard(title = stringResource(R.string.settings_food_section_photo)) {
            ToggleRow(
                stringResource(R.string.settings_photo_note_prompt),
                checked = !ui.skipPhotoNotePrompt,
                icon = Icons.Outlined.Notes,
                onChange = { vm.setAskPhotoNotePrompt(it) }
            )
            SettingFootnote(stringResource(R.string.settings_photo_note_prompt_footer))
            HorizontalDivider()
            val constituentsAvailable = ui.activeProvider != app.chompass.models.AIProvider.ON_DEVICE
            ToggleRow(
                stringResource(R.string.settings_meal_constituents),
                checked = constituentsAvailable && ui.mealConstituentsEnabled,
                icon = Icons.Outlined.Restaurant,
                enabled = constituentsAvailable,
                onChange = { vm.setMealConstituentsEnabled(it) }
            )
            SettingFootnote(
                stringResource(
                    if (constituentsAvailable) {
                        R.string.settings_meal_constituents_footer
                    } else {
                        R.string.settings_meal_constituents_footer_on_device
                    },
                ),
            )
        }

        // Labels and the section title are the same resources the Add Food
        // search sheet badges its rows with, so a toggle here reads as the exact
        // source the user saw in the results list.
        SectionCard(title = stringResource(R.string.food_search_sheet_title)) {
            ToggleRow(
                stringResource(R.string.food_search_source_off),
                checked = ui.foodSearchOpenFoodFactsEnabled,
                icon = Icons.Outlined.Public,
                onChange = vm::setFoodSearchOpenFoodFactsEnabled,
            )
            HorizontalDivider()
            ToggleRow(
                stringResource(R.string.food_search_source_usda),
                checked = ui.foodSearchUsdaEnabled,
                icon = Icons.Outlined.Storage,
                onChange = vm::setFoodSearchUsdaEnabled,
            )
            HorizontalDivider()
            ToggleRow(
                stringResource(R.string.food_search_source_swiss),
                checked = ui.foodSearchSwissEnabled,
                icon = Icons.Outlined.Storage,
                onChange = vm::setFoodSearchSwissEnabled,
            )
        }

        // Downloadable offline barcode packs (Codeberg WP5): the barcode
        // lookup chain consults them when OFF can't answer. Tap downloads an
        // absent pack; tapping an installed pack removes it.
        val offlineIndexStates by container.offlineIndexManager.states.collectAsStateWithLifecycle()
        SectionCard(title = stringResource(R.string.settings_offline_index_section)) {
            OfflineIndexPacks.ALL.forEachIndexed { index, pack ->
                if (index > 0) HorizontalDivider()
                val state = offlineIndexStates[pack.id] ?: OfflineIndexState.NotDownloaded
                SettingRow(
                    label = stringResource(packTitleRes(pack.id)),
                    value = offlinePackStateLine(state),
                    icon = Icons.Outlined.Storage,
                ) {
                    when (state) {
                        is OfflineIndexState.Installed -> vm.removeOfflinePack(pack.id)
                        else -> vm.downloadOfflinePack(pack.id)
                    }
                }
                SettingFootnote(stringResource(packDescRes(pack.id)))
            }
            HorizontalDivider()
            ToggleRow(
                stringResource(R.string.settings_offline_index_wifi_only),
                checked = ui.offlineIndexWifiOnly,
                icon = Icons.Outlined.Wifi,
                onChange = vm::setOfflineIndexWifiOnly,
            )
            SettingFootnote(stringResource(R.string.settings_offline_index_wifi_only_desc))
            SettingFootnote(stringResource(R.string.settings_offline_index_license_footer))
        }

        SectionCard(title = stringResource(R.string.settings_food_section_serving)) {
            SettingRow(
                stringResource(R.string.settings_serving_unit_mode),
                stringResource(ui.servingUnitInferenceMode.displayNameRes),
                icon = Icons.Outlined.Tune
            ) { sheet = SettingsSheet.SERVING_UNIT_MODE }
            if (ui.servingUnitInferenceMode == ServingUnitInferenceMode.HEURISTIC) {
                HorizontalDivider()
                SettingRow(
                    stringResource(R.string.settings_serving_unit_heuristics),
                    stringResource(R.string.settings_tap_to_edit),
                    icon = Icons.Outlined.Tune
                ) { sheet = SettingsSheet.SERVING_UNIT_HEURISTICS }
            }
            HorizontalDivider()
            SettingRow(
                stringResource(R.string.settings_serving_wheel_step),
                stringResource(R.string.settings_serving_wheel_step_option, ui.servingWheelStep.grams),
                icon = Icons.Outlined.Tune
            ) { sheet = SettingsSheet.SERVING_WHEEL_STEP }
        }

        Spacer(Modifier.height(4.dp))
    }

    sheet?.let { s ->
        SettingsSheets(
            sheet = s,
            ui = ui,
            vm = vm,
            onDismiss = { sheet = null },
            onInvalidGoalWeight = {},
            onRebalanceBlocked = {},
        )
    }

    if (showDefaultGramsInfo) {
        ChompassDialog(onDismissRequest = { showDefaultGramsInfo = false }) {
            Text(stringResource(R.string.settings_default_to_grams), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.settings_default_to_grams_info),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ChompassDialogActions(
                primaryText = stringResource(R.string.action_ok),
                onPrimary = { showDefaultGramsInfo = false }
            )
        }
    }
    if (showMealPlanningInfo) {
        ChompassDialog(onDismissRequest = { showMealPlanningInfo = false }) {
            Text(stringResource(R.string.settings_meal_planning), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.settings_meal_planning_info),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ChompassDialogActions(
                primaryText = stringResource(R.string.action_ok),
                onPrimary = { showMealPlanningInfo = false }
            )
        }
    }
}
