package com.personalvault.app.app

import android.app.Application

/**
 * Application entry point initializing non-secret application dependencies.
 * Never unlocks the vault automatically on launch.
 */
class PersonalVaultApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(this)
    }
}
