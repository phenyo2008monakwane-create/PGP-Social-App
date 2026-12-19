package com.example.util

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import java.io.File
import java.security.MessageDigest

object IdentityLockHelper {

    fun hashOmangId(omangDigits: String): String {
        val clean = omangDigits.filter(Char::isDigit)
        return sha256Hex("pgpsocial_bw_omang_v1|$clean")
    }

    fun normalizePhoneKey(phoneE164: String): String =
        phoneE164.filter(Char::isDigit)

    @SuppressLint("HardwareIds")
    fun getDeviceLockHash(context: Context): String {
        val rawAndroidId = try {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        } catch (_: Exception) {
            null
        }.orEmpty().ifBlank {
            "${android.os.Build.BRAND}_${android.os.Build.MODEL}_${context.packageName}"
        }
        return sha256Hex("pgpsocial_bw_device_v1|$rawAndroidId")
    }

    fun getLocalClipFile(context: Context, postId: String): File? {
        if (postId.isBlank()) return null
        val safeId = postId.replace(Regex("[^a-zA-Z0-9_\\-]"), "")
        if (safeId.isBlank()) return null
        val file = File(File(context.filesDir, "pgp_clips"), "$safeId.mp4")
        return file.takeIf { it.exists() && it.length() > 1024L }
    }

    fun persistLocalClipFile(context: Context, postId: String, sourcePath: String?): File? {
        if (postId.isBlank() || sourcePath.isNullOrBlank()) return null
        val source = File(sourcePath)
        if (!source.exists() || source.length() <= 1024L) return null
        val safeId = postId.replace(Regex("[^a-zA-Z0-9_\\-]"), "")
        if (safeId.isBlank()) return null
        val dir = File(context.filesDir, "pgp_clips").apply { mkdirs() }
        val dest = File(dir, "$safeId.mp4")
        return try {
            source.copyTo(dest, overwrite = true)
            dest
        } catch (_: Exception) {
            null
        }
    }

    fun getLocalAudioFile(context: Context, postId: String): File? {
        if (postId.isBlank()) return null
        val safeId = postId.replace(Regex("[^a-zA-Z0-9_\\-]"), "")
        if (safeId.isBlank()) return null
        val dir = File(context.filesDir, "pgp_audio")
        if (!dir.exists()) return null
        return dir.listFiles()
            ?.firstOrNull { it.nameWithoutExtension == safeId && it.exists() && it.length() > 256L }
    }

    fun persistLocalAudioFile(
        context: Context,
        postId: String,
        sourcePath: String?,
        fileExt: String? = null
    ): File? {
        if (postId.isBlank() || sourcePath.isNullOrBlank()) return null
        val source = File(sourcePath)
        if (!source.exists() || source.length() <= 256L) return null
        val safeId = postId.replace(Regex("[^a-zA-Z0-9_\\-]"), "")
        if (safeId.isBlank()) return null
        val safeExt = (fileExt ?: source.extension)
            .lowercase(java.util.Locale.US)
            .filter { it.isLetterOrDigit() }
            .take(6)
            .ifBlank { "mp3" }
        val dir = File(context.filesDir, "pgp_audio").apply { mkdirs() }
        val dest = File(dir, "$safeId.$safeExt")
        return try {
            source.copyTo(dest, overwrite = true)
            dest
        } catch (_: Exception) {
            null
        }
    }

    fun clearAllLocalClips(context: Context) {
        try {
            File(context.filesDir, "pgp_clips").deleteRecursively()
        } catch (_: Exception) {
        }
        try {
            File(context.filesDir, "pgp_audio").deleteRecursively()
        } catch (_: Exception) {
        }
        try {
            context.cacheDir.listFiles()?.forEach { file ->
                if (file.name.startsWith("pgp_live_clip_") ||
                    file.name.startsWith("pgp_clip_") ||
                    file.name.startsWith("pgp_remote_") ||
                    file.name.startsWith("pgp_imported_audio_") ||
                    file.name.startsWith("pgp_remote_audio_")
                ) {
                    file.delete()
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
