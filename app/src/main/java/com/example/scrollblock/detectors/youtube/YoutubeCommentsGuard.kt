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
 * 7. YoutubeCommentsGuard:
 *  - YouTube Shorts oynatılırken açılan genişletilmiş yorumlar panelini merkezi güvenli geri tuşu ile kapatır.
 *  - Yalnızca ekranda görünür (isVisibleToUser) Shorts düğümleri aktifken çalışır; normal uzun videolara müdahale etmez.
 */
class YoutubeCommentsGuard(
    private val preferences: BlockPreferences
) {
    companion object {
        private const val TAG = "YoutubeCommentsGuard"
        private const val BACK_DEBOUNCE_MS = 900L
    }

    private var lastBackTime: Long = 0L

    fun handle(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent
    ): Boolean {
        if (!preferences.isYouTubeCommentsBlockedSync()) return false

        // Yalnızca ekranda GÖRÜNÜR YouTube Shorts oynatıcısı aktifken çalıştır (gizli önbellek düğümleri hariç)
        val isShortsActive = NodeUtils.hasVisibleViewId(
            rootNode,
            "reel_watch",
            "reel_recycler",
            "shorts_container",
            "reel_player",
            "reel_modern_action_bar",
            "shorts_player",
            "reel_comment",
            "shorts_pivot_button"
        )
        if (!isShortsActive) return false

        if (isExpandedCommentsPanelOpen(rootNode)) {
            val now = SystemClock.uptimeMillis()
            if (now - lastBackTime >= BACK_DEBOUNCE_MS) {
                lastBackTime = now
                val success = if (service is ScrollBlockAccessibilityService) {
                    service.performSafeGlobalBack(
                        "YoutubeCommentsGuard: YouTube Shorts yorum paneli otomatik kapatıldı",
                        "YouTube Yorum Kalkanı"
                    )
                } else {
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK).also { ok ->
                        if (ok) preferences.recordBlock("YouTube Yorum Kalkanı")
                    }
                }
                if (success) {
                    Log.i(TAG, "BLOCKED: YouTube Shorts yorum paneli otomatik kapatıldı.")
                }
                return true
            }
            return true
        }

        return false
    }

    private fun isExpandedCommentsPanelOpen(rootNode: AccessibilityNodeInfo): Boolean {
        val hasCommentContainer = NodeUtils.hasVisibleViewId(
            rootNode,
            "comment_composer_container",
            "comment_dialog",
            "comments_sheet",
            "engagement_panel_id_comments"
        )
        if (hasCommentContainer) return true

        val hasCommentTitle = NodeUtils.hasVisibleTextInRegion(
            rootNode, 0.05f, 0.35f,
            "yorumlar", "comments"
        )
        val hasCloseBtn = NodeUtils.hasVisibleViewId(
            rootNode,
            "close_button", "dismiss_button", "panel_close_button"
        )

        return hasCommentTitle && hasCloseBtn
    }

    fun reset() {
        lastBackTime = 0L
    }
}
