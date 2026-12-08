package com.example.data.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val HARNESS_PREFS_NAME = "medas_appcheck_mode"
private const val HARNESS_SEEDED_KEY = "harness_debug_token_seeded"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

@Volatile
private var appCheckProviderInstalled = false

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val appContext = context.applicationContext ?: context
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            val initialized = FirebaseApp.initializeApp(appContext)
            if (initialized == null && FirebaseApp.getApps(appContext).isEmpty()) {
                Log.w(TAG, "FirebaseApp could not be initialized (google-services.json/resources missing). Skipping App Check.")
                return
            }
        }

        val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim().orEmpty()
        val harnessPrefs = appContext.getSharedPreferences(HARNESS_PREFS_NAME, Context.MODE_PRIVATE)

        // Avoid re-installing on Activity recreation unless a fresh harness debug token was passed.
        if (appCheckProviderInstalled && debugToken.isEmpty()) {
            return
        }

        if (BuildConfig.DEBUG && debugToken.isNotEmpty()) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val debugPrefs = appContext.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            // Synchronous commit() guarantees DebugAppCheckProviderFactory reads the token immediately.
            debugPrefs.edit()
                .putString(DEBUG_SECRET_KEY, debugToken)
                .commit()
            harnessPrefs.edit()
                .putBoolean(HARNESS_SEEDED_KEY, true)
                .commit()

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            appCheckProviderInstalled = true
            Log.d(TAG, "DebugAppCheckProviderFactory installed with harness debug secret.")
            return
        }

        // If a previous launch inside the automated harness already seeded a registered debug token, keep using it.
        if (BuildConfig.DEBUG && harnessPrefs.getBoolean(HARNESS_SEEDED_KEY, false)) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            appCheckProviderInstalled = true
            Log.d(TAG, "DebugAppCheckProviderFactory installed with previously seeded harness secret.")
            return
        }

        // Physical Android devices (both debug sideloaded APKs and release builds):
        // Use RecaptchaAppCheckProviderFactory with the project's registered reCAPTCHA Enterprise site key.
        // Installing DebugAppCheckProviderFactory without a registered token generates a random UUID that
        // Firebase App Check rejects with 403, breaking Firebase AI Logic calls on user phones.
        val resId = appContext.resources.getIdentifier(
            RECAPTCHA_SITE_KEY_RES,
            "string",
            appContext.packageName
        )
        if (resId != 0) {
            val siteKey = appContext.getString(resId).trim()
            if (siteKey.isNotBlank()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                appCheckProviderInstalled = true
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                return
            } else {
                Log.e(TAG, "recaptcha_site_key resource string is blank.")
            }
        } else {
            Log.e(TAG, "recaptcha_site_key string resource not found in package.")
        }
    } catch (t: Throwable) {
        Log.e(TAG, "Failed to initialize Firebase App Check", t)
    }
}
