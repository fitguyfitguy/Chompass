package app.chompass.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.ChompassApp
import app.chompass.R
import app.chompass.models.ServingWheelStep
import kotlinx.coroutines.launch
import app.chompass.ui.theme.AppSpacing
import androidx.lifecycle.compose.collectAsStateWithLifecycle

internal const val PICKER_MODE_WHEEL = "wheel"
internal const val PICKER_MODE_TYPED = "typed"

/** Hosts (Save / Next) flush the focused typed draft before reading the value. */
internal object MagnitudeDrafts {
    private val commits = mutableListOf<() -> Unit>()
    fun register(commit: () -> Unit): () -> Unit {
        commits.add(commit)
        return { commits.remove(commit) }
    }
    fun commitAll() {
        commits.toList().forEach { it() }
    }
}

@Composable
internal fun rememberMagnitudePickerMode(
    initialTyped: Boolean = false,
): Pair<Boolean, (Boolean) -> Unit> {
    val app = LocalContext.current.applicationContext as? ChompassApp
    val prefs = app?.container?.prefs
    val stored by (prefs?.numericPickerEntry ?: kotlinx.coroutines.flow.flowOf(PICKER_MODE_WHEEL))
        .collectAsStateWithLifecycle(initialValue = PICKER_MODE_WHEEL)
    // One-shot focus does not write the user's numeric-picker preference.
    var override by remember {
        mutableStateOf<String?>(if (initialTyped) PICKER_MODE_TYPED else null)
    }
    val typed = (override ?: stored) == PICKER_MODE_TYPED
    val scope = rememberCoroutineScope()
    val setTyped: (Boolean) -> Unit = { wantTyped ->
        val id = if (wantTyped) PICKER_MODE_TYPED else PICKER_MODE_WHEEL
        override = id
        if (prefs != null) scope.launch { prefs.setNumericPickerEntry(id) }
    }
    return typed to setTyped
}

@Composable
internal fun rememberServingWheelStepGrams(): Int {
    val app = LocalContext.current.applicationContext as? ChompassApp
    val prefs = app?.container?.prefs
    val stored by (prefs?.servingWheelStep ?: kotlinx.coroutines.flow.flowOf(1))
        .collectAsStateWithLifecycle(initialValue = 1)
    return ServingWheelStep.fromGrams(stored).grams
}

@Composable
internal fun MagnitudeHintIcon(typedMode: Boolean, modifier: Modifier = Modifier) {
    val cd = stringResource(
        if (typedMode) R.string.picker_use_wheel else R.string.picker_type_value
    )
    Icon(
        imageVector = if (typedMode) Icons.Outlined.SwapVert else Icons.Outlined.Dialpad,
        contentDescription = cd,
        tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.45f),
        modifier = modifier.size(18.dp),
    )
}

@Composable
internal fun MagnitudeUnitLabel(unit: String?, compact: Boolean = false) {
    if (unit == null) return
    val compactUnit = compact || unit.length <= 2
    Spacer(Modifier.width(if (compactUnit) AppSpacing.Xs else AppSpacing.Sm))
    Text(
        unit,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(if (compactUnit) 30.dp else 48.dp).padding(start = AppSpacing.Xs),
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
internal fun MagnitudeTypeField(
    display: String,
    decimal: Boolean,
    onCommitRaw: (String) -> Boolean,
    onFlipToWheel: () -> Unit,
    unit: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    /**
     * Reports the text on every key press, for hosts whose Save or summary
     * depends on the value. The field then keeps the text as typed until Done.
     */
    onTyping: ((String) -> Unit)? = null,
) {
    var commits by remember { mutableIntStateOf(0) }
    var draft by remember(if (onTyping != null) commits else display) {
        // With live typing the first key replaces the old value, or "0.0" plus "5" reads 0.05.
        val selection = if (onTyping != null) TextRange(0, display.length) else TextRange(display.length)
        mutableStateOf(TextFieldValue(display, selection))
    }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    val commit = {
        val ok = onCommitRaw(draft.text)
        if (ok) {
            keyboard?.hide()
            commits++
        }
        ok
    }
    val latestCommit by rememberUpdatedState(commit)
    DisposableEffect(Unit) {
        val unregister = MagnitudeDrafts.register { latestCommit() }
        onDispose { unregister() }
    }
    BackHandler {
        val parsedOk = onCommitRaw(draft.text)
        if (!parsedOk) {
            // Keep previous value; leave typed mode.
        }
        keyboard?.hide()
        onFlipToWheel()
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(ITEM_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(ITEM_HEIGHT)
                .semantics { this.contentDescription = contentDescription },
            contentAlignment = Alignment.Center,
        ) {
            WheelSelectionHighlight(Modifier.align(Alignment.Center))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.Md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = draft,
                    onValueChange = {
                        val typed = it.text != draft.text
                        draft = it
                        if (typed) onTyping?.invoke(it.text)
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        textAlign = TextAlign.Center,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.onSecondaryContainer),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { commit() }),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focus),
                )
                Box(
                    Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = false, radius = 16.dp),
                            onClick = {
                                onCommitRaw(draft.text)
                                keyboard?.hide()
                                onFlipToWheel()
                            },
                        )
                        .padding(AppSpacing.Xs),
                ) {
                    MagnitudeHintIcon(typedMode = true)
                }
            }
        }
        MagnitudeUnitLabel(unit)
    }
}

@Composable
internal fun MagnitudeWheelChrome(
    showHint: Boolean,
    onType: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // The caller's sizing modifier must land HERE (the chrome is the picker's
    // outermost node); hardcoding fillMaxWidth starved any host-side sibling
    // of a bounded wheel — NutritionPickerSheet's unit label measured with
    // zero remaining width and stacked one letter per line.
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val wideEnough = maxWidth >= 96.dp
        Box(Modifier.fillMaxWidth()) {
            content()
            if (showHint && wideEnough) {
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .minimumInteractiveComponentSize()
                        .padding(end = 10.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = false, radius = 18.dp),
                            onClick = onType,
                        )
                        .padding(AppSpacing.Xs),
                ) {
                    MagnitudeHintIcon(typedMode = false)
                }
            }
        }
    }
}
