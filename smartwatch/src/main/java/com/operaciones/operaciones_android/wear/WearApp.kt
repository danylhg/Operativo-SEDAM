package com.operaciones.operaciones_android.wear

import android.app.Application
import com.operaciones.operaciones_android.wear.config.TlsConfig
import com.operaciones.operaciones_android.wear.network.WearOfflineNetwork

class WearApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Antes de crear cualquier cliente HTTP o Socket.IO: todo va por TLS con la CA del sistema.
        TlsConfig.init(this)
        WearOfflineNetwork.init(this)
    }
}
