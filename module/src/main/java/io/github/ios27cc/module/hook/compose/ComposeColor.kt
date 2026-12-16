package io.github.ios27cc.module.hook.compose

/**
 * Conversions between packed ARGB ints and the `long` values Compose passes for inline classes.
 *
 * `androidx.compose.ui.graphics.Color` stores sRGB colors as `argb shl 32` with color space id 0
 * in the low 6 bits; `Offset` stores two raw float bit patterns.
 */
object ComposeColor {
    private const val COLOR_SPACE_MASK = 0x3FL

    /** Returns the ARGB int of an sRGB Compose color, or null for colors in other color spaces. */
    fun toArgbOrNull(value: Long): Int? =
        if (value and COLOR_SPACE_MASK == 0L) (value ushr 32).toInt() else null

    fun fromArgb(argb: Int): Long = (argb.toLong() and 0xFFFFFFFFL) shl 32

    fun packOffset(x: Float, y: Float): Long =
        (x.toRawBits().toLong() shl 32) or (y.toRawBits().toLong() and 0xFFFFFFFFL)

    /** `Color.Transparent`. */
    const val TRANSPARENT: Long = 0L
}
