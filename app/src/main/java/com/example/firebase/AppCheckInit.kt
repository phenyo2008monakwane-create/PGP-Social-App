package com.example.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.example.util.DeviceEnvironment
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

@Volatile
var activeAppCheckProviderLabel: String = "unconfigured"
    private set

@Volatile
var lastAppCheckError: String? = null
    private set

@Volatile
private var installedFactoryKey: String? = null

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
        val hasIntentDebugToken = !debugToken.isNullOrEmpty()
        val isEmulator = DeviceEnvironment.isAndroidEmulator()

        val recaptchaResId = context.resources.getIdentifier(
            RECAPTCHA_SITE_KEY_RES,
            "string",
            context.packageName
        )
        val siteKey = if (recaptchaResId != 0) context.getString(recaptchaResId).trim() else ""

        // Use DebugAppCheckProviderFactory when running in debug mode with an explicit debug token,
        // on an emulator/virtual device, or if no reCAPTCHA site key is configured.
        val useDebugProvider = BuildConfig.DEBUG && (hasIntentDebugToken || isEmulator || siteKey.isBlank())
        val targetFactoryKey = when {
            useDebugProvider && hasIntentDebugToken -> "debug:$debugToken"
            useDebugProvider -> "debug:auto"
            siteKey.isNotBlank() -> "recaptcha:$siteKey"
            else -> "none"
        }

        val appCheck = FirebaseAppCheck.getInstance()
        val factoryChanged = installedFactoryKey != targetFactoryKey

        if (useDebugProvider) {
            if (hasIntentDebugToken) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // CRITICAL: MUST use commit() instead of apply() so the secret is written
                // synchronously before DebugAppCheckProviderFactory reads it.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            if (factoryChanged) {
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                installedFactoryKey = targetFactoryKey
            }
            activeAppCheckProviderLabel = if (hasIntentDebugToken) "Debug (token)" else "Debug (unregistered)"
            appCheck.setTokenAutoRefreshEnabled(true)
            if (hasIntentDebugToken && factoryChanged) {
                appCheck.getAppCheckToken(true)
                    .addOnSuccessListener {
                        lastAppCheckError = null
                        Log.d(TAG, "Debug App Check token ready.")
                    }
                    .addOnFailureListener { e ->
                        lastAppCheckError = e.localizedMessage ?: e.javaClass.simpleName
                        Log.e(TAG, "Debug App Check token fetch failed", e)
                    }
            }
            Log.d(TAG, "DebugAppCheckProviderFactory installed ($activeAppCheckProviderLabel).")
        } else if (siteKey.isNotBlank()) {
            if (factoryChanged) {
                appCheck.installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                installedFactoryKey = targetFactoryKey
                lastAppCheckError = null
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            }
            activeAppCheckProviderLabel = "reCAPTCHA Enterprise"
            appCheck.setTokenAutoRefreshEnabled(true)
        } else {
            activeAppCheckProviderLabel = "missing recaptcha_site_key"
            lastAppCheckError = "recaptcha_site_key is blank or missing."
            Log.e(TAG, "recaptcha_site_key string resource not found or blank in package.")
        }
    } catch (e: Exception) {
        activeAppCheckProviderLabel = "init error"
        lastAppCheckError = e.localizedMessage ?: e.javaClass.simpleName
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
