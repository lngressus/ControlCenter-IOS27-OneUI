package io.github.ios27cc.core.settings

import io.github.ios27cc.core.design.ColorMath
import kotlin.math.roundToInt

enum class IssueKind {
    /** A number was outside its allowed range and was clamped. */
    OUT_OF_RANGE,

    /** A value had the wrong JSON type or an unknown enum name and the default was used. */
    INVALID_VALUE,

    /** A color carried transparency where an opaque color is required. */
    ALPHA_REMOVED,

    /** A float was rounded to the supported precision. */
    ROUNDED,
}

data class ValidationIssue(
    val path: String,
    val kind: IssueKind,
    val original: String,
    val applied: String,
)

data class ValidationResult(
    val settings: ControlCenterSettings,
    val issues: List<ValidationIssue>,
) {
    val isClean: Boolean get() = issues.isEmpty()
}

/** Allowed ranges. The app uses them for its sliders, the validator for clamping. */
object SettingsLimits {
    val GLASS_OPACITY = 10..90
    val RIM_INTENSITY = 0..100
    const val RIM_WIDTH_MIN = 0.5f
    const val RIM_WIDTH_MAX = 3.0f
    val TILE_CORNER_PERCENT = 15..50
    val NOTIFICATION_OPACITY = 40..100
    val NOTIFICATION_CORNER_SCALE = 100..200
    val CRASH_LOOP_THRESHOLD = 2..5
    val CRASH_LOOP_WINDOW_SECONDS = 30..600
    val STABLE_UPTIME_SECONDS = 15..300
}

/**
 * Produces a settings object in which every field is inside its documented range, reporting each
 * correction. Validation never fails: invalid input is repaired, so SystemUI always receives a
 * usable configuration.
 */
object SettingsValidator {

    fun validate(input: ControlCenterSettings): ValidationResult {
        val issues = mutableListOf<ValidationIssue>()

        fun clampInt(path: String, value: Int, range: IntRange): Int {
            val clamped = value.coerceIn(range)
            if (clamped != value) {
                issues += ValidationIssue(path, IssueKind.OUT_OF_RANGE, value.toString(), clamped.toString())
            }
            return clamped
        }

        fun clampRim(path: String, value: Float): Float {
            if (value.isNaN()) {
                val fallback = GlassSettings().rimWidthDp
                issues += ValidationIssue(path, IssueKind.INVALID_VALUE, value.toString(), fallback.toString())
                return fallback
            }
            val clamped = value.coerceIn(SettingsLimits.RIM_WIDTH_MIN, SettingsLimits.RIM_WIDTH_MAX)
            if (clamped != value) {
                issues += ValidationIssue(path, IssueKind.OUT_OF_RANGE, value.toString(), clamped.toString())
            }
            val rounded = (clamped * 10f).roundToInt() / 10f
            if (rounded != clamped) {
                issues += ValidationIssue(path, IssueKind.ROUNDED, clamped.toString(), rounded.toString())
            }
            return rounded
        }

        val glass = input.glass
        val customTint = if (ColorMath.alpha(glass.customTintArgb) != 0xFF) {
            val opaque = ColorMath.opaque(glass.customTintArgb)
            issues += ValidationIssue(
                "glass.customTint",
                IssueKind.ALPHA_REMOVED,
                ColorMath.toHex(glass.customTintArgb),
                ColorMath.toHex(opaque),
            )
            opaque
        } else {
            glass.customTintArgb
        }

        val validated = input.copy(
            glass = glass.copy(
                customTintArgb = customTint,
                opacityPercent = clampInt("glass.opacityPercent", glass.opacityPercent, SettingsLimits.GLASS_OPACITY),
                rimIntensityPercent = clampInt(
                    "glass.rimIntensityPercent",
                    glass.rimIntensityPercent,
                    SettingsLimits.RIM_INTENSITY,
                ),
                rimWidthDp = clampRim("glass.rimWidthDp", glass.rimWidthDp),
            ),
            tiles = input.tiles.copy(
                cornerPercent = clampInt(
                    "tiles.cornerPercent",
                    input.tiles.cornerPercent,
                    SettingsLimits.TILE_CORNER_PERCENT,
                ),
            ),
            notifications = input.notifications.copy(
                opacityPercent = clampInt(
                    "notifications.opacityPercent",
                    input.notifications.opacityPercent,
                    SettingsLimits.NOTIFICATION_OPACITY,
                ),
                cornerScalePercent = clampInt(
                    "notifications.cornerScalePercent",
                    input.notifications.cornerScalePercent,
                    SettingsLimits.NOTIFICATION_CORNER_SCALE,
                ),
            ),
            safety = input.safety.copy(
                crashLoopThreshold = clampInt(
                    "safety.crashLoopThreshold",
                    input.safety.crashLoopThreshold,
                    SettingsLimits.CRASH_LOOP_THRESHOLD,
                ),
                crashLoopWindowSeconds = clampInt(
                    "safety.crashLoopWindowSeconds",
                    input.safety.crashLoopWindowSeconds,
                    SettingsLimits.CRASH_LOOP_WINDOW_SECONDS,
                ),
                stableUptimeSeconds = clampInt(
                    "safety.stableUptimeSeconds",
                    input.safety.stableUptimeSeconds,
                    SettingsLimits.STABLE_UPTIME_SECONDS,
                ),
            ),
        )
        return ValidationResult(validated, issues)
    }
}
