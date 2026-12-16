package io.github.ios27cc.core.settings

/** Base tint of the Liquid Glass material. */
enum class TintPreset { CLEAR, FROST, GRAPHITE, CUSTOM }

/** How an "on" (accent colored) tile or button is drawn. */
enum class ActiveTintMode {
    /** Keep One UI's opaque accent color. */
    STOCK_ACCENT,

    /** Keep the accent hue but make it translucent glass (alpha is raised until icons stay readable). */
    GLASS_ACCENT,
}

/** Corner geometry of quick settings tiles. */
enum class CornerStyle { STOCK, IOS_CONTINUOUS }

/** Fill of the brightness and volume sliders. */
enum class SliderFillStyle {
    STOCK,

    /** Accent gradient from translucent to solid. */
    GLASS_ACCENT,

    /** iOS style light monochrome fill. */
    IOS_MONO,
}

/** Minimum WCAG contrast enforced for text on glass surfaces. */
enum class ContrastLevel(val textRatio: Double, val iconRatio: Double) {
    AA(4.5, 3.0),
    AAA(7.0, 4.5),
}

data class GlassSettings(
    val tintPreset: TintPreset = TintPreset.FROST,
    /** Opaque ARGB used when [tintPreset] is [TintPreset.CUSTOM]. */
    val customTintArgb: Int = DEFAULT_CUSTOM_TINT,
    val opacityPercent: Int = 38,
    /** Draw fills and rims with firmware Compose Brush gradients instead of flat colors. */
    val gradientBrush: Boolean = true,
    val rimIntensityPercent: Int = 55,
    val rimWidthDp: Float = 1.0f,
) {
    companion object {
        const val DEFAULT_CUSTOM_TINT: Int = 0xFF2C3E50.toInt()
    }
}

data class TileSettings(
    val enabled: Boolean = true,
    val activeTint: ActiveTintMode = ActiveTintMode.GLASS_ACCENT,
    val cornerStyle: CornerStyle = CornerStyle.IOS_CONTINUOUS,
    val cornerPercent: Int = 28,
)

data class RoundButtonSettings(
    val enabled: Boolean = true,
    val activeTint: ActiveTintMode = ActiveTintMode.GLASS_ACCENT,
)

data class SliderSettings(
    val glassTrack: Boolean = true,
    val fillStyle: SliderFillStyle = SliderFillStyle.GLASS_ACCENT,
    val showThumb: Boolean = false,
)

/** Media placeholder card, quick control bar, SIM preference bar and tile box surfaces. */
data class ModuleSurfaceSettings(
    val otherModulesGlass: Boolean = true,
)

data class NotificationSettings(
    val enabled: Boolean = true,
    val opacityPercent: Int = 78,
    val cornerScalePercent: Int = 140,
    val rimEnabled: Boolean = true,
    val keepColorized: Boolean = true,
)

data class PanelSettings(
    /** Keep One UI's see-through fade while a slider is dragged. */
    val seeThroughEnabled: Boolean = true,
)

data class AccessibilitySettings(
    val contrastLevel: ContrastLevel = ContrastLevel.AA,
    val reduceTransparency: Boolean = false,
    val boostRimContrast: Boolean = false,
)

data class SafetySettings(
    /** SystemUI starts inside [crashLoopWindowSeconds] that switch the module to safe mode. */
    val crashLoopThreshold: Int = 3,
    val crashLoopWindowSeconds: Int = 120,
    /** Uptime after which SystemUI counts as stable and the start history is cleared. */
    val stableUptimeSeconds: Int = 45,
)

/** Complete user configuration. Instances are produced by [SettingsValidator] or the defaults. */
data class ControlCenterSettings(
    val enabled: Boolean = true,
    val glass: GlassSettings = GlassSettings(),
    val tiles: TileSettings = TileSettings(),
    val roundButtons: RoundButtonSettings = RoundButtonSettings(),
    val sliders: SliderSettings = SliderSettings(),
    val modules: ModuleSurfaceSettings = ModuleSurfaceSettings(),
    val notifications: NotificationSettings = NotificationSettings(),
    val panel: PanelSettings = PanelSettings(),
    val accessibility: AccessibilitySettings = AccessibilitySettings(),
    val safety: SafetySettings = SafetySettings(),
) {
    companion object {
        val DEFAULT = ControlCenterSettings()
    }
}
