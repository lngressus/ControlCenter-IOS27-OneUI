package io.github.ios27cc.core.safety

import io.github.ios27cc.core.settings.SafetySettings
import io.github.ios27cc.core.settings.SettingsLimits
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Persistent crash-loop state, stored by SystemUI in its device-protected data directory so it is
 * readable before the user unlocks the phone.
 *
 * Times named `...ElapsedMs` use SystemClock.elapsedRealtime(), which restarts at every boot; a
 * value smaller than [lastStartElapsedMs] therefore means the phone rebooted.
 */
data class GuardState(
    val recentStartsElapsedMs: List<Long> = emptyList(),
    val lastStartElapsedMs: Long = -1L,
    val lastStartWallMs: Long = 0L,
    val safeMode: Boolean = false,
    val safeModeEnteredWallMs: Long = 0L,
    val safeModeEntries: Int = 0,
    val acknowledgedResetNonce: Long = 0L,
    /** Copy of the user's safety settings, needed before remote preferences are readable. */
    val threshold: Int = SafetySettings().crashLoopThreshold,
    val windowMs: Long = SafetySettings().crashLoopWindowSeconds * 1000L,
    val stableMs: Long = SafetySettings().stableUptimeSeconds * 1000L,
)

data class StartDecision(
    val state: GuardState,
    val installHooks: Boolean,
    val enteredSafeModeNow: Boolean,
    val rebootDetected: Boolean,
)

/**
 * Decides at every SystemUI start whether hooks may be installed.
 *
 * If SystemUI starts [GuardState.threshold] times within [GuardState.windowMs] (counting the
 * current start), the module enters safe mode and installs nothing until the user resets it from
 * the app. Once SystemUI has run for [GuardState.stableMs] the start history is cleared, so
 * ordinary restarts (theme change, update) never add up.
 */
object CrashLoopGuard {

    fun onProcessStart(previous: GuardState, nowElapsedMs: Long, nowWallMs: Long): StartDecision {
        val reboot = previous.lastStartElapsedMs >= 0 && nowElapsedMs < previous.lastStartElapsedMs
        val history = if (reboot) emptyList() else previous.recentStartsElapsedMs
        val starts = history.filter { nowElapsedMs - it in 0..previous.windowMs } + nowElapsedMs
        val base = previous.copy(
            recentStartsElapsedMs = starts.takeLast(MAX_HISTORY),
            lastStartElapsedMs = nowElapsedMs,
            lastStartWallMs = nowWallMs,
        )
        if (previous.safeMode) {
            return StartDecision(base, installHooks = false, enteredSafeModeNow = false, rebootDetected = reboot)
        }
        if (starts.size >= previous.threshold) {
            val entered = base.copy(
                safeMode = true,
                safeModeEnteredWallMs = nowWallMs,
                safeModeEntries = previous.safeModeEntries + 1,
            )
            return StartDecision(entered, installHooks = false, enteredSafeModeNow = true, rebootDetected = reboot)
        }
        return StartDecision(base, installHooks = true, enteredSafeModeNow = false, rebootDetected = reboot)
    }

    /** Called after SystemUI stayed up for [GuardState.stableMs] with the module active. */
    fun onStableUptime(state: GuardState): GuardState = state.copy(recentStartsElapsedMs = emptyList())

    /** Leaves safe mode when the app published a reset nonce that was not handled yet. */
    fun applyResetNonce(state: GuardState, nonce: Long): GuardState? {
        if (nonce == state.acknowledgedResetNonce) return null
        return state.copy(
            safeMode = false,
            recentStartsElapsedMs = emptyList(),
            acknowledgedResetNonce = nonce,
        )
    }

    fun withSafetySettings(state: GuardState, safety: SafetySettings): GuardState = state.copy(
        threshold = safety.crashLoopThreshold,
        windowMs = safety.crashLoopWindowSeconds * 1000L,
        stableMs = safety.stableUptimeSeconds * 1000L,
    )

    private const val MAX_HISTORY = 16
}

object GuardStateCodec {
    private val json = Json

    fun encode(state: GuardState): String = json.encodeToString(
        JsonObject.serializer(),
        buildJsonObject {
            put("v", 1)
            putJsonArray("starts") { state.recentStartsElapsedMs.forEach { add(JsonPrimitive(it)) } }
            put("lastStartElapsedMs", state.lastStartElapsedMs)
            put("lastStartWallMs", state.lastStartWallMs)
            put("safeMode", state.safeMode)
            put("safeModeEnteredWallMs", state.safeModeEnteredWallMs)
            put("safeModeEntries", state.safeModeEntries)
            put("ackNonce", state.acknowledgedResetNonce)
            put("threshold", state.threshold)
            put("windowMs", state.windowMs)
            put("stableMs", state.stableMs)
        },
    )

    /** Returns a default state for missing or corrupt input; the guard must never block startup. */
    fun decode(text: String?): GuardState {
        if (text.isNullOrBlank()) return GuardState()
        val obj = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (_: IllegalArgumentException) {
            null
        } ?: return GuardState()
        val defaults = GuardState()
        fun long(name: String, default: Long) = (obj[name] as? JsonPrimitive)?.longOrNull ?: default
        fun int(name: String, default: Int) = (obj[name] as? JsonPrimitive)?.intOrNull ?: default
        val starts = (obj["starts"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.longOrNull }.orEmpty()
        val decoded = GuardState(
            recentStartsElapsedMs = starts,
            lastStartElapsedMs = long("lastStartElapsedMs", defaults.lastStartElapsedMs),
            lastStartWallMs = long("lastStartWallMs", defaults.lastStartWallMs),
            safeMode = (obj["safeMode"] as? JsonPrimitive)?.booleanOrNull ?: defaults.safeMode,
            safeModeEnteredWallMs = long("safeModeEnteredWallMs", defaults.safeModeEnteredWallMs),
            safeModeEntries = int("safeModeEntries", defaults.safeModeEntries),
            acknowledgedResetNonce = long("ackNonce", defaults.acknowledgedResetNonce),
            threshold = int("threshold", defaults.threshold),
            windowMs = long("windowMs", defaults.windowMs),
            stableMs = long("stableMs", defaults.stableMs),
        )
        val window = SettingsLimits.CRASH_LOOP_WINDOW_SECONDS
        val stable = SettingsLimits.STABLE_UPTIME_SECONDS
        return decoded.copy(
            threshold = decoded.threshold.coerceIn(SettingsLimits.CRASH_LOOP_THRESHOLD),
            windowMs = decoded.windowMs.coerceIn(window.first * 1000L, window.last * 1000L),
            stableMs = decoded.stableMs.coerceIn(stable.first * 1000L, stable.last * 1000L),
        )
    }
}
