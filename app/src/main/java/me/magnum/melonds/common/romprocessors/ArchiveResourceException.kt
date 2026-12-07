package me.magnum.melonds.common.romprocessors

import android.content.Context
import me.magnum.melonds.R
import org.apache.commons.compress.MemoryLimitException
import java.io.IOException

internal class ArchiveResourceException(val kind: Kind, cause: Throwable? = null) : IOException(cause) {
    enum class Kind { MEMORY, STORAGE, CACHE_LIMIT }
}

internal fun IOException.archiveFailureReason(context: Context): String? = when (this) {
    is MemoryLimitException -> context.getString(
        R.string.rom_7z_memory_limit,
        memoryNeededInKb / 1024,
        memoryLimitInKb / 1024,
    )
    is ArchiveResourceException -> context.getString(when (kind) {
        ArchiveResourceException.Kind.MEMORY -> R.string.rom_7z_native_memory_limit
        ArchiveResourceException.Kind.STORAGE -> R.string.rom_archive_storage_limit
        ArchiveResourceException.Kind.CACHE_LIMIT -> R.string.rom_archive_cache_limit
    })
    else -> null
}
