package io.github.ios27cc.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsValidatorTest {

    @Test
    fun defaultsAreInsideEveryRange() {
        val result = SettingsValidator.validate(ControlCenterSettings.DEFAULT)
        assertTrue(result.issues.toString(), result.isClean)
        assertEquals(ControlCenterSettings.DEFAULT, result.settings)
    }

    @Test
    fun numbersAreClampedOnBothSidesAndReported() {
        val input = ControlCenterSettings.DEFAULT.copy(
            glass = GlassSettings(opacityPercent = 5, rimIntensityPercent = 140),
            notifications = NotificationSettings(opacityPercent = 101, cornerScalePercent = 99),
            safety = SafetySettings(crashLoopThreshold = 1, crashLoopWindowSeconds = 9000, stableUptimeSeconds = 14),
        )
        val result = SettingsValidator.validate(input)
        assertEquals(10, result.settings.glass.opacityPercent)
        assertEquals(100, result.settings.glass.rimIntensityPercent)
        assertEquals(100, result.settings.notifications.opacityPercent)
        assertEquals(100, result.settings.notifications.cornerScalePercent)
        assertEquals(2, result.settings.safety.crashLoopThreshold)
        assertEquals(600, result.settings.safety.crashLoopWindowSeconds)
        assertEquals(15, result.settings.safety.stableUptimeSeconds)
        val paths = result.issues.filter { it.kind == IssueKind.OUT_OF_RANGE }.map { it.path }.toSet()
        assertEquals(
            setOf(
                "glass.opacityPercent", "glass.rimIntensityPercent", "notifications.opacityPercent",
                "notifications.cornerScalePercent", "safety.crashLoopThreshold",
                "safety.crashLoopWindowSeconds", "safety.stableUptimeSeconds",
            ),
            paths,
        )
    }

    @Test
    fun boundaryValuesAreAccepted() {
        val input = ControlCenterSettings.DEFAULT.copy(
            glass = GlassSettings(opacityPercent = 90, rimWidthDp = 3.0f),
            tiles = TileSettings(cornerPercent = 15),
        )
        assertTrue(SettingsValidator.validate(input).isClean)
    }

    @Test
    fun customTintLosesTransparency() {
        val input = ControlCenterSettings.DEFAULT.copy(glass = GlassSettings(customTintArgb = 0x402C3E50))
        val result = SettingsValidator.validate(input)
        assertEquals(0xFF2C3E50.toInt(), result.settings.glass.customTintArgb)
        assertEquals(IssueKind.ALPHA_REMOVED, result.issues.single().kind)
    }

    @Test
    fun rimWidthIsClampedThenRoundedToOneDecimal() {
        val tooThin = SettingsValidator.validate(ControlCenterSettings.DEFAULT.copy(glass = GlassSettings(rimWidthDp = 0.27f)))
        assertEquals(0.5f, tooThin.settings.glass.rimWidthDp)

        val fractional = SettingsValidator.validate(ControlCenterSettings.DEFAULT.copy(glass = GlassSettings(rimWidthDp = 1.26f)))
        assertEquals(1.3f, fractional.settings.glass.rimWidthDp)
        assertEquals(IssueKind.ROUNDED, fractional.issues.single().kind)

        val nan = SettingsValidator.validate(ControlCenterSettings.DEFAULT.copy(glass = GlassSettings(rimWidthDp = Float.NaN)))
        assertEquals(GlassSettings().rimWidthDp, nan.settings.glass.rimWidthDp)
        assertEquals(IssueKind.INVALID_VALUE, nan.issues.single().kind)
    }
}
