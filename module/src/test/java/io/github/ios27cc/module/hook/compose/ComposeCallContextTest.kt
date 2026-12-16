package io.github.ios27cc.module.hook.compose

import io.github.ios27cc.core.design.SurfacePaint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ComposeCallContextTest {
    @Test
    fun framesClaimMatchingBorderAndBackgroundOnlyOnce() {
        val context = ComposeCallContext()
        val frame = SurfaceFrame(10L, 20L, SurfacePaint(0x80112233.toInt(), 0x90112233.toInt()), 1, 2, true)
        context.pushFrame(frame)

        assertNull(context.claimBorder(11L))
        assertSame(frame, context.claimBorder(10L))
        assertNull(context.claimBorder(10L))
        assertSame(frame, context.claimBackground(20L))
        assertNull(context.claimBackground(20L))
        context.popFrame()
        assertNull(context.claimBorder(10L))
    }

    @Test
    fun nestedFramesUseTheInnermostFrame() {
        val context = ComposeCallContext()
        val outer = SurfaceFrame(1L, 2L, null, 0, 0, false)
        val inner = SurfaceFrame(3L, 4L, null, 0, 0, false)
        context.pushFrame(outer)
        context.pushFrame(inner)

        assertEquals(2, context.depth)
        assertSame(inner, context.claimBorder(3L))
        context.popFrame()
        assertSame(outer, context.claimBorder(1L))
        context.popFrame()
        assertEquals(0, context.depth)
    }

    @Test
    fun kindStackReturnsToOtherWhenEmpty() {
        val context = ComposeCallContext()
        context.pushKind(SurfaceKind.TILE)
        context.pushKind(SurfaceKind.SLIDER)
        assertEquals(SurfaceKind.SLIDER, context.currentKind)
        context.popKind()
        assertEquals(SurfaceKind.TILE, context.currentKind)
        context.popKind()
        assertEquals(SurfaceKind.OTHER, context.currentKind)
    }
}
