package me.magnum.melonds.ui.emulator.model

import me.magnum.melonds.domain.model.DualScreenPreset

internal class FoldScreenSwapState {
    private var singleWindowSwapped = false
    private var foldPreset: DualScreenPreset? = null
    private var lastFoldPreset: DualScreenPreset? = null
    private var foldSwapped = false

    val isSwapped: Boolean get() = if (foldPreset == null) singleWindowSwapped else foldSwapped

    fun setFoldPreset(preset: DualScreenPreset?, selection: DualScreenPreset? = preset) {
        if (selection != lastFoldPreset) {
            foldSwapped = selection == DualScreenPreset.INTERNAL_BOTTOM_EXTERNAL_TOP
            lastFoldPreset = selection
        }
        foldPreset = preset
    }

    fun toggle() {
        if (foldPreset == null) singleWindowSwapped = !singleWindowSwapped else foldSwapped = !foldSwapped
    }
}
