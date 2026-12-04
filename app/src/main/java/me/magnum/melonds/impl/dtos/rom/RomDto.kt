package me.magnum.melonds.impl.dtos.rom

import androidx.core.net.toUri
import com.google.gson.annotations.SerializedName
import me.magnum.melonds.domain.model.CartridgeId
import me.magnum.melonds.domain.model.rom.Rom
import me.magnum.melonds.domain.model.rom.UnsupportedReasonKind
import java.util.Date
import kotlin.time.Duration.Companion.milliseconds

data class RomDto(
    @SerializedName("name")
    val name: String,
    @SerializedName("developerName")
    val developerName: String,
    @SerializedName("fileName")
    val fileName: String,
    @SerializedName("uri")
    val uri: String,
    @SerializedName("parentTreeUri")
    val parentTreeUri: String?,
    @SerializedName("config")
    var config: RomConfigDto,
    @SerializedName("lastPlayed")
    var lastPlayed: Date? = null,
    @SerializedName("isDsiWareTitle")
    val isDsiWareTitle: Boolean,
    @SerializedName("retroAchievementsHash")
    val retroAchievementsHash: String,
    @SerializedName("totalPlayTime")
    val totalPlayTime: Long = 0,
    @SerializedName("isFavorite")
    val isFavorite: Boolean = false,
    @SerializedName("unsupportedReason")
    val unsupportedReason: String? = null,
    @SerializedName("metadataPending")
    val metadataPending: Boolean = false,
    @SerializedName("metadataUserChanges")
    val metadataUserChanges: Int = 0,
    @SerializedName("cartridge")
    val cartridge: CartridgeId? = null,
    @SerializedName("unsupportedReasonKind")
    val unsupportedReasonKind: String? = null,
) {

    companion object {
        fun fromModel(rom: Rom): RomDto {
            return RomDto(
                rom.name,
                rom.developerName,
                rom.fileName,
                rom.uri.toString(),
                rom.parentTreeUri?.toString(),
                RomConfigDto.fromModel(rom.config),
                rom.lastPlayed,
                rom.isDsiWareTitle,
                rom.retroAchievementsHash,
                rom.totalPlayTime.inWholeMilliseconds,
                rom.isFavorite,
                unsupportedReason = rom.unsupportedReason,
                metadataPending = rom.metadataPending,
                metadataUserChanges = rom.metadataUserChanges,
                cartridge = rom.cartridge,
                unsupportedReasonKind = when (rom.unsupportedReasonKind) {
                    UnsupportedReasonKind.SEVEN_Z_MEMORY_LIMIT -> "seven_z_memory_limit"
                    null -> null
                },
            )
        }
    }

    fun toModel(): Rom {
        return Rom(
            name,
            developerName,
            fileName,
            uri.toUri(),
            parentTreeUri?.toUri(),
            config.toModel(),
            lastPlayed,
            isDsiWareTitle,
            retroAchievementsHash,
            totalPlayTime.milliseconds,
            isFavorite,
            unsupportedReason = unsupportedReason,
            metadataPending = metadataPending,
            metadataUserChanges = metadataUserChanges,
            cartridge = cartridge,
            unsupportedReasonKind = when (unsupportedReasonKind) {
                "seven_z_memory_limit" -> UnsupportedReasonKind.SEVEN_Z_MEMORY_LIMIT
                else -> null
            },
        )
    }
}
