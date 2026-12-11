package me.magnum.melonds.ui.emulator.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect as AndroidRect
import android.os.Build
import android.os.Handler
import android.view.PixelCopy
import android.view.SurfaceView
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import me.magnum.melonds.domain.model.Rect
import kotlin.coroutines.resume
import kotlin.math.min
import kotlin.math.roundToInt

internal data class LayoutPreviewSource(val view: SurfaceView, val area: Rect)

internal suspend fun LayoutPreviewSource.capturePausedLcd(handler: Handler): Bitmap? {
    val width = view.width
    val height = view.height
    if (width <= 0 || height <= 0 || !view.holder.surface.isValid) return null
    val crop = AndroidRect(area.x, area.y, area.right, area.bottom)
    if (!crop.intersect(0, 0, width, height)) return null
    val lcd = Bitmap.createBitmap(256, 192, Bitmap.Config.ARGB_8888)
    val direct = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
    if (direct) {
        return if (copyPausedLcd(view, crop, lcd, handler)) lcd else null
    }
    val scale = min(1f, 1024f / maxOf(width, height))
    val full = Bitmap.createBitmap((width * scale).roundToInt().coerceAtLeast(1), (height * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    if (!copyPausedLcd(view, null, full, handler)) return null
    val sx = full.width.toFloat() / width
    val sy = full.height.toFloat() / height
    val left = (crop.left * sx).roundToInt().coerceIn(0, full.width - 1)
    val top = (crop.top * sy).roundToInt().coerceIn(0, full.height - 1)
    val scaled = AndroidRect(
        left, top,
        (crop.right * sx).roundToInt().coerceIn(left + 1, full.width),
        (crop.bottom * sy).roundToInt().coerceIn(top + 1, full.height),
    )
    Canvas(lcd).drawBitmap(full, scaled, AndroidRect(0, 0, 256, 192), Paint(Paint.FILTER_BITMAP_FLAG))
    return lcd
}

private suspend fun copyPausedLcd(source: SurfaceView, crop: AndroidRect?, destination: Bitmap, handler: Handler): Boolean =
    withTimeoutOrNull(750) {
        suspendCancellableCoroutine { continuation ->
            val callback = PixelCopy.OnPixelCopyFinishedListener { status ->
                if (continuation.isActive) continuation.resume(status == PixelCopy.SUCCESS)
            }
            try {
                if (crop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    PixelCopy.request(source, crop, destination, callback, handler)
                } else {
                    PixelCopy.request(source, destination, callback, handler)
                }
            } catch (_: IllegalArgumentException) {
                if (continuation.isActive) continuation.resume(false)
            }
        }
    } ?: false

internal class PausedScreens(context: android.content.Context) : android.view.View(context) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var layers = emptyList<Triple<Bitmap, AndroidRect, Float>>()

    fun present(
        frame: Pair<Bitmap?, Bitmap?>?,
        top: Rect?, bottom: Rect?, topAlpha: Float, bottomAlpha: Float, topOnTop: Boolean,
        hybridTop: Rect?, hybridBottom: Rect?, hybridAlpha: Float, hybridOnTop: Boolean,
    ) {
        val next = buildList<Triple<Bitmap, AndroidRect, Float>> {
            fun addLcd(image: Bitmap?, rect: Rect?, alpha: Float) {
                if (image != null && rect != null && rect.width > 0 && rect.height > 0)
                    add(Triple(image, AndroidRect(rect.x, rect.y, rect.right, rect.bottom), alpha))
            }
            fun hybrid() {
                addLcd(frame?.first, hybridTop, hybridAlpha)
                addLcd(frame?.second, hybridBottom, hybridAlpha)
            }
            if (!hybridOnTop) hybrid()
            if (!topOnTop) addLcd(frame?.first, top, topAlpha)
            addLcd(frame?.second, bottom, bottomAlpha)
            if (topOnTop) addLcd(frame?.first, top, topAlpha)
            if (hybridOnTop) hybrid()
        }
        layers = next
        visibility = if (next.isEmpty()) GONE else VISIBLE
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(android.graphics.Color.BLACK)
        for ((bitmap, target, alpha) in layers) {
            paint.alpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
            canvas.drawBitmap(bitmap, null, target, paint)
        }
    }
}
