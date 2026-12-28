package app.chompass.ui.home

import app.chompass.ui.components.ChompassPrimaryButton
import app.chompass.R
import app.chompass.models.DailyNote
import app.chompass.ui.components.ChompassBottomSheet
import app.chompass.ui.components.ChompassTextField
import app.chompass.ui.components.rememberChompassSheetState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Home card for the selected day's note (Codeberg #58a). Empty days show a
 * muted affordance row; days with a note show a compact preview. Tap opens
 * [DailyNoteSheet]. Day-scoped like the water card, so it works for any
 * selected day, not just today.
 */
@Composable
internal fun DailyNoteCard(
    note: String?,
    onClick: () -> Unit,
) {
    if (note.isNullOrBlank()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .clickable(onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                Icons.Filled.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(18.dp),
            )
            Text(
                stringResource(R.string.home_note_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clickable(onClick = onClick)
                .background(
                    MaterialTheme.colorScheme.surfaceContainerLow,
                    MaterialTheme.shapes.large,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Filled.Edit,
                contentDescription = stringResource(R.string.note_edit_title),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .width(18.dp),
            )
        }
    }
}

/**
 * Day-note editor (Codeberg #58a). Multi-line plain-text field with a length
 * counter; Save commits (an empty field clears), Clear removes the day's note.
 * Follows [ContextNoteSheet]'s keyboard-safe sheet layout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DailyNoteSheet(
    day: LocalDate,
    initialText: String,
    onDismiss: () -> Unit,
    onSave: (LocalDate, String) -> Unit,
    onClear: (LocalDate) -> Unit,
) {
    // Pinned at open: Home can move to the next day, or a sync can deliver
    // another version of the note, while the user is still typing.
    val noteDay = rememberSaveable { day }
    var text by rememberSaveable { mutableStateOf(initialText) }
    var edited by rememberSaveable { mutableStateOf(false) }
    // After a process restart the sheet is back before the note has loaded.
    // Without this, Save would store the empty field over it.
    LaunchedEffect(day, initialText) {
        if (!edited && day == noteDay && initialText.isNotBlank()) text = initialText
    }
    val sheetState = rememberChompassSheetState()
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        delay(100)
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    val dayLabel = remember(noteDay) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .withLocale(Locale.getDefault())
            .format(noteDay)
    }

    ChompassBottomSheet(
        onDismiss = onDismiss,
        sheetState = sheetState,
        // Keyboard-safe: the footer pads itself; zero the chrome insets (same
        // reasoning as ContextNoteSheet — no wiggle while the IME opens).
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
        ) {
            SheetReviewToolbar(
                title = stringResource(R.string.note_edit_title),
                onCancel = onDismiss,
            )

            // A long note (or the open keyboard) used to grow the sheet past
            // the screen and push the Clear/Save footer out of reach (#84
            // class). The note column scrolls: weight = remaining height
            // after toolbar + footer are measured, fill=false so the sheet
            // stays compact for short notes (WaterQuickPresetsSheet pattern).
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text(
                    dayLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                ChompassTextField(
                    value = text,
                    onValueChange = {
                        if (it.length <= DailyNote.MAX_TEXT_LENGTH) {
                            text = it
                            edited = true
                        }
                    },
                    placeholder = stringResource(R.string.note_placeholder),
                    singleLine = false,
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp)
                        .focusRequester(focusRequester),
                )

                Text(
                    stringResource(R.string.note_char_count, text.length, DailyNote.MAX_TEXT_LENGTH),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.End),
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
                if (initialText.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            onClear(noteDay)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.action_clear))
                    }
                }
                ChompassPrimaryButton(flushDrafts = true,
                    text = stringResource(R.string.action_save),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onSave(noteDay, text)
                        onDismiss()
                    },
                )
            }
        }
    }
}
