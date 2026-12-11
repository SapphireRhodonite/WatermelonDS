package me.magnum.melonds.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class DualScreenPreset {
    OFF,
    INTERNAL_TOP_EXTERNAL_BOTTOM,
    INTERNAL_BOTTOM_EXTERNAL_TOP,
}
