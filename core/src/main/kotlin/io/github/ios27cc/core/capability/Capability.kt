package io.github.ios27cc.core.capability

/** Build facts collected in SystemUI (module) or in the app (local diagnostics). */
data class DeviceProfile(
    val manufacturer: String,
    val model: String,
    val device: String,
    val sdkInt: Int,
    /** Value of `ro.build.version.oneui`, for example 90000 for One UI 9.0; null when absent. */
    val oneUiVersion: Int?,
    val buildIncremental: String,
    val buildDisplay: String,
    val fingerprint: String,
) {
    val isSamsung: Boolean get() = manufacturer.equals("samsung", ignoreCase = true)

    val oneUiLabel: String?
        get() = oneUiVersion?.let { "${it / 10000}.${(it / 100) % 100}" }

    val matchesTargetBuild: Boolean
        get() = buildIncremental.equals(TargetDevice.BUILD, ignoreCase = true) ||
            buildDisplay.contains(TargetDevice.BUILD, ignoreCase = true)

    companion object {
        /** Parses `ro.build.version.oneui`; returns null for empty or non-numeric values. */
        fun parseOneUiVersion(raw: String?): Int? = raw?.trim()?.toIntOrNull()?.takeIf { it > 0 }
    }
}

/** The firmware the hook signatures were mapped from. */
object TargetDevice {
    const val MODEL = "SM-A566E"
    const val NAME = "Samsung Galaxy A56 5G"
    const val BUILD = "A566EXXUEDZJ1"
    const val SDK_INT = 37
    const val ONE_UI_VERSION = 90000
    const val MIN_SDK_INT = 37
    const val MIN_ONE_UI_VERSION = 90000
}

enum class SupportLevel {
    /** Exactly the model and build the signatures were taken from, and every signature resolved. */
    TARGET_FIRMWARE,

    /** Samsung One UI 9+ on Android 17+ and every signature resolved. */
    COMPATIBLE,

    /** Some signatures are missing; the features that need them stay on stock One UI. */
    PARTIAL,

    /** Not a Samsung One UI 9 / Android 17 build, or no feature can work. Nothing is hooked. */
    UNSUPPORTED,
}

enum class ProbeStatus {
    /** Found with the exact name and parameter types. */
    FOUND,

    /** Exact name missing, but a member with the same base name and parameter types exists. */
    RELOCATED,
    MISSING_CLASS,
    MISSING_MEMBER,

    /** A member with that name exists, but its parameter or field types differ. */
    SIGNATURE_MISMATCH,
    ERROR,
    ;

    val usable: Boolean get() = this == FOUND || this == RELOCATED
}

data class ProbeResult(
    val point: HookPoint,
    val status: ProbeStatus,
    /** Resolved member name (differs from [HookPoint.memberName] when relocated) or error text. */
    val detail: String = "",
)

data class CapabilityReport(
    val device: DeviceProfile,
    val supportLevel: SupportLevel,
    val probes: Map<HookPoint, ProbeResult>,
    val availableFeatures: Set<Feature>,
    /** For each unavailable feature, the hook points that prevented it. */
    val missingByFeature: Map<Feature, List<HookPoint>>,
) {
    fun isAvailable(feature: Feature): Boolean = feature in availableFeatures
}

object CapabilityDetector {

    /** Device gate evaluated before any probing; [SupportLevel.UNSUPPORTED] means do not probe. */
    fun evaluateDevice(device: DeviceProfile): SupportLevel {
        val oneUi = device.oneUiVersion
        if (!device.isSamsung || device.sdkInt < TargetDevice.MIN_SDK_INT ||
            oneUi == null || oneUi < TargetDevice.MIN_ONE_UI_VERSION
        ) {
            return SupportLevel.UNSUPPORTED
        }
        val isTarget = device.model.equals(TargetDevice.MODEL, ignoreCase = true) &&
            device.matchesTargetBuild &&
            device.sdkInt == TargetDevice.SDK_INT &&
            oneUi / 100 == TargetDevice.ONE_UI_VERSION / 100
        return if (isTarget) SupportLevel.TARGET_FIRMWARE else SupportLevel.COMPATIBLE
    }

    fun missingFor(feature: Feature, probes: Map<HookPoint, ProbeResult>): List<HookPoint> {
        fun usable(point: HookPoint) = probes[point]?.status?.usable == true
        val missing = feature.required.filterNot(::usable).toMutableList()
        if (feature.anyOf.isNotEmpty() && feature.anyOf.none(::usable)) missing += feature.anyOf
        return missing
    }

    fun detect(device: DeviceProfile, probes: Map<HookPoint, ProbeResult>): CapabilityReport {
        val deviceLevel = evaluateDevice(device)
        if (deviceLevel == SupportLevel.UNSUPPORTED) {
            return CapabilityReport(
                device = device,
                supportLevel = SupportLevel.UNSUPPORTED,
                probes = probes,
                availableFeatures = emptySet(),
                missingByFeature = Feature.entries.associateWith { emptyList() },
            )
        }
        val missing = Feature.entries.associateWith { missingFor(it, probes) }
        val available = missing.filterValues { it.isEmpty() }.keys
        val coreAvailable = Feature.QS_GLASS_SURFACES in available || Feature.NOTIFICATION_GLASS in available
        val level = when {
            !coreAvailable -> SupportLevel.UNSUPPORTED
            available.size < Feature.entries.size -> SupportLevel.PARTIAL
            else -> deviceLevel
        }
        return CapabilityReport(
            device = device,
            supportLevel = level,
            probes = probes,
            availableFeatures = if (coreAvailable) available else emptySet(),
            missingByFeature = missing.filterValues { it.isNotEmpty() },
        )
    }
}
