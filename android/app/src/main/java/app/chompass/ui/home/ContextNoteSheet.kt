package app.chompass.ui.home

import app.chompass.ui.components.ChompassBottomSheet
import app.chompass.ui.components.rememberChompassSheetState
import app.chompass.ui.theme.CapsuleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.chompass.R
import app.chompass.models.ServingUnitOption
import app.chompass.services.FoodPhotoSession
import app.chompass.services.decodeSampledBitmap
import app.chompass.ui.components.ChompassTextField
import app.chompass.ui.components.rememberDecodedBitmap
import app.chompass.ui.components.ChompassPrimaryButton
import app.chompass.ui.components.MagnitudeDrafts
import app.chompass.ui.components.NumericWheelPicker
import app.chompass.ui.components.PhotoRemoveBadgeScrimAlpha

/**
 * Intermediate sheet after a photo is captured or picked. Shows the image and an
 * optional note field before sending to the AI. Also offers a second photo for
 * food + nutrition-label composites, plus an optional exact total-weight field.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContextNoteSheet(
    imageBytes: ByteArray,
    initialNote: String = "",
    initialConfirmedPortionGrams: Double? = null,
    isSubmitting: Boolean = false,
    onAnalyze: (note: String, confirmedPortionGrams: Double?) -> Unit,
    onAddPhoto: () -> Unit,
    onDismiss: () -> Unit
) {
    var note by remember(initialNote) { mutableStateOf(initialNote) }
    var weightText by remember(initialConfirmedPortionGrams) {
        mutableStateOf(
            initialConfirmedPortionGrams
                ?.takeIf { it > 0 }
                ?.let { ServingUnitOption.formatQuantity(it) }
                .orEmpty()
        )
    }
    var submitted by remember { mutableStateOf(false) }
    val busy = isSubmitting || submitted
    val state = rememberChompassSheetState(busy = busy)
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        delay(100)
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    val bitmap = rememberDecodedBitmap(imageBytes)

    ChompassBottomSheet(
        onDismiss = { if (!busy) onDismiss() },
        sheetState = state,
        // Codeberg #6/#14: zero the chrome insets — the default M3
        // consumeWindowInsets(0,0,0,max(0,offset)) plus the sticky footer's own
        // imePadding/navigationBarsPadding loops while the keyboard is open
        // (visible as a wiggly/jumpy sheet). The footer pads itself.
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
        ) {
            SheetReviewToolbar(
                title = stringResource(R.string.context_note_title),
                onCancel = { if (!busy) onDismiss() },
            )

            // Photo + note + wheel stack used to grow the sheet past the
            // screen and push the Add photo/Analyze footer out of reach (#84
            // class; MultiPhotoCaptureSheet already does this). The column
            // scrolls: weight = remaining height after toolbar + footer are
            // measured, fill=false so the sheet stays compact (the
            // WaterQuickPresetsSheet pattern).
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (bitmap != null) {
                        androidx.compose.foundation.Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier
                                .size(240.dp)
                                .clip(CircleShape)
                        )
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SheetSectionHeader(stringResource(R.string.context_note_section))
                    var showGuide by remember { mutableStateOf(false) }
                    PhotoAccuracyInfoButton(onClick = { showGuide = true })
                    if (showGuide) {
                        PhotoAccuracyGuideDialog(onDismiss = { showGuide = false })
                    }
                }

                Text(
                    stringResource(R.string.context_note_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                ChompassTextField(
                    value = note,
                    onValueChange = { if (!busy) note = it },
                    placeholder = stringResource(R.string.context_note_placeholder),
                    singleLine = false,
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 110.dp)
                        .focusRequester(focusRequester)
                )

                SheetSectionHeader(stringResource(R.string.context_note_weight_section))
                Text(
                    stringResource(R.string.context_note_weight_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                var weightGrams by remember(weightText) { mutableStateOf(weightText.replace(',', '.').toDoubleOrNull()?.toInt() ?: 0) }
                NumericWheelPicker(
                    value = weightGrams,
                    onValueChange = { if (!busy) { weightGrams = it; weightText = it.toString() } },
                    min = 0,
                    max = 5000,
                    step = 5,
                    unit = stringResource(R.string.context_note_weight_unit),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onAddPhoto,
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = CapsuleShape
                ) {
                    androidx.compose.material3.Icon(
                        Icons.Filled.AddAPhoto,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.add_food_add_photo),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 14.sp
                    )
                }
                ChompassPrimaryButton(
                    text = stringResource(R.string.action_analyze),
                    onClick = {
                        if (!busy) {
                            // Typed mode keeps the wheel draft until Done / flip-to-wheel;
                            // Analyze must flush it before reading weightText (#63 family).
                            MagnitudeDrafts.commitAll()
                            submitted = true
                            onAnalyze(note, parsePositiveGrams(weightText))
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    height = 48.dp,
                    content = if (busy) {
                        {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        }
                    } else {
                        null
                    }
                )
            }
        }
    }
}

/**
 * Lightweight pre-LLM staging only — never starts analysis by itself.
 * Photos first, then an optional note and weight; Analyze runs directly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiPhotoCaptureSheet(
    imageBytesList: List<ByteArray>,
    addsFromLibrary: Boolean,
    /** Optional food description carried over from the Add Food search field. */
    initialNote: String = "",
    /** Weight typed before the sheet was closed to add a photo or confirm a discard. */
    initialWeightText: String = "",
    showScaleTip: Boolean = false,
    /** Codeberg #53: previously saved analysis prompts for quick reuse. */
    recentPrompts: List<String> = emptyList(),
    onAddPhoto: (note: String, weightText: String) -> Unit,
    onRemove: (Int) -> Unit,
    onAnalyze: (note: String?, confirmedPortionGrams: Double?) -> Unit,
    /** Codeberg #53: store photos + note WITHOUT an AI call, run later from the queue. */
    onQueueForLater: (note: String?, confirmedPortionGrams: Double?) -> Unit,
    /** Gets the current input so a kept draft can reopen unchanged. */
    onDismiss: (note: String, weightText: String) -> Unit,
) {
    val state = rememberChompassSheetState()
    var note by rememberSaveable { mutableStateOf(initialNote) }
    var weightText by rememberSaveable { mutableStateOf(initialWeightText) }
    // Grey auto-fill (device walk 2026-08-24): a picked history prompt renders
    // muted until the user edits it.
    var autofilled by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }

    // A typed weight stays a draft until committed; flush it before the sheet closes.
    val dismissWithInput = {
        MagnitudeDrafts.commitAll()
        onDismiss(note, weightText)
    }

    ChompassBottomSheet(
        onDismiss = dismissWithInput,
        sheetState = state,
        // Codeberg #6/#14: zero the chrome insets (sticky bar pads itself;
        // default M3 insets + SheetStickyPrimaryBar imePadding loop while the
        // keyboard is open = wiggly/jumpy sheet).
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
        ) {
            SheetReviewToolbar(
                title = stringResource(R.string.meal_photos_title),
                onCancel = dismissWithInput,
            )

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (showScaleTip) {
                    Text(
                        stringResource(R.string.progressive_meal_scale_tip),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        stringResource(R.string.meal_photos_count, imageBytesList.size),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                ) {
                    itemsIndexed(imageBytesList, key = { index, bytes -> "$index-${bytes.size}" }) { index, bytes ->
                        val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, bytes) {
                            value = withContext(Dispatchers.IO) { decodeSampledBitmap(bytes, maxDimension = 720) }
                        }
                        Box {
                            val preview = bitmap
                            if (preview != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = preview.asImageBitmap(),
                                    contentDescription = stringResource(R.string.meal_photo_cd, index + 1),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(width = 160.dp, height = 180.dp)
                                        .clip(MaterialTheme.shapes.large),
                                )
                            }
                            IconButton(
                                onClick = { onRemove(index) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(32.dp)
                                    .background(Color.Black.copy(alpha = PhotoRemoveBadgeScrimAlpha), CircleShape),
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.action_remove),
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                    if (imageBytesList.size < FoodPhotoSession.MAX_IMAGES) {
                        item(key = "add-photo") {
                            MealPhotoAddTile(
                                label = stringResource(
                                    if (addsFromLibrary) R.string.meal_photos_add_from_library
                                    else if (imageBytesList.size == 1) R.string.meal_photos_add_label
                                    else R.string.meal_photos_add_photo,
                                ),
                                addsFromLibrary = addsFromLibrary,
                                onAddPhoto = {
                                    MagnitudeDrafts.commitAll()
                                    onAddPhoto(note, weightText)
                                },
                            )
                        }
                    }
                }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PhotoNoteHeader(stringResource(R.string.meal_photos_note_section))
                    Text(
                        stringResource(R.string.meal_photos_note_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ChompassTextField(
                        value = note,
                        onValueChange = {
                            note = it
                            autofilled = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 88.dp),
                        placeholder = stringResource(R.string.context_note_placeholder),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = if (autofilled) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        ),
                    )
                    if (recentPrompts.isNotEmpty()) {
                        TextButton(
                            onClick = { showHistory = true },
                            contentPadding = PaddingValues(horizontal = 4.dp),
                        ) {
                            Icon(
                                Icons.Filled.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.prompt_history_button),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (showHistory) {
                        PromptHistorySheet(
                            prompts = recentPrompts,
                            onPick = { prompt ->
                                note = prompt
                                autofilled = true
                                showHistory = false
                            },
                            onDismiss = { showHistory = false },
                        )
                    }
                    Text(
                        stringResource(R.string.context_note_weight_section),
                        fontWeight = FontWeight.SemiBold,
                    )
                    var weightGrams by remember(weightText) { mutableStateOf(weightText.replace(',', '.').toDoubleOrNull()?.toInt() ?: 0) }
                    NumericWheelPicker(
                        value = weightGrams,
                        onValueChange = { weightGrams = it; weightText = it.toString() },
                        min = 0,
                        max = 5000,
                        step = 5,
                        unit = stringResource(R.string.context_note_weight_unit),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            SheetStickyPrimaryBar(
                primaryLabel = stringResource(R.string.action_analyze),
                primaryEnabled = true,
                onPrimary = {
                    onAnalyze(
                        note.trim().takeIf { it.isNotEmpty() },
                        parsePositiveGrams(weightText),
                    )
                },
                textActionLabel = stringResource(R.string.meal_photos_queue_later),
                onTextAction = {
                    val trimmed = note.trim()
                    onQueueForLater(
                        trimmed.takeIf { it.isNotEmpty() },
                        parsePositiveGrams(weightText),
                    )
                },
            )
        }
    }
}

/**
 * Add-photo tile of the meal photo strip: fixed 150x180dp so the thumbnails
 * and the tile line up. The label wraps to at most 2 lines and ellipsizes
 * (the 4.3.0 letter-stacking fix widened this tile from a narrower squeeze).
 */
@Composable
internal fun MealPhotoAddTile(
    label: String,
    addsFromLibrary: Boolean,
    onAddPhoto: () -> Unit,
) {
    OutlinedButton(
        onClick = onAddPhoto,
        modifier = Modifier.size(width = 150.dp, height = 180.dp),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                if (addsFromLibrary) Icons.Filled.PhotoLibrary else Icons.Filled.AddAPhoto,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
            Text(
                label,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 13.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}

/** Parse a user-entered grams string; blank or non-positive → null. */
internal fun parsePositiveGrams(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
