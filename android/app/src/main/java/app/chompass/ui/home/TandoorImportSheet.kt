package app.chompass.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.chompass.AppContainer
import app.chompass.R
import app.chompass.services.ai.AiError
import app.chompass.services.ai.userMessage
import app.chompass.models.FoodEntry
import app.chompass.models.LocaleFormat
import app.chompass.models.FoodSource
import app.chompass.models.MealCatalog
import app.chompass.models.MealType
import app.chompass.services.tandoor.TandoorClient
import app.chompass.services.tandoor.TandoorMealPlan
import app.chompass.services.tandoor.TandoorMealPlanMapper
import app.chompass.services.tandoor.TandoorRecipeMapper
import app.chompass.services.tandoor.TandoorRecipeSummary
import app.chompass.ui.components.ChompassBottomSheet
import app.chompass.ui.components.ChompassSegmentedTabs
import app.chompass.ui.components.ChompassSheetLazyColumn
import app.chompass.ui.components.rememberChompassSheetState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TandoorImportSheet(
    container: AppContainer,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val state = rememberChompassSheetState()
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var recipes by remember { mutableStateOf<List<TandoorRecipeSummary>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var importedCount by remember { mutableStateOf<Int?>(null) }
    var importedAsPlans by remember { mutableStateOf(false) }
    var mealPlanMode by remember { mutableStateOf(false) }
    var planRangeDays by remember { mutableStateOf(TANDOOR_PLAN_WEEK_DAYS) }
    var mealPlans by remember { mutableStateOf<List<TandoorMealPlan>>(emptyList()) }
    var selectedPlans by remember { mutableStateOf<Set<Int>>(emptySet()) }

    LaunchedEffect(Unit) {
        host = container.prefs.tandoorBaseUrl.first()
        token = container.keyStore.tandoorToken().orEmpty()
    }

    val allowInsecure = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        allowInsecure.value = container.prefs.allowInsecureHttp.first()
    }

    fun persistCredentials() {
        scope.launch {
            container.prefs.setTandoorBaseUrl(host)
            container.keyStore.setTandoorToken(token)
        }
    }

    ChompassBottomSheet(
        onDismiss = onDismiss,
        sheetState = state,
    ) {
        SheetReviewToolbar(
            title = stringResource(R.string.tandoor_import_title),
            onCancel = onDismiss,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        ) {
            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text(stringResource(R.string.tandoor_host_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text(stringResource(R.string.mealie_token_label)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
            )
            Spacer(Modifier.height(8.dp))
            ChompassSegmentedTabs(
                options = listOf(TandoorImportMode.RECIPES, TandoorImportMode.MEAL_PLANS),
                selected = if (mealPlanMode) TandoorImportMode.MEAL_PLANS else TandoorImportMode.RECIPES,
                onSelect = { mode ->
                    mealPlanMode = mode == TandoorImportMode.MEAL_PLANS
                    recipes = emptyList()
                    selected = emptySet()
                    mealPlans = emptyList()
                    selectedPlans = emptySet()
                    importedCount = null
                    status = null
                },
                label = { mode ->
                    stringResource(
                        if (mode == TandoorImportMode.MEAL_PLANS) R.string.tandoor_mode_meal_plans else R.string.tandoor_mode_recipes,
                    )
                },
            )
            if (mealPlanMode) {
                Spacer(Modifier.height(8.dp))
                ChompassSegmentedTabs(
                    options = listOf(TANDOOR_PLAN_WEEK_DAYS, TANDOOR_PLAN_RANGE_DAYS),
                    selected = planRangeDays,
                    onSelect = { days ->
                        planRangeDays = days
                        mealPlans = emptyList()
                        selectedPlans = emptySet()
                    },
                    label = { days ->
                        stringResource(
                            if (days == TANDOOR_PLAN_WEEK_DAYS) R.string.tandoor_plan_range_week else R.string.tandoor_plan_range_30_days,
                        )
                    },
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    enabled = !busy && host.isNotBlank() && token.isNotBlank(),
                    onClick = {
                        persistCredentials()
                        busy = true
                        status = null
                        importedCount = null
                        scope.launch {
                            if (mealPlanMode) {
                                val result = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val today = LocalDate.now()
                                        TandoorClient.listMealPlans(
                                            host,
                                            token,
                                            allowInsecure.value,
                                            today,
                                            today.plusDays(planRangeDays.toLong() - 1),
                                        )
                                    }
                                }
                                busy = false
                                result.onSuccess { plans ->
                                    mealPlans = plans
                                    selectedPlans = plans.map { it.id }.toSet()
                                    status = null
                                }.onFailure { err ->
                                    mealPlans = emptyList()
                                    selectedPlans = emptySet()
                                    status = (err as? AiError)?.userMessage(ctx) ?: ctx.getString(R.string.error_unknown)
                                }
                            } else {
                                val result = withContext(Dispatchers.IO) {
                                    runCatching {
                                        TandoorClient.listRecipes(host, token, allowInsecure.value)
                                    }
                                }
                                busy = false
                                result.onSuccess { list ->
                                    recipes = list
                                    selected = list.map { it.id }.toSet()
                                    status = null
                                }.onFailure { err ->
                                    recipes = emptyList()
                                    selected = emptySet()
                                    status = (err as? AiError)?.userMessage(ctx) ?: ctx.getString(R.string.error_unknown)
                                }
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.mealie_test_connection))
                }
                if (mealPlanMode && mealPlans.isNotEmpty()) {
                    val allSelected = selectedPlans.size == mealPlans.size
                    TextButton(onClick = {
                        selectedPlans = if (allSelected) emptySet() else mealPlans.map { it.id }.toSet()
                    }) {
                        Text(
                            if (allSelected) stringResource(R.string.mealie_select_none)
                            else stringResource(R.string.mealie_select_all),
                        )
                    }
                } else if (!mealPlanMode && recipes.isNotEmpty()) {
                    TextButton(onClick = {
                        selected = if (selected.size == recipes.size) emptySet() else recipes.map { it.id }.toSet()
                    }) {
                        Text(
                            if (selected.size == recipes.size) stringResource(R.string.mealie_select_none)
                            else stringResource(R.string.mealie_select_all),
                        )
                    }
                }
            }
            status?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            importedCount?.let { count ->
                Text(
                    stringResource(
                        if (importedAsPlans) R.string.tandoor_imported_plans_format else R.string.mealie_imported_format,
                        count,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            if (!mealPlanMode && recipes.isNotEmpty()) {
                val listState = rememberLazyListState()
                ChompassSheetLazyColumn(
                    listState = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                ) {
                    items(recipes, key = { it.id }) { item ->
                        val checked = item.id in selected
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (checked) selected - item.id else selected + item.id
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selected = if (it) selected + item.id else selected - item.id
                                },
                            )
                            Text(
                                item.name,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                SheetStickyPrimaryBar(
                    primaryLabel = if (busy) {
                        stringResource(R.string.mealie_importing)
                    } else {
                        stringResource(R.string.mealie_import_n_format, selected.size)
                    },
                    onPrimary = {
                        persistCredentials()
                        val ids = selected.toList()
                        if (ids.isEmpty()) return@SheetStickyPrimaryBar
                        busy = true
                        status = null
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    val mapped = ids.mapNotNull { id ->
                                        TandoorClient.getRecipe(host, token, id, allowInsecure.value)
                                    }
                                    container.recipeRepository.upsertRecipes(mapped)
                                    mapped.size
                                }
                            }
                            busy = false
                            result.onSuccess { count ->
                                importedCount = count
                                importedAsPlans = false
                            }.onFailure { err ->
                                status = (err as? AiError)?.userMessage(ctx) ?: ctx.getString(R.string.error_unknown)
                            }
                        }
                    },
                    primaryEnabled = !busy && selected.isNotEmpty(),
                )
            }
            if (mealPlanMode && mealPlans.isNotEmpty()) {
                val listState = rememberLazyListState()
                val dateFmt = remember { LocaleFormat.shortDate() }
                ChompassSheetLazyColumn(
                    listState = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                ) {
                    items(mealPlans, key = { it.id }) { item ->
                        val checked = item.id in selectedPlans
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedPlans = if (checked) selectedPlans - item.id else selectedPlans + item.id
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedPlans = if (it) selectedPlans + item.id else selectedPlans - item.id
                                },
                            )
                            Text(
                                item.label,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                item.fromDate.format(dateFmt),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                SheetStickyPrimaryBar(
                    primaryLabel = if (busy) {
                        stringResource(R.string.mealie_importing)
                    } else {
                        stringResource(R.string.tandoor_import_plans_format, selectedPlans.size)
                    },
                    onPrimary = {
                        persistCredentials()
                        val chosen = mealPlans.filter { it.id in selectedPlans }
                        if (chosen.isEmpty()) return@SheetStickyPrimaryBar
                        val rangeDays = planRangeDays
                        busy = true
                        status = null
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    importTandoorMealPlans(container, host, token, allowInsecure.value, chosen, rangeDays)
                                }
                            }
                            busy = false
                            result.onSuccess { count ->
                                importedCount = count
                                importedAsPlans = true
                            }.onFailure { err ->
                                status = (err as? AiError)?.userMessage(ctx) ?: ctx.getString(R.string.error_unknown)
                            }
                        }
                    },
                    primaryEnabled = !busy && selectedPlans.isNotEmpty(),
                )
            }
        }
    }
}

private enum class TandoorImportMode {
    RECIPES,
    MEAL_PLANS,
}

private const val TANDOOR_PLAN_WEEK_DAYS = 7
private const val TANDOOR_PLAN_RANGE_DAYS = 30

private fun tandoorPlanSlot(plan: TandoorMealPlan, catalog: MealCatalog): String =
    plan.mealTypeTime?.let { catalog.mealIdAt(it) }
        ?: MealType.fromId(plan.mealTypeName)?.id
        ?: plan.fromTime?.takeIf { it != LocalTime.MIDNIGHT }?.let { catalog.mealIdAt(it) }
        ?: MealType.OTHER.id

private suspend fun importTandoorMealPlans(
    container: AppContainer,
    host: String,
    token: String,
    allowInsecureHttp: Boolean,
    chosen: List<TandoorMealPlan>,
    rangeDays: Int,
): Int {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val range = today..today.plusDays(rangeDays.toLong() - 1)
    val fetched = chosen.mapNotNull { it.recipeId }.distinct().mapNotNull { id ->
        TandoorClient.getRecipe(host, token, id, allowInsecureHttp)
    }
    if (fetched.isNotEmpty()) container.recipeRepository.upsertRecipes(fetched)
    val recipeBySource = fetched.mapNotNull { recipe -> recipe.source?.let { it to recipe } }.toMap()
    val catalog = container.prefs.mealCatalog.first()
    val existingIds = container.prefs.foodEntries.first().map { it.id }.toSet()
    val entries = ArrayList<FoodEntry>()
    val addedIds = HashSet(existingIds)
    for (plan in chosen) {
        val slot = tandoorPlanSlot(plan, catalog)
        val timeOverride = plan.mealTypeTime ?: plan.fromTime?.takeIf { it != LocalTime.MIDNIGHT }
        val note = plan.note.takeIf { it.isNotBlank() }
        val recipe = plan.recipeId?.let { recipeBySource[TandoorRecipeMapper.sourceForId(it, host)] }
        for (date in plan.datesIn(range)) {
            val entryId = TandoorMealPlanMapper.entryIdFor(plan.id, date, host)
            if (!addedIds.add(entryId)) continue
            val timestamp = timestampForLogging(date, Instant.now(), zone, timeOverride)
            val entry = if (recipe != null) {
                recipe.toNamedMealEntry(timestamp, slot).copy(
                    id = entryId,
                    name = plan.label,
                    planned = true,
                    customNote = note,
                )
            } else {
                FoodEntry(
                    id = entryId,
                    name = plan.label,
                    calories = 0,
                    protein = 0.0,
                    carbs = 0.0,
                    fat = 0.0,
                    timestamp = timestamp,
                    source = FoodSource.MANUAL,
                    mealType = slot,
                    customNote = note,
                    planned = true,
                )
            }
            entries += entry
        }
    }
    container.foodRepository.addEntries(entries, writeHealth = false)
    return entries.size
}
