package me.magnum.melonds.impl.layout

import me.magnum.melonds.domain.model.FoldableLayoutSettings
import me.magnum.melonds.domain.model.layout.UILayoutVariant
import me.magnum.melonds.domain.model.layout.LayoutDisplay

internal fun selectPanelConfiguration(
    variant: UILayoutVariant,
    foldableDensity: Float?,
    external: DualScreenPresetConfiguration,
    externalSameSize: Boolean,
    foldable: FoldableLayoutSettings,
    keepPanelRatio: Boolean,
): Pair<DualScreenPresetConfiguration, Boolean> {
    val primary = variant.displays.mainScreenDisplay
    val supportsFlatFold = foldableDensity != null && foldableDensity > 0f &&
        (primary.isDefaultDisplay || primary.type == LayoutDisplay.Type.BUILT_IN)
    val isInternalFold = variant.displays.secondaryScreenDisplay == null &&
        (supportsFlatFold || variant.folds.isNotEmpty())
    if (!isInternalFold) {
        val effective = if (variant.displays.secondaryScreenDisplay == null) external else external.copy(
            keepAspectRatio = keepPanelRatio, internalFillHeight = false, internalFillWidth = false, externalFillHeight = false, externalFillWidth = false,
        )
        return effective to externalSameSize
    }
    return DualScreenPresetConfiguration(
        preset = foldable.preset,
        integerScale = foldable.integerScale,
        keepAspectRatio = keepPanelRatio,
        internalFillHeight = false,
        internalFillWidth = false,
        externalFillHeight = false,
        externalFillWidth = false,
        internalAlignmentOverride = foldable.firstAlignment,
        externalAlignmentOverride = foldable.secondAlignment,
    ) to foldable.sameSize
}
