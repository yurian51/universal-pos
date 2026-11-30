package space.altavox.ui.hardware

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * Returns true if [Manifest.permission.CAMERA] has been granted to this app.
 */
fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

/**
 * Checks [hasCameraPermission] and invokes [onGranted] immediately when granted,
 * or launches [requestPermission] to request [Manifest.permission.CAMERA] at runtime
 * before launching the barcode scanner screen.
 */
fun requestCameraPermissionBeforeScanner(
    context: Context,
    requestPermission: () -> Unit,
    onGranted: () -> Unit
) {
    if (hasCameraPermission(context)) {
        onGranted()
    } else {
        requestPermission()
    }
}

/**
 * Remembers a runtime [Manifest.permission.CAMERA] permission requester to be invoked before
 * launching the barcode scanner screen.
 *
 * - If camera permission is already granted, [onLaunchScanner] is called immediately.
 * - Otherwise, the system runtime permission dialog is requested first, and [onLaunchScanner] is
 *   called as soon as permission is granted.
 * - If denied, presents a Material 3 rationale/settings dialog allowing the user to retry, open
 *   App Settings (if permanently denied), or continue with manual/USB barcode entry.
 */
@Composable
fun rememberCameraPermissionForScanner(
    onLaunchScanner: () -> Unit,
    onPermissionDenied: () -> Unit = {}
): () -> Unit {
    val context = LocalContext.current
    val latestOnLaunch by rememberUpdatedState(onLaunchScanner)
    val latestOnDenied by rememberUpdatedState(onPermissionDenied)
    var showDeniedDialog by remember { mutableStateOf(false) }
    var permanentlyDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showDeniedDialog = false
            permanentlyDenied = false
            latestOnLaunch()
        } else {
            val activity = context.findActivity()
            permanentlyDenied = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.CAMERA
                )
            showDeniedDialog = true
            latestOnDenied()
        }
    }

    if (showDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showDeniedDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Camera Permission Needed") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (permanentlyDenied) {
                            "Camera access is currently disabled for Universal POS. Enable Camera in App Settings to scan barcodes, or continue with manual / USB barcode entry."
                        } else {
                            "Universal POS needs camera access to scan product barcodes with ML Kit. You can grant permission now or enter barcodes manually."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                if (permanentlyDenied) {
                    Button(
                        onClick = {
                            showDeniedDialog = false
                            openAppPermissionSettings(context)
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("camera_permission_settings_button")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Settings, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Open Settings")
                        }
                    }
                } else {
                    Button(
                        onClick = {
                            showDeniedDialog = false
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("camera_permission_retry_button")
                    ) {
                        Text("Allow Camera")
                    }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            showDeniedDialog = false
                            latestOnLaunch()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("camera_permission_manual_button")
                    ) {
                        Text("Manual Entry")
                    }
                    TextButton(
                        onClick = { showDeniedDialog = false },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("camera_permission_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    return remember(context, permissionLauncher) {
        {
            requestCameraPermissionBeforeScanner(
                context = context,
                requestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onGranted = { latestOnLaunch() }
            )
        }
    }
}

private fun openAppPermissionSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
