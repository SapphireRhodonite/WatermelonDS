package me.magnum.melonds.impl

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.magnum.melonds.common.romprocessors.ArchiveResourceException
import me.magnum.melonds.domain.model.SizeUnit
import me.magnum.melonds.domain.model.rom.Rom
import me.magnum.melonds.domain.repositories.SettingsRepository
import java.io.File
import java.io.IOException
import java.io.OutputStream

class NdsRomCache(private val context: Context, private val settingsRepository: SettingsRepository) {
    companion object {
        private const val ROMS_CACHE_DIR = "extracted_roms"
        private const val STAGING_DIR = "extracted_roms_staging"
    }

    private val lock = Mutex()
    private val cacheModifiedSubject = Channel<Unit>(Channel.CONFLATED)

    fun getCacheSizeFlow(): Flow<SizeUnit> = cacheModifiedSubject.receiveAsFlow()
        .onStart { emit(Unit) }
        .map { SizeUnit.Bytes(cacheDirectory()?.publishedFiles()?.sumOf(File::length) ?: 0L) }

    suspend fun clearCache(): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            val result = cacheDirectory()?.deleteRecursively() ?: return@withLock false
            cacheModifiedSubject.trySend(Unit)
            result
        }
    }

    fun getCachedRomFile(rom: Rom, forUse: Boolean = false): Uri? {
        val cached = cacheDirectory()?.let { File(it, cacheKey(rom)) }
        if (cached == null || !cached.isFile) return null
        if (forUse) {
            cached.setLastModified(System.currentTimeMillis())
            Log.d("NdsRomCache", "cache hit bytes=" + cached.length())
        }
        return DocumentFile.fromFile(cached).uri
    }

    suspend fun cacheRom(rom: Rom, expectedSize: Long, copy: (OutputStream, Long) -> Long): Uri {
        val scope = currentCoroutineContext()
        return lock.withLock {
            scope.ensureActive()
            getCachedRomFile(rom, true)?.let { return@withLock it }
            val base = context.externalCacheDir ?: throw ArchiveResourceException(ArchiveResourceException.Kind.STORAGE)
            val directory = File(base, ROMS_CACHE_DIR).createDirectory()
            val staging = File(base, STAGING_DIR).createDirectory()
            val maximum = settingsRepository.getRomCacheMaxSize().toBytes()
            if (maximum <= 0 || expectedSize > maximum) {
                throw ArchiveResourceException(ArchiveResourceException.Kind.CACHE_LIMIT)
            }
            if (expectedSize > StatFs(base.path).availableBytes) {
                throw ArchiveResourceException(ArchiveResourceException.Kind.STORAGE)
            }

            val part = File.createTempFile("rom-", ".part", staging)
            val target = File(directory, cacheKey(rom))
            try {
                val written = part.outputStream().use { output -> copy(output, maximum) }
                if (written <= 0 || (expectedSize >= 0 && written != expectedSize)) {
                    throw IOException("Archive entry has an unexpected size")
                }
                scope.ensureActive()
                try {
                    Os.rename(part.path, target.path)
                } catch (error: ErrnoException) {
                    if (error.errno == OsConstants.ENOSPC) {
                        throw ArchiveResourceException(ArchiveResourceException.Kind.STORAGE, error)
                    }
                    throw IOException(error)
                }
                Log.d("NdsRomCache", "published bytes=" + written)
                evictToQuota(directory, target, maximum)
                cacheModifiedSubject.trySend(Unit)
                DocumentFile.fromFile(target).uri
            } finally {
                if (part.isFile && !part.delete()) Log.w("NdsRomCache", "Could not remove unfinished extraction")
            }
        }
    }

    private fun cacheDirectory() = context.externalCacheDir?.let { File(it, ROMS_CACHE_DIR) }

    private fun cacheKey(rom: Rom) = rom.uri.hashCode().toString()

    private fun File.createDirectory(): File {
        if (!isDirectory && !mkdirs() && !isDirectory) throw IOException("Could not create archive cache")
        return this
    }

    private fun File.publishedFiles() = listFiles().orEmpty().filter { it.isFile && it.name.toIntOrNull() != null }

    private fun evictToQuota(directory: File, added: File, maximum: Long) {
        val files = directory.publishedFiles()
        var bytes = files.sumOf(File::length)
        if (bytes <= maximum) return
        for (file in files.sortedBy(File::lastModified)) {
            if (file == added) continue
            val size = file.length()
            if (file.delete()) bytes -= size
            if (bytes <= maximum) break
        }
    }
}
