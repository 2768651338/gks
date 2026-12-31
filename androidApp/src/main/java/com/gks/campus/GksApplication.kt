package com.gks.campus

import android.app.Application

class GksApplication : Application() {
    lateinit var app: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        app = AppContainer(this)
    }
}
