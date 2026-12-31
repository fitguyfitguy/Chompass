package app.chompass.ui.home

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.R
import app.chompass.services.OpenFoodFactsService.LookupFailure
import app.chompass.ui.components.ChompassDialog
import app.chompass.ui.components.ChompassDialogActions

/** A barcode lookup without a result. [barcode] is null when the scan held no product code. */
data class BarcodeFailure(val reason: LookupFailure, val barcode: String?) {
    @get:StringRes
    val titleRes: Int
        get() = when (reason) {
            LookupFailure.UNREADABLE -> R.string.barcode_unreadable_title
            LookupFailure.NOT_FOUND -> R.string.barcode_not_found_title
            LookupFailure.INCOMPLETE -> R.string.barcode_incomplete_title
            LookupFailure.OFFLINE, LookupFailure.TROUBLE -> R.string.error_barcode_lookup_failed
        }

    @get:StringRes
    val bodyRes: Int
        get() = when (reason) {
            LookupFailure.UNREADABLE -> R.string.barcode_unreadable_body
            LookupFailure.NOT_FOUND -> R.string.barcode_not_found_body
            LookupFailure.INCOMPLETE -> R.string.barcode_incomplete_body
            LookupFailure.OFFLINE -> R.string.barcode_offline_body
            LookupFailure.TROUBLE -> R.string.barcode_trouble_body
        }

    /** The same code can work in a moment, without another scan. */
    val canTryAgain: Boolean
        get() = barcode != null && (reason == LookupFailure.OFFLINE || reason == LookupFailure.TROUBLE)

    /** The code to add to Open Food Facts. */
    val notFoundCode: String?
        get() = barcode?.takeIf { reason == LookupFailure.NOT_FOUND }
}

/**
 * A barcode lookup that brought no food. The ways to still log it are a short
 * list; contributing the product and closing are the quiet actions below it.
 */
@Composable
internal fun BarcodeFailureDialog(
    failure: BarcodeFailure,
    onTryAgain: () -> Unit,
    /** Null while AI features are off: a label photo needs them. */
    onPhotographLabel: (() -> Unit)?,
    onScanAgain: () -> Unit,
    onEnterManually: () -> Unit,
    onAddToOpenFoodFacts: () -> Unit,
    onDismiss: () -> Unit,
) {
    ChompassDialog(onDismissRequest = onDismiss, scrollable = true) {
        Text(stringResource(failure.titleRes), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(failure.bodyRes), color = MaterialTheme.colorScheme.onSurfaceVariant)
        failure.barcode?.let { barcode ->
            SelectionContainer {
                Text(
                    barcode,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        Column(Modifier.fillMaxWidth()) {
            if (failure.canTryAgain) {
                BarcodeNextStepRow(Icons.Filled.Refresh, stringResource(R.string.barcode_try_again), onTryAgain)
            } else {
                BarcodeNextStepRow(Icons.Filled.QrCodeScanner, stringResource(R.string.barcode_scan_again), onScanAgain)
            }
            if (onPhotographLabel != null) {
                BarcodeNextStepRow(
                    Icons.Filled.PhotoCamera,
                    stringResource(R.string.barcode_photograph_label),
                    onPhotographLabel,
                )
            }
            BarcodeNextStepRow(Icons.Filled.Edit, stringResource(R.string.barcode_enter_manually), onEnterManually)
        }
        ChompassDialogActions(
            primaryText = stringResource(R.string.action_ok),
            onPrimary = onDismiss,
            dismissText = failure.notFoundCode?.let { stringResource(R.string.barcode_add_to_off) },
            onDismiss = onAddToOpenFoodFacts,
        )
    }
}

@Composable
private fun BarcodeNextStepRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
