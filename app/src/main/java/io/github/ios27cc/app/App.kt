package io.github.ios27cc.app

import android.app.Application
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import java.util.concurrent.CopyOnWriteArraySet

class App : Application(), XposedServiceHelper.OnServiceListener {

    companion object {
        @Volatile
        var service: XposedService? = null
            private set

        private val listeners = CopyOnWriteArraySet<ServiceStateListener>()

        fun addServiceStateListener(listener: ServiceStateListener, notifyImmediately: Boolean = true) {
            listeners.add(listener)
            if (notifyImmediately) listener.onServiceStateChanged(service)
        }

        fun removeServiceStateListener(listener: ServiceStateListener) {
            listeners.remove(listener)
        }

        private fun dispatchServiceState(value: XposedService?) {
            listeners.forEach { listener ->
                if (listeners.contains(listener)) listener.onServiceStateChanged(value)
            }
        }
    }

    interface ServiceStateListener {
        fun onServiceStateChanged(service: XposedService?)
    }

    override fun onCreate() {
        super.onCreate()
        XposedServiceHelper.registerListener(this)
    }

    override fun onServiceBind(service: XposedService) {
        Companion.service = service
        SettingsRepository.publishPending(this, service)
        dispatchServiceState(service)
    }

    override fun onServiceDied(service: XposedService) {
        if (Companion.service === service) Companion.service = null
        dispatchServiceState(null)
    }
}
