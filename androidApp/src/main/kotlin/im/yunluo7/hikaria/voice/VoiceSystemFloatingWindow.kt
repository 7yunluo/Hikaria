// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.voice

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import im.yunluo7.hikaria.MainActivity
import im.yunluo7.hikaria.data.VoiceCallController
import im.yunluo7.hikaria.model.VoiceCallKind
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.voice.VoiceFloatingPill
import kotlin.math.abs

private class OverlayViewOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    fun attach() {
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun detach() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}

/**
 * System-wide draggable floating capsule window displayed above other apps when Hikaria is backgrounded during a call.
 */
object VoiceSystemFloatingWindow {
    private var wm: WindowManager? = null
    private var view: ComposeView? = null
    private var params: WindowManager.LayoutParams? = null
    private var owner: OverlayViewOwner? = null
    private var snapAnimator: ValueAnimator? = null

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun openOverlayPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show(context: Context, controller: VoiceCallController) {
        val appCtx = context.applicationContext
        if (view != null || !canDrawOverlays(appCtx)) return
        val phase = controller.state.value.phase
        if (phase == VoiceCallPhase.IDLE || phase == VoiceCallPhase.ENDED) return

        val windowManager = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = appCtx.resources.displayMetrics.density
        val screenW = appCtx.resources.displayMetrics.widthPixels
        val screenH = appCtx.resources.displayMetrics.heightPixels
        val marginPx = (10 * density).toInt()
        val estWidthPx = (312 * density).toInt()

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenW - estWidthPx - marginPx).coerceAtLeast(marginPx)
            y = (screenH * 0.14f).toInt()
        }

        val viewOwner = OverlayViewOwner()
        val composeView = ComposeView(appCtx).apply {
            setViewTreeLifecycleOwner(viewOwner)
            setViewTreeViewModelStoreOwner(viewOwner)
            setViewTreeSavedStateRegistryOwner(viewOwner)
            setContent {
                val state by controller.state.collectAsState()
                if (state.phase != VoiceCallPhase.IDLE) {
                    VoiceFloatingPill(
                        state = state,
                        onExpand = {
                            controller.expandFromFloating()
                            dismiss()
                            val openIntent = Intent(appCtx, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                putExtra(VoiceCallForegroundService.EXTRA_EXPAND_VOICE_CALL, true)
                            }
                            runCatching { appCtx.startActivity(openIntent) }
                        },
                        onToggleMute = { controller.toggleMute() },
                        onAccept = { controller.accept() },
                        onReject = { controller.reject() },
                        onHangup = { controller.hangup() },
                        modifier = Modifier.padding(8.dp),
                    ) {
                        val isGroup = state.callKind == VoiceCallKind.GROUP
                        ChatAvatar(
                            id = if (isGroup) -state.groupCode else state.peerUin,
                            name = state.peerName.ifBlank { if (isGroup) state.groupCode.toString() else state.peerUin.toString() },
                            isGroup = isGroup,
                            size = 42.dp,
                            avatarUrl = state.avatarUrl.takeIf { it.isNotEmpty() },
                        )
                    }
                }
            }
        }

        val touchSlop = ViewConfiguration.get(appCtx).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var dragging = false

        composeView.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    dragging = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        dragging = true
                    }
                    if (dragging) {
                        val curW = v.width.takeIf { it > 0 } ?: estWidthPx
                        val curH = v.height.takeIf { it > 0 } ?: (90 * density).toInt()
                        lp.x = (startX + dx.toInt()).coerceIn(0, (screenW - curW).coerceAtLeast(0))
                        lp.y = (startY + dy.toInt()).coerceIn(marginPx, (screenH - curH - marginPx).coerceAtLeast(marginPx))
                        runCatching { windowManager.updateViewLayout(v, lp) }
                        true
                    } else {
                        false
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        val curW = v.width.takeIf { it > 0 } ?: estWidthPx
                        val mid = lp.x + curW / 2
                        val targetX = if (mid < screenW / 2) marginPx else (screenW - curW - marginPx).coerceAtLeast(marginPx)
                        snapAnimator = ValueAnimator.ofInt(lp.x, targetX).apply {
                            duration = 220L
                            interpolator = DecelerateInterpolator()
                            addUpdateListener { anim ->
                                lp.x = anim.animatedValue as Int
                                runCatching { windowManager.updateViewLayout(v, lp) }
                            }
                            start()
                        }
                        dragging = false
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }

        viewOwner.attach()
        val added = runCatching {
            windowManager.addView(composeView, lp)
            true
        }.getOrDefault(false)
        if (!added) {
            viewOwner.detach()
            return
        }
        wm = windowManager
        view = composeView
        params = lp
        owner = viewOwner
    }

    fun dismiss() {
        snapAnimator?.cancel()
        snapAnimator = null
        val existingView = view
        val existingWm = wm
        val existingOwner = owner
        view = null
        wm = null
        params = null
        owner = null
        if (existingView != null && existingWm != null) {
            runCatching { existingWm.removeView(existingView) }
        }
        existingOwner?.detach()
    }
}
