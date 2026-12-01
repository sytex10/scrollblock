package com.example.scrollblock.detectors.instagram

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.scrollblock.preferences.BlockPreferences
import com.example.scrollblock.service.ScrollBlockAccessibilityService
import java.util.ArrayDeque

class InstaCommentsGuard(
    private val preferences: BlockPreferences
) {
    companion object {
        private const val PKG = "com.instagram.android:id/"
        private const val MAX_SCAN_NODES = 350

        // En hızlı 0ms yerel yorum çekmecesi View ID'leri (ilk sırada kontrol edilir)
        private val COMMENT_NATIVE_IDS = arrayOf(
            "layout_comment_thread_edittext",
            "comment_composer_edittext",
            "comment_composer_parent",
            "comments_recycler_view",
            "comment_composer_edit_text",
            "comment_composer_container",
            "layout_comment_thread",
            "comments_list",
            "comment_recycler_view",
            "row_comment_textview_comment",
            "comment_composer",
            "row_comment"
        )

        private val BOTTOM_SHEET_IDS = arrayOf(
            "bottom_sheet_container",
            "bottom_sheet_container_view",
            "igds_bottom_sheet"
        )

        // Hikaye, Kamera/Oluşturma, Paylaşım ve Notlar/Müzik ekranlarında asla yanlış tetiklenmeme kalkanı
        // (direct_thread_header / reel_viewer_media_container hariç tutulmadı -> DM/Reels üstündeki yorumlar da kapanır)
        private val EXCLUDED_SCREEN_IDS = arrayOf(
            "direct_share_sheet",
            "story_viewer",
            "direct_story_viewer",
            "quick_capture_fragment",
            "quick_capture_container",
            "camera_view",
            "camera_shutter_button",
            "gallery_grid",
            "clips_creation",
            "clips_editor",
            "publish_screen",
            "notes_composer",
            "music_search",
            "music_browse",
            "audio_page"
        )

        // Yalnızca alt yorum yazma kutusu ifadeleri (Reels sağ kenarındaki tekil "Yorum yap" ikonu HARİÇ!)
        private val COMMENT_INPUT_PHRASES = arrayOf(
            "yorum ekle",
            "bir yorum ekle",
            "add a comment",
            "ile yorum yap",
            "için yorum ekle",
            "olarak yorum yap",
            "yorum yaz",
            "add a comment for",
            "comment as",
            "konuşmaya katıl",
            "join the conversation",
            "yorum yap",
            "yorum bırak",
            "ne düşünüyorsun"
        )
    }

    private val mainHandler = Handler(Looper.getMainLooper())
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

        // Kullanıcı yorum ikonuna ("Yorum yap" / "Tüm yorumları gör" / comment_button) tıkladığı an
        // BottomSheet animasyonunun tamamlanmasını beklemeden 120ms/280ms/500ms hızlı kontrol zamanla!
        // Başka bir yere tıklandıysa veya pencere değiştiyse eski bekleyen Runnable'ları hemen iptal et!
        if (eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            if (preferences.isInstagramCommentsBlockedSync() && isCommentEntryClick(event)) {
                scheduleFastCommentChecks(service)
            } else {
                cancelPendingFastChecks()
            }
        } else if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            cancelPendingFastChecks()
        }

        // 0ms REELS HIZ KORUMASI: Tam ekran Reels oynatıcısı (clips_viewer) açıkken yorum/bottom_sheet
        // native ID'leri yoksa her TYPE_WINDOW_CONTENT_CHANGED olayında ağır BFS taraması yapma ->
        // InstaExploreGuard & InstaHomeFeedGuard olayı gecikmesiz 0ms'de alsın!
        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            InstagramCommon.hasClipsViewerViewPagerNative(rootNode, 0, 0) &&
            !hasAnyVisibleNativeId(rootNode, COMMENT_NATIVE_IDS) &&
            !hasAnyVisibleNativeId(rootNode, BOTTOM_SHEET_IDS)
        ) {
            return false
        }

        // Yorum/açıklama paneli açık değilse hemen false dön
        // (service.windows ek pencere taraması yalnızca TYPE_WINDOW_STATE_CHANGED ve tıklama zamanlayıcısında çalışır!)
        val sheetRoot = if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            findOpenCommentSheetRoot(service, rootNode, event)
        } else {
            if (isCommentsOrCaptionSheetOpen(service, rootNode, event)) rootNode else null
        } ?: return false

        // Hikaye / Kamera / Paylaşım ekranlarında asla tetiklenme
        if (hasAnyVisibleNativeId(sheetRoot, EXCLUDED_SCREEN_IDS)) {
            cancelPendingFastChecks()
            return false
        }

        // Yorum paneli AÇIK: Ayar KAPALI (false) ise geri atma ama olayı tüket (return true)
        // ki alttaki Home/Explore guard'ları yorum çekmecesini Reels sanıp kapatmasın!
        if (!preferences.isInstagramCommentsBlockedSync()) {
            cancelPendingFastChecks()
            return true
        }

        // Ayar AÇIK (true): 0. milisaniyede yalnızca 1 kez GLOBAL_ACTION_BACK ile kapat (2. geri ile sayfayı yenileme!)
        cancelPendingFastChecks()
        fireSingleCommentBack(service)
        return true
    }

    private fun cancelPendingFastChecks() {
        mainHandler.removeCallbacksAndMessages(null)
    }

    private fun fireSingleCommentBack(service: AccessibilityService) {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastCommentBackTime < 650L) {
            return
        }
        lastCommentBackTime = now

        if (service is ScrollBlockAccessibilityService) {
            service.performSafeGlobalBack(
                "InstaCommentsGuard: Instagram yorum/açıklama paneli 0ms kapatıldı",
                "Instagram Yorum Kalkanı"
            )
        } else {
            if (service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) {
                preferences.recordBlock("Instagram Yorum Kalkanı")
            }
        }
    }

    private fun isCommentEntryClick(event: AccessibilityEvent): Boolean {
        val srcId = event.source?.viewIdResourceName?.lowercase() ?: ""
        if (srcId.contains("comment_button") ||
            srcId.contains("row_feed_button_comment") ||
            srcId.contains("row_feed_view_all_comments") ||
            srcId.contains("clips_comment")
        ) {
            return true
        }
        val labels = ArrayList<String>(4)
        event.source?.contentDescription?.toString()?.let { labels.add(it) }
        event.source?.text?.toString()?.let { labels.add(it) }
        event.contentDescription?.toString()?.let { labels.add(it) }
        for (t in event.text) {
            t?.toString()?.let { labels.add(it) }
        }
        return labels.any { raw ->
            val lower = raw.trim().lowercase()
            lower == "yorum yap" || lower == "yorumlar" || lower == "comment" || lower == "comments" ||
                lower.contains("tüm yorumları gör") || lower.contains("view all comments") ||
                lower.contains("yorumları gör") || lower.contains("yorum ekle") || lower.contains("add a comment")
        }
    }

    private fun scheduleFastCommentChecks(service: AccessibilityService) {
        cancelPendingFastChecks()
        val delays = longArrayOf(120L, 280L, 500L)
        for (delayMs in delays) {
            mainHandler.postDelayed({
                if (!preferences.isProtectionActiveSync() || !preferences.isInstagramCommentsBlockedSync()) {
                    cancelPendingFastChecks()
                    return@postDelayed
                }
                val activeRoot = try {
                    service.rootInActiveWindow
                } catch (_: Exception) {
                    null
                } ?: return@postDelayed
                val pkg = activeRoot.packageName?.toString()?.lowercase() ?: ""
                if (pkg != "com.instagram.android" && pkg != "com.instagram.lite") {
                    cancelPendingFastChecks()
                    return@postDelayed
                }

                val sheetRoot = findOpenCommentSheetRoot(service, activeRoot, null) ?: return@postDelayed
                if (hasAnyVisibleNativeId(sheetRoot, EXCLUDED_SCREEN_IDS)) {
                    cancelPendingFastChecks()
                    return@postDelayed
                }
                cancelPendingFastChecks()
                fireSingleCommentBack(service)
            }, delayMs)
        }
    }

    /**
     * Instagram yorum çekmecesini hem aktif pencerede hem de ayrı Dialog/BottomSheet penceresinde
     * (service.windows — en üst katmandan başlayarak) anında bulur.
     */
    private fun findOpenCommentSheetRoot(
        service: AccessibilityService,
        activeRoot: AccessibilityNodeInfo,
        event: AccessibilityEvent?
    ): AccessibilityNodeInfo? {
        if (isCommentsOrCaptionSheetOpen(service, activeRoot, event)) {
            return activeRoot
        }
        try {
            val windows = service.windows
            if (windows != null && windows.size > 1) {
                for (i in windows.size - 1 downTo 0) {
                    val winRoot = windows[i]?.root ?: continue
                    val pkg = winRoot.packageName?.toString()?.lowercase() ?: ""
                    if (!pkg.contains("instagram")) continue
                    if (winRoot == activeRoot) continue
                    if (isCommentsOrCaptionSheetOpen(service, winRoot, null)) {
                        return winRoot
                    }
                }
            }
        } catch (_: Exception) {
        }
        return null
    }

    private fun isCommentsOrCaptionSheetOpen(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent?
    ): Boolean {
        // AŞAMA 0 (0.1ms - SIFIR IPC): Event sınıfı / kaynak ID
        val eventCls = event?.className?.toString() ?: ""
        if (eventCls.contains("CommentThread", ignoreCase = true) ||
            eventCls.contains("CommentsSheet", ignoreCase = true)
        ) {
            return true
        }

        val eventSrcId = event?.source?.viewIdResourceName ?: ""
        if (eventSrcId.isNotEmpty() && COMMENT_NATIVE_IDS.any { eventSrcId.contains(it, ignoreCase = true) }) {
            return true
        }

        // AŞAMA 1 (<0.5ms Tek Yerel IPC): Yorum çekmecesi / yazma kutusu native View ID'leri
        if (hasAnyVisibleNativeId(rootNode, COMMENT_NATIVE_IDS)) {
            return true
        }

        // AŞAMA 2 (Tam Tek Geçişli Tarama — alt bar arka planda kalsa bile yorum/açıklama panelini kaçırmaz!):
        val screenHeight = InstagramCommon.getScreenHeight(service, rootNode)
        val hasNativeBottomSheet = hasAnyVisibleNativeId(rootNode, BOTTOM_SHEET_IDS)

        val winRect = Rect()
        rootNode.getBoundsInScreen(winRect)
        val w = winRect.width()
        val h = screenHeight
        if (w <= 0 || h <= 0) return false

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(rootNode)
        var visited = 0
        val rect = Rect()

        var hasBottomSheetContainer = hasNativeBottomSheet
        var hasCommentComposerInput = false
        var hasCommentListOrHeader = false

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

                // Herhangi bir yorum viewId alt eşleşmesi (arka plandaki "yeni gönderi" / "not bırak" /
                // "reels oluştur" / "hikayeye yanıt" düğümleri erken return false yapmaz!)
                if (viewId.isNotEmpty() && (
                        viewId.contains("comment_composer") ||
                            viewId.contains("layout_comment_thread") ||
                            viewId.contains("row_comment") ||
                            viewId.contains("comments_list") ||
                            viewId.contains("comments_recycler") ||
                            viewId.contains("comment_recycler") ||
                            viewId.contains("clips_comments_sheet") ||
                            viewId.contains("comments_sheet")
                        )
                ) {
                    return true
                }

                if (viewId.contains("bottom_sheet_container")) {
                    hasBottomSheetContainer = true
                }

                node.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0) {
                    val cx = rect.exactCenterX()
                    val cy = rect.exactCenterY()
                    val cls = node.className?.toString() ?: ""
                    val isEditText = cls.contains("EditText", ignoreCase = true)
                    val isComposerRegion = isEditText || rect.width() >= w * 0.35f

                    // Yorum yazma kutusu ("Yorum ekle..." / "Add a comment..." / "Konuşmaya katıl" vb.)
                    // Küçük "Yorum yap" ikonunu (dar buton) dışlamak için EditText veya geniş (>= %35) kutu şartı aranır
                    if (isComposerRegion && cy >= h * 0.50f && COMMENT_INPUT_PHRASES.any { combined.contains(it) }) {
                        return true
                    }

                    // Bottom sheet içinde alt kısımda yer alan yorum EditText kutusu
                    if (isEditText && cy >= h * 0.65f) {
                        if (COMMENT_INPUT_PHRASES.any { combined.contains(it) }) {
                            return true
                        }
                        if (hasBottomSheetContainer &&
                            !combined.contains("ara") &&
                            !combined.contains("search") &&
                            !combined.contains("mesaj") &&
                            !combined.contains("message")
                        ) {
                            hasCommentComposerInput = true
                        }
                    }

                    // Yorumlar / Yanıtlar üst başlığı ("Yorumlar", "Yorumlar (42)", "Comments", "Yanıtlar" vb.)
                    val isHeaderMatch = text == "yorumlar" || text.startsWith("yorumlar ") || text.startsWith("yorumlar(") ||
                        text == "comments" || text.startsWith("comments ") || text.startsWith("comments(") ||
                        desc == "yorumlar" || desc.startsWith("yorumlar ") ||
                        desc == "comments" || desc.startsWith("comments ") ||
                        text == "yanıtlar" || text == "replies" ||
                        text.endsWith(" yorum") || text.endsWith(" comments")
                    if (isHeaderMatch &&
                        cx in (w * 0.15f)..(w * 0.85f) &&
                        cy in (h * 0.02f)..(h * 0.65f)
                    ) {
                        hasCommentListOrHeader = true
                    }

                    // Yorumlar / Açıklama çekmecesindeki "Yanıtla" / "Henüz yorum yok" / "Yorumlar kapalı" öğeleri
                    if (hasBottomSheetContainer && cy in (h * 0.15f)..(h * 0.88f) && (
                            text == "yanıtla" || text == "reply" ||
                                text.contains("yanıtları gör") || text.contains("yanıtı gör") ||
                                text.contains("view replies") ||
                                text.contains("henüz yorum yok") || text.contains("no comments yet") ||
                                text.contains("yorumlar kapalı") || text.contains("comments are off")
                            )
                    ) {
                        hasCommentListOrHeader = true
                    }
                }

                if (hasBottomSheetContainer && (hasCommentComposerInput || hasCommentListOrHeader)) {
                    return true
                }
            }

            // Yorum BottomSheet'i üst katmanda (son çocuk olarak) çizildiği için tersten tara -> 0ms anında yakalar!
            val childCount = node.childCount
            for (i in childCount - 1 downTo 0) {
                val child = node.getChild(i)
                if (child != null) queue.add(child)
            }
        }

        return hasCommentListOrHeader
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
        mainHandler.removeCallbacksAndMessages(null)
        lastCommentBackTime = 0L
    }
}