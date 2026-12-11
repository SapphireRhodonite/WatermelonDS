package me.magnum.melonds.impl.layout

import me.magnum.melonds.domain.model.Rect
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

internal enum class SinglePanelPreset(val id: Int) {
    DISABLED(-1),
    LANDSCAPE_EQUAL(0),
    LANDSCAPE_WEIGHTED(1),
    VERTICAL(2),
    FULL_SCREEN(4),
    TOUCH_HYBRID(5),
    VERTICAL_GAP(6);

    val resetsOptions: Boolean get() = this == LANDSCAPE_EQUAL || this == LANDSCAPE_WEIGHTED || this == VERTICAL

    companion object {
        fun fromId(id: Int): SinglePanelPreset = entries.firstOrNull { it.id == id } ?: DISABLED
    }
}

internal enum class PresetAnchor(val fraction: Float) {
    START(0f), CENTER(.5f), END(1f),
}

internal data class SinglePanelLcdOptions(
    val fillWidth: Boolean = false,
    val fillHeight: Boolean = false,
    val vertical: PresetAnchor? = PresetAnchor.CENTER,
    val horizontal: PresetAnchor? = PresetAnchor.CENTER,
)

internal data class SinglePanelPresetOptions(
    val keepRatio: Boolean = true,
    val integerScale: Boolean = false,
    val top: SinglePanelLcdOptions = SinglePanelLcdOptions(),
    val bottom: SinglePanelLcdOptions = SinglePanelLcdOptions(),
) {
    fun onPresetSelected(preset: SinglePanelPreset): SinglePanelPresetOptions =
        if (preset.resetsOptions) copy(keepRatio = true, top = SinglePanelLcdOptions(), bottom = SinglePanelLcdOptions()) else this
}

internal data class SinglePanelPresetSlots(val first: Rect, val second: Rect)

internal fun singlePanelPresetSlots(
    bounds: Rect,
    preset: SinglePanelPreset,
    options: SinglePanelPresetOptions,
    gapPx: Float,
    density: Float,
    swapped: Boolean,
): SinglePanelPresetSlots? {
    if (preset == SinglePanelPreset.DISABLED || bounds.width < 2 || bounds.height < 2) return null
    val width = bounds.width.toFloat()
    val height = bounds.height.toFloat()
    val gap = gapPx.takeIf(Float::isFinite)?.coerceAtLeast(0f) ?: 0f
    val scale = density.takeIf { it.isFinite() && it > 0f } ?: 1f
    val first = if (swapped) options.bottom else options.top
    val second = if (swapped) options.top else options.bottom
    val fit = options.keepRatio || options.integerScale

    fun lcd(slot: FloatSlot, flags: SinglePanelLcdOptions, xAnchor: Float = .5f, yAnchor: Float = .5f): FloatSlot {
        val fitScale = min(slot.width / 256f, slot.height / 192f)
        val pixelScale = if (options.integerScale && fitScale >= 1f) floor(fitScale) else fitScale
        val w = if (fit && !flags.fillWidth) 256f * pixelScale else slot.width
        val h = if (fit && !flags.fillHeight) 192f * pixelScale else slot.height
        return FloatSlot(
            slot.x + (slot.width - w) * (flags.horizontal?.fraction ?: xAnchor),
            slot.y + (slot.height - h) * (flags.vertical?.fraction ?: yAnchor),
            w,
            h,
        )
    }

    val (firstLcd, secondLcd) = when (preset) {
        SinglePanelPreset.LANDSCAPE_EQUAL, SinglePanelPreset.FULL_SCREEN -> {
            val space = gap.coerceAtMost(width - 2f)
            val half = (width - space) / 2f
            lcd(FloatSlot(0f, 0f, half, height), first) to lcd(FloatSlot(width - half, 0f, half, height), second)
        }
        SinglePanelPreset.LANDSCAPE_WEIGHTED -> {
            val margin = min(8f, min(width * .04f, height * .04f))
            val extra = gap.coerceAtMost(width * .2f)
            lcd(FloatSlot(0f, 0f, width * .72f - extra / 2f, height), first, xAnchor = 0f) to
                lcd(FloatSlot(width * .76f - margin + extra / 2f, 0f, width * .24f - extra / 2f, height - margin), second, xAnchor = 1f, yAnchor = 1f)
        }
        SinglePanelPreset.VERTICAL -> {
            val half = (height - gap.coerceAtMost(height - 2f)) / 2f
            lcd(FloatSlot(0f, 0f, width, half), first, yAnchor = 1f) to
                lcd(FloatSlot(0f, height - half, width, half), second, yAnchor = 0f)
        }
        SinglePanelPreset.TOUCH_HYBRID -> {
            val fixedGap = min(2f * scale, width / 8f)
            val unit = min((width - fixedGap) / 7f, height / 3.75f)
            val largeWidth = 5f * unit
            val smallWidth = 2f * unit
            val start = (width - 7f * unit - fixedGap) / 2f
            val small = lcd(FloatSlot(0f, 0f, smallWidth, smallWidth * .75f), first)
            val large = lcd(FloatSlot(0f, 0f, largeWidth, largeWidth * .75f), second)
            small.copy(
                x = start + largeWidth + fixedGap + small.x,
                y = (height - small.height) * (first.vertical?.fraction ?: .5f),
            ) to large.copy(
                x = start + large.x,
                y = (height - large.height) * (second.vertical?.fraction ?: .5f),
            )
        }
        SinglePanelPreset.VERTICAL_GAP -> {
            val fixedGap = minOf(24f * scale, height / 3f, width * .75f)
            val half = (height - fixedGap) / 2f
            val w = min(width, half / .75f)
            val upper = lcd(FloatSlot(0f, 0f, w, w * .75f), first)
            val lower = lcd(FloatSlot(0f, 0f, w, w * .75f), second)
            val slack = (height - upper.height - lower.height - fixedGap).coerceAtLeast(0f)
            val topY = slack * (first.vertical?.fraction ?: .5f)
            val bottomY = upper.height + fixedGap + maxOf(topY, slack * (second.vertical?.fraction ?: .5f))
            upper.copy(x = (width - upper.width) * (first.horizontal?.fraction ?: .5f), y = topY) to
                lower.copy(x = (width - lower.width) * (second.horizontal?.fraction ?: .5f), y = bottomY)
        }
        SinglePanelPreset.DISABLED -> return null
    }
    return SinglePanelPresetSlots(firstLcd.toRect(bounds), secondLcd.toRect(bounds))
}

private data class FloatSlot(val x: Float, val y: Float, val width: Float, val height: Float) {
    fun toRect(bounds: Rect): Rect {
        val left = x.roundToInt().coerceIn(0, bounds.width - 1)
        val top = y.roundToInt().coerceIn(0, bounds.height - 1)
        val right = (x + width).roundToInt().coerceIn(left + 1, bounds.width)
        val bottom = (y + height).roundToInt().coerceIn(top + 1, bounds.height)
        return Rect(bounds.x + left, bounds.y + top, right - left, bottom - top)
    }
}
