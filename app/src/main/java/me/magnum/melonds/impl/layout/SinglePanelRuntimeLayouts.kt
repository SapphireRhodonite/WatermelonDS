package me.magnum.melonds.impl.layout

import me.magnum.melonds.domain.model.Rect
import me.magnum.melonds.domain.model.ScreenAlignment
import me.magnum.melonds.domain.model.layout.ScreenLayout
import me.magnum.melonds.domain.model.layout.LayoutComponent
import me.magnum.melonds.domain.model.layout.PositionedLayoutComponent
import me.magnum.melonds.domain.model.layout.UILayout
import me.magnum.melonds.domain.model.layout.UILayoutVariant

internal data class SinglePanelRuntimeLayouts(val normal: UILayout, val swapped: UILayout)

internal fun composeSinglePanelRuntimeLayouts(
    base: UILayout,
    variant: UILayoutVariant,
    config: SinglePanelPresetState,
    density: Float,
    oldGapDp: Int,
): SinglePanelRuntimeLayouts? {
    if (variant.displays.secondaryScreenDisplay != null) return null
    val insets = variant.uiInsets
    val safe = Rect(
        insets.left, insets.top,
        variant.uiSize.x - insets.left - insets.right,
        variant.uiSize.y - insets.top - insets.bottom,
    )
    val panels = variant.foldPanels()
    val vertical = config.selection == SinglePanelPreset.VERTICAL || config.selection == SinglePanelPreset.VERTICAL_GAP
    val alongFold = panels != null && vertical == (panels.orientation == me.magnum.melonds.domain.model.ui.Orientation.LANDSCAPE)
    val bounds = if (panels == null || alongFold) safe else listOf(panels.first, panels.second).maxBy { it.width * it.height }
    val gapPx = (config.gapDp ?: oldGapDp) * density
    fun slots(swapped: Boolean): SinglePanelPresetSlots? =
        singlePanelPresetSlots(bounds, config.selection, config.options, gapPx, density, swapped)
    val normal = slots(false) ?: return null
    val swapped = slots(true) ?: return null
    fun fit(slots: SinglePanelPresetSlots): UILayout {
        val placed = if (panels != null && alongFold) {
            val reverse = config.selection == SinglePanelPreset.TOUCH_HYBRID
            SinglePanelPresetSlots(
                panels.fitLcd(slots.first, if (reverse) panels.second else panels.first),
                panels.fitLcd(slots.second, if (reverse) panels.first else panels.second),
            )
        } else slots
        val result = base.applyPresetSlots(placed)
        return panels?.keepComponentsOffSeam(result) ?: result
    }
    return SinglePanelRuntimeLayouts(fit(normal), fit(swapped))
}

private fun UILayout.applyPresetSlots(slots: SinglePanelPresetSlots): UILayout {
    val components = mainScreenLayout.components.orEmpty()
    val hybrid = components.firstOrNull { it.component == LayoutComponent.HYBRID_SCREEN }
    fun lcd(kind: LayoutComponent, rect: Rect): PositionedLayoutComponent {
        val existing = components.firstOrNull { it.component == kind } ?: hybrid
        return existing?.copy(rect = rect, component = kind) ?: PositionedLayoutComponent(rect, kind)
    }
    return copy(mainScreenLayout = mainScreenLayout.copy(components = components.filterNot { it.isScreen() } + listOf(
        lcd(LayoutComponent.TOP_SCREEN, slots.first),
        lcd(LayoutComponent.BOTTOM_SCREEN, slots.second),
    )))
}

internal fun ScreenLayout.fitLayoutSlots(
    keepRatio: Boolean,
    integer: Boolean,
    options: (LayoutComponent) -> SinglePanelLcdOptions,
): ScreenLayout {
    if (!keepRatio && !integer) return this
    return copy(components = components?.map { item ->
        val slot = item.rect
        if (!item.isScreen() || slot.width <= 0 || slot.height <= 0) return@map item
        val flags = options(item.component)
        val size = computeScaledScreenRect(
            slot.width, slot.height, integer, keepRatio, flags.fillHeight, flags.fillWidth, ScreenAlignment.CENTER,
        )
        fun offset(space: Int, anchor: PresetAnchor?) = when (anchor) {
            PresetAnchor.START -> 0
            PresetAnchor.END -> space
            else -> space / 2
        }
        item.copy(rect = size.copy(
            x = slot.x + offset(slot.width - size.width, flags.horizontal),
            y = slot.y + offset(slot.height - size.height, flags.vertical),
        ))
    })
}
