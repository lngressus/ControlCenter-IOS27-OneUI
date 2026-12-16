package io.github.ios27cc.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.ios27cc.core.ModuleContract
import io.github.ios27cc.core.diagnostics.DiagnosticsCodec

class DiagnosticsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ModuleContract.ACTION_MODULE_REPORT) return
        val json = intent.getStringExtra(ModuleContract.EXTRA_REPORT_JSON) ?: return
        if (DiagnosticsCodec.decode(json) != null) {
            SettingsRepository.saveDiagnostics(context, json)
        }
    }
}
