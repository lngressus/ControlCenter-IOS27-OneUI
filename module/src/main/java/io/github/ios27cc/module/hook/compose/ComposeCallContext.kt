package io.github.ios27cc.module.hook.compose

import io.github.ios27cc.core.design.SurfacePaint

/** Which quick settings composable is currently drawing a BoxWithOutline. */
enum class SurfaceKind { TILE, ROUND_BUTTON, SLIDER, OTHER }

/**
 * What one BoxWithOutline call expects from the border and background calls it makes.
 *
 * BoxWithOutline applies the caller's Modifier to two nested boxes, so the module cannot add its
 * own modifiers there. Instead the frame records the (already rewritten) colors, and the BorderKt
 * / BackgroundKt interceptors replace exactly one matching call each with a Brush based modifier.
 */
class SurfaceFrame(
    val borderColor: Long,
    val backgroundColor: Long,
    val fill: SurfacePaint?,
    val rimTop: Int,
    val rimBottom: Int,
    val gradientRim: Boolean,
) {
    var borderClaimed: Boolean = false
        private set
    var backgroundClaimed: Boolean = false
        private set

    internal fun claimBorder(color: Long): Boolean {
        if (borderClaimed || color != borderColor) return false
        borderClaimed = true
        return true
    }

    internal fun claimBackground(color: Long): Boolean {
        if (backgroundClaimed || color != backgroundColor) return false
        backgroundClaimed = true
        return true
    }
}

/**
 * Per-thread state of the composition currently running through the hooked functions.
 * Composition is single-threaded per Composer, so a plain per-thread stack is enough.
 */
class ComposeCallContext {
    private val kinds = ArrayList<SurfaceKind>(4)
    private val frames = ArrayList<SurfaceFrame>(4)

    val currentKind: SurfaceKind get() = kinds.lastOrNull() ?: SurfaceKind.OTHER
    val depth: Int get() = frames.size

    fun pushKind(kind: SurfaceKind) {
        kinds.add(kind)
    }

    fun popKind() {
        if (kinds.isNotEmpty()) kinds.removeAt(kinds.size - 1)
    }

    fun pushFrame(frame: SurfaceFrame) {
        frames.add(frame)
    }

    fun popFrame() {
        if (frames.isNotEmpty()) frames.removeAt(frames.size - 1)
    }

    /** The innermost frame claims a border call with [color] once; otherwise null (call stays stock). */
    fun claimBorder(color: Long): SurfaceFrame? = frames.lastOrNull()?.takeIf { it.claimBorder(color) }

    /** The innermost frame claims a background call with [color] once; otherwise null. */
    fun claimBackground(color: Long): SurfaceFrame? = frames.lastOrNull()?.takeIf { it.claimBackground(color) }

    companion object {
        private val local = ThreadLocal.withInitial { ComposeCallContext() }

        fun current(): ComposeCallContext = local.get()!!
    }
}
