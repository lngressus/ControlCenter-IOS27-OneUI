package io.github.ios27cc.core.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorMathTest {

    @Test
    fun whiteOnBlackIsMaximumContrast() {
        assertEquals(21.0, ColorMath.contrastRatio(ColorMath.WHITE, ColorMath.BLACK), 1e-9)
        assertEquals(21.0, ColorMath.contrastRatio(ColorMath.BLACK, ColorMath.WHITE), 1e-9)
    }

    @Test
    fun wcagReferenceGrayMatchesPublishedRatio() {
        // #767676 on white is the WCAG reference gray: 4.54:1.
        assertEquals(4.54, ColorMath.contrastRatio(0xFF767676.toInt(), ColorMath.WHITE), 0.01)
        // #777777 just fails AA on white (4.48:1).
        assertEquals(4.48, ColorMath.contrastRatio(0xFF777777.toInt(), ColorMath.WHITE), 0.01)
    }

    @Test
    fun translucentForegroundIsCompositedBeforeMeasuring() {
        val halfWhite = 0x80FFFFFF.toInt()
        val composite = ColorMath.compositeOver(halfWhite, ColorMath.BLACK)
        assertEquals(0xFF808080.toInt(), composite)
        assertEquals(
            ColorMath.contrastRatio(composite, ColorMath.BLACK),
            ColorMath.contrastRatio(halfWhite, ColorMath.BLACK),
            1e-9,
        )
    }

    @Test
    fun compositingKeepsCombinedAlphaOverTranslucentBottom() {
        // 128/255 over 128/255 covers 128 + 128 * 127 / 255 = 191.75 of 255.
        val result = ColorMath.compositeOver(0x80FF0000.toInt(), 0x800000FF.toInt())
        assertEquals(192, ColorMath.alpha(result))
    }

    @Test
    fun hexRoundTripAndRejectsGarbage() {
        assertEquals(0xFF2C3E50.toInt(), ColorMath.parseHex("#2C3E50"))
        assertEquals(0x802C3E50.toInt(), ColorMath.parseHex("#802c3e50"))
        assertEquals("#802C3E50", ColorMath.toHex(0x802C3E50.toInt()))
        assertNull(ColorMath.parseHex("#12345"))
        assertNull(ColorMath.parseHex("#GG0000"))
        assertNull(ColorMath.parseHex(""))
    }

    @Test
    fun saturationSeparatesGraysFromAccents() {
        assertEquals(0f, ColorMath.saturation(0xFF808080.toInt()), 0f)
        assertEquals(0f, ColorMath.saturation(ColorMath.WHITE), 0f)
        assertEquals(1f, ColorMath.saturation(0xFFFF0000.toInt()), 0f)
    }

    @Test
    fun lightForegroundPreferenceFollowsLuminance() {
        assertTrue(ColorMath.prefersLightForeground(0xFF1C1C1E.toInt()))
        assertFalse(ColorMath.prefersLightForeground(0xFFF2F2F7.toInt()))
    }
}
