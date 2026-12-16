package io.github.ios27cc.app

import android.content.Context
import android.content.SharedPreferences
import io.github.ios27cc.core.ModuleContract
import io.github.ios27cc.core.settings.ControlCenterSettings
import io.github.ios27cc.core.settings.DecodeResult
import io.github.ios27cc.core.settings.SettingsCodec
import io.github.libxposed.service.XposedService

object SettingsRepository {
    private const val LOCAL_PREFS = "ios27cc_local"
    private const val KEY_LOCAL_SETTINGS = "settings_json"
    private const val KEY_LOCAL_KILL_SWITCH = "kill_switch"
    private const val KEY_LAST_REPORT = "last_diagnostics_report"

    data class Snapshot(
        val settings: ControlCenterSettings,
        val killSwitch: Boolean,
        val diagnosticsJson: String?,
    )

    fun load(context: Context): Snapshot {
        val local = localPreferences(context)
        val service = App.service
        val remote = runCatching { service?.getRemotePreferences(ModuleContract.PREFS_GROUP) }.getOrNull()
        val json = local.getString(KEY_LOCAL_SETTINGS, null)
            ?: remote?.getString(ModuleContract.KEY_SETTINGS_JSON, null)
        val settings = when (val decoded = SettingsCodec.decode(json.orEmpty())) {
            is DecodeResult.Success -> decoded.settings
            is DecodeResult.Failure -> ControlCenterSettings.DEFAULT
        }
        return Snapshot(
            settings = settings,
            killSwitch = local.getBoolean(
                KEY_LOCAL_KILL_SWITCH,
                remote?.getBoolean(ModuleContract.KEY_KILL_SWITCH, false) ?: false,
            ),
            diagnosticsJson = local.getString(KEY_LAST_REPORT, null),
        )
    }

    fun save(context: Context, settings: ControlCenterSettings) {
        val json = SettingsCodec.encode(settings, System.currentTimeMillis(), pretty = true)
        localPreferences(context).edit().putString(KEY_LOCAL_SETTINGS, json).apply()
        publishSettings(App.service, json, null)
    }

    fun setKillSwitch(context: Context, enabled: Boolean) {
        localPreferences(context).edit().putBoolean(KEY_LOCAL_KILL_SWITCH, enabled).apply()
        publishSettings(App.service, null, enabled)
    }

    fun resetGuard(context: Context) {
        val service = App.service ?: return
        val remote = runCatching { service.getRemotePreferences(ModuleContract.PREFS_GROUP) }.getOrNull() ?: return
        val next = remote.getLong(ModuleContract.KEY_GUARD_RESET_NONCE, 0L) + 1L
        remote.edit().putLong(ModuleContract.KEY_GUARD_RESET_NONCE, next).apply()
    }

    fun requestDiagnostics() {
        val service = App.service ?: return
        val remote = runCatching { service.getRemotePreferences(ModuleContract.PREFS_GROUP) }.getOrNull() ?: return
        val next = remote.getLong(ModuleContract.KEY_REPORT_REQUEST_NONCE, 0L) + 1L
        remote.edit().putLong(ModuleContract.KEY_REPORT_REQUEST_NONCE, next).apply()
    }

    fun saveDiagnostics(context: Context, json: String) {
        localPreferences(context).edit().putString(KEY_LAST_REPORT, json).apply()
    }

    fun publishPending(context: Context, service: XposedService) {
        val local = localPreferences(context)
        val remote = runCatching { service.getRemotePreferences(ModuleContract.PREFS_GROUP) }.getOrNull()
            ?: return
        val remoteJson = remote.getString(ModuleContract.KEY_SETTINGS_JSON, null)
        val json = local.getString(KEY_LOCAL_SETTINGS, null)
            ?: remoteJson
            ?: SettingsCodec.encode(ControlCenterSettings.DEFAULT, System.currentTimeMillis(), pretty = true)
        val killSwitch = if (local.contains(KEY_LOCAL_KILL_SWITCH)) {
            local.getBoolean(KEY_LOCAL_KILL_SWITCH, false)
        } else {
            remote.getBoolean(ModuleContract.KEY_KILL_SWITCH, false)
        }
        local.edit()
            .putString(KEY_LOCAL_SETTINGS, json)
            .putBoolean(KEY_LOCAL_KILL_SWITCH, killSwitch)
            .apply()
        publishSettings(service, json, killSwitch)
    }

    private fun publishSettings(service: XposedService?, json: String?, killSwitch: Boolean?) {
        val remote = runCatching { service?.getRemotePreferences(ModuleContract.PREFS_GROUP) }.getOrNull()
            ?: return
        val editor = remote.edit()
        if (json != null) editor.putString(ModuleContract.KEY_SETTINGS_JSON, json)
        if (killSwitch != null) editor.putBoolean(ModuleContract.KEY_KILL_SWITCH, killSwitch)
        editor.apply()
    }

    private fun localPreferences(context: Context): SharedPreferences =
        context.getSharedPreferences(LOCAL_PREFS, Context.MODE_PRIVATE)
}
