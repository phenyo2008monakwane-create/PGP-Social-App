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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

private const val DIAGNOSTICS_PREFS = "pgp_appcheck_diagnostics"
private const val KEY_COOLDOWN_UNTIL_MS = "cooldown_until_ms"
private const val KEY_LAST_ERROR_SUMMARY = "last_error_summary"
const val APP_CHECK_COOLDOWN_MS = 120_000L

sealed interface AppCheckHealthState {
    data object Ready : AppCheckHealthState
    data object Checking : AppCheckHealthState
    data class Verified(val provider: String, val checkedAtMs: Long) : AppCheckHealthState
    data class Failed(
        val provider: String,
        val versionLabel: String,
        val rawDetail: String,
        val cooldownUntilMs: Long
    ) : AppCheckHealthState
}

data class AppCheckConfigSnapshot(
    val projectId: String,
    val packageName: String,
    val androidAppId: String,
    val recaptchaSiteKey: String,
    val providerLabel: String,
    val versionLabel: String
) {
    fun buildCopyChecklist(rawErrorDetail: String? = null): String = buildString {
        appendLine("PGP Social — Firebase App Check Setup Checklist")
        appendLine("Version: $versionLabel")
        appendLine("Provider: $providerLabel")
        appendLine("Project ID: $projectId")
        appendLine("Package Name: $packageName")
        appendLine("Android App ID: $androidAppId")
        if (recaptchaSiteKey.isNotBlank()) {
            appendLine("reCAPTCHA Enterprise Key: $recaptchaSiteKey")
        }
        appendLine()
        appendLine("1. Google Cloud Console -> Security -> reCAPTCHA Enterprise:")
        appendLine("   Enable reCAPTCHA Enterprise API, confirm key type is Android, and allow $packageName.")
        appendLine("2. Firebase Console -> App Check -> Apps:")
        appendLine("   Select $packageName ($androidAppId) and confirm reCAPTCHA Enterprise uses that Android key.")
        appendLine("3. Firebase Console -> App Check -> APIs:")
        appendLine("   Check Firebase AI Logic enforcement status (pause enforcement while testing sideloaded debug APKs if needed).")
        if (!rawErrorDetail.isNullOrBlank()) {
            appendLine()
            appendLine("Last Detail: $rawErrorDetail")
        }
    }.trim()
}

@Volatile
var activeAppCheckProviderLabel: String = "unconfigured"
    private set

@Volatile
var lastAppCheckError: String? = null
    private set

@Volatile
private var installedFactoryKey: String? = null

fun currentAppVersionLabel(): String = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"

fun readAppCheckConfigSnapshot(context: Context): AppCheckConfigSnapshot {
    fun readStringRes(name: String): String {
        val id = context.resources.getIdentifier(name, "string", context.packageName)
        return if (id != 0) context.getString(id).trim() else ""
    }
    return AppCheckConfigSnapshot(
        projectId = readStringRes("project_id").ifBlank { "gen-lang-client-0598810250" },
        packageName = BuildConfig.APPLICATION_ID,
        androidAppId = readStringRes("google_app_id"),
        recaptchaSiteKey = readStringRes(RECAPTCHA_SITE_KEY_RES),
        providerLabel = activeAppCheckProviderLabel,
        versionLabel = currentAppVersionLabel()
    )
}

object AppCheckDiagnosticsStore {
    private val _healthState = MutableStateFlow<AppCheckHealthState>(AppCheckHealthState.Ready)
    val healthState: StateFlow<AppCheckHealthState> = _healthState.asStateFlow()

    @Volatile
    private var cooldownUntilMs: Long = 0L

    fun hydrate(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val prefs = context.applicationContext.getSharedPreferences(DIAGNOSTICS_PREFS, Context.MODE_PRIVATE)
        val savedCooldown = prefs.getLong(KEY_COOLDOWN_UNTIL_MS, 0L)
        val savedError = prefs.getString(KEY_LAST_ERROR_SUMMARY, null)?.takeIf { it.isNotBlank() }
        if (savedCooldown > nowMs) {
            cooldownUntilMs = savedCooldown
            lastAppCheckError = savedError
            _healthState.value = AppCheckHealthState.Failed(
                provider = activeAppCheckProviderLabel,
                versionLabel = currentAppVersionLabel(),
                rawDetail = savedError ?: "Firebase App Check attestation failed.",
                cooldownUntilMs = savedCooldown
            )
        } else {
            cooldownUntilMs = 0L
            if (savedCooldown != 0L) {
                prefs.edit().remove(KEY_COOLDOWN_UNTIL_MS).apply()
            }
            if (savedError != null && _healthState.value is AppCheckHealthState.Ready) {
                lastAppCheckError = savedError
                _healthState.value = AppCheckHealthState.Failed(
                    provider = activeAppCheckProviderLabel,
                    versionLabel = currentAppVersionLabel(),
                    rawDetail = savedError,
                    cooldownUntilMs = 0L
                )
            }
        }
    }

    fun remainingCooldownSeconds(nowMs: Long = System.currentTimeMillis()): Long {
        val diffMs = cooldownUntilMs - nowMs
        return if (diffMs > 0L) (diffMs + 999L) / 1000L else 0L
    }

    fun isHardAttestationOrThrottleMessage(message: String): Boolean {
        val msg = message.lowercase()
        return "too many attempts" in msg ||
            "app attestation failed" in msg ||
            "throttled" in msg ||
            "403" in msg
    }

    fun recordFailure(
        context: Context?,
        rawDetail: String,
        applyCooldown: Boolean = isHardAttestationOrThrottleMessage(rawDetail),
        nowMs: Long = System.currentTimeMillis()
    ) {
        val cleanDetail = rawDetail.trim().ifBlank { "Firebase App Check token is invalid." }.take(320)
        val newCooldownUntil = if (applyCooldown) maxOf(cooldownUntilMs, nowMs + APP_CHECK_COOLDOWN_MS) else cooldownUntilMs
        cooldownUntilMs = newCooldownUntil
        lastAppCheckError = cleanDetail
        _healthState.value = AppCheckHealthState.Failed(
            provider = activeAppCheckProviderLabel,
            versionLabel = currentAppVersionLabel(),
            rawDetail = cleanDetail,
            cooldownUntilMs = newCooldownUntil
        )
        context?.applicationContext
            ?.getSharedPreferences(DIAGNOSTICS_PREFS, Context.MODE_PRIVATE)
            ?.edit()
            ?.putLong(KEY_COOLDOWN_UNTIL_MS, newCooldownUntil)
            ?.putString(KEY_LAST_ERROR_SUMMARY, cleanDetail)
            ?.apply()
    }

    fun recordSuccess(context: Context?, nowMs: Long = System.currentTimeMillis()) {
        cooldownUntilMs = 0L
        lastAppCheckError = null
        _healthState.value = AppCheckHealthState.Verified(
            provider = activeAppCheckProviderLabel,
            checkedAtMs = nowMs
        )
        context?.applicationContext
            ?.getSharedPreferences(DIAGNOSTICS_PREFS, Context.MODE_PRIVATE)
            ?.edit()
            ?.remove(KEY_COOLDOWN_UNTIL_MS)
            ?.remove(KEY_LAST_ERROR_SUMMARY)
            ?.apply()
    }

    fun resetForTest() {
        cooldownUntilMs = 0L
        lastAppCheckError = null
        _healthState.value = AppCheckHealthState.Ready
    }

    suspend fun probeConnection(context: Context): AppCheckHealthState {
        val remaining = remainingCooldownSeconds()
        if (remaining > 0L) {
            val current = _healthState.value
            if (current is AppCheckHealthState.Failed) {
                return current
            }
        }
        _healthState.value = AppCheckHealthState.Checking
        return try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            val tokenResult = withTimeout(12_000L) {
                FirebaseAppCheck.getInstance().getAppCheckToken(false).await()
            }
            if (tokenResult.token.isNotBlank()) {
                recordSuccess(context)
            } else {
                recordFailure(
                    context = context,
                    rawDetail = "Received an empty Firebase App Check token.",
                    applyCooldown = false
                )
            }
            _healthState.value
        } catch (e: CancellationException) {
            _healthState.value = AppCheckHealthState.Ready
            throw e
        } catch (e: Exception) {
            val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            Log.e(TAG, "App Check connection probe failed", e)
            recordFailure(
                context = context,
                rawDetail = detail,
                applyCooldown = isHardAttestationOrThrottleMessage(detail)
            )
            _healthState.value
        }
    }
}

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
                        AppCheckDiagnosticsStore.recordSuccess(context)
                        Log.d(TAG, "Debug App Check token ready.")
                    }
                    .addOnFailureListener { e ->
                        val detail = e.localizedMessage ?: e.javaClass.simpleName
                        AppCheckDiagnosticsStore.recordFailure(context, detail)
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
            AppCheckDiagnosticsStore.recordFailure(
                context = context,
                rawDetail = "recaptcha_site_key is blank or missing.",
                applyCooldown = false
            )
            Log.e(TAG, "recaptcha_site_key string resource not found or blank in package.")
        }
    } catch (e: Exception) {
        activeAppCheckProviderLabel = "init error"
        AppCheckDiagnosticsStore.recordFailure(
            context = context,
            rawDetail = e.localizedMessage ?: e.javaClass.simpleName,
            applyCooldown = false
        )
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
