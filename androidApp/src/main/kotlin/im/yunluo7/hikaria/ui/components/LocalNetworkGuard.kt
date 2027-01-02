// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import im.yunluo7.hikaria.data.BridgeHealthClient
import im.yunluo7.hikaria.service.KeepAliveHelper
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton

/**
 * Android 17 (API 37, `Build.VERSION_CODES.CINNAMON_BUN`) 引入 `ACCESS_LOCAL_NETWORK` 运行时权限。
 * Android 16 (API 36) 及更低版本不存在该系统权限，局域网通信由 `INTERNET` 隐式授予。
 */
internal object LocalNetworkPermissionPolicy {
    const val MIN_LOCAL_NETWORK_PERMISSION_SDK: Int = 37

    fun isRuntimePermissionRequiredByOs(
        sdkInt: Int,
        isDangerousRuntimePermission: Boolean,
    ): Boolean = sdkInt >= MIN_LOCAL_NETWORK_PERMISSION_SDK && isDangerousRuntimePermission

    fun needsPermissionForUrl(
        sdkInt: Int,
        isDangerousRuntimePermission: Boolean,
        serverUrl: String,
        hasPermission: Boolean,
    ): Boolean {
        if (!isRuntimePermissionRequiredByOs(sdkInt, isDangerousRuntimePermission)) return false
        if (!BridgeHealthClient.requiresLocalNetworkPermissionAddress(serverUrl)) return false
        return !hasPermission
    }

    fun filterPermittedEndpoints(
        endpoints: List<String>,
        sdkInt: Int,
        isDangerousRuntimePermission: Boolean,
        hasPermission: Boolean,
    ): List<String> {
        if (!isRuntimePermissionRequiredByOs(sdkInt, isDangerousRuntimePermission) || hasPermission) {
            return endpoints
        }
        return endpoints.filterNot { url ->
            BridgeHealthClient.requiresLocalNetworkPermissionAddress(url)
        }
    }

    /**
     * 当用户显式触发操作，但系统因此前已永久拒绝而未弹出系统权限窗口时，
     * 展示应用内引导弹窗以便一键跳转至系统应用权限设置。
     */
    fun shouldShowSettingsGuideOnDenial(
        interactive: Boolean,
        wasPromptedBeforeLaunch: Boolean,
        hadRationaleBeforeLaunch: Boolean,
        hasRationaleAfterDenial: Boolean,
    ): Boolean = interactive &&
        wasPromptedBeforeLaunch &&
        !hadRationaleBeforeLaunch &&
        !hasRationaleAfterDenial
}

@Volatile
private var cachedLocalNetworkPermissionEnforced: Boolean? = null

fun isLocalNetworkPermissionEnforcedBySystem(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < LocalNetworkPermissionPolicy.MIN_LOCAL_NETWORK_PERMISSION_SDK) {
        return false
    }
    cachedLocalNetworkPermissionEnforced?.let { return it }
    val declaredAsDangerous = runCatching {
        val info = context.packageManager.getPermissionInfo(
            Manifest.permission.ACCESS_LOCAL_NETWORK,
            0,
        )
        info.protection == PermissionInfo.PROTECTION_DANGEROUS
    }.getOrDefault(false)
    cachedLocalNetworkPermissionEnforced = declaredAsDangerous
    return declaredAsDangerous
}

fun hasLocalNetworkPermission(context: Context): Boolean {
    if (!isLocalNetworkPermissionEnforcedBySystem(context)) return true
    return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) ==
        PackageManager.PERMISSION_GRANTED
}

fun needsLocalNetworkPermission(context: Context, serverUrl: String): Boolean {
    val enforced = isLocalNetworkPermissionEnforcedBySystem(context)
    if (!enforced) return false
    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) ==
        PackageManager.PERMISSION_GRANTED
    return LocalNetworkPermissionPolicy.needsPermissionForUrl(
        sdkInt = Build.VERSION.SDK_INT,
        isDangerousRuntimePermission = true,
        serverUrl = serverUrl,
        hasPermission = granted,
    )
}

fun filterEndpointsWithLocalNetworkPermission(context: Context, endpoints: List<String>): List<String> {
    val enforced = isLocalNetworkPermissionEnforcedBySystem(context)
    if (!enforced) return endpoints
    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) ==
        PackageManager.PERMISSION_GRANTED
    return LocalNetworkPermissionPolicy.filterPermittedEndpoints(
        endpoints = endpoints,
        sdkInt = Build.VERSION.SDK_INT,
        isDangerousRuntimePermission = true,
        hasPermission = granted,
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private data class PendingLocalNetworkRequest(
    val allowFallbackWithoutPermission: Boolean,
    val interactive: Boolean,
    val wasPromptedBeforeLaunch: Boolean,
    val hadRationaleBeforeLaunch: Boolean,
    val action: () -> Unit,
)

@Stable
class LocalNetworkActionLauncher internal constructor(
    private val runAction: (serverUrls: List<String>, isAutomatic: Boolean, action: () -> Unit) -> Unit,
    private val requestPermissionAction: (onGranted: () -> Unit) -> Unit,
) {
    operator fun invoke(
        serverUrls: List<String>,
        isAutomatic: Boolean = false,
        action: () -> Unit,
    ) {
        runAction(serverUrls, isAutomatic, action)
    }

    fun requestPermission(onGranted: () -> Unit = {}) {
        requestPermissionAction(onGranted)
    }
}

@Composable
fun rememberLocalNetworkAction(
    hasPromptedBefore: Boolean = false,
    onPrompted: () -> Unit = {},
    onPermissionResult: (Boolean) -> Unit = {},
    onPartialDenied: () -> Unit = {},
    onDenied: () -> Unit,
): LocalNetworkActionLauncher {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestHasPrompted by rememberUpdatedState(hasPromptedBefore)
    val latestOnPrompted by rememberUpdatedState(onPrompted)
    val latestOnPermissionResult by rememberUpdatedState(onPermissionResult)
    val latestOnPartialDenied by rememberUpdatedState(onPartialDenied)
    val latestOnDenied by rememberUpdatedState(onDenied)

    var pendingRequest by remember { mutableStateOf<PendingLocalNetworkRequest?>(null) }
    var settingsGuideRequest by remember { mutableStateOf<PendingLocalNetworkRequest?>(null) }
    var awaitingSettingsReturn by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && awaitingSettingsReturn) {
                awaitingSettingsReturn = false
                val req = settingsGuideRequest
                settingsGuideRequest = null
                val grantedNow = hasLocalNetworkPermission(context)
                latestOnPermissionResult(grantedNow)
                if (grantedNow) {
                    req?.action?.invoke()
                } else if (req?.allowFallbackWithoutPermission == true) {
                    latestOnPartialDenied()
                    req.action()
                } else if (req != null) {
                    latestOnDenied()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val req = pendingRequest
        pendingRequest = null
        val effectiveGranted = granted || hasLocalNetworkPermission(context)
        latestOnPermissionResult(effectiveGranted)
        if (effectiveGranted) {
            req?.action?.invoke()
            return@rememberLauncherForActivityResult
        }
        val activity = context.findActivity()
        val hasRationaleAfter = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_LOCAL_NETWORK)
        } == true
        val showGuide = req != null && LocalNetworkPermissionPolicy.shouldShowSettingsGuideOnDenial(
            interactive = req.interactive,
            wasPromptedBeforeLaunch = req.wasPromptedBeforeLaunch,
            hadRationaleBeforeLaunch = req.hadRationaleBeforeLaunch,
            hasRationaleAfterDenial = hasRationaleAfter,
        )
        if (showGuide) {
            settingsGuideRequest = req
        } else if (req?.allowFallbackWithoutPermission == true) {
            latestOnPartialDenied()
            req.action()
        } else if (req == null || req.interactive || !req.wasPromptedBeforeLaunch) {
            latestOnDenied()
        }
    }

    val activeGuide = settingsGuideRequest
    if (activeGuide != null && !awaitingSettingsReturn) {
        CenteredDialog(
            show = true,
            title = "需要本地网络权限",
            summary = "访问局域网 Bifröst 需要本地网络权限（位于系统应用权限的「附近设备」中）。系统当前不会再自动弹出授权窗口，请前往应用设置手动开启。",
            onDismissRequest = {
                settingsGuideRequest = null
                if (activeGuide.allowFallbackWithoutPermission) {
                    latestOnPartialDenied()
                    activeGuide.action()
                } else {
                    latestOnDenied()
                }
            },
            footer = {
                TextButton(
                    text = "取消",
                    onClick = {
                        settingsGuideRequest = null
                        if (activeGuide.allowFallbackWithoutPermission) {
                            latestOnPartialDenied()
                            activeGuide.action()
                        } else {
                            latestOnDenied()
                        }
                    },
                )
                TextButton(
                    text = "去设置",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        awaitingSettingsReturn = true
                        KeepAliveHelper.launchSettingsIntent(
                            context,
                            KeepAliveHelper.createAppDetailsIntent(context),
                        )
                    },
                )
            },
        )
    }

    return remember(context, launcher) {
        LocalNetworkActionLauncher(
            runAction = { serverUrls, isAutomatic, action ->
                awaitingSettingsReturn = false
                settingsGuideRequest = null
                val anyNeeds = serverUrls.any { needsLocalNetworkPermission(context, it) }
                if (!anyNeeds) {
                    action()
                } else {
                    val allowFallback = serverUrls.any { !needsLocalNetworkPermission(context, it) }
                    val promptedBefore = latestHasPrompted
                    if (isAutomatic && promptedBefore) {
                        if (allowFallback) {
                            action()
                        }
                    } else {
                        val activity = context.findActivity()
                        val hadRationale = activity?.let {
                            ActivityCompat.shouldShowRequestPermissionRationale(
                                it,
                                Manifest.permission.ACCESS_LOCAL_NETWORK,
                            )
                        } == true
                        pendingRequest = PendingLocalNetworkRequest(
                            allowFallbackWithoutPermission = allowFallback,
                            interactive = !isAutomatic,
                            wasPromptedBeforeLaunch = promptedBefore,
                            hadRationaleBeforeLaunch = hadRationale,
                            action = action,
                        )
                        latestOnPrompted()
                        launcher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                    }
                }
            },
            requestPermissionAction = { onGranted ->
                awaitingSettingsReturn = false
                settingsGuideRequest = null
                if (hasLocalNetworkPermission(context)) {
                    latestOnPermissionResult(true)
                    onGranted()
                } else {
                    val promptedBefore = latestHasPrompted
                    val activity = context.findActivity()
                    val hadRationale = activity?.let {
                        ActivityCompat.shouldShowRequestPermissionRationale(
                            it,
                            Manifest.permission.ACCESS_LOCAL_NETWORK,
                        )
                    } == true
                    pendingRequest = PendingLocalNetworkRequest(
                        allowFallbackWithoutPermission = false,
                        interactive = true,
                        wasPromptedBeforeLaunch = promptedBefore,
                        hadRationaleBeforeLaunch = hadRationale,
                        action = onGranted,
                    )
                    latestOnPrompted()
                    launcher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                }
            },
        )
    }
}
