package app.chompass.ui.home

import androidx.compose.foundation.layout.FlowRow
import app.chompass.ui.components.ChompassSegmentedTabs
import app.chompass.ui.components.pressScale
import app.chompass.ui.components.ChompassSheetLazyColumn
import app.chompass.ui.components.ChompassBottomSheet
import app.chompass.ui.components.rememberChompassSheetState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.res.stringResource
import app.chompass.R
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import app.chompass.AppContainer
import app.chompass.data.FrequentFoodGroup
import app.chompass.data.MealFamilies
import app.chompass.data.SavedMealsSort
import app.chompass.data.SavedRowsContext
import app.chompass.data.collapseFamilies
import app.chompass.data.filterHistoryTemplates
import app.chompass.data.sortHistoryTemplates
import app.chompass.data.usualFirst
import app.chompass.data.usualTimeNow
import app.chompass.models.FoodEntry
import app.chompass.models.Recipe
import app.chompass.services.FoodImageStore
import app.chompass.ui.components.MacroChip
import app.chompass.ui.components.energyText
import app.chompass.ui.components.SheetSnackbarBox
import app.chompass.ui.components.rememberFoodThumbnail
import app.chompass.ui.components.isDarkTheme
import app.chompass.ui.theme.MacroKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle

enum class SavedTab { RECENTS, FREQUENT, FAVORITES, RECIPES }

/**
 * Verbatim port of `RecentsView` in
 * ios/calorietracker/Views/RecentsView.swift.
 *
 * Layout:
 *   - "Saved Meals" navigationTitle (Title Case, inline)
 *   - segmented Picker: Recents / Frequent / Favorites (pink-tinted selection)
 *   - per segment: List of `SavedMealRow` (56dp thumb · name + heart · pink kcal +
 *     optional subtitle · 3 macro tag pills · trailing plus.circle.fill log button)
 *   - per-segment empty state: 32sp pink-tinted icon + secondary message text
 *
 * Favorites segment additionally supports:
 *   - swipe-left to unfavorite
 *   - long-press the drag handle and slide vertically to reorder. Drag delta
 *     is converted to an index offset using a fixed row pitch — favorites
 *     lists are short so an estimated pitch is accurate enough.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedMealsSheet(
    container: AppContainer,
    initialTab: SavedTab? = null,
    onDismiss: () -> Unit,
    onRelogEntry: (FoodEntry) -> Unit,
    onLogEntry: (FoodEntry) -> Unit,
    onLogRecipe: (Recipe) -> Unit = {},
    /** Opens the Change sheet for a saved food; nothing is logged yet. */
    onChangeEntry: (FoodEntry) -> Unit = {},
    onChangeRecipe: (Recipe) -> Unit = {},
    onEditRecipe: (Recipe) -> Unit = {},
    onCreateRecipe: () -> Unit = {},
    /** Codeberg #66: open the favorite editor for a stored favorite. */
    onEditFavorite: (FoodEntry) -> Unit = {},
    /** Deletes at once; the host offers Undo through [snackbarHostState]. */
    onDeleteRecipe: (Recipe) -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    /** Log time picked on Home; null ranks "Usual at this time" for the clock. */
    logTime: LocalTime? = null,
) {
    val state = rememberChompassSheetState()
    val scope = rememberCoroutineScope()

    // Restore the last-selected segment from DataStore so reopening the sheet
    // remembers whether the user was on Recents / Frequent / Favorites.
    // Restored
    // exactly once, up front: keying the live tab on the DataStore stream let
    // a late emission land after the user had already switched segments and
    // yank them back to the persisted one (bounce to "Zuletzt").
    var userPickedTab by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(initialTab ?: SavedTab.RECENTS) }
    var recentsSort by remember { mutableStateOf(SavedMealsSort.RECENT) }
    var showMealieImport by remember { mutableStateOf(false) }
    var showTandoorImport by remember { mutableStateOf(false) }
    var showImportMenu by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        recentsSort = SavedMealsSort.fromPref(container.prefs.lastSavedMealsSort.first())
        if (initialTab != null) return@LaunchedEffect
        val persisted = container.prefs.lastSavedMealsSegment.first()
        if (!userPickedTab) {
            tab = runCatching { SavedTab.valueOf(persisted) }.getOrDefault(SavedTab.RECENTS)
        }
    }
    var frequent by remember { mutableStateOf<List<FrequentFoodGroup>>(emptyList()) }
    // All-time diary collapse: Recents default list and Frequent search merge.
    var historyTemplates by remember { mutableStateOf<List<FoodEntry>>(emptyList()) }
    var rowsContext by remember { mutableStateOf<SavedRowsContext?>(null) }
    // Collapsed variants the user opened, by food key.
    var expandedRows by remember(tab) { mutableStateOf(emptySet<String>()) }

    // Favorites are a reactive Flow now (ordered list of FoodEntry copies),
    // so the UI updates as soon as toggleFavorite/moveFavorite writes back.
    val favorites by container.foodRepository.favorites.collectAsStateWithLifecycle(initialValue = emptyList())
    val favKeys by container.foodRepository.favoriteKeys.collectAsStateWithLifecycle(initialValue = emptySet())
    val recipes by container.recipeRepository.recipes.collectAsStateWithLifecycle(initialValue = emptyList())

    // Per-tab search query — substring + case-insensitive match against
    // entry.name (or group.template.name for Frequent). Resets when the user
    // switches segments since the same word almost never matches across all
    // three contexts and the empty list reads as "your data vanished".
    var searchQuery by remember(tab) { mutableStateOf("") }
    val isSearching = searchQuery.isNotBlank()
    val filteredFrequent = remember(frequent, searchQuery) {
        if (searchQuery.isBlank()) frequent
        else frequent.filter { it.template.name.contains(searchQuery.trim(), ignoreCase = true) }
    }
    val filteredFavorites = remember(favorites, searchQuery) {
        if (searchQuery.isBlank()) favorites
        else favorites.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
    }
    val filteredRecipes = remember(recipes, searchQuery) {
        if (searchQuery.isBlank()) recipes
        else recipes.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
    }
    val historyMatches = remember(historyTemplates, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) emptyList()
        else historyTemplates.filter { it.name.contains(q, ignoreCase = true) }
    }
    val displayedRecents = remember(historyTemplates, searchQuery, recentsSort) {
        sortHistoryTemplates(filterHistoryTemplates(historyTemplates, searchQuery), recentsSort)
    }
    val mergedFilteredFrequent = remember(filteredFrequent, historyMatches) {
        if (historyMatches.isEmpty()) filteredFrequent
        else {
            val seen = filteredFrequent.mapTo(mutableSetOf()) { it.template.favoriteKey }
            // count 0 = match from all-time history, outside the 90-day window.
            filteredFrequent + historyMatches
                .filter { seen.add(it.favoriteKey) }
                .map { FrequentFoodGroup(template = it, count = 0) }
        }
    }

    // One row per meal family. A search keeps every variant as its own row.
    val recentLines = remember(displayedRecents, rowsContext, isSearching, recentsSort, logTime, expandedRows) {
        val families = rowsContext?.families?.takeUnless { isSearching } ?: MealFamilies()
        val groups = collapseFamilies(displayedRecents, families) { it.favoriteKey }
        val ordered = if (isSearching || recentsSort != SavedMealsSort.RECENT) {
            groups
        } else {
            usualFirst(groups, usualTimeNow(logTime)) { rowsContext?.recentLogs?.get(it.favoriteKey).orEmpty() }
        }
        savedRowLines(ordered, expandedRows) { it.favoriteKey }
    }
    val frequentLines = remember(mergedFilteredFrequent, rowsContext, isSearching, expandedRows) {
        val families = rowsContext?.families?.takeUnless { isSearching } ?: MealFamilies()
        val groups = collapseFamilies(mergedFilteredFrequent, families) { it.template.favoriteKey }
        val ordered = if (isSearching) groups else groups.sortedByDescending { g -> g.members.sumOf { it.count } }
        savedRowLines(ordered, expandedRows) { it.template.favoriteKey }
    }
    fun toggleVariants(key: String) {
        expandedRows = if (key in expandedRows) expandedRows - key else expandedRows + key
    }

    // Run the legacy → ordered favorites migration once on mount so existing
    // users see their previous favorites in the new ordered list.
    LaunchedEffect(Unit) { container.foodRepository.migratedFavorites() }

    LaunchedEffect(tab, favKeys) {
        when (tab) {
            SavedTab.RECENTS -> {
                // Before the rows, so they do not regroup after they appear.
                rowsContext = container.foodRepository.savedRowsContext()
                historyTemplates = withContext(Dispatchers.Default) {
                    container.foodRepository.historyTemplates()
                }
            }
            SavedTab.FREQUENT -> {
                rowsContext = container.foodRepository.savedRowsContext()
                frequent = container.foodRepository.frequent()
                historyTemplates = withContext(Dispatchers.Default) {
                    container.foodRepository.historyTemplates()
                }
            }
            SavedTab.FAVORITES -> Unit  // driven by `favorites` Flow above
            SavedTab.RECIPES -> Unit    // driven by `recipes` Flow above
        }
    }
    val isDark = isDarkTheme()
    val sheetSurface = MaterialTheme.colorScheme.surfaceContainerLow
    val searchSurface = if (isDark) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)

    ChompassBottomSheet(
        onDismiss = onDismiss,
        sheetState = state,
        containerColor = sheetSurface,
    ) {
        SheetSnackbarBox(snackbarHostState) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                when (tab) {
                    SavedTab.RECENTS -> stringResource(R.string.saved_meals_tab_recents)
                    SavedTab.FREQUENT -> stringResource(R.string.saved_meals_tab_frequent)
                    SavedTab.FAVORITES -> stringResource(R.string.saved_meals_tab_favorites)
                    SavedTab.RECIPES -> stringResource(R.string.saved_meals_tab_recipes)
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            SegmentedTabs(selected = tab, onSelect = { newTab ->
                userPickedTab = true
                tab = newTab
                scope.launch { container.prefs.setLastSavedMealsSegment(newTab.name) }
            })
            Spacer(Modifier.height(12.dp))

            // Search field — filters whichever tab is active. Substring match,
            // case-insensitive. Reset on tab switch via remember(tab) above.
            androidx.compose.material3.OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.saved_meals_search_placeholder)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = {
                    Icon(Icons.Outlined.Search, contentDescription = null)
                },
                trailingIcon = if (isSearching) {
                    {
                        androidx.compose.material3.IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = null)
                        }
                    }
                } else null,
                shape = MaterialTheme.shapes.medium,
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = searchSurface,
                    unfocusedContainerColor = searchSurface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.34f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.16f else 0.12f)
                )
            )
            if (tab == SavedTab.RECENTS) {
                Spacer(Modifier.height(8.dp))
                RecentsSortChips(
                    selected = recentsSort,
                    onSelect = { next ->
                        recentsSort = next
                        scope.launch { container.prefs.setLastSavedMealsSort(next.prefValue) }
                    },
                )
            }
            Spacer(Modifier.height(16.dp))

            when (tab) {
                SavedTab.RECENTS -> {
                    if (displayedRecents.isEmpty()) {
                        val msg = if (isSearching) stringResource(R.string.saved_meals_no_match)
                                  else stringResource(R.string.saved_meals_no_logs)
                        EmptyState(icon = if (isSearching) Icons.Outlined.Search else Icons.Outlined.Schedule, text = msg)
                    } else {
                        SavedList(items = recentLines) { line ->
                            val entry = line.item
                            SavedMealRow(
                                entry = entry,
                                isFavorite = entry.favoriteKey in favKeys,
                                subtitle = if (line.group.usualNow && !line.isVariant) {
                                    stringResource(R.string.saved_row_usual_now)
                                } else {
                                    null
                                },
                                onChange = { onChangeEntry(entry) },
                                isVariant = line.isVariant,
                                variantCount = if (line.isVariant) 0 else line.group.variants.size,
                                variantsExpanded = entry.favoriteKey in expandedRows,
                                onToggleVariants = { toggleVariants(entry.favoriteKey) },
                                imageStore = container.imageStore,
                                onClick = { onLogEntry(entry); onDismiss() },
                                onLongClick = { onRelogEntry(entry); onDismiss() },
                                onLog = { onLogEntry(entry); onDismiss() },
                            )
                        }
                    }
                }
                SavedTab.FREQUENT -> {
                    if (mergedFilteredFrequent.isEmpty()) {
                        val msg = if (isSearching) stringResource(R.string.saved_meals_no_match)
                                  else stringResource(R.string.saved_meals_no_logs)
                        EmptyState(icon = if (isSearching) Icons.Outlined.Search else Icons.Outlined.Refresh, text = msg)
                    } else {
                        SavedList(items = frequentLines) { line ->
                            val group = line.item
                            // A collapsed row counts all its variants.
                            val count = if (line.isVariant || group.template.favoriteKey in expandedRows) {
                                group.count
                            } else {
                                line.group.members.sumOf { it.count }
                            }
                            SavedMealRow(
                                entry = group.template,
                                isFavorite = group.template.favoriteKey in favKeys,
                                // count 0 = all-time history match outside the 90-day window.
                                subtitle = if (count > 0) {
                                    stringResource(R.string.saved_meals_count_format, count)
                                } else {
                                    null
                                },
                                onChange = { onChangeEntry(group.template) },
                                isVariant = line.isVariant,
                                variantCount = if (line.isVariant) 0 else line.group.variants.size,
                                variantsExpanded = group.template.favoriteKey in expandedRows,
                                onToggleVariants = { toggleVariants(group.template.favoriteKey) },
                                imageStore = container.imageStore,
                                onClick = { onLogEntry(group.template); onDismiss() },
                                onLongClick = { onRelogEntry(group.template); onDismiss() },
                                onLog = { onLogEntry(group.template); onDismiss() },
                            )
                        }
                    }
                }
                SavedTab.FAVORITES -> {
                    if (favorites.isEmpty()) {
                        EmptyState(
                            icon = Icons.Outlined.Favorite,
                            text = stringResource(R.string.saved_meals_no_favorites)
                        )
                    } else if (filteredFavorites.isEmpty()) {
                        EmptyState(icon = Icons.Outlined.Search, text = stringResource(R.string.saved_meals_no_match))
                    } else if (isSearching) {
                        // Drag-to-reorder is hidden during search since the
                        // filtered indices don't map back to the unfiltered
                        // favorites array — letting reorder run on a filtered
                        // list would silently swap the wrong items. Editing
                        // still works: it targets the entry, not an index.
                        SavedList(items = filteredFavorites) { entry ->
                            SavedMealRow(
                                entry = entry,
                                isFavorite = true,
                                subtitle = null,
                                onChange = { onChangeEntry(entry) },
                                imageStore = container.imageStore,
                                onClick = { onLogEntry(entry); onDismiss() },
                                onLongClick = { onRelogEntry(entry); onDismiss() },
                                trailing = {
                                    IconButton(
                                        onClick = { onEditFavorite(entry) },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.Edit,
                                            contentDescription = stringResource(R.string.cd_edit_favorite),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                },
                                onLog = { onLogEntry(entry); onDismiss() },
                            )
                        }
                    } else {
                        FavoritesReorderableList(
                            favorites = favorites,
                            imageStore = container.imageStore,
                            onTap = { entry -> onRelogEntry(entry); onDismiss() },
                            onLog = { entry -> onLogEntry(entry); onDismiss() },
                            onEdit = onEditFavorite,
                            onChange = onChangeEntry,
                            onRemove = { entry ->
                                scope.launch { container.foodRepository.toggleFavorite(entry) }
                            },
                            onMove = { from, to ->
                                scope.launch { container.foodRepository.moveFavorite(from, to) }
                            }
                        )
                    }
                }
                SavedTab.RECIPES -> {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Box {
                            androidx.compose.material3.IconButton(onClick = { showImportMenu = true }) {
                                Icon(
                                    Icons.Outlined.Download,
                                    contentDescription = stringResource(R.string.cd_import_recipes),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            SheetGlassDropdownMenu(
                                expanded = showImportMenu,
                                onDismissRequest = { showImportMenu = false },
                            ) {
                                SheetGlassDropdownMenuItem(
                                    label = stringResource(R.string.cd_import_mealie),
                                    leadingIcon = Icons.Outlined.Download,
                                ) { showImportMenu = false; showMealieImport = true }
                                SheetGlassDropdownMenuItem(
                                    label = stringResource(R.string.cd_import_tandoor),
                                    leadingIcon = Icons.Outlined.Download,
                                ) { showImportMenu = false; showTandoorImport = true }
                            }
                        }
                        androidx.compose.material3.IconButton(onClick = onCreateRecipe) {
                            Icon(
                                Icons.Filled.AddCircle,
                                contentDescription = stringResource(R.string.cd_new_recipe),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (filteredRecipes.isEmpty()) {
                        val msg = if (isSearching) stringResource(R.string.saved_meals_no_match)
                                  else stringResource(R.string.saved_meals_no_recipes)
                        EmptyState(icon = if (isSearching) Icons.Outlined.Search else Icons.Filled.Restaurant, text = msg)
                    } else {
                        SavedList(items = filteredRecipes) { recipe ->
                            RecipeRow(
                                recipe = recipe,
                                imageStore = container.imageStore,
                                onLog = { onLogRecipe(recipe); onDismiss() },
                                onChange = { onChangeRecipe(recipe) },
                                onEdit = { onEditRecipe(recipe) },
                                onDelete = { onDeleteRecipe(recipe) }
                            )
                        }
                    }
                }
            }
        }
        }
    }
    if (showMealieImport) {
        MealieImportSheet(
            container = container,
            onDismiss = { showMealieImport = false },
        )
    }
    if (showTandoorImport) {
        TandoorImportSheet(
            container = container,
            onDismiss = { showTandoorImport = false },
        )
    }
 }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecentsSortChips(selected: SavedMealsSort, onSelect: (SavedMealsSort) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SavedMealsSort.entries.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = {
                    Text(
                        stringResource(
                            when (option) {
                                SavedMealsSort.RECENT -> R.string.saved_meals_sort_recent
                                SavedMealsSort.NAME -> R.string.saved_meals_sort_name
                                SavedMealsSort.SIZE -> R.string.saved_meals_sort_size
                            },
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        fontSize = 12.sp,
                    )
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun SegmentedTabs(selected: SavedTab, onSelect: (SavedTab) -> Unit) {
    ChompassSegmentedTabs(
        options = SavedTab.entries,
        selected = selected,
        onSelect = onSelect,
        label = { tab ->
            stringResource(
                when (tab) {
                    SavedTab.RECENTS -> R.string.saved_meals_tab_recents
                    SavedTab.FREQUENT -> R.string.saved_meals_tab_frequent
                    SavedTab.FAVORITES -> R.string.saved_meals_tab_favorites
                    SavedTab.RECIPES -> R.string.saved_meals_tab_recipes
                }
            )
        },
    )
}

@Composable
private fun <T> SavedList(items: List<T>, row: @Composable (T) -> Unit) {
    val listState = rememberLazyListState()
    ChompassSheetLazyColumn(
        listState = listState,
        modifier = Modifier
            .fillMaxWidth()
            .heightConstraint(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items) { row(it) }
    }
}

/**
 * Favorites-only list with swipe-left-to-unfavorite and tap-based ↑/↓ reorder.
 *
 * The original drag-to-reorder using long-press + pointerInput was unreliable
 * because the favorites list lives inside a ModalBottomSheet (vertical drag
 * to dismiss), so full-row drag handles can compete with parent gestures. The
 * native Android pattern
 * for manual list ordering (used by system Settings for default-app priority,
 * accessibility shortcut order, etc.) is per-row up/down arrow buttons; we
 * use that here.
 *
 * Each row also carries a pencil (Codeberg #66): tap to edit the saved food
 * itself — meal slot, name, macros — permanently, in the favorites library.
 */
@Composable
private fun FavoritesReorderableList(
    favorites: List<FoodEntry>,
    imageStore: FoodImageStore,
    onTap: (FoodEntry) -> Unit,
    onLog: (FoodEntry) -> Unit,
    onEdit: (FoodEntry) -> Unit,
    onChange: (FoodEntry) -> Unit,
    onRemove: (FoodEntry) -> Unit,
    onMove: (Int, Int) -> Unit
) {
    val listState = rememberLazyListState()
    val lastIndex = favorites.lastIndex
    ChompassSheetLazyColumn(
        listState = listState,
        modifier = Modifier
            .fillMaxWidth()
            .heightConstraint(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(
            items = favorites,
            key = { _, entry -> entry.favoriteKey }
        ) { idx, entry ->
            FavoriteSwipeToUnfavoriteRow(
                entry = entry,
                onUnfavorite = { onRemove(entry) }
            ) {
                SavedMealRow(
                    entry = entry,
                    isFavorite = true,
                    subtitle = null,
                    onChange = { onChange(entry) },
                    imageStore = imageStore,
                    onClick = { onLog(entry) },
                    onLongClick = { onTap(entry) },
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = { onEdit(entry) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Edit,
                                    contentDescription = stringResource(R.string.cd_edit_favorite),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            MoveButtons(
                                canMoveUp = idx > 0,
                                canMoveDown = idx < lastIndex,
                                onMoveUp = { onMove(idx, idx - 1) },
                                onMoveDown = { onMove(idx, idx + 1) }
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun FavoriteSwipeToUnfavoriteRow(
    entry: FoodEntry,
    onUnfavorite: () -> Unit,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val triggerPx = with(density) { 120.dp.toPx() }
    var offsetPx by remember(entry.favoriteKey) { mutableFloatStateOf(0f) }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val maxSwipePx = with(density) { maxWidth.toPx() * 0.55f }
        Box(Modifier.fillMaxWidth()) {
            FavoriteUnfavoriteBackground(offsetPx)
            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetPx.roundToInt(), 0) }
                    .pointerInput(entry.favoriteKey, maxSwipePx) {
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                offsetPx = (offsetPx + dragAmount).coerceIn(-maxSwipePx, 0f)
                            },
                            onDragEnd = {
                                val finalOffset = offsetPx
                                offsetPx = 0f
                                if (finalOffset <= -triggerPx) onUnfavorite()
                            },
                            onDragCancel = {
                                offsetPx = 0f
                            }
                        )
                    }
            ) {
                content()
            }
        }
    }
}

/**
 * Native Android pattern for manual list reorder — small ↑/↓ arrow buttons
 * stacked vertically. The arrow at the boundary (top row's ↑, bottom row's ↓)
 * is dimmed and non-clickable.
 */
@Composable
private fun MoveButtons(
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val upInteraction = remember { MutableInteractionSource() }
        Box(
            Modifier
                .size(width = 32.dp, height = 28.dp)
                .clip(MaterialTheme.shapes.small)
                .pressScale(upInteraction, enabled = canMoveUp)
                .background(
                    if (canMoveUp) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                    else Color.Transparent
                )
                .clickable(interactionSource = upInteraction, indication = LocalIndication.current, enabled = canMoveUp, onClick = onMoveUp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.KeyboardArrowUp,
                contentDescription = stringResource(R.string.cd_move_up),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (canMoveUp) 0.75f else 0.18f),
                modifier = Modifier.size(20.dp)
            )
        }
        val downInteraction = remember { MutableInteractionSource() }
        Box(
            Modifier
                .size(width = 32.dp, height = 28.dp)
                .clip(MaterialTheme.shapes.small)
                .pressScale(downInteraction, enabled = canMoveDown)
                .background(
                    if (canMoveDown) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                    else Color.Transparent
                )
                .clickable(interactionSource = downInteraction, indication = LocalIndication.current, enabled = canMoveDown, onClick = onMoveDown),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(R.string.cd_move_down),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (canMoveDown) 0.75f else 0.18f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Trailing reveal action, painted as the row's own background:
 * one full-row silhouette in the row's corner shape, the heart centered in
 * the strip the foreground has slid off of (maintainer finding M1
 * 2026-10-08: a separate reveal-width tile read as a second card).
 */
@Composable
private fun BoxScope.FavoriteUnfavoriteBackground(offsetPx: Float) {
    if (offsetPx == 0f) {
        Box(Modifier.matchParentSize())
        return
    }
    val revealWidthPx = (-offsetPx).coerceAtLeast(0f)
    val revealWidthDp = with(LocalDensity.current) { revealWidthPx.toDp() }

    Box(Modifier.matchParentSize()) {
        Box(
            Modifier
                .matchParentSize()
                .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.large)
        )
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(revealWidthDp),
            contentAlignment = Alignment.Center
        ) {
            if (revealWidthPx > 24f) {
                Icon(Icons.Outlined.Favorite, contentDescription = stringResource(R.string.cd_unfavorite), tint = Color.White)
            }
        }
    }
}

/**
 * Verbatim port of `private struct SavedMealRow` in RecentsView.swift.
 * The optional [trailing] slot replaces the default "+ Log" button — the
 * Favorites tab uses it to inject a drag handle for reordering.
 */
@Composable
private fun SavedMealRow(
    entry: FoodEntry,
    isFavorite: Boolean,
    subtitle: String?,
    imageStore: FoodImageStore,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onLog: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onChange: () -> Unit,
    /** A variant shown under the row it was collapsed into. */
    isVariant: Boolean = false,
    variantCount: Int = 0,
    variantsExpanded: Boolean = false,
    onToggleVariants: () -> Unit = {},
) {
    val isDark = isDarkTheme()
    val rowFill = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f)
    val rowBorder = MaterialTheme.colorScheme.outlineVariant
    val rowInteraction = remember { MutableInteractionSource() }
    val logLabel = stringResource(R.string.cd_log)
    val reviewLabel = stringResource(R.string.sheet_review_food)
    Row(
        modifier = Modifier
            .padding(start = if (isVariant) 16.dp else 0.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .pressScale(rowInteraction)
            .background(rowFill)
            .border(
                0.5.dp,
                rowBorder,
                MaterialTheme.shapes.large
            )
            .combinedClickable(
                interactionSource = rowInteraction,
                indication = LocalIndication.current,
                onClick = onClick,
                onClickLabel = logLabel,
                onLongClick = onLongClick,
                onLongClickLabel = reviewLabel,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Thumbnail(emoji = entry.emoji, imageFilename = entry.imageFilename, imageStore = imageStore)

        Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    entry.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isFavorite) {
                    Icon(
                        Icons.Filled.Favorite,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    energyText(entry.calories),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (subtitle != null) {
                    Text("·", color = MaterialTheme.colorScheme.outline)
                    Text(
                        subtitle,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MacroChip(MacroKind.PROTEIN, entry.protein)
                MacroChip(MacroKind.CARBS, entry.carbs)
                MacroChip(MacroKind.FAT, entry.fat)
            }
            VariantsToggle(variantCount, variantsExpanded, onToggleVariants)
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            ChangeMealButton(onChange)
            if (trailing != null) {
                trailing()
            } else if (onLog != null) {
                IconButton(
                    onClick = onLog,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        Icons.Filled.AddCircle,
                        contentDescription = stringResource(R.string.cd_log),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            } else {
                Icon(
                    Icons.Filled.AddCircle,
                    contentDescription = stringResource(R.string.cd_log),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/**
 * Row for a saved [Recipe] — mirrors [SavedMealRow]'s shell, using the first
 * ingredient's emoji as the recipe's face and the summed macros as totals.
 * Tapping the row logs it as one named diary row; long-press opens the
 * recipe builder. The trailing "+" keeps the same log path, and the Change
 * button adjusts the ingredients for this log only.
 */
@Composable
private fun RecipeRow(
    recipe: Recipe,
    imageStore: FoodImageStore,
    onLog: () -> Unit,
    onChange: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isDark = isDarkTheme()
    val rowFill = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f)
    val rowBorder = MaterialTheme.colorScheme.outlineVariant
    val rowInteraction = remember { MutableInteractionSource() }
    val logLabel = stringResource(R.string.cd_log)
    val editLabel = stringResource(R.string.cd_edit_recipe)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .pressScale(rowInteraction)
            .background(rowFill)
            .border(0.5.dp, rowBorder, MaterialTheme.shapes.large)
            .combinedClickable(
                interactionSource = rowInteraction,
                indication = LocalIndication.current,
                onClick = onLog,
                onClickLabel = logLabel,
                onLongClick = onEdit,
                onLongClickLabel = editLabel,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Thumbnail(emoji = recipe.emoji ?: recipe.ingredients.firstOrNull()?.emoji, imageFilename = null, imageStore = imageStore)

            Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                Text(recipe.name, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(energyText(recipe.totalCalories), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                ChangeMealButton(onChange)
                androidx.compose.material3.IconButton(onClick = onLog) {
                    Icon(
                        Icons.Filled.AddCircle,
                        contentDescription = stringResource(R.string.cd_log),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                androidx.compose.material3.IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        // Below the buttons, so three icons do not squeeze it.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            MacroChip(MacroKind.PROTEIN, recipe.totalProtein)
            MacroChip(MacroKind.CARBS, recipe.totalCarbs)
            MacroChip(MacroKind.FAT, recipe.totalFat)
            Text(
                stringResource(R.string.recipe_ingredient_count_format, recipe.ingredients.size),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 56dp thumb. Prefers the saved food photo (via [imageStore]) over the emoji
 * fallback so logged entries with photos show their actual image.
 */
@Composable
private fun Thumbnail(emoji: String?, imageFilename: String?, imageStore: FoodImageStore) {
    val shape = MaterialTheme.shapes.medium
    val bitmap = rememberFoodThumbnail(imageFilename, imageStore)

    Box(
        Modifier
            .size(56.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), shape),
        contentAlignment = Alignment.Center
    ) {
        when {
            bitmap != null -> androidx.compose.foundation.Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(shape)
            )
            emoji != null -> Text(emoji, fontSize = 28.sp)
            else -> Icon(
                Icons.Filled.Restaurant,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun EmptyState(icon: ImageVector, text: String) {
    Box(
        Modifier.fillMaxWidth().heightConstraint(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                modifier = Modifier.size(32.dp)
            )
            Text(
                text,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun Modifier.heightConstraint(): Modifier = this.height(420.dp)
