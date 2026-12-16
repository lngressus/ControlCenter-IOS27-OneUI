package io.github.ios27cc.module.hook

import io.github.ios27cc.core.capability.Feature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeFailureTrackerTest {
    @Test
    fun featureTripsExactlyAtThresholdAndOnlyOnce() {
        val tripped = mutableListOf<Feature>()
        val tracker = RuntimeFailureTracker(2) { feature, _ -> tripped += feature }
        assertFalse(tracker.record(Feature.QS_GLASS_SURFACES, IllegalStateException("one")))
        assertTrue(tracker.record(Feature.QS_GLASS_SURFACES, IllegalStateException("two")))
        assertFalse(tracker.record(Feature.QS_GLASS_SURFACES, IllegalStateException("three")))
        assertEquals(listOf(Feature.QS_GLASS_SURFACES), tripped)
        assertTrue(Feature.QS_GLASS_SURFACES in tracker.disabledFeatures())
    }

    @Test
    fun failureCountsAreIsolatedByFeature() {
        val tracker = RuntimeFailureTracker(2) { _, _ -> }
        tracker.record(Feature.QS_GLASS_SURFACES, IllegalStateException())
        tracker.record(Feature.NOTIFICATION_GLASS, IllegalStateException())
        assertEquals(1, tracker.snapshot()[Feature.QS_GLASS_SURFACES])
        assertEquals(1, tracker.snapshot()[Feature.NOTIFICATION_GLASS])
        assertTrue(tracker.disabledFeatures().isEmpty())
    }

    @Test
    fun guardTurnsAnExceptionIntoNullAndCountsIt() {
        val tracker = RuntimeFailureTracker(1) { _, _ -> }
        val result = tracker.guard(Feature.QS_SLIDER_STYLE) { error("expected") }
        assertNull(result)
        assertEquals(1, tracker.snapshot()[Feature.QS_SLIDER_STYLE])
    }

    @Test
    fun guardReturnsSuccessfulValuesWithoutCounting() {
        val tracker = RuntimeFailureTracker(2) { _, _ -> }
        assertEquals("safe", tracker.guard(Feature.QS_TILE_CORNERS) { "safe" })
        assertTrue(tracker.snapshot().isEmpty())
    }
}
