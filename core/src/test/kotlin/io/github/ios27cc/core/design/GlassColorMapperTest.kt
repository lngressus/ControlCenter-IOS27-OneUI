package io.github.ios27cc.core.design

import io.github.ios27cc.core.settings.ActiveTintMode
import io.github.ios27cc.core.settings.ContrastLevel
import io.github.ios27cc.core.settings.ControlCenterSettings
import io.github.ios27cc.core.settings.SliderFillStyle
import io.github.ios27cc.core.settings.SliderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassColorMapperTest {

    private val tokens = LiquidGlassTokens.resolve(ControlCenterSettings.DEFAULT)
    private val darkGlass = tokens.panelDark
    private val oneUiBlue = 0xFF3E91FF.toInt()
    private val oneUiOffGray = 0xFF3A3A3C.toInt()

    @Test
    fun transparentSurfacesStayTransparent() {
        val paint = GlassColorMapper.surfaceFor(0, darkGlass, ActiveTintMode.GLASS_ACCENT, ContrastLevel.AA, true)
        assertTrue(paint.isTransparent)
    }

    @Test
    fun neutralOffStateBecomesGlass() {
        val gradient = GlassColorMapper.surfaceFor(oneUiOffGray, darkGlass, ActiveTintMode.GLASS_ACCENT, ContrastLevel.AA, true)
        assertEquals(SurfacePaint(darkGlass.fillTop, darkGlass.fillBottom), gradient)
        val flat = GlassColorMapper.surfaceFor(oneUiOffGray, darkGlass, ActiveTintMode.GLASS_ACCENT, ContrastLevel.AA, false)
        assertFalse(flat.isGradient)
    }

    @Test
    fun stockAccentKeepsTheOriginalColor() {
        val paint = GlassColorMapper.surfaceFor(oneUiBlue, darkGlass, ActiveTintMode.STOCK_ACCENT, ContrastLevel.AA, true)
        assertEquals(SurfacePaint(oneUiBlue, oneUiBlue), paint)
    }

    /**
     * White and black labels must each keep the target, or 95% of their contrast on the opaque
     * color when that was already lower, over their own worst backdrop.
     */
    private fun assertBothLabelsReadable(surface: Int, stock: Int, target: Double) {
        val checks = listOf(ColorMath.WHITE to 0xFF8E8E93.toInt(), ColorMath.BLACK to 0xFF636366.toInt())
        for ((label, backdrop) in checks) {
            val goal = minOf(target, ColorMath.contrastRatio(label, stock) * 0.95)
            val ratio = ColorMath.contrastRatio(label, ColorMath.compositeOver(surface, backdrop))
            assertTrue("label=${ColorMath.toHex(label)} ratio=$ratio goal=$goal", ratio >= goal)
        }
    }

    @Test
    fun glassAccentKeepsHueAndBothLabelColorsReadable() {
        for (level in ContrastLevel.entries) {
            val paint = GlassColorMapper.surfaceFor(oneUiBlue, darkGlass, ActiveTintMode.GLASS_ACCENT, level, false)
            val bottom = paint.bottom
            assertEquals(ColorMath.red(oneUiBlue), ColorMath.red(bottom))
            assertEquals(ColorMath.blue(oneUiBlue), ColorMath.blue(bottom))
            assertTrue(ColorMath.alpha(bottom) < 255)
            assertTrue(ColorMath.alpha(bottom) >= Math.round(LiquidGlassTokens.ACCENT_MIN_ALPHA * 255))
            assertBothLabelsReadable(bottom, oneUiBlue, level.iconRatio)
        }
    }

    @Test
    fun grayIsNeverMistakenForAnAccent() {
        assertFalse(GlassColorMapper.isAccent(0xFF8E8E93.toInt()))
        assertFalse(GlassColorMapper.isAccent(0xFF101418.toInt()))
        assertFalse(GlassColorMapper.isAccent(0x203E91FF))
        assertTrue(GlassColorMapper.isAccent(oneUiBlue))
    }

    @Test
    fun sliderStylesAndThumb() {
        val start = 0xFF0A84FF.toInt()
        val end = 0xFF0060DF.toInt()
        val thumb = 0xFFFFFFFF.toInt()
        assertEquals(
            SliderPaint(start, end, thumb),
            GlassColorMapper.sliderPaint(start, end, thumb, SliderSettings(fillStyle = SliderFillStyle.STOCK, showThumb = true)),
        )
        val mono = GlassColorMapper.sliderPaint(start, end, thumb, SliderSettings(fillStyle = SliderFillStyle.IOS_MONO, showThumb = false))
        assertEquals(0, ColorMath.alpha(mono.thumb))
        assertEquals(0xE5, ColorMath.red(mono.start))
        assertEquals(0xFF, ColorMath.red(mono.end))
        val accent = GlassColorMapper.sliderPaint(start, end, thumb, SliderSettings(fillStyle = SliderFillStyle.GLASS_ACCENT))
        assertEquals(ColorMath.opaque(end) and 0xFFFFFF, accent.start and 0xFFFFFF)
        assertTrue(ColorMath.alpha(accent.start) < ColorMath.alpha(accent.end))
    }

    @Test
    fun notificationTintMapping() {
        val glass = tokens.notificationDark
        assertEquals(glass.fillBottom, GlassColorMapper.notificationTint(0, glass, keepColorized = true, ContrastLevel.AA))

        val colorized = 0xFFD32F2F.toInt()
        val kept = GlassColorMapper.notificationTint(colorized, glass, keepColorized = true, ContrastLevel.AA)
        assertEquals(colorized and 0xFFFFFF, kept and 0xFFFFFF)
        assertTrue(ColorMath.alpha(kept) < 255)
        assertBothLabelsReadable(kept, colorized, ContrastLevel.AA.textRatio)

        assertEquals(glass.fillBottom, GlassColorMapper.notificationTint(colorized, glass, keepColorized = false, ContrastLevel.AA))
    }

    @Test
    fun notificationTintKeepsOneUiFadeAlpha() {
        val glass = tokens.notificationDark
        val halfFaded = ColorMath.withAlpha(0xFF3A3A3C.toInt(), 0.5f)
        val mapped = GlassColorMapper.notificationTint(halfFaded, glass, keepColorized = true, ContrastLevel.AA)
        val expected = Math.round(ColorMath.alpha(glass.fillBottom) * (128f / 255f))
        assertEquals(expected, ColorMath.alpha(mapped))
    }

    @Test
    fun radiusScalingRules() {
        assertEquals(0f, GlassColorMapper.scaledRadius(0f, 150, 100f), 0f)
        assertEquals(28f, GlassColorMapper.scaledRadius(20f, 140, 100f), 1e-4f)
        assertEquals(40f, GlassColorMapper.scaledRadius(30f, 140, 40f), 1e-4f)
        assertEquals(50f, GlassColorMapper.scaledRadius(50f, 140, 40f), 1e-4f)
    }
}
