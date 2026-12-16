package io.github.ios27cc.core.design

import io.github.ios27cc.core.settings.AccessibilitySettings
import io.github.ios27cc.core.settings.ContrastLevel
import io.github.ios27cc.core.settings.ControlCenterSettings
import io.github.ios27cc.core.settings.GlassSettings
import io.github.ios27cc.core.settings.NotificationSettings
import io.github.ios27cc.core.settings.TintPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassTokensTest {

    /** Recomputes the guarantee from scratch: label color on the most transparent fill over the worst backdrop. */
    private fun measuredContrast(glass: ResolvedGlass): Double {
        val foreground = if (glass.isDark) ColorMath.WHITE else ColorMath.BLACK
        val backdrop = if (glass.isDark) 0xFF8E8E93.toInt() else 0xFF636366.toInt()
        return ColorMath.contrastRatio(foreground, ColorMath.compositeOver(glass.fillBottom, backdrop))
    }

    @Test
    fun everyPresetThemeAndLevelMeetsItsTextContrast() {
        for (preset in TintPreset.entries) {
            for (level in ContrastLevel.entries) {
                for (opacity in listOf(10, 38, 90)) {
                    for (gradient in listOf(true, false)) {
                        val settings = ControlCenterSettings.DEFAULT.copy(
                            glass = GlassSettings(
                                tintPreset = preset,
                                customTintArgb = 0xFFFFFFFF.toInt(),
                                opacityPercent = opacity,
                                gradientBrush = gradient,
                            ),
                            notifications = NotificationSettings(opacityPercent = 40),
                            accessibility = AccessibilitySettings(contrastLevel = level),
                        )
                        val tokens = LiquidGlassTokens.resolve(settings)
                        listOf(tokens.panelDark, tokens.panelLight, tokens.notificationDark, tokens.notificationLight)
                            .forEach { glass ->
                                val measured = measuredContrast(glass)
                                assertTrue(
                                    "$preset $level $opacity% gradient=$gradient dark=${glass.isDark}: $measured",
                                    measured >= level.textRatio,
                                )
                                assertEquals(measured, glass.achievedContrast, 1e-9)
                            }
                    }
                }
            }
        }
    }

    @Test
    fun aaaRaisesLowOpacityInsteadOfFailing() {
        val settings = ControlCenterSettings.DEFAULT.copy(
            glass = GlassSettings(tintPreset = TintPreset.FROST, opacityPercent = 10, gradientBrush = false),
            accessibility = AccessibilitySettings(contrastLevel = ContrastLevel.AAA),
        )
        val dark = LiquidGlassTokens.resolve(settings).panelDark
        assertTrue(dark.opacityRaised)
        assertFalse(dark.tintAdjusted)
        // #2C2C2E over #8E8E93 needs about 54% coverage for 7:1 white text (computed by hand from WCAG luminance).
        assertEquals(0.54f, dark.fillAlpha, 0.02f)
    }

    @Test
    fun lightCustomTintInDarkThemeIsDarkenedUntilReadable() {
        val settings = ControlCenterSettings.DEFAULT.copy(
            glass = GlassSettings(tintPreset = TintPreset.CUSTOM, customTintArgb = 0xFFFFFFFF.toInt()),
        )
        val dark = LiquidGlassTokens.resolve(settings).panelDark
        assertTrue(dark.tintAdjusted)
        assertTrue(dark.meetsTarget)
        assertTrue(ColorMath.relativeLuminance(dark.baseTint) < ColorMath.relativeLuminance(ColorMath.WHITE))
    }

    @Test
    fun reduceTransparencyMakesGlassNearlyOpaque() {
        val settings = ControlCenterSettings.DEFAULT.copy(
            glass = GlassSettings(opacityPercent = 10),
            accessibility = AccessibilitySettings(reduceTransparency = true),
        )
        val tokens = LiquidGlassTokens.resolve(settings)
        assertTrue(tokens.panelDark.fillAlpha >= LiquidGlassTokens.REDUCED_TRANSPARENCY_ALPHA - 1e-4f)
        assertTrue(tokens.notificationLight.fillAlpha >= LiquidGlassTokens.REDUCED_TRANSPARENCY_ALPHA - 1e-4f)
    }

    @Test
    fun gradientBrightensTheTopAndFlatFillHasOneColor() {
        val gradient = LiquidGlassTokens.resolve(ControlCenterSettings.DEFAULT.copy(glass = GlassSettings(gradientBrush = true)))
        assertTrue(ColorMath.alpha(gradient.panelDark.fillTop) > ColorMath.alpha(gradient.panelDark.fillBottom))
        val flat = LiquidGlassTokens.resolve(ControlCenterSettings.DEFAULT.copy(glass = GlassSettings(gradientBrush = false)))
        assertEquals(flat.panelDark.fillTop, flat.panelDark.fillBottom)
        // Notifications are always flat.
        assertEquals(gradient.notificationDark.fillTop, gradient.notificationDark.fillBottom)
    }

    @Test
    fun rimFollowsIntensityAndBoost() {
        val off = LiquidGlassTokens.resolve(ControlCenterSettings.DEFAULT.copy(glass = GlassSettings(rimIntensityPercent = 0)))
        assertEquals(0, ColorMath.alpha(off.panelDark.rimTop))
        assertEquals(0, ColorMath.alpha(off.panelLight.rimBottom))

        val normal = LiquidGlassTokens.resolve(ControlCenterSettings.DEFAULT.copy(glass = GlassSettings(rimIntensityPercent = 50)))
        val boosted = LiquidGlassTokens.resolve(
            ControlCenterSettings.DEFAULT.copy(
                glass = GlassSettings(rimIntensityPercent = 50),
                accessibility = AccessibilitySettings(boostRimContrast = true),
            ),
        )
        // 0.5 * 0.60 = 30% white in dark theme, 0.5 * 0.60 * 1.6 = 48% when boosted.
        assertEquals(77, ColorMath.alpha(normal.panelDark.rimTop))
        assertEquals(122, ColorMath.alpha(boosted.panelDark.rimTop))
    }
}
