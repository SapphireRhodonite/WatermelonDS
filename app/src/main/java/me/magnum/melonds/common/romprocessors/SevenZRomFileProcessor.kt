package me.magnum.melonds.common.romprocessors

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.os.StatFs
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.CoroutineContext
import android.util.Log
import androidx.core.content.getSystemService
import me.magnum.melonds.common.uridelegates.UriHandler
import me.magnum.melonds.domain.model.SizeUnit
import me.magnum.melonds.impl.NdsRomCache
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.InputStream

class SevenZRomFileProcessor(private val context: Context, uriHandler: UriHandler, ndsRomCache: NdsRomCache) : CompressedRomFileProcessor(context, uriHandler, ndsRomCache) {
    companion object {
        private const val TAG = "SevenZRomProcessor"
        private const val MIN_MEMORY_LIMIT_KB = 1024L

        private const val HEAP_HEADROOM_BYTES = 48L * 1024 * 1024

        internal fun calculateMaxMemoryLimitKb(deviceMemoryBytes: Long, maxHeapBytes: Long, usedHeapBytes: Long): Int {
            val deviceMemoryLimitBytes = (deviceMemoryBytes * 0.1f).toLong()
            val heapMemoryLimitBytes = maxHeapBytes - usedHeapBytes - HEAP_HEADROOM_BYTES
            val memoryLimitBytes = minOf(deviceMemoryLimitBytes, heapMemoryLimitBytes)
                .coerceAtLeast(MIN_MEMORY_LIMIT_KB * 1024)

            return (memoryLimitBytes / 1024)
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
        }
    }

    override fun getNdsEntryStreamInFileStream(fileStream: InputStream, reportErrors: Boolean): RomFileStream? =
        open(fileStream, reportErrors, null)

    override fun openExtractionStream(fileStream: InputStream, scope: CoroutineContext): RomFileStream? =
        open(fileStream, true, scope)

    private fun open(fileStream: InputStream, reportErrors: Boolean, scope: CoroutineContext?): RomFileStream? {
        if (fileStream !is FileInputStream) {
            return null
        }

        val runtime = Runtime.getRuntime()

        System.gc()
        val maxHeapBytes = runtime.maxMemory()
        val usedHeapBytes = runtime.totalMemory() - runtime.freeMemory()
        val maxMemoryLimitKb = calculateMaxMemoryLimitKb(
            deviceMemoryBytes = getDeviceMemoryBytes(),
            maxHeapBytes = maxHeapBytes,
            usedHeapBytes = usedHeapBytes
        )
        if (reportErrors) Log.i(TAG, "7z memory limit: ${maxMemoryLimitKb} KB (heap max ${maxHeapBytes / 1024} KB, used ${usedHeapBytes / 1024} KB)")

        val builder = SevenZFile.Builder()
            .setMaxMemoryLimitKb(maxMemoryLimitKb)
            .setSeekableByteChannel(fileStream.channel)
        if (Build.VERSION.SDK_INT >= 33 && Process.is64Bit() && Build.SUPPORTED_ABIS.firstOrNull() == "arm64-v8a") {
            builder.setPayloadLzma2Fallback { packed, packedSize, packedCrc, outputSize, dictionary, entry ->
                val manager = context.getSystemService<ActivityManager>() ?: return@setPayloadLzma2Fallback null
                try {
                    NativeSevenZDecoder.load()
                } catch (_: LinkageError) {
                    return@setPayloadLzma2Fallback null
                }
                val total = ActivityManager.MemoryInfo().also(manager::getMemoryInfo).totalMem
                val fallback = NativeSevenZDecoder(
                    {
                        val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
                        if (memory.lowMemory) 0 else memory.availMem
                    },
                    {
                        if (scope == null) Long.MAX_VALUE else {
                            context.externalCacheDir?.let { StatFs(it.path).availableBytes } ?: 0
                        }
                    },
                    total,
                    320L * 1024 * 1024,
                    { scope?.ensureActive(); false },
                    reportErrors,
                )
                fallback.open(packed, packedSize, packedCrc, outputSize, dictionary, entry)
            }
        }
        val sevenZFile = builder.get()

        return try {
            val ndsEntry = getNdsEntryInFile(sevenZFile)
            if (ndsEntry == null) {
                sevenZFile.close()
                return null
            }
            val entryStream = SevenZEntryInputStream(sevenZFile.getInputStream(ndsEntry), sevenZFile, reportErrors)
            RomFileStream(entryStream, SizeUnit.Bytes(ndsEntry.size))
        } catch (e: Exception) {
            try {
                sevenZFile.close()
            } catch (close: Exception) {
                e.addSuppressed(close)
            }
            throw e
        }
    }

    private fun getDeviceMemoryBytes(): Long {
        return context.getSystemService<ActivityManager>()?.let {
            val memoryInfo = ActivityManager.MemoryInfo()
            it.getMemoryInfo(memoryInfo)
            memoryInfo.totalMem
        } ?: Runtime.getRuntime().maxMemory()
    }

    private fun getNdsEntryInFile(sevenZFile: SevenZFile): SevenZArchiveEntry? {
        do {
            val nextEntry = sevenZFile.nextEntry ?: break
            if (!nextEntry.isDirectory && isSupportedRomFile(nextEntry.name)) {
                return nextEntry
            }
        } while (true)
        return null
    }

    private class SevenZEntryInputStream(stream: InputStream, private val sevenZFile: SevenZFile, private val reportErrors: Boolean) : FilterInputStream(stream) {
        override fun close() {
            try {
                super.close()
            } finally {
                try {
                    sevenZFile.close()
                } catch (e: Exception) {
                    if (reportErrors) Log.w(TAG, "Failed to close 7z archive", e)
                }
            }
        }
    }
}
