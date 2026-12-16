package io.github.ios27cc.core.diagnostics

import io.github.ios27cc.core.capability.DeviceProfile
import io.github.ios27cc.core.capability.Feature
import io.github.ios27cc.core.capability.HookPoint
import io.github.ios27cc.core.capability.ProbeResult
import io.github.ios27cc.core.capability.ProbeStatus
import io.github.ios27cc.core.capability.SupportLevel
import io.github.ios27cc.core.flags.FeatureDecision
import io.github.ios27cc.core.flags.FeatureReason
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** How quick settings fills are drawn on this firmware. */
enum class FillStrategy { LINEAR_GRADIENT, LINEAR_GRADIENT_DEFAULT, VERTICAL_GRADIENT_DEFAULT, SOLID_COLOR, UNAVAILABLE }

/** How quick settings rims are drawn on this firmware. */
enum class RimStrategy { BRUSH_BORDER, BORDER_STROKE, SOLID_COLOR, UNAVAILABLE }

data class GuardSummary(
    val safeMode: Boolean,
    val safeModeEntries: Int,
    val recentStarts: Int,
    val lastStartWallMs: Long,
)

data class ContrastSummary(
    val target: Double,
    val panelDark: Double,
    val panelLight: Double,
    val notificationDark: Double,
    val notificationLight: Double,
)

/** Snapshot SystemUI sends to the app after startup, after each settings change and on request. */
data class DiagnosticsReport(
    val generatedAtEpochMs: Long,
    val moduleVersionName: String,
    val moduleVersionCode: Long,
    val processName: String,
    val frameworkName: String,
    val frameworkVersion: String,
    val frameworkVersionCode: Long,
    val apiVersion: Int,
    val remotePreferencesAvailable: Boolean,
    val device: DeviceProfile,
    val supportLevel: SupportLevel,
    val probes: List<ProbeResult>,
    val features: List<FeatureDecision>,
    val hooksInstalled: Int,
    val hooksFailed: Int,
    val fillStrategy: FillStrategy,
    val rimStrategy: RimStrategy,
    val killSwitch: Boolean,
    val guard: GuardSummary,
    /** Schema of the stored settings document, or null when none is stored and defaults apply. */
    val settingsSourceSchema: Int?,
    val settingsIssueCount: Int,
    val runtimeFailures: Map<Feature, Int>,
    val contrast: ContrastSummary,
)

object DiagnosticsCodec {
    const val SCHEMA_VERSION = 1
    const val MAX_BYTES = 48 * 1024

    private val json = Json

    fun encode(report: DiagnosticsReport): String = json.encodeToString(JsonObject.serializer(), toJson(report))

    /** Returns null for oversized, malformed or incompatible input. */
    fun decode(text: String?): DiagnosticsReport? {
        if (text.isNullOrBlank() || text.toByteArray(Charsets.UTF_8).size > MAX_BYTES) return null
        val root = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (_: IllegalArgumentException) {
            null
        } ?: return null
        if (root.int("schemaVersion") != SCHEMA_VERSION) return null
        return try {
            fromJson(root)
        } catch (_: IllegalStateException) {
            null
        }
    }

    private fun toJson(r: DiagnosticsReport): JsonObject = buildJsonObject {
        put("schemaVersion", SCHEMA_VERSION)
        put("generatedAtEpochMs", r.generatedAtEpochMs)
        put("moduleVersionName", r.moduleVersionName)
        put("moduleVersionCode", r.moduleVersionCode)
        put("processName", r.processName)
        put("frameworkName", r.frameworkName)
        put("frameworkVersion", r.frameworkVersion)
        put("frameworkVersionCode", r.frameworkVersionCode)
        put("apiVersion", r.apiVersion)
        put("remotePreferencesAvailable", r.remotePreferencesAvailable)
        putJsonObject("device") {
            put("manufacturer", r.device.manufacturer)
            put("model", r.device.model)
            put("device", r.device.device)
            put("sdkInt", r.device.sdkInt)
            r.device.oneUiVersion?.let { put("oneUiVersion", it) }
            put("buildIncremental", r.device.buildIncremental)
            put("buildDisplay", r.device.buildDisplay)
            put("fingerprint", r.device.fingerprint)
        }
        put("supportLevel", r.supportLevel.name)
        putJsonArray("probes") {
            r.probes.forEach { probe ->
                add(buildJsonObject {
                    put("point", probe.point.name)
                    put("status", probe.status.name)
                    put("detail", probe.detail.take(MAX_DETAIL))
                })
            }
        }
        putJsonArray("features") {
            r.features.forEach { decision ->
                add(buildJsonObject {
                    put("feature", decision.feature.name)
                    put("reason", decision.reason.name)
                })
            }
        }
        put("hooksInstalled", r.hooksInstalled)
        put("hooksFailed", r.hooksFailed)
        put("fillStrategy", r.fillStrategy.name)
        put("rimStrategy", r.rimStrategy.name)
        put("killSwitch", r.killSwitch)
        putJsonObject("guard") {
            put("safeMode", r.guard.safeMode)
            put("safeModeEntries", r.guard.safeModeEntries)
            put("recentStarts", r.guard.recentStarts)
            put("lastStartWallMs", r.guard.lastStartWallMs)
        }
        put("settingsSourceSchema", r.settingsSourceSchema?.let { JsonPrimitive(it) } ?: JsonNull)
        put("settingsIssueCount", r.settingsIssueCount)
        putJsonObject("runtimeFailures") {
            r.runtimeFailures.forEach { (feature, count) -> put(feature.name, count) }
        }
        putJsonObject("contrast") {
            put("target", r.contrast.target)
            put("panelDark", r.contrast.panelDark)
            put("panelLight", r.contrast.panelLight)
            put("notificationDark", r.contrast.notificationDark)
            put("notificationLight", r.contrast.notificationLight)
        }
    }

    private fun fromJson(o: JsonObject): DiagnosticsReport {
        val device = o.obj("device")
        val guard = o.obj("guard")
        val contrast = o.obj("contrast")
        val failures = (o["runtimeFailures"] as? JsonObject).orEmpty()
        return DiagnosticsReport(
            generatedAtEpochMs = o.requireLong("generatedAtEpochMs"),
            moduleVersionName = o.requireString("moduleVersionName"),
            moduleVersionCode = o.requireLong("moduleVersionCode"),
            processName = o.requireString("processName"),
            frameworkName = o.requireString("frameworkName"),
            frameworkVersion = o.requireString("frameworkVersion"),
            frameworkVersionCode = o.requireLong("frameworkVersionCode"),
            apiVersion = o.int("apiVersion") ?: error("apiVersion"),
            remotePreferencesAvailable = o.bool("remotePreferencesAvailable") ?: false,
            device = DeviceProfile(
                manufacturer = device.requireString("manufacturer"),
                model = device.requireString("model"),
                device = device.requireString("device"),
                sdkInt = device.int("sdkInt") ?: error("sdkInt"),
                oneUiVersion = device.int("oneUiVersion"),
                buildIncremental = device.requireString("buildIncremental"),
                buildDisplay = device.requireString("buildDisplay"),
                fingerprint = device.requireString("fingerprint"),
            ),
            supportLevel = enumOf<SupportLevel>(o.requireString("supportLevel")) ?: error("supportLevel"),
            probes = o.array("probes").mapNotNull { element ->
                val entry = element as? JsonObject ?: return@mapNotNull null
                val point = enumOf<HookPoint>(entry.string("point")) ?: return@mapNotNull null
                val status = enumOf<ProbeStatus>(entry.string("status")) ?: return@mapNotNull null
                ProbeResult(point, status, entry.string("detail").orEmpty())
            },
            features = o.array("features").mapNotNull { element ->
                val entry = element as? JsonObject ?: return@mapNotNull null
                val feature = enumOf<Feature>(entry.string("feature")) ?: return@mapNotNull null
                val reason = enumOf<FeatureReason>(entry.string("reason")) ?: return@mapNotNull null
                FeatureDecision(feature, reason)
            },
            hooksInstalled = o.int("hooksInstalled") ?: 0,
            hooksFailed = o.int("hooksFailed") ?: 0,
            fillStrategy = enumOf<FillStrategy>(o.string("fillStrategy")) ?: FillStrategy.UNAVAILABLE,
            rimStrategy = enumOf<RimStrategy>(o.string("rimStrategy")) ?: RimStrategy.UNAVAILABLE,
            killSwitch = o.bool("killSwitch") ?: false,
            guard = GuardSummary(
                safeMode = guard.bool("safeMode") ?: false,
                safeModeEntries = guard.int("safeModeEntries") ?: 0,
                recentStarts = guard.int("recentStarts") ?: 0,
                lastStartWallMs = guard.long("lastStartWallMs") ?: 0L,
            ),
            settingsSourceSchema = o.int("settingsSourceSchema"),
            settingsIssueCount = o.int("settingsIssueCount") ?: 0,
            runtimeFailures = failures.mapNotNull { (key, value) ->
                val feature = enumOf<Feature>(key) ?: return@mapNotNull null
                val count = (value as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
                feature to count
            }.toMap(),
            contrast = ContrastSummary(
                target = contrast.double("target") ?: 0.0,
                panelDark = contrast.double("panelDark") ?: 0.0,
                panelLight = contrast.double("panelLight") ?: 0.0,
                notificationDark = contrast.double("notificationDark") ?: 0.0,
                notificationLight = contrast.double("notificationLight") ?: 0.0,
            ),
        )
    }

    /** Plain-text report for bug reports; English on purpose so maintainers can read every report. */
    fun toPlainText(r: DiagnosticsReport): String = buildString {
        appendLine("IOS27ControlCenter diagnostics")
        appendLine("generatedAtEpochMs=${r.generatedAtEpochMs}")
        appendLine("module=${r.moduleVersionName} (${r.moduleVersionCode}) process=${r.processName}")
        appendLine("framework=${r.frameworkName} ${r.frameworkVersion} (${r.frameworkVersionCode}) api=${r.apiVersion}")
        appendLine("remotePreferences=${r.remotePreferencesAvailable} killSwitch=${r.killSwitch}")
        appendLine(
            "device=${r.device.manufacturer} ${r.device.model} (${r.device.device}) sdk=${r.device.sdkInt} " +
                "oneUi=${r.device.oneUiLabel ?: "unknown"} build=${r.device.buildIncremental}",
        )
        appendLine("fingerprint=${r.device.fingerprint}")
        appendLine("supportLevel=${r.supportLevel}")
        appendLine("hooks installed=${r.hooksInstalled} failed=${r.hooksFailed} fill=${r.fillStrategy} rim=${r.rimStrategy}")
        appendLine(
            "guard safeMode=${r.guard.safeMode} entries=${r.guard.safeModeEntries} " +
                "recentStarts=${r.guard.recentStarts} lastStartWallMs=${r.guard.lastStartWallMs}",
        )
        appendLine("settings schema=${r.settingsSourceSchema ?: "defaults"} issues=${r.settingsIssueCount}")
        appendLine(
            "contrast target=${"%.2f".format(r.contrast.target)} panelDark=${"%.2f".format(r.contrast.panelDark)} " +
                "panelLight=${"%.2f".format(r.contrast.panelLight)} notifDark=${"%.2f".format(r.contrast.notificationDark)} " +
                "notifLight=${"%.2f".format(r.contrast.notificationLight)}",
        )
        appendLine("[features]")
        r.features.forEach { appendLine("${it.feature}=${it.reason}") }
        appendLine("[runtimeFailures]")
        r.runtimeFailures.forEach { (feature, count) -> appendLine("$feature=$count") }
        appendLine("[probes]")
        r.probes.forEach { appendLine("${it.point}=${it.status} ${it.detail}".trimEnd()) }
    }

    private const val MAX_DETAIL = 240

    private inline fun <reified E : Enum<E>> enumOf(name: String?): E? =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } }

    private fun JsonObject.primitive(name: String): JsonPrimitive? = this[name] as? JsonPrimitive
    private fun JsonObject.string(name: String): String? = primitive(name)?.takeIf { it.isString }?.content
    private fun JsonObject.requireString(name: String): String = string(name) ?: error(name)
    private fun JsonObject.int(name: String): Int? = primitive(name)?.takeUnless { it.isString }?.intOrNull
    private fun JsonObject.long(name: String): Long? = primitive(name)?.takeUnless { it.isString }?.longOrNull
    private fun JsonObject.requireLong(name: String): Long = long(name) ?: error(name)
    private fun JsonObject.double(name: String): Double? = primitive(name)?.takeUnless { it.isString }?.doubleOrNull
    private fun JsonObject.bool(name: String): Boolean? = primitive(name)?.takeUnless { it.isString }?.booleanOrNull
    private fun JsonObject.obj(name: String): JsonObject = this[name] as? JsonObject ?: error(name)
    private fun JsonObject.array(name: String): List<JsonElement> = (this[name] as? JsonArray).orEmpty()
}
