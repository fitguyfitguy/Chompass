package app.chompass.ui.home

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.chompass.R
import app.chompass.models.FoodEntry
import app.chompass.services.BarcodeCodeNormalizer
import app.chompass.ui.components.ChompassDialog
import app.chompass.ui.components.ChompassDialogActions
import app.chompass.ui.components.ChompassTextField

/**
 * The code a scan finds this food by: tap to type or scan one, X removes it.
 * [findOwner] names the food that has the code now; saving moves it (see
 * FoodRepository.moveBarcode).
 */
@Composable
internal fun SheetBarcodeRow(
    barcode: String?,
    foodKey: String,
    findOwner: suspend (String) -> FoodEntry?,
    onChange: (String?) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var otherFood by remember(barcode) { mutableStateOf<String?>(null) }
    LaunchedEffect(barcode) {
        otherFood = barcode?.let { findOwner(it) }?.takeIf { it.favoriteKey != foodKey }?.name
    }
    SheetPillCard {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { editing = true }
                .heightIn(min = 48.dp)
                .padding(start = 18.dp, end = if (barcode == null) 18.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.product_barcode), fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text(
                barcode ?: stringResource(R.string.barcode_add),
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.primary,
            )
            if (barcode != null) {
                IconButton(onClick = { onChange(null) }) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_remove_barcode),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        otherFood?.let { name ->
            Text(
                stringResource(R.string.barcode_moves, name),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp),
            )
        }
    }
    if (editing) {
        BarcodeDialog(
            initial = barcode.orEmpty(),
            onDone = { code ->
                onChange(code)
                editing = false
            },
            onDismiss = { editing = false },
        )
    }
}

@Composable
private fun BarcodeDialog(initial: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf(initial) }
    var error by rememberSaveable { mutableStateOf<Int?>(null) }
    var scanning by rememberSaveable { mutableStateOf(false) }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scanning = true else error = R.string.camera_permission_denied_barcode
    }
    ChompassDialog(onDismissRequest = onDismiss) {
        Text(stringResource(R.string.product_barcode), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        ChompassTextField(
            value = text,
            onValueChange = {
                text = it
                error = null
            },
            placeholder = stringResource(R.string.barcode_number),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            trailingIcon = {
                IconButton(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                        if (granted == PackageManager.PERMISSION_GRANTED) {
                            scanning = true
                        } else {
                            cameraPermission.launch(Manifest.permission.CAMERA)
                        }
                    },
                ) {
                    Icon(
                        Icons.Filled.QrCodeScanner,
                        contentDescription = stringResource(R.string.cd_scan_barcode),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let {
            Text(
                stringResource(it),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        ChompassDialogActions(
            primaryText = stringResource(R.string.action_done),
            onPrimary = {
                val code = BarcodeCodeNormalizer.normalize(text)
                if (code == null) error = R.string.barcode_invalid else onDone(code)
            },
            primaryEnabled = text.isNotBlank(),
            dismissText = stringResource(R.string.action_cancel),
            onDismiss = onDismiss,
        )
    }
    if (scanning) {
        BarcodeScannerSheet(
            onBarcode = { raw ->
                scanning = false
                BarcodeCodeNormalizer.normalize(raw)?.let(onDone)
            },
            onDismiss = { scanning = false },
        )
    }
}
