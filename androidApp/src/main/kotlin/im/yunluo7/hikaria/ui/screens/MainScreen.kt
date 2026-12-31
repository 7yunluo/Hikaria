// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.HikariaApplication
import im.yunluo7.hikaria.R
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.AppTab
import im.yunluo7.hikaria.data.GithubActionsUpdateController
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.data.DEFAULT_TWO_PANE_LEFT_RATIO
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.protocol.Ed25519Auth
import im.yunluo7.hikaria.service.KeepAliveHelper
import im.yunluo7.hikaria.ui.components.AiGlowEffect
import im.yunluo7.hikaria.ui.components.AiSparkleIcon
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.CollapsibleTopBar
import im.yunluo7.hikaria.ui.components.TWO_PANE_DIVIDER_THICKNESS
import im.yunluo7.hikaria.ui.components.TitleCollapse
import im.yunluo7.hikaria.ui.components.TwoPaneResizeHandleOverlay
import im.yunluo7.hikaria.ui.components.clampTwoPaneLeftRatio
import im.yunluo7.hikaria.ui.components.computeOverlayParallaxProgress
import im.yunluo7.hikaria.ui.components.computePredictiveBackCardTransform
import im.yunluo7.hikaria.ui.components.drawSwipeBackEdgeShadow
import im.yunluo7.hikaria.ui.components.isTwoPane
import im.yunluo7.hikaria.ui.components.needsLocalNetworkPermission
import im.yunluo7.hikaria.ui.components.rememberContinuousAiPhase
import im.yunluo7.hikaria.ui.components.rememberImeTargetVisible
import im.yunluo7.hikaria.ui.components.rememberLocalNetworkAction
import im.yunluo7.hikaria.ui.components.rememberPredictiveBackState
import im.yunluo7.hikaria.ui.components.rememberStableInsets
import im.yunluo7.hikaria.ui.components.rememberSwipeBackState
import im.yunluo7.hikaria.ui.components.swipeBackGesture
import im.yunluo7.hikaria.ui.liquid.LiquidGlassNavigationBar
import im.yunluo7.hikaria.ui.liquid.NAVIGATION_BAR_THICKNESS
import im.yunluo7.hikaria.ui.liquid.NavTabBadge
import im.yunluo7.hikaria.ui.liquid.formatNavUnreadBadge
import im.yunluo7.hikaria.ui.theme.LocalBackdropBlurSupported
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalLiquidGlass
import im.yunluo7.hikaria.voice.AndroidVoiceCallHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

private val ChatTabIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ChatBubbleTab",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(4f, 4f)
            lineTo(20f, 4f)
            quadTo(22f, 4f, 22f, 6f)
            lineTo(22f, 16f)
            quadTo(22f, 18f, 20f, 18f)
            lineTo(8.5f, 18f)
            lineTo(4f, 21.5f)
            lineTo(4f, 18f)
            quadTo(2f, 18f, 2f, 16f)
            lineTo(2f, 6f)
            quadTo(2f, 4f, 4f, 4f)
            close()
        }
    }.build()
}

private val ContactsTabIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ContactsTab",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        // Head
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 4f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.99f, 4f)
            close()
        }
        // Shoulders
        path(fill = SolidColor(Color.Black)) {
            moveTo(4f, 19.5f)
            curveTo(4f, 15.8f, 7.6f, 13.8f, 12f, 13.8f)
            curveTo(16.4f, 13.8f, 20f, 15.8f, 20f, 19.5f)
            lineTo(20f, 20.5f)
            lineTo(4f, 20.5f)
            close()
        }
    }.build()
}

private val PanelEaseOutQuint = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
private val PanelExitEasing = CubicBezierEasing(0.2f, 0f, 0.6f, 1f)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MainScreen(store: AppStore) {
    val context = LocalContext.current
    val app = context.applicationContext as? HikariaApplication
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var accountMenuAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    val topBarAccountBoundsRef = remember { arrayOf(Rect.Zero) }
    var showAddAccountDialog by remember { mutableStateOf(false) }
    val withLocalNetwork = rememberLocalNetworkAction {
        Toast.makeText(context, "未授予本地网络权限，无法访问局域网 Bifröst", Toast.LENGTH_SHORT).show()
    }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        store.markNotificationPermissionPrompted()
        store.onNotificationPermissionChanged(granted)
    }
    MainScreenSideEffects(
        store = store,
        context = context,
        withLocalNetwork = withLocalNetwork,
        notifPermissionLauncher = notifPermissionLauncher,
    )
    val onStatusPillClick = remember(store, withLocalNetwork, scope) {
        {
            val serverUrls = store.prefsState.bridgeConfig.serverUrls
            when (val session = store.sessionState) {
                is BridgeSessionState.NeedSetup -> store.openLoginDialog()
                is BridgeSessionState.Connected -> {
                    if (!session.account.online) {
                        store.reLoginQq()
                    } else {
                        withLocalNetwork(serverUrls) {
                            scope.launch { store.testBridgeConnection() }
                        }
                    }
                }
                else -> {
                    if (Ed25519Auth.isValidPrivateKeyHex(store.prefsState.bridgeConfig.privateKey)) {
                        withLocalNetwork(serverUrls) {
                            store.connectBridge()
                        }
                    } else {
                        withLocalNetwork(serverUrls) {
                            scope.launch { store.testBridgeConnection() }
                        }
                    }
                }
            }
        }
    }
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val uiScale by remember(store) {
        derivedStateOf { store.prefsState.uiScale.coerceAtLeast(0.5f) }
    }
    val screenW = (configuration.screenWidthDp / uiScale).toInt().coerceAtLeast(1)
    val screenH = (configuration.screenHeightDp / uiScale).toInt().coerceAtLeast(1)

    val imeInsets = WindowInsets.ime
    val imeBottomPx = remember(imeInsets, density) { derivedStateOf { imeInsets.getBottom(density) } }
    val imeHidden by remember(imeBottomPx) { derivedStateOf { imeBottomPx.value == 0 } }
    val imeOpen = rememberImeTargetVisible() || !imeHidden
    val insetResetKey = remember(configuration.orientation, screenW, screenH) {
        (configuration.orientation.toLong() shl 40) or
            ((screenW.toLong() and 0xFFFFFL) shl 20) or
            (screenH.toLong() and 0xFFFFFL)
    }
    val systemLive = WindowInsets.systemBars
    val stableSystemInsets = rememberStableInsets(systemLive, imeOpen, insetResetKey)

    val twoPane = isTwoPane(screenW.dp)

    val barInset = stableSystemInsets
        .only(WindowInsetsSides.Bottom)
        .asPaddingValues()
        .calculateBottomPadding()
    val bottomBarMargin = if (barInset != 0.dp) 8.dp + barInset else 20.dp
    val rootBottomSpacer = bottomBarMargin + NAVIGATION_BAR_THICKNESS + 16.dp

    val selectedRoomId = store.selectedRoomId
    val hasSelectedRoom by remember(store) {
        derivedStateOf {
            val id = store.selectedRoomId ?: return@derivedStateOf false
            store.rooms.any { it.roomId == id }
        }
    }
    val showSinglePaneChat = !twoPane && hasSelectedRoom
    val settingsBackStack = remember { mutableStateListOf<SettingsDestination>() }
    val cachedSettingsDestRef = remember { arrayOfNulls<SettingsDestination>(1) }
    val currentSettingsDest = settingsBackStack.lastOrNull()
    if (currentSettingsDest != null) {
        cachedSettingsDestRef[0] = currentSettingsDest
    }
    val hasSettingsSubPage = currentSettingsDest != null
    var showSystemRequestsFromNotification by remember { mutableStateOf(false) }
    LaunchedEffect(store.notificationNavSeq) {
        if (store.notificationNavSeq > 0) {
            settingsBackStack.clear()
        }
    }
    LaunchedEffect(store.pendingOpenSystemRequests) {
        if (store.consumePendingOpenSystemRequests()) {
            settingsBackStack.clear()
            showSystemRequestsFromNotification = true
        }
    }

    var cachedSinglePaneRoomId by remember { mutableStateOf<Long?>(null) }
    if (hasSelectedRoom && selectedRoomId != null && cachedSinglePaneRoomId != selectedRoomId) {
        cachedSinglePaneRoomId = selectedRoomId
    }

    var showGroupAssistant by remember { mutableStateOf(false) }
    val showSinglePaneGroupAssistant = !twoPane && showGroupAssistant
    val effectiveNotificationMode by remember(store) {
        derivedStateOf { store.effectiveNotificationMode }
    }
    LaunchedEffect(store.selectedTab, effectiveNotificationMode) {
        if (store.selectedTab != AppTab.ROOMS || effectiveNotificationMode != NotificationMode.QQ_NATIVE) {
            showGroupAssistant = false
        }
    }

    val chatBackState = rememberPredictiveBackState()
    val chatSwipeState = rememberSwipeBackState()
    var chatSwipeBackEnabled by remember { mutableStateOf(true) }
    var skipNextChatExitAnim by remember { mutableStateOf(false) }

    val groupAssistantBackState = rememberPredictiveBackState()
    val groupAssistantSwipeState = rememberSwipeBackState()
    var skipNextAssistantExitAnim by remember { mutableStateOf(false) }

    val settingsBackState = rememberPredictiveBackState()
    var skipNextSettingsExitAnim by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val clearInputFocus = remember(focusManager, keyboardController) {
        {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            Unit
        }
    }
    val onOpenRoom = remember(store, clearInputFocus) {
        { roomId: Long ->
            clearInputFocus()
            store.openRoom(roomId)
        }
    }
    val onOpenGroupAssistant = remember(clearInputFocus) {
        {
            clearInputFocus()
            skipNextAssistantExitAnim = false
            showGroupAssistant = true
        }
    }
    val onOpenContact = remember(store, clearInputFocus) {
        { contact: im.yunluo7.hikaria.model.ContactItem ->
            clearInputFocus()
            store.openContact(contact)
        }
    }
    val onOpenSettingsDestination = remember(clearInputFocus, settingsBackStack) {
        { dest: SettingsDestination ->
            clearInputFocus()
            settingsBackStack.add(dest)
            Unit
        }
    }
    val onOpenRoomWallpaper = remember(settingsBackStack) {
        { rid: Long ->
            settingsBackStack.add(SettingsDestination.ChatWallpaper(rid))
            Unit
        }
    }
    val onOpenAiSettings = remember(onOpenSettingsDestination) {
        { onOpenSettingsDestination(SettingsDestination.Features) }
    }
    val onOpenAiAssistant = remember(store, clearInputFocus, settingsBackStack) {
        {
            clearInputFocus()
            settingsBackStack.clear()
            store.selectTab(AppTab.ROOMS)
            store.openAiAssistantRoom()
        }
    }
    val onCloseSinglePaneChat = remember(store, clearInputFocus) {
        {
            clearInputFocus()
            store.closeRoom()
        }
    }
    val onSwipeBackEnabledChanged = remember { { enabled: Boolean -> chatSwipeBackEnabled = enabled } }

    LaunchedEffect(showSinglePaneChat, selectedRoomId) {
        if (showSinglePaneChat) {
            clearInputFocus()
            chatBackState.reset()
            chatSwipeState.reset()
            skipNextChatExitAnim = false
            chatSwipeBackEnabled = true
        }
    }
    LaunchedEffect(showSinglePaneGroupAssistant) {
        if (showSinglePaneGroupAssistant) {
            clearInputFocus()
            groupAssistantBackState.reset()
            groupAssistantSwipeState.reset()
            skipNextAssistantExitAnim = false
        }
    }
    LaunchedEffect(hasSettingsSubPage, currentSettingsDest) {
        if (hasSettingsSubPage) {
            clearInputFocus()
            settingsBackState.reset()
            skipNextSettingsExitAnim = false
        }
    }

    PredictiveBackHandler(enabled = hasSettingsSubPage) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                settingsBackState.updateDrag(backEvent.progress, backEvent.swipeEdge)
            }
            if (!settingsBackState.isExiting && settingsBackStack.isNotEmpty()) {
                if (settingsBackStack.size == 1) {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    settingsBackState.finishExit(scope) {
                        skipNextSettingsExitAnim = true
                        if (settingsBackStack.isNotEmpty()) {
                            settingsBackStack.removeAt(settingsBackStack.lastIndex)
                        }
                    }
                } else {
                    settingsBackStack.removeAt(settingsBackStack.lastIndex)
                    settingsBackState.reset()
                }
            }
        } catch (e: CancellationException) {
            settingsBackState.cancelDrag(scope)
            throw e
        }
    }

    PredictiveBackHandler(enabled = showSinglePaneChat && !hasSettingsSubPage) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                chatBackState.updateDrag(backEvent.progress, backEvent.swipeEdge)
            }
            if (!chatBackState.isExiting) {
                focusManager.clearFocus()
                keyboardController?.hide()
                chatBackState.finishExit(scope) {
                    skipNextChatExitAnim = true
                    store.closeRoom()
                }
            }
        } catch (e: CancellationException) {
            chatBackState.cancelDrag(scope)
            throw e
        }
    }

    PredictiveBackHandler(enabled = showSinglePaneGroupAssistant && !showSinglePaneChat && !hasSettingsSubPage) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                groupAssistantBackState.updateDrag(backEvent.progress, backEvent.swipeEdge)
            }
            if (!groupAssistantBackState.isExiting) {
                focusManager.clearFocus()
                keyboardController?.hide()
                groupAssistantBackState.finishExit(scope) {
                    skipNextAssistantExitAnim = true
                    showGroupAssistant = false
                }
            }
        } catch (e: CancellationException) {
            groupAssistantBackState.cancelDrag(scope)
            throw e
        }
    }

    BackHandler(enabled = twoPane && store.selectedTab == AppTab.ROOMS && showGroupAssistant && !hasSettingsSubPage) {
        showGroupAssistant = false
    }

    val pageBg = MiuixTheme.colorScheme.background
    val predictiveBackShape = remember { RoundedCornerShape(28.dp) }
    val groupAssistantOverlayProgress = remember { Animatable(if (showSinglePaneGroupAssistant) 1f else 0f) }
    val chatOverlayProgress = remember { Animatable(if (showSinglePaneChat) 1f else 0f) }
    val showTwoPaneGroupAssistant = twoPane && store.selectedTab == AppTab.ROOMS && showGroupAssistant
    val twoPaneAssistantProgress = remember { Animatable(if (showTwoPaneGroupAssistant) 1f else 0f) }
    LaunchedEffect(showTwoPaneGroupAssistant) {
        if (showTwoPaneGroupAssistant) {
            twoPaneAssistantProgress.animateTo(1f, tween(240, easing = PanelEaseOutQuint))
        } else {
            twoPaneAssistantProgress.animateTo(0f, tween(200, easing = PanelExitEasing))
        }
    }
    LaunchedEffect(showSinglePaneGroupAssistant) {
        if (showSinglePaneGroupAssistant) {
            groupAssistantOverlayProgress.animateTo(1f, tween(260, easing = PanelEaseOutQuint))
        } else if (skipNextAssistantExitAnim) {
            groupAssistantOverlayProgress.snapTo(0f)
        } else {
            groupAssistantOverlayProgress.animateTo(0f, tween(200, easing = PanelExitEasing))
        }
    }
    LaunchedEffect(showSinglePaneChat) {
        if (showSinglePaneChat) {
            chatOverlayProgress.animateTo(1f, tween(260, easing = PanelEaseOutQuint))
        } else if (skipNextChatExitAnim) {
            chatOverlayProgress.snapTo(0f)
        } else {
            chatOverlayProgress.animateTo(0f, tween(200, easing = PanelExitEasing))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg),
    ) {
        val glass = LocalLiquidGlass.current
        val blurSupported = LocalBackdropBlurSupported.current
        val titleCollapse = remember { TitleCollapse() }
        LaunchedEffect(store.selectedTab) {
            clearInputFocus()
            titleCollapse.reset()
        }

        val tabs = AppTab.entries
        val navItems = remember {
            listOf(
                NavigationItem(label = AppTab.ROOMS.label, icon = ChatTabIcon),
                NavigationItem(label = AppTab.CONTACTS.label, icon = ContactsTabIcon),
                NavigationItem(label = AppTab.SETTINGS.label, icon = MiuixIcons.Settings),
            )
        }
        val onOpenAccountSwitcher = remember(haptic) {
            {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                accountMenuAnchorBounds = topBarAccountBoundsRef[0]
            }
        }

        val roomsTopBarActions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
            RoomsTopBarActions(
                store = store,
                app = app,
                topBarAccountBoundsRef = topBarAccountBoundsRef,
                onStatusPillClick = onStatusPillClick,
                onOpenAccountSwitcher = onOpenAccountSwitcher,
                onOpenAiAssistant = onOpenAiAssistant,
            )
        }

        val navBarContent: @Composable (Modifier, LayerBackdrop?) -> Unit = { navModifier, activeBackdrop ->
            MainNavBarHost(
                store = store,
                navItems = navItems,
                tabs = tabs,
                activeBackdrop = activeBackdrop,
                glass = glass,
                barInset = barInset,
                modifier = navModifier,
            )
        }

        val appName = if (store.prefsState.useHikariaMainTitle) {
            "Hikaria"
        } else {
            stringResource(R.string.app_name)
        }
        val tabTitle = when (store.selectedTab) {
            AppTab.ROOMS -> appName
            AppTab.SETTINGS -> "$appName 设置"
            else -> store.selectedTab.title
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val assistantP = computeOverlayParallaxProgress(
                        overlayProgress = groupAssistantOverlayProgress.value,
                        isVisible = showSinglePaneGroupAssistant,
                        skipExitAnim = skipNextAssistantExitAnim,
                        backProgress = groupAssistantBackState.progress,
                        swipeProgress = groupAssistantSwipeState.progress,
                        backExitProgress = groupAssistantBackState.exitProgress,
                    )
                    val chatP = computeOverlayParallaxProgress(
                        overlayProgress = chatOverlayProgress.value,
                        isVisible = showSinglePaneChat,
                        skipExitAnim = skipNextChatExitAnim,
                        backProgress = chatBackState.progress,
                        swipeProgress = chatSwipeState.progress,
                        backExitProgress = chatBackState.exitProgress,
                    )
                    val p = maxOf(assistantP, chatP).coerceIn(0f, 1f)
                    translationX = -size.width * 0.16f * p
                },
        ) {
            if (twoPane) {
                val firstFilteredRoomId by remember(store) {
                    derivedStateOf { store.firstFilteredRoomId() }
                }
                LaunchedEffect(twoPane, hasSelectedRoom, firstFilteredRoomId) {
                    if (twoPane && !hasSelectedRoom && firstFilteredRoomId != null) {
                        store.openRoom(firstFilteredRoomId!!)
                    }
                }
                val paneRoomId = if (hasSelectedRoom) selectedRoomId else null
                val leftInsets = stableSystemInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Start)
                val rightInsets = stableSystemInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.End)
                var isDraggingDivider by remember { mutableStateOf(false) }
                val prefTwoPaneLeftRatio by remember(store) {
                    derivedStateOf { store.prefsState.twoPaneLeftRatio }
                }
                var liveLeftRatio by remember { mutableFloatStateOf(prefTwoPaneLeftRatio) }
                var resetRatioJob by remember { mutableStateOf<Job?>(null) }
                val twoPaneContainerCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
                LaunchedEffect(prefTwoPaneLeftRatio, isDraggingDivider) {
                    if (!isDraggingDivider && resetRatioJob?.isActive != true) {
                        liveLeftRatio = prefTwoPaneLeftRatio
                    }
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .onPlaced { twoPaneContainerCoordsRef[0] = it },
                ) {
                val containerWidthDp = maxWidth
                val containerWidthPx = with(density) { containerWidthDp.toPx() }.coerceAtLeast(1f)
                val dividerThicknessPx = with(density) { TWO_PANE_DIVIDER_THICKNESS.toPx() }
                val effectiveLeftRatio = clampTwoPaneLeftRatio(liveLeftRatio, containerWidthDp.value)
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(effectiveLeftRatio)
                            .fillMaxHeight()
                            .clipToBounds(),
                    ) {
                        val leftPaneOccluded by remember(showTwoPaneGroupAssistant) {
                            derivedStateOf { showTwoPaneGroupAssistant && twoPaneAssistantProgress.value >= 0.999f }
                        }
                        val assistantPaneVisible by remember(showTwoPaneGroupAssistant) {
                            derivedStateOf { showTwoPaneGroupAssistant || twoPaneAssistantProgress.value > 0.001f }
                        }
                        val leftBackdrop = if (blurSupported && !leftPaneOccluded) {
                            rememberLayerBackdrop {
                                drawRect(pageBg)
                                drawContent()
                            }
                        } else {
                            null
                        }
                        val assistantLeftBackdrop = if (blurSupported && assistantPaneVisible) {
                            rememberLayerBackdrop {
                                drawRect(pageBg)
                                drawContent()
                            }
                        } else {
                            null
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val p = twoPaneAssistantProgress.value.coerceIn(0f, 1f)
                                    translationX = -size.width * 0.16f * p
                                },
                        ) {
                            Scaffold(
                                modifier = Modifier.fillMaxSize(),
                                contentWindowInsets = leftInsets,
                                topBar = {
                                    CollapsibleTopBar(
                                        insets = leftInsets,
                                        title = tabTitle,
                                        collapse = titleCollapse,
                                        backdrop = leftBackdrop,
                                        compact = true,
                                        actions = if (store.selectedTab == AppTab.ROOMS) roomsTopBarActions else null,
                                    )
                                },
                                containerColor = pageBg,
                            ) { leftPadding ->
                                val leftTopPadding = leftPadding.calculateTopPadding()
                                val leftPaneModifier = Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(leftInsets.only(WindowInsetsSides.Start))
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(if (leftBackdrop != null) Modifier.layerBackdrop(leftBackdrop) else Modifier),
                                ) {
                                    val leftPaneSearchEnabled = !showTwoPaneGroupAssistant && !hasSettingsSubPage
                                    when (store.selectedTab) {
                                        AppTab.ROOMS -> {
                                            RoomsScreen(
                                                store = store,
                                                topPadding = leftTopPadding,
                                                bottomSpacer = rootBottomSpacer,
                                                collapse = titleCollapse,
                                                selectedRoomId = paneRoomId,
                                                onOpenRoom = onOpenRoom,
                                                onOpenGroupAssistant = onOpenGroupAssistant,
                                                onOpenAiSettings = onOpenAiSettings,
                                                searchEnabled = leftPaneSearchEnabled,
                                                modifier = leftPaneModifier,
                                            )
                                        }

                                        AppTab.CONTACTS -> {
                                            ContactsScreen(
                                                store = store,
                                                topPadding = leftTopPadding,
                                                bottomSpacer = rootBottomSpacer,
                                                collapse = titleCollapse,
                                                onOpenContact = onOpenContact,
                                                searchEnabled = leftPaneSearchEnabled,
                                                modifier = leftPaneModifier,
                                            )
                                        }

                                        AppTab.SETTINGS -> {
                                            SettingsScreen(
                                                store = store,
                                                topPadding = leftTopPadding,
                                                bottomSpacer = rootBottomSpacer,
                                                collapse = titleCollapse,
                                                onOpenDestination = onOpenSettingsDestination,
                                                modifier = leftPaneModifier,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    val p = twoPaneAssistantProgress.value.coerceIn(0f, 1f)
                                    if (p > 0.001f) {
                                        drawRect(Color.Black.copy(alpha = 0.20f * p))
                                    }
                                },
                        )
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showTwoPaneGroupAssistant,
                            enter = slideInHorizontally(animationSpec = tween(240, easing = PanelEaseOutQuint)) { it },
                            exit = slideOutHorizontally(animationSpec = tween(200, easing = PanelExitEasing)) { (it * 1.04f).toInt() },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(pageBg)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {},
                                    ),
                            ) {
                                GroupAssistantScreen(
                                    store = store,
                                    insets = leftInsets,
                                    selectedRoomId = paneRoomId,
                                    onBack = { showGroupAssistant = false },
                                    onOpenRoom = onOpenRoom,
                                    embedded = false,
                                    bottomSpacer = rootBottomSpacer,
                                    compactTopBar = true,
                                    backdropOverride = assistantLeftBackdrop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        navBarContent(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .windowInsetsPadding(leftInsets.only(WindowInsetsSides.Start)),
                            if (showTwoPaneGroupAssistant) assistantLeftBackdrop else leftBackdrop,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(TWO_PANE_DIVIDER_THICKNESS)
                            .background(MiuixTheme.colorScheme.dividerLine),
                    )

                    Box(
                        modifier = Modifier
                            .weight((1f - effectiveLeftRatio).coerceAtLeast(0.01f))
                            .fillMaxHeight()
                            .clipToBounds(),
                    ) {
                        if (paneRoomId != null) {
                            SelectedChatPaneHost(
                                store = store,
                                roomId = paneRoomId,
                                insets = rightInsets,
                                showBack = false,
                                onBack = {},
                                showTopBar = true,
                                onOpenRoomWallpaper = onOpenRoomWallpaper,
                                onOpenAiSettings = onOpenAiSettings,
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(pageBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "选择一个会话开始聊天",
                                    fontSize = 14.sp,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                )
                            }
                        }
                    }
                }
                TwoPaneResizeHandleOverlay(
                    leftRatio = effectiveLeftRatio,
                    containerWidthDp = containerWidthDp,
                    containerWidthPx = containerWidthPx,
                    dividerThicknessPx = dividerThicknessPx,
                    containerCoordinates = { twoPaneContainerCoordsRef[0] },
                    isDragging = isDraggingDivider,
                    onDragStart = {
                        resetRatioJob?.cancel()
                        resetRatioJob = null
                        liveLeftRatio = effectiveLeftRatio
                        isDraggingDivider = true
                    },
                    onRatioChange = { next -> liveLeftRatio = next },
                    onDragEnd = {
                        isDraggingDivider = false
                        val committed = clampTwoPaneLeftRatio(liveLeftRatio, containerWidthDp.value)
                        liveLeftRatio = committed
                        store.setTwoPaneLeftRatio(committed)
                    },
                    onResetToDefault = {
                        resetRatioJob?.cancel()
                        resetRatioJob = scope.launch {
                            val from = effectiveLeftRatio
                            val target = clampTwoPaneLeftRatio(DEFAULT_TWO_PANE_LEFT_RATIO, containerWidthDp.value)
                            animate(
                                initialValue = from,
                                targetValue = target,
                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                            ) { value, _ -> liveLeftRatio = value }
                            liveLeftRatio = target
                            store.setTwoPaneLeftRatio(DEFAULT_TWO_PANE_LEFT_RATIO)
                        }
                    },
                )
                }
            } else {
                val singlePaneRootOccluded by remember(showSinglePaneChat, showSinglePaneGroupAssistant) {
                    derivedStateOf {
                        (showSinglePaneChat &&
                            chatSwipeState.progress <= 0.001f &&
                            !chatBackState.isActive) ||
                            (showSinglePaneGroupAssistant &&
                                groupAssistantSwipeState.progress <= 0.001f &&
                                !groupAssistantBackState.isActive)
                    }
                }
                val backdrop = if (blurSupported && !singlePaneRootOccluded) {
                    rememberLayerBackdrop {
                        drawRect(pageBg)
                        drawContent()
                    }
                } else {
                    null
                }
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = stableSystemInsets,
                    topBar = {
                        CollapsibleTopBar(
                            insets = stableSystemInsets,
                            title = tabTitle,
                            collapse = titleCollapse,
                            backdrop = backdrop,
                            actions = if (store.selectedTab == AppTab.ROOMS) roomsTopBarActions else null,
                        )
                    },
                    containerColor = pageBg,
                ) { padding ->
                    val topInset = padding.calculateTopPadding()
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
                    ) {
                        val singlePaneRootSearchEnabled = !showSinglePaneChat && !showSinglePaneGroupAssistant && !hasSettingsSubPage
                        when (store.selectedTab) {
                            AppTab.ROOMS -> {
                                RoomsScreen(
                                    store = store,
                                    topPadding = topInset,
                                    bottomSpacer = rootBottomSpacer,
                                    collapse = titleCollapse,
                                    selectedRoomId = null,
                                    onOpenRoom = onOpenRoom,
                                    onOpenGroupAssistant = onOpenGroupAssistant,
                                    onOpenAiSettings = onOpenAiSettings,
                                    searchEnabled = singlePaneRootSearchEnabled,
                                )
                            }

                            AppTab.CONTACTS -> {
                                ContactsScreen(
                                    store = store,
                                    topPadding = topInset,
                                    bottomSpacer = rootBottomSpacer,
                                    collapse = titleCollapse,
                                    onOpenContact = onOpenContact,
                                    searchEnabled = singlePaneRootSearchEnabled,
                                )
                            }

                            AppTab.SETTINGS -> {
                                SettingsScreen(
                                    store = store,
                                    topPadding = topInset,
                                    bottomSpacer = rootBottomSpacer,
                                    collapse = titleCollapse,
                                    onOpenDestination = onOpenSettingsDestination,
                                )
                            }
                        }
                    }
                }
                navBarContent(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(stableSystemInsets.only(WindowInsetsSides.Horizontal)),
                    backdrop,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val assistantP = computeOverlayParallaxProgress(
                        overlayProgress = groupAssistantOverlayProgress.value,
                        isVisible = showSinglePaneGroupAssistant,
                        skipExitAnim = skipNextAssistantExitAnim,
                        backProgress = groupAssistantBackState.progress,
                        swipeProgress = groupAssistantSwipeState.progress,
                        backExitProgress = groupAssistantBackState.exitProgress,
                    )
                    val chatP = computeOverlayParallaxProgress(
                        overlayProgress = chatOverlayProgress.value,
                        isVisible = showSinglePaneChat,
                        skipExitAnim = skipNextChatExitAnim,
                        backProgress = chatBackState.progress,
                        swipeProgress = chatSwipeState.progress,
                        backExitProgress = chatBackState.exitProgress,
                    )
                    val p = maxOf(assistantP, chatP).coerceIn(0f, 1f)
                    if (p > 0.001f) {
                        drawRect(Color.Black.copy(alpha = 0.24f * p))
                    }
                    if (!showSinglePaneGroupAssistant && chatSwipeState.progress > 0.001f) {
                        drawSwipeBackEdgeShadow(chatSwipeState.progress)
                    }
                    if (groupAssistantSwipeState.progress > 0.001f) {
                        drawSwipeBackEdgeShadow(groupAssistantSwipeState.progress)
                    }
                }
                .then(
                    if (showSinglePaneGroupAssistant || showSinglePaneChat) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                    } else {
                        Modifier
                    },
                ),
        )

        AnimatedVisibility(
            visible = showSinglePaneGroupAssistant,
            enter = slideInHorizontally(animationSpec = tween(260, easing = PanelEaseOutQuint)) { it },
            exit = if (skipNextAssistantExitAnim) {
                ExitTransition.None
            } else {
                slideOutHorizontally(animationSpec = tween(200, easing = PanelExitEasing)) { (it * 1.04f).toInt() }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            DisposableEffect(Unit) {
                onDispose {
                    groupAssistantSwipeState.reset()
                    groupAssistantBackState.reset()
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .swipeBackGesture(
                        state = groupAssistantSwipeState,
                        enabled = {
                            showSinglePaneGroupAssistant &&
                                !showSinglePaneChat &&
                                !hasSettingsSubPage &&
                                !groupAssistantBackState.isActive
                        },
                        onBeginSlide = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        },
                        onDismissComplete = {
                            skipNextAssistantExitAnim = true
                            showGroupAssistant = false
                        },
                    )
                    .graphicsLayer {
                        val swipeP = groupAssistantSwipeState.progress.coerceIn(0f, 1f)
                        val chatP = computeOverlayParallaxProgress(
                            overlayProgress = chatOverlayProgress.value,
                            isVisible = showSinglePaneChat,
                            skipExitAnim = skipNextChatExitAnim,
                            backProgress = chatBackState.progress,
                            swipeProgress = chatSwipeState.progress,
                            backExitProgress = chatBackState.exitProgress,
                        )
                        if (swipeP > 0.001f) {
                            scaleX = 1f
                            scaleY = 1f
                            translationX = size.width * swipeP
                            clip = false
                        } else if (groupAssistantBackState.isActive) {
                            val t = computePredictiveBackCardTransform(
                                widthPx = size.width,
                                dragProgress = groupAssistantBackState.progress,
                                isRightEdge = groupAssistantBackState.edge == BackEventCompat.EDGE_RIGHT,
                                exitProgress = groupAssistantBackState.exitProgress,
                                isExiting = groupAssistantBackState.isExiting,
                            )
                            scaleX = t.scale
                            scaleY = t.scale
                            translationX = t.translationX
                            shape = predictiveBackShape
                            clip = t.clip
                        } else if (chatP > 0.001f) {
                            scaleX = 1f
                            scaleY = 1f
                            translationX = -size.width * 0.16f * chatP
                            clip = false
                        } else {
                            scaleX = 1f
                            scaleY = 1f
                            translationX = 0f
                            clip = false
                        }
                    }
                    .background(pageBg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                val assistantOccluded by remember(showSinglePaneChat) {
                    derivedStateOf {
                        showSinglePaneChat &&
                            chatOverlayProgress.value >= 0.999f &&
                            chatSwipeState.progress <= 0.001f &&
                            !chatBackState.isActive
                    }
                }
                GroupAssistantScreen(
                    store = store,
                    insets = stableSystemInsets,
                    selectedRoomId = null,
                    onBack = {
                        clearInputFocus()
                        showGroupAssistant = false
                    },
                    onOpenRoom = { store.openRoom(it) },
                    blurActive = !assistantOccluded,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val chatP = computeOverlayParallaxProgress(
                                overlayProgress = chatOverlayProgress.value,
                                isVisible = showSinglePaneChat,
                                skipExitAnim = skipNextChatExitAnim,
                                backProgress = chatBackState.progress,
                                swipeProgress = chatSwipeState.progress,
                                backExitProgress = chatBackState.exitProgress,
                            )
                            if (chatP > 0.001f) {
                                drawRect(Color.Black.copy(alpha = 0.24f * chatP))
                            }
                            if (chatSwipeState.progress > 0.001f) {
                                drawSwipeBackEdgeShadow(chatSwipeState.progress)
                            }
                        },
                )
            }
        }

        AnimatedVisibility(
            visible = showSinglePaneChat,
            enter = slideInHorizontally(animationSpec = tween(260, easing = PanelEaseOutQuint)) { it },
            exit = if (skipNextChatExitAnim) {
                ExitTransition.None
            } else {
                slideOutHorizontally(animationSpec = tween(200, easing = PanelExitEasing)) { (it * 1.04f).toInt() }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            DisposableEffect(Unit) {
                onDispose {
                    chatSwipeState.reset()
                    chatBackState.reset()
                }
            }
            val roomIdToRender = (if (hasSelectedRoom) selectedRoomId else null) ?: cachedSinglePaneRoomId
            if (roomIdToRender != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .swipeBackGesture(
                            state = chatSwipeState,
                            enabled = {
                                showSinglePaneChat &&
                                    !hasSettingsSubPage &&
                                    chatSwipeBackEnabled &&
                                    !chatBackState.isActive
                            },
                            onBeginSlide = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            },
                            onDismissComplete = {
                                skipNextChatExitAnim = true
                                store.closeRoom()
                            },
                        )
                        .graphicsLayer {
                            val swipeP = chatSwipeState.progress.coerceIn(0f, 1f)
                            if (swipeP > 0.001f) {
                                scaleX = 1f
                                scaleY = 1f
                                translationX = size.width * swipeP
                                clip = false
                            } else if (chatBackState.isActive) {
                                val t = computePredictiveBackCardTransform(
                                    widthPx = size.width,
                                    dragProgress = chatBackState.progress,
                                    isRightEdge = chatBackState.edge == BackEventCompat.EDGE_RIGHT,
                                    exitProgress = chatBackState.exitProgress,
                                    isExiting = chatBackState.isExiting,
                                )
                                scaleX = t.scale
                                scaleY = t.scale
                                translationX = t.translationX
                                shape = predictiveBackShape
                                clip = t.clip
                            } else {
                                scaleX = 1f
                                scaleY = 1f
                                translationX = 0f
                                clip = false
                            }
                        }
                        .background(pageBg)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    SelectedChatPaneHost(
                        store = store,
                        roomId = roomIdToRender,
                        insets = stableSystemInsets,
                        showBack = true,
                        onBack = onCloseSinglePaneChat,
                        showTopBar = true,
                        onOpenRoomWallpaper = onOpenRoomWallpaper,
                        onOpenAiSettings = onOpenAiSettings,
                        onSwipeBackEnabledChanged = onSwipeBackEnabledChanged,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = hasSettingsSubPage,
            enter = slideInHorizontally(animationSpec = tween(260, easing = FastOutSlowInEasing)) { it },
            exit = if (skipNextSettingsExitAnim) {
                ExitTransition.None
            } else {
                slideOutHorizontally(animationSpec = tween(200, easing = PanelExitEasing)) { (it * 1.04f).toInt() }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            DisposableEffect(Unit) {
                onDispose { settingsBackState.reset() }
            }
            val destToRender = currentSettingsDest ?: cachedSettingsDestRef[0]
            if (destToRender != null) {
                val popSettingsPage: () -> Unit = {
                    clearInputFocus()
                    if (settingsBackStack.isNotEmpty()) {
                        settingsBackStack.removeAt(settingsBackStack.lastIndex)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (settingsBackState.isActive) {
                                val t = computePredictiveBackCardTransform(
                                    widthPx = size.width,
                                    dragProgress = settingsBackState.progress,
                                    isRightEdge = settingsBackState.edge == BackEventCompat.EDGE_RIGHT,
                                    exitProgress = settingsBackState.exitProgress,
                                    isExiting = settingsBackState.isExiting,
                                )
                                scaleX = t.scale
                                scaleY = t.scale
                                translationX = t.translationX
                                shape = predictiveBackShape
                                clip = t.clip
                            } else {
                                scaleX = 1f
                                scaleY = 1f
                                translationX = 0f
                                clip = false
                            }
                        }
                        .background(pageBg)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    when (destToRender) {
                        SettingsDestination.Accounts -> AccountsSettingsScreen(
                            insets = stableSystemInsets,
                            onBack = popSettingsPage,
                        )
                        SettingsDestination.Bridge -> BridgeSettingsScreen(
                            store = store,
                            insets = stableSystemInsets,
                            onBack = popSettingsPage,
                        )
                        SettingsDestination.Chat -> ChatSettingsScreen(
                            store = store,
                            insets = stableSystemInsets,
                            onBack = popSettingsPage,
                            onOpenWallpaper = { settingsBackStack.add(SettingsDestination.ChatWallpaper(null)) },
                        )
                        SettingsDestination.Appearance -> AppearanceSettingsScreen(
                            store = store,
                            insets = stableSystemInsets,
                            onBack = popSettingsPage,
                        )
                        SettingsDestination.Notifications -> NotificationSettingsScreen(
                            store = store,
                            insets = stableSystemInsets,
                            onBack = popSettingsPage,
                        )
                        SettingsDestination.Features -> FeatureSettingsScreen(
                            store = store,
                            insets = stableSystemInsets,
                            onBack = popSettingsPage,
                            onOpenAiAssistant = onOpenAiAssistant,
                        )
                        SettingsDestination.Storage -> StorageUsageScreen(
                            store = store,
                            insets = stableSystemInsets,
                            onBack = popSettingsPage,
                        )
                        SettingsDestination.KeepAlive -> KeepAliveSettingsScreen(
                            store = store,
                            insets = stableSystemInsets,
                            onBack = popSettingsPage,
                        )
                        is SettingsDestination.ChatWallpaper -> ChatWallpaperScreen(
                            store = store,
                            insets = stableSystemInsets,
                            initialRoomId = destToRender.roomId,
                            onBack = popSettingsPage,
                        )
                    }
                }
            }
        }

        if (app != null) {
            AccountContextMenu(
                anchorBoundsInRoot = accountMenuAnchorBounds,
                registry = app.accountRegistry,
                onSwitchAccount = { targetId -> app.switchAccount(targetId) },
                onAddAccount = { showAddAccountDialog = true },
                onManageAccounts = {
                    store.selectTab(AppTab.SETTINGS)
                    if (settingsBackStack.lastOrNull() != SettingsDestination.Accounts) {
                        settingsBackStack.clear()
                        settingsBackStack.add(SettingsDestination.Accounts)
                    }
                },
                onDismiss = { accountMenuAnchorBounds = null },
            )
        }

        val voiceController = store.voiceCallController
        if (voiceController != null) {
            AndroidVoiceCallHost(
                controller = voiceController,
                resolveGroupMemberName = { groupCode, uin ->
                    val member = store.groupMembersByRoom[-groupCode]?.firstOrNull { it.userId == uin }
                    member?.card?.takeIf(String::isNotBlank)
                        ?: member?.nickname?.takeIf(String::isNotBlank)
                        ?: store.rooms.firstOrNull { !it.isGroup && it.roomId == uin }?.roomName?.takeIf(String::isNotBlank)
                        ?: store.contacts.firstOrNull { !it.isGroup && it.id == uin }?.let { it.remark.ifBlank { it.name } }?.takeIf(String::isNotBlank)
                },
            )
        }
    }

    MainScreenDialogs(
        store = store,
        app = app,
        context = context,
        showSystemRequestsFromNotification = showSystemRequestsFromNotification,
        onDismissSystemRequests = { showSystemRequestsFromNotification = false },
        showAddAccountDialog = showAddAccountDialog,
        onDismissAddAccount = { showAddAccountDialog = false },
    )
}

@Composable
private fun MainScreenSideEffects(
    store: AppStore,
    context: android.content.Context,
    withLocalNetwork: (List<String>, () -> Unit) -> Unit,
    notifPermissionLauncher: androidx.activity.compose.ManagedActivityResultLauncher<String, Boolean>,
) {
    LaunchedEffect(Unit) {
        val cfg = store.prefsState.bridgeConfig
        if (cfg.serverUrl.isNotBlank() && Ed25519Auth.isValidPrivateKeyHex(cfg.privateKey)) {
            withLocalNetwork(cfg.serverUrls) {
                store.connectIfConfigured()
            }
        }
    }
    val notificationsEnabled by remember(store) {
        derivedStateOf { store.prefsState.notificationsEnabled }
    }
    val hasPromptedNotificationPermission by remember(store) {
        derivedStateOf { store.prefsState.hasPromptedNotificationPermission }
    }
    LaunchedEffect(
        notificationsEnabled,
        hasPromptedNotificationPermission,
        store.sessionState,
    ) {
        val cfg = store.prefsState.bridgeConfig
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            notificationsEnabled &&
            !hasPromptedNotificationPermission &&
            !KeepAliveHelper.hasPostNotificationRuntimePermission(context) &&
            !cfg.serverUrls.any { needsLocalNetworkPermission(context, it) }
        ) {
            store.markNotificationPermissionPrompted()
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(store) {
        store.toastEvents.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }
    val autoCheckUpdates by remember(store) {
        derivedStateOf { store.prefsState.autoCheckUpdates }
    }
    val isAppForeground by remember(store) {
        derivedStateOf { store.appForegroundState }
    }
    LaunchedEffect(autoCheckUpdates, isAppForeground) {
        if (!autoCheckUpdates || !isAppForeground) return@LaunchedEffect
        val currentBuild = currentAndroidAppBuild()
        delay(GithubActionsUpdateController.DEFAULT_AUTO_CHECK_INITIAL_DELAY_MS)
        while (true) {
            androidUpdateController.checkIfDue(currentBuild)
            delay(GithubActionsUpdateController.DEFAULT_AUTO_CHECK_POLL_TICK_MS)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RoomsTopBarActions(
    store: AppStore,
    app: HikariaApplication?,
    topBarAccountBoundsRef: Array<Rect>,
    onStatusPillClick: () -> Unit,
    onOpenAccountSwitcher: () -> Unit,
    onOpenAiAssistant: () -> Unit,
) {
    val selfAccount = store.selfAccount
    val activeProfile = app?.accountRegistry?.active
    val aiProfile by remember(store) { derivedStateOf { store.aiAssistantProfile } }
    val aiUnread by remember(store) { derivedStateOf { store.aiAssistantUnreadCount() } }
    val aiSelected by remember(store) {
        derivedStateOf {
            store.aiAssistantProfile.enabled && store.selectedRoomId == store.aiAssistantProfile.roomId
        }
    }
    val aiGenerating by remember(store) { derivedStateOf { store.aiAssistantGenerating } }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (aiProfile.enabled) {
            AiAssistantTopBarShortcut(
                label = aiProfile.name,
                selected = aiSelected,
                generating = aiGenerating,
                unreadCount = aiUnread,
                onClick = onOpenAiAssistant,
            )
        }
        Row(
            modifier = Modifier.onPlaced { topBarAccountBoundsRef[0] = it.boundsInRoot() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BridgeStatusPill(
                sessionState = store.sessionState,
                connectionState = store.connectionState,
                onClick = onStatusPillClick,
                onLongClick = onOpenAccountSwitcher,
            )
            val avatarUin = selfAccount?.uin?.takeIf { it > 0L }
                ?: activeProfile?.uin?.takeIf { it > 0L }
            if (avatarUin != null) {
                val avatarName = selfAccount?.nick?.ifBlank { activeProfile?.displayName.orEmpty() }
                    ?: activeProfile?.displayName
                    ?: avatarUin.toString()
                ChatAvatar(
                    id = avatarUin,
                    name = avatarName,
                    isGroup = false,
                    size = 30.dp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = onStatusPillClick,
                            onLongClick = onOpenAccountSwitcher,
                        ),
                )
            }
        }
    }
}

@Composable
private fun AiAssistantTopBarShortcut(
    label: String,
    selected: Boolean,
    generating: Boolean,
    unreadCount: Int,
    onClick: () -> Unit,
) {
    val chatColors = LocalChatColors.current
    val active = selected || generating
    val glowAlpha by animateFloatAsState(
        targetValue = when {
            generating -> 0.95f
            selected -> 0.85f
            else -> 0.36f
        },
        animationSpec = tween(durationMillis = 240),
        label = "androidAiTopBarGlow",
    )
    val aiPhase by rememberContinuousAiPhase(
        active = active,
        fast = generating,
        baseCyclesPerSec = 0.24f,
        fastCyclesPerSec = 0.50f,
    )
    val bgColor = if (chatColors.isDark) {
        AiGlowEffect.AccentIndigo.copy(alpha = if (active) 0.22f else 0.12f)
    } else {
        AiGlowEffect.AccentIndigo.copy(alpha = if (active) 0.16f else 0.08f)
    }

    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(bgColor)
            .drawBehind {
                drawCircle(
                    brush = AiGlowEffect.rotatingSweepBrush(
                        phase = aiPhase,
                        center = center,
                        alpha = glowAlpha,
                    ),
                    radius = size.minDimension / 2f - 0.6.dp.toPx(),
                    style = Stroke(width = 1.2.dp.toPx()),
                )
            }
            .semantics { contentDescription = "打开 AI 助手（$label）" }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AiSparkleIcon(
            modifier = Modifier.size(16.dp),
            brush = if (active) {
                AiGlowEffect.periodicLinearBrush(
                    phase = aiPhase,
                    width = 20f,
                    height = 20f,
                )
            } else {
                null
            },
        )
        if (unreadCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(1.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(chatColors.unreadBadge),
            )
        }
    }
}

@Composable
private fun MainNavBarHost(
    store: AppStore,
    navItems: List<NavigationItem>,
    tabs: List<AppTab>,
    activeBackdrop: LayerBackdrop?,
    glass: Boolean,
    barInset: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val notifyUnreadSessions by remember(store) {
        derivedStateOf { store.notifyUnreadSessionCount() }
    }
    val hasAvailableUpdate by remember {
        derivedStateOf { androidUpdateController.hasAvailableUpdate }
    }
    val chatColors = LocalChatColors.current
    val onItemClick = remember(store, tabs) {
        { idx: Int ->
            val tab = tabs.getOrNull(idx)
            if (tab != null) store.selectTab(tab)
        }
    }
    LiquidGlassNavigationBar(
        items = navItems,
        selectedIndex = store.selectedTab.ordinal,
        onItemClick = onItemClick,
        backdrop = activeBackdrop,
        isBlurActive = glass && activeBackdrop != null,
        vertical = false,
        bottomInsetOverride = barInset,
        modifier = modifier,
        badgeCount = { index -> if (index == 0) notifyUnreadSessions else 0 },
        badgeContainerColor = chatColors.unreadBadge,
        badgeContentColor = chatColors.onUnreadBadge,
        badgeSpec = { index ->
            when (tabs.getOrNull(index)) {
                AppTab.ROOMS -> formatNavUnreadBadge(notifyUnreadSessions)?.let {
                    NavTabBadge.Count(
                        text = it,
                        containerColor = chatColors.unreadBadge,
                        contentColor = chatColors.onUnreadBadge,
                    )
                }
                AppTab.SETTINGS -> if (hasAvailableUpdate) NavTabBadge.AlertExclamation() else null
                else -> null
            }
        },
    )
}

@Composable
private fun SelectedChatPaneHost(
    store: AppStore,
    roomId: Long,
    insets: WindowInsets,
    showBack: Boolean,
    onBack: () -> Unit,
    showTopBar: Boolean,
    onOpenRoomWallpaper: (Long) -> Unit,
    onOpenAiSettings: () -> Unit = {},
    onSwipeBackEnabledChanged: (Boolean) -> Unit = {},
) {
    val cachedRoomRef = remember(roomId) { arrayOfNulls<Room>(1) }
    val liveRoom by remember(store, roomId) {
        derivedStateOf { store.rooms.firstOrNull { it.roomId == roomId } }
    }
    if (liveRoom != null) {
        cachedRoomRef[0] = liveRoom
    }
    val resolvedRoom = liveRoom ?: cachedRoomRef[0] ?: return
    key(roomId) {
        ChatScreen(
            store = store,
            room = resolvedRoom,
            insets = insets,
            showBack = showBack,
            onBack = onBack,
            showTopBar = showTopBar,
            onOpenRoomWallpaper = onOpenRoomWallpaper,
            onOpenAiSettings = onOpenAiSettings,
            onSwipeBackEnabledChanged = onSwipeBackEnabledChanged,
        )
    }
}

@Composable
private fun MainScreenDialogs(
    store: AppStore,
    app: HikariaApplication?,
    context: android.content.Context,
    showSystemRequestsFromNotification: Boolean,
    onDismissSystemRequests: () -> Unit,
    showAddAccountDialog: Boolean,
    onDismissAddAccount: () -> Unit,
) {
    val setupState = store.activeLoginDialogState
    if (store.showLoginDialog && setupState != null) {
        BridgeLoginDialog(
            state = setupState,
            onDismiss = { store.dismissLoginDialog() },
            onSubmitLogin = { form -> store.submitBridgeLogin(form) },
            onConfirmQrScanned = { store.confirmQrScanned() },
            onSendSmsCode = { store.sendSmsCode() },
            onSubmitSms = { code -> store.submitSmsCode(code) },
            onCompleteNtVerify = { store.completeNtOrUrlVerify() },
            onRandomDevice = { uin -> store.randomDevice(uin) },
        )
    }

    val sliderChallenge = setupState?.sliderChallenge
    if (sliderChallenge != null) {
        SliderCaptchaDialog(
            url = sliderChallenge.url,
            onVerified = { ticket -> store.submitSliderTicket(ticket) },
            onDismiss = { store.cancelSliderChallenge() },
        )
    }

    val deviceChallenge = setupState?.deviceVerifyChallenge
    if (deviceChallenge != null) {
        DeviceVerifyDialog(
            title = "设备安全验证",
            subtitle = "完成验证后点击「验证完成，继续登录」",
            url = deviceChallenge.url,
            deviceJson = deviceChallenge.deviceJson,
            onComplete = { store.completeDeviceVerify() },
        )
    }

    store.pendingShare?.let { share ->
        val previewMsg = remember(share) {
            val summaryText = buildString {
                if (!share.text.isNullOrBlank()) append(share.text.trim())
                if (share.items.isNotEmpty()) {
                    if (isNotEmpty()) append(" · ")
                    append("共 ${share.items.size} 个附件 (${share.items.first().displayName})")
                }
            }.ifBlank { "分享内容" }
            Message(
                id = "share-preview",
                roomId = 0L,
                senderId = 0L,
                username = "",
                content = "[系统分享] $summaryText",
                timestamp = "",
                time = System.currentTimeMillis(),
            )
        }
        ForwardTargetDialog(
            message = previewMsg,
            currentRoomId = store.selectedRoomId ?: 0L,
            rooms = store.rooms,
            contacts = store.contacts,
            title = "发送给…",
            confirmLabel = "发送",
            onConfirmTargets = { targets ->
                store.dispatchPendingShareToRooms(context, targets)
            },
            onDismiss = { store.updatePendingShare(null) },
        )
    }

    if (showSystemRequestsFromNotification) {
        SystemRequestsDialog(
            store = store,
            onDismiss = onDismissSystemRequests,
        )
    }

    if (showAddAccountDialog && app != null) {
        AddAccountDialog(
            onDismiss = onDismissAddAccount,
            onAdd = { serverUrl, privateKey, label ->
                onDismissAddAccount()
                app.addAccount(serverUrl, privateKey, label, activate = true)
            },
        )
    }
}
