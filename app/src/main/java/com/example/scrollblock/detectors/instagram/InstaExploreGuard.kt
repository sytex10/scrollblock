package com.example.scrollblock.detectors.instagram

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.scrollblock.detector.NodeUtils
import com.example.scrollblock.preferences.BlockPreferences
import com.example.scrollblock.service.ScrollBlockAccessibilityService

class InstaExploreGuard(
    private val preferences: BlockPreferences
) {
    companion object {
        private const val PKG = "com.instagram.android:id/"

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

    private var inExploreContext: Boolean = false

    fun handle(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent,
        isFromDm: Boolean
    ): Boolean {
        if (!preferences.isInstagramEnabledSync()) return false
        if (isFromDm || InstaDmGuard.isDmSessionLocked) return false

        if (isNativeIdSelected(rootNode, "clips_tab") || isNativeIdSelected(rootNode, "tab_clips")) {
            inExploreContext = false
            return false
        }

        if (hasAnyVisibleNativeId(rootNode, SAFE_SCREEN_IDS) ||
            hasAnyVisibleNativeId(rootNode, OPEN_COMMENTS_SHEET_IDS)
        ) {
            return false
        }

        val searchSelected = isNativeIdSelected(rootNode, "search_tab") || isNativeIdSelected(rootNode, "tab_search")
        val hasExploreSearchBar = hasAnyVisibleNativeId(
            rootNode,
            arrayOf("action_bar_search_edit_text", "search_bar", "explore_grid")
        )

        if (searchSelected || hasExploreSearchBar) {
            inExploreContext = true
        } else if (isNativeIdSelected(rootNode, "feed_tab") ||
            isNativeIdSelected(rootNode, "tab_feed") ||
            isNativeIdSelected(rootNode, "profile_tab") ||
            isNativeIdSelected(rootNode, "tab_profile")
        ) {
            inExploreContext = false
        }

        val winRect = Rect()
        rootNode.getBoundsInScreen(winRect)
        val screenWidth = winRect.width()
        val screenHeight = InstagramCommon.getScreenHeight(service, rootNode)
        if (screenWidth <= 0 || screenHeight <= 0) return false

        // 1. Kesin tam ekran Reels oynatıcısı (clips_viewer_view_pager) açıldığı 0. milisaniyede
        // inExploreContext değişkenine bakmaksızın (DM dışı olduğu yukarıda doğrulandı) geri at!
        val cls = event.className?.toString() ?: ""
        val srcId = event.source?.viewIdResourceName ?: ""
        val isPureClipsEvent = cls.contains("ClipsViewer", ignoreCase = true) ||
            cls.contains("ReelViewer", ignoreCase = true) ||
            (srcId.isNotEmpty() && InstagramCommon.PURE_CLIPS_VIEWER_IDS.any { srcId.contains(it, ignoreCase = true) })

        if (isPureClipsEvent || InstagramCommon.hasClipsViewerViewPagerNative(rootNode, screenWidth, screenHeight)) {
            return fireBack(service, "InstaExploreGuard: Keşfet Reels (clips_viewer) 0ms geri")
        }

        if (!inExploreContext) return false

        // 2. Keşfet ızgarası (explore_grid) veya arama çubuğu görünürken asla geri atma
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
            hasAnyVisibleNativeId(rootNode, arrayOf("explore_grid", "action_bar_search_edit_text"))
        ) {
            return false
        }

        // 3. Obfuscated/Litho Tam Ekran Reels Fallback
        if (!InstagramCommon.isNativeBottomBarOnScreen(rootNode, screenHeight) &&
            InstagramCommon.hasStrictRightSideReelsActionColumn(rootNode, screenWidth, screenHeight)
        ) {
            return fireBack(service, "InstaExploreGuard: Keşfet Litho Reels 0ms geri")
        }

        return false
    }

    private fun fireBack(service: AccessibilityService, reason: String): Boolean {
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

    private fun isNativeIdSelected(root: AccessibilityNodeInfo, idName: String): Boolean {
        val nodes = try {
            root.findAccessibilityNodeInfosByViewId(PKG + idName)
        } catch (_: Exception) {
            null
        } ?: return false
        for (node in nodes) {
            if (node.isVisibleToUser && NodeUtils.isNodeSelected(node)) {
                return true
            }
        }
        return false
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
        inExploreContext = false
    }
}