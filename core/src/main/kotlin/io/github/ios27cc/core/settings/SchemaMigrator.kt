package io.github.ios27cc.core.settings

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlin.math.roundToInt

/**
 * Upgrades settings documents to [SettingsCodec.CURRENT_SCHEMA_VERSION], one version at a time.
 *
 * Schema 1 is the flat preview format:
 * ```
 * {"version":1,"enabled":true,"tint":"frost","glassAlpha":0.38,"tileGlass":true,
 *  "sliderStyle":"accent","notificationAlpha":0.8,"notificationRadiusScale":1.4,"seeThrough":true}
 * ```
 * Schema 2 nests settings by section and stores percentages as integers.
 */
object SchemaMigrator {
    const val OLDEST_SUPPORTED_VERSION = 1

    private val steps: Map<Int, (JsonObject) -> JsonObject> = mapOf(
        1 to ::migrateV1ToV2,
    )

    /** Returns the schema version declared by [document], or null when it declares none. */
    fun detectVersion(document: JsonObject): Int? {
        val declared = (document["schemaVersion"] ?: document["version"]) as? JsonPrimitive ?: return null
        if (declared.isString) return null
        return declared.intOrNull
    }

    /** Applies every migration step from [fromVersion] up to the current schema. */
    fun migrateToCurrent(document: JsonObject, fromVersion: Int): JsonObject {
        var current = document
        var version = fromVersion
        while (version < SettingsCodec.CURRENT_SCHEMA_VERSION) {
            val step = steps[version] ?: error("No migration step from schema $version")
            current = step(current)
            version++
        }
        return current
    }

    private fun JsonObject.number(name: String): Double? =
        (this[name] as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull

    private fun JsonObject.flag(name: String): Boolean? =
        (this[name] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull

    private fun JsonObject.text(name: String): String? =
        (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun migrateV1ToV2(v1: JsonObject): JsonObject {
        val defaults = ControlCenterSettings.DEFAULT
        val tintPreset = when (v1.text("tint")?.lowercase()) {
            "clear" -> TintPreset.CLEAR
            "graphite" -> TintPreset.GRAPHITE
            "frost" -> TintPreset.FROST
            else -> defaults.glass.tintPreset
        }
        val fillStyle = when (v1.text("sliderStyle")?.lowercase()) {
            "stock" -> SliderFillStyle.STOCK
            "white" -> SliderFillStyle.IOS_MONO
            "accent" -> SliderFillStyle.GLASS_ACCENT
            else -> defaults.sliders.fillStyle
        }
        val glassOpacity = v1.number("glassAlpha")?.let { (it * 100.0).roundToInt() }
            ?: defaults.glass.opacityPercent
        val notificationOpacity = v1.number("notificationAlpha")?.let { (it * 100.0).roundToInt() }
            ?: defaults.notifications.opacityPercent
        val cornerScale = v1.number("notificationRadiusScale")?.let { (it * 100.0).roundToInt() }
            ?: defaults.notifications.cornerScalePercent
        val tileGlass = v1.flag("tileGlass") ?: defaults.tiles.enabled

        val settings: JsonElement = buildJsonObject {
            put("enabled", v1.flag("enabled") ?: defaults.enabled)
            put("glass", buildJsonObject {
                put("tintPreset", tintPreset.name)
                put("opacityPercent", glassOpacity)
            })
            put("tiles", buildJsonObject { put("enabled", tileGlass) })
            put("roundButtons", buildJsonObject { put("enabled", tileGlass) })
            put("sliders", buildJsonObject { put("fillStyle", fillStyle.name) })
            put("notifications", buildJsonObject {
                put("opacityPercent", notificationOpacity)
                put("cornerScalePercent", cornerScale)
            })
            put("panel", buildJsonObject {
                put("seeThroughEnabled", v1.flag("seeThrough") ?: defaults.panel.seeThroughEnabled)
            })
        }
        return buildJsonObject {
            put("format", SettingsCodec.FORMAT)
            put("schemaVersion", 2)
            put("settings", settings)
        }
    }
}
