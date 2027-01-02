// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.graphics.drawable.Animatable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Surface
import androidx.compose.foundation.AndroidEmbeddedExternalSurface
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.Image
import coil3.SingletonImageLoader
import coil3.asDrawable
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import im.yunluo7.hikaria.ui.theme.LocalAnimationsActive
import kotlinx.coroutines.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val sharedAnimatedSurfaceDrawHandler: Handler by lazy {
    val thread = HandlerThread("HikariaAnimatedSurface")
    thread.start()
    Handler(thread.looper)
}

private val sharedAnimatedMainHandler: Handler by lazy {
    Handler(Looper.getMainLooper())
}

internal fun resolveAnimatedMediaEffectiveActive(
    animationsActive: Boolean,
    isActive: Boolean,
    lifecycleStarted: Boolean,
): Boolean = animationsActive && isActive && lifecycleStarted

internal fun shouldReleaseAnimatedDrawableOnLifecycleStop(): Boolean = false

internal fun buildAnimatedSurfaceImageRequest(request: ImageRequest): ImageRequest =
    request.newBuilder()
        .memoryCachePolicy(CachePolicy.DISABLED)
        .allowHardware(false)
        .bitmapConfig(Bitmap.Config.ARGB_8888)
        .build()

private fun ensureSoftwareCompatibleDrawable(
    resources: Resources,
    drawable: Drawable,
): Drawable {
    val bmp = (drawable as? BitmapDrawable)?.bitmap
    if (bmp != null && bmp.config == Bitmap.Config.HARDWARE) {
        val softCopy = runCatching { bmp.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        if (softCopy != null) {
            return BitmapDrawable(resources, softCopy)
        }
    }
    return drawable.mutate()
}

/**
 * Loads an image through Coil and renders it into a [TextureView]-backed [Surface] via software
 * canvas so animated frames advance via [Drawable.Callback] without invalidating the Compose/HWUI
 * display list on every tick.
 */
@Composable
internal fun AnimatedMediaImage(
    request: ImageRequest,
    contentDescription: String?,
    contentScale: ContentScale = ContentScale.Fit,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    onLoading: () -> Unit = {},
    onSuccess: (image: Image, animated: Boolean) -> Unit = { _, _ -> },
    onError: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val imageLoader = remember(context) { SingletonImageLoader.get(context) }
    val currentOnLoading by rememberUpdatedState(onLoading)
    val currentOnSuccess by rememberUpdatedState(onSuccess)
    val currentOnError by rememberUpdatedState(onError)
    val currentContentScale by rememberUpdatedState(contentScale)
    val animationsActive = LocalAnimationsActive.current
    var lifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> lifecycleStarted = true
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> lifecycleStarted = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val effectiveActive = resolveAnimatedMediaEffectiveActive(
        animationsActive = animationsActive,
        isActive = isActive,
        lifecycleStarted = lifecycleStarted,
    )
    val controller = remember { AnimatedSurfaceController(initialActive = effectiveActive) }
    val effectiveRequest = remember(request) {
        buildAnimatedSurfaceImageRequest(request)
    }

    // Keep decoded drawable retained across transient ON_STOP/ON_START cycles so returning from
    // app switcher repaints frame 0 instantaneously with zero blank flash; AnimatedSurfaceController
    // pauses frame ticks immediately via setActive(false)/detachSurface() and releases on dispose.
    LaunchedEffect(effectiveRequest) {
        controller.setDrawable(null)
        currentOnLoading()
        val result = try {
            imageLoader.execute(effectiveRequest)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        when (result) {
            is SuccessResult -> {
                val image = result.image
                val rawDrawable = runCatching { image.asDrawable(context.resources) }.getOrNull()
                if (rawDrawable != null) {
                    val drawable = ensureSoftwareCompatibleDrawable(context.resources, rawDrawable)
                    controller.setDrawable(drawable)
                    controller.setContentScale(currentContentScale)
                    currentOnSuccess(image, drawable is Animatable)
                } else {
                    currentOnError()
                }
            }
            is ErrorResult -> currentOnError()
            else -> currentOnError()
        }
    }

    LaunchedEffect(contentScale) {
        controller.setContentScale(contentScale)
    }

    LaunchedEffect(effectiveActive) {
        controller.setActive(effectiveActive)
    }

    DisposableEffect(controller) {
        onDispose {
            controller.release()
        }
    }

    val surfaceModifier = modifier
        .fillMaxSize()
        .graphicsLayer()
        .then(
            if (contentDescription != null) {
                Modifier.semantics { this.contentDescription = contentDescription }
            } else {
                Modifier
            },
        )
    AndroidEmbeddedExternalSurface(
        modifier = surfaceModifier,
        isOpaque = false,
    ) {
        onSurface { surface, width, height ->
            controller.attachSurface(surface, width, height)
            surface.onChanged { w, h -> controller.onSurfaceSizeChanged(w, h) }
            surface.onDestroyed { controller.detachSurface(surface) }
        }
    }
}

private class AnimatedSurfaceController(initialActive: Boolean) {
    private val callbackToken = Any()
    private val renderLock = Any()
    @Volatile
    private var surface: Surface? = null
    @Volatile
    private var drawable: Drawable? = null
    @Volatile
    private var contentScale: ContentScale = ContentScale.Fit
    @Volatile
    private var surfaceAvailable: Boolean = false
    @Volatile
    private var active: Boolean = initialActive
    private val drawPending = AtomicBoolean(false)

    private val drawTask = Runnable {
        drawPending.set(false)
        drawNow()
    }

    private val callback = object : Drawable.Callback {
        override fun invalidateDrawable(who: Drawable) {
            if (!surfaceAvailable) return
            scheduleDraw()
        }

        override fun scheduleDrawable(who: Drawable, what: Runnable, time: Long) {
            if (!active || !surfaceAvailable) return
            sharedAnimatedMainHandler.postAtTime(what, callbackToken, time)
        }

        override fun unscheduleDrawable(who: Drawable, what: Runnable) {
            sharedAnimatedMainHandler.removeCallbacks(what, callbackToken)
        }
    }

    fun attachSurface(value: Surface, width: Int, height: Int) {
        synchronized(renderLock) {
            surface = value
            surfaceAvailable = true
            drawable?.setVisible(true, false)
            if (active) startDrawable()
        }
        scheduleDraw()
    }

    fun onSurfaceSizeChanged(width: Int, height: Int) {
        if (!surfaceAvailable) return
        scheduleDraw()
    }

    fun detachSurface(value: Surface) {
        synchronized(renderLock) {
            if (surface !== value) return
            surfaceAvailable = false
            stopDrawable()
            drawable?.setVisible(false, false)
            surface = null
        }
        drawPending.set(false)
        sharedAnimatedMainHandler.removeCallbacksAndMessages(callbackToken)
        sharedAnimatedSurfaceDrawHandler.removeCallbacks(drawTask)
    }

    fun setContentScale(scale: ContentScale) {
        if (contentScale != scale) {
            contentScale = scale
            if (surfaceAvailable) scheduleDraw()
        }
    }

    fun setActive(value: Boolean) {
        if (active == value) return
        synchronized(renderLock) {
            active = value
            if (value) {
                if (surfaceAvailable) {
                    drawable?.setVisible(true, false)
                    startDrawable()
                }
            } else {
                stopDrawable()
            }
        }
        if (value) {
            if (surfaceAvailable) scheduleDraw()
        } else {
            // Stop animation ticks immediately while allowing any already-queued initial frame-0
            // drawTask to finish so offscreen pager pages never render blank when swiped into view.
            sharedAnimatedMainHandler.removeCallbacksAndMessages(callbackToken)
        }
    }

    fun setDrawable(value: Drawable?) {
        val shouldDraw: Boolean
        synchronized(renderLock) {
            val previous = drawable
            if (previous === value) return
            if (previous != null) {
                stopDrawable()
                previous.callback = null
                previous.setVisible(false, false)
            }
            sharedAnimatedMainHandler.removeCallbacksAndMessages(callbackToken)
            drawable = value
            if (value != null) {
                value.callback = callback
                value.setFilterBitmap(true)
                value.setVisible(surfaceAvailable, false)
                if (active && surfaceAvailable) startDrawable()
            }
            shouldDraw = surfaceAvailable
        }
        if (shouldDraw) scheduleDraw()
    }

    fun release() {
        synchronized(renderLock) {
            stopDrawable()
            drawable?.callback = null
            drawable?.setVisible(false, false)
            drawable = null
            surface = null
            surfaceAvailable = false
        }
        drawPending.set(false)
        sharedAnimatedMainHandler.removeCallbacksAndMessages(callbackToken)
        sharedAnimatedSurfaceDrawHandler.removeCallbacks(drawTask)
    }

    private fun startDrawable() {
        val d = drawable ?: return
        if (d is Animatable && !d.isRunning) {
            d.start()
        }
    }

    private fun stopDrawable() {
        val d = drawable ?: return
        if (d is Animatable && d.isRunning) {
            d.stop()
        }
    }

    private fun scheduleDraw() {
        if (!surfaceAvailable) return
        if (!drawPending.compareAndSet(false, true)) return
        sharedAnimatedSurfaceDrawHandler.post(drawTask)
    }

    private fun drawNow() {
        synchronized(renderLock) {
            val targetSurface = surface ?: return
            if (!surfaceAvailable || !targetSurface.isValid) return
            val d = drawable
            // Use a software Surface canvas (with allowHardware(false) on the request):
            // Surface.lockHardwareCanvas() returns a SkiaRecordingCanvas where Android's
            // AnimatedImageDrawable.nDraw() returns 0 and never calls scheduleSelf(), leaving
            // GIF/WebP animations frozen on frame 0 because Surface.HwuiContext has no
            // ViewRootImpl/RenderThread animation loop.
            val canvas = runCatching { targetSurface.lockCanvas(null) }.getOrNull() ?: return
            try {
                val width = canvas.width
                val height = canvas.height
                if (width <= 0 || height <= 0) return
                canvas.drawColor(android.graphics.Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                if (d == null) return
                val intrinsicWidth = d.intrinsicWidth
                val intrinsicHeight = d.intrinsicHeight
                if (intrinsicWidth <= 0 || intrinsicHeight <= 0) {
                    d.setBounds(0, 0, width, height)
                    d.draw(canvas)
                    return
                }
                val scale = when (contentScale) {
                    ContentScale.Crop -> max(
                        width.toFloat() / intrinsicWidth.toFloat(),
                        height.toFloat() / intrinsicHeight.toFloat(),
                    )
                    ContentScale.FillBounds -> 1f
                    else -> min(
                        width.toFloat() / intrinsicWidth.toFloat(),
                        height.toFloat() / intrinsicHeight.toFloat(),
                    )
                }
                val dstWidth = if (contentScale == ContentScale.FillBounds) {
                    width
                } else {
                    (intrinsicWidth * scale).roundToInt().coerceAtLeast(1)
                }
                val dstHeight = if (contentScale == ContentScale.FillBounds) {
                    height
                } else {
                    (intrinsicHeight * scale).roundToInt().coerceAtLeast(1)
                }
                val dx = (width - dstWidth) / 2f
                val dy = (height - dstHeight) / 2f
                canvas.save()
                canvas.translate(dx, dy)
                d.setBounds(0, 0, dstWidth, dstHeight)
                d.draw(canvas)
                canvas.restore()
            } catch (_: Throwable) {
                // Never let transient drawable/surface teardown errors kill the shared HandlerThread.
            } finally {
                runCatching { targetSurface.unlockCanvasAndPost(canvas) }
            }
        }
    }
}
