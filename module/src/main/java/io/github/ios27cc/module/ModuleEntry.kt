package io.github.ios27cc.module

import android.util.Log
import io.github.ios27cc.core.ModuleContract
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam

/**
 * libxposed API 102 entry point. The module is scoped to SystemUI, but this process guard is
 * deliberately retained as a second boundary: every non-SystemUI process detaches immediately.
 */
class ModuleEntry : XposedModule() {

    @Volatile
    private var engineStarted = false

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        if (param.processName != ModuleContract.SYSTEMUI_PACKAGE) {
            log(Log.INFO, ModuleContract.LOG_TAG, "Detaching from non-SystemUI process: ${param.processName}")
            detach()
            return
        }
        log(
            Log.INFO,
            ModuleContract.LOG_TAG,
            "Loaded in ${param.processName}; framework=$frameworkName $frameworkVersion API=$apiVersion",
        )
    }

    override fun onPackageReady(param: PackageReadyParam) {
        if (param.packageName != ModuleContract.SYSTEMUI_PACKAGE) {
            detach()
            return
        }
        if (engineStarted) return
        synchronized(this) {
            if (engineStarted) return
            engineStarted = true
            try {
                SystemUiHookEngine(this, param.classLoader).start()
            } catch (error: Throwable) {
                log(Log.ERROR, ModuleContract.LOG_TAG, "SystemUI initialization failed; stock behavior retained", error)
            }
        }
    }
}
