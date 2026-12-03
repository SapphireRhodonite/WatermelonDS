package me.magnum.melonds.ui.romlist.boxart

import android.content.Context
import android.util.LruCache
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import me.magnum.melonds.common.romprocessors.RomFileProcessorFactory
import me.magnum.melonds.domain.model.rom.Rom
import me.magnum.melonds.domain.model.rom.config.RomIconSource
import me.magnum.melonds.domain.repositories.SettingsRepository
import java.io.IOException
import java.lang.ref.WeakReference
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

internal class CoverVerificationUnavailable(cause: Exception) : IOException(cause)

@Singleton
class BoxArtRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val romFileProcessorFactory: RomFileProcessorFactory,
    private val settingsRepository: SettingsRepository,
) {
    private val matcher = lazy {
        runCatching {
            context.assets.open("ds-boxart-v2.json").bufferedReader().use(BoxArtMatcher::read)
        }.getOrNull()
    }

    private data class Lookup(val url: String?, val aliases: List<BoxArtMatcher.Entry> = emptyList())

    private data class VerifiedCover(val snapshot: WeakReference<Rom>, val url: String?)

    private val verificationLane = Semaphore(1)
    private val verifiedCovers = LruCache<String, VerifiedCover>(128)

    suspend fun getBoxArtUrl(rom: Rom): String? = withContext(Dispatchers.IO) {
        findBoxArt(rom, allowVerification = false).url
    }

    internal suspend fun getLibraryBoxArtUrl(rom: Rom, normalLane: Semaphore): String? = withContext(Dispatchers.IO) {
        val lookup = normalLane.withPermit { findBoxArt(rom, allowVerification = true) }
        if (lookup.aliases.isEmpty()) return@withContext lookup.url

        verificationLane.withPermit {
            val key = rom.boxArtKey()
            val cached = verifiedCovers.get(key)
            if (cached?.snapshot?.get() === rom) return@withPermit cached.url

            val sha1 = readRomSha1(rom)
            val url = matcher.value?.verifyLanguageAlias(lookup.aliases, sha1)?.url
            verifiedCovers.put(key, VerifiedCover(WeakReference(rom), url))
            url
        }
    }

    private fun findBoxArt(rom: Rom, allowVerification: Boolean): Lookup {
        if (!settingsRepository.isRomCoverEnabled() || rom.config.iconSource != RomIconSource.DEFAULT ||
            rom.isInstalledDsiWareShortcut || rom.metadataPending
        ) return Lookup(null)

        val info = if (rom.cartridge == null) {
            romFileProcessorFactory.getFileRomProcessorForFileName(rom.fileName)?.getSourceRomInfo(rom)
        } else null
        val cartridge = rom.cartridge ?: info?.cartridge
        val name = rom.fileName.substringBeforeLast('.')
        val index = matcher.value ?: return Lookup(null)
        val match = index.findMatch(name, cartridge?.gameCode, cartridge?.revision, isDsiWare = rom.isDsiWareTitle)
        if (match != null) return Lookup(match.url)
        if (!allowVerification || rom.cartridge == null || rom.isDsiWareTitle || !rom.fileName.endsWith(".nds", ignoreCase = true)) {
            return Lookup(null)
        }
        return Lookup(null, index.languageAliases(name, cartridge?.gameCode, cartridge?.revision))
    }

    private suspend fun readRomSha1(rom: Rom): String {
        val jobContext = currentCoroutineContext()
        try {
            return context.contentResolver.openInputStream(rom.uri)?.use { input ->
                val digest = MessageDigest.getInstance("SHA-1")
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    jobContext.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
                jobContext.ensureActive()
                digest.digest().toHexString()
            } ?: throw IOException("ROM stream is unavailable")
        } catch (e: IOException) {
            throw CoverVerificationUnavailable(e)
        } catch (e: SecurityException) {
            throw CoverVerificationUnavailable(e)
        }
    }

    internal fun imageCacheKey(url: String): String? =
        if (matcher.isInitialized()) matcher.value?.cacheKey(url) else null
}

internal fun Rom.boxArtKey(): String = listOf(uri, fileName, cartridge, metadataPending, isDsiWareTitle, installedDsiWareTitleId)
    .joinToString("\u0000")
