package me.magnum.melonds.common.romprocessors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeSevenZBudgetTest {
    private val mib = 1024L * 1024

    @Test
    fun nativeBudgetRespectsCapRamFractionAndSystemReserve() {
        assertEquals(320 * mib, NativeSevenZDecoder.memoryBudget(320 * mib, 4096 * mib, 2900 * mib))
        assertEquals(192 * mib, NativeSevenZDecoder.memoryBudget(192 * mib, 4096 * mib, 2900 * mib))
        assertEquals(204 * mib + mib * 8 / 10, NativeSevenZDecoder.memoryBudget(320 * mib, 2048 * mib, 2500 * mib))
        assertEquals(128 * mib, NativeSevenZDecoder.memoryBudget(320 * mib, 4096 * mib, 1408 * mib))
        assertEquals(0L, NativeSevenZDecoder.memoryBudget(320 * mib, 4096 * mib, 1279 * mib))
    }

    @Test
    fun nativeStorageLeavesSpaceBeyondTheOutput() {
        assertFalse(NativeSevenZDecoder.hasStorage(512 * mib, 1024 * mib - 1))
        assertTrue(NativeSevenZDecoder.hasStorage(512 * mib, 1024 * mib))
        assertFalse(NativeSevenZDecoder.hasStorage(256 * mib, 0))
        assertFalse(NativeSevenZDecoder.hasStorage(0, Long.MAX_VALUE))
    }
}
