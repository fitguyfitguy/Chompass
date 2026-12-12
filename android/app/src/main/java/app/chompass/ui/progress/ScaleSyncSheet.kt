package app.chompass.ui.progress

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.R
import app.chompass.scale.ScaleSyncState
import app.chompass.ui.components.ChompassBottomSheet
import com.health.openscale.core.utils.LogManager

/**
 * Bottom sheet driving one native BLE scale sync run (Progress → Scale metrics →
 * Sync from scale). Permission flow is intentionally a standard
 * RequestMultiplePermissions contract here — unlike the Health Connect contract,
 * which must sit on MainActivity for its session lifecycle. The feature is gated
 * to Android 12+ by the caller (ProgressScreen), so only the BLUETOOTH_SCAN /
 * BLUETOOTH_CONNECT pair is requested; no pre-31 location fallback exists.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScaleSyncSheet(
    syncState: ScaleSyncState,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onUserSelected: (Int) -> Unit,
    onConsentEntered: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var permissionDenied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.all { it }) {
            permissionDenied = false
            onStart()
        } else {
            permissionDenied = true
            LogManager.w("ChompassScaleSync", "nearby-devices permission denied")
        }
    }

    ChompassBottomSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Bluetooth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    stringResource(R.string.progress_sync_scale_metrics),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            when (val state = syncState) {
                ScaleSyncState.Idle -> {
                    Text(
                        stringResource(R.string.progress_sync_scale_rationale),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (permissionDenied) {
                        Text(
                            stringResource(R.string.scale_sync_permission_denied),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= 31) {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.BLUETOOTH_SCAN,
                                        Manifest.permission.BLUETOOTH_CONNECT,
                                    ),
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(
                                if (permissionDenied) R.string.action_retry
                                else R.string.progress_sync_scale_grant
                            )
                        )
                    }
                }

                ScaleSyncState.Scanning -> {
                    SyncBusyRow(text = stringResource(R.string.progress_sync_scale_scanning), onCancel = onCancel)
                }

                is ScaleSyncState.Connecting -> SyncBusyRow(
                    text = stringResource(R.string.progress_sync_scale_reading, state.deviceName),
                    onCancel = onCancel,
                )

                is ScaleSyncState.Reading -> SyncBusyRow(
                    text = stringResource(R.string.progress_sync_scale_reading, state.deviceName),
                    onCancel = onCancel,
                )

                is ScaleSyncState.AwaitingUser -> {
                    val hasSlots = state.ids.any { it != -1 }
                    if (hasSlots) {
                        Text(
                            stringResource(R.string.progress_sync_scale_user_title),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        // The handler's labels end with its own localized
                        // "create new user" row (id −1); one app-side register row
                        // replaces it here.
                        state.labels.forEachIndexed { index, label ->
                            if (state.ids[index] == -1) return@forEachIndexed
                            OutlinedButton(
                                onClick = { onUserSelected(state.ids[index]) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(label)
                            }
                        }
                    } else {
                        // The scale itself has no stored profiles (display shows
                        // "U -"): guide to the SET button, or register from here.
                        Text(
                            stringResource(R.string.progress_sync_scale_empty_slots),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = { onUserSelected(-1) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.progress_sync_scale_user_new))
                    }
                    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }

                is ScaleSyncState.AwaitingConsent -> {
                    var consentText by remember { mutableStateOf("") }
                    if (state.rejected) {
                        Text(
                            stringResource(R.string.progress_sync_scale_consent_rejected),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(
                        stringResource(
                            R.string.progress_sync_scale_consent_slot,
                            state.scaleIndex,
                            state.deviceName,
                        ),
                        fontSize = 14.sp,
                    )
                    OutlinedTextField(
                        value = consentText,
                        onValueChange = { consentText = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text(stringResource(R.string.progress_sync_scale_consent_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Button(
                        onClick = { consentText.toIntOrNull()?.let(onConsentEntered) },
                        enabled = (consentText.toIntOrNull() ?: -1) in 0..9999,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.action_ok))
                    }
                    if (state.rejected) {
                        // Escape hatch for a slot owned by the scale's own app:
                        // register a fresh profile instead of fighting the code.
                        OutlinedButton(
                            onClick = { onUserSelected(-1) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.progress_sync_scale_user_new))
                        }
                    }
                    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }

                is ScaleSyncState.Done -> {
                    Text(
                        stringResource(R.string.progress_sync_scale_done, state.importedCount),
                        fontSize = 14.sp,
                    )
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.action_done))
                    }
                }

                is ScaleSyncState.BondIssue -> {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    Text(
                        stringResource(R.string.progress_sync_scale_bt_unpair),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Button(
                        onClick = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.progress_sync_scale_bt_settings))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = {
                                onCancel()
                                onStart()
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.action_retry))
                        }
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.action_done))
                        }
                    }
                }

                is ScaleSyncState.Failed -> {
                    Text(
                        stringResource(R.string.progress_sync_scale_failed, state.message),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = {
                                onCancel()
                                onStart()
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.action_retry))
                        }
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.action_done))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncBusyRow(text: String, onCancel: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator(modifier = Modifier.padding(4.dp))
        Text(text, fontSize = 14.sp)
    }
    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.action_cancel))
    }
}
