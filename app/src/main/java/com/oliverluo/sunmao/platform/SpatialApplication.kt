package com.oliverluo.sunmao.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.oliverluo.sunmao.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
