package com.example.scrollblock.security

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.example.scrollblock.detector.NodeUtils
import com.example.scrollblock.service.ScrollBlockAccessibilityService

/**
 * 11. ParentalPinGuard:
 *  - Ebeveyn Kilidi (PIN) Ayarlar / Uygulama kaldırma korumasını izole olarak yönetir.
 *  - Yalnızca ShortBan başlığı veya kaldırma onay diyalogu açıkken devreye girer.
 *  - Genel Ayarlar, Uygulama Listesi ve diğer sistem sayfalarına KESİNLİKLE müdahale etmez.
 */
class ParentalPinGuard(
    private val pinManager: PinManager
) {
    companion object {
        private const val TOAST_THROTTLE_MS = 2500L
        private const val BACK_COOLDOWN_MS = 900L
    }

    private var lastToastTime: Long = 0L
    private var lastBackTime: Long = 0L

    fun handle(
        service: AccessibilityService,
        packageName: String,
        event: AccessibilityEvent,
        rootNode: AccessibilityNodeInfo
    ): Boolean {
        if (!pinManager.isPinEnabledSync()) return false

        val isTargetSystemPackage = packageName == "com.android.settings" ||
                packageName == "com.miui.securitycenter" ||
                packageName == "com.google.android.packageinstaller" ||
                packageName == "com.android.packageinstaller" ||
                packageName == "com.samsung.android.lool"

        if (!isTargetSystemPackage) return false

        // KOŞUL B: Sistem Onay Penceresi (AlertDialog)
        val eventClassName = event.className?.toString() ?: ""
        val rootClassName = rootNode.className?.toString() ?: ""
        val isDialogWindow = eventClassName.contains("Dialog", ignoreCase = true) ||
                eventClassName.contains("AlertDialog", ignoreCase = true) ||
                rootClassName.contains("Dialog", ignoreCase = true) ||
                rootClassName.contains("AlertDialog", ignoreCase = true)

        if (isDialogWindow && isUninstallOrForceStopConfirmationDialog(rootNode)) {
            blockTamperAttempt(service, "ShortBan PIN koruması devrede! Kaldırma işlemi engellendi.")
            return true
        }

        // KOŞUL A: Özel Uygulama Bilgisi / Erişilebilirlik Detay Sayfası
        if (isAppInfoOrServiceDetailPageForShortBan(rootNode)) {
            blockTamperAttempt(service, "ShortBan PIN koruması devrede! Servisi kapatmak veya kaldırmak için önce uygulama içinden PIN kilidini açın.")
            return true
        }

        return false
    }

    private fun blockTamperAttempt(service: AccessibilityService, message: String) {
        val now = SystemClock.uptimeMillis()
        if (now - lastToastTime > TOAST_THROTTLE_MS) {
            lastToastTime = now
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(service.applicationContext, message, Toast.LENGTH_LONG).show()
            }
        }
        if (now - lastBackTime < BACK_COOLDOWN_MS) {
            return
        }
        lastBackTime = now
        if (service is ScrollBlockAccessibilityService) {
            service.performSafeGlobalBack("ParentalPinGuard: PIN koruması engelleme", null)
        } else {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
    }

    private fun isUninstallOrForceStopConfirmationDialog(root: AccessibilityNodeInfo): Boolean {
        var hasShortBan = false
        var hasActionKeyword = false

        NodeUtils.findNode(root) { node ->
            if (node.isVisibleToUser) {
                val t = node.text?.toString()?.lowercase() ?: ""
                val d = node.contentDescription?.toString()?.lowercase() ?: ""
                val combined = "$t $d"

                if (combined.contains("shortban") || combined.contains("scrollblock")) {
                    hasShortBan = true
                }
                if (combined.contains("kaldır") ||
                    combined.contains("uninstall") ||
                    combined.contains("durmaya zorla") ||
                    combined.contains("zorla durdur") ||
                    combined.contains("force stop") ||
                    combined.contains("devre dışı") ||
                    combined.contains("disable")
                ) {
                    hasActionKeyword = true
                }
            }
            hasShortBan && hasActionKeyword
        }

        return hasShortBan && hasActionKeyword
    }

    private fun isAppInfoOrServiceDetailPageForShortBan(root: AccessibilityNodeInfo): Boolean {
        // Listede birden fazla uygulama varsa genel menüdür, müdahale etme
        if (hasOtherAppsList(root)) return false

        // Ekranın en üst %15'lik sabit ana başlığı tam olarak "ShortBan" veya "ShortBan ADB Test" mı?
        val winH = NodeUtils.windowHeight(root)
        if (winH <= 0) return false
        val rect = Rect()

        var hasExactTopShortBanTitle = false

        NodeUtils.findNode(root) { node ->
            if (node.isVisibleToUser) {
                node.getBoundsInScreen(rect)
                if (rect.top >= 0 && rect.bottom <= winH * 0.15f && rect.height() > 0 && rect.width() > 0) {
                    val text = node.text?.toString()?.trim() ?: ""
                    val desc = node.contentDescription?.toString()?.trim() ?: ""

                    val isExact = text.equals("ShortBan", ignoreCase = true) ||
                            text.equals("ShortBan ADB Test", ignoreCase = true) ||
                            text.equals("ShortBan UI Preview", ignoreCase = true) ||
                            desc.equals("ShortBan", ignoreCase = true) ||
                            desc.equals("ShortBan ADB Test", ignoreCase = true) ||
                            desc.equals("ShortBan UI Preview", ignoreCase = true)

                    if (isExact) {
                        hasExactTopShortBanTitle = true
                        return@findNode true
                    }
                }
            }
            false
        }

        if (!hasExactTopShortBanTitle) return false

        // Uygulama bilgisi veya erişilebilirlik detay sayfası olduğunu doğrula (yalnızca görünür düğümler)
        val hasManagementAction = containsManagementKeywords(root)
        val hasAccessibilityToggle = hasAccessibilitySwitchOrAction(root)

        return hasManagementAction || hasAccessibilityToggle
    }

    private fun hasOtherAppsList(root: AccessibilityNodeInfo): Boolean {
        var isListPresent = false
        NodeUtils.findNode(root) { node ->
            if (!node.isVisibleToUser) return@findNode false
            val cName = node.className?.toString() ?: ""
            if (cName.contains("RecyclerView", ignoreCase = true) || cName.contains("ListView", ignoreCase = true)) {
                if (node.childCount > 1) {
                    isListPresent = true
                    return@findNode true
                }
            }
            false
        }
        return isListPresent
    }

    private fun hasAccessibilitySwitchOrAction(root: AccessibilityNodeInfo?): Boolean {
        val rect = Rect()
        return NodeUtils.anyNodeMatches(root) { node ->
            if (!node.isVisibleToUser) return@anyNodeMatches false
            node.getBoundsInScreen(rect)
            if (rect.width() <= 0 || rect.height() <= 0) return@anyNodeMatches false
            val viewId = node.viewIdResourceName?.lowercase() ?: ""
            val text = node.text?.toString()?.lowercase() ?: ""
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""
            viewId.contains("switch") || viewId.contains("checkbox") ||
                text.contains("hizmeti kullan") || text.contains("use service") ||
                text.contains("kısayol") || text.contains("shortcut") ||
                desc.contains("switch") || desc.contains("anahtar")
        }
    }

    private fun containsManagementKeywords(root: AccessibilityNodeInfo?): Boolean {
        val rect = Rect()
        return NodeUtils.anyNodeMatches(root) { node ->
            if (!node.isVisibleToUser) return@anyNodeMatches false
            node.getBoundsInScreen(rect)
            if (rect.width() <= 0 || rect.height() <= 0) return@anyNodeMatches false
            isManagementKeyword(node.text?.toString()) || isManagementKeyword(node.contentDescription?.toString())
        }
    }

    private fun isManagementKeyword(s: String?): Boolean {
        if (s.isNullOrBlank()) return false
        val lower = s.lowercase()
        return lower.contains("zorla durdur") ||
                lower.contains("durmaya zorla") ||
                lower.contains("force stop") ||
                lower.contains("kaldır") ||
                lower.contains("uninstall") ||
                lower.contains("verileri temizle") ||
                lower.contains("clear data") ||
                lower.contains("depolama alanını temizle") ||
                lower.contains("clear storage")
    }

    fun reset() {
        lastBackTime = 0L
        lastToastTime = 0L
    }
}
