package io.github.anasdahrog0.onecleanpro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RunOverlayTest {

    @Test
    fun elapsedReadsLikeAClock() {
        assertEquals("0:00", RunOverlay.elapsed(0))
        assertEquals("0:07", RunOverlay.elapsed(7_000))
        assertEquals("1:42", RunOverlay.elapsed(102_000))
        assertEquals("12:05", RunOverlay.elapsed(725_000))
    }

    @Test
    fun negativeNeverShowsAsGarbage() {
        assertEquals("0:00", RunOverlay.elapsed(-5_000))
    }

    @Test
    fun pillStaysOnlyWhileARunIsGoing() {
        assertTrue(RunOverlay.shouldStay(CleanRun.STATUS_RUNNING, 0))
        assertTrue(RunOverlay.shouldStay(CleanRun.STATUS_RUNNING, 60_000))
        assertFalse(RunOverlay.shouldStay(CleanRun.STATUS_IDLE, 1_000))
        assertFalse(RunOverlay.shouldStay(CleanRun.STATUS_DONE, 1_000))
        assertFalse(RunOverlay.shouldStay(CleanRun.STATUS_STOPPED, 1_000))
        assertFalse(RunOverlay.shouldStay(CleanRun.STATUS_FAILED, 1_000))
    }

    @Test
    fun pillNeverOutlivesTheHardCap() {
        assertFalse(RunOverlay.shouldStay(CleanRun.STATUS_RUNNING, 10 * 60 * 1000L + 1))
    }
}
