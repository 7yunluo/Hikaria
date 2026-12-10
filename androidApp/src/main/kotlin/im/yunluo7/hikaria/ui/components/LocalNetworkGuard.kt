// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import im.yunluo7.hikaria.data.BridgeHealthClient

fun needsLocalNetworkPermission(context: Context, serverUrl: String): Boolean {
    if (Build.VERSION.SDK_INT < 36) return false
    if (!BridgeHealthClient.isLocalAddress(serverUrl)) return false
    return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) !=
        PackageManager.PERMISSION_GRANTED
}

@Composable
fun rememberLocalNetworkAction(
    onDenied: () -> Unit,
): (serverUrls: List<String>, action: () -> Unit) -> Unit {
    val context = LocalContext.current
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pendingAction
        pendingAction = null
        if (granted) {
            action?.invoke()
        } else {
            onDenied()
        }
    }
    return remember(context, launcher, onDenied) {
        { serverUrls, action ->
            if (serverUrls.any { needsLocalNetworkPermission(context, it) }) {
                pendingAction = action
                launcher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            } else {
                action()
            }
        }
    }
}
