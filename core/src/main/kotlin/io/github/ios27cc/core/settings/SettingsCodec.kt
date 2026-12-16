package io.github.ios27cc.core.settings

import io.github.ios27cc.core.design.ColorMath
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.math.roundToInt

enum class DecodeError {
    EMPTY,
    TOO_LARGE,
    MALFORMED_JSON,
    NOT_AN_OBJECT,
    WRONG_FORMAT,
    MISSING_SCHEMA_VERSION,
    UNSUPPORTED_SCHEMA_VERSION,
}

sealed interface DecodeResult {
    data class Success(
        val settings: ControlCenterSettings,
        /** Schema version found in the document before migration. */
        val sourceSchemaVersion: Int,
        val issues: List<ValidationIssue>,
    ) : DecodeResult {
        val migrated: Boolean get() = sourceSchemaVersion != SettingsCodec.CURRENT_SCHEMA_VERSION
    }

    data class Failure(val error: DecodeError, val message: String) : DecodeResult
}

/**
 * JSON backup format of [ControlCenterSettings].
 *
 * Current document (schema 2):
 * ```
 * {"format":"ios27cc-settings","schemaVersion":2,"exportedAtEpochMs":0,"settings":{...}}
 * ```
 * Older documents are upgraded by [SchemaMigrator]; documents from a newer app are rejected
 * because their meaning cannot be preserved.
 */
object SettingsCodec {
    const val FORMAT = "ios27cc-settings"
    const val CURRENT_SCHEMA_VERSION = 2
    const val MAX_DOCUMENT_BYTES = 64 * 1024

    private val json = Json { prettyPrint = true }
    private val compactJson = Json

    fun encode(settings: ControlCenterSettings, exportedAtEpochMs: Long? = null, pretty: Boolean = false): String {
        val document = buildJsonObject {
            put("format", FORMAT)
            put("schemaVersion", CURRENT_SCHEMA_VERSION)
            if (exportedAtEpochMs != null) put("exportedAtEpochMs", exportedAtEpochMs)
            put("settings", settingsToJson(settings))
        }
        return if (pretty) json.encodeToString(JsonObject.serializer(), document)
        else compactJson.encodeToString(JsonObject.serializer(), document)
    }

    fun decode(text: String): DecodeResult {
        if (text.isBlank()) return DecodeResult.Failure(DecodeError.EMPTY, "Document is empty")
        if (text.toByteArray(Charsets.UTF_8).size > MAX_DOCUMENT_BYTES) {
            return DecodeResult.Failure(DecodeError.TOO_LARGE, "Document is larger than $MAX_DOCUMENT_BYTES bytes")
        }
        val root: JsonElement = try {
            compactJson.parseToJsonElement(text)
        } catch (e: IllegalArgumentException) {
            return DecodeResult.Failure(DecodeError.MALFORMED_JSON, e.message ?: "Malformed JSON")
        }
        if (root !is JsonObject) return DecodeResult.Failure(DecodeError.NOT_AN_OBJECT, "Top level must be an object")

        val version = SchemaMigrator.detectVersion(root)
            ?: return DecodeResult.Failure(DecodeError.MISSING_SCHEMA_VERSION, "schemaVersion is missing")
        if (version > CURRENT_SCHEMA_VERSION || version < SchemaMigrator.OLDEST_SUPPORTED_VERSION) {
            return DecodeResult.Failure(
                DecodeError.UNSUPPORTED_SCHEMA_VERSION,
                "Schema $version is not supported (supported: ${SchemaMigrator.OLDEST_SUPPORTED_VERSION}..$CURRENT_SCHEMA_VERSION)",
            )
        }
        val current = SchemaMigrator.migrateToCurrent(root, version)
        val format = (current["format"] as? JsonPrimitive)?.content
        if (format != FORMAT) {
            return DecodeResult.Failure(DecodeError.WRONG_FORMAT, "format must be \"$FORMAT\"")
        }
        val issues = mutableListOf<ValidationIssue>()
        val settingsObject = current["settings"] as? JsonObject ?: JsonObject(emptyMap()).also {
            issues += ValidationIssue("settings", IssueKind.INVALID_VALUE, current["settings"].toString(), "defaults")
        }
        val parsed = settingsFromJson(settingsObject, issues)
        val validation = SettingsValidator.validate(parsed)
        return DecodeResult.Success(validation.settings, version, issues + validation.issues)
    }

    private fun settingsToJson(s: ControlCenterSettings): JsonObject = buildJsonObject {
        put("enabled", s.enabled)
        put("glass", buildJsonObject {
            put("tintPreset", s.glass.tintPreset.name)
            put("customTint", ColorMath.toHex(s.glass.customTintArgb))
            put("opacityPercent", s.glass.opacityPercent)
            put("gradientBrush", s.glass.gradientBrush)
            put("rimIntensityPercent", s.glass.rimIntensityPercent)
            put("rimWidthDp", s.glass.rimWidthDp)
        })
        put("tiles", buildJsonObject {
            put("enabled", s.tiles.enabled)
            put("activeTint", s.tiles.activeTint.name)
            put("cornerStyle", s.tiles.cornerStyle.name)
            put("cornerPercent", s.tiles.cornerPercent)
        })
        put("roundButtons", buildJsonObject {
            put("enabled", s.roundButtons.enabled)
            put("activeTint", s.roundButtons.activeTint.name)
        })
        put("sliders", buildJsonObject {
            put("glassTrack", s.sliders.glassTrack)
            put("fillStyle", s.sliders.fillStyle.name)
            put("showThumb", s.sliders.showThumb)
        })
        put("modules", buildJsonObject {
            put("otherModulesGlass", s.modules.otherModulesGlass)
        })
        put("notifications", buildJsonObject {
            put("enabled", s.notifications.enabled)
            put("opacityPercent", s.notifications.opacityPercent)
            put("cornerScalePercent", s.notifications.cornerScalePercent)
            put("rimEnabled", s.notifications.rimEnabled)
            put("keepColorized", s.notifications.keepColorized)
        })
        put("panel", buildJsonObject {
            put("seeThroughEnabled", s.panel.seeThroughEnabled)
        })
        put("accessibility", buildJsonObject {
            put("contrastLevel", s.accessibility.contrastLevel.name)
            put("reduceTransparency", s.accessibility.reduceTransparency)
            put("boostRimContrast", s.accessibility.boostRimContrast)
        })
        put("safety", buildJsonObject {
            put("crashLoopThreshold", s.safety.crashLoopThreshold)
            put("crashLoopWindowSeconds", s.safety.crashLoopWindowSeconds)
            put("stableUptimeSeconds", s.safety.stableUptimeSeconds)
        })
    }

    private fun settingsFromJson(obj: JsonObject, issues: MutableList<ValidationIssue>): ControlCenterSettings {
        val d = ControlCenterSettings.DEFAULT
        val root = FieldReader(obj, "", issues)
        val glass = root.child("glass")
        val tiles = root.child("tiles")
        val buttons = root.child("roundButtons")
        val sliders = root.child("sliders")
        val modules = root.child("modules")
        val notifications = root.child("notifications")
        val panel = root.child("panel")
        val accessibility = root.child("accessibility")
        val safety = root.child("safety")
        return ControlCenterSettings(
            enabled = root.bool("enabled", d.enabled),
            glass = GlassSettings(
                tintPreset = glass.enum("tintPreset", d.glass.tintPreset),
                customTintArgb = glass.color("customTint", d.glass.customTintArgb),
                opacityPercent = glass.int("opacityPercent", d.glass.opacityPercent),
                gradientBrush = glass.bool("gradientBrush", d.glass.gradientBrush),
                rimIntensityPercent = glass.int("rimIntensityPercent", d.glass.rimIntensityPercent),
                rimWidthDp = glass.float("rimWidthDp", d.glass.rimWidthDp),
            ),
            tiles = TileSettings(
                enabled = tiles.bool("enabled", d.tiles.enabled),
                activeTint = tiles.enum("activeTint", d.tiles.activeTint),
                cornerStyle = tiles.enum("cornerStyle", d.tiles.cornerStyle),
                cornerPercent = tiles.int("cornerPercent", d.tiles.cornerPercent),
            ),
            roundButtons = RoundButtonSettings(
                enabled = buttons.bool("enabled", d.roundButtons.enabled),
                activeTint = buttons.enum("activeTint", d.roundButtons.activeTint),
            ),
            sliders = SliderSettings(
                glassTrack = sliders.bool("glassTrack", d.sliders.glassTrack),
                fillStyle = sliders.enum("fillStyle", d.sliders.fillStyle),
                showThumb = sliders.bool("showThumb", d.sliders.showThumb),
            ),
            modules = ModuleSurfaceSettings(
                otherModulesGlass = modules.bool("otherModulesGlass", d.modules.otherModulesGlass),
            ),
            notifications = NotificationSettings(
                enabled = notifications.bool("enabled", d.notifications.enabled),
                opacityPercent = notifications.int("opacityPercent", d.notifications.opacityPercent),
                cornerScalePercent = notifications.int("cornerScalePercent", d.notifications.cornerScalePercent),
                rimEnabled = notifications.bool("rimEnabled", d.notifications.rimEnabled),
                keepColorized = notifications.bool("keepColorized", d.notifications.keepColorized),
            ),
            panel = PanelSettings(
                seeThroughEnabled = panel.bool("seeThroughEnabled", d.panel.seeThroughEnabled),
            ),
            accessibility = AccessibilitySettings(
                contrastLevel = accessibility.enum("contrastLevel", d.accessibility.contrastLevel),
                reduceTransparency = accessibility.bool("reduceTransparency", d.accessibility.reduceTransparency),
                boostRimContrast = accessibility.bool("boostRimContrast", d.accessibility.boostRimContrast),
            ),
            safety = SafetySettings(
                crashLoopThreshold = safety.int("crashLoopThreshold", d.safety.crashLoopThreshold),
                crashLoopWindowSeconds = safety.int("crashLoopWindowSeconds", d.safety.crashLoopWindowSeconds),
                stableUptimeSeconds = safety.int("stableUptimeSeconds", d.safety.stableUptimeSeconds),
            ),
        )
    }

    /** Reads typed fields; a missing field silently uses the default, a malformed one is reported. */
    private class FieldReader(
        private val obj: JsonObject?,
        private val prefix: String,
        private val issues: MutableList<ValidationIssue>,
    ) {
        private fun path(name: String) = if (prefix.isEmpty()) name else "$prefix.$name"

        private fun primitive(name: String): JsonPrimitive? {
            val element = obj?.get(name) ?: return null
            return element as? JsonPrimitive ?: run {
                invalid(name, element.toString(), "default")
                null
            }
        }

        private fun invalid(name: String, original: String, applied: String) {
            issues += ValidationIssue(path(name), IssueKind.INVALID_VALUE, original, applied)
        }

        fun child(name: String): FieldReader {
            val element = obj?.get(name)
            val childObj = when (element) {
                null -> null
                is JsonObject -> element
                else -> {
                    invalid(name, element.toString(), "defaults")
                    null
                }
            }
            return FieldReader(childObj, path(name), issues)
        }

        fun bool(name: String, default: Boolean): Boolean {
            val p = primitive(name) ?: return default
            return if (p.isString) {
                invalid(name, p.toString(), default.toString())
                default
            } else {
                p.booleanOrNull ?: run {
                    invalid(name, p.toString(), default.toString())
                    default
                }
            }
        }

        fun int(name: String, default: Int): Int {
            val p = primitive(name) ?: return default
            if (p.isString) {
                invalid(name, p.toString(), default.toString())
                return default
            }
            p.intOrNull?.let { return it }
            val asDouble = p.doubleOrNull
            if (asDouble != null && asDouble.isFinite() && asDouble == Math.rint(asDouble) &&
                asDouble in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble()
            ) {
                return asDouble.roundToInt()
            }
            invalid(name, p.toString(), default.toString())
            return default
        }

        fun float(name: String, default: Float): Float {
            val p = primitive(name) ?: return default
            val value = if (p.isString) null else p.doubleOrNull
            if (value == null || !value.isFinite()) {
                invalid(name, p.toString(), default.toString())
                return default
            }
            return value.toFloat()
        }

        inline fun <reified E : Enum<E>> enum(name: String, default: E): E {
            val p = primitive(name) ?: return default
            val match = if (p.isString) enumValues<E>().firstOrNull { it.name == p.content } else null
            return match ?: run {
                invalid(name, p.toString(), default.name)
                default
            }
        }

        fun color(name: String, default: Int): Int {
            val p = primitive(name) ?: return default
            val parsed = if (p.isString) ColorMath.parseHex(p.content) else p.longOrNull?.toInt()
            return parsed ?: run {
                invalid(name, p.toString(), ColorMath.toHex(default))
                default
            }
        }
    }
}
