package io.github.ios27cc.core.design

import io.github.ios27cc.core.settings.ContrastLevel
import io.github.ios27cc.core.settings.ControlCenterSettings
import io.github.ios27cc.core.settings.TintPreset
import kotlin.math.max
import kotlin.math.min

/**
 * One fully resolved glass material for one theme.
 *
 * [fillTop] and [fillBottom] are the gradient end points (equal when gradients are off). The
 * contrast guarantee is measured on [fillBottom], the more transparent end.
 */
data class ResolvedGlass(
    val isDark: Boolean,
    val baseTint: Int,
    val fillAlpha: Float,
    val fillTop: Int,
    val fillBottom: Int,
    val rimTop: Int,
    val rimBottom: Int,
    val rimWidthDp: Float,
    /** Label color SystemUI uses in this theme. */
    val foreground: Int,
    /** Brightest (dark theme) or darkest (light theme) backdrop the glass is assumed to sit on. */
    val worstBackdrop: Int,
    val contrastTarget: Double,
    val achievedContrast: Double,
    /** Opacity was raised above the requested value to reach [contrastTarget]. */
    val opacityRaised: Boolean,
    /** The tint itself was darkened or lightened because opacity alone could not reach the target. */
    val tintAdjusted: Boolean,
) {
    val meetsTarget: Boolean get() = achievedContrast + 1e-9 >= contrastTarget
}

/** Glass for quick settings and notifications, for both themes. */
data class ResolvedTokens(
    val panelDark: ResolvedGlass,
    val panelLight: ResolvedGlass,
    val notificationDark: ResolvedGlass,
    val notificationLight: ResolvedGlass,
) {
    fun panel(isDark: Boolean): ResolvedGlass = if (isDark) panelDark else panelLight
    fun notification(isDark: Boolean): ResolvedGlass = if (isDark) notificationDark else notificationLight
}

/**
 * Liquid Glass design tokens. Every number used to draw glass lives here so the app preview, the
 * documentation (docs/DESIGN_SYSTEM.md) and SystemUI agree.
 */
object LiquidGlassTokens {
    const val MIN_ALPHA = 0.08f
    const val MAX_ALPHA = 0.96f
    const val REDUCED_TRANSPARENCY_ALPHA = 0.92f
    const val GRADIENT_TOP_ALPHA_FACTOR = 1.18f
    const val GRADIENT_BOTTOM_ALPHA_FACTOR = 0.90f
    const val GRADIENT_TOP_LIGHTEN = 0.06f
    const val ACCENT_MIN_ALPHA = 0.55f
    const val ACCENT_TOP_LIGHTEN = 0.10f
    const val RIM_BOOST_FACTOR = 1.6f
    const val NOTIFICATION_MAX_RADIUS_DP = 40f
    const val ACCENT_SATURATION_THRESHOLD = 0.35f

    /** Backdrops used for worst-case contrast: a pale wallpaper under One UI's dim, and a dark one. */
    const val WORST_BACKDROP_FOR_LIGHT_TEXT: Int = 0xFF8E8E93.toInt()
    const val WORST_BACKDROP_FOR_DARK_TEXT: Int = 0xFF636366.toInt()

    const val IOS_MONO_FILL_START: Int = 0xFFE5E5EA.toInt()
    const val IOS_MONO_FILL_END: Int = 0xFFFFFFFF.toInt()
    const val SLIDER_ACCENT_START_ALPHA = 0.70f
    const val SLIDER_ACCENT_END_ALPHA = 0.96f
    const val SLIDER_MONO_START_ALPHA = 0.86f
    const val SLIDER_MONO_END_ALPHA = 0.97f

    fun baseTint(preset: TintPreset, customTint: Int, isDark: Boolean): Int = when (preset) {
        TintPreset.CLEAR -> if (isDark) 0xFF48484A.toInt() else 0xFFFFFFFF.toInt()
        TintPreset.FROST -> if (isDark) 0xFF2C2C2E.toInt() else 0xFFF2F2F7.toInt()
        TintPreset.GRAPHITE -> if (isDark) 0xFF1C1C1E.toInt() else 0xFFD1D1D6.toInt()
        TintPreset.CUSTOM -> ColorMath.opaque(customTint)
    }

    fun opacityMultiplier(preset: TintPreset): Float = when (preset) {
        TintPreset.CLEAR -> 0.75f
        TintPreset.FROST -> 1.0f
        TintPreset.GRAPHITE -> 1.15f
        TintPreset.CUSTOM -> 1.0f
    }

    fun foregroundFor(isDark: Boolean): Int = if (isDark) ColorMath.WHITE else ColorMath.BLACK

    fun worstBackdropFor(foreground: Int): Int =
        if (ColorMath.relativeLuminance(foreground) > 0.5) WORST_BACKDROP_FOR_LIGHT_TEXT else WORST_BACKDROP_FOR_DARK_TEXT

    fun resolve(settings: ControlCenterSettings): ResolvedTokens {
        val glass = settings.glass
        val a11y = settings.accessibility
        val panelAlpha = glass.opacityPercent / 100f * opacityMultiplier(glass.tintPreset)
        val notificationAlpha = settings.notifications.opacityPercent / 100f
        fun panel(isDark: Boolean) = resolveSurface(
            baseTint = baseTint(glass.tintPreset, glass.customTintArgb, isDark),
            requestedAlpha = panelAlpha,
            isDark = isDark,
            contrast = a11y.contrastLevel,
            gradient = glass.gradientBrush,
            reduceTransparency = a11y.reduceTransparency,
            rimIntensity = glass.rimIntensityPercent / 100f,
            rimWidthDp = glass.rimWidthDp,
            boostRim = a11y.boostRimContrast,
        )
        fun notification(isDark: Boolean) = resolveSurface(
            baseTint = baseTint(glass.tintPreset, glass.customTintArgb, isDark),
            requestedAlpha = notificationAlpha,
            isDark = isDark,
            contrast = a11y.contrastLevel,
            gradient = false,
            reduceTransparency = a11y.reduceTransparency,
            rimIntensity = glass.rimIntensityPercent / 100f,
            rimWidthDp = glass.rimWidthDp,
            boostRim = a11y.boostRimContrast,
        )
        return ResolvedTokens(panel(true), panel(false), notification(true), notification(false))
    }

    fun resolveSurface(
        baseTint: Int,
        requestedAlpha: Float,
        isDark: Boolean,
        contrast: ContrastLevel,
        gradient: Boolean,
        reduceTransparency: Boolean,
        rimIntensity: Float,
        rimWidthDp: Float,
        boostRim: Boolean,
    ): ResolvedGlass {
        val foreground = foregroundFor(isDark)
        val backdrop = worstBackdropFor(foreground)
        val target = contrast.textRatio
        var alpha = requestedAlpha.coerceIn(MIN_ALPHA, MAX_ALPHA)
        if (reduceTransparency) alpha = max(alpha, REDUCED_TRANSPARENCY_ALPHA)
        val bottomFactor = if (gradient) GRADIENT_BOTTOM_ALPHA_FACTOR else 1f

        var tint = ColorMath.opaque(baseTint)
        var tintAdjusted = false
        var solved = ContrastSolver.minimumAlpha(foreground, tint, alpha * bottomFactor, backdrop, target, MAX_ALPHA)
        val towards = if (isDark) ColorMath.BLACK else ColorMath.WHITE
        var step = 0
        while (solved == null && step < 10) {
            step++
            tint = ColorMath.lerp(ColorMath.opaque(baseTint), towards, step / 10f)
            tintAdjusted = true
            solved = ContrastSolver.minimumAlpha(foreground, tint, alpha * bottomFactor, backdrop, target, MAX_ALPHA)
        }
        val bottomAlpha = solved ?: MAX_ALPHA
        val opacityRaised = bottomAlpha > alpha * bottomFactor + 1e-4f
        val effectiveAlpha = if (opacityRaised) bottomAlpha / bottomFactor else alpha
        val fillBottom = ColorMath.withAlpha(tint, bottomAlpha)
        val fillTop = if (gradient) {
            ColorMath.withAlpha(
                ColorMath.lerp(tint, ColorMath.WHITE, GRADIENT_TOP_LIGHTEN),
                min(effectiveAlpha * GRADIENT_TOP_ALPHA_FACTOR, MAX_ALPHA),
            )
        } else {
            fillBottom
        }

        val boost = if (boostRim) RIM_BOOST_FACTOR else 1f
        val intensity = rimIntensity.coerceIn(0f, 1f)
        val rimTop = ColorMath.withAlpha(ColorMath.WHITE, min(1f, intensity * (if (isDark) 0.60f else 0.90f) * boost))
        val rimBottom = if (isDark) {
            ColorMath.withAlpha(ColorMath.WHITE, min(1f, intensity * 0.14f * boost))
        } else {
            ColorMath.withAlpha(ColorMath.BLACK, min(1f, intensity * 0.08f * boost))
        }
        val achieved = ColorMath.contrastRatio(foreground, ColorMath.compositeOver(fillBottom, backdrop))
        return ResolvedGlass(
            isDark = isDark,
            baseTint = tint,
            fillAlpha = effectiveAlpha.coerceIn(MIN_ALPHA, MAX_ALPHA),
            fillTop = fillTop,
            fillBottom = fillBottom,
            rimTop = rimTop,
            rimBottom = rimBottom,
            rimWidthDp = rimWidthDp,
            foreground = foreground,
            worstBackdrop = backdrop,
            contrastTarget = target,
            achievedContrast = achieved,
            opacityRaised = opacityRaised,
            tintAdjusted = tintAdjusted,
        )
    }
}

object ContrastSolver {
    /** Contrast of [foreground] on [tint] at [alpha] composited over an opaque [backdrop]. */
    fun contrastOnGlass(foreground: Int, tint: Int, alpha: Float, backdrop: Int): Double =
        ColorMath.contrastRatio(
            foreground,
            ColorMath.compositeOver(ColorMath.withAlpha(tint, alpha), ColorMath.opaque(backdrop)),
        )

    /**
     * Smallest alpha in [startAlpha]..[maxAlpha] (1/100 steps) at which [foreground] reaches
     * [target] contrast, or null when even [maxAlpha] is not enough.
     */
    fun minimumAlpha(
        foreground: Int,
        tint: Int,
        startAlpha: Float,
        backdrop: Int,
        target: Double,
        maxAlpha: Float,
    ): Float? {
        var hundredths = (startAlpha.coerceIn(0f, 1f) * 100f).toInt()
        val maxHundredths = (maxAlpha.coerceIn(0f, 1f) * 100f).toInt()
        if (contrastOnGlass(foreground, tint, startAlpha, backdrop) >= target) return startAlpha
        while (hundredths < maxHundredths) {
            hundredths++
            val alpha = hundredths / 100f
            if (contrastOnGlass(foreground, tint, alpha, backdrop) >= target) return alpha
        }
        return null
    }

    /**
     * Alpha for a translucent colored surface whose label color is unknown (SystemUI picks it).
     * Both white and black labels keep at least [target] contrast, or [STOCK_RETENTION] of the
     * contrast they had on the opaque color when the stock design itself was below [target], each
     * measured on its own worst-case backdrop.
     */
    fun alphaKeepingBothForegrounds(tint: Int, startAlpha: Float, target: Double, maxAlpha: Float): Float {
        val opaqueTint = ColorMath.opaque(tint)
        val required = listOf(ColorMath.WHITE, ColorMath.BLACK).map { foreground ->
            val goal = min(target, ColorMath.contrastRatio(foreground, opaqueTint) * STOCK_RETENTION)
            minimumAlpha(
                foreground, opaqueTint, startAlpha, LiquidGlassTokens.worstBackdropFor(foreground), goal, maxAlpha,
            ) ?: maxAlpha
        }
        return required.max()
    }

    /** Share of the stock contrast a translucent version must keep when the stock color is below target. */
    const val STOCK_RETENTION = 0.95
}
