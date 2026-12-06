package me.magnum.melonds.multiplayer

import me.magnum.melonds.domain.model.CartridgeId
import me.magnum.melonds.domain.model.RomInfo

internal enum class LobbyRomChoice { EXACT, COMPATIBLE, EXPERIMENTAL }

internal object LobbyRomPolicy {
    enum class Family { GEN_IV, GEN_V }

    fun family(code: String?): Family? {
        if (code == null || code.length != 4) return null
        val region = code.last()
        return when (code.take(3)) {
            "ADA", "APA", "CPU", "IPK", "IPG" -> Family.GEN_IV.takeIf { region in "DEFIJKPS" }
            "IRA", "IRB", "IRD", "IRE" -> Family.GEN_V.takeIf { region in "DFIJKOS" }
            else -> null
        }
    }

    fun accepts(choice: LobbyRomChoice, hostCode: String, header: RomInfo?, indexed: CartridgeId?): Boolean {
        if (header == null) return false
        if (choice == LobbyRomChoice.EXACT) {
            return header.unitCode in 0..3 && header.unitCode != 1 && header.gameCode == hostCode && codeForLog(hostCode) != null
        }
        if (indexed != null && indexed != header.cartridge) return false
        if (choice == LobbyRomChoice.EXPERIMENTAL) return header.unitCode == 0 || header.unitCode == 2
        val family = family(hostCode) ?: return false
        val expectedUnit = if (family == Family.GEN_IV) 0 else 2
        return family == family(header.gameCode) && header.unitCode == expectedUnit
    }

    fun sameHeader(selected: RomInfo, current: RomInfo?): Boolean =
        current != null && selected.cartridge == current.cartridge &&
            selected.unitCode == current.unitCode && selected.headerChecksum == current.headerChecksum

    fun codeForLog(code: String?): String? =
        code?.takeIf { it.length == 4 && it.all { ch -> ch in 'A'..'Z' || ch in '0'..'9' } }
}

internal data class LobbyRomSelection<T>(val chosen: T? = null, val awaitingConfirmation: T? = null) {
    fun pick(value: T, kind: LobbyRomChoice): LobbyRomSelection<T> =
        if (kind == LobbyRomChoice.EXPERIMENTAL) copy(awaitingConfirmation = value)
        else LobbyRomSelection(chosen = value)

    fun confirm(): LobbyRomSelection<T> =
        awaitingConfirmation?.let { LobbyRomSelection(chosen = it) } ?: this

    fun cancel(): LobbyRomSelection<T> = copy(awaitingConfirmation = null)
}

internal class LobbyRomStarts {
    private var lastGeneration: Int? = null

    fun shouldOpen(generation: Int, choice: LobbyRomChoice?, choosing: Boolean): Boolean {
        if (lastGeneration?.let { generation <= it } == true) return false
        lastGeneration = generation
        return choice == LobbyRomChoice.EXACT && !choosing
    }
}

internal class LobbyRomDiagnostics(
    private val enabled: () -> Boolean,
    private val appVersion: String,
    private val sink: (String) -> Unit,
) {
    enum class Event { CONNECTED, DISCONNECTED, READY, UNAVAILABLE, SELECTED, CANCELLED, CONFIRMED, LAUNCH, FILE_UNAVAILABLE, ROOM_CHANGED, VALIDATION_ABORTED }

    fun record(event: Event, host: String, choice: LobbyRomChoice? = null, local: RomInfo? = null) {
        if (!enabled()) return
        val hostCode = LobbyRomPolicy.codeForLog(host) ?: "-"
        val localCode = LobbyRomPolicy.codeForLog(local?.gameCode) ?: "-"
        val revision = local?.revision?.takeIf { it in 0..255 }?.toString() ?: "-"
        sink("app=$appVersion mode=ROM role=GUEST event=${event.name} selection=${choice?.name ?: "-"} host=$hostCode local=$localCode revision=$revision")
    }
}
