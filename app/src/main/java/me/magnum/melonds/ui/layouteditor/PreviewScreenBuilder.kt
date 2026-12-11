package me.magnum.melonds.ui.layouteditor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import me.magnum.melonds.ui.common.LayoutComponentViewBuilder

internal class PreviewScreenBuilder(private val top: Bitmap?, private val bottom: Bitmap?) : LayoutComponentViewBuilder() {
    override fun getAspectRatio(): Float = if (top != null && bottom != null) 2f / 3f else 4f / 3f

    override fun build(context: Context): View {
        val upper = top
        val lower = bottom
        return if (upper != null && lower != null) {
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(makeLcd(context, upper, true), LinearLayout.LayoutParams(-1, 0, 1f))
                addView(makeLcd(context, lower, false), LinearLayout.LayoutParams(-1, 0, 1f))
            }
        } else {
            makeLcd(context, requireNotNull(top ?: bottom), top != null)
        }
    }

    private fun makeLcd(context: Context, bitmap: Bitmap, isTop: Boolean) = FrameLayout(context).apply {
        addView(ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_XY
            setImageBitmap(bitmap)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, FrameLayout.LayoutParams(-1, -1))
        addView(View(context).apply {
            background = GradientDrawable().apply {
                setColor(if (isTop) 0x242288FF else 0x24FF2848)
                setStroke(context.resources.displayMetrics.density.toInt().coerceAtLeast(1), if (isTop) 0xFF2288FF.toInt() else 0xFFFF2848.toInt())
            }
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, FrameLayout.LayoutParams(-1, -1))
    }
}
