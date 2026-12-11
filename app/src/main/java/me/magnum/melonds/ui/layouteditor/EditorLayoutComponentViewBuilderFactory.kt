package me.magnum.melonds.ui.layouteditor

import me.magnum.melonds.domain.model.layout.LayoutComponent
import me.magnum.melonds.ui.common.LayoutComponentViewBuilder
import me.magnum.melonds.ui.common.LayoutComponentViewBuilderFactory
import me.magnum.melonds.ui.common.componentbuilders.*

class EditorLayoutComponentViewBuilderFactory() : LayoutComponentViewBuilderFactory {
    private val layoutComponentViewBuilderCache = mutableMapOf<LayoutComponent, LayoutComponentViewBuilder>()
    private var previewFrame: LayoutEditorPreviewStore.Frame? = null

    internal constructor(frame: LayoutEditorPreviewStore.Frame?) : this() {
        previewFrame = frame
    }

    override fun getLayoutComponentViewBuilder(layoutComponent: LayoutComponent): LayoutComponentViewBuilder {
        return layoutComponentViewBuilderCache.getOrElse(layoutComponent) {
            val builder = when (layoutComponent) {
                LayoutComponent.TOP_SCREEN -> previewFrame?.top?.let { PreviewScreenBuilder(top = it, bottom = null) } ?: TopScreenLayoutComponentViewBuilder()
                LayoutComponent.BOTTOM_SCREEN -> previewFrame?.bottom?.let { PreviewScreenBuilder(top = null, bottom = it) } ?: BottomScreenLayoutComponentViewBuilder()
                LayoutComponent.HYBRID_SCREEN -> previewFrame?.takeIf { it.top != null && it.bottom != null }?.let { PreviewScreenBuilder(it.top, it.bottom) } ?: HybridScreenLayoutComponentViewBuilder()
                LayoutComponent.SLOT2_ANALOG -> EditorBackgroundLayoutComponentViewBuilder(Slot2AnalogLayoutComponentViewBuilder())
                LayoutComponent.DPAD -> EditorBackgroundLayoutComponentViewBuilder(DpadLayoutComponentViewBuilder())
                LayoutComponent.BUTTONS -> EditorBackgroundLayoutComponentViewBuilder(ButtonsLayoutComponentViewBuilder())
                else -> EditorBackgroundLayoutComponentViewBuilder(SingleButtonLayoutComponentViewBuilder(layoutComponent))
            }

            layoutComponentViewBuilderCache[layoutComponent] = builder
            builder
        }
    }
}
