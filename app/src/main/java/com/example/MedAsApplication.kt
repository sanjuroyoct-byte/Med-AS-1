package com.example

import android.app.Application
import android.util.Log
import com.example.data.ai.configureAppCheck
import com.example.di.AppContainer

class MedAsApplication : Application() {
    var container: AppContainer? = null
        private set

    var startupError: String? = null
        private set

    override fun onCreate() {
        super.onCreate()
        try {
            // Initialize Firebase App Check BEFORE any Firebase service (AI Logic, Firestore, Storage)
            // is touched so RecaptchaAppCheckProvider warms up immediately on app startup.
            configureAppCheck(this, null)
        } catch (t: Throwable) {
            Log.e(TAG, "App Check pre-init failed safely during Application.onCreate", t)
        }
        try {
            container = AppContainer(this)
            Log.d(TAG, "MedAsApplication initialized AppContainer successfully.")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize AppContainer during Application.onCreate", t)
            startupError = "${t::class.simpleName}: ${t.localizedMessage ?: "Startup failure"}"
        }
    }

    private companion object {
        const val TAG = "MedAsApplication"
    }
}
