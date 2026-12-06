package me.magnum.melonds.multiplayer

import me.magnum.melonds.domain.model.CartridgeId
import me.magnum.melonds.domain.model.RomInfo
import me.magnum.melonds.multiplayer.LobbyRomChoice.COMPATIBLE
import me.magnum.melonds.multiplayer.LobbyRomChoice.EXACT
import me.magnum.melonds.multiplayer.LobbyRomChoice.EXPERIMENTAL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LobbyRomPolicyTest {
    @Test
    fun sevenPreviouslyVerifiedPairsInBothDirections() {
        val pairs = listOf(
            "IREJ" to "IRDJ", "IRBO" to "IREO", "IPKS" to "IPGS",
            "IPKS" to "ADAS", "IPGS" to "APAS", "IRAO" to "IREO", "IPGS" to "CPUE",
        )
        for ((first, second) in pairs.flatMap { listOf(it, it.second to it.first) }) {
            val unit = if (LobbyRomPolicy.family(second) == LobbyRomPolicy.Family.GEN_V) 2 else 0
            val source = header(second, revision = 1, unit = unit)
            assertTrue("$first -> $second", LobbyRomPolicy.accepts(COMPATIBLE, first, source, source.cartridge))
            assertFalse(LobbyRomPolicy.accepts(EXACT, first, source, source.cartridge))
        }
    }

    @Test
    fun recognizesRetailCodeRegionsFromBothLocalCatalogs() {
        listOf("ADAP", "APAE", "CPUJ", "CPUK", "IPKE", "IPGK", "IPGJ", "CPUS").forEach {
            assertEquals(it, LobbyRomPolicy.Family.GEN_IV, LobbyRomPolicy.family(it))
        }
        listOf("IRAJ", "IRBK", "IRBO", "IRDS", "IRED", "IRDF").forEach {
            assertEquals(it, LobbyRomPolicy.Family.GEN_V, LobbyRomPolicy.family(it))
        }
        listOf("IPGZ", "IRBE", "IPGS.nds", "ipgs", "AMKE", "", null).forEach {
            assertNull(it ?: "null", LobbyRomPolicy.family(it))
        }
    }

    @Test
    fun exactDefaultAndManualChoicesHaveDifferentLaunchRules() {
        val mario = header("AMKE", revision = 1)
        val platinum = header("CPUE")
        assertTrue(LobbyRomPolicy.accepts(EXACT, "AMKE", mario, mario.cartridge))
        assertFalse(LobbyRomPolicy.accepts(EXACT, "", mario, mario.cartridge))
        assertFalse(LobbyRomPolicy.accepts(COMPATIBLE, "AMKE", platinum, platinum.cartridge))
        assertFalse(LobbyRomPolicy.accepts(COMPATIBLE, "IREO", platinum, platinum.cartridge))
        assertTrue(LobbyRomPolicy.accepts(EXPERIMENTAL, "AMKE", platinum, platinum.cartridge))
        assertTrue(LobbyRomPolicy.accepts(COMPATIBLE, "IPGS", platinum, platinum.cartridge))
    }

    @Test
    fun rejectsUnreadableUnsupportedAndChangedLocalFiles() {
        val source = header("IRDJ", revision = 1, unit = 2)
        val stale = CartridgeId("IRDJ", 0)
        assertTrue(LobbyRomPolicy.accepts(COMPATIBLE, "IREJ", source, source.cartridge))
        assertFalse(LobbyRomPolicy.accepts(COMPATIBLE, "IREJ", source, stale))
        assertFalse(LobbyRomPolicy.accepts(EXPERIMENTAL, "IREJ", source, stale))
        for (choice in LobbyRomChoice.entries) {
            assertFalse(LobbyRomPolicy.accepts(choice, "IRDJ", null, source.cartridge))
            for (unit in listOf(-1, 1, 255)) {
                assertFalse(LobbyRomPolicy.accepts(choice, "IRDJ", source.copy(unitCode = unit), source.cartridge))
            }
        }
        assertFalse(LobbyRomPolicy.accepts(COMPATIBLE, "IREJ", source.copy(unitCode = 0), source.cartridge))
        assertFalse(LobbyRomPolicy.accepts(EXPERIMENTAL, "IRDJ", source.copy(unitCode = 3), source.cartridge))
        assertTrue(LobbyRomPolicy.accepts(EXACT, "IRDJ", source.copy(unitCode = 3), source.cartridge))
        assertTrue(LobbyRomPolicy.sameHeader(source, source.copy(gameName = "Renamed locally")))
        assertFalse(LobbyRomPolicy.sameHeader(source, null))
        assertFalse(LobbyRomPolicy.sameHeader(source, source.copy(headerChecksum = 999u)))
        assertFalse(LobbyRomPolicy.sameHeader(source, source.copy(revision = 2)))
    }

    @Test
    fun hostStartCannotActAsConfirmationAndIsConsumedOnce() {
        val starts = LobbyRomStarts()
        assertFalse(starts.shouldOpen(1, EXACT, choosing = true))
        assertFalse(starts.shouldOpen(1, EXACT, choosing = false))
        assertFalse(starts.shouldOpen(2, EXPERIMENTAL, choosing = false))
        assertFalse(starts.shouldOpen(3, COMPATIBLE, choosing = false))
        assertFalse(starts.shouldOpen(4, null, choosing = false))
        assertTrue(starts.shouldOpen(5, EXACT, choosing = false))
        assertFalse(starts.shouldOpen(5, EXACT, choosing = false))
        assertFalse(starts.shouldOpen(4, EXACT, choosing = false))
        assertFalse(starts.shouldOpen(1, EXACT, choosing = false))
        assertTrue(LobbyRomStarts().shouldOpen(1, EXACT, choosing = false))
    }

    @Test
    fun cancelKeepsThePreviousChoiceAndOnlyConfirmPromotesAnExperiment() {
        val expected = LobbyRomSelection<String>().pick("CPUE", COMPATIBLE)
        val draft = expected.pick("AMKE", EXPERIMENTAL)
        assertEquals("CPUE", draft.chosen)
        assertEquals("AMKE", draft.awaitingConfirmation)
        assertEquals(expected, draft.cancel())
        assertEquals(expected, draft.cancel().confirm())
        assertEquals(LobbyRomSelection(chosen = "AMKE"), draft.confirm())
        assertEquals(LobbyRomSelection<String>(), LobbyRomSelection<String>().pick("AMKE", EXPERIMENTAL).cancel())
    }

    @Test
    fun diagnosticsOffAndOnInTheSameScenarioWithSanitizedValues() {
        fun scenario(logger: LobbyRomDiagnostics) {
            LobbyRomDiagnostics.Event.entries.forEach { event ->
                logger.record(event, "IPGS", EXPERIMENTAL, header("CPUE", revision = 3))
            }
        }
        val logs = mutableListOf<String>()
        var enabled = false
        val logger = LobbyRomDiagnostics({ enabled }, "0.8.1-qa", logs::add)
        scenario(logger)
        assertTrue(logs.isEmpty())
        enabled = true
        scenario(logger)
        assertEquals(LobbyRomDiagnostics.Event.entries.size, logs.size)
        assertTrue(logs.all { it.contains("app=0.8.1-qa mode=ROM role=GUEST") })
        assertTrue(logs.all { it.endsWith("selection=EXPERIMENTAL host=IPGS local=CPUE revision=3") })
        logger.record(LobbyRomDiagnostics.Event.FILE_UNAVAILABLE, "content://private/item", COMPATIBLE, header("AB\nZ", revision = -1))
        assertTrue(logs.last().endsWith("host=- local=- revision=-"))
        enabled = false
        scenario(logger)
        assertEquals(LobbyRomDiagnostics.Event.entries.size + 1, logs.size)
    }

    private fun header(code: String, revision: Int = 0, unit: Int = 0) =
        RomInfo(code, 1u, "Private header title", "/home/private/game.nds", revision, unit)
}
