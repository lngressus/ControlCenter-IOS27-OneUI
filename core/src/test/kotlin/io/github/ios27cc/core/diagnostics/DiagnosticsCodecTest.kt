package io.github.ios27cc.core.diagnostics

import io.github.ios27cc.core.capability.DeviceProfile
import io.github.ios27cc.core.capability.Feature
import io.github.ios27cc.core.capability.HookPoint
import io.github.ios27cc.core.capability.ProbeResult
import io.github.ios27cc.core.capability.ProbeStatus
import io.github.ios27cc.core.capability.SupportLevel
import io.github.ios27cc.core.flags.FeatureDecision
import io.github.ios27cc.core.flags.FeatureReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsCodecTest {

    private val report = DiagnosticsReport(
        generatedAtEpochMs = 1_765_000_000_000L,
        moduleVersionName = "1.0.0",
        moduleVersionCode = 1L,
        processName = "com.android.systemui",
        frameworkName = "LSPosed",
        frameworkVersion = "2.0",
        frameworkVersionCode = 7000L,
        apiVersion = 102,
        remotePreferencesAvailable = true,
        device = DeviceProfile("samsung", "SM-A566E", "a56x", 37, 90000, "A566EXXUEDZJ1", "A566EXXUEDZJ1", "fp"),
        supportLevel = SupportLevel.PARTIAL,
        probes = listOf(
            ProbeResult(HookPoint.QS_BOX_WITH_OUTLINE, ProbeStatus.FOUND, "BoxWithOutline-8QY48No"),
            ProbeResult(HookPoint.COMPOSE_BORDER_BRUSH, ProbeStatus.MISSING_MEMBER),
        ),
        features = listOf(
            FeatureDecision(Feature.QS_GLASS_SURFACES, FeatureReason.ENABLED),
            FeatureDecision(Feature.NOTIFICATION_RIM, FeatureReason.RUNTIME_FAILURE),
        ),
        hooksInstalled = 12,
        hooksFailed = 1,
        fillStrategy = FillStrategy.LINEAR_GRADIENT_DEFAULT,
        rimStrategy = RimStrategy.SOLID_COLOR,
        killSwitch = false,
        guard = GuardSummary(safeMode = false, safeModeEntries = 1, recentStarts = 2, lastStartWallMs = 5L),
        settingsSourceSchema = 2,
        settingsIssueCount = 0,
        runtimeFailures = mapOf(Feature.NOTIFICATION_RIM to 5),
        contrast = ContrastSummary(4.5, 5.1, 6.2, 4.9, 7.3),
    )

    @Test
    fun reportRoundTrips() {
        assertEquals(report, DiagnosticsCodec.decode(DiagnosticsCodec.encode(report)))
        val noSettings = report.copy(settingsSourceSchema = null, device = report.device.copy(oneUiVersion = null))
        assertEquals(noSettings, DiagnosticsCodec.decode(DiagnosticsCodec.encode(noSettings)))
    }

    @Test
    fun unknownEntriesFromANewerModuleAreDropped() {
        val text = DiagnosticsCodec.encode(report)
            .replace("\"COMPOSE_BORDER_BRUSH\"", "\"SOMETHING_NEW\"")
            .replace("\"RUNTIME_FAILURE\"", "\"NEW_REASON\"")
        val decoded = DiagnosticsCodec.decode(text)!!
        assertEquals(listOf(HookPoint.QS_BOX_WITH_OUTLINE), decoded.probes.map { it.point })
        assertEquals(listOf(Feature.QS_GLASS_SURFACES), decoded.features.map { it.feature })
    }

    @Test
    fun untrustedInputIsRejected() {
        assertNull(DiagnosticsCodec.decode(null))
        assertNull(DiagnosticsCodec.decode("[]"))
        assertNull(DiagnosticsCodec.decode(DiagnosticsCodec.encode(report).replace("\"schemaVersion\":1", "\"schemaVersion\":2")))
        assertNull(DiagnosticsCodec.decode(DiagnosticsCodec.encode(report).replace("\"supportLevel\":\"PARTIAL\"", "\"supportLevel\":7")))
        assertNull(DiagnosticsCodec.decode("{\"schemaVersion\":1,\"pad\":\"" + "x".repeat(DiagnosticsCodec.MAX_BYTES) + "\"}"))
    }

    @Test
    fun plainTextNamesEveryProbe() {
        val text = DiagnosticsCodec.toPlainText(report)
        assertTrue(text.contains("QS_BOX_WITH_OUTLINE=FOUND BoxWithOutline-8QY48No"))
        assertTrue(text.contains("COMPOSE_BORDER_BRUSH=MISSING_MEMBER"))
        assertTrue(text.contains("oneUi=9.0"))
    }
}
