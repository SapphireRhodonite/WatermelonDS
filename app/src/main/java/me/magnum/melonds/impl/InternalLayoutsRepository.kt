package me.magnum.melonds.impl

import android.content.Context
import android.util.AtomicFile
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.magnum.melonds.R
import me.magnum.melonds.common.Deletable
import me.magnum.melonds.common.filterNotDeleted
import me.magnum.melonds.domain.model.layout.ConflictingLayoutIdException
import me.magnum.melonds.domain.model.layout.LayoutConfiguration
import me.magnum.melonds.domain.model.layout.LayoutNameRules
import me.magnum.melonds.domain.repositories.LayoutsRepository
import me.magnum.melonds.impl.dtos.layout.LayoutConfigurationDto
import java.io.File
import java.lang.reflect.Type
import java.util.UUID

class InternalLayoutsRepository(
    private val context: Context,
    private val gson: Gson,
    private val settingsBackupManager: SettingsBackupManager,
) : LayoutsRepository {
    companion object {
        private const val DATA_FILE = "layouts.json"
        private val layoutListType: Type = object : TypeToken<List<LayoutConfigurationDto>>(){}.type
    }

    private val layoutsLoadLock = Mutex()
    private var areLayoutsLoaded = false
    private val deletedLayoutNamePeers = mutableMapOf<UUID, Set<UUID>>()
    private val layouts = MutableStateFlow<List<Deletable<LayoutConfiguration>>>(emptyList())

    private val mGlobalLayoutPlaceholder by lazy {
        LayoutConfiguration(
            null,
            context.getString(R.string.use_global_layout),
            LayoutConfiguration.LayoutType.DEFAULT,
            LayoutConfiguration.LayoutOrientation.FOLLOW_SYSTEM,
            false,
            0,
            emptyMap(),
        )
    }

    override fun getLayouts(): Flow<List<LayoutConfiguration>> {
        return layouts
            .onStart { ensureLayoutsAreLoaded() }
            .map { it.filterNotDeleted() }
    }

    override suspend fun getLayout(id: UUID): LayoutConfiguration? {
        ensureLayoutsAreLoaded()
        return layouts.value.firstOrNull { !it.isDeleted && it.data.id == id }?.data
    }

    override suspend fun deleteLayout(layout: LayoutConfiguration) {
        ensureLayoutsAreLoaded()
        withContext(Dispatchers.IO) {
            layoutsLoadLock.withLock {
                val id = layout.id ?: return@withLock
                val before = layouts.value
                val index = before.indexOfFirst { !it.isDeleted && it.data.id == id }
                if (index < 0) return@withLock
                val deleted = before[index]
                val peers = before.asSequence()
                    .filter { !it.isDeleted && it.data.id != id && it.data.name == deleted.data.name }
                    .mapNotNull { it.data.id }.toSet()
                val updated = before.toMutableList()
                updated[index] = deleted.copy(isDeleted = true)
                persistLayouts(updated)
                deletedLayoutNamePeers[id] = peers
            }
        }
    }

    override fun getGlobalLayoutPlaceholder(): LayoutConfiguration {
        return mGlobalLayoutPlaceholder
    }

    override fun observeLayout(id: UUID): Flow<LayoutConfiguration> {
        return layouts
            .onStart { ensureLayoutsAreLoaded() }
            .map { layouts -> layouts.firstOrNull { !it.isDeleted && it.data.id == id }?.data }
            .takeWhile { it != null }
            .filterNotNull()
    }

    override suspend fun saveLayout(layout: LayoutConfiguration) {
        ensureLayoutsAreLoaded()
        withContext(Dispatchers.IO) {
            layoutsLoadLock.withLock {
                val before = layouts.value
                val candidate = if (layout.id == null) layout.copy(id = UUID.randomUUID()) else layout
                val index = before.indexOfFirst { it.data.id == candidate.id }
                val previous = before.getOrNull(index)
                if (previous?.isDeleted == true) throw ConflictingLayoutIdException()
                if (previous == null || previous.data.name != candidate.name) {
                    LayoutNameRules.requireAvailable(before.filterNotDeleted(), candidate)
                }
                val updated = before.toMutableList()
                if (index >= 0) updated[index] = Deletable(candidate, false) else updated.add(Deletable(candidate, false))
                persistLayouts(updated)
            }
        }
    }

    override suspend fun restoreDeletedLayout(layout: LayoutConfiguration) {
        ensureLayoutsAreLoaded()
        withContext(Dispatchers.IO) {
            layoutsLoadLock.withLock {
                val id = layout.id ?: return@withLock
                val before = layouts.value
                val index = before.indexOfFirst { it.isDeleted && it.data == layout }
                if (index < 0) return@withLock
                LayoutNameRules.requireAvailable(before.filterNotDeleted(), layout, deletedLayoutNamePeers[id].orEmpty())
                val updated = before.toMutableList()
                updated[index] = Deletable(layout, false)
                persistLayouts(updated)
                deletedLayoutNamePeers.remove(id)
            }
        }
    }

    override suspend fun exportLayouts(): String = withContext(Dispatchers.IO) {
        ensureLayoutsAreLoaded()
        layoutsLoadLock.withLock {
            gson.toJson(layouts.value.filterNotDeleted().filter { it.type != LayoutConfiguration.LayoutType.DEFAULT }
                .map(LayoutConfigurationDto::fromModel))
        }
    }

    override suspend fun importLayouts(json: String) {
        ensureLayoutsAreLoaded()
        withContext(Dispatchers.IO) {
            val imported = requireNotNull(gson.fromJson<List<LayoutConfigurationDto>>(json, layoutListType)).map { it.toModel() }
            layoutsLoadLock.withLock {
                val before = layouts.value
                val live = before.filterNotDeleted()
                val deletedIds = before.filter { it.isDeleted }.map { it.data.id }.toSet()
                if (imported.any { it.id in deletedIds }) throw ConflictingLayoutIdException()
                val merged = LayoutNameRules.merge(live, imported)
                if (merged != live) {
                    persistLayouts(before + merged.drop(live.size).map { Deletable(it, false) }, mirror = false)
                }
            }
        }
    }

    private suspend fun ensureLayoutsAreLoaded() = withContext(Dispatchers.IO) {
        layoutsLoadLock.withLock {
            if (areLayoutsLoaded) {
                return@withLock
            } else {
                val deletableLayouts = loadLayouts().map { Deletable(it, false) }
                layouts.value = buildList {
                    add(Deletable(buildDefaultLayout(), false))
                    addAll(deletableLayouts)
                }
                areLayoutsLoaded = true
            }
        }
    }

    private fun loadLayouts(): List<LayoutConfiguration> {
        val dataFile = File(context.filesDir, DATA_FILE)
        val buffer = try {
            AtomicFile(dataFile).readFully()
        } catch (failure: java.io.FileNotFoundException) {
            if (dataFile.exists()) throw failure
            return emptyList()
        }
        return requireNotNull(gson.fromJson<List<LayoutConfigurationDto>>(buffer.decodeToString(), layoutListType)).map { it.toModel() }
    }

    private fun persistLayouts(updated: List<Deletable<LayoutConfiguration>>, mirror: Boolean = true) {
        val file = AtomicFile(File(context.filesDir, DATA_FILE))
        val encoded = gson.toJson(
            updated.filterNotDeleted().filter { it.type != LayoutConfiguration.LayoutType.DEFAULT }
                .map(LayoutConfigurationDto::fromModel),
        ).encodeToByteArray()
        val stream = file.startWrite()
        try {
            stream.write(encoded)
            stream.fd.sync()
            file.finishWrite(stream)
        } catch (failure: Exception) {
            file.failWrite(stream)
            throw failure
        }
        layouts.value = updated
        if (mirror) settingsBackupManager.requestMirrorWrite()
    }

    private fun buildDefaultLayout(): LayoutConfiguration {
        return LayoutConfiguration(
            id = LayoutConfiguration.DEFAULT_ID,
            name = context.getString(R.string.default_layout_name),
            type = LayoutConfiguration.LayoutType.DEFAULT,
            orientation = LayoutConfiguration.LayoutOrientation.FOLLOW_SYSTEM,
            useCustomOpacity = false,
            opacity = 50,
            layoutVariants = emptyMap(),
        )
    }
}
