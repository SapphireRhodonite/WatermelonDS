package me.magnum.melonds.ui.emulator.model

import me.magnum.melonds.domain.model.DualScreenPreset
import me.magnum.melonds.domain.model.ui.Orientation
import me.magnum.melonds.domain.model.input.SoftInputBehaviour
import me.magnum.melonds.domain.model.layout.LayoutConfiguration
import me.magnum.melonds.domain.model.layout.UILayout

data class RuntimeInputLayoutConfiguration(
    val softInputBehaviour: SoftInputBehaviour,
    val softInputOpacity: Int,
    val isHapticFeedbackEnabled: Boolean,
    val layoutOrientation: LayoutConfiguration.LayoutOrientation,
    val layout: UILayout,
    val supportsScreenGap: Boolean,
    val panelMode: LayoutConfiguration.LayoutPanelMode,
    val externalPreset: DualScreenPreset,
    val foldOrientation: Orientation?,
    val foldPreset: DualScreenPreset?,
    val foldableSelection: DualScreenPreset,
    val swappedSinglePanelLayout: UILayout? = null,
)