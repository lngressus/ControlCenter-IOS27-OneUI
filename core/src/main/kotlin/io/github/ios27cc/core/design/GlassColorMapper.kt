package io.github.ios27cc.core.design

import io.github.ios27cc.core.settings.ActiveTintMode
import io.github.ios27cc.core.settings.ContrastLevel
import io.github.ios27cc.core.settings.SliderFillStyle
import io.github.ios27cc.core.settings.SliderSettings
import kotlin.math.max
import kotlin.math.min

/** Gradient end points of a surface; equal values mean a flat color. */
data class SurfacePaint(val top: Int, val bottom: Int) {
    val isGradient: Boolean get() = top != bottom
    val isTransparent: Boolean get() = ColorMath.alpha(top) == 0 && ColorMath.alpha(bottom) == 0
}

data class SliderPaint(val start: Int, val end: Int, val thumb: Int)

/**
 * Maps the colors One UI passes to its drawing code onto Liquid Glass colors.
 *
 * Stock colors are classified instead of replaced blindly: transparent stays transparent (no
 * surface), saturated colors are "on" states that keep their hue, and neutral colors become glass.
 * This keeps the meaning of every state while changing the material.
 */
object GlassColorMapper {

    /** True for an "on" state color: mostly opaque, saturated and not near black. */
    fun isAccent(argb: Int): Boolean {
        val brightest = max(ColorMath.red(argb), max(ColorMath.green(argb), ColorMath.blue(argb)))
        return ColorMath.alpha(argb) >= 128 &&
            brightest >= 60 &&
            ColorMath.saturation(argb) >= LiquidGlassTokens.ACCENT_SATURATION_THRESHOLD
    }

    fun surfaceFor(
        original: Int,
        glass: ResolvedGlass,
        activeTint: ActiveTintMode,
        contrast: ContrastLevel,
        gradient: Boolean,
    ): SurfacePaint {
        if (ColorMath.alpha(original) == 0) return SurfacePaint(original, original)
        if (isAccent(original)) {
            return when (activeTint) {
                ActiveTintMode.STOCK_ACCENT -> SurfacePaint(original, original)
                ActiveTintMode.GLASS_ACCENT -> accentGlass(original, glass, contrast, gradient)
            }
        }
        return if (gradient) SurfacePaint(glass.fillTop, glass.fillBottom)
        else SurfacePaint(glass.fillBottom, glass.fillBottom)
    }

    /**
     * Translucent version of an accent color. SystemUI chooses the icon color, so both a white and
     * a black icon keep [ContrastLevel.iconRatio] (or 95% of their stock contrast when stock was lower).
     */
    fun accentGlass(accent: Int, glass: ResolvedGlass, contrast: ContrastLevel, gradient: Boolean): SurfacePaint {
        val tint = ColorMath.opaque(accent)
        val start = max(LiquidGlassTokens.ACCENT_MIN_ALPHA, glass.fillAlpha)
        val alpha = ContrastSolver.alphaKeepingBothForegrounds(tint, start, contrast.iconRatio, LiquidGlassTokens.MAX_ALPHA)
        val bottom = ColorMath.withAlpha(tint, alpha)
        if (!gradient) return SurfacePaint(bottom, bottom)
        val top = ColorMath.withAlpha(
            ColorMath.lerp(tint, ColorMath.WHITE, LiquidGlassTokens.ACCENT_TOP_LIGHTEN),
            min(alpha * 1.1f, LiquidGlassTokens.MAX_ALPHA),
        )
        return SurfacePaint(top, bottom)
    }

    /** Solid rim color used when the firmware has no Brush border overload. */
    fun solidRim(glass: ResolvedGlass): Int = ColorMath.lerp(glass.rimTop, glass.rimBottom, 0.35f)

    fun sliderPaint(start: Int, end: Int, thumb: Int, settings: SliderSettings): SliderPaint {
        val (fillStart, fillEnd) = when (settings.fillStyle) {
            SliderFillStyle.STOCK -> start to end
            SliderFillStyle.GLASS_ACCENT ->
                ColorMath.withAlpha(end, LiquidGlassTokens.SLIDER_ACCENT_START_ALPHA) to
                    ColorMath.withAlpha(end, LiquidGlassTokens.SLIDER_ACCENT_END_ALPHA)
            SliderFillStyle.IOS_MONO ->
                ColorMath.withAlpha(LiquidGlassTokens.IOS_MONO_FILL_START, LiquidGlassTokens.SLIDER_MONO_START_ALPHA) to
                    ColorMath.withAlpha(LiquidGlassTokens.IOS_MONO_FILL_END, LiquidGlassTokens.SLIDER_MONO_END_ALPHA)
        }
        return SliderPaint(fillStart, fillEnd, if (settings.showThumb) thumb else ColorMath.TRANSPARENT)
    }

    /**
     * Notification background tint. `0` means "no tint" in One UI (default card color), which
     * becomes the neutral notification glass. Colorized notifications keep their hue when
     * [keepColorized] is set. The alpha One UI animates into the tint is preserved.
     */
    fun notificationTint(original: Int, glass: ResolvedGlass, keepColorized: Boolean, contrast: ContrastLevel): Int {
        val alphaFactor = if (original == 0) 1f else ColorMath.alphaFraction(original)
        if (original != 0 && keepColorized && isAccent(ColorMath.opaque(original))) {
            val tint = ColorMath.opaque(original)
            val alpha = ContrastSolver.alphaKeepingBothForegrounds(
                tint, glass.fillAlpha, contrast.textRatio, LiquidGlassTokens.MAX_ALPHA,
            )
            return ColorMath.withAlpha(tint, alpha * alphaFactor)
        }
        return ColorMath.scaleAlpha(glass.fillBottom, alphaFactor)
    }

    /**
     * Scales a notification corner radius. Zero stays zero (grouped cards join flush), radii never
     * shrink, and growth stops at [maxRadiusPx].
     */
    fun scaledRadius(original: Float, scalePercent: Int, maxRadiusPx: Float): Float {
        if (original <= 0f) return 0f
        val scaled = min(original * scalePercent / 100f, maxRadiusPx)
        return max(original, scaled)
    }
}
