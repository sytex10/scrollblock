package com.example.scrollblock.detectors.instagram

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.scrollblock.detector.NodeUtils
import com.example.scrollblock.preferences.BlockPreferences
import com.example.scrollblock.service.ScrollBlockAccessibilityService

/**
 * 2. InstaReelsTabGuard:
 *  - Kullanıcı alt bardaki Reels sekmesine (clips_tab / tab_reels / "reels") tıkladığında
 *    veya clips_tab seçili olduğunda hasVisibleBottomBar şartı aramadan doğrudan Ana Sayfa
 *    (feed_tab) sekmesine tıklar.
 *  - Alt bar gizlendiyse ve feed_tab görünmüyorsa performSafeGlobalBack ile 0ms geri döner.
 *  - feedTab zaten seçiliyse ASLA tıklama göndermez (akışın en başa sarılıp yenilenmesini önler).
 */
class InstaReelsTabGuard(
    private val preferences: BlockPreferences
) {
    companion object {
        private const val TAG = "InstaReelsTabGuard"
        private const val TAB_SWITCH_COOLDOWN_MS = 900L

        private val REELS_TAB_IDS = listOf("clips_tab", "tab_clips", "reels_tab", "tab_reels")
        private val REELS_TAB_LABELS = listOf("reels", "reel")
        private val FEED_TAB_IDS = listOf("feed_tab", "tab_feed", "home_tab", "tab_home", "navigation_bar_home")
        private val FEED_TAB_LABELS = listOf("ana sayfa", "home", "başlangıç")
    }

    private var lastTabSwitchTime: Long = 0L

    fun handle(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent
    ): Boolean {
        if (!preferences.isInstagramEnabledSync()) return false
        if (InstaDmGuard.isDmSessionLocked || InstaDmGuard.hasDmVideoReplyBar(rootNode)) {
            return false
        }

        // 1. Kullanıcı alt bardaki Reels ikonuna doğrudan tıkladı mı?
        val clickedReelsTab = event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED &&
            isReelsTabClickEvent(service, rootNode, event)

        // 2. Alt bardaki Reels sekmesi seçili mi? (hasVisibleBottomBar şartı olmadan kontrol et!)
        val reelsTab = NodeUtils.findBottomNavTab(rootNode, REELS_TAB_IDS, REELS_TAB_LABELS)
        val reelsTabSelected = reelsTab != null && NodeUtils.isNodeSelected(reelsTab)

        if (!clickedReelsTab && !reelsTabSelected) {
            return false
        }

        val now = SystemClock.uptimeMillis()
        if (now - lastTabSwitchTime < TAB_SWITCH_COOLDOWN_MS) {
            return true
        }

        // Öncelik: Alt bardaki Ana Sayfa (feed_tab) sekmesine tıkla
        val feedTab = NodeUtils.findBottomNavTab(rootNode, FEED_TAB_IDS, FEED_TAB_LABELS)
        if (feedTab != null) {
            if (NodeUtils.isNodeSelected(feedTab) && !clickedReelsTab) {
                Log.d(TAG, "Home feedTab is already selected; skipping click to prevent feed reload.")
                return false
            }
            if (clickTabWithParents(feedTab)) {
                lastTabSwitchTime = now
                preferences.recordBlock("Instagram Reels")
                Log.i(TAG, "SAFELY SWITCHED: Reels sekmesinden Ana Sayfa sekmesine tıklandı.")
                return true
            }
        }

        // Fallback: Alt bar gizlendiyse (feed_tab görünmüyorsa) veya tıklama yanıt vermediyse güvenli geri dön
        lastTabSwitchTime = now
        if (service is ScrollBlockAccessibilityService) {
            service.performSafeGlobalBack(
                "InstaReelsTabGuard: Reels sekmesi (feed_tab görünmüyor) 0ms geri",
                "Instagram Reels"
            )
        } else {
            if (service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) {
                preferences.recordBlock("Instagram Reels")
            }
        }
        return true
    }

    private fun isReelsTabClickEvent(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent
    ): Boolean {
        val srcId = event.source?.viewIdResourceName?.lowercase() ?: ""
        if (REELS_TAB_IDS.any { srcId.contains(it) }) {
            return true
        }

        val screenHeight = InstagramCommon.getScreenHeight(service, rootNode)
        val srcRect = Rect()
        event.source?.getBoundsInScreen(srcRect)
        val inBottomRegion = screenHeight <= 0 || srcRect.height() <= 0 || srcRect.exactCenterY() >= screenHeight * 0.80f
        if (!inBottomRegion) return false

        val candidates = ArrayList<String>(4)
        event.source?.contentDescription?.toString()?.let { candidates.add(it) }
        event.source?.text?.toString()?.let { candidates.add(it) }
        event.contentDescription?.toString()?.let { candidates.add(it) }
        for (t in event.text) {
            t?.toString()?.let { candidates.add(it) }
        }
        return candidates.any { raw ->
            val norm = raw.trim().lowercase()
                .replace(", seçildi", "")
                .replace(", seçili değil", "")
                .replace(", selected", "")
                .replace(", not selected", "")
                .replace(", sekme", "")
                .replace(", tab", "")
                .trim()
            norm == "reels" || norm == "reel"
        }
    }

    private fun clickTabWithParents(node: AccessibilityNodeInfo): Boolean {
        if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        var current: AccessibilityNodeInfo? = try { node.parent } catch (_: Exception) { null }
        var depth = 0
        while (current != null && depth < 3) {
            if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            current = try { current.parent } catch (_: Exception) { null }
            depth++
        }
        return NodeUtils.clickNode(node)
    }

    fun reset() {
        lastTabSwitchTime = 0L
    }
}
