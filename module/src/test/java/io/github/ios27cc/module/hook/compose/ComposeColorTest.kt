package io.github.ios27cc.module.hook.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComposeColorTest {
    @Test
    fun argbRoundTripUsesComposeSrgbPacking() {
        val samples = listOf(0x00000000, 0xFFFFFFFF.toInt(), 0xFF3478F6.toInt(), 0x807F3A21.toInt())
        samples.forEach { argb ->
            assertEquals(argb, ComposeColor.toArgbOrNull(ComposeColor.fromArgb(argb)))
        }
    }

    @Test
    fun transparentIsTheZeroPackedColor() {
        assertEquals(0L, ComposeColor.TRANSPARENT)
        assertEquals(0, ComposeColor.toArgbOrNull(ComposeColor.TRANSPARENT))
    }

    @Test
    fun offsetKeepsBothFloatBitPatterns() {
        val packed = ComposeColor.packOffset(12.5f, -4.25f)
        assertEquals(12.5f.toRawBits(), (packed ushr 32).toInt())
        assertEquals((-4.25f).toRawBits(), packed.toInt())
    }

    @Test
    fun nonSrgbColorIsNotConvertedToArgb() {
        val nonSrgb = ComposeColor.fromArgb(0xFF123456.toInt()) or 1L
        assertNull(ComposeColor.toArgbOrNull(nonSrgb))
    }
}
