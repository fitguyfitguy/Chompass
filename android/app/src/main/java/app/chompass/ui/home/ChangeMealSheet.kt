package app.chompass.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.chompass.AppContainer
import app.chompass.R
import app.chompass.data.MealChangeContext
import app.chompass.data.changedMealName
import app.chompass.data.freeVariantName
import app.chompass.data.notIn
import app.chompass.models.FoodConstituent
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.MealChange
import app.chompass.models.MealChangeRow
import app.chompass.models.ServingUnitOption
import app.chompass.models.toConstituent
import app.chompass.services.ai.AiError
import app.chompass.services.ai.ConstituentReconcile
import app.chompass.services.ai.userMessage
import app.chompass.ui.components.ChompassPinnedFooterSheet
import app.chompass.ui.components.ChompassSheetLazyColumn
import app.chompass.ui.components.ChompassTextField
import app.chompass.ui.components.MacroChip
import app.chompass.ui.components.culinaryUnitLabels
import app.chompass.ui.components.energyText
import app.chompass.ui.components.rememberChompassSheetState
import app.chompass.ui.theme.MacroKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Longest generated name. A name is also the food's identity, so it stays
 * readable in the lists.
 */
private const val MAX_DEFAULT_NAME = 120

/**
 * Changes a saved food or recipe before it is logged: swap toppings, edit
 * amounts, then Log. [source] itself is never written; [onLog] gets a new
 * variant. [added] joins the mix from the start, as ingredients the user can
 * check before logging (several foods combined into one meal).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChangeMealSheet(
    container: AppContainer,
    source: FoodEntry,
    aiFeaturesEnabled: Boolean,
    onLog: (FoodEntry) -> Unit,
    onDismiss: () -> Unit,
    added: List<FoodConstituent> = emptyList(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var change by remember(source) { mutableStateOf(added.fold(MealChange.of(source), MealChange::add)) }
    // Typed amounts by row id, so "1," stays on screen while it is not a number.
    val drafts = remember(source) { mutableStateMapOf<Int, String>() }
    var typedName by remember(source) { mutableStateOf<String?>(null) }
    var history by remember(source) { mutableStateOf<MealChangeContext?>(null) }
    var logTapped by remember(source) { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var showManual by remember { mutableStateOf(false) }

    var aiText by remember(source) { mutableStateOf("") }
    var aiRunning by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }
    // Mix and typed name before the last AI change, for Undo.
    var beforeAi by remember(source) { mutableStateOf<Pair<MealChange, String?>?>(null) }

    val withPattern = stringResource(R.string.change_meal_name_with)
    val withoutPattern = stringResource(R.string.change_meal_name_without)
    val aiFailed = stringResource(R.string.edit_reprocessing_failed)

    LaunchedEffect(source) {
        history = runCatching { container.foodRepository.mealChangeContext(source) }
            .getOrElse { if (it is CancellationException) throw it else MealChangeContext(emptyList(), emptyMap()) }
    }

    val saved = history?.saved.orEmpty()
    val defaultName = remember(change, saved) {
        freeVariantName(
            changedMealName(change, withPattern::format, withoutPattern::format).take(MAX_DEFAULT_NAME),
            change,
            saved,
        )
    }
    val name = typedName ?: defaultName
    val preview = remember(change, name) { change.toEntry(name) }
    val amountsValid = drafts.values.all { (ServingUnitOption.parseQuantity(it) ?: 0.0) > 0 }
    val canLog = change.canLog && amountsValid && name.isNotBlank() && !aiRunning && !logTapped

    // The name check needs the saved foods. They load in a moment, so an early
    // tap waits for them instead of risking the name of another food.
    LaunchedEffect(logTapped, history) {
        val ready = history
        if (logTapped && ready != null) onLog(change.toEntry(freeVariantName(name, change, ready.saved)))
    }

    fun update(next: MealChange) {
        change = next
        beforeAi = null
        aiError = null
        drafts.keys.retainAll(next.rows.map { it.id }.toSet())
    }

    fun applyAi() {
        val text = aiText.trim()
        if (text.isEmpty() || aiRunning || !change.canLog) return
        aiRunning = true
        aiError = null
        val before = change
        val nameBefore = typedName
        scope.launch {
            try {
                val reply = container.foodAnalysis.reestimateEntry(before.toEntry(name), changeText = text)
                change = before.withAiResult(reply)
                // Without rows the reply is one food; only its own name describes it.
                if (reply.constituents.isEmpty() && reply.name.isNotBlank()) typedName = reply.name
                drafts.clear()
                beforeAi = before to nameBefore
                aiText = ""
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                aiError = (e as? AiError)?.userMessage(context) ?: aiFailed
            } finally {
                aiRunning = false
            }
        }
    }

    ChompassPinnedFooterSheet(
        onDismiss = { if (!aiRunning) onDismiss() },
        sheetState = rememberChompassSheetState(busy = aiRunning),
        footer = {
            SheetStickyPrimaryBar(
                primaryLabel = stringResource(R.string.action_log),
                onPrimary = { logTapped = true },
                primaryEnabled = canLog,
            )
        },
    ) {
        // Full height from the start: a sheet that grows once the toppings load
        // can leave the Log button below the screen edge.
        ChompassSheetLazyColumn(listState = rememberLazyListState(), modifier = Modifier.fillMaxSize()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.change_meal_title), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    val nameLabel = stringResource(R.string.sheet_name)
                    ChompassTextField(
                        value = name,
                        onValueChange = { typedName = it },
                        placeholder = nameLabel,
                        modifier = Modifier.semantics { contentDescription = nameLabel },
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            energyText(if (change.canLog) preview.calories else 0),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        MacroChip(MacroKind.PROTEIN, if (change.canLog) preview.protein else 0.0)
                        MacroChip(MacroKind.CARBS, if (change.canLog) preview.carbs else 0.0)
                        MacroChip(MacroKind.FAT, if (change.canLog) preview.fat else 0.0)
                    }

                    // Above the rows, so a tapped topping does not move the next one.
                    val toppings = remember(history, change) {
                        history?.toppings.orEmpty().notIn(change.rows.map { it.base })
                    }
                    if (toppings.isNotEmpty()) {
                        Text(
                            stringResource(R.string.change_meal_used_before),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(toppings, key = { it.row.name }) { topping ->
                                val addLabel = stringResource(R.string.cd_add_named_ingredient, topping.row.name)
                                AssistChip(
                                    onClick = { update(change.add(topping.row)) },
                                    label = {
                                        Text(
                                            listOfNotNull(topping.row.emoji?.takeIf { it.isNotBlank() }, topping.row.name)
                                                .joinToString(" "),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 180.dp),
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                    modifier = Modifier.semantics { contentDescription = addLabel },
                                )
                            }
                        }
                    }

                    change.rows.forEach { row ->
                        key(row.id) {
                            ChangeMealRow(
                                row = row,
                                amountText = drafts[row.id] ?: ServingUnitOption.formatQuantity(row.amount),
                                onAmountChange = { text ->
                                    val amount = ServingUnitOption.parseQuantity(text)
                                    if (amount != null && amount > 0) update(change.setAmount(row.id, amount))
                                    drafts[row.id] = text
                                },
                                onRemove = { update(change.remove(row.id)) },
                            )
                        }
                    }
                    if (!change.canLog) {
                        Text(
                            stringResource(R.string.change_meal_empty),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { showPicker = true }) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text(stringResource(R.string.sheet_constituents_add))
                    }

                    // The AI reply holds at most MAX_CONSTITUENTS rows; a longer mix would lose some.
                    if (aiFeaturesEnabled && change.canLog && change.rows.size <= ConstituentReconcile.MAX_CONSTITUENTS) {
                        ChompassTextField(
                            value = aiText,
                            onValueChange = { if (!aiRunning) aiText = it },
                            placeholder = stringResource(R.string.change_meal_ai_hint),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { applyAi() }),
                            trailingIcon = {
                                if (aiRunning) {
                                    CircularProgressIndicator(Modifier.padding(12.dp), strokeWidth = 2.dp)
                                } else {
                                    TextButton(onClick = ::applyAi, enabled = aiText.isNotBlank()) {
                                        Text(stringResource(R.string.change_meal_ai_apply))
                                    }
                                }
                            },
                        )
                        aiError?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.error) }
                    }
                    beforeAi?.let { (previous, previousName) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.change_meal_ai_review),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { drafts.clear(); typedName = previousName; update(previous) }) {
                                Text(stringResource(R.string.action_undo))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        IngredientPickerSheet(
            container = container,
            onPick = { food ->
                showPicker = false
                update(change.add(food.toConstituent()))
            },
            onDismiss = { showPicker = false },
            onManual = {
                showPicker = false
                showManual = true
            },
        )
    }
    if (showManual) {
        val useSystemDateTimePickers by container.prefs.useSystemDateTimePickers
            .collectAsStateWithLifecycle(initialValue = false)
        ManualEntryDialog(
            onDismiss = { showManual = false },
            useSystemDateTimePickers = useSystemDateTimePickers,
            // An ingredient has no meal or time of its own.
            onSave = { foodName, kcal, p, c, f, micros, _, grams, options, unit, quantity, _, _ ->
                showManual = false
                val food = FoodEntry(
                    name = foodName,
                    calories = kcal,
                    protein = p,
                    carbs = c,
                    fat = f,
                    source = FoodSource.MANUAL,
                    servingSizeGrams = grams,
                    servingUnitOptions = options,
                    selectedServingUnit = unit,
                    selectedServingQuantity = quantity,
                )
                update(change.add(micros.applyTo(food).toConstituent()))
            },
        )
    }
}

@Composable
private fun ChangeMealRow(
    row: MealChangeRow,
    amountText: String,
    onAmountChange: (String) -> Unit,
    onRemove: () -> Unit,
) {
    val current = row.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        current.emoji?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 20.sp) }
        Column(Modifier.weight(1f)) {
            Text(current.name, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                energyText(current.calories),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val amountLabel = stringResource(R.string.cd_amount_of_ingredient, current.name)
        ChompassTextField(
            value = amountText,
            onValueChange = onAmountChange,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.width(84.dp).semantics { contentDescription = amountLabel },
        )
        val serving = stringResource(R.string.unit_serving)
        val servings = stringResource(R.string.unit_serving_plural)
        Text(
            when {
                // Weight unknown: the amount counts portions as saved.
                !row.weightKnown -> if (row.amount == 1.0) serving else servings
                row.unit.isGramUnit -> stringResource(R.string.unit_g)
                else -> row.unit.displayUnit(row.amount, serving, servings, culinaryLabels = culinaryUnitLabels())
            },
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(min = 16.dp, max = 72.dp),
        )
        IconButton(onClick = onRemove) {
            Icon(
                Icons.Outlined.Close,
                contentDescription = stringResource(R.string.cd_remove_named_ingredient, current.name),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
