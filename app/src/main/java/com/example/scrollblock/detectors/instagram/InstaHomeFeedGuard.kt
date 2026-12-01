package com.example.scrollblock.detectors.instagram

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.scrollblock.detector.NodeUtils
import com.example.scrollblock.preferences.BlockPreferences
import com.example.scrollblock.service.ScrollBlockAccessibilityService
import kotlin.math.abs

class InstaHomeFeedGuard(
    private val preferences: BlockPreferences
) {
    companion object {
        private const val PKG = "com.instagram.android:id/"
        private const val SCROLL_SUPPRESS_MS = 350L

        private val DM_CHAT_AND_INBOX_IDS = arrayOf(
            "direct_thread_header",
            "header_call_button",
            "header_video_call_button",
            "row_thread_composer",
            "row_thread_composer_edittext",
            "message_composer",
            "message_list",
            "row_thread_message",
            "direct_inbox",
            "inbox_recycler_view"
        )

        private val SAFE_SCREEN_IDS = arrayOf(
            "quick_capture_fragment",
            "quick_capture_container",
            "camera_view",
            "camera_shutter_button",
            "gallery_grid",
            "clips_creation",
            "clips_editor",
            "publish_screen",
            "reel_viewer_media_container",
            "story_viewer",
            "direct_story_viewer",
            "notes_composer",
            "music_search"
        )

        private val OPEN_COMMENTS_SHEET_IDS = arrayOf(
            "comment_composer_parent",
            "layout_comment_thread_edittext",
            "comment_composer_edittext",
            "comments_recycler_view",
            "layout_comment_thread",
            "bottom_sheet_container"
        )
    }

    private var lastFeedScrollTime: Long = 0L
    private var lastBackFireTime: Long = 0L

    fun handle(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent,
        isFromDm: Boolean
    ): Boolean {
        if (!preferences.isInstagramEnabledSync()) return false
        if (isFromDm || InstaDmGuard.isDmSessionLocked) return false

        val instaDmGuardHasReplyBar = InstaDmGuard.hasDmVideoReplyBar(rootNode) ||
            InstagramCommon.hasDmQuickReplyBar(rootNode) ||
            NodeUtils.hasVisibleTextInRegion(
                rootNode, 0.75f, 1f,
                "mesaj gönder", "send a message", "hızlı yanıt", "quick reply"
            )
        if (instaDmGuardHasReplyBar) {
            InstaDmGuard.isDmSessionLocked = true
            return false
        }

        // KESİN DM SOHBET & GELEN KUTUSU KORUMASI:
        // Sohbet ekranına girildiğinde alt bar gizlendiği için InstaHomeFeedGuard ASLA geri atmaz!
        if (isOnDmChatOrInboxScreen(rootNode)) {
            InstaDmGuard.isDmSessionLocked = true
            return false
        }

        val now = SystemClock.uptimeMillis()

        // Kullanıcı ekrana dokunduğu an kaydırma bastırmasını sıfırla (tıklanan Reels 0ms yakalansın)
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            lastFeedScrollTime = 0L
        }

        // Kamera / Hikaye / Notlar / Açık Yorum çekmecesinde dokunma
        if (hasAnyVisibleNativeId(rootNode, SAFE_SCREEN_IDS) ||
            hasAnyVisibleNativeId(rootNode, OPEN_COMMENTS_SHEET_IDS) ||
            InstagramCommon.isCreationOrCameraScreen(rootNode) ||
            InstagramCommon.isStoryViewer(rootNode) ||
            InstagramCommon.isNotesOrMusicScreen(rootNode)
        ) {
            return false
        }

        val winRect = Rect()
        rootNode.getBoundsInScreen(winRect)
        val screenWidth = winRect.width()
        val screenHeight = InstagramCommon.getScreenHeight(service, rootNode)
        if (screenWidth <= 0 || screenHeight <= 0) return false

        val isHorizontalSwipe = isHorizontalSwipeEvent(event)
        if (isHorizontalSwipe) {
            lastFeedScrollTime = 0L
        }

        // 1. YALNIZCA GERÇEK TAM EKRAN REELS OYNATICISI (clips_viewer_view_pager / PURE_CLIPS_VIEWER_IDS
        //    veya ClipsViewer/ReelViewer olayı) açıldığında 0ms'de geri at!
        //    (hasRightSideReelActions fallback'i kaldırıldı -> DM sohbetindeki Reels önizlemelerinde asla atmaz!)
        val cls = event.className?.toString() ?: ""
        val srcId = event.source?.viewIdResourceName ?: ""
        val isPureClipsEvent = cls.contains("ClipsViewer", ignoreCase = true) ||
            cls.contains("ReelViewer", ignoreCase = true) ||
            (srcId.isNotEmpty() && InstagramCommon.PURE_CLIPS_VIEWER_IDS.any { srcId.contains(it, ignoreCase = true) })

        if (isPureClipsEvent || InstagramCommon.hasClipsViewerViewPagerNative(rootNode, screenWidth, screenHeight)) {
            lastFeedScrollTime = 0L
            return fireBack(service, "InstaHomeFeedGuard: Tam ekran Reels (clips_viewer) 0ms geri")
        }

        // 2. ANA AKIŞ DİKEY KAYDIRMA KORUMASI:
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED && !isHorizontalSwipe) {
            lastFeedScrollTime = now
            return false
        }
        if (now - lastFeedScrollTime < SCROLL_SUPPRESS_MS) {
            return false
        }
        if (hasAnyVisibleNativeId(rootNode, arrayOf("main_feed_recycler_view", "action_bar_inbox_button", "stories_tray"))) {
            return false
        }

        return false
    }

    private fun isOnDmChatOrInboxScreen(rootNode: AccessibilityNodeInfo): Boolean {
        if (hasAnyVisibleNativeId(rootNode, DM_CHAT_AND_INBOX_IDS)) {
            return true
        }
        if (InstagramCommon.isDmChatConversation(rootNode) || InstagramCommon.hasDmQuickReplyBar(rootNode)) {
            return true
        }
        if (NodeUtils.hasVisibleTextInRegion(
                rootNode, 0f, 0.20f,
                "sesli arama", "görüntülü arama", "audio call", "video call", "sesli ara", "görüntülü ara"
            )
        ) {
            return true
        }
        if (NodeUtils.hasVisibleTextInRegion(
                rootNode, 0.75f, 1f,
                "mesaj gönder", "mesaj yaz", "send a message", "message..."
            )
        ) {
            return true
        }
        return false
    }

    private fun isHorizontalSwipeEvent(event: AccessibilityEvent): Boolean {
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED) return false
        val srcCls = event.className?.toString() ?: ""
        if (srcCls.contains("SeekBar", ignoreCase = true) ||
            srcCls.contains("ProgressBar", ignoreCase = true) ||
            srcCls.contains("EditText", ignoreCase = true)
        ) {
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val dx = abs(event.scrollDeltaX)
            val dy = abs(event.scrollDeltaY)
            if (dx > 0 && dx >= dy) return true
            if (dy > dx && dy > 0) return false
        }
        return event.scrollX != 0 && event.scrollY == 0
    }

    private fun fireBack(service: AccessibilityService, reason: String): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - lastBackFireTime < 650L) {
            return true
        }
        lastBackFireTime = now
        ScrollBlockAccessibilityService.lastInstagramClickTime = 0L
        if (service is ScrollBlockAccessibilityService) {
            service.performSafeGlobalBack(reason, "Instagram Reels")
        } else {
            if (service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) {
                preferences.recordBlock("Instagram Reels")
            }
        }
        return true
    }

    private fun hasAnyVisibleNativeId(root: AccessibilityNodeInfo, ids: Array<String>): Boolean {
        val rect = Rect()
        for (id in ids) {
            val nodes = try {
                root.findAccessibilityNodeInfosByViewId(PKG + id)
            } catch (_: Exception) {
                null
            } ?: continue
            for (n in nodes) {
                if (!n.isVisibleToUser) continue
                n.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0) {
                    return true
                }
            }
        }
        return false
    }

    fun reset() {
        lastFeedScrollTime = 0L
        lastBackFireTime = 0L
    }
}
