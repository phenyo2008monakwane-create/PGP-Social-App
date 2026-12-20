package com.example.data

import android.content.Context

/**
 * Private per-device key store visible and usable ONLY by the verified CEO/Admin account.
 * No API key is ever bundled inside the APK or BuildConfig.
 */
object GeminiKeyStore {
    private const val PREFS_NAME = "pgp_admin_gemini_prefs"
    private const val KEY_ADMIN_GEMINI_API = "admin_personal_gemini_api_key"

    fun isPlausibleApiKey(raw: String?): Boolean {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.length < 16) return false
        val upper = cleaned.uppercase()
        if (upper.startsWith("REPLACE_WITH") ||
            upper.startsWith("YOUR_") ||
            upper.startsWith("TODO") ||
            upper.contains("DEFAULT_VALUE")
        ) {
            return false
        }
        return !cleaned.contains(' ') && !cleaned.contains('\n')
    }

    fun getAdminSavedKey(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ADMIN_GEMINI_API, null)?.trim()
        return raw?.takeIf { isPlausibleApiKey(it) }
    }

    fun hasAdminPersonalKey(context: Context): Boolean = getAdminSavedKey(context) != null

    fun saveAdminApiKey(context: Context, rawKey: String): Boolean {
        val cleaned = rawKey.trim()
        if (!isPlausibleApiKey(cleaned)) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.edit().putString(KEY_ADMIN_GEMINI_API, cleaned).commit()
    }

    fun clearAdminApiKey(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_ADMIN_GEMINI_API).commit()
    }

    fun maskKey(key: String?): String {
        val cleaned = key?.trim().orEmpty()
        if (cleaned.length <= 8) return "••••••••"
        return "${cleaned.take(6)}••••${cleaned.takeLast(4)}"
    }
}
