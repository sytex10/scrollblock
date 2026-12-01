package com.example.scrollblock.detectors.youtube

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.scrollblock.detector.NodeUtils
import com.example.scrollblock.preferences.BlockPreferences
import com.example.scrollblock.service.ScrollBlockAccessibilityService

/**
 * 6. YoutubeShortsGuard:
 *  - YouTube alt bardaki Shorts sekmesi seçildiğinde Ana Sayfa sekmesine tıklar.
 *  - Tam ekran Shorts oynatıcısı veya rafından açılan Shorts tespit edildiğinde 1 kez merkezi GLOBAL_ACTION_BACK uygular.
 *  - Yalnızca ekranda görünür (isVisibleToUser) düğümleri değerlendirir; normal uzun videoları ve önbellekteki gizli Shorts düğümlerini engellemez.
 */
class YoutubeShortsGuard(
    private val preferences: BlockPreferences
) {
    companion object {
        private const val TAG = "YoutubeShortsGuard"
        private const val ACTION_DEBOUNCE_MS = 900L
    }

    private var lastActionTime: Long = 0L

    fun handle(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent
    ): Boolean {
        if (!preferences.isYouTubeEnabledSync()) return false

        // 1. Normal uzun video koruması: Yalnızca GÖRÜNÜR düğümlerle uzun video ve Shorts ayrımı yap
        val hasNormalPlayerControls = NodeUtils.hasVisibleViewId(
            rootNode,
            "time_bar",
            "player_collapse_button",
            "fullscreen_button",
            "watch_panel"
        )
        val hasShortsContainer = NodeUtils.hasVisibleViewId(
            rootNode,
            "reel_recycler",
            "shorts_container",
            "reel_player_page_tree",
            "shorts_player_surface",
            "reel_player_view",
            "reel_modern_action_bar",
            "shorts_pivot_button",
            "reel_sound_pivot_button",
            "reel_comment"
        )

        if (hasNormalPlayerControls && !hasShortsContainer) {
            return false
        }

        val now = SystemClock.uptimeMillis()

        // 2. Alt bardaki Shorts sekmesi seçildiğinde -> Ana Sayfa sekmesine tıkla
        val shortsTab = NodeUtils.findBottomNavTab(rootNode, emptyList(), listOf("shorts"))
        val homeTab = NodeUtils.findBottomNavTab(
            rootNode,
            emptyList(),
            listOf("ana sayfa", "home")
        )
        if (shortsTab != null && NodeUtils.isNodeSelected(shortsTab)) {
            if (now - lastActionTime >= ACTION_DEBOUNCE_MS) {
                if (homeTab != null && NodeUtils.clickNode(homeTab)) {
                    lastActionTime = now
                    preferences.recordBlock("YouTube Shorts")
                    Log.i(TAG, "SAFELY SWITCHED: YouTube Shorts sekmesinden Ana Sayfaya geçildi.")
                    return true
                }
            }
            return true
        }

        // 3. Tam ekran Shorts oynatıcısı tespit edildiğinde -> 1x merkezi SAFE GLOBAL_ACTION_BACK
        val className = event.className?.toString() ?: ""
        val isShortsActivity = className.contains("ReelWatchActivity", ignoreCase = true) ||
                className.contains("ShortsActivity", ignoreCase = true) ||
                className.contains("ReelPlayer", ignoreCase = true)

        val isHomeTabVisiblySelected = homeTab != null && NodeUtils.isNodeSelected(homeTab)
        val hasRemixOrSound = !isHomeTabVisiblySelected && (
            NodeUtils.hasVisibleExactViewId(rootNode, "remix_button") ||
                NodeUtils.hasVisibleTextOrDescContaining(
                    rootNode,
                    "remix this video",
                    "bu videoyu remiksle",
                    "use this sound",
                    "bu sesi kullan"
                )
            )

        if (hasShortsContainer || isShortsActivity || hasRemixOrSound) {
            if (now - lastActionTime >= ACTION_DEBOUNCE_MS) {
                lastActionTime = now
                val success = if (service is ScrollBlockAccessibilityService) {
                    service.performSafeGlobalBack(
                        "YoutubeShortsGuard: YouTube Shorts oynatıcısı geri tuşu ile engellendi",
                        "YouTube Shorts"
                    )
                } else {
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK).also { ok ->
                        if (ok) preferences.recordBlock("YouTube Shorts")
                    }
                }
                if (success) {
                    Log.i(TAG, "BLOCKED: YouTube Shorts oynatıcısı geri tuşu ile engellendi.")
                }
                return true
            }
            return true
        }

        return false
    }

    fun reset() {
        lastActionTime = 0L
    }
}
