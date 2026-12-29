package app.chompass.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Shows [message] with an Undo action and returns true when the user took it.
 * The snackbar on screen is dropped first, so the Undo a user sees always
 * belongs to the action they just took.
 */
suspend fun SnackbarHostState.showUndoSnackbar(
    message: String,
    undoLabel: String,
): Boolean {
    currentSnackbarData?.dismiss()
    return showSnackbar(
        message = message,
        actionLabel = undoLabel,
        duration = SnackbarDuration.Long,
    ) == SnackbarResult.ActionPerformed
}

/**
 * Sheet content with a snackbar over its bottom edge. A modal sheet is its own
 * window, so the screen's snackbar host sits behind it. The minimum height
 * keeps the title clear of the snackbar when the sheet is nearly empty.
 */
@Composable
fun SheetSnackbarBox(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxWidth().heightIn(min = 240.dp)) {
        content()
        ChompassSnackbarHost(hostState, Modifier.align(Alignment.BottomCenter))
    }
}
