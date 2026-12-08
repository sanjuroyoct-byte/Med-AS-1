package com.example.data.ai

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.recaptcha.Recaptcha
import com.google.android.recaptcha.RecaptchaAction
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.appcheck.AppCheckProvider
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.AppCheckToken
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val HARNESS_PREFS_NAME = "medas_appcheck_mode"
private const val HARNESS_SEEDED_KEY = "harness_debug_token_seeded"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private const val EXCHANGE_RECAPTCHA_URL_TEMPLATE =
    "https://firebaseappcheck.googleapis.com/v1/projects/%s/apps/%s:exchangeRecaptchaEnterpriseToken?key=%s"

@Volatile
private var appCheckProviderInstalled = false

@Volatile
private var activeAppCheckMode: String = "UNINITIALIZED"

@Volatile
private var lastAppCheckDiagnosticError: String? = null

fun getLastAppCheckDiagnosticError(): String? = lastAppCheckDiagnosticError

fun getActiveAppCheckMode(): String = activeAppCheckMode

fun isLikelyValidAppCheckJwt(token: String?): Boolean {
    if (token.isNullOrBlank()) return false
    val parts = token.split('.')
    if (parts.size != 3) return false
    // Firebase App Check dummy error tokens are single-segment base64 JSON like {"error":"UNKNOWN_ERROR"}
    return parts.all { it.isNotBlank() }
}

private fun resolveRecaptchaSiteKey(appContext: Context): String {
    val direct = runCatching { appContext.getString(R.string.recaptcha_site_key).trim() }.getOrDefault("")
    if (direct.isNotBlank()) return direct

    val resId = appContext.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        appContext.packageName
    )
    if (resId != 0) {
        val byName = runCatching { appContext.getString(resId).trim() }.getOrDefault("")
        if (byName.isNotBlank()) return byName
    }
    return ""
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val appContext = context.applicationContext ?: context
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            val initialized = FirebaseApp.initializeApp(appContext)
            if (initialized == null && FirebaseApp.getApps(appContext).isEmpty()) {
                Log.w(TAG, "FirebaseApp could not be initialized (google-services.json/resources missing). Skipping App Check.")
                lastAppCheckDiagnosticError = "FirebaseApp not initialized (missing google-services config)."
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
            activeAppCheckMode = "DEBUG_HARNESS"
            lastAppCheckDiagnosticError = null
            Log.d(TAG, "DebugAppCheckProviderFactory installed with harness debug secret.")
            return
        }

        // If a previous launch inside the automated harness already seeded a registered debug token, keep using it.
        if (BuildConfig.DEBUG && harnessPrefs.getBoolean(HARNESS_SEEDED_KEY, false)) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            appCheckProviderInstalled = true
            activeAppCheckMode = "DEBUG_HARNESS_CACHED"
            lastAppCheckDiagnosticError = null
            Log.d(TAG, "DebugAppCheckProviderFactory installed with previously seeded harness secret.")
            return
        }

        // Physical Android devices (both debug sideloaded APKs and release builds):
        // Install a resilient reCAPTCHA Enterprise provider that delegates to the official
        // RecaptchaAppCheckProviderFactory and automatically recovers if an earlier cold-start
        // Recaptcha.fetchTaskClient call failed and remained cached in ProviderMultiResourceComponent.
        val siteKey = resolveRecaptchaSiteKey(appContext)
        if (siteKey.isNotBlank()) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                ResilientRecaptchaAppCheckProviderFactory(siteKey)
            )
            FirebaseAppCheck.getInstance().setTokenAutoRefreshEnabled(true)
            appCheckProviderInstalled = true
            activeAppCheckMode = "RECAPTCHA_RESILIENT"
            lastAppCheckDiagnosticError = null
            Log.d(TAG, "ResilientRecaptchaAppCheckProviderFactory installed.")
            return
        } else {
            lastAppCheckDiagnosticError = "recaptcha_site_key string resource is missing or blank."
            Log.e(TAG, "recaptcha_site_key string resource not found or blank in package.")
        }
    } catch (t: Throwable) {
        lastAppCheckDiagnosticError = "${t::class.simpleName}: ${t.localizedMessage ?: "App Check init error"}"
        Log.e(TAG, "Failed to initialize Firebase App Check", t)
    }
}

/**
 * Ensures Firebase App Check is configured and attempts to fetch/refresh a valid JWT token
 * prior to calling Firebase AI Logic. Never throws into unit tests when FirebaseApp is absent,
 * and records exact diagnostic details if attestation fails on a physical device.
 */
suspend fun ensureAppCheckReadyForAi(context: Context?, forceRefresh: Boolean = false): String? {
    if (context == null) return null
    val appContext = context.applicationContext ?: context
    if (!appCheckProviderInstalled) {
        configureAppCheck(appContext, null)
    }
    if (FirebaseApp.getApps(appContext).isEmpty()) {
        return null
    }

    return try {
        val appCheck = FirebaseAppCheck.getInstance()
        val firstToken = runCatching {
            withTimeout(15_000L) { appCheck.getAppCheckToken(forceRefresh).awaitTask() }
        }
        val firstJwt = firstToken.getOrNull()?.token
        if (isLikelyValidAppCheckJwt(firstJwt)) {
            lastAppCheckDiagnosticError = null
            return firstJwt
        }
        firstToken.exceptionOrNull()?.let { err ->
            Log.w(TAG, "Initial App Check token fetch failed (${err.message}); retrying with forceRefresh=true")
        }

        if (!forceRefresh) {
            val refreshed = runCatching {
                withTimeout(18_000L) { appCheck.getAppCheckToken(true).awaitTask() }
            }
            val refreshedJwt = refreshed.getOrNull()?.token
            if (isLikelyValidAppCheckJwt(refreshedJwt)) {
                lastAppCheckDiagnosticError = null
                return refreshedJwt
            }
            refreshed.exceptionOrNull()?.let { err ->
                val detail = formatAppCheckException(err)
                lastAppCheckDiagnosticError = detail
                Log.e(TAG, "Forced App Check refresh failed: $detail", err)
            }
        } else {
            firstToken.exceptionOrNull()?.let { err ->
                lastAppCheckDiagnosticError = formatAppCheckException(err)
            }
        }
        null
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        lastAppCheckDiagnosticError = formatAppCheckException(t)
        Log.e(TAG, "ensureAppCheckReadyForAi failed: $lastAppCheckDiagnosticError", t)
        null
    }
}

/**
 * Enhances opaque "Firebase App Check token is invalid." errors with the exact underlying
 * attestation/exchange failure reason captured during token acquisition.
 */
fun enrichAppCheckErrorMessage(rawMessage: String?): String {
    val base = rawMessage?.trim().orEmpty()
    if (!base.contains("app check", ignoreCase = true) && !base.contains("attestation", ignoreCase = true)) {
        return base
    }
    val detail = lastAppCheckDiagnosticError?.trim().orEmpty()
    if (detail.isBlank() || base.contains(detail, ignoreCase = true)) {
        return base
    }
    return "$base ($detail)"
}

private fun formatAppCheckException(t: Throwable): String {
    val cause = t.cause
    val msg = t.localizedMessage?.replace("\n", " ")?.trim().orEmpty()
    val causeMsg = cause?.localizedMessage?.replace("\n", " ")?.trim().orEmpty()
    val combined = when {
        msg.isNotBlank() && causeMsg.isNotBlank() && !msg.contains(causeMsg, ignoreCase = true) ->
            "$msg — $causeMsg"
        msg.isNotBlank() -> msg
        causeMsg.isNotBlank() -> causeMsg
        else -> t::class.simpleName ?: "Unknown App Check error"
    }
    return combined.take(220)
}

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        if (!cont.isActive) return@addOnCompleteListener
        val exception = task.exception
        when {
            exception != null -> cont.resumeWithException(exception)
            task.isCanceled -> cont.cancel()
            else -> cont.resume(task.result)
        }
    }
}

private class SimpleAppCheckToken(
    private val jwt: String,
    private val expireMillis: Long
) : AppCheckToken() {
    override fun getToken(): String = jwt
    override fun getExpireTimeMillis(): Long = expireMillis
}

/**
 * Resilient wrapper around [RecaptchaAppCheckProviderFactory]:
 * 1. Delegates to the official Firebase reCAPTCHA Enterprise provider first.
 * 2. If the official provider fails (e.g. cold-start Recaptcha.fetchTaskClient failure permanently
 *    cached inside ProviderMultiResourceComponent, or cert-header mismatch on a debug APK),
 *    fetches a fresh RecaptchaTasksClient and exchanges the attestation token directly while
 *    recording the exact root cause for diagnostics.
 */
private class ResilientRecaptchaAppCheckProviderFactory(
    private val siteKey: String
) : AppCheckProviderFactory {
    override fun create(firebaseApp: FirebaseApp): AppCheckProvider {
        return ResilientRecaptchaAppCheckProvider(firebaseApp, siteKey)
    }
}

private class ResilientRecaptchaAppCheckProvider(
    private val firebaseApp: FirebaseApp,
    private val siteKey: String
) : AppCheckProvider {
    private val officialDelegate: AppCheckProvider? = runCatching {
        RecaptchaAppCheckProviderFactory.getInstance(siteKey).create(firebaseApp)
    }.onFailure { err ->
        lastAppCheckDiagnosticError = "Official reCAPTCHA provider init failed: ${formatAppCheckException(err)}"
        Log.w(TAG, lastAppCheckDiagnosticError.orEmpty(), err)
    }.getOrNull()

    private val ioExecutor = Executors.newSingleThreadExecutor()

    override fun getToken(): Task<AppCheckToken> = fetchResilientToken(limitedUse = false)

    override fun getLimitedUseToken(): Task<AppCheckToken> = fetchResilientToken(limitedUse = true)

    private fun fetchResilientToken(limitedUse: Boolean): Task<AppCheckToken> {
        val tcs = TaskCompletionSource<AppCheckToken>()
        val delegateTask = if (officialDelegate != null) {
            if (limitedUse) officialDelegate.limitedUseToken else officialDelegate.token
        } else {
            null
        }

        if (delegateTask == null) {
            runDirectFreshRecaptchaExchange(limitedUse, tcs, delegateFailure = null)
            return tcs.task
        }

        delegateTask.addOnCompleteListener(ioExecutor) { task ->
            if (task.isSuccessful) {
                val token = task.result
                if (token != null && isLikelyValidAppCheckJwt(token.token)) {
                    lastAppCheckDiagnosticError = null
                    tcs.trySetResult(token)
                    return@addOnCompleteListener
                }
            }
            val delegateErr = task.exception
            Log.w(
                TAG,
                "Official RecaptchaAppCheckProvider failed (${delegateErr?.message}); retrying with fresh reCAPTCHA client."
            )
            runDirectFreshRecaptchaExchange(limitedUse, tcs, delegateFailure = delegateErr)
        }
        return tcs.task
    }

    private fun runDirectFreshRecaptchaExchange(
        limitedUse: Boolean,
        tcs: TaskCompletionSource<AppCheckToken>,
        delegateFailure: Exception?
    ) {
        val app = firebaseApp.applicationContext as? Application
        if (app == null) {
            val err = FirebaseException(
                "Application context unavailable for reCAPTCHA App Check."
            )
            lastAppCheckDiagnosticError = err.message
            tcs.trySetException(err)
            return
        }

        Recaptcha.fetchTaskClient(app, siteKey)
            .addOnCompleteListener(ioExecutor) { clientTask ->
                if (!clientTask.isSuccessful || clientTask.result == null) {
                    val cause = clientTask.exception ?: delegateFailure
                        ?: FirebaseException("reCAPTCHA client initialization failed.")
                    val detail = "reCAPTCHA client init failed: ${formatAppCheckException(cause)}"
                    lastAppCheckDiagnosticError = detail
                    Log.e(TAG, detail, cause)
                    tcs.trySetException(FirebaseException(detail, cause))
                    return@addOnCompleteListener
                }

                clientTask.result.executeTask(RecaptchaAction.custom("fire_app_check"), 15_000L)
                    .addOnCompleteListener(ioExecutor) { execTask ->
                        if (!execTask.isSuccessful || execTask.result.isNullOrBlank()) {
                            val cause = execTask.exception ?: delegateFailure
                                ?: FirebaseException("reCAPTCHA attestation execution failed.")
                            val detail = "reCAPTCHA execute failed: ${formatAppCheckException(cause)}"
                            lastAppCheckDiagnosticError = detail
                            Log.e(TAG, detail, cause)
                            tcs.trySetException(FirebaseException(detail, cause))
                            return@addOnCompleteListener
                        }

                        val recaptchaToken = execTask.result
                        ioExecutor.execute {
                            try {
                                val exchanged = exchangeRecaptchaTokenWithRetry(
                                    recaptchaToken = recaptchaToken,
                                    limitedUse = limitedUse
                                )
                                lastAppCheckDiagnosticError = null
                                tcs.trySetResult(exchanged)
                            } catch (e: Exception) {
                                val detail = "App Check token exchange failed: ${formatAppCheckException(e)}"
                                lastAppCheckDiagnosticError = detail
                                Log.e(TAG, detail, e)
                                tcs.trySetException(FirebaseException(detail, e))
                            }
                        }
                    }
            }
    }

    private fun exchangeRecaptchaTokenWithRetry(
        recaptchaToken: String,
        limitedUse: Boolean
    ): AppCheckToken {
        return try {
            performExchangeRequest(recaptchaToken, limitedUse, includeCertHeader = true)
        } catch (firstErr: Exception) {
            val msg = firstErr.message.orEmpty().lowercase()
            if ("403" in msg || "400" in msg || "cert" in msg || "blocked" in msg) {
                Log.w(TAG, "Exchange with X-Android-Cert failed (${firstErr.message}); retrying without cert header.")
                try {
                    performExchangeRequest(recaptchaToken, limitedUse, includeCertHeader = false)
                } catch (_: Exception) {
                    throw firstErr
                }
            } else {
                throw firstErr
            }
        }
    }

    private fun performExchangeRequest(
        recaptchaToken: String,
        limitedUse: Boolean,
        includeCertHeader: Boolean
    ): AppCheckToken {
        val opts = firebaseApp.options
        val projectId = opts.projectId?.trim().orEmpty()
        val appId = opts.applicationId.trim()
        val apiKey = opts.apiKey.trim()
        if (projectId.isBlank() || appId.isBlank() || apiKey.isBlank()) {
            throw FirebaseException("Missing Firebase projectId/appId/apiKey for App Check exchange.")
        }

        val url = URL(String.format(EXCHANGE_RECAPTCHA_URL_TEMPLATE, projectId, appId, apiKey))
        val payload = JSONObject().apply {
            put("recaptchaEnterpriseToken", recaptchaToken)
            if (limitedUse) put("limited_use", true)
        }.toString().toByteArray(Charsets.UTF_8)

        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 15_000
            doOutput = true
            setFixedLengthStreamingMode(payload.size)
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("X-Android-Package", firebaseApp.applicationContext.packageName)
            if (includeCertHeader) {
                getPackageSha1Hex(firebaseApp.applicationContext)?.let { sha1 ->
                    setRequestProperty("X-Android-Cert", sha1)
                }
            }
        }

        return try {
            conn.outputStream.use { it.write(payload) }
            val statusCode = conn.responseCode
            val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }.orEmpty()

            if (statusCode !in 200..299) {
                val parsedMsg = runCatching {
                    JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                throw FirebaseException(
                    "HTTP $statusCode ${parsedMsg.ifBlank { body.take(160) }}"
                )
            }

            val json = JSONObject(body)
            val jwt = json.optString("token").trim()
            if (!isLikelyValidAppCheckJwt(jwt)) {
                throw FirebaseException("App Check exchange returned an invalid JWT.")
            }
            val ttlStr = json.optString("ttl", "3600s").trim()
            val ttlSeconds = ttlStr.removeSuffix("s").toDoubleOrNull()?.toLong() ?: 3600L
            val expireTimeMillis = System.currentTimeMillis() + (ttlSeconds * 1000L)
            SimpleAppCheckToken(jwt = jwt, expireMillis = expireTimeMillis)
        } finally {
            conn.disconnect()
        }
    }

    @Suppress("DEPRECATION")
    private fun getPackageSha1Hex(context: Context): String? {
        return runCatching {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = info.signingInfo ?: return null
                if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
            }
            val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return null
            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString("") { "%02X".format(it) }
        }.getOrNull()
    }
}
