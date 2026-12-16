package io.github.ios27cc.core.flags

import io.github.ios27cc.core.capability.CapabilityReport
import io.github.ios27cc.core.capability.Feature
import io.github.ios27cc.core.capability.SupportLevel
import io.github.ios27cc.core.settings.ControlCenterSettings
import io.github.ios27cc.core.settings.CornerStyle
import io.github.ios27cc.core.settings.SliderFillStyle

/** Why a feature is on or off, in precedence order (the first matching reason wins). */
enum class FeatureReason {
    KILL_SWITCH,
    SAFE_MODE,
    UNSUPPORTED_DEVICE,
    MISSING_SIGNATURE,
    MODULE_DISABLED,
    DISABLED_BY_USER,
    RUNTIME_FAILURE,
    ENABLED,
}

data class FeatureDecision(val feature: Feature, val reason: FeatureReason) {
    val enabled: Boolean get() = reason == FeatureReason.ENABLED
}

data class FeatureSet(val decisions: Map<Feature, FeatureDecision>) {
    fun isEnabled(feature: Feature): Boolean = decisions[feature]?.enabled == true
    val anyEnabled: Boolean get() = decisions.values.any { it.enabled }

    companion object {
        /** Everything off: used before settings are loaded and whenever SystemUI must stay stock. */
        fun allOff(reason: FeatureReason): FeatureSet =
            FeatureSet(Feature.entries.associateWith { FeatureDecision(it, reason) })
    }
}

/**
 * Combines user settings, device capability, safety state and runtime failures into one decision
 * per feature. Pure function: the module recomputes it whenever any input changes.
 */
object FeatureFlags {

    fun userWants(feature: Feature, settings: ControlCenterSettings): Boolean = when (feature) {
        Feature.QS_GLASS_SURFACES ->
            settings.tiles.enabled || settings.roundButtons.enabled ||
                settings.sliders.glassTrack || settings.modules.otherModulesGlass
        Feature.QS_BRUSH_GRADIENTS -> settings.glass.gradientBrush
        Feature.QS_TILE_CORNERS -> settings.tiles.enabled && settings.tiles.cornerStyle == CornerStyle.IOS_CONTINUOUS
        Feature.QS_SLIDER_STYLE -> settings.sliders.fillStyle != SliderFillStyle.STOCK || !settings.sliders.showThumb
        Feature.QS_SEE_THROUGH_CONTROL -> !settings.panel.seeThroughEnabled
        Feature.NOTIFICATION_GLASS -> settings.notifications.enabled
        Feature.NOTIFICATION_CORNERS ->
            settings.notifications.enabled && settings.notifications.cornerScalePercent != 100
        Feature.NOTIFICATION_RIM -> settings.notifications.enabled && settings.notifications.rimEnabled
    }

    fun resolve(
        settings: ControlCenterSettings,
        capability: CapabilityReport?,
        killSwitch: Boolean,
        safeMode: Boolean,
        runtimeDisabled: Set<Feature> = emptySet(),
    ): FeatureSet {
        val decisions = Feature.entries.associateWith { feature ->
            val reason = when {
                killSwitch -> FeatureReason.KILL_SWITCH
                safeMode -> FeatureReason.SAFE_MODE
                capability == null || capability.supportLevel == SupportLevel.UNSUPPORTED ->
                    FeatureReason.UNSUPPORTED_DEVICE
                !capability.isAvailable(feature) -> FeatureReason.MISSING_SIGNATURE
                !settings.enabled -> FeatureReason.MODULE_DISABLED
                !userWants(feature, settings) -> FeatureReason.DISABLED_BY_USER
                feature in runtimeDisabled -> FeatureReason.RUNTIME_FAILURE
                else -> FeatureReason.ENABLED
            }
            FeatureDecision(feature, reason)
        }
        return FeatureSet(decisions)
    }
}
