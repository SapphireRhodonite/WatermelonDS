package me.magnum.melonds.domain.model.layout

import java.util.UUID

internal class DuplicateLayoutNameException(val layoutName: String) : IllegalArgumentException()
internal class ConflictingLayoutIdException : IllegalArgumentException()

internal object LayoutNameRules {
    fun requireAvailable(
        saved: Collection<LayoutConfiguration>,
        candidate: LayoutConfiguration,
        permittedConflictIds: Set<UUID> = emptySet(),
    ) {
        val name = candidate.name ?: return
        if (saved.any { it.id != candidate.id && it.id !in permittedConflictIds && it.name == name }) {
            throw DuplicateLayoutNameException(name)
        }
    }

    fun merge(saved: List<LayoutConfiguration>, imported: List<LayoutConfiguration>): List<LayoutConfiguration> {
        val merged = saved.toMutableList()
        for (candidate in imported) {
            require(candidate.id != null && candidate.id != LayoutConfiguration.DEFAULT_ID)
            require(candidate.type == LayoutConfiguration.LayoutType.CUSTOM)
            val existing = merged.firstOrNull { it.id == candidate.id }
            if (existing != null) {
                if (existing != candidate) throw ConflictingLayoutIdException()
            } else {
                requireAvailable(merged, candidate)
                merged.add(candidate)
            }
        }
        return merged
    }
}
