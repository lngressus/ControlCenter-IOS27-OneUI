package io.github.ios27cc.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SettingsCodecTest {

    private fun success(result: DecodeResult): DecodeResult.Success =
        result as? DecodeResult.Success ?: run {
            fail("Expected success, got $result")
            error("unreachable")
        }

    private fun failure(result: DecodeResult): DecodeError =
        (result as? DecodeResult.Failure)?.error ?: run {
            fail("Expected failure, got $result")
            error("unreachable")
        }

    @Test
    fun everyNonDefaultValueSurvivesARoundTrip() {
        val custom = ControlCenterSettings(
            enabled = false,
            glass = GlassSettings(TintPreset.CUSTOM, 0xFF123456.toInt(), 61, false, 12, 2.4f),
            tiles = TileSettings(false, ActiveTintMode.STOCK_ACCENT, CornerStyle.STOCK, 44),
            roundButtons = RoundButtonSettings(false, ActiveTintMode.STOCK_ACCENT),
            sliders = SliderSettings(false, SliderFillStyle.IOS_MONO, true),
            modules = ModuleSurfaceSettings(false),
            notifications = NotificationSettings(false, 55, 180, false, false),
            panel = PanelSettings(false),
            accessibility = AccessibilitySettings(ContrastLevel.AAA, true, true),
            safety = SafetySettings(4, 300, 120),
        )
        val decoded = success(SettingsCodec.decode(SettingsCodec.encode(custom, exportedAtEpochMs = 1L)))
        assertEquals(custom, decoded.settings)
        assertEquals(SettingsCodec.CURRENT_SCHEMA_VERSION, decoded.sourceSchemaVersion)
        assertFalse(decoded.migrated)
        assertTrue(decoded.issues.isEmpty())
    }

    @Test
    fun schemaOneDocumentIsMigratedFieldByField() {
        val v1 = """
            {"version":1,"enabled":true,"tint":"graphite","glassAlpha":0.42,"tileGlass":false,
             "sliderStyle":"white","notificationAlpha":0.6,"notificationRadiusScale":1.75,"seeThrough":false}
        """.trimIndent()
        val result = success(SettingsCodec.decode(v1))
        assertEquals(1, result.sourceSchemaVersion)
        assertTrue(result.migrated)
        val s = result.settings
        assertEquals(TintPreset.GRAPHITE, s.glass.tintPreset)
        assertEquals(42, s.glass.opacityPercent)
        assertFalse(s.tiles.enabled)
        assertFalse(s.roundButtons.enabled)
        assertEquals(SliderFillStyle.IOS_MONO, s.sliders.fillStyle)
        assertEquals(60, s.notifications.opacityPercent)
        assertEquals(175, s.notifications.cornerScalePercent)
        assertFalse(s.panel.seeThroughEnabled)
        // Fields schema 1 did not have keep their defaults.
        assertEquals(GlassSettings().rimIntensityPercent, s.glass.rimIntensityPercent)
        assertEquals(SafetySettings(), s.safety)
    }

    @Test
    fun migratedValuesAreValidatedLikeAnyOther() {
        val result = success(SettingsCodec.decode("""{"version":1,"glassAlpha":0.02,"notificationRadiusScale":3.0}"""))
        assertEquals(10, result.settings.glass.opacityPercent)
        assertEquals(200, result.settings.notifications.cornerScalePercent)
        assertEquals(2, result.issues.count { it.kind == IssueKind.OUT_OF_RANGE })
    }

    @Test
    fun malformedFieldsFallBackToDefaultsAndAreReported() {
        val doc = """
            {"format":"ios27cc-settings","schemaVersion":2,"settings":{
              "glass":{"opacityPercent":"40","tintPreset":"NEON","rimWidthDp":2},
              "tiles":{"cornerPercent":40.0},
              "sliders":"oops"}}
        """.trimIndent()
        val result = success(SettingsCodec.decode(doc))
        assertEquals(GlassSettings().opacityPercent, result.settings.glass.opacityPercent)
        assertEquals(GlassSettings().tintPreset, result.settings.glass.tintPreset)
        assertEquals(2.0f, result.settings.glass.rimWidthDp)
        assertEquals(40, result.settings.tiles.cornerPercent)
        assertEquals(SliderSettings(), result.settings.sliders)
        assertEquals(
            setOf("glass.opacityPercent", "glass.tintPreset", "sliders"),
            result.issues.filter { it.kind == IssueKind.INVALID_VALUE }.map { it.path }.toSet(),
        )
    }

    @Test
    fun documentsThatCannotBeTrustedAreRejected() {
        assertEquals(DecodeError.EMPTY, failure(SettingsCodec.decode("  ")))
        assertEquals(DecodeError.MALFORMED_JSON, failure(SettingsCodec.decode("{\"schemaVersion\":")))
        assertEquals(DecodeError.NOT_AN_OBJECT, failure(SettingsCodec.decode("[1,2]")))
        assertEquals(DecodeError.MISSING_SCHEMA_VERSION, failure(SettingsCodec.decode("{\"settings\":{}}")))
        assertEquals(
            DecodeError.UNSUPPORTED_SCHEMA_VERSION,
            failure(SettingsCodec.decode("{\"format\":\"ios27cc-settings\",\"schemaVersion\":3,\"settings\":{}}")),
        )
        assertEquals(DecodeError.UNSUPPORTED_SCHEMA_VERSION, failure(SettingsCodec.decode("{\"schemaVersion\":0}")))
        assertEquals(
            DecodeError.WRONG_FORMAT,
            failure(SettingsCodec.decode("{\"format\":\"other\",\"schemaVersion\":2,\"settings\":{}}")),
        )
        val huge = "{\"schemaVersion\":2,\"pad\":\"" + "x".repeat(SettingsCodec.MAX_DOCUMENT_BYTES) + "\"}"
        assertEquals(DecodeError.TOO_LARGE, failure(SettingsCodec.decode(huge)))
    }
}
