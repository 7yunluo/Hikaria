// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.graphics.Canvas
import android.graphics.PorterDuff
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.TextureView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import coil3.Image
import coil3.SingletonImageLoader
import coil3.asDrawable
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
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

/**
 * Loads an image through Coil and renders it into a [TextureView] surface so animated frames do
 * not invalidate the Compose/HWUI display list on every tick.
 */
@Composable
internal fun AnimatedMediaImage(
    request: ImageRequest,
    contentDescription: String?,
    contentScale: ContentScale = ContentScale.Fit,
    modifier: Modifier = Modifier,
    onLoading: () -> Unit = {},
    onSuccess: (image: Image, animated: Boolean) -> Unit = { _, _ -> },
    onError: () -> Unit = {},
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { SingletonImageLoader.get(context) }
    val controller = remember { AnimatedSurfaceController() }
    val currentOnLoading by rememberUpdatedState(onLoading)
    val currentOnSuccess by rememberUpdatedState(onSuccess)
    val currentOnError by rememberUpdatedState(onError)
    val animationsActive = LocalAnimationsActive.current
    val effectiveRequest = remember(request) {
        request.newBuilder().memoryCachePolicy(CachePolicy.DISABLED).build()
    }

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
                val drawable = runCatching { image.asDrawable(context.resources) }.getOrNull()
                if (drawable != null) {
                    controller.setDrawable(drawable.mutate())
                    controller.setContentScale(contentScale)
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

    LaunchedEffect(animationsActive) {
        controller.setActive(animationsActive)
    }

    DisposableEffect(controller) {
        onDispose {
            controller.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
            }
        },
        modifier = modifier.fillMaxSize().graphicsLayer(),
        update = { view ->
            view.contentDescription = contentDescription
            controller.attach(view)
        },
    )
}

private class AnimatedSurfaceController {
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile
    private var view: TextureView? = null
    @Volatile
    private var drawable: Drawable? = null
    @Volatile
    private var contentScale: ContentScale = ContentScale.Fit
    @Volatile
    private var surfaceAvailable: Boolean = false
    @Volatile
    private var active: Boolean = true
    private val drawPending = AtomicBoolean(false)

    private val drawTask = Runnable {
        drawPending.set(false)
        drawNow()
    }

    private val callback = object : Drawable.Callback {
        override fun invalidateDrawable(who: Drawable) {
            scheduleDraw()
        }

        override fun scheduleDrawable(who: Drawable, what: Runnable, time: Long) {
            mainHandler.postAtTime(what, time)
        }

        override fun unscheduleDrawable(who: Drawable, what: Runnable) {
            mainHandler.removeCallbacks(what)
        }
    }

    private val surfaceListener = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(
            surfaceTexture: android.graphics.SurfaceTexture,
            width: Int,
            height: Int,
        ) {
            surfaceAvailable = true
            drawable?.setVisible(true, false)
            if (active) startDrawable()
            scheduleDraw()
        }

        override fun onSurfaceTextureSizeChanged(
            surfaceTexture: android.graphics.SurfaceTexture,
            width: Int,
            height: Int,
        ) {
            scheduleDraw()
        }

        override fun onSurfaceTextureDestroyed(
            surfaceTexture: android.graphics.SurfaceTexture,
        ): Boolean {
            surfaceAvailable = false
            stopDrawable()
            drawable?.setVisible(false, false)
            return true
        }

        override fun onSurfaceTextureUpdated(surfaceTexture: android.graphics.SurfaceTexture) = Unit
    }

    fun attach(textureView: TextureView) {
        val previous = view
        if (previous === textureView) return
        previous?.surfaceTextureListener = null
        view = textureView
        textureView.surfaceTextureListener = surfaceListener
        surfaceAvailable = textureView.isAvailable
        if (surfaceAvailable) {
            drawable?.setVisible(true, false)
            if (active) startDrawable()
            scheduleDraw()
        }
    }

    fun setContentScale(scale: ContentScale) {
        if (contentScale != scale) {
            contentScale = scale
            scheduleDraw()
        }
    }

    fun setActive(value: Boolean) {
        if (active == value) return
        active = value
        if (value) {
            if (surfaceAvailable) {
                drawable?.setVisible(true, false)
                startDrawable()
            }
            scheduleDraw()
        } else {
            stopDrawable()
        }
    }

    fun setDrawable(value: Drawable?) {
        val previous = drawable
        if (previous === value) return
        if (previous != null) {
            stopDrawable()
            previous.callback = null
            previous.setVisible(false, false)
        }
        drawable = value
        if (value != null) {
            value.callback = callback
            value.setFilterBitmap(true)
            value.setVisible(surfaceAvailable, false)
            if (active && surfaceAvailable) startDrawable()
        }
        scheduleDraw()
    }

    fun release() {
        stopDrawable()
        drawable?.callback = null
        drawable?.setVisible(false, false)
        drawable = null
        view?.surfaceTextureListener = null
        view = null
        surfaceAvailable = false
        drawPending.set(false)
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
        if (!drawPending.compareAndSet(false, true)) return
        sharedAnimatedSurfaceDrawHandler.post(drawTask)
    }

    private fun drawNow() {
        val v = view ?: return
        val d = drawable ?: return
        if (!surfaceAvailable) return
        val canvas = runCatching { v.lockCanvas() }.getOrNull() ?: return
        try {
            val width = canvas.width
            val height = canvas.height
            if (width <= 0 || height <= 0) return
            canvas.drawColor(android.graphics.Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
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
        } finally {
            runCatching { v.unlockCanvasAndPost(canvas) }
        }
    }
}
