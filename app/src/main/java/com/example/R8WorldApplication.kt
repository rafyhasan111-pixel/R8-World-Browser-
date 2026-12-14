package com.example

import android.app.Application
import com.example.di.AppContainer

class R8WorldApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::container.isInitialized) {
            container.tabManager.onTrimMemory(level)
        }
    }
}
