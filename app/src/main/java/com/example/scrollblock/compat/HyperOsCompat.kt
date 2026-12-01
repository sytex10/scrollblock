package com.example.scrollblock.compat

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log

/**
 * Xiaomi MIUI & HyperOS Uyumluluk ve Cihaz Tespit Modülü.
 */
object HyperOsCompat {

    private const val TAG = "HyperOsCompat"

    /**
     * Cihazın Xiaomi, Redmi veya POCO olup olmadığını doğrular.
     */
    fun isXiaomiDevice(): Boolean {
        val manufacturer = Build.MANUFACTURER?.lowercase() ?: ""
        val brand = Build.BRAND?.lowercase() ?: ""
        return manufacturer.contains("xiaomi") ||
            brand.contains("xiaomi") ||
            brand.contains("redmi") ||
            brand.contains("poco")
    }

    /**
     * HyperOS veya MIUI sürüm adını okur (örn: HyperOS-V1.0.x, HyperOS-V2.0.x, MIUI-V14 vb.)
     */
    fun getRomVersion(): String {
        return try {
            val systemPropertiesClass = Class.forName("android.os.SystemProperties")
            val getMethod = systemPropertiesClass.getMethod("get", String::class.java, String::class.java)

            val hyperOsVer = getMethod.invoke(null, "ro.mi.os.version.name", "") as? String
            if (!hyperOsVer.isNullOrBlank()) {
                return "HyperOS-$hyperOsVer"
            }

            val miuiVer = getMethod.invoke(null, "ro.miui.ui.version.name", "") as? String
            if (!miuiVer.isNullOrBlank()) {
                return "MIUI-$miuiVer"
            }

            if (isXiaomiDevice()) "Xiaomi-Generic" else "Standard-AOSP"
        } catch (e: Exception) {
            Log.w(TAG, "Error resolving ROM version", e)
            if (isXiaomiDevice()) "Xiaomi-Unknown" else "Standard-AOSP"
        }
    }

    fun isHyperOs(): Boolean {
        return getRomVersion().startsWith("HyperOS", ignoreCase = true)
    }

    /**
     * Xiaomi Otomatik Başlatma (Autostart) ayar ekranını açar.
     */
    fun openAutostartSettings(context: Context): Boolean {
        val intents = listOf(
            Intent().setComponent(
                ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            ),
            Intent().setComponent(
                ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.securityscan.MainActivity"
                )
            )
        )

        for (intent in intents) {
            try {
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                context.startActivity(intent)
                return true
            } catch (ignored: Exception) {
            }
        }
        return false
    }

    /**
     * Xiaomi Pil Tasarrufu / Kısıtlama Yok ayar ekranını açar.
     */
    fun openBatteryOptimizationSettings(context: Context): Boolean {
        return try {
            val intent = Intent().apply {
                component = ComponentName(
                    "com.miui.powerkeeper",
                    "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
                )
                putExtra("package_name", context.packageName)
                putExtra("package_label", context.applicationInfo.loadLabel(context.packageManager).toString())
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            try {
                val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(fallbackIntent)
                true
            } catch (ex: Exception) {
                false
            }
        }
    }
}
