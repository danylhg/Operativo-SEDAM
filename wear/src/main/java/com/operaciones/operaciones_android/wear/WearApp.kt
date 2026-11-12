package com.operaciones.operaciones_android.wear

import android.app.Application
import com.operaciones.operaciones_android.wear.network.WearOfflineNetwork

class WearApp : Application() {
    override fun onCreate() {
        super.onCreate()
        WearOfflineNetwork.init(this)
    }
}
