package com.example.scrollblock.detectors.tiktok

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.scrollblock.detector.NodeUtils
import com.example.scrollblock.detectors.instagram.InstagramCommon
import com.example.scrollblock.preferences.BlockPreferences
import com.example.scrollblock.service.ScrollBlockAccessibilityService
import java.util.ArrayDeque

/**
 * 10. TikTokCommentsGuard (0ms TikTok Yorum Paneli Kalkanı):
 *  - İlk satırda BlockPreferences.isTikTokCommentsBlockedSync()
 *    ("pref_tiktok_comments_blocked", varsayılan: false) tercihini okur.
 *  - Switch KAPALI (false) iken hiçbir şeye dokunmaz.
 *  - Switch AÇIK (true) iken yorum çekmecesi ("yorum ekle...", "add a comment...",
 *    "yorumlar" / "comments" başlığı + alt yorum EditText kutusu veya yerel yorum ID'leri)
 *    açıldığı 0. milisaniyede merkezi performSafeGlobalBack (900ms TikTok kilidi) üzerinden
 *    1 kez GLOBAL_ACTION_BACK ile kapatır.
 */
class TikTokCommentsGuard(
    private val preferences: BlockPreferences
) {
    companion object {
        private const val TAG = "TikTokCommentsGuard"
        private const val MAX_SCAN_NODES = 900

        private val COMMENT_VIEW_IDS = arrayOf(
            "comment_list",
            "comment_edit_text",
            "layout_comment",
            "comment_composer",
            "comment_recycler_view",
            "comments_recycler_view",
            "comment_panel",
            "comment_sheet"
        )

        private val DM_EXCLUDED_IDS = arrayOf(
            "chat_title_bar",
            "im_chat_title_bar",
            "msg_edit_text",
            "chat_input_et",
            "chat_recycler_view"
        )

        // Yalnızca yorum yazma kutusu ifadeleri (video sağ kenarındaki "Yorum yap" ikonu HARİÇ!)
        private val COMMENT_INPUT_PHRASES = arrayOf(
            "yorum ekle",
            "bir yorum ekle",
            "add a comment",
            "yorum yaz",
            "yorum bırak",
            "leave a comment",
            "add comment"
        )
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingRecheckRunnable: Runnable? = null
    private var lastCommentBackTime: Long = 0L

    fun handle(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent
    ): Boolean {
        val eventType = event.eventType
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            eventType != AccessibilityEvent.TYPE_VIEW_CLICKED &&
            eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED
        ) {
            return false
        }

        // DM sohbet ekranında asla yanlış tetiklenme
        if (NodeUtils.hasVisibleViewId(rootNode, *DM_EXCLUDED_IDS)) {
            return false
        }

        if (!isCommentPanelOpen(service, rootNode, event)) {
            return false
        }

        // Yorum paneli AÇIK: Switch KAPALI (false) ise ASLA geri atma, ama olayı tüket (return true)
        // ki alttaki TikTokDmGuard yorum listesinin kaydırılmasını "2. DM videosuna kaydırma" sanıp kapatmasın!
        if (!preferences.isTikTokCommentsBlockedSync()) {
            return true
        }

        val now = SystemClock.uptimeMillis()
        if (now - lastCommentBackTime < 450L) {
            // 2. kez hızla tıklandıysa kilit dolduktan hemen sonra (480ms) panel hâlâ açıksa kapat!
            schedulePostCooldownRecheck(service)
            return true
        }
        executeCommentBack(service)
        return true
    }

    private fun executeCommentBack(service: AccessibilityService) {
        val now = SystemClock.uptimeMillis()
        if (now - lastCommentBackTime < 450L) return
        lastCommentBackTime = now

        val fired = if (service is ScrollBlockAccessibilityService) {
            service.performSafeGlobalBack(
                "TikTokCommentsGuard: TikTok yorum paneli 0ms kapatıldı",
                "TikTok Yorum Kalkanı"
            )
        } else {
            if (service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) {
                preferences.recordBlock("TikTok Yorum Kalkanı")
                true
            } else {
                false
            }
        }
        if (fired) {
            Log.i(TAG, "BLOCKED: TikTok yorum paneli 0ms kapatıldı.")
        } else {
            // Router kilidi engellediyse 480ms sonra panel hâlâ açıksa tek seferlik kapat
            schedulePostCooldownRecheck(service)
        }
    }

    private fun schedulePostCooldownRecheck(service: AccessibilityService) {
        pendingRecheckRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            pendingRecheckRunnable = null
            if (!preferences.isTikTokCommentsBlockedSync()) return@Runnable
            val currentRoot = try {
                service.rootInActiveWindow
            } catch (_: Exception) {
                null
            } ?: return@Runnable
            val pkg = currentRoot.packageName?.toString()?.lowercase() ?: ""
            if (!(pkg.contains("musically") || pkg.contains("trill") || pkg.contains("tiktok") || pkg.contains("aweme"))) {
                return@Runnable
            }
            if (NodeUtils.hasVisibleViewId(currentRoot, *DM_EXCLUDED_IDS)) return@Runnable
            if (isCommentPanelOpen(service, currentRoot, null)) {
                executeCommentBack(service)
            }
        }
        pendingRecheckRunnable = runnable
        mainHandler.postDelayed(runnable, 480L)
    }

    private fun isCommentPanelOpen(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent?
    ): Boolean {
        // Aşama 0 (0.1ms): Event sınıfı / kaynak ID
        val eventCls = event?.className?.toString() ?: ""
        if (eventCls.contains("CommentList", ignoreCase = true) ||
            eventCls.contains("CommentSheet", ignoreCase = true) ||
            eventCls.contains("CommentDialog", ignoreCase = true)
        ) {
            return true
        }

        val eventSrcId = event?.source?.viewIdResourceName?.lowercase() ?: ""
        if (eventSrcId.isNotEmpty() && COMMENT_VIEW_IDS.any { eventSrcId.contains(it) }) {
            return true
        }

        // Aşama 1: Bilinen yorum paneli View ID'leri
        if (NodeUtils.hasVisibleViewId(rootNode, *COMMENT_VIEW_IDS)) {
            return true
        }

        // Aşama 2 (Obfuscated TikTok için tek geçişli tarama):
        // "yorum ekle..." / "add a comment..." yazma kutusu (hintText dahil) VEYA
        // "yorumlar" / "comments" başlığı + alt kısımda yorum EditText kutusu / kapatma butonu
        val winRect = Rect()
        rootNode.getBoundsInScreen(winRect)
        val w = winRect.width()
        val h = InstagramCommon.getScreenHeight(service, rootNode)
        if (w <= 0 || h <= 0) return false

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(rootNode)
        var visited = 0
        val rect = Rect()

        var hasCommentsHeader = false
        var hasBottomCommentEditText = false
        var hasBottomCommentInput = false
        var hasSheetCloseButton = false

        while (queue.isNotEmpty() && visited < MAX_SCAN_NODES) {
            val node = queue.poll() ?: continue
            visited++

            if (node.isVisibleToUser) {
                val viewId = node.viewIdResourceName?.lowercase() ?: ""
                val text = node.text?.toString()?.trim()?.lowercase() ?: ""
                val desc = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""
                val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    node.hintText?.toString()?.trim()?.lowercase() ?: ""
                } else {
                    ""
                }
                val combined = "$text $desc $hint"

                // DM sohbet kutusuysa güvenli çık
                if (combined.contains("mesaj gönder") || combined.contains("send a message")) {
                    return false
                }

                node.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0) {
                    val cx = rect.exactCenterX()
                    val cy = rect.exactCenterY()
                    val cls = node.className?.toString() ?: ""
                    val isEditText = cls.contains("EditText", ignoreCase = true)
                    val isWideBox = isEditText || rect.width() >= w * 0.35f

                    // 1) Alt kısımda "Yorum ekle..." / "Add a comment..." yazma kutusu (tek başına yeterli DEĞİL!
                    //    Video ekranının kendi alt çubuğunda da çıkabildiği için panel başlığı veya X butonu şarttır.)
                    if (isWideBox && cy >= h * 0.55f && COMMENT_INPUT_PHRASES.any { combined.contains(it) }) {
                        hasBottomCommentInput = true
                    }

                    // 2) Alt kısımda genel yorum EditText kutusu (arama/mesaj kutuları hariç)
                    if (isEditText && cy >= h * 0.65f &&
                        !combined.contains("ara") && !combined.contains("search") &&
                        !combined.contains("mesaj") && !combined.contains("message")
                    ) {
                        hasBottomCommentEditText = true
                    }

                    // 3) Üst / orta çekmece başlığı: "Yorumlar", "Comments", "124 yorum", "124 comments"
                    if (cx in (w * 0.15f)..(w * 0.85f) && cy in (h * 0.05f)..(h * 0.55f)) {
                        val isHeaderLabel = text == "yorumlar" || text == "comments" ||
                            desc == "yorumlar" || desc == "comments" ||
                            text.endsWith(" yorum") || text.endsWith(" comments") || text.endsWith(" comment")
                        if (isHeaderLabel) {
                            hasCommentsHeader = true
                        }
                    }

                    // 4) Yorum çekmecesi kapatma (X) butonu
                    if (cy in (h * 0.05f)..(h * 0.55f) && rect.left >= w * 0.72f) {
                        if (viewId.contains("close_btn") || viewId.contains("btn_close") ||
                            desc == "kapat" || desc == "close"
                        ) {
                            hasSheetCloseButton = true
                        }
                    }
                }

                if ((hasCommentsHeader || hasSheetCloseButton) &&
                    (hasBottomCommentInput || hasBottomCommentEditText || (hasCommentsHeader && hasSheetCloseButton))
                ) {
                    return true
                }
            }

            // Overlay / yorum çekmecesi en son çocuk olarak çizildiği için tersten tara (<2ms tespit!)
            val count = node.childCount
            for (i in count - 1 downTo 0) {
                val c = node.getChild(i)
                if (c != null) queue.add(c)
            }
        }

        return (hasCommentsHeader || hasSheetCloseButton) &&
            (hasBottomCommentInput || hasBottomCommentEditText || (hasCommentsHeader && hasSheetCloseButton))
    }

    fun reset() {
        pendingRecheckRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRecheckRunnable = null
        lastCommentBackTime = 0L
    }
}
