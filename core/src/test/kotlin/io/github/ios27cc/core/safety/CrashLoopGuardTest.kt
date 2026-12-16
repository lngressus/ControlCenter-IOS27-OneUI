package io.github.ios27cc.core.safety

import io.github.ios27cc.core.settings.SafetySettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLoopGuardTest {

    private val guardDefaults = GuardState(threshold = 3, windowMs = 120_000L, stableMs = 45_000L)

    private fun start(state: GuardState, elapsedSeconds: Long) =
        CrashLoopGuard.onProcessStart(state, elapsedSeconds * 1000L, 1_700_000_000_000L + elapsedSeconds * 1000L)

    @Test
    fun thirdStartInsideTheWindowEntersSafeMode() {
        val first = start(guardDefaults, 10)
        assertTrue(first.installHooks)
        val second = start(first.state, 40)
        assertTrue(second.installHooks)
        val third = start(second.state, 70)
        assertFalse(third.installHooks)
        assertTrue(third.enteredSafeModeNow)
        assertTrue(third.state.safeMode)
        assertEquals(1, third.state.safeModeEntries)
    }

    @Test
    fun startsSpreadBeyondTheWindowNeverTrip() {
        var state = guardDefaults
        for (second in listOf(10L, 140L, 270L, 400L, 530L)) {
            val decision = start(state, second)
            assertTrue("start at $second", decision.installHooks)
            state = decision.state
        }
        assertFalse(state.safeMode)
    }

    @Test
    fun startExactlyAtTheWindowEdgeStillCounts() {
        val a = start(guardDefaults, 0)
        val b = start(a.state, 60)
        val c = start(b.state, 120)
        assertTrue(c.state.safeMode)
    }

    @Test
    fun rebootClearsHistoryButNotSafeMode() {
        val a = start(guardDefaults, 100)
        val b = start(a.state, 150)
        val afterReboot = start(b.state, 12)
        assertTrue(afterReboot.rebootDetected)
        assertTrue(afterReboot.installHooks)
        assertEquals(listOf(12_000L), afterReboot.state.recentStartsElapsedMs)

        val inSafeMode = guardDefaults.copy(safeMode = true, lastStartElapsedMs = 500_000L)
        val rebootedSafe = start(inSafeMode, 8)
        assertTrue(rebootedSafe.rebootDetected)
        assertFalse(rebootedSafe.installHooks)
        assertTrue(rebootedSafe.state.safeMode)
    }

    @Test
    fun stableUptimeForgetsEarlierStarts() {
        val a = start(guardDefaults, 10)
        val b = start(a.state, 40)
        val stable = CrashLoopGuard.onStableUptime(b.state)
        val c = start(stable, 70)
        assertTrue(c.installHooks)
        assertEquals(1, c.state.recentStartsElapsedMs.size)
    }

    @Test
    fun resetNonceLeavesSafeModeOnlyOnce() {
        val safe = guardDefaults.copy(safeMode = true, recentStartsElapsedMs = listOf(1L, 2L, 3L), acknowledgedResetNonce = 4L)
        assertNull(CrashLoopGuard.applyResetNonce(safe, 4L))
        val reset = CrashLoopGuard.applyResetNonce(safe, 5L)!!
        assertFalse(reset.safeMode)
        assertTrue(reset.recentStartsElapsedMs.isEmpty())
        assertEquals(5L, reset.acknowledgedResetNonce)
        assertNull(CrashLoopGuard.applyResetNonce(reset, 5L))
        assertTrue(start(reset, 900).installHooks)
    }

    @Test
    fun thresholdComesFromSafetySettings() {
        val strict = CrashLoopGuard.withSafetySettings(guardDefaults, SafetySettings(crashLoopThreshold = 2, crashLoopWindowSeconds = 30))
        val a = start(strict, 0)
        val b = start(a.state, 20)
        assertTrue(b.state.safeMode)

        val c = start(strict, 0)
        val outsideWindow = start(c.state, 31)
        assertFalse(outsideWindow.state.safeMode)
    }

    @Test
    fun codecRoundTripsAndRepairsBadInput() {
        val state = GuardState(
            recentStartsElapsedMs = listOf(5L, 6L),
            lastStartElapsedMs = 6L,
            lastStartWallMs = 99L,
            safeMode = true,
            safeModeEnteredWallMs = 98L,
            safeModeEntries = 2,
            acknowledgedResetNonce = 7L,
            threshold = 4,
            windowMs = 200_000L,
            stableMs = 60_000L,
        )
        assertEquals(state, GuardStateCodec.decode(GuardStateCodec.encode(state)))
        assertEquals(GuardState(), GuardStateCodec.decode(null))
        assertEquals(GuardState(), GuardStateCodec.decode("{not json"))
        val repaired = GuardStateCodec.decode("""{"threshold":9,"windowMs":1,"stableMs":999999999}""")
        assertEquals(5, repaired.threshold)
        assertEquals(30_000L, repaired.windowMs)
        assertEquals(300_000L, repaired.stableMs)
    }
}
