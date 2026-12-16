package io.github.ios27cc.module.hook

import io.github.ios27cc.core.capability.Feature
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Counts exceptions thrown by the module's own code inside interceptors. When a feature reaches
 * [threshold] failures it is switched off for the rest of the SystemUI process lifetime and
 * [onTrip] is called once, so a firmware difference degrades to stock One UI instead of a crash.
 */
class RuntimeFailureTracker(
    private val threshold: Int,
    private val onTrip: (Feature, Throwable) -> Unit,
) {
    private val counts = ConcurrentHashMap<Feature, AtomicInteger>()

    /** Records one failure; returns true when this failure disabled the feature. */
    fun record(feature: Feature, error: Throwable): Boolean {
        val count = counts.computeIfAbsent(feature) { AtomicInteger() }.incrementAndGet()
        val tripped = count == threshold
        if (tripped) onTrip(feature, error)
        return tripped
    }

    fun disabledFeatures(): Set<Feature> =
        counts.filterValues { it.get() >= threshold }.keys.toSet()

    fun snapshot(): Map<Feature, Int> = counts.mapValues { it.value.get() }.filterValues { it > 0 }

    /**
     * Runs [block]; an exception is recorded against [feature] and turned into null, so the
     * caller falls back to the stock call.
     */
    inline fun <T> guard(feature: Feature, block: () -> T?): T? = try {
        block()
    } catch (error: Throwable) {
        record(feature, error)
        null
    }
}
