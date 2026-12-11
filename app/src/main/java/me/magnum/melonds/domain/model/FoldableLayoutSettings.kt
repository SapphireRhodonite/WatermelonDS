package me.magnum.melonds.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class FoldableLayoutSettings(
    val preset: DualScreenPreset = DualScreenPreset.OFF,
    val sameSize: Boolean = false,
    val integerScale: Boolean = false,
    val keepAspectRatio: Boolean = true,
    val firstFillHeight: Boolean = false,
    val firstFillWidth: Boolean = false,
    val secondFillHeight: Boolean = false,
    val secondFillWidth: Boolean = false,
    val firstAlignment: ScreenAlignment? = null,
    val secondAlignment: ScreenAlignment? = null,
)
