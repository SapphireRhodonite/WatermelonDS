package me.magnum.melonds.ui.romlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RomSearchNormalizationTest {
    private fun normalize(value: String) = RomListViewModel.normalizeForSearch(value)

    @Test
    fun latinAccentsCaseAndPunctuationRemainSearchable() {
        assertEquals("pokemon - edicion", normalize("POKÉMON - Edición"))
        assertEquals("cafe", normalize("Cafe\u0301"))
    }

    @Test
    fun hanQueriesMatchOnlyActualContentIncludingMixedQueries() {
        val filename = normalize("漢字Alpha.nds")
        val other = normalize("LatinBeta.nds")
        assertTrue(filename.contains(normalize("漢字")))
        assertFalse(other.contains(normalize("漢")))
        assertFalse(filename.contains(normalize("火星")))
        assertTrue(filename.contains(normalize("字Alpha")))
        assertFalse(filename.contains(normalize("火星Alpha")))
        assertTrue(filename.contains(normalize("ALPHA")))
    }

    @Test
    fun nonLatinScriptsAndTheirMarksArePreserved() {
        assertEquals("にほんご", normalize("にほんご"))
        assertEquals("कि", normalize("कि"))
        assertEquals("مرحبا", normalize("مرحبا"))
    }

    @Test
    fun nameFilenameAndDeveloperCanUseTheSameNormalization() {
        val key = listOf("Éditeur", "漢字Alpha.nds", "開発者")
            .joinToString("\u0000") { normalize(it) }
        assertTrue(key.contains(normalize("editeur")))
        assertTrue(key.contains(normalize("漢字")))
        assertTrue(key.contains(normalize("開発")))
        assertFalse(key.contains(normalize("火星")))
    }
}
