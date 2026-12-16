package io.github.ios27cc.core

/**
 * Names shared by the settings app (:app) and the Xposed module running inside SystemUI (:module).
 *
 * The app writes settings through libxposed remote preferences; SystemUI reads them read-only and
 * answers with a diagnostics broadcast. Changing any value here is a breaking protocol change.
 */
object ModuleContract {
    const val SYSTEMUI_PACKAGE = "com.android.systemui"

    /** Remote preferences group shared between the app and SystemUI. */
    const val PREFS_GROUP = "ios27cc_settings"

    /** JSON document produced by [io.github.ios27cc.core.settings.SettingsCodec]. */
    const val KEY_SETTINGS_JSON = "settings_json"

    /** Emergency switch: every interceptor passes through and hooks are removed. */
    const val KEY_KILL_SWITCH = "kill_switch"

    /** Incremented by the app to leave crash-loop safe mode. */
    const val KEY_GUARD_RESET_NONCE = "guard_reset_nonce"

    /** Incremented by the app to ask SystemUI for a fresh diagnostics report. */
    const val KEY_REPORT_REQUEST_NONCE = "report_request_nonce"

    /** Broadcast sent by SystemUI to the module app with a diagnostics report. */
    const val ACTION_MODULE_REPORT = "io.github.ios27cc.action.MODULE_REPORT"
    const val EXTRA_REPORT_JSON = "report_json"

    /** Crash-loop guard state file inside SystemUI's device-protected data directory. */
    const val GUARD_FILE_NAME = "ios27cc_guard.json"

    /** Log tag used by every component. */
    const val LOG_TAG = "IOS27CC"
}
