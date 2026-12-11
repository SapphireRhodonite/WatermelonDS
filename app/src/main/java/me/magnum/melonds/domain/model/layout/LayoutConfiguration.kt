package me.magnum.melonds.domain.model.layout

import java.util.UUID

data class LayoutConfiguration(
    val id: UUID?,
    val name: String?,
    val type: LayoutType,
    val orientation: LayoutOrientation,
    val useCustomOpacity: Boolean,
    val opacity: Int,
    val layoutVariants: Map<UILayoutVariant, UILayout>,
    val panelMode: LayoutPanelMode? = null,
) {

    companion object {
        val DEFAULT_ID = UUID(0, 0)

        fun newCustom(): LayoutConfiguration {
            return LayoutConfiguration(
                id = null,
                name = null,
                type = LayoutType.CUSTOM,
                orientation = LayoutOrientation.FOLLOW_SYSTEM,
                useCustomOpacity = false,
                opacity = 50,
                layoutVariants = emptyMap(),
            )
        }
    }

    // Empty constructor to include defaults that help in migrations
    constructor() : this(null, null, LayoutType.CUSTOM, LayoutOrientation.FOLLOW_SYSTEM, false, 50, emptyMap())

    fun isAvailableIn(mode: LayoutPanelMode): Boolean {
        if (type == LayoutType.DEFAULT) return true
        panelMode?.let { return it == mode }
        return layoutVariants.keys.any { LayoutPanelMode.forVariant(it) == mode } ||
            (layoutVariants.isEmpty() && mode == LayoutPanelMode.SINGLE)
    }

    internal fun forEditorSave(variant: UILayoutVariant, asCopy: Boolean): LayoutConfiguration? {
        val mode = LayoutPanelMode.forVariant(variant)
        if (id != null && !isAvailableIn(mode)) return null
        if (id != null && !asCopy) return this
        return copy(id = null, type = LayoutType.CUSTOM, panelMode = mode,
            layoutVariants = layoutVariants.filterKeys { LayoutPanelMode.forVariant(it) == mode })
    }

    enum class LayoutPanelMode {
        SINGLE, DUAL, FOLD;

        val usesSessionRatio get() = this != SINGLE

        companion object {
            fun forVariant(variant: UILayoutVariant): LayoutPanelMode =
                forWindow(variant.displays.secondaryScreenDisplay != null, variant.foldInterior)

            fun forWindow(independent: Boolean, foldInterior: Boolean): LayoutPanelMode = when {
                independent -> DUAL
                foldInterior -> FOLD
                else -> SINGLE
            }
        }
    }

    enum class LayoutType {
        DEFAULT,
        CUSTOM
    }

    enum class LayoutOrientation {
        FOLLOW_SYSTEM,
        PORTRAIT,
        LANDSCAPE
    }
}