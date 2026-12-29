package app.chompass.ui.home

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
import app.chompass.ui.components.ChompassDialog
import app.chompass.ui.components.ChompassDialogActions

/**
 * A scanned code Open Food Facts does not know. The three ways to still log the
 * food are a short list; contributing the product and closing are the quiet
 * actions below it.
 */
@Composable
internal fun BarcodeNotFoundDialog(
    barcode: String,
    /** Null while AI features are off: a label photo needs them. */
    onPhotographLabel: (() -> Unit)?,
    onScanAgain: () -> Unit,
    onEnterManually: () -> Unit,
    onAddToOpenFoodFacts: () -> Unit,
    onDismiss: () -> Unit,
) {
    ChompassDialog(onDismissRequest = onDismiss, scrollable = true) {
        Text(stringResource(R.string.barcode_not_found_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.barcode_not_found_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
        SelectionContainer {
            Text(
                barcode,
                fontFamily = FontFamily.Monospace,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Column(Modifier.fillMaxWidth()) {
            BarcodeNextStepRow(Icons.Filled.QrCodeScanner, stringResource(R.string.barcode_scan_again), onScanAgain)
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
            dismissText = stringResource(R.string.barcode_add_to_off),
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
