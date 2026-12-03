package com.oliverluo.sunmao.platform

import android.app.Application
import android.content.Context
import com.pico.spatial.ui.foundation.dsl.launch
import com.oliverluo.sunmao.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        appContext = applicationContext
        launch(::mainApp)
    }

    companion object {
        @Volatile
        lateinit var appContext: Context
            private set

        fun hasContext(): Boolean = ::appContext.isInitialized
    }
}
