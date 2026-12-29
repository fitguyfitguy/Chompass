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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.AppContainer
import app.chompass.R
import app.chompass.data.SavedFoodIndexEntry
import app.chompass.data.asSuggestion
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.MealType
import app.chompass.services.ai.toFoodEntry
import app.chompass.services.grounding.DatabaseSearchResult
import app.chompass.services.grounding.FoodSuggestion
import app.chompass.services.grounding.FoodSuggestionRanker
import app.chompass.ui.components.ChompassBottomSheet
import app.chompass.ui.components.ChompassSheetLazyColumn
import app.chompass.ui.components.ChompassTextField
import app.chompass.ui.components.energyText
import app.chompass.ui.components.rememberChompassSheetState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Recent foods offered before the user types. */
private const val PICKER_RECENT_ROWS = 40

/**
 * Picks one ingredient. Before typing it lists recent foods; a search ranks
 * saved foods above the food databases, the same order as Add Food. Saved foods
 * come with their last amount.
 *
 * Search is two-legged: saved foods and the offline bundle paint first, Open
 * Food Facts merges in after its own debounce. The Settings database toggles are
 * the only gate, since `searchOffline` / `searchOnline` re-check them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IngredientPickerSheet(
    container: AppContainer,
    onPick: (FoodEntry) -> Unit,
    onDismiss: () -> Unit,
    /** Adds an "Enter manually" option when set. */
    onManual: (() -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    var index by remember { mutableStateOf<List<SavedFoodIndexEntry>>(emptyList()) }
    var results by remember { mutableStateOf<List<FoodSuggestion>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var offUnreachable by remember { mutableStateOf(false) }
    var resolving by remember { mutableStateOf(false) }
    var pickFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        index = withContext(Dispatchers.Default) {
            runCatching { container.foodRepository.savedFoodIndex() }.getOrDefault(emptyList())
                .sortedByDescending { it.lastLogged }
        }
    }

    LaunchedEffect(query, index) {
        val q = query.trim()
        pickFailed = false
        offUnreachable = false
        searched = false
        if (q.isEmpty()) {
            results = index.take(PICKER_RECENT_ROWS).map { it.asSuggestion() }
            searching = false
            return@LaunchedEffect
        }
        suspend fun rank(database: List<DatabaseSearchResult>) = withContext(Dispatchers.Default) {
            FoodSuggestionRanker.rank(q, index, emptyList(), database)
        }
        results = rank(emptyList())
        if (q.length >= 2) {
            // Indicator starts after the offline debounce so fast typing does
            // not flicker it.
            delay(HomeViewModel.OFFLINE_SEARCH_DEBOUNCE_MS)
            searching = true
            val offline = runCatching { container.foodDatabaseSearch.searchOffline(q) }.getOrDefault(emptyList())
            results = rank(offline)
            delay(HomeViewModel.ONLINE_SEARCH_DEBOUNCE_MS - HomeViewModel.OFFLINE_SEARCH_DEBOUNCE_MS)
            val online = container.foodDatabaseSearch.searchOnline(q)
            results = rank(offline + online.results)
            offUnreachable = online.unreachable
        }
        searching = false
        searched = true
    }

    fun pick(suggestion: FoodSuggestion) {
        when (suggestion) {
            is FoodSuggestion.SavedFood -> onPick(suggestion.template)
            is FoodSuggestion.SavedRecipe -> Unit
            is FoodSuggestion.DatabaseHit -> {
                if (resolving) return
                resolving = true
                pickFailed = false
                scope.launch {
                    try {
                        onPick(
                            container.foodDatabaseSearch.toAnalysis(suggestion.result)
                                .toFoodEntry(FoodSource.SEARCH, MealType.currentMealId),
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        pickFailed = true
                    } finally {
                        resolving = false
                    }
                }
            }
        }
    }

    ChompassBottomSheet(onDismiss = onDismiss, sheetState = rememberChompassSheetState()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text(
                stringResource(R.string.sheet_constituents_add),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            ChompassTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.food_search_placeholder),
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            )
            if (onManual != null) {
                TextButton(onClick = onManual) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text(stringResource(R.string.ingredient_picker_manual))
                }
            }
            if (searching || resolving) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 6.dp))
            } else {
                Spacer(Modifier.height(6.dp))
            }
            if (pickFailed) {
                Text(
                    stringResource(R.string.error_search_food_failed),
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                )
            }
            val note = when {
                offUnreachable -> R.string.add_food_off_unreachable
                searched && results.isEmpty() -> R.string.saved_meals_no_match
                else -> null
            }
            if (note != null) {
                Text(
                    stringResource(note),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            ChompassSheetLazyColumn(
                listState = rememberLazyListState(),
                modifier = Modifier.fillMaxWidth().height(360.dp),
            ) {
                items(results, key = { it.key }) { suggestion ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { pick(suggestion) }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        suggestionEmoji(suggestion)?.let { Text(it, fontSize = 20.sp) }
                        Column(Modifier.weight(1f)) {
                            Text(suggestion.name, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                suggestionSubtitle(suggestion),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            energyText(suggestionCalories(suggestion)),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
