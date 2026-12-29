package app.chompass.ui.home

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.chompass.R
import app.chompass.ui.components.ChompassDialog
import app.chompass.ui.components.ChompassDialogActions

/** What the camera was needed for when its permission was denied. */
internal enum class CameraUse { PHOTO, BARCODE }

/**
 * Express mode: a fresh camera photo goes straight to analysis, in line behind
 * one that still runs. A photo added to an existing set is staged instead.
 */
internal fun shouldAnalyzeOnCapture(
    expressMode: Boolean,
    addsToStaged: Boolean,
): Boolean = expressMode && !addsToStaged

@Composable
internal fun CameraPermissionDeniedDialog(
    use: CameraUse,
    onPickFromGallery: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    ChompassDialog(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.camera_permission_denied_title),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            stringResource(
                when (use) {
                    CameraUse.PHOTO -> R.string.camera_permission_denied_photo
                    CameraUse.BARCODE -> R.string.camera_permission_denied_barcode
                },
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val openSettings = stringResource(R.string.onboarding_notifications_open_settings)
        when (use) {
            CameraUse.PHOTO -> {
                ChompassDialogActions(
                    primaryText = stringResource(R.string.add_food_photo_gallery),
                    onPrimary = onPickFromGallery,
                    dismissText = openSettings,
                    onDismiss = onOpenSettings,
                )
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
            CameraUse.BARCODE -> ChompassDialogActions(
                primaryText = openSettings,
                onPrimary = onOpenSettings,
                dismissText = stringResource(R.string.action_cancel),
                onDismiss = onDismiss,
            )
        }
    }
}

internal fun Context.openAppDetailsSettings() {
    runCatching {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package", packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
