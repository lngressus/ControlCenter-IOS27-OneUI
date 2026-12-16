package io.github.ios27cc.core.capability

import io.github.ios27cc.core.flags.FeatureFlags
import io.github.ios27cc.core.flags.FeatureReason
import io.github.ios27cc.core.settings.ControlCenterSettings
import io.github.ios27cc.core.settings.NotificationSettings
import io.github.ios27cc.core.settings.PanelSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilityAndFlagsTest {

    private val target = DeviceProfile(
        manufacturer = "samsung",
        model = "SM-A566E",
        device = "a56x",
        sdkInt = 37,
        oneUiVersion = 90000,
        buildIncremental = "A566EXXUEDZJ1",
        buildDisplay = "BP2A.250605.031.A3.A566EXXUEDZJ1",
        fingerprint = "samsung/a56xnseea/a56x:17/BP2A/A566EXXUEDZJ1:user/release-keys",
    )

    private fun probes(status: (HookPoint) -> ProbeStatus = { ProbeStatus.FOUND }) =
        HookPoint.entries.associateWith { ProbeResult(it, status(it)) }

    @Test
    fun targetFirmwareWithEverySignature() {
        val report = CapabilityDetector.detect(target, probes())
        assertEquals(SupportLevel.TARGET_FIRMWARE, report.supportLevel)
        assertEquals(Feature.entries.toSet(), report.availableFeatures)
        assertTrue(report.missingByFeature.isEmpty())
    }

    @Test
    fun otherSamsungOneUi9IsCompatible() {
        val s25 = target.copy(model = "SM-S931B", buildIncremental = "S931BXXU9ZZZ1", buildDisplay = "S931BXXU9ZZZ1", oneUiVersion = 90100)
        assertEquals(SupportLevel.COMPATIBLE, CapabilityDetector.detect(s25, probes()).supportLevel)
    }

    @Test
    fun deviceGateRejectsNonSamsungOlderOneUiAndOlderAndroid() {
        assertEquals(SupportLevel.UNSUPPORTED, CapabilityDetector.evaluateDevice(target.copy(manufacturer = "Google")))
        assertEquals(SupportLevel.UNSUPPORTED, CapabilityDetector.evaluateDevice(target.copy(oneUiVersion = 80000)))
        assertEquals(SupportLevel.UNSUPPORTED, CapabilityDetector.evaluateDevice(target.copy(oneUiVersion = null)))
        assertEquals(SupportLevel.UNSUPPORTED, CapabilityDetector.evaluateDevice(target.copy(sdkInt = 36)))
        val report = CapabilityDetector.detect(target.copy(sdkInt = 36), probes())
        assertTrue(report.availableFeatures.isEmpty())
    }

    @Test
    fun missingGradientHelpersOnlyDisableGradients() {
        val gradientHelpers = setOf(
            HookPoint.COMPOSE_LINEAR_GRADIENT,
            HookPoint.COMPOSE_LINEAR_GRADIENT_DEFAULT,
            HookPoint.COMPOSE_VERTICAL_GRADIENT_DEFAULT,
        )
        val report = CapabilityDetector.detect(
            target,
            probes { if (it in gradientHelpers) ProbeStatus.MISSING_MEMBER else ProbeStatus.FOUND },
        )
        assertEquals(SupportLevel.PARTIAL, report.supportLevel)
        assertFalse(report.isAvailable(Feature.QS_BRUSH_GRADIENTS))
        assertTrue(report.isAvailable(Feature.QS_GLASS_SURFACES))
        assertEquals(gradientHelpers, report.missingByFeature.getValue(Feature.QS_BRUSH_GRADIENTS).toSet())
    }

    @Test
    fun oneGradientHelperIsEnoughAndRelocatedCounts() {
        val report = CapabilityDetector.detect(
            target,
            probes {
                when (it) {
                    HookPoint.COMPOSE_LINEAR_GRADIENT, HookPoint.COMPOSE_VERTICAL_GRADIENT_DEFAULT -> ProbeStatus.MISSING_MEMBER
                    HookPoint.COMPOSE_LINEAR_GRADIENT_DEFAULT -> ProbeStatus.RELOCATED
                    else -> ProbeStatus.FOUND
                }
            },
        )
        assertTrue(report.isAvailable(Feature.QS_BRUSH_GRADIENTS))
        assertEquals(SupportLevel.TARGET_FIRMWARE, report.supportLevel)
    }

    @Test
    fun noCoreFeatureMeansUnsupported() {
        val report = CapabilityDetector.detect(
            target,
            probes {
                if (it == HookPoint.QS_BOX_WITH_OUTLINE || it == HookPoint.NOTIF_BG_SET_TINT) ProbeStatus.MISSING_CLASS
                else ProbeStatus.FOUND
            },
        )
        assertEquals(SupportLevel.UNSUPPORTED, report.supportLevel)
        assertTrue(report.availableFeatures.isEmpty())
    }

    @Test
    fun featureReasonsFollowPrecedence() {
        val capability = CapabilityDetector.detect(target, probes())
        val settings = ControlCenterSettings.DEFAULT

        val killed = FeatureFlags.resolve(settings, capability, killSwitch = true, safeMode = true)
        assertTrue(killed.decisions.values.all { it.reason == FeatureReason.KILL_SWITCH })

        val safe = FeatureFlags.resolve(settings, capability, killSwitch = false, safeMode = true)
        assertTrue(safe.decisions.values.all { it.reason == FeatureReason.SAFE_MODE })

        val unknownDevice = FeatureFlags.resolve(settings, null, killSwitch = false, safeMode = false)
        assertTrue(unknownDevice.decisions.values.all { it.reason == FeatureReason.UNSUPPORTED_DEVICE })

        val moduleOff = FeatureFlags.resolve(settings.copy(enabled = false), capability, killSwitch = false, safeMode = false)
        assertTrue(moduleOff.decisions.values.all { it.reason == FeatureReason.MODULE_DISABLED })
        assertFalse(moduleOff.anyEnabled)

        val normal = FeatureFlags.resolve(settings, capability, killSwitch = false, safeMode = false)
        assertTrue(normal.isEnabled(Feature.QS_GLASS_SURFACES))
        // Default keeps One UI's see-through fade, so the control is off by user choice.
        assertEquals(FeatureReason.DISABLED_BY_USER, normal.decisions.getValue(Feature.QS_SEE_THROUGH_CONTROL).reason)

        val failing = FeatureFlags.resolve(
            settings, capability, killSwitch = false, safeMode = false, runtimeDisabled = setOf(Feature.NOTIFICATION_RIM),
        )
        assertEquals(FeatureReason.RUNTIME_FAILURE, failing.decisions.getValue(Feature.NOTIFICATION_RIM).reason)
    }

    @Test
    fun userChoicesMapToFeatures() {
        val capability = CapabilityDetector.detect(target, probes())
        val settings = ControlCenterSettings.DEFAULT.copy(
            notifications = NotificationSettings(cornerScalePercent = 100, rimEnabled = false),
            panel = PanelSettings(seeThroughEnabled = false),
        )
        val flags = FeatureFlags.resolve(settings, capability, killSwitch = false, safeMode = false)
        assertTrue(flags.isEnabled(Feature.NOTIFICATION_GLASS))
        assertFalse(flags.isEnabled(Feature.NOTIFICATION_CORNERS))
        assertFalse(flags.isEnabled(Feature.NOTIFICATION_RIM))
        assertTrue(flags.isEnabled(Feature.QS_SEE_THROUGH_CONTROL))
    }

    @Test
    fun missingSignatureWinsOverUserChoice() {
        val capability = CapabilityDetector.detect(
            target, probes { if (it == HookPoint.QS_SLIDER_TRACK_DRAW) ProbeStatus.SIGNATURE_MISMATCH else ProbeStatus.FOUND },
        )
        val flags = FeatureFlags.resolve(ControlCenterSettings.DEFAULT, capability, killSwitch = false, safeMode = false)
        assertEquals(FeatureReason.MISSING_SIGNATURE, flags.decisions.getValue(Feature.QS_SLIDER_STYLE).reason)
    }

    @Test
    fun mangledNamesReduceToTheirBase() {
        assertEquals("BoxWithOutline", MangledName.baseName("BoxWithOutline-8QY48No"))
        assertEquals("RoundIcon", MangledName.baseName("RoundIcon-It-hVyY"))
        assertEquals("verticalGradient\$default", MangledName.baseName("verticalGradient-8A-3gB4\$default"))
        assertEquals("background", MangledName.baseName("background-bw27NRU"))
        assertEquals("IconTextTileBackground", MangledName.baseName("IconTextTileBackground"))
        assertFalse(MangledName.isMangled("setTint"))
        assertEquals("Box-WithOutline", MangledName.baseName("Box-WithOutline-8QY48No"))
    }

    @Test
    fun noHookPointTouchesShadeGestures() {
        // One UI's split shade (swipe on the right = quick settings, on the left = notifications)
        // must stay stock, so the registry may never target input or shade-mode code.
        val forbidden = listOf("touch", "gesture", "swipe", "fling", "intercept", "shademode", "dualshade", "motionevent")
        for (point in HookPoint.entries) {
            val text = (point.className + "#" + point.memberName + point.parameterTypes.joinToString()).lowercase()
            for (word in forbidden) {
                assertFalse("$point references $word", text.contains(word))
            }
        }
    }

    @Test
    fun oneUiVersionParsing() {
        assertEquals(90000, DeviceProfile.parseOneUiVersion("90000"))
        assertEquals(null, DeviceProfile.parseOneUiVersion(""))
        assertEquals(null, DeviceProfile.parseOneUiVersion("abc"))
        assertEquals("9.1", target.copy(oneUiVersion = 90100).oneUiLabel)
    }
}
