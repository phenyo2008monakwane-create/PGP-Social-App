package com.example.util

import android.os.Build

object DeviceEnvironment {
    fun isAndroidEmulator(): Boolean {
        val fingerprint = Build.FINGERPRINT.lowercase()
        val model = Build.MODEL.lowercase()
        val manufacturer = Build.MANUFACTURER.lowercase()
        val brand = Build.BRAND.lowercase()
        val device = Build.DEVICE.lowercase()
        val hardware = Build.HARDWARE.lowercase()
        val product = Build.PRODUCT.lowercase()

        return fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            fingerprint.contains("emulator") ||
            fingerprint.contains("cuttlefish") ||
            fingerprint.contains("vsoc") ||
            model.contains("google_sdk") ||
            model.contains("emulator") ||
            model.contains("cuttlefish") ||
            model.contains("android sdk built for") ||
            manufacturer.contains("genymotion") ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu") ||
            hardware.contains("cutf") ||
            hardware.contains("vbox") ||
            device.contains("vsoc") ||
            device.contains("emulator") ||
            product == "sdk" ||
            product.startsWith("sdk_") ||
            product.contains("google_sdk") ||
            product.contains("vbox86p") ||
            product.contains("aosp_cf") ||
            product.contains("vsoc") ||
            product.contains("emulator") ||
            product.contains("simulator") ||
            (brand.startsWith("generic") && device.startsWith("generic"))
    }
}
