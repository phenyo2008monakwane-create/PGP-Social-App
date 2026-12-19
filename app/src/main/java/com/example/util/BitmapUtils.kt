package com.example.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Base64
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream

object BitmapUtils {

    fun resizeBitmap(bitmap: Bitmap, maxDimension: Int = 720): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDimension && height <= maxDimension) return bitmap

        val scale = if (width >= height) {
            maxDimension.toFloat() / width.toFloat()
        } else {
            maxDimension.toFloat() / height.toFloat()
        }
        val targetW = (width * scale).toInt().coerceAtLeast(1)
        val targetH = (height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    fun toBase64DataUri(bitmap: Bitmap, maxDimension: Int = 640, quality: Int = 72): String {
        val scaled = resizeBitmap(bitmap, maxDimension)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        val bytes = out.toByteArray()
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return "data:image/jpeg;base64,$encoded"
    }

    fun fromBase64DataUri(dataUri: String?): Bitmap? {
        if (dataUri.isNullOrBlank()) return null
        return try {
            val base64Part = dataUri.substringAfter("base64,", dataUri)
            val decoded = Base64.decode(base64Part, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(decoded, 0, decoded.size)
        } catch (_: Exception) {
            null
        }
    }

    fun transformBitmap(
        bitmap: Bitmap,
        rotationDegrees: Float = 0f,
        mirrorHorizontally: Boolean = false
    ): Bitmap {
        val normalizedRotation = (((rotationDegrees % 360f) + 360f) % 360f).toInt()
        if (normalizedRotation == 0 && !mirrorHorizontally) return bitmap

        val srcW = bitmap.width
        val srcH = bitmap.height
        if (normalizedRotation % 90 == 0) {
            val outW = if (normalizedRotation == 90 || normalizedRotation == 270) srcH else srcW
            val outH = if (normalizedRotation == 90 || normalizedRotation == 270) srcW else srcH
            val srcPixels = IntArray(srcW * srcH)
            val dstPixels = IntArray(outW * outH)
            bitmap.getPixels(srcPixels, 0, srcW, 0, 0, srcW, srcH)

            for (sy in 0 until srcH) {
                val srcRow = sy * srcW
                for (sx in 0 until srcW) {
                    val rx: Int
                    val ry: Int
                    when (normalizedRotation) {
                        90 -> {
                            rx = srcH - 1 - sy
                            ry = sx
                        }
                        180 -> {
                            rx = srcW - 1 - sx
                            ry = srcH - 1 - sy
                        }
                        270 -> {
                            rx = sy
                            ry = srcW - 1 - sx
                        }
                        else -> {
                            rx = sx
                            ry = sy
                        }
                    }
                    val dx = if (mirrorHorizontally) outW - 1 - rx else rx
                    dstPixels[ry * outW + dx] = srcPixels[srcRow + sx]
                }
            }
            val config = bitmap.config ?: Bitmap.Config.ARGB_8888
            return Bitmap.createBitmap(outW, outH, config).apply {
                setPixels(dstPixels, 0, outW, 0, 0, outW, outH)
            }
        }

        val matrix = Matrix().apply { postRotate(rotationDegrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, srcW, srcH, matrix, true)
        if (!mirrorHorizontally) return rotated
        val rw = rotated.width
        val rh = rotated.height
        val pixels = IntArray(rw * rh)
        rotated.getPixels(pixels, 0, rw, 0, 0, rw, rh)
        for (row in 0 until rh) {
            val rowOffset = row * rw
            var left = rowOffset
            var right = rowOffset + rw - 1
            while (left < right) {
                val tmp = pixels[left]
                pixels[left] = pixels[right]
                pixels[right] = tmp
                left++
                right--
            }
        }
        val config = rotated.config ?: Bitmap.Config.ARGB_8888
        return Bitmap.createBitmap(rw, rh, config).apply {
            setPixels(pixels, 0, rw, 0, 0, rw, rh)
        }
    }

    fun imageProxyToBitmap(imageProxy: ImageProxy, mirrorHorizontally: Boolean = false): Bitmap {
        val bitmap = imageProxy.toBitmap()
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees.toFloat()
        return transformBitmap(
            bitmap = bitmap,
            rotationDegrees = rotationDegrees,
            mirrorHorizontally = mirrorHorizontally
        )
    }
}
