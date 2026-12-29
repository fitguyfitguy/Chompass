package app.chompass.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.chompass.R

/** Edit-sheet toolbar menu. A null action is left out; with none the button is too. */
@Composable
internal fun EditEntryOverflowMenu(
    enabled: Boolean,
    onDuplicate: (() -> Unit)?,
    onCopyToDay: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    if (onDuplicate == null && onCopyToDay == null && onDelete == null) return
    var expanded by remember { mutableStateOf(false) }
    fun run(action: () -> Unit) {
        expanded = false
        action()
    }
    Box {
        IconButton(onClick = { expanded = true }, enabled = enabled) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.cd_more_actions))
        }
        SheetGlassDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (onDuplicate != null) {
                SheetGlassDropdownMenuItem(
                    label = stringResource(R.string.action_duplicate),
                    leadingIcon = Icons.Filled.ContentCopy,
                ) { run(onDuplicate) }
            }
            if (onCopyToDay != null) {
                SheetGlassDropdownMenuItem(
                    label = stringResource(R.string.edit_copy_to_day),
                    leadingIcon = Icons.Filled.DateRange,
                ) { run(onCopyToDay) }
            }
            if (onDelete != null) {
                SheetGlassDropdownMenuItem(
                    label = stringResource(R.string.action_delete),
                    leadingIcon = Icons.Filled.Delete,
                ) { run(onDelete) }
            }
        }
    }
}
