package com.aksharlens.lens.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.aksharlens.core.debug.DevLog
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType

/**
 * CAMERA permission flow (TASKS A1): a friendly Ollie explainer first, then the system dialog.
 * If the child (or grown-up) says no, we never nag: "Ask a grown-up to allow the camera" with a
 * Settings button, plus a way into the demo page. Re-checks when the app comes back from Settings.
 */
@Composable
internal fun CameraPermissionGate(
    onExit: () -> Unit,
    onUseDemo: (() -> Unit)?,
    title: String = "Live Lens",
    explainer: String = "I need the camera to see your book. Then I can help you read it!",
    detail: String = "Put the phone on its stand above the page. Nothing is recorded or sent anywhere.",
    // Live Lens draws its own floating "?" over this screen, so its bar leaves the "?" out.
    barHelp: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasCamera(context)) }
    var asked by rememberSaveable { mutableStateOf(false) }
    // After a "Don't allow" Android may still show its dialog once more; then "Ask again" comes first.
    var canAskAgain by rememberSaveable { mutableStateOf(true) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        asked = true
        canAskAgain = canAskAgain(context, Manifest.permission.CAMERA)
        DevLog.i("lens", "camera permission ${if (ok) "granted" else "denied"}")
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = hasCamera(context) }

    if (granted) {
        content()
        return
    }

    AksharScreen {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val help = com.aksharlens.ui.guide.LocalGuideHelp.current
            androidx.compose.runtime.CompositionLocalProvider(com.aksharlens.ui.guide.LocalGuideHelp provides (if (barHelp) help else null)) {
                TopBar(title = title, onBack = onExit)
            }
            Spacer(Modifier.height(24.dp))
            if (!asked) {
                OllieSays(explainer)
                Text(
                    detail,
                    style = AksharType.BodyMd,
                    color = AksharColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                AksharButton(
                    "Allow camera",
                    onClick = { launcher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier.fillMaxWidth(),
                    style = ButtonStyle.Teal,
                    icon = Icons.Filled.CameraAlt,
                )
            } else {
                OllieSays("Ask a grown-up to allow the camera.")
                if (canAskAgain) {
                    AksharButton(
                        "Ask again",
                        onClick = { launcher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier.fillMaxWidth(),
                        style = ButtonStyle.Teal,
                        icon = Icons.Filled.CameraAlt,
                    )
                }
                AksharButton(
                    "Open settings",
                    onClick = { openAppSettings(context) },
                    modifier = Modifier.fillMaxWidth(),
                    style = if (canAskAgain) ButtonStyle.Outlined else ButtonStyle.Teal,
                    icon = Icons.Filled.Settings,
                )
            }
            if (onUseDemo != null) {
                AksharButton(
                    "Try the practice page",
                    onClick = onUseDemo,
                    modifier = Modifier.fillMaxWidth(),
                    style = ButtonStyle.OutlinedAmber,
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                )
            }
        }
    }
}

private fun hasCamera(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** True while Android will still show its permission dialog for [permission] (not denied for good). */
fun canAskAgain(context: Context, permission: String): Boolean {
    var c: Context? = context
    while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
    val activity = c as? android.app.Activity ?: return true
    return activity.shouldShowRequestPermissionRationale(permission)
}

/** The phone's settings page for Akshar, where a permission denied for good can be turned on. */
fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        DevLog.e("lens", "could not open app settings", e)
    }
}

