package app.chompass.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.R
import app.chompass.data.AnalysisQueueStore
import app.chompass.models.QueuedAnalysis
import app.chompass.ui.components.ChompassDialog
import app.chompass.ui.components.ChompassDialogActions
import app.chompass.ui.components.ChompassSurface
import app.chompass.ui.components.QueueThumb
import app.chompass.ui.components.rememberQueueThumbnail
import java.util.UUID

/** Home's rows for analyses in the background: running, ready to review, or failed. */
@Composable
internal fun AnalysisStatusRows(
    rows: List<AnalysisStatusRow>,
    store: AnalysisQueueStore,
    onReopen: () -> Unit,
    onCancel: () -> Unit,
    onReview: (UUID) -> Unit,
    onRetry: (UUID) -> Unit,
    onOpenQueue: () -> Unit,
    onDismiss: (UUID) -> Unit,
) {
    rows.forEach { row ->
        when (row) {
            is AnalysisStatusRow.Running -> StatusRow(
                item = row.item,
                store = store,
                title = row.item.title(),
                status = when {
                    !row.started -> stringResource(R.string.analysis_row_waiting)
                    row.waiting > 0 -> stringResource(R.string.analysis_row_running_more, row.waiting)
                    else -> stringResource(R.string.analysis_row_running)
                },
                onClick = if (row.started) onReopen else onOpenQueue,
            ) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                if (row.started) CloseButton(stringResource(R.string.cd_cancel_analysis), onCancel)
            }
            is AnalysisStatusRow.Ready -> StatusRow(
                item = row.item,
                store = store,
                title = row.item.result?.name?.takeIf { it.isNotBlank() } ?: row.item.title(),
                status = stringResource(R.string.entry_analysis_ready).withMore(row.more),
                onClick = { onReview(row.item.id) },
            ) {
                CloseButton(stringResource(R.string.cd_discard_analysis_result)) { onDismiss(row.item.id) }
            }
            is AnalysisStatusRow.Failed -> StatusRow(
                item = row.item,
                store = store,
                title = row.item.title(),
                status = (row.item.error?.takeIf { it.isNotBlank() } ?: stringResource(R.string.analysis_queue_failed))
                    .withMore(row.more),
                isError = true,
                onClick = onOpenQueue,
            ) {
                TextButton(onClick = { onRetry(row.item.id) }) { Text(stringResource(R.string.action_retry)) }
                CloseButton(stringResource(R.string.analysis_keep_for_later)) { onDismiss(row.item.id) }
            }
        }
    }
}

@Composable
private fun QueuedAnalysis?.title(): String =
    this?.note?.takeIf { it.isNotBlank() } ?: stringResource(R.string.analysis_queue_photo_only)

@Composable
private fun String.withMore(more: Int): String =
    if (more > 0) stringResource(R.string.analysis_row_more, this, more) else this

@Composable
private fun StatusRow(
    item: QueuedAnalysis?,
    store: AnalysisQueueStore,
    title: String,
    status: String,
    isError: Boolean = false,
    onClick: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    ChompassSurface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        cornerRadius = 16.dp,
        padding = 0.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusThumbnail(item?.imageFilenames?.firstOrNull(), store)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(
                    title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    status,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = if (isError) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            actions()
        }
    }
}

@Composable
private fun CloseButton(description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            Icons.Filled.Close,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun StatusThumbnail(filename: String?, store: AnalysisQueueStore) {
    Box(
        Modifier
            .size(40.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        when (val thumb = rememberQueueThumbnail(filename, store)) {
            is QueueThumb.Ready -> Image(
                bitmap = thumb.bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            else -> Icon(
                Icons.Filled.Restaurant,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Snackbar for a background result (Review), a cancelled run (Delete) or a failed re-run. */
@Composable
internal fun AnalysisNoticeEffect(
    notice: AnalysisNotice?,
    snackbarHostState: SnackbarHostState,
    onReview: (UUID) -> Unit,
    onDelete: (UUID) -> Unit,
    onShown: (AnalysisNotice) -> Unit,
) {
    val message = when (notice) {
        is AnalysisNotice.Ready -> stringResource(R.string.analysis_ready_snackbar, notice.name)
        is AnalysisNotice.Cancelled -> stringResource(R.string.analysis_cancelled_snackbar)
        is AnalysisNotice.RerunFailed -> stringResource(R.string.analysis_rerun_failed_snackbar)
        null -> return
    }
    val review = stringResource(R.string.analysis_review_action)
    val delete = stringResource(R.string.action_delete)
    val action = when (notice) {
        is AnalysisNotice.Ready -> review
        is AnalysisNotice.Cancelled -> delete.takeIf { notice.deletable }
        is AnalysisNotice.RerunFailed -> review.takeIf { notice.reviewable }
    }
    LaunchedEffect(notice) {
        val result = snackbarHostState.showSnackbar(message, action, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) {
            when (notice) {
                is AnalysisNotice.Ready -> onReview(notice.id)
                is AnalysisNotice.Cancelled -> onDelete(notice.id)
                is AnalysisNotice.RerunFailed -> onReview(notice.id)
            }
        }
        onShown(notice)
    }
}

/**
 * Photo and note could not be written, so nothing was sent either. They exist
 * only in memory: the dialog leaves by a decision, never by a tap beside it.
 */
@Composable
internal fun UnsavedAnalysisDialog(onRetry: () -> Unit, onDiscard: () -> Unit) {
    ChompassDialog(onDismissRequest = {}) {
        Text(stringResource(R.string.error_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            stringResource(R.string.analysis_not_saved),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.analysis_not_saved_input_kept),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChompassDialogActions(
            primaryText = stringResource(R.string.action_retry),
            onPrimary = onRetry,
            dismissText = stringResource(R.string.action_discard),
            onDismiss = onDiscard,
        )
    }
}
