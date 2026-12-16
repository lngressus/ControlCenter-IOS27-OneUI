package io.github.ios27cc.core.design

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Color helpers on packed sRGB ARGB integers (the format of android.graphics.Color).
 *
 * Contrast math follows WCAG 2.2: relative luminance from linearised sRGB channels and the ratio
 * (L1 + 0.05) / (L2 + 0.05) with L1 the lighter color.
 */
object ColorMath {
    fun alpha(argb: Int): Int = (argb ushr 24) and 0xFF
    fun red(argb: Int): Int = (argb shr 16) and 0xFF
    fun green(argb: Int): Int = (argb shr 8) and 0xFF
    fun blue(argb: Int): Int = argb and 0xFF

    fun argb(alpha: Int, red: Int, green: Int, blue: Int): Int =
        (alpha.coerceIn(0, 255) shl 24) or
            (red.coerceIn(0, 255) shl 16) or
            (green.coerceIn(0, 255) shl 8) or
            blue.coerceIn(0, 255)

    /** Replaces the alpha channel; [alpha] is 0..1. */
    fun withAlpha(argb: Int, alpha: Float): Int =
        argb(toByte(alpha), red(argb), green(argb), blue(argb))

    /** Multiplies the existing alpha channel by [factor] (0..1). */
    fun scaleAlpha(argb: Int, factor: Float): Int =
        argb((alpha(argb) * factor.coerceIn(0f, 1f)).roundToInt(), red(argb), green(argb), blue(argb))

    fun opaque(argb: Int): Int = argb or (0xFF shl 24)

    fun alphaFraction(argb: Int): Float = alpha(argb) / 255f

    private fun toByte(fraction: Float): Int = (fraction.coerceIn(0f, 1f) * 255f).roundToInt()

    private fun linearChannel(channel: Int): Double {
        val s = channel / 255.0
        return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    /** WCAG relative luminance of the color's RGB channels (alpha is ignored). */
    fun relativeLuminance(argb: Int): Double =
        0.2126 * linearChannel(red(argb)) +
            0.7152 * linearChannel(green(argb)) +
            0.0722 * linearChannel(blue(argb))

    /**
     * Source-over compositing of [top] over [bottom]. The result keeps the combined alpha, so an
     * opaque [bottom] always produces an opaque result.
     */
    fun compositeOver(top: Int, bottom: Int): Int {
        val ta = alpha(top) / 255.0
        val ba = alpha(bottom) / 255.0
        val outA = ta + ba * (1.0 - ta)
        if (outA <= 0.0) return 0
        fun channel(t: Int, b: Int): Int = ((t * ta + b * ba * (1.0 - ta)) / outA).roundToInt()
        return argb(
            (outA * 255.0).roundToInt(),
            channel(red(top), red(bottom)),
            channel(green(top), green(bottom)),
            channel(blue(top), blue(bottom)),
        )
    }

    /**
     * WCAG contrast ratio of [foreground] drawn over [background]. A translucent foreground is
     * composited over the background first; the background is treated as opaque.
     */
    fun contrastRatio(foreground: Int, background: Int): Double {
        val bg = opaque(background)
        val fg = compositeOver(foreground, bg)
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    /** Linear interpolation of every channel including alpha; [t] is 0..1. */
    fun lerp(from: Int, to: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        fun mix(a: Int, b: Int): Int = (a + (b - a) * f).roundToInt()
        return argb(
            mix(alpha(from), alpha(to)),
            mix(red(from), red(to)),
            mix(green(from), green(to)),
            mix(blue(from), blue(to)),
        )
    }

    /** HSV saturation 0..1; grays (including white and black) return 0. */
    fun saturation(argb: Int): Float {
        val r = red(argb)
        val g = green(argb)
        val b = blue(argb)
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        return if (maxC == 0) 0f else (maxC - minC).toFloat() / maxC
    }

    /** True when white text reads better on this color than black text. */
    fun prefersLightForeground(argb: Int): Boolean {
        val bg = opaque(argb)
        return contrastRatio(WHITE, bg) >= contrastRatio(BLACK, bg)
    }

    fun approxEquals(a: Double, b: Double, tolerance: Double = 0.01): Boolean = abs(a - b) <= tolerance

    /** Formats as #AARRGGBB (upper case). */
    fun toHex(argb: Int): String = "#%08X".format(argb)

    /** Parses #RRGGBB or #AARRGGBB; returns null for any other input. */
    fun parseHex(text: String): Int? {
        val body = text.trim().removePrefix("#")
        if (body.length != 6 && body.length != 8) return null
        if (!body.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        val value = body.toLong(16)
        return if (body.length == 6) (0xFF000000L or value).toInt() else value.toInt()
    }

    const val WHITE: Int = -0x1
    const val BLACK: Int = -0x1000000
    const val TRANSPARENT: Int = 0
}
