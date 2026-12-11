package me.magnum.melonds.impl.layout

import me.magnum.melonds.domain.model.DualScreenPreset

internal fun availableDualScreenPreset(preset: DualScreenPreset, hasSecondaryDisplay: Boolean): DualScreenPreset =
    if (hasSecondaryDisplay) preset else DualScreenPreset.OFF
