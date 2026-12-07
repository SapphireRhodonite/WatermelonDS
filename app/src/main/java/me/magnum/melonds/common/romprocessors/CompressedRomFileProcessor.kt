package me.magnum.melonds.common.romprocessors

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import me.magnum.melonds.common.uridelegates.UriHandler
import me.magnum.melonds.domain.model.RomInfo
import me.magnum.melonds.domain.model.RomMetadata
import me.magnum.melonds.domain.model.SizeUnit
import me.magnum.melonds.domain.model.rom.Rom
import me.magnum.melonds.domain.model.rom.UnsupportedReasonKind
import me.magnum.melonds.domain.model.rom.config.RomConfig
import me.magnum.melonds.extensions.isBlank
import me.magnum.melonds.extensions.nameWithoutExtension
import me.magnum.melonds.impl.NdsRomCache
import me.magnum.melonds.utils.RomProcessor
import org.apache.commons.compress.MemoryLimitException
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.CoroutineContext

abstract class CompressedRomFileProcessor(private val context: Context, private val uriHandler: UriHandler, private val ndsRomCache: NdsRomCache) : RomFileProcessor {

    private companion object {
        const val TAG = "CompressedRomFileProcessor"
        val SUPPORTED_ROM_EXTENSIONS = listOf("nds", "dsi", "ids")
    }

    override fun getRomFromUri(romUri: Uri, parentUri: Uri?): Rom? {
        return try {
            context.contentResolver.openInputStream(romUri)?.use { stream ->
                getNdsEntryStreamInFileStream(stream)?.use { romFileStream ->
                    val romDocument = uriHandler.getUriDocument(romUri)
                    getRomMetadataInZipEntry(romFileStream)?.let { romMetadata ->
                        val romName = romMetadata.romTitle.takeUnless { it.isBlank() } ?: romDocument?.nameWithoutExtension ?: ""
                        Rom(
                            name = romName,
                            developerName = romMetadata.developerName,
                            fileName = romDocument?.name ?: "",
                            uri = romUri,
                            parentTreeUri = parentUri,
                            config = if (romMetadata.isDSiWareTitle) RomConfig.forDsiWareTitle() else RomConfig.default(),
                            lastPlayed = null,
                            isDsiWareTitle = romMetadata.isDSiWareTitle,
                            retroAchievementsHash = romMetadata.retroAchievementsHash,
                            cartridge = romMetadata.cartridge,
                        )
                    }
                }
            }
        } catch (e: IOException) {
            val reason = e.archiveFailureReason(context) ?: return null
            val romDocument = uriHandler.getUriDocument(romUri)
            val fileName = romDocument?.name ?: romUri.toString()
            Log.w(TAG, "Archive rejected while reading metadata", e)
            Rom(
                name = romDocument?.nameWithoutExtension ?: fileName,
                developerName = "",
                fileName = romDocument?.name ?: "",
                uri = romUri,
                parentTreeUri = parentUri,
                config = RomConfig.default(),
                lastPlayed = null,
                isDsiWareTitle = false,
                retroAchievementsHash = "",
                unsupportedReason = reason,
                unsupportedReasonKind = if (this is SevenZRomFileProcessor) UnsupportedReasonKind.SEVEN_Z_MEMORY_LIMIT else null,
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            e.printStackTrace()
            null
        }
    }

    override fun getRomIcon(rom: Rom): Bitmap? {
        return try {
            withBestRomInputStream(rom) {
                RomProcessor.getRomIcon(it)
            }
        } catch (e: MemoryLimitException) {
            Log.w(TAG, "7z memory limit exceeded (icon): file=${rom.fileName} needed=${e.memoryNeededInKb} KB limit=${e.memoryLimitInKb} KB")
            null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            e.printStackTrace()
            null
        }
    }

    override fun getRomInfo(rom: Rom): RomInfo? {
        return try {
            withBestRomInputStream(rom) {
                RomProcessor.getRomInfo(rom, it)
            }
        } catch (e: MemoryLimitException) {
            Log.w(TAG, "7z memory limit exceeded (info): file=${rom.fileName} needed=${e.memoryNeededInKb} KB limit=${e.memoryLimitInKb} KB")
            null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            e.printStackTrace()
            null
        }
    }

    override fun getSourceRomInfo(rom: Rom, reportErrors: Boolean): RomInfo? = try {
        context.contentResolver.openInputStream(rom.uri)?.use { source ->
            getNdsEntryStreamInFileStream(source, reportErrors)?.use { entry -> RomProcessor.getRomInfo(rom, entry) }
        }
    } catch (error: Exception) {
        if (error is kotlinx.coroutines.CancellationException) throw error
        if (reportErrors) Log.w(TAG, "Could not read source cartridge header", error)
        null
    }

    override suspend fun getRealRomUri(rom: Rom): Uri? = withContext(Dispatchers.IO) {
        ndsRomCache.getCachedRomFile(rom, true) ?: extractRomFile(rom)
    }

    protected fun isSupportedRomFile(fileName: String): Boolean {
        val extension = fileName.substringAfterLast('.').lowercase()
        return SUPPORTED_ROM_EXTENSIONS.contains(extension)
    }

    private inline fun <T> withBestRomInputStream(rom: Rom, read: (InputStream) -> T): T? {
        val cached = ndsRomCache.getCachedRomFile(rom)
        return context.contentResolver.openInputStream(cached ?: rom.uri)?.use { source ->
            if (cached == null) getNdsEntryStreamInFileStream(source)?.use(read) else read(source)
        }
    }

    private fun getRomMetadataInZipEntry(inputStream: InputStream): RomMetadata? {
        return RomProcessor.getRomMetadata(inputStream)
    }

    private suspend fun extractRomFile(rom: Rom): Uri? {
        val scope = currentCoroutineContext()
        return context.contentResolver.openInputStream(rom.uri)?.use { source ->
            openExtractionStream(source, scope)?.use { stream ->
                ndsRomCache.cacheRom(rom, stream.romFileSize.toBytes()) { output, limit ->
                    val buffer = ByteArray(64 * 1024)
                    var bytes = 0L
                    while (true) {
                        scope.ensureActive()
                        val read = stream.read(buffer)
                        if (read < 0) break
                        if (read == 0) throw IOException("Archive stream did not advance")
                        if (read > limit - bytes) throw ArchiveResourceException(ArchiveResourceException.Kind.CACHE_LIMIT)
                        output.write(buffer, 0, read)
                        bytes += read
                    }
                    bytes
                }
            }
        }
    }

    protected open fun openExtractionStream(fileStream: InputStream, scope: CoroutineContext): RomFileStream? =
        getNdsEntryStreamInFileStream(fileStream)

    /**
     * Retrieves the [RomFileStream] that points to the ROM in the compressed file. May return null if a ROM entry was not found in the compressed archive.
     */
    abstract fun getNdsEntryStreamInFileStream(fileStream: InputStream, reportErrors: Boolean = true): RomFileStream?

    class RomFileStream(stream: InputStream, val romFileSize: SizeUnit) : FilterInputStream(stream)
}
